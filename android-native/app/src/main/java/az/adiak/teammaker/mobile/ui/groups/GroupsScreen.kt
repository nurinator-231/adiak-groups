package az.adiak.teammaker.mobile.ui.groups

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import az.adiak.teammaker.mobile.data.Group
import az.adiak.teammaker.mobile.data.Profile
import az.adiak.teammaker.mobile.data.Snapshot
import az.adiak.teammaker.mobile.i18n.I18n
import az.adiak.teammaker.mobile.ui.components.AdiakCard
import az.adiak.teammaker.mobile.ui.components.CapacityBar
import az.adiak.teammaker.mobile.ui.components.EmptyBlock
import az.adiak.teammaker.mobile.ui.components.InitialAvatar
import az.adiak.teammaker.mobile.ui.components.Pill
import az.adiak.teammaker.mobile.ui.components.PrimaryButton
import az.adiak.teammaker.mobile.ui.components.adiakTextFieldColors
import az.adiak.teammaker.mobile.ui.theme.Adiak
import az.adiak.teammaker.mobile.ui.theme.AdiakRadius

private enum class GroupFilter { All, Free, Mine }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupsScreen(
    snapshot: Snapshot,
    activeClass: String?,
    onJoin: (Long) -> Unit,
    onCancel: (Long) -> Unit,
    onLeave: () -> Unit,
    onCreate: (String, Int) -> Unit,
    openCreate: Boolean = false,
    onOpenConsumed: () -> Unit = {},
) {
    val colors = Adiak.colors
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(GroupFilter.All) }
    var opened by remember { mutableStateOf<Group?>(null) }
    var creating by remember { mutableStateOf(false) }

    // Home can ask for the create dialog through the shared tab switch.
    LaunchedEffect(openCreate) {
        if (openCreate) {
            creating = true
            onOpenConsumed()
        }
    }

    val visible = remember(snapshot, activeClass) {
        if (activeClass == null) snapshot.groups else snapshot.groups.filter { it.classTag == activeClass }
    }
    val filtered = visible
        .filter { group ->
            when (filter) {
                GroupFilter.All -> true
                GroupFilter.Free -> membersOf(snapshot, group.id).size < group.capacity
                GroupFilter.Mine -> group.id == snapshot.me.groupId
            }
        }
        .filter { group ->
            if (query.isBlank()) true else {
                val q = query.trim().lowercase()
                group.name.lowercase().contains(q) ||
                    membersOf(snapshot, group.id).any { it.name.lowercase().contains(q) }
            }
        }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.linearGradient(colors.gradientCanvas)),
    ) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = I18n.t("Groups"),
                    style = MaterialTheme.typography.displayMedium,
                    color = colors.text,
                )
                if (snapshot.me.groupId == null) {
                    TextButton(onClick = { creating = true }) {
                        Text(I18n.t("New group"), color = colors.primaryText)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text(I18n.t("Search groups or members…")) },
                colors = adiakTextFieldColors(),
                shape = RoundedCornerShape(AdiakRadius.control.dp),
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val chips = buildList {
                    add(GroupFilter.All to I18n.t("Groups"))
                    add(GroupFilter.Free to I18n.t("Free spots"))
                    if (snapshot.me.groupId != null) add(GroupFilter.Mine to I18n.t("my group"))
                }
                chips.forEach { (value, label) ->
                    FilterChip(
                        selected = filter == value,
                        onClick = { filter = value },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.chipBg,
                            selectedLabelColor = colors.chipText,
                            containerColor = colors.surface,
                            labelColor = colors.secondary,
                        ),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 4.dp,
                bottom = 96.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (filtered.isEmpty()) {
                item {
                    EmptyBlock(
                        title = I18n.t("No groups match"),
                        body = I18n.t("No groups yet. Create the first one!"),
                    )
                }
            }
            items(filtered, key = { it.id }) { group ->
                GroupCard(
                    snapshot = snapshot,
                    group = group,
                    onClick = { opened = group },
                )
            }
        }
    }

    opened?.let { group ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { opened = null },
            sheetState = sheetState,
            containerColor = colors.surface,
        ) {
            GroupSheet(
                snapshot = snapshot,
                group = group,
                onJoin = { opened = null; onJoin(group.id) },
                onCancel = { opened = null; onCancel(group.id) },
                onLeave = { opened = null; onLeave() },
                onCreate = { opened = null; creating = true },
            )
        }
    }

    if (creating) {
        CreateGroupDialog(
            onDismiss = { creating = false },
            onCreate = { name, cap -> creating = false; onCreate(name, cap) },
        )
    }
}

fun membersOf(snapshot: Snapshot, groupId: Long): List<Profile> =
    snapshot.profiles.filter { it.groupId == groupId }

