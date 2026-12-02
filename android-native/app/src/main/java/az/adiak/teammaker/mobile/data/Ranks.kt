package az.adiak.teammaker.mobile.data

import az.adiak.teammaker.mobile.i18n.I18n

/**
 * Rank ladder, identical to the web client (assets/js/app/core.js: RANKS).
 * `pct` is the progress inside the current step, 100 at the last rank.
 */
data class Rank(val name: String, val pct: Int, val base: Int, val next: Int?)

private val STEPS = listOf(
    "Newcomer" to 0,
    "Speaker" to 10,
    "Orator" to 25,
    "Maestro" to 50,
)

fun rankOf(points: Int): Rank {
    val index = STEPS.indexOfLast { points >= it.second }.coerceAtLeast(0)
    val (key, base) = STEPS[index]
    val next = STEPS.getOrNull(index + 1)?.second
    val pct = if (next == null) 100 else (((points - base).toFloat() / (next - base)) * 100).toInt().coerceIn(0, 100)
    return Rank(I18n.t(key), pct, base, next)
}
