package az.adiak.teammaker.mobile.data

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * Read/write gateway for the student app.
 *
 * Every write is an existing RPC from the web client (no new server surface),
 * and every read uses the same select lists as assets/js/app/core.js.
 */
class AdiakRepository(
    private val api: SupabaseApi,
    private val store: SessionStore,
) {

    suspend fun deviceSessionId(): String = store.deviceSessionId()

    /** Single-device rule: registers this install as the active session. */
    suspend fun claimSession(sid: String) {
        api.rpc("claim_session", buildJsonObject { put("s", sid) })
    }

    /** True when another device took over the account (web `kickedOut()`). */
    suspend fun wasKicked(uid: String, sid: String): Boolean {
        val raw = runCatching { api.select("sessions", "sid", eq = mapOf("user_id" to uid)) }.getOrNull() ?: return false
        val rows = runCatching { api.json.parseToJsonElement(raw).jsonArray }.getOrNull() ?: return false
        val sids = rows.mapNotNull { runCatching { it.jsonObject["sid"]?.jsonPrimitive?.content }.getOrNull() }
        return sids.isNotEmpty() && sid !in sids
    }

    suspend fun myAccess(): MyAccess? = runCatching {
        val raw = api.rpc("my_access")
        if (raw.isBlank() || raw == "null") null else api.json.decodeFromString<MyAccess>(raw)
    }.getOrNull()

    suspend fun classChoices(): List<Classroom> = runCatching {
        api.json.decodeFromString<List<Classroom>>(api.rpc("class_choices"))
    }.getOrDefault(emptyList())

    suspend fun staffClasses(): List<Classroom> = runCatching {
        api.json.decodeFromString<List<Classroom>>(api.rpc("staff_classes"))
    }.getOrDefault(emptyList())

    suspend fun setMyClassTag(tag: String) {
        api.rpc("set_my_class_tag", buildJsonObject { put("t", tag) })
    }

    suspend fun setMyPasswordCopy(password: String) {
        runCatching { api.rpc("set_my_password_copy", buildJsonObject { put("pw", password) }) }
    }

    suspend fun requestJoin(groupId: Long) {
        api.rpc("request_join", buildJsonObject { put("g", groupId) })
    }

    suspend fun cancelRequest(groupId: Long) {
        api.rpc("cancel_request", buildJsonObject { put("g", groupId) })
    }

    suspend fun leaveGroup() {
        api.rpc("leave_group")
    }

    suspend fun createGroup(name: String, capacity: Int) {
        api.rpc(
            "create_group",
            buildJsonObject {
                put("nm", name)
                put("cap", capacity)
            },
        )
    }

    /** Display name / avatar (web `update_me(nm, av)`); null leaves the field untouched. */
    suspend fun updateMe(name: String? = null, avatar: String? = null) {
        api.rpc(
            "update_me",
            buildJsonObject {
                put("nm", name?.let(::JsonPrimitive) ?: JsonNull)
                put("av", avatar?.let(::JsonPrimitive) ?: JsonNull)
            },
        )
    }

    /** Notifications panel (web `notes_list`). */
    suspend fun notes(limit: Int = 60): List<Note> = runCatching {
        api.json.decodeFromString<List<Note>>(
            api.rpc("notes_list", buildJsonObject { put("lim", limit) }),
        )
    }.getOrDefault(emptyList())

    /** Marks every unread note (ids = null) or only [ids] as read; returns the updated count. */
    suspend fun markNotesRead(ids: List<Long>? = null): Int = runCatching {
        val body = buildJsonObject {
            put("ids", if (ids == null) JsonNull else JsonArray(ids.map(::JsonPrimitive)))
        }
        api.rpc("notes_read", body).trim().toIntOrNull() ?: 0
    }.getOrDefault(0)

    suspend fun changeMyPassword(current: String, next: String): Boolean {
        val raw = api.rpc(
            "change_my_password",
            buildJsonObject {
                put("cur", current)
                put("pw", next)
            },
        )
        return raw.trim().trim('"') == "ok"
    }

    /** Full refresh, one query per table exactly like the web `refresh(force)`. */
    suspend fun loadSnapshot(uid: String, access: MyAccess?): Snapshot = coroutineScope {
        val profiles = async { fetchList<Profile>("profiles", "id,name,avatar,points,group_id,is_admin,perms,role,class_tag") }
        val groups = async { fetchList<Group>("groups", "*", order = "id") }
        val points = async { fetchList<PointEvent>("point_events", "*", order = "id", ascending = false, limit = 500) }
        val tags = async { fetchList<Tag>("tags", "*", order = "id") }
        val userTags = async { fetchList<UserTag>("user_tags", "*") }
        val requests = async { fetchList<JoinRequest>("requests", "*") }
        val settings = async { fetchMaxGroups() }

        val me = profiles.await().firstOrNull { it.id == uid }
            ?: throw ApiException(404, "profile", "profile row not found")

        Snapshot(
            me = me,
            access = access,
            profiles = profiles.await(),
            groups = groups.await(),
            pointEvents = points.await(),
            tags = tags.await(),
            userTags = userTags.await(),
            requests = requests.await(),
            maxGroups = settings.await(),
        )
    }

    private suspend inline fun <reified T> fetchList(
        table: String,
        select: String,
        order: String? = null,
        ascending: Boolean = true,
        limit: Int? = null,
    ): List<T> {
        return runCatching {
            val raw = api.select(table, select, order = order, ascending = ascending, limit = limit)
            api.json.decodeFromString<List<T>>(raw)
        }.getOrDefault(emptyList())
    }

    private suspend fun fetchMaxGroups(): Int {
        val raw = runCatching { api.select("app_settings", "key,value", eq = mapOf("key" to "max_groups")) }.getOrNull()
            ?: return 6
        val rows = runCatching { api.json.parseToJsonElement(raw).jsonArray }.getOrNull() ?: return 6
        val value = rows.firstOrNull()?.let { row -> (row as? JsonObject)?.get("value") }
        return value?.jsonPrimitive?.content?.toIntOrNull() ?: 6
    }

    suspend fun saveSnapshot(uid: String, snapshot: Snapshot) {
        runCatching {
            store.saveSnapshot(uid, api.json.encodeToString(SnapshotDto.serializer(), snapshot.toDto()))
        }
    }

    suspend fun cachedSnapshot(uid: String): Snapshot? = runCatching {
        store.loadSnapshot(uid)?.let { api.json.decodeFromString(SnapshotDto.serializer(), it).toSnapshot() }
    }.getOrNull()

    // ---------- chat ----------

    /** Latest [limit] messages of a channel (oldest first, ready for a chat list). */
    suspend fun messagesLatest(channel: String, limit: Int = 120): List<Message> = runCatching {
        val raw = api.select("messages", "*", order = "id", ascending = false, limit = limit, eq = mapOf("channel" to channel))
        api.json.decodeFromString<List<Message>>(raw).reversed()
    }.getOrDefault(emptyList())

    /** Messages newer than [afterId], oldest first — the polling step. */
    suspend fun messagesAfter(channel: String, afterId: Long): List<Message> = runCatching {
        val raw = api.select(
            "messages",
            "*",
            order = "id",
            ascending = true,
            eq = mapOf("channel" to channel),
            filters = listOf("id" to "gt.$afterId"),
        )
        api.json.decodeFromString<List<Message>>(raw)
    }.getOrDefault(emptyList())

    suspend fun reactionsFor(msgIds: List<Long>): List<Reaction> {
        if (msgIds.isEmpty()) return emptyList()
        return runCatching {
            val raw = api.select(
                "msg_reactions",
                "*",
                limit = 3000,
                filters = listOf("msg_id" to "in.(${msgIds.joinToString(",")})"),
            )
            api.json.decodeFromString<List<Reaction>>(raw)
        }.getOrDefault(emptyList())
    }

    suspend fun reads(channel: String): List<ReadReceipt> = runCatching {
        api.json.decodeFromString<List<ReadReceipt>>(
            api.select("message_reads", "channel,user_id,last_read_id,read_at", eq = mapOf("channel" to channel)),
        )
    }.getOrDefault(emptyList())

    /** My own receipts across channels, used for the unread badges in the chat list. */
    suspend fun myReads(uid: String): Map<String, Long> = runCatching {
        val raw = api.select(
            "message_reads",
            "channel,user_id,last_read_id",
            limit = 500,
            eq = mapOf("user_id" to uid),
        )
        api.json.decodeFromString<List<ReadReceipt>>(raw).associate { it.channel to it.lastReadId }
    }.getOrDefault(emptyMap())

    /**
     * Newest message id per channel for the conversation list. PostgREST has no GROUP BY,
     * so this mirrors the web client: it loads the newest page and keeps the last row per channel.
     */
    suspend fun recentMessages(limit: Int = 300): List<Message> = runCatching {
        val raw = api.select("messages", "id,channel,sender,body,created_at,file_type,deleted", order = "id", ascending = false, limit = limit)
        api.json.decodeFromString<List<Message>>(raw)
    }.getOrDefault(emptyList())

    suspend fun lastSeen(): Map<String, String> = runCatching {
        val raw = api.select("user_presence", "user_id,last_seen_at", limit = 2000)
        api.json.decodeFromString<List<UserPresence>>(raw).associate { it.userId to it.lastSeenAt }
    }.getOrDefault(emptyMap())

    suspend fun presencePing(active: Boolean = true) {
        runCatching { api.rpc("presence_ping", buildJsonObject { put("active", active) }) }
    }

    suspend fun presenceBye() {
        runCatching { api.rpc("presence_bye") }
    }

    suspend fun sendMessage(channel: String, body: String, classTag: String? = null) {
        api.rpc(
            "send_message",
            buildJsonObject {
                put("ch", channel)
                put("body", body)
                put("cls", classTag?.let(::JsonPrimitive) ?: JsonNull)
            },
        )
    }

    suspend fun sendReply(channel: String, body: String, replyTo: Long, classTag: String? = null) {
        api.rpc(
            "send_reply",
            buildJsonObject {
                put("ch", channel)
                put("body", body)
                put("rep", JsonPrimitive(replyTo))
                put("cls", classTag?.let(::JsonPrimitive) ?: JsonNull)
            },
        )
    }

    suspend fun editMessage(id: Long, body: String) {
        api.rpc(
            "edit_message",
            buildJsonObject {
                put("mid", JsonPrimitive(id))
                put("b", body)
            },
        )
    }

    suspend fun deleteMessage(id: Long) {
        api.rpc("delete_message", buildJsonObject { put("mid", JsonPrimitive(id)) })
    }

    suspend fun toggleReaction(id: Long, emoji: String) {
        api.rpc(
            "toggle_reaction",
            buildJsonObject {
                put("mid", JsonPrimitive(id))
                put("e", emoji)
            },
        )
    }

    /** Read receipt for [channel] up to (and including) [messageId]. `all` has no receipts. */
    suspend fun markRead(channel: String, messageId: Long) {
        runCatching {
            api.rpc(
                "mark_read",
                buildJsonObject {
                    put("ch", channel)
                    put("mid", JsonPrimitive(messageId))
                },
            )
        }
    }

    /** Uploads to the `chat-files` bucket under this user's own folder (the RPC checks the prefix). */
    suspend fun uploadChatFile(uid: String, name: String, bytes: ByteArray, mime: String): String {
        val safe = name.replace(Regex("[^A-Za-z0-9._-]"), "_").takeLast(60)
        val path = "$uid/${System.currentTimeMillis()}-$safe"
        api.upload("chat-files", path, bytes, mime)
        return path
    }

    suspend fun sendFile(
        channel: String,
        path: String,
        name: String,
        mime: String,
        size: Int,
        caption: String?,
        classTag: String? = null,
    ) {
        api.rpc(
            "send_file",
            buildJsonObject {
                put("ch", channel)
                put("path", path)
                put("fname", name)
                put("ftype", mime)
                put("fsize", JsonPrimitive(size))
                put("caption", caption?.let(::JsonPrimitive) ?: JsonNull)
            },
        )
    }

    suspend fun downloadChatFile(path: String): ByteArray? = runCatching { api.download("chat-files", path) }.getOrNull()

    suspend fun stickers(): List<Sticker> = runCatching {
        api.json.decodeFromString<List<Sticker>>(api.select("stickers", "*", order = "id", ascending = false))
    }.getOrDefault(emptyList())

    suspend fun uploadSticker(uid: String, bytes: ByteArray, mime: String): String {
        val ext = mime.substringAfter('/', "png").take(5)
        val path = "$uid/${System.currentTimeMillis()}.$ext"
        api.upload("stickers", path, bytes, mime)
        return path
    }

    suspend fun sendSticker(channel: String, stickerId: Long, classTag: String? = null) {
        api.rpc(
            "send_sticker",
            buildJsonObject {
                put("ch", channel)
                put("sid", JsonPrimitive(stickerId))
                put("cls", classTag?.let(::JsonPrimitive) ?: JsonNull)
            },
        )
    }

    suspend fun addSticker(path: String) {
        // Web: add_sticker(pth) after the upload; the RPC checks the object exists in the bucket.
        api.rpc("add_sticker", buildJsonObject { put("pth", path) })
    }

    suspend fun downloadSticker(path: String): ByteArray? = runCatching { api.download("stickers", path) }.getOrNull()
}

@kotlinx.serialization.Serializable
data class UserPresence(
    @kotlinx.serialization.SerialName("user_id") val userId: String,
    @kotlinx.serialization.SerialName("last_seen_at") val lastSeenAt: String,
)
