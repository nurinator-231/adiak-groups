package az.adiak.teammaker.mobile.data

/**
 * Bare student IDs are turned into an email the same way the web client's
 * `normId()` does (assets/js/app/main.js), so both clients sign in alike.
 */
fun normalizeId(raw: String): String {
    val v = raw.trim().lowercase()
    return if (v.contains("@")) v else "$v@classroom.app"
}
