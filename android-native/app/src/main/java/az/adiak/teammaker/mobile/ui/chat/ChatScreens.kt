package az.adiak.teammaker.mobile.ui.chat

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import az.adiak.teammaker.mobile.data.AdiakRepository
import az.adiak.teammaker.mobile.data.Message
import az.adiak.teammaker.mobile.data.Profile
import az.adiak.teammaker.mobile.data.REACTION_PALETTE
import az.adiak.teammaker.mobile.data.ago
import az.adiak.teammaker.mobile.data.clock
import az.adiak.teammaker.mobile.data.sizeText
import az.adiak.teammaker.mobile.i18n.I18n
import az.adiak.teammaker.mobile.ui.components.AdiakCard
import az.adiak.teammaker.mobile.ui.components.EmptyBlock
import az.adiak.teammaker.mobile.ui.components.LoadingBlock
import androidx.compose.material.icons.filled.Add
import az.adiak.teammaker.mobile.ui.components.adiakTextFieldColors
import az.adiak.teammaker.mobile.ui.theme.Adiak
import az.adiak.teammaker.mobile.ui.theme.AdiakRadius
import az.adiak.teammaker.mobile.ui.theme.AdiakSpace
import az.adiak.teammaker.mobile.util.ChatFiles
import az.adiak.teammaker.mobile.util.ChatImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ChatListScreen(
    state: ChatState,
    me: Profile,
    onOpen: (Conversation) -> Unit,
) {
    val colors = Adiak.colors
    var query by remember { mutableStateOf("") }
    val rows = remember(state.conversations, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) state.conversations else state.conversations.filter { it.title.lowercase().contains(q) }
    }

    Column(Modifier.fillMaxSize().background(colors.background).statusBarsPadding()) {
        Text(
            I18n.t("Chat"),
            style = MaterialTheme.typography.displayMedium,
            color = colors.text,
            modifier = Modifier.padding(start = AdiakSpace.s4.dp, end = AdiakSpace.s4.dp, top = AdiakSpace.s4.dp, bottom = AdiakSpace.s2.dp),
        )
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            placeholder = { Text(I18n.t("Search chats…")) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = colors.secondary) },
            colors = adiakTextFieldColors(),
            shape = RoundedCornerShape(AdiakRadius.control.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = AdiakSpace.s4.dp),
        )
        when {
            state.loadingList && state.conversations.isEmpty() -> LoadingBlock(I18n.t("Loading…"))
            rows.isEmpty() -> EmptyBlock(title = I18n.t("No chats match"), body = I18n.t("Say hi"))
            else -> LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = AdiakSpace.s4.dp,
                    end = AdiakSpace.s4.dp,
                    top = AdiakSpace.s3.dp,
                    bottom = AdiakSpace.s6.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(AdiakSpace.s2.dp),
            ) {
                items(rows, key = { it.channel }) { conv -> ConversationRow(conv, me, onOpen) }
            }
        }
    }
}

