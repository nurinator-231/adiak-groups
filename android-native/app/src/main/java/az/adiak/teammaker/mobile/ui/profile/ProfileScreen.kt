package az.adiak.teammaker.mobile.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import az.adiak.teammaker.mobile.BuildConfig
import az.adiak.teammaker.mobile.data.Snapshot
import az.adiak.teammaker.mobile.i18n.I18n
import az.adiak.teammaker.mobile.i18n.Lang
import az.adiak.teammaker.mobile.ui.components.AdiakCard
import az.adiak.teammaker.mobile.ui.components.InitialAvatar
import az.adiak.teammaker.mobile.ui.components.Pill
import az.adiak.teammaker.mobile.ui.components.SectionHeader
import az.adiak.teammaker.mobile.ui.theme.Adiak
import az.adiak.teammaker.mobile.ui.theme.ThemeMode

@Composable
fun ProfileScreen(
    snapshot: Snapshot,
    activeClass: String?,
    theme: ThemeMode,
    lang: Lang,
    onTheme: (ThemeMode) -> Unit,
    onLang: (Lang) -> Unit,
    onLogout: () -> Unit,
) {
    val colors = Adiak.colors
    val me = snapshot.me
    var confirmLogout by remember { mutableStateOf(false) }
    val group = snapshot.groups.firstOrNull { it.id == me.groupId }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.linearGradient(colors.gradientCanvas))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            InitialAvatar(me.name, size = 60.dp)
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(me.name, style = MaterialTheme.typography.displayMedium, color = colors.text)
                Text(
                    text = listOfNotNull(activeClass?.let { I18n.t("Class") + " " + it }, group?.name).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.secondary,
                )
            }
        }

        AdiakCard {
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Column {
                    Text(
                        text = me.points.toString(),
                        style = MaterialTheme.typography.displayMedium,
                        color = colors.primaryText,
                    )
                    Text(I18n.t("Points"), style = MaterialTheme.typography.bodySmall, color = colors.secondary)
                }
                Column {
                    Text(
                        text = "#" + (snapshot.cohortRank(activeClass)).toString(),
                        style = MaterialTheme.typography.displayMedium,
                        color = colors.text,
                    )
                    Text(I18n.t("Class rank"), style = MaterialTheme.typography.bodySmall, color = colors.secondary)
                }
                Column {
                    Text(
                        text = snapshot.myTags.size.toString(),
                        style = MaterialTheme.typography.displayMedium,
                        color = colors.text,
                    )
                    Text(I18n.t("Medals"), style = MaterialTheme.typography.bodySmall, color = colors.secondary)                }
            }
        }

        SectionHeader(title = I18n.t("Tags"))
        AdiakCard {
            val tags = snapshot.myTags
            if (tags.isEmpty()) {
                Text(
                    text = I18n.t("No points yet"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.secondary,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    tags.forEach { tag ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(tag.emoji, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = tag.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.text,
                                modifier = Modifier.padding(start = 8.dp),
                            )
                        }
                    }
                }
            }
        }

        SectionHeader(title = I18n.t("Toggle theme"))
        AdiakCard {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                val modes = listOf(
                    ThemeMode.Auto to "Auto",
                    ThemeMode.Light to I18n.t("Light"),
                    ThemeMode.Dark to I18n.t("Dark"),
                )
                modes.forEachIndexed { index, (mode, label) ->
                    SegmentedButton(
                        selected = theme == mode,
                        onClick = { onTheme(mode) },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size),
                        label = { Text(label) },
                    )
                }
            }
        }

        SectionHeader(title = "AZ / EN")
        AdiakCard {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf(Lang.Az to "AZ", Lang.En to "EN").forEachIndexed { index, (code, label) ->
                    SegmentedButton(
                        selected = lang == code,
                        onClick = { onLang(code) },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = 2),
                        label = { Text(label) },
                    )
                }
            }
        }

        TextButton(onClick = { confirmLogout = true }, modifier = Modifier.fillMaxWidth()) {
            Text(I18n.t("Log out"), color = colors.danger, fontWeight = FontWeight.SemiBold)
        }

        Text(
            text = "ADIAK ${BuildConfig.VERSION_NAME} · native",
            style = MaterialTheme.typography.bodySmall,
            color = colors.secondary,
            modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
        )
    }

    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            containerColor = colors.surface,
            title = { Text(I18n.t("Log out"), color = colors.text) },
            text = { Text(I18n.t("Are you sure you want to log out?"), color = colors.secondary) },
            confirmButton = {
                TextButton(onClick = { confirmLogout = false; onLogout() }) {
                    Text(I18n.t("Log out"), color = colors.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmLogout = false }) { Text(I18n.t("Cancel"), color = colors.secondary) }
            },
        )
    }
}

private fun Snapshot.cohortRank(activeClass: String?): Int {
    val cohort = if (activeClass == null) profiles else profiles.filter { it.classTag == activeClass }
    return cohort.count { it.points > me.points } + 1
}
