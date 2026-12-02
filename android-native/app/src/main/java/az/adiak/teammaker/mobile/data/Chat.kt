package az.adiak.teammaker.mobile.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Chat contract mirrored from the web client (`assets/js/app/core.js`, `pages.js`) and the
 * SQL functions it calls. The native app never invents a channel name: the server validates
 * every one of them in `_chan_ok`, and an unknown prefix is rejected with "Invalid chat".
 */
@Serializable
data class Message(
    val id: Long,
    val channel: String,
    val sender: String? = null,
    val body: String = "",
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("file_path") val filePath: String? = null,
    @SerialName("file_name") val fileName: String? = null,
    @SerialName("file_type") val fileType: String? = null,
    @SerialName("file_size") val fileSize: Int? = null,
    @SerialName("class_tag") val classTag: String? = null,
    @SerialName("edited_at") val editedAt: String? = null,
    val deleted: Boolean = false,
    @SerialName("reply_to") val replyTo: Long? = null,
) {
    val isSticker: Boolean get() = fileType == "sticker"
    val isImage: Boolean get() = fileType?.startsWith("image/") == true
    val hasFile: Boolean get() = !filePath.isNullOrBlank() && !isSticker
}

@Serializable
data class Reaction(
    @SerialName("msg_id") val msgId: Long,
    @SerialName("user_id") val userId: String,
    val emoji: String,
)

@Serializable
data class ReadReceipt(
    val channel: String,
    @SerialName("user_id") val userId: String,
    @SerialName("last_read_id") val lastReadId: Long,
    @SerialName("read_at") val readAt: String? = null,
)

@Serializable
data class Sticker(
    val id: Long,
    val owner: String,
    val path: String,
    @SerialName("created_at") val createdAt: String? = null,
)

/** Channel keys used by the web client. `d:` stores the two user ids sorted (core.js dmKey). */
object Channels {
    const val ALL = "all"

    fun group(groupId: Long): String = "g:$groupId"

    fun dm(a: String, b: String): String = if (a < b) "d:$a:$b" else "d:$b:$a"

    fun isDm(channel: String): Boolean = channel.startsWith("d:")

    fun isGroup(channel: String): Boolean = channel.startsWith("g:")

    fun groupId(channel: String): Long? = channel.removePrefix("g:").toLongOrNull()

    /** The other participant of a direct chat, or null for channels that are not direct. */
    fun dmPeer(channel: String, me: String): String? {
        if (!isDm(channel)) return null
        val parts = channel.split(":")
        if (parts.size != 3) return null
        return if (parts[1] == me) parts[2] else parts[1]
    }
}

/** The palette the web client offers on long press (pages.js). */
val REACTION_PALETTE = listOf("\uD83D\uDC4D", "\u2764\uFE0F", "\uD83D\uDE02", "\uD83D\uDE2E", "\uD83D\uDE22", "\uD83D\uDE4F")
