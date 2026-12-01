package az.adiak.teammaker.mobile.ui.tools

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import az.adiak.teammaker.mobile.data.Group
import az.adiak.teammaker.mobile.data.Profile
import az.adiak.teammaker.mobile.data.Snapshot
import az.adiak.teammaker.mobile.i18n.I18n
import az.adiak.teammaker.mobile.ui.components.AdiakCard
import az.adiak.teammaker.mobile.ui.components.InitialAvatar
import az.adiak.teammaker.mobile.ui.components.PrimaryButton
import az.adiak.teammaker.mobile.ui.components.SectionHeader
import az.adiak.teammaker.mobile.ui.theme.Adiak
import az.adiak.teammaker.mobile.ui.theme.AdiakRadius
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Timer and picker state, hoisted above the tab switch so leaving the tab
 * does not reset a running presentation timer (the web client keeps it in TM).
 */
@Stable
class ToolsState {
    var totalSeconds by mutableIntStateOf(300)
    var leftSeconds by mutableIntStateOf(300)
    var running by mutableStateOf(false)
    var finished by mutableStateOf(false)
    var presetMinutes by mutableIntStateOf(5)

    var pool by mutableStateOf<String?>(null)
    var winner by mutableStateOf<Profile?>(null)
    var rolling by mutableStateOf(false)
    var picked by mutableStateOf(emptySet<String>())
    var skipPicked by mutableStateOf(true)
    var order by mutableStateOf(emptyList<Profile>())
    var orderName by mutableStateOf("")
}

fun defaultPool(snapshot: Snapshot): String =
    snapshot.me.groupId?.let { "g:$it" } ?: "class"

