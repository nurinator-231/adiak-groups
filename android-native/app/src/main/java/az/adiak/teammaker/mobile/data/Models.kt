package az.adiak.teammaker.mobile.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/*
 * Shapes mirror the Supabase rows the web client reads (assets/js/app/core.js, TBL map).
 * The native client is read-mostly here: every write goes through an existing RPC.
 */

@Serializable
data class AuthSession(
    @SerialName("access_token") val accessToken: String,
    @SerialName("refresh_token") val refreshToken: String,
    @SerialName("expires_in") val expiresIn: Long = 3600,
    val user: AuthUser? = null,
)

@Serializable
data class AuthUser(
    val id: String,
    val email: String? = null,
    @SerialName("user_metadata") val userMetadata: JsonObject? = null,
)

@Serializable
data class Profile(
    val id: String,
    val name: String = "",
    val avatar: String? = null,
    val points: Int = 0,
    @SerialName("group_id") val groupId: Long? = null,
    @SerialName("is_admin") val isAdmin: Boolean = false,
    val perms: List<String> = emptyList(),
    val role: String = "student",
    @SerialName("class_tag") val classTag: String? = null,
)

@Serializable
data class Group(
    val id: Long,
    val name: String = "",
    val capacity: Int = 0,
    @SerialName("host_id") val hostId: String? = null,
    @SerialName("class_tag") val classTag: String? = null,
)

@Serializable
data class PointEvent(
    val id: Long = 0,
    @SerialName("user_id") val userId: String = "",
    val amount: Int = 0,
    val kind: String = "",
    @SerialName("created_at") val createdAt: String? = null,
)

@Serializable
data class Tag(
    val id: Long,
    val name: String = "",
    val emoji: String = "",
    val color: String = "#7959D6",
    val descr: String = "",
    val reward: Int = 0,
    val rule: String = "manual",
    @SerialName("rule_n") val ruleN: Int = 0,
)

@Serializable
data class UserTag(
    @SerialName("user_id") val userId: String = "",
    @SerialName("tag_id") val tagId: Long = 0,
    val source: String = "manual",
)

@Serializable
data class JoinRequest(
    val id: Long,
    @SerialName("user_id") val userId: String = "",
    @SerialName("group_id") val groupId: Long = 0,
    val stage: String = "pending",
)

@Serializable
data class Classroom(
    val tag: String,
    val title: String = "",
)

/** `my_access` RPC payload (supabase migration 20261109100050). */
@Serializable
data class MyAccess(
    val uid: String = "",
    val role: String = "student",
    val owner: Boolean = false,
    val admin: Boolean = false,
    val perms: List<String> = emptyList(),
    @SerialName("class") val classTag: String? = null,
    val group: Long? = null,
    val teaches: List<ClassRole> = emptyList(),
    val leads: List<ClassRole> = emptyList(),
)

@Serializable
data class ClassRole(
    val tag: String = "",
    val title: String = "",
    val perms: List<String> = emptyList(),
)

/** One consistent view of everything the student screens need. */
data class Snapshot(
    val me: Profile,
    val access: MyAccess?,
    val profiles: List<Profile> = emptyList(),
    val groups: List<Group> = emptyList(),
    val pointEvents: List<PointEvent> = emptyList(),
    val tags: List<Tag> = emptyList(),
    val userTags: List<UserTag> = emptyList(),
    val requests: List<JoinRequest> = emptyList(),
    val maxGroups: Int = 6,
) {
    val myGroup: Group? get() = groups.firstOrNull { it.id == me.groupId }
    val myTags: List<Tag>
        get() {
            val ids = userTags.filter { it.userId == me.id }.map { it.tagId }.toSet()
            return tags.filter { it.id in ids }
        }
    val classmates: List<Profile>
        get() = if (me.classTag == null) profiles else profiles.filter { it.classTag == me.classTag }

    /** Rank inside the student's class (1 = best). */
    val classRank: Int
        get() {
            val better = classmates.count { it.points > me.points }
            return better + 1
        }

    val classSize: Int get() = classmates.size

    /** Mean points of the class, used for the progress note on Home. */
    val classAverage: Int
        get() {
            if (classmates.isEmpty()) return 0
            return classmates.sumOf { it.points } / classmates.size
        }
}

/** Cold-start cache payload; the web client keeps the same idea in localStorage. */
@Serializable
data class SnapshotDto(
    val me: Profile,
    val access: MyAccess? = null,
    val profiles: List<Profile> = emptyList(),
    val groups: List<Group> = emptyList(),
    val pointEvents: List<PointEvent> = emptyList(),
    val tags: List<Tag> = emptyList(),
    val userTags: List<UserTag> = emptyList(),
    val requests: List<JoinRequest> = emptyList(),
    val maxGroups: Int = 6,
    val savedAt: Long = 0,
)

fun Snapshot.toDto(savedAt: Long = System.currentTimeMillis()) = SnapshotDto(
    me = me,
    access = access,
    profiles = profiles,
    groups = groups,
    pointEvents = pointEvents.take(300),
    tags = tags,
    userTags = userTags,
    requests = requests,
    maxGroups = maxGroups,
    savedAt = savedAt,
)

fun SnapshotDto.toSnapshot() = Snapshot(
    me = me,
    access = access,
    profiles = profiles,
    groups = groups,
    pointEvents = pointEvents,
    tags = tags,
    userTags = userTags,
    requests = requests,
    maxGroups = maxGroups,
)
