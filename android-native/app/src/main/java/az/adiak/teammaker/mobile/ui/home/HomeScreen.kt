package az.adiak.teammaker.mobile.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import az.adiak.teammaker.mobile.data.Profile
import az.adiak.teammaker.mobile.data.Snapshot
import az.adiak.teammaker.mobile.data.gainSince
import az.adiak.teammaker.mobile.data.weekBars
import az.adiak.teammaker.mobile.i18n.I18n
import az.adiak.teammaker.mobile.ui.components.AdiakCard
import az.adiak.teammaker.mobile.ui.components.CapacityBar
import az.adiak.teammaker.mobile.ui.components.EmptyBlock
import az.adiak.teammaker.mobile.util.Avatar
import az.adiak.teammaker.mobile.ui.components.MiniBars
import az.adiak.teammaker.mobile.ui.components.Pill
import az.adiak.teammaker.mobile.ui.components.PrimaryButton
import az.adiak.teammaker.mobile.ui.components.SectionHeader
import az.adiak.teammaker.mobile.ui.components.StatTile
import az.adiak.teammaker.mobile.ui.theme.Adiak
import az.adiak.teammaker.mobile.ui.theme.AdiakRadius

@Composable
fun HomeScreen(
    snapshot: Snapshot,
    activeClass: String?,
    refreshing: Boolean,
    offline: Boolean,
    unreadCount: Int,
    onRefresh: () -> Unit,
    onOpenGroups: () -> Unit,
    onOpenNotes: () -> Unit,
    onCreateGroup: () -> Unit,
) {
    val colors = Adiak.colors
    val cohort = remember(snapshot, activeClass) { cohortOf(snapshot, activeClass) }
    val me = snapshot.me
    val rank = cohort.count { it.points > me.points } + 1
    val average = if (cohort.isEmpty()) 0 else cohort.sumOf { it.points } / cohort.size
    val group = snapshot.groups.firstOrNull { it.id == me.groupId }
    val members = if (group != null) snapshot.profiles.filter { it.groupId == group.id } else emptyList()
    val week = remember(snapshot.pointEvents, me.id) { snapshot.weekBars() }
    val gained = remember(snapshot.pointEvents, me.id) { snapshot.gainSince() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.linearGradient(colors.gradientCanvas))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Avatar(me.name, me.avatar, size = 44.dp)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(
                    text = I18n.t("Welcome, {name}", "name" to me.name.substringBefore(" ")),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = activeClass?.let { I18n.t("Class") + " " + it } ?: "",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.secondary,
                )
            }
            if (refreshing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = colors.primaryFill,
                )
            } else {
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Filled.Refresh, contentDescription = I18n.t("Points"), tint = colors.primaryText)
                }
            }
            Box {
                IconButton(onClick = onOpenNotes) {
                    Icon(
                        Icons.Filled.Notifications,
                        contentDescription = I18n.t("Notifications"),
                        tint = colors.primaryText,
                    )
                }
                if (unreadCount > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 6.dp, end = 6.dp)
                            .size(18.dp)
                            .background(colors.danger, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (unreadCount > 9) "9+" else unreadCount.toString(),
                            color = colors.onPrimary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }

        HeroPointsCard(
            points = me.points,
            rank = rank,
            total = cohort.size,
            offline = offline,
        )

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            StatTile(
                label = I18n.t("Class rank"),
                value = "#$rank",
                modifier = Modifier.weight(1f),
                accent = colors.primaryText,
            )
            StatTile(
                label = I18n.t("Avg points"),
                value = average.toString(),
                modifier = Modifier.weight(1f),
            )
            StatTile(
                label = I18n.t("Points"),
                value = me.points.toString(),
                modifier = Modifier.weight(1f),
            )
        }

        AdiakCard(onClick = onOpenGroups) {
            if (group != null) {
                Column {
                    Text(
                        text = I18n.t("You're in {g}", "g" to group.name),
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.text,
                    )
                    Text(
                        text = I18n.t("{a}/{b} members", "a" to members.size.toString(), "b" to group.capacity.toString()),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.secondary,
                    )
                }
                if (group.hostId == me.id) {
                    Spacer(Modifier.height(6.dp))
                    Pill(text = I18n.t("you are the host"))
                }
                Spacer(Modifier.height(10.dp))
                CapacityBar(taken = members.size, capacity = group.capacity)
                if (members.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        members.take(6).forEach { m -> Avatar(m.name, m.avatar, size = 30.dp) }
                        if (members.size > 6) {
                            Text(
                                text = "+${members.size - 6}",
                                color = colors.secondary,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(start = 2.dp),
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = I18n.t("You're idle"),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.text,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = I18n.t("Open a group and send a join request, create your own, or wait for an invitation."),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.secondary,
                )
                Spacer(Modifier.height(12.dp))
                PrimaryButton(text = I18n.t("New group"), onClick = onCreateGroup)
            }
        }

        SectionHeader(title = I18n.t("Points this week"))
        AdiakCard {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = "+$gained",
                    style = MaterialTheme.typography.displayLarge,
                    fontSize = 30.sp,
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
            Spacer(Modifier.height(8.dp))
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

        SectionHeader(title = I18n.t("Class podium"))
        Podium(cohort = cohort, meId = me.id)

        SectionHeader(title = I18n.t("Medals"))
        AdiakCard {
            val tags = snapshot.myTags
            if (tags.isEmpty()) {
                EmptyBlock(
                    title = I18n.t("No tags yet"),
                    body = I18n.t("Earn your first point"),
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    tags.forEach { tag ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .background(colors.chipBg, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(tag.emoji, fontSize = 16.sp)
                            }
                            Column(Modifier.padding(start = 10.dp)) {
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
                        }
                    }
                }
            }
        }

        TextButton(onClick = onOpenGroups, modifier = Modifier.fillMaxWidth()) {
            Text(I18n.t("Groups"), color = colors.primaryText)
        }
        Spacer(Modifier.height(16.dp))
    }
}

fun cohortOf(snapshot: Snapshot, activeClass: String?): List<Profile> =
    if (activeClass == null) snapshot.profiles else snapshot.profiles.filter { it.classTag == activeClass }

@Composable
private fun HeroPointsCard(points: Int, rank: Int, total: Int, offline: Boolean) {
    val colors = Adiak.colors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.linearGradient(colors.gradientBrand),
                RoundedCornerShape(AdiakRadius.card.dp),
            )
            .padding(18.dp),
    ) {
        Column {
            Text(
                text = I18n.t("Points"),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onPrimary.copy(alpha = 0.85f),
            )
            Text(
                text = points.toString(),
                style = MaterialTheme.typography.displayLarge,
                fontSize = 40.sp,
                fontWeight = FontWeight.ExtraBold,
                color = colors.onPrimary,
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill(
                    text = "${I18n.t("Class rank")} #$rank" + if (total > 0) " / $total" else "",
                    background = colors.onPrimary.copy(alpha = 0.18f),
                    foreground = colors.onPrimary,
                )
                if (offline) {
                    Pill(
                        text = I18n.t("You are offline. Changes will not be saved."),
                        background = colors.onPrimary.copy(alpha = 0.18f),
                        foreground = colors.onPrimary,
                    )
                }
            }
        }
    }
}

@Composable
private fun Podium(cohort: List<Profile>, meId: String) {
    val colors = Adiak.colors
    val top = cohort.sortedByDescending { it.points }.take(3)
    if (top.isEmpty()) {
        EmptyBlock(title = I18n.t("Class podium"), body = I18n.t("No members yet"))
        return
    }
    AdiakCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            top.forEachIndexed { index, profile ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = listOf("🥇", "🥈", "🥉")[index],
                        fontSize = 20.sp,
                        modifier = Modifier.padding(end = 10.dp),
                    )
                    Avatar(profile.name, profile.avatar, size = 34.dp)
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        Text(
                            text = if (profile.id == meId) "${profile.name} · ${I18n.t("You")}" else profile.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = profile.points.toString(),
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.primaryText,
                    )
                }
            }
        }
    }
}
