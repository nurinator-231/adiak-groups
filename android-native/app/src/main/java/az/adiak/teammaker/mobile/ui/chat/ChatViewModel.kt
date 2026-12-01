package az.adiak.teammaker.mobile.ui.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import az.adiak.teammaker.mobile.data.AdiakRepository
import az.adiak.teammaker.mobile.data.AppContainer
import az.adiak.teammaker.mobile.data.Channels
import az.adiak.teammaker.mobile.data.Message
import az.adiak.teammaker.mobile.data.Profile
import az.adiak.teammaker.mobile.data.Reaction
import az.adiak.teammaker.mobile.data.ReadReceipt
import az.adiak.teammaker.mobile.data.SessionStore
import az.adiak.teammaker.mobile.data.Snapshot
import az.adiak.teammaker.mobile.data.Sticker
import az.adiak.teammaker.mobile.i18n.I18n
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** One row of the conversation list: the class channel, the group channel, or a direct chat. */
data class Conversation(
    val channel: String,
    val title: String,
    val peer: Profile? = null,
    val isGroup: Boolean = false,
    val isAll: Boolean = false,
    val lastText: String = "",
    val lastAt: String? = null,
    val unread: Int = 0,
    val lastSenderId: String? = null,
)

data class ChatThread(
    val channel: String = "",
    val title: String = "",
    val peer: Profile? = null,
    val isGroup: Boolean = false,
    val isAll: Boolean = false,
    val messages: List<Message> = emptyList(),
    val reactions: Map<Long, List<Reaction>> = emptyMap(),
    val reads: List<ReadReceipt> = emptyList(),
    val stickers: List<Sticker> = emptyList(),
    val members: List<Profile> = emptyList(),
)

data class ChatState(
    val conversations: List<Conversation> = emptyList(),
    val thread: ChatThread? = null,
    val loadingList: Boolean = false,
    val loadingThread: Boolean = false,
    val sending: Boolean = false,
    val uploading: Boolean = false,
    val error: String? = null,
    val unreadTotal: Int = 0,
    val lastSeen: Map<String, String> = emptyMap(),
    val replyTo: Message? = null,
)

/**
 * Chat state for the student app.
 *
 * The web client keeps one Supabase Realtime socket for every table (`room`). This phase
 * polls the message window instead, which keeps the contract identical for the server and
 * avoids a second, incompatible transport; the realtime socket replaces the tick later.
 */