@Composable
private fun ConversationRow(conv: Conversation, me: Profile, onOpen: (Conversation) -> Unit) {
    val colors = Adiak.colors
    AdiakCard(onClick = { onOpen(conv) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (conv.peer != null) {
                az.adiak.teammaker.mobile.util.Avatar(conv.peer.name, conv.peer.avatar, size = 46.dp)
            } else {
                Box(
                    Modifier.size(46.dp).clip(CircleShape).background(colors.primaryLight),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(if (conv.isAll) "\uD83C\uDFEB" else "\uD83D\uDC65", style = MaterialTheme.typography.titleMedium)
                }
            }
            Spacer(Modifier.width(AdiakSpace.s3.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        conv.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(AdiakSpace.s2.dp))
                    Text(clock(conv.lastAt), style = MaterialTheme.typography.labelSmall, color = colors.secondary)
                }
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val prefix = if (conv.lastSenderId == me.id) I18n.t("You") + ": " else ""
                    Text(
                        prefix + conv.lastText,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (conv.unread > 0) {
                        Spacer(Modifier.width(AdiakSpace.s2.dp))
                        Box(
                            Modifier
                                .clip(CircleShape)
                                .background(colors.primaryFill)
                                .heightIn(min = 20.dp)
                                .padding(horizontal = 6.dp, vertical = 1.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                if (conv.unread > 99) "99+" else conv.unread.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onPrimary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ChatThreadScreen(
    vm: ChatViewModel,
    repo: AdiakRepository,
    state: ChatState,
    me: Profile,
    onBack: () -> Unit,
) {
    val thread = state.thread
    if (thread == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val colors = Adiak.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val listState = rememberLazyListState()
    var draft by remember(thread.channel) { mutableStateOf("") }
    var menuFor by remember { mutableStateOf<Message?>(null) }
    var editing by remember { mutableStateOf<Message?>(null) }
    var viewing by remember { mutableStateOf<Message?>(null) }
    var attachMenu by remember { mutableStateOf(false) }
    var stickerSheet by remember { mutableStateOf(false) }
    var pickSticker by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                val picked = withContext(Dispatchers.IO) { ChatFiles.read(context, uri) }
                if (picked == null) {
                    Toast.makeText(context, I18n.t("Files must be under 25 MB"), Toast.LENGTH_SHORT).show()
                } else if (pickSticker) {
                    pickSticker = false
                    vm.uploadSticker(picked.name, picked.mime, picked.bytes)
                } else {
                    vm.sendFile(picked.name, picked.mime, picked.bytes)
                }
            }
        }
    }

    fun openAttachment(message: Message) {
        val path = message.filePath ?: return
        scope.launch {
            val bytes = withContext(Dispatchers.IO) { repo.downloadChatFile(path) }
            if (bytes == null) {
                Toast.makeText(context, I18n.t("Something went wrong. Please try again."), Toast.LENGTH_SHORT).show()
            } else {
                ChatFiles.open(context, bytes, message.fileName ?: "file", message.fileType ?: "application/octet-stream")
            }
        }
    }

    LaunchedEffect(thread.messages.size) {
        if (thread.messages.isNotEmpty()) listState.animateScrollToItem(0)
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = AdiakSpace.s2.dp, vertical = AdiakSpace.s2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = I18n.t("Back"), tint = colors.text)
            }
            if (thread.peer != null) {
                az.adiak.teammaker.mobile.util.Avatar(thread.peer.name, thread.peer.avatar, size = 36.dp)
            } else {
                Box(
                    Modifier.size(36.dp).clip(CircleShape).background(colors.primaryLight),
                    contentAlignment = Alignment.Center,
                ) { Text(if (thread.isAll) "\uD83C\uDFEB" else "\uD83D\uDC65") }
            }
            Spacer(Modifier.width(AdiakSpace.s3.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    thread.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val subtitle = when {
                    thread.isGroup || thread.isAll ->
                        I18n.t("{a}/{b} members", "a" to thread.members.size.toString(), "b" to thread.members.size.toString())
                    else -> ago(state.lastSeen[thread.peer?.id])
                }
                if (subtitle.isNotBlank()) {
                    Text(subtitle, style = MaterialTheme.typography.labelSmall, color = colors.secondary, maxLines = 1)
                }
            }
        }

        if (thread.messages.isEmpty()) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Text(
                    I18n.t("No messages yet. Say hi!"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.secondary,
                )
            }
        } else {
            LazyColumn(
                state = listState,
                reverseLayout = true,
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(horizontal = AdiakSpace.s3.dp, vertical = AdiakSpace.s2.dp),
                verticalArrangement = Arrangement.spacedBy(AdiakSpace.s2.dp),
            ) {
                items(thread.messages.asReversed(), key = { it.id }) { m ->
                    MessageRow(
                        message = m,
                        thread = thread,
                        me = me,
                        repo = repo,
                        onLongPress = { menuFor = m },
                        onImage = { viewing = m },
                        onFile = { openAttachment(m) },
                    )
                }
            }
        }

        state.error?.let { err ->
            Text(
                err,
                style = MaterialTheme.typography.bodySmall,
                color = colors.danger,
                modifier = Modifier.fillMaxWidth().padding(horizontal = AdiakSpace.s4.dp, vertical = AdiakSpace.s1.dp),
            )
        }

        state.replyTo?.let { reply ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AdiakSpace.s4.dp)
                    .background(colors.surfaceSunken, RoundedCornerShape(AdiakRadius.control.dp))
                    .padding(start = AdiakSpace.s3.dp, end = AdiakSpace.s1.dp, top = AdiakSpace.s1.dp, bottom = AdiakSpace.s1.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        I18n.t("Reply") + " \u00b7 " + nameOf(reply, me, thread),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.primaryText,
                    )
                    Text(
                        reply.body.ifBlank { reply.fileName ?: "" },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = { vm.setReply(null) }) {
                    Icon(Icons.Filled.Close, contentDescription = I18n.t("Cancel"), tint = colors.secondary, modifier = Modifier.size(18.dp))
                }
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(horizontal = AdiakSpace.s2.dp, vertical = AdiakSpace.s2.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Box {
                IconButton(onClick = { attachMenu = true }) {
                    Icon(Icons.Filled.Add, contentDescription = I18n.t("Stickers, emoji and files"), tint = colors.primaryText)
                }
                DropdownMenu(expanded = attachMenu, onDismissRequest = { attachMenu = false }) {
                    DropdownMenuItem(
                        text = { Text(I18n.t("Photo")) },
                        onClick = { attachMenu = false; pickSticker = false; picker.launch("image/*") },
                    )
                    DropdownMenuItem(
                        text = { Text(I18n.t("File")) },
                        onClick = { attachMenu = false; pickSticker = false; picker.launch("*/*") },
                    )
                    DropdownMenuItem(
                        text = { Text(I18n.t("Stickers")) },
                        onClick = { attachMenu = false; stickerSheet = true },
                    )
                    DropdownMenuItem(
                        text = { Text(I18n.t("Add to my stickers")) },
                        onClick = { attachMenu = false; pickSticker = true; picker.launch("image/*") },
                    )
                }
            }
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                placeholder = { Text(I18n.t("Message…")) },
                colors = adiakTextFieldColors(),
                shape = RoundedCornerShape(AdiakRadius.control.dp),
                maxLines = 5,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                enabled = draft.isNotBlank() && !state.sending,
                onClick = {
                    vm.send(draft)
                    draft = ""
                },
            ) {
                Icon(
                    Icons.Filled.Send,
                    contentDescription = I18n.t("Send"),
                    tint = if (draft.isNotBlank()) colors.primaryText else colors.secondary,
                )
            }
        }
    }

    menuFor?.let { message ->
        ModalBottomSheet(onDismissRequest = { menuFor = null }) {
            MessageMenu(
                message = message,
                thread = thread,
                me = me,
                onReact = { emoji -> vm.react(message, emoji); menuFor = null },
                onReply = { vm.setReply(message); menuFor = null },
                onCopy = {
                    clipboard.setText(AnnotatedString(message.body))
                    Toast.makeText(context, I18n.t("Copied"), Toast.LENGTH_SHORT).show()
                    menuFor = null
                },
                onEdit = { editing = message; menuFor = null },
                onDelete = { vm.delete(message); menuFor = null },
                onSaveSticker = {
                    message.filePath?.removePrefix("s/")?.let(vm::addSticker)
                    menuFor = null
                },
            )
        }
    }

    if (stickerSheet) {
        ModalBottomSheet(onDismissRequest = { stickerSheet = false }) {
            Column(Modifier.fillMaxWidth().padding(AdiakSpace.s4.dp)) {
                Text(I18n.t("Stickers"), style = MaterialTheme.typography.titleMedium, color = colors.text)
                Spacer(Modifier.height(AdiakSpace.s3.dp))
                if (thread.stickers.isEmpty()) {
                    Text(I18n.t("No data yet"), style = MaterialTheme.typography.bodyMedium, color = colors.secondary)
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(AdiakSpace.s2.dp)) {
                        items(thread.stickers, key = { it.id }) { sticker ->
                            ChatImage(
                                repo = repo,
                                path = sticker.path,
                                sticker = true,
                                modifier = Modifier.size(84.dp).clickable {
                                    vm.sendSticker(sticker)
                                    stickerSheet = false
                                },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(AdiakSpace.s3.dp))
                TextButton(onClick = { stickerSheet = false; pickSticker = true; picker.launch("image/*") }) {
                    Text(I18n.t("Add to my stickers"))
                }
            }
        }
    }

    editing?.let { message ->
        var text by remember(message.id) { mutableStateOf(message.body) }
        AlertDialog(
            onDismissRequest = { editing = null },
            confirmButton = {
                TextButton(onClick = {
                    if (text.isNotBlank()) vm.edit(message, text)
                    editing = null
                }) { Text(I18n.t("Send")) }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text(I18n.t("Cancel")) } },
            title = { Text(I18n.t("Editing message")) },
            text = {
                OutlinedTextField(value = text, onValueChange = { text = it }, colors = adiakTextFieldColors())
            },
        )
    }

    viewing?.let { message ->
        Dialog(onDismissRequest = { viewing = null }) {
            Box(Modifier.fillMaxWidth().background(Color.Black, RoundedCornerShape(12.dp)).padding(4.dp)) {
                ChatImage(
                    repo = repo,
                    path = message.filePath.orEmpty(),
                    modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp),
                )
            }
        }
    }
}

@Composable
private fun MessageMenu(
    message: Message,
    thread: ChatThread,
    me: Profile,
    onReact: (String) -> Unit,
    onReply: () -> Unit,
    onCopy: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onSaveSticker: () -> Unit,
) {
    val colors = Adiak.colors
    val mine = message.sender == me.id
    val mineReaction = thread.reactions[message.id]?.firstOrNull { it.userId == me.id }?.emoji
    Column(Modifier.fillMaxWidth().padding(AdiakSpace.s4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            REACTION_PALETTE.forEach { emoji ->
                Box(
                    Modifier
                        .clip(CircleShape)
                        .background(if (mineReaction == emoji) colors.primaryLight else Color.Transparent)
                        .clickable { onReact(emoji) }
                        .padding(6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(emoji, style = MaterialTheme.typography.headlineSmall)
                }
            }
        }
        Spacer(Modifier.height(AdiakSpace.s3.dp))
        if (!message.deleted) {
            MenuRow(I18n.t("Reply"), onClick = onReply)
            if (message.body.isNotBlank()) MenuRow(I18n.t("Copy"), onClick = onCopy)
            if (mine && message.body.isNotBlank() && message.filePath == null) MenuRow(I18n.t("Edit"), onClick = onEdit)
            if (message.isSticker && !mine) MenuRow(I18n.t("Add to my stickers"), onClick = onSaveSticker)
        }
        if (mine) MenuRow(I18n.t("Delete"), danger = true, onClick = onDelete)
        Spacer(Modifier.height(AdiakSpace.s2.dp))
    }
}

@Composable
private fun MenuRow(label: String, danger: Boolean = false, onClick: () -> Unit) {
    val colors = Adiak.colors
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AdiakRadius.control.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = AdiakSpace.s3.dp, vertical = AdiakSpace.s3.dp),
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = if (danger) colors.danger else colors.text)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageRow(
    message: Message,
    thread: ChatThread,
    me: Profile,
    repo: AdiakRepository,
    onLongPress: () -> Unit,
    onImage: () -> Unit,
    onFile: () -> Unit,
) {
    val colors = Adiak.colors
    val mine = message.sender == me.id
    val system = message.sender == null
    val bubble = if (mine) colors.bubbleOutBg else colors.bubbleInBg
    val textColor = if (mine) colors.bubbleOutText else colors.bubbleInText
    val reactions = thread.reactions[message.id].orEmpty()
    val reply = message.replyTo?.let { id -> thread.messages.firstOrNull { it.id == id } }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
        Column(Modifier.widthIn(max = 300.dp), horizontalAlignment = if (mine) Alignment.End else Alignment.Start) {
            if (!mine && !system) {
                Text(
                    nameOf(message, me, thread),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.primaryText,
                    modifier = Modifier.padding(start = 4.dp, bottom = 1.dp),
                )
            }
            Column(
                Modifier
                    .clip(RoundedCornerShape(AdiakRadius.card.dp))
                    .background(if (system) colors.surfaceSunken else bubble)
                    .combinedClickable(onClick = {}, onLongClick = onLongPress)
                    .padding(horizontal = AdiakSpace.s3.dp, vertical = AdiakSpace.s2.dp),
            ) {
                if (reply != null) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(bottom = 4.dp)
                            .background(if (mine) Color(0x22FFFFFF) else colors.surfaceSunken, RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Text(
                            nameOf(reply, me, thread),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (mine) textColor else colors.primaryText,
                        )
                        Text(
                            reply.body.ifBlank { reply.fileName ?: "" },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (mine) textColor.copy(alpha = 0.85f) else colors.secondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                when {
                    message.deleted -> Text(
                        I18n.t("This message was deleted"),
                        style = MaterialTheme.typography.bodyMedium,
                        fontStyle = FontStyle.Italic,
                        color = if (mine) textColor.copy(alpha = 0.8f) else colors.secondary,
                    )
                    message.isSticker -> ChatImage(
                        repo = repo,
                        path = message.filePath.orEmpty(),
                        sticker = true,
                        modifier = Modifier.size(130.dp),
                    )
                    message.isImage -> ChatImage(
                        repo = repo,
                        path = message.filePath.orEmpty(),
                        modifier = Modifier.widthIn(max = 240.dp).heightIn(max = 260.dp).clickable { onImage() },
                    )
                    message.hasFile -> Row(
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (mine) Color(0x22FFFFFF) else colors.surfaceSunken)
                            .clickable { onFile() }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Filled.Add,
                            contentDescription = null,
                            tint = if (mine) textColor else colors.primaryText,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                message.fileName ?: I18n.t("File"),
                                style = MaterialTheme.typography.bodySmall,
                                color = textColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                sizeText(message.fileSize),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (mine) textColor.copy(alpha = 0.8f) else colors.secondary,
                            )
                        }
                    }
                }
                if (message.body.isNotBlank() && !message.deleted) {
                    Text(message.body, style = MaterialTheme.typography.bodyMedium, color = textColor)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        buildString {
                            if (message.editedAt != null) append(I18n.t("edited")).append(" \u00b7 ")
                            append(clock(message.createdAt))
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (mine) textColor.copy(alpha = 0.75f) else colors.secondary,
                    )
                    if (!message.deleted) {
                        val tick = tickOf(message, thread, me)
                        if (tick.isNotEmpty()) {
                            Spacer(Modifier.width(4.dp))
                            Text(tick, style = MaterialTheme.typography.labelSmall, color = if (mine) textColor.copy(alpha = 0.8f) else colors.secondary)
                        }
                    }
                }
            }
            if (reactions.isNotEmpty()) {
                Row(Modifier.padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    reactions.groupBy { it.emoji }.forEach { (emoji, list) ->
                        val mineHas = list.any { it.userId == me.id }
                        Row(
                            Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (mineHas) colors.primaryLight else colors.surface)
                                .border(1.dp, colors.border, RoundedCornerShape(10.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(emoji, style = MaterialTheme.typography.labelMedium)
                            if (list.size > 1) {
                                Spacer(Modifier.width(3.dp))
                                Text(list.size.toString(), style = MaterialTheme.typography.labelSmall, color = colors.secondary)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun nameOf(message: Message, me: Profile, thread: ChatThread): String {
    if (message.sender == null) return I18n.t("Chat")
    if (message.sender == me.id) return I18n.t("You")
    return thread.members.firstOrNull { it.id == message.sender }?.name ?: thread.peer?.name ?: I18n.t("Chat")
}

/** One tick = sent, two ticks = every other reader has reached this id (web `readers()`). */
private fun tickOf(message: Message, thread: ChatThread, me: Profile): String {
    if (message.sender != me.id || thread.isAll) return ""
    val readers = thread.reads.filter { it.userId != me.id && it.lastReadId >= message.id }
    return if (readers.isNotEmpty()) "\u2713\u2713" else "\u2713"
}
