package az.adiak.teammaker.mobile.ui.profile

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import az.adiak.teammaker.mobile.BuildConfig
import az.adiak.teammaker.mobile.data.DayBar
import az.adiak.teammaker.mobile.data.Snapshot
import az.adiak.teammaker.mobile.data.ago
import az.adiak.teammaker.mobile.data.gainSince
import az.adiak.teammaker.mobile.data.myPointEvents
import az.adiak.teammaker.mobile.data.rankOf
import az.adiak.teammaker.mobile.data.weekBars
import az.adiak.teammaker.mobile.i18n.I18n
import az.adiak.teammaker.mobile.i18n.Lang
import az.adiak.teammaker.mobile.ui.components.AdiakCard
import az.adiak.teammaker.mobile.ui.components.AdiakProgress
import az.adiak.teammaker.mobile.ui.components.EmptyBlock
import az.adiak.teammaker.mobile.ui.components.MiniBars
import az.adiak.teammaker.mobile.ui.components.Pill
import az.adiak.teammaker.mobile.ui.components.SectionHeader
import az.adiak.teammaker.mobile.ui.components.SettingRow
import az.adiak.teammaker.mobile.util.Avatar
import az.adiak.teammaker.mobile.util.encodeAvatar
import kotlinx.coroutines.launch
import az.adiak.teammaker.mobile.ui.components.adiakTextFieldColors
import az.adiak.teammaker.mobile.ui.theme.Adiak
import az.adiak.teammaker.mobile.ui.theme.ThemeMode

/**
 * Full-width profile: the wide layout the web app shows in the Profile tab
 * (assets/js/app/pages.js: profile() + settingsPage()).
 */
