package org.merakilearn.neugo

import android.content.Context

/** What the phone remembers about the "Rate on Play" card. */
data class RateState(
    /** How many times the app has been opened. */
    val opens: Int = 0,
    /** How many times the learner said "Not now". */
    val dismissals: Int = 0,
    /** [opens] at the last "Not now". */
    val opensAtDismissal: Int = 0,
    /** True once the learner tapped "Rate on Play". */
    val rated: Boolean = false,
)

/**
 * When the small "Rate on Play" card may show (PRD 6.5).
 *
 * Only after the app has really been used: opened a few times and a few pages finished.
 * "Not now" hides it for a few more opens. After two "Not now", or one tap on "Rate on Play",
 * it never shows again. Plain Kotlin, tested in RateRuleTest.
 */
object RateRule {
    const val OPENS_NEEDED = 3
    const val PAGES_NEEDED = 2
    const val OPENS_TO_WAIT = 3
    const val MAX_DISMISSALS = 2

    fun shouldShow(state: RateState, pagesDone: Int): Boolean = when {
        state.rated -> false
        state.dismissals >= MAX_DISMISSALS -> false
        state.opens < OPENS_NEEDED || pagesDone < PAGES_NEEDED -> false
        state.dismissals > 0 -> state.opens - state.opensAtDismissal >= OPENS_TO_WAIT
        else -> true
    }

    fun opened(state: RateState) = state.copy(opens = state.opens + 1)
    fun dismissed(state: RateState) = state.copy(dismissals = state.dismissals + 1, opensAtDismissal = state.opens)
    fun rated(state: RateState) = state.copy(rated = true)
}

/** Kept on the phone only. */
class RateStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("neugo_rate", Context.MODE_PRIVATE)

    fun read() = RateState(
        opens = prefs.getInt("opens", 0),
        dismissals = prefs.getInt("dismissals", 0),
        opensAtDismissal = prefs.getInt("opens_at_dismissal", 0),
        rated = prefs.getBoolean("rated", false),
    )

    fun update(change: (RateState) -> RateState): RateState {
        val next = change(read())
        prefs.edit().putInt("opens", next.opens).putInt("dismissals", next.dismissals)
            .putInt("opens_at_dismissal", next.opensAtDismissal).putBoolean("rated", next.rated).apply()
        return next
    }
}