class ChatViewModel(
    private val repo: AdiakRepository,
    private val store: SessionStore,
) : ViewModel() {

    private val _state = MutableStateFlow(ChatState())
    val state: StateFlow<ChatState> = _state.asStateFlow()

    private var snapshot: Snapshot? = null
    private var poller: Job? = null
    private var recent: List<Message> = emptyList()
    private var myReads: Map<String, Long> = emptyMap()
    private var seen: Map<String, Long> = emptyMap()

    fun bind(snapshot: Snapshot) {
        val changed = this.snapshot?.me?.id != snapshot.me.id
        this.snapshot = snapshot
        viewModelScope.launch {
            _state.value = _state.value.copy(loadingList = true)
            if (changed || recent.isEmpty()) recent = repo.recentMessages()
            myReads = repo.myReads(snapshot.me.id)
            seen = store.seen(snapshot.me.id)
            _state.value = _state.value.copy(
                conversations = build(snapshot),
                loadingList = false,
                unreadTotal = unreadTotal(snapshot),
            )
            maybePoll()
        }
    }

    /** Refreshes the conversation list (also called after the app-level refresh). */
    fun reload() {
        val s = snapshot ?: return
        viewModelScope.launch {
            recent = repo.recentMessages()
            myReads = repo.myReads(s.me.id)
            seen = store.seen(s.me.id)
            _state.value = _state.value.copy(
                conversations = build(s),
                unreadTotal = unreadTotal(s),
            )
        }
    }

    fun open(conversation: Conversation) {
        val s = snapshot ?: return
        val thread = ChatThread(
            channel = conversation.channel,
            title = conversation.title,
            peer = conversation.peer,
            isGroup = conversation.isGroup,
            isAll = conversation.isAll,
            members = membersOf(conversation),
        )
        _state.value = _state.value.copy(thread = thread, loadingThread = true, error = null)
        viewModelScope.launch {
            val history = repo.messagesLatest(conversation.channel)
            val reactions = repo.reactionsFor(history.takeLast(60).map { it.id })
            val reads = if (conversation.isAll) emptyList() else repo.reads(conversation.channel)
            val stickers = repo.stickers()
            _state.value = _state.value.copy(
                thread = thread.copy(
                    messages = history,
                    reactions = reactions.groupBy { it.msgId },
                    reads = reads,
                    stickers = stickers,
                ),
                loadingThread = false,
            )
            history.lastOrNull()?.let { markRead(conversation.channel, it.id) }
            s.me.id.let { repo.presencePing() }
            maybePoll()
        }
    }

    fun close() {
        _state.value = _state.value.copy(thread = null)
        maybePoll()
    }

    fun send(body: String) {
        val thread = _state.value.thread ?: return
        val text = body.trim()
        if (text.isEmpty()) return
        val s = snapshot ?: return
        viewModelScope.launch {
            _state.value = _state.value.copy(sending = true, error = null)
            val ok = runCatching {
                val replyingTo = _state.value.replyTo
                if (replyingTo != null) {
                    repo.sendReply(thread.channel, text, replyingTo.id, classTag(s))
                } else {
                    repo.sendMessage(thread.channel, text, classTag(s))
                }
            }
            _state.value = _state.value.copy(
                sending = false,
                error = ok.exceptionOrNull()?.let { errorText(it) },
            )
            if (ok.isSuccess) {
                _state.value = _state.value.copy(replyTo = null)
                pull(thread.channel)
                reload()
            }
        }
    }

    fun setReply(message: Message?) {
        _state.value = _state.value.copy(replyTo = message)
    }

    fun edit(message: Message, body: String) {
        val text = body.trim()
        if (text.isEmpty()) return
        viewModelScope.launch {
            val r = runCatching { repo.editMessage(message.id, text) }
            _state.value = _state.value.copy(error = r.exceptionOrNull()?.let { errorText(it) })
            if (r.isSuccess) pull(message.channel)
        }
    }

    fun delete(message: Message) {
        viewModelScope.launch {
            val r = runCatching { repo.deleteMessage(message.id) }
            _state.value = _state.value.copy(error = r.exceptionOrNull()?.let { errorText(it) })
            if (r.isSuccess) pull(message.channel)
        }
    }

    fun react(message: Message, emoji: String) {
        val thread = _state.value.thread ?: return
        val me = snapshot?.me?.id ?: return
        // Optimistic, like the web client: the server call rolls it back on failure.
        val current = _state.value.thread?.reactions ?: emptyMap()
        val mine = current[message.id]?.firstOrNull { it.userId == me }
        val list = (current[message.id] ?: emptyList()).toMutableList()
        list.removeAll { it.userId == me }
        val removing = mine?.emoji == emoji
        if (!removing) list.add(Reaction(message.id, me, emoji))
        _state.value = _state.value.copy(
            thread = thread.copy(reactions = current + (message.id to list)),
        )
        viewModelScope.launch {
            val r = runCatching { repo.toggleReaction(message.id, emoji) }
            if (r.isFailure) {
                _state.value = _state.value.copy(
                    thread = thread.copy(reactions = current),
                    error = errorText(r.exceptionOrNull()!!),
                )
            }
        }
    }

    /** Uploads a picked file/image and posts it as a message (web `send_file`). */
    fun sendFile(name: String, mime: String, bytes: ByteArray, caption: String? = null) {
        val thread = _state.value.thread ?: return
        val s = snapshot ?: return
        viewModelScope.launch {
            _state.value = _state.value.copy(uploading = true, error = null)
            val r = runCatching {
                val path = repo.uploadChatFile(s.me.id, name, bytes, mime)
                repo.sendFile(thread.channel, path, name, mime, bytes.size, caption, classTag(s))
            }
            _state.value = _state.value.copy(uploading = false, error = r.exceptionOrNull()?.let { errorText(it) })
            if (r.isSuccess) {
                pull(thread.channel)
                reload()
            }
        }
    }

    fun sendSticker(sticker: Sticker) {
        val thread = _state.value.thread ?: return
        val s = snapshot ?: return
        viewModelScope.launch {
            val r = runCatching { repo.sendSticker(thread.channel, sticker.id, classTag(s)) }
            _state.value = _state.value.copy(error = r.exceptionOrNull()?.let { errorText(it) })
            if (r.isSuccess) {
                pull(thread.channel)
                reload()
            }
        }
    }

    /** Adds a picture to my own sticker collection (web "Add to my stickers"). */
    fun addSticker(path: String) {
        viewModelScope.launch {
            val r = runCatching { repo.addSticker(path) }
            if (r.isSuccess) {
                val stickers = repo.stickers()
                _state.value = _state.value.copy(thread = _state.value.thread?.copy(stickers = stickers))
            } else {
                _state.value = _state.value.copy(error = r.exceptionOrNull()?.let { errorText(it) })
            }
        }
    }

    fun uploadSticker(name: String, mime: String, bytes: ByteArray) {
        val s = snapshot ?: return
        viewModelScope.launch {
            _state.value = _state.value.copy(uploading = true)
            val r = runCatching {
                val path = repo.uploadSticker(s.me.id, bytes, mime)
                repo.addSticker(path)
            }
            val stickers = if (r.isSuccess) repo.stickers() else _state.value.thread?.stickers ?: emptyList()
            _state.value = _state.value.copy(
                uploading = false,
                error = r.exceptionOrNull()?.let { errorText(it) },
                thread = _state.value.thread?.copy(stickers = stickers),
            )
        }
    }

    fun clearError() {
        _state.value = _state.value.copy(error = null)
    }

    /** Polls the open thread (and the list) while the chat is on screen. */
    private fun maybePoll() {
        if (poller?.isActive == true) return
        if (_state.value.thread == null) {
            poller = null
            return
        }
        poller = viewModelScope.launch {
            while (isActive) {
                delay(POLL_MS)
                val channel = _state.value.thread?.channel ?: break
                pull(channel)
                recent = repo.recentMessages()
                snapshot?.let { s ->
                    myReads = repo.myReads(s.me.id)
                    _state.value = _state.value.copy(
                        conversations = build(s),
                        unreadTotal = unreadTotal(s),
                    )
                }
            }
        }
    }

    private suspend fun pull(channel: String) {
        val thread = _state.value.thread ?: return
        if (thread.channel != channel) return
        // The newest page is re-read instead of only appending ids past the last one, so
        // edits and deletes made by other members show up on the next poll as well.
        val latest = repo.messagesLatest(channel, 80)
        val merged = (thread.messages + latest)
            .associateBy { it.id }
            .values
            .sortedBy { it.id }
            .takeLast(300)
        val reactions = repo.reactionsFor(merged.takeLast(60).map { it.id })
        val reads = if (thread.isAll) emptyList() else repo.reads(channel)
        _state.value = _state.value.copy(
            thread = thread.copy(
                messages = merged,
                reactions = reactions.groupBy { it.msgId },
                reads = reads,
            ),
        )
        merged.lastOrNull()?.let { markRead(channel, it.id) }
    }

    private fun markRead(channel: String, id: Long) {
        val uid = snapshot?.me?.id ?: return
        viewModelScope.launch {
            if (channel != Channels.ALL) repo.markRead(channel, id)
            store.markSeen(uid, channel, id)
            seen = seen + (channel to maxOf(seen[channel] ?: 0L, id))
            myReads = myReads + (channel to id)
            snapshot?.let { s ->
                _state.value = _state.value.copy(
                    conversations = build(s),
                    unreadTotal = unreadTotal(s),
                )
            }
        }
    }

    private fun classTag(s: Snapshot): String? = s.me.classTag

    private fun membersOf(conversation: Conversation): List<Profile> {
        val s = snapshot ?: return emptyList()
        return when {
            conversation.isAll -> s.classmates
            conversation.isGroup -> conversation.channel.let { ch ->
                val gid = Channels.groupId(ch)
                s.profiles.filter { it.groupId != null && it.groupId == gid }
            }
            else -> listOfNotNull(conversation.peer)
        }
    }

    private fun unreadTotal(s: Snapshot): Int = build(s).sumOf { it.unread }

    private fun build(s: Snapshot): List<Conversation> {
        val me = s.me
        val lastByChannel = recent.groupBy { it.channel }.mapValues { it.value.maxByOrNull { m -> m.id }!! }
        val items = mutableListOf<Conversation>()

        fun preview(m: Message): String = when {
            m.deleted -> I18n.t("This message was deleted")
            m.fileType == "sticker" -> I18n.t("Stickers, emoji and files")
            m.body.isNotBlank() -> m.body
            m.fileName != null -> m.fileName ?: ""
            else -> ""
        }

        fun add(channel: String, title: String, peer: Profile? = null, isGroup: Boolean = false, isAll: Boolean = false) {
            val last = lastByChannel[channel]
            val read = if (isAll) (seen[channel] ?: 0L) else (myReads[channel] ?: 0L)
            val unread = recent.count { it.channel == channel && it.id > read && it.sender != me.id }
            items += Conversation(
                channel = channel,
                title = title,
                peer = peer,
                isGroup = isGroup,
                isAll = isAll,
                lastText = last?.let(::preview)
                    ?: when {
                        isAll -> I18n.t("All students")
                        isGroup -> I18n.t("Only my group")
                        else -> I18n.t("Say hi")
                    },
                lastAt = last?.createdAt,
                unread = unread,
                lastSenderId = last?.sender,
            )
        }

        add(Channels.ALL, I18n.t("Everyone"), isAll = true)
        me.groupId?.let { gid ->
            val group = s.groups.firstOrNull { it.id == gid }
            add(Channels.group(gid), group?.name ?: I18n.t("Team"), isGroup = true)
        }
        s.profiles
            .filter { it.id != me.id }
            .sortedBy { it.name.lowercase() }
            .forEach { p -> add(Channels.dm(me.id, p.id), p.name, peer = p) }

        return items.sortedWith(
            compareBy<Conversation> { when { it.isAll -> 0; it.isGroup -> 1; else -> 2 } }
                .thenByDescending { it.lastAt ?: "" }
                .thenBy { it.title.lowercase() },
        )
    }

    private fun errorText(e: Throwable): String = az.adiak.teammaker.mobile.i18n.errorText(e)

    companion object {
        private const val POLL_MS = 2500L
    }
}

class ChatViewModelFactory(private val container: AppContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = ChatViewModel(container.repo, container.store) as T
}
