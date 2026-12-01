package az.adiak.teammaker.mobile.data

import az.adiak.teammaker.mobile.i18n.I18n
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive

/**
 * One row of `notifications` served by the `notes_list` RPC
 * (supabase/migrations/20261109100000_adiak10_foundation.sql).
 */
@Serializable
data class Note(
    val id: Long = 0,
    val kind: String = "",
    val params: JsonObject = JsonObject(emptyMap()),
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("read_at") val readAt: String? = null,
    val target: JsonObject? = null,
) {
    val unread: Boolean get() = readAt == null
}

data class NoteText(val title: String, val body: String)

/** Kind table copied from assets/js/app/pres.js (NK). */
private val KINDS: Map<String, Pair<String, String>> = mapOf(
    "pres.opened" to ("New presentation: {title}" to "Open it to see your team workspace."),
    "pres.team_added" to ("Your team takes part in {title}" to ""),
    "pres.draw" to ("Draw result: you present #{pos} of {n}" to "{title}"),
    "pres.redraw" to ("New draw (round {round}): you present #{pos}" to "{title}"),
    "pres.redraw_needed" to ("Team list changed: a new draw is needed" to "{title}"),
    "pres.order_submitted" to ("{team} submitted its speaking order" to "Review and approve it."),
    "pres.order_approved" to ("Speaking order saved" to "{title}"),
    "pres.order_returned" to ("Speaking order reopened" to "{note}"),
    "pres.order_reopened" to ("{who} left: choose positions again" to "{title}"),
    "pres.order_review" to ("{team}: approved order needs review" to "{who} left the team."),
    "pres.final_submitted" to ("{team} chose final version {v}" to "{file}"),
    "pres.final_approved" to ("Final presentation selected (v{v})" to "{title}"),
    "pres.final_returned" to ("Final version returned for corrections" to "{note}"),
    "pres.topics" to ("Topic list published: {title}" to "Choose your presentation topic."),
    "pres.topic_released" to ("Your topic was released" to "{topic} · {title}"),
    "pres.task_assigned" to ("New task: {task}" to "{title}"),
    "pres.announce" to ("Announcement: {title}" to "{text}"),
    "pres.due_changed" to ("Deadline changed: {title}" to "Check the new deadline."),
    "pres.rem24" to ("Final presentation due in 24 hours" to "{title}"),
    "pres.rem2" to ("Final presentation due in 2 hours" to "{title}"),
    "pres.live_now" to ("Your team is presenting now" to "{title}"),
    "pres.next_up" to ("Your team is up next" to "{title}"),
    "pres.scores" to ("Feedback published" to "{title}"),
    "group.teacher" to ("You supervise {group}" to "You can follow the group chat."),
    "req.new" to ("{nm} wants to join {g}" to "Open Requests"),
    "req.voting" to ("Vote opened for {nm}" to "Cast your vote in Requests"),
    "req.voting_mine" to ("Members are voting on your request" to "{g}"),
    "req.approved_host" to ("Majority approved {nm}" to "Your final decision is needed"),
    "req.approved_mine" to ("Members approved your request" to "Waiting for the host's final decision"),
    "req.declined" to ("Your join request was closed" to "{g}"),
    "inv.new" to ("{g} invited you!" to "Open Requests to accept"),
    "kick.vote" to ("Kick vote for {nm}" to "Cast your vote in Requests"),
    "points.add" to ("+{n} points!" to "Your total is now {total}"),
    "tag.new" to ("New tag! {emoji} {name}" to ""),
    "group.joined" to ("You joined {g}" to "Welcome to the group!"),
    "group.member_joined" to ("{nm} joined your group" to ""),
    "group.removed" to ("You are no longer in {g}" to ""),
    "chat.mention" to ("{nm} mentioned you" to "{text}"),
    "class.announce" to ("{title}" to "{text}"),
    "class.assignment" to ("New assignment: {title}" to "Open it to see the details."),
    "class.assignment_due" to ("Deadline changed: {title}" to "Check the new deadline."),
    "class.submission" to ("New submission: {title}" to "{who}"),
    "class.review_accept" to ("Accepted: {title}" to "{note}"),
    "class.review_changes" to ("Changes requested: {title}" to "{note}"),
    "class.issue" to ("Class issue reported: {title}" to ""),
    "class.issue_update" to ("Your report was updated: {title}" to "{status}"),
)

/** Every source sentence a note can show; the i18n test checks they all resolve. */
val noteTextKeys: List<String>
    get() = KINDS.values
        .flatMap { listOf(it.first, it.second) }
        .filter { it.isNotBlank() }
        .filterNot { isPlaceholderOnly(it) }

/**
 * A key made only of `{placeholders}` (optionally joined by spaces or dashes) has nothing
 * to translate on its own; its text is the value of another key.
 *
 * Parsed by hand on purpose: the regex form of this check compiled on the JVM but threw
 * `PatternSyntaxException` inside Android's ICU regex engine at class-init time.
 */
private fun isPlaceholderOnly(text: String): Boolean {
    var i = 0
    var found = false
    while (i < text.length) {
        val c = text[i]
        if (c == '{') {
            val end = text.indexOf('}', i)
            if (end < 0) return false
            i = end + 1
            found = true
        } else if (c.isWhitespace() || c == '·' || c == '—' || c == '–' || c == '-') {
            i++
        } else {
            return false
        }
    }
    return found
}

/** Title/body in the current language, placeholders filled from `params`. */
fun noteText(note: Note): NoteText {
    val (titleKey, bodyKey) = KINDS[note.kind] ?: (note.kind to "")
    return NoteText(I18n.t(titleKey, *note.params.pairs()), I18n.t(bodyKey, *note.params.pairs()))
}

private fun JsonObject.pairs(): Array<Pair<String, String>> = entries
    .mapNotNull { (key, value) ->
        val text = when (value) {
            is JsonPrimitive -> value.content
            else -> value.toString()
        }
        key to text
    }
    .toTypedArray()

/** Deep-link target of a note, e.g. `{"k":"chat","ch":"g:3"}`; null when it has none. */
fun Note.targetKind(): String? = target?.get("k")?.jsonPrimitive?.content
fun Note.targetId(): String? = target?.get("id")?.jsonPrimitive?.content
