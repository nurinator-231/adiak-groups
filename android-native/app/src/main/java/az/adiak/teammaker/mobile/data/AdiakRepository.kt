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
}