fun poolMembers(snapshot: Snapshot, pool: String, activeClass: String?): List<Profile> {
    val cohort = if (activeClass == null) snapshot.profiles else snapshot.profiles.filter { it.classTag == activeClass }
    return when {
        pool == "class" -> cohort
        pool == "idle" -> cohort.filter { it.groupId == null }
        pool.startsWith("g:") -> {
            val id = pool.removePrefix("g:").toLongOrNull()
            cohort.filter { it.groupId == id }
        }
        else -> cohort
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ToolsScreen(
    snapshot: Snapshot,
    activeClass: String?,
    state: ToolsState,
    modifier: Modifier = Modifier,
) {
    val colors = Adiak.colors
    val pool = state.pool ?: defaultPool(snapshot).also { state.pool = it }
    val groups: List<Group> = remember(snapshot, activeClass) {
        snapshot.groups.filter { g -> activeClass == null || g.classTag == activeClass }
    }
    val members = remember(snapshot, pool, activeClass) { poolMembers(snapshot, pool, activeClass) }
    val available = remember(members, state.picked, state.skipPicked) {
        if (state.skipPicked) members.filter { it.id !in state.picked } else members
    }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.linearGradient(colors.gradientCanvas))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Spacer(Modifier.height(8.dp))
        Text(I18n.t("Tools"), style = MaterialTheme.typography.displayMedium, color = colors.text)

        // ---------- presentation timer ----------
        AdiakCard {
            SectionHeader(title = I18n.t("Presentation timer"))
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                TimerRing(
                    left = state.leftSeconds,
                    total = state.totalSeconds.coerceAtLeast(1),
                    finished = state.finished,
                )
            }
            Spacer(Modifier.height(12.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(3, 5, 7, 10, 15).forEach { minutes ->
                    FilterChip(
                        selected = state.presetMinutes == minutes && !state.running,
                        onClick = {
                            state.presetMinutes = minutes
                            state.totalSeconds = minutes * 60
                            state.leftSeconds = minutes * 60
                            state.finished = false
                            state.running = false
                        },
                        label = { Text(I18n.t("{n} min", "n" to minutes.toString())) },
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = {
                        state.totalSeconds = (state.totalSeconds - 60).coerceAtLeast(60)
                        state.leftSeconds = (state.leftSeconds - 60).coerceAtLeast(0)
                    },
                    enabled = state.totalSeconds > 60,
                ) { Text("-1 min") }
                OutlinedButton(onClick = { state.leftSeconds = (state.leftSeconds + 60).coerceAtLeast(60) }) {
                    Text("+1 min")
                }
                OutlinedButton(
                    onClick = {
                        state.leftSeconds = state.totalSeconds
                        state.finished = false
                        state.running = false
                    },
                ) { Text(I18n.t("Reset")) }
            }
            Spacer(Modifier.height(10.dp))
            PrimaryButton(
                text = when {
                    state.finished -> I18n.t("Restart")
                    state.running -> I18n.t("Pause")
                    state.leftSeconds < state.totalSeconds -> I18n.t("Resume")
                    else -> I18n.t("Start")
                },
                onClick = {
                    if (state.finished) {
                        state.leftSeconds = state.totalSeconds
                        state.finished = false
                        state.running = true
                    } else {
                        state.running = !state.running
                    }
                },
            )
        }

        // ---------- random picker ----------
        AdiakCard {
            SectionHeader(title = I18n.t("Who presents?"))
            Spacer(Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                FilterChip(
                    selected = pool == "class",
                    onClick = { state.pool = "class" },
                    label = { Text(I18n.t("Class")) },
                )
                FilterChip(
                    selected = pool == "idle",
                    onClick = { state.pool = "idle" },
                    label = { Text(I18n.t("No group")) },
                )
                groups.take(3).forEach { g ->
                    FilterChip(
                        selected = pool == "g:${g.id}",
                        onClick = { state.pool = "g:${g.id}" },
                        label = {
                            Text(g.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        },
                    )
                }
            }
            Spacer(Modifier.height(14.dp))

            val winner = state.winner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(96.dp),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    winner != null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        InitialAvatar(winner.name, size = 44.dp)
                        Text(
                            text = winner.name,
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }

                    members.isEmpty() -> Text(
                        text = I18n.t("Nobody to pick from"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.secondary,
                        textAlign = TextAlign.Center,
                    )

                    else -> Icon(
                        Icons.Filled.Person,
                        contentDescription = null,
                        tint = colors.primaryText,
                        modifier = Modifier.size(40.dp),
                    )
                }
            }

            if (available.isEmpty() && members.isNotEmpty()) {
                Text(
                    text = I18n.t("Everyone has been picked. Press Reset to start again."),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.secondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
            }

            PrimaryButton(
                text = I18n.t("Pick"),
                enabled = available.isNotEmpty() && !state.rolling,
                loading = state.rolling,
                onClick = {
                    scope.launch {
                        state.rolling = true
                        repeat(18) { step ->
                            state.winner = available[(0 until available.size).random()]
                            delay(60L + step * 10L)
                        }
                        val chosen = available.random()
                        state.winner = chosen
                        state.picked = state.picked + chosen.id
                        state.rolling = false
                    }
                },
            )

            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = state.skipPicked, onCheckedChange = { state.skipPicked = it })
                Text(
                    text = I18n.t("Skip people already picked"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.text,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = I18n.t("{n} left", "n" to available.size.toString()),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.secondary,
                )
                TextButton(onClick = {
                    state.picked = emptySet()
                    state.winner = null
                    state.order = emptyList()
                    state.orderName = ""
                }) { Text(I18n.t("Reset")) }
            }

            Spacer(Modifier.height(6.dp))
            OutlinedButton(
                onClick = {
                    val shuffled = members.shuffled()
                    state.order = shuffled
                    state.orderName = pool
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = members.isNotEmpty(),
            ) { Text(I18n.t("Speaking order")) }

            if (state.order.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    state.order.forEachIndexed { index, member ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "${index + 1}.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.secondary,
                                modifier = Modifier.padding(end = 8.dp),
                            )
                            Text(
                                text = member.name,
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                TextButton(
                    onClick = {
                        val text = state.order.mapIndexed { index, m -> "${index + 1}. ${m.name}" }.joinToString("\n")
                        clipboard.setText(AnnotatedString(text))
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(I18n.t("Copy")) }
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun TimerRing(left: Int, total: Int, finished: Boolean) {
    val colors = Adiak.colors
    val ratio = (left.toFloat() / total).coerceIn(0f, 1f)
    Box(contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(188.dp)) {
            val stroke = 14.dp.toPx()
            val inset = stroke / 2
            val size = androidx.compose.ui.geometry.Size(this.size.width - stroke, this.size.height - stroke)
            drawArc(
                color = colors.border,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
                size = size,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            drawArc(
                color = if (finished) colors.danger else colors.primaryFill,
                startAngle = -90f,
                sweepAngle = 360f * ratio,
                useCenter = false,
                topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
                size = size,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val minutes = left / 60
            val seconds = left % 60
            Text(
                text = "%02d:%02d".format(minutes, seconds),
                style = MaterialTheme.typography.displayLarge,
                fontSize = 40.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (finished) colors.danger else colors.text,
            )
            if (finished) {
                Text(
                    text = I18n.t("Time's up!"),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.danger,
                )
            }
        }
    }
}

/** Runs the countdown; called once from the scaffold so it survives tab changes. */
@Composable
fun ToolsTicker(state: ToolsState) {
    LaunchedEffect(state.running, state.totalSeconds) {
        if (!state.running) return@LaunchedEffect
        while (state.running && state.leftSeconds > 0) {
            delay(1000)
            if (state.running) state.leftSeconds -= 1
        }
        if (state.leftSeconds <= 0 && state.running) {
            state.running = false
            state.finished = true
        }
    }
}
