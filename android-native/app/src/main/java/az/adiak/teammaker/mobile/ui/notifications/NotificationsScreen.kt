package az.adiak.teammaker.mobile.ui.notifications

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import az.adiak.teammaker.mobile.data.Note
import az.adiak.teammaker.mobile.data.ago
import az.adiak.teammaker.mobile.data.noteText
import az.adiak.teammaker.mobile.i18n.I18n
import az.adiak.teammaker.mobile.ui.components.AdiakCard
import az.adiak.teammaker.mobile.ui.components.EmptyBlock
import az.adiak.teammaker.mobile.ui.components.LoadingBlock
import az.adiak.teammaker.mobile.ui.theme.Adiak

/** Server notifications (web `notes_list` / `notes_read`). */
@Composable
fun NotificationsScreen(
    notes: List<Note>,
    busy: Boolean,
    onBack: () -> Unit,
    onRead: (List<Long>?) -> Unit,
) {
    val colors = Adiak.colors
    val unread = notes.count { it.unread }

    Column(
        Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 8.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Filled.ArrowBack, contentDescription = I18n.t("Back"), tint = colors.text)
            }
            Text(
                text = I18n.t("Notifications"),
                style = MaterialTheme.typography.titleLarge,
                color = colors.text,
                modifier = Modifier.weight(1f),
            )
            if (unread > 0) {
                TextButton(onClick = { onRead(null) }) {
                    Text(I18n.t("Mark all read"), color = colors.primaryText)
                }
            }
        }

        when {
            busy && notes.isEmpty() -> LoadingBlock(text = I18n.t("Loading…"))

            notes.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyBlock(title = I18n.t("No notifications yet"), body = "")
            }

            else -> LazyColumn(
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(notes, key = { it.id }) { note ->
                    val text = noteText(note)
                    AdiakCard(
                        onClick = { if (note.unread) onRead(listOf(note.id)) },
                        padding = 14.dp,
                    ) {
                        Row(verticalAlignment = Alignment.Top) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 6.dp, end = 10.dp)
                                    .size(8.dp)
                                    .background(
                                        if (note.unread) colors.primaryFill else colors.border,
                                        CircleShape,
                                    ),
                            )
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = text.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.text,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (text.body.isNotBlank()) {
                                    Text(
                                        text = text.body,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.secondary,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Text(
                                    text = ago(note.createdAt),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.secondary,
                                    modifier = Modifier.padding(top = 4.dp),
                                )
                            }
                        }
                    }
                }
                item { Box(Modifier.height(8.dp)) }
            }
        }
    }
}