@Composable
private fun GroupCard(snapshot: Snapshot, group: Group, onClick: () -> Unit) {
    val colors = Adiak.colors
    val members = membersOf(snapshot, group.id)
    val free = (group.capacity - members.size).coerceAtLeast(0)
    val host = snapshot.profiles.firstOrNull { it.id == group.hostId }

    AdiakCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = group.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = buildString {
                        append(I18n.t("{a}/{b} members", "a" to members.size.toString(), "b" to group.capacity.toString()))
                        if (host != null) append(" · ").append(I18n.t("host")).append(": ").append(host.name)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (group.id == snapshot.me.groupId) {
                Pill(text = I18n.t("my group"))
            } else {
                Pill(
                    text = if (free == 0) I18n.t("Group full") else I18n.t("{n} free", "n" to free.toString()),
                    background = if (free == 0) colors.dangerBg else colors.successBg,
                    foreground = if (free == 0) colors.danger else colors.success,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        CapacityBar(taken = members.size, capacity = group.capacity)
        if (members.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                members.take(8).forEach { member -> InitialAvatar(member.name, size = 26.dp) }
            }
        }
    }
}

@Composable
private fun GroupSheet(
    snapshot: Snapshot,
    group: Group,
    onJoin: () -> Unit,
    onCancel: () -> Unit,
    onLeave: () -> Unit,
    onCreate: () -> Unit,
) {
    val colors = Adiak.colors
    val members = membersOf(snapshot, group.id)
    val me = snapshot.me
    val mine = me.groupId == group.id
    val pending = snapshot.requests.any { it.userId == me.id && it.groupId == group.id }
    val free = (group.capacity - members.size).coerceAtLeast(0)

    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
        Text(group.name, style = MaterialTheme.typography.displayMedium, color = colors.text)
        Text(
            text = I18n.t("{n} participants · {f} free spots", "n" to members.size.toString(), "f" to free.toString()),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.secondary,
        )
        Spacer(Modifier.height(12.dp))
        CapacityBar(taken = members.size, capacity = group.capacity)
        Spacer(Modifier.height(14.dp))

        if (members.isEmpty()) {
            EmptyBlock(title = I18n.t("No members yet"), body = I18n.t("Tap a member to see their profile"))
        } else {
            members.forEach { member ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    InitialAvatar(member.name, size = 34.dp)
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        Text(
                            text = if (member.id == me.id) "${member.name} · ${I18n.t("You")}" else member.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.text,
                        )
                        if (member.id == group.hostId) {
                            Text(I18n.t("you are the host"), style = MaterialTheme.typography.bodySmall, color = colors.primaryText)
                        }
                    }
                    Text(
                        text = member.points.toString(),
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.primaryText,
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        when {
            mine -> SecondaryAction(I18n.t("Leave group"), danger = true, onClick = onLeave)
            pending -> SecondaryAction(I18n.t("Cancel"), onClick = onCancel)
            me.groupId != null -> Text(
                I18n.t("Leave your group first"),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.secondary,
            )
            free == 0 -> Text(
                I18n.t("Group full"),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.danger,
            )
            else -> TextButton(onClick = onJoin, modifier = Modifier.fillMaxWidth()) {
                Text(I18n.t("Put to vote"), color = colors.primaryText, fontWeight = FontWeight.SemiBold)
            }
        }
        if (snapshot.groups.size < snapshot.maxGroups && me.groupId == null) {
            Spacer(Modifier.height(4.dp))
            TextButton(onClick = onCreate, modifier = Modifier.fillMaxWidth()) {
                Text(I18n.t("New group"), color = colors.primaryText)
            }
        }
    }
}

@Composable
private fun SecondaryAction(text: String, danger: Boolean = false, onClick: () -> Unit) {
    val colors = Adiak.colors
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Text(
            text,
            color = if (danger) colors.danger else colors.primaryText,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun CreateGroupDialog(onDismiss: () -> Unit, onCreate: (String, Int) -> Unit) {
    val colors = Adiak.colors
    var name by rememberSaveable { mutableStateOf("") }
    var capacity by rememberSaveable { mutableStateOf(5) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = { Text(I18n.t("New group"), color = colors.text) },
        text = {
            Column {
                Text(I18n.t("You become the host."), style = MaterialTheme.typography.bodyMedium, color = colors.secondary)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 30) name = it },
                    label = { Text(I18n.t("Group name")) },
                    singleLine = true,
                    colors = adiakTextFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = I18n.t("Max members") + ": $capacity",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.text,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
                    (1..10).forEach { n ->
                        FilterChip(
                            selected = capacity == n,
                            onClick = { capacity = n },
                            label = { Text(n.toString()) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.chipBg,
                                selectedLabelColor = colors.chipText,
                                containerColor = colors.surface,
                                labelColor = colors.secondary,
                            ),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (name.isNotBlank()) onCreate(name, capacity) },
                enabled = name.isNotBlank(),
            ) {
                Text(I18n.t("Create"), color = colors.primaryText, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(I18n.t("Cancel"), color = colors.secondary) }
        },
    )
}