@Composable
fun ProfileScreen(
    snapshot: Snapshot,
    activeClass: String?,
    theme: ThemeMode,
    lang: Lang,
    onTheme: (ThemeMode) -> Unit,
    onLang: (Lang) -> Unit,
    onLogout: () -> Unit,
    onUpdateName: (String) -> Unit,
    onAvatar: (String) -> Unit,
    onRemoveAvatar: () -> Unit,
    onChangePassword: (String, String, (String?) -> Unit) -> Unit,
) {
    val colors = Adiak.colors
    val me = snapshot.me
    var confirmLogout by remember { mutableStateOf(false) }
    var editingName by remember { mutableStateOf(false) }
    var changingPassword by remember { mutableStateOf(false) }
    var avatarBusy by remember { mutableStateOf(false) }
    var avatarError by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        avatarBusy = true
        avatarError = null
        scope.launch {
            val dataUrl = encodeAvatar(context, uri)
            avatarBusy = false
            if (dataUrl == null) avatarError = I18n.t("Could not read the image") else onAvatar(dataUrl)
        }
    }
    val group = snapshot.groups.firstOrNull { it.id == me.groupId }
    val rank = remember(me.points) { rankOf(me.points) }
    val week: List<DayBar> = remember(snapshot.pointEvents, me.id) { snapshot.weekBars() }
    val gained = remember(snapshot.pointEvents, me.id) { snapshot.gainSince() }
    val history = remember(snapshot.pointEvents, me.id) { snapshot.myPointEvents().take(12) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.linearGradient(colors.gradientCanvas))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Spacer(Modifier.height(8.dp))

        // ---------- identity ----------
        AdiakCard(padding = 18.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(contentAlignment = Alignment.Center) {
                    Avatar(
                        name = me.name,
                        avatar = me.avatar,
                        size = 76.dp,
                        modifier = Modifier.clickable(enabled = !avatarBusy) { pickPhoto.launch("image/*") },
                    )
                    if (avatarBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(28.dp),
                            strokeWidth = 2.dp,
                            color = colors.primaryText,
                        )
                    }
                }
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = me.name,
                            style = MaterialTheme.typography.displayMedium,
                            fontSize = 24.sp,
                            color = colors.text,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        IconButton(onClick = { editingName = true }) {
                            Icon(
                                Icons.Filled.Edit,
                                contentDescription = I18n.t("Name"),
                                tint = colors.primaryText,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        activeClass?.let { Pill(text = I18n.t("Class") + " " + it) }
                        group?.let { Pill(text = it.name) }
                        if (me.role != "student") Pill(text = me.role)
                    }
                }
            }
            Row(
                modifier = Modifier.padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TextButton(onClick = { pickPhoto.launch("image/*") }, enabled = !avatarBusy) {
                    Text(if (me.avatar.isNullOrBlank()) I18n.t("Add photo") else I18n.t("Change photo"))
                }
                if (!me.avatar.isNullOrBlank()) {
                    TextButton(onClick = onRemoveAvatar, enabled = !avatarBusy) {
                        Text(I18n.t("Remove photo"), color = colors.danger)
                    }
                }
            }
            avatarError?.let {
                Text(it, color = colors.danger, style = MaterialTheme.typography.labelMedium)
            }
        }

        // ---------- rank ----------
        AdiakCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = rank.name,
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.primaryText,
                    )
                    Text(
                        text = I18n.t("{n} points", "n" to me.points.toString()),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.secondary,
                    )
                }
                Pill(text = "#" + snapshot.classRankOf(activeClass).toString())
            }
            Spacer(Modifier.height(12.dp))
            AdiakProgress(progress = rank.pct / 100f)
            Spacer(Modifier.height(6.dp))
            Text(
                text = "{n}%".replace("{n}", rank.pct.toString()),
                style = MaterialTheme.typography.labelSmall,
                color = colors.secondary,
            )
        }

        // ---------- this week ----------
        SectionHeader(title = I18n.t("Points this week"))
        AdiakCard {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = "+$gained",
                    style = MaterialTheme.typography.displayLarge,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = colors.primaryText,
                )
                Text(
                    text = " " + I18n.t("Points"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.secondary,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }
            Spacer(Modifier.height(10.dp))
            if (week.all { it.value == 0 }) {
                Text(
                    text = I18n.t("Earn your first point"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.secondary,
                )
            } else {
                MiniBars(values = week.map { it.value }, labels = week.map { it.label })
            }
        }

        // ---------- history ----------
        SectionHeader(title = I18n.t("Points history"))
        AdiakCard {
            if (history.isEmpty()) {
                EmptyBlock(title = I18n.t("No points yet"), body = I18n.t("Earn your first point"))
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    history.forEach { event ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (event.amount > 0) "+${event.amount}" else event.amount.toString(),
                                style = MaterialTheme.typography.titleMedium,
                                color = if (event.amount >= 0) colors.success else colors.danger,
                                modifier = Modifier.padding(end = 10.dp),
                            )
                            Text(
                                text = event.kind.ifBlank { I18n.t("Points") },
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.text,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = ago(event.createdAt),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.secondary,
                            )
                        }
                    }
                }
            }
        }

        // ---------- medals ----------
        SectionHeader(title = I18n.t("Medals"))
        AdiakCard {
            val tags = snapshot.myTags
            if (tags.isEmpty()) {
                EmptyBlock(title = I18n.t("No tags yet"), body = I18n.t("Earn your first point"))
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    tags.forEach { tag ->
                        Row(verticalAlignment = Alignment.Top) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .background(colors.chipBg, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(tag.emoji, fontSize = 17.sp)
                            }
                            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                                Text(
                                    text = tag.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.text,
                                )
                                if (tag.descr.isNotBlank()) {
                                    Text(
                                        text = tag.descr,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.secondary,
                                    )
                                }
                            }
                            if (tag.reward > 0) {
                                Pill(text = "+${tag.reward} " + I18n.t("Points"))
                            }
                        }
                    }
                }
            }
        }

        // ---------- appearance ----------
        SectionHeader(title = I18n.t("Toggle theme"))
        AdiakCard {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                val modes = listOf(
                    ThemeMode.Auto to I18n.t("Auto"),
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

        SectionHeader(title = I18n.t("Language"))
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

        // ---------- account ----------
        SectionHeader(title = I18n.t("Settings"))
        AdiakCard {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = I18n.t("Change password"),
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.text,
                    )
                    TextButton(onClick = { changingPassword = true }) { Text(I18n.t("Open")) }
                }
                SettingRow(label = I18n.t("Log out")) {
                    TextButton(onClick = { confirmLogout = true }) {
                        Text(I18n.t("Log out"), color = colors.danger, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        Text(
            text = "ADIAK ${BuildConfig.VERSION_NAME} · native",
            style = MaterialTheme.typography.bodySmall,
            color = colors.secondary,
            modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
        )
    }

    if (editingName) {
        NameDialog(
            initial = me.name,
            onDismiss = { editingName = false },
            onSave = {
                editingName = false
                onUpdateName(it)
            },
        )
    }

    if (changingPassword) {
        PasswordDialog(
            onDismiss = { changingPassword = false },
            onSubmit = onChangePassword,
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

@Composable
private fun NameDialog(initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    val colors = Adiak.colors
    var value by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = { Text(I18n.t("Name"), color = colors.text) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it.take(30) },
                singleLine = true,
                label = { Text(I18n.t("Name")) },
                colors = adiakTextFieldColors(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(value) }, enabled = value.trim().length >= 2) {
                Text(I18n.t("Save"), color = colors.primaryText)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(I18n.t("Cancel"), color = colors.secondary) } },
    )
}

@Composable
private fun PasswordDialog(
    onDismiss: () -> Unit,
    onSubmit: (String, String, (String?) -> Unit) -> Unit,
) {
    val colors = Adiak.colors
    var current by remember { mutableStateOf("") }
    var next by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    fun submit() {
        error = when {
            next.length < 6 -> I18n.t("At least 6 characters")
            next != repeat -> I18n.t("Passwords do not match")
            else -> null
        }
        if (error != null) return
        onSubmit(current, next) { message ->
            if (message == null) onDismiss() else error = message
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = { Text(I18n.t("Change password"), color = colors.text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = current,
                    onValueChange = { current = it },
                    singleLine = true,
                    label = { Text(I18n.t("Current password")) },
                    visualTransformation = PasswordVisualTransformation(),
                    colors = adiakTextFieldColors(),
                )
                OutlinedTextField(
                    value = next,
                    onValueChange = { next = it },
                    singleLine = true,
                    label = { Text(I18n.t("New password")) },
                    visualTransformation = PasswordVisualTransformation(),
                    colors = adiakTextFieldColors(),
                )
                OutlinedTextField(
                    value = repeat,
                    onValueChange = { repeat = it },
                    singleLine = true,
                    label = { Text(I18n.t("Repeat password")) },
                    visualTransformation = PasswordVisualTransformation(),
                    colors = adiakTextFieldColors(),
                )
                error?.let {
                    Text(it, color = colors.danger, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = ::submit, enabled = current.isNotBlank() && next.isNotBlank()) {
                Text(I18n.t("Save"), color = colors.primaryText)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(I18n.t("Cancel"), color = colors.secondary) } },
    )
}

private fun Snapshot.classRankOf(activeClass: String?): Int {
    val cohort = if (activeClass == null) profiles else profiles.filter { it.classTag == activeClass }
    return cohort.count { it.points > me.points } + 1
}
