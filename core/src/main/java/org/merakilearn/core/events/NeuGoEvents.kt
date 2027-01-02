package org.merakilearn.core.events

/**
 * The anonymous events NeuGo Academy sends (PRD 6.6).
 *
 * Every event goes through here, so the names are fixed and nothing personal can ride along:
 * the only extra facts an event may carry are a course id and a chapter id from the content pack.
 * No names, emails, typed text or code.
 *
 * Lives in core so the Python and Typing modules can log too. The app sets [sink] once at start;
 * until then, and in tests, events go nowhere.
 */
object NeuGoEvents {
    const val APP_OPEN = "app_open"
    const val LESSON_COMPLETE = "lesson_complete"
    const val PYTHON_RUN = "python_run"
    const val TYPING_LESSON_COMPLETE = "typing_lesson_complete"
    const val RATE_CARD_SHOWN = "rate_card_shown"
    const val RATE_CARD_TAPPED = "rate_card_tapped"

    const val COURSE = "course"
    const val CHAPTER = "chapter"

    val names = setOf(APP_OPEN, LESSON_COMPLETE, PYTHON_RUN, TYPING_LESSON_COMPLETE, RATE_CARD_SHOWN, RATE_CARD_TAPPED)

    /** Where events go. The app points this at Firebase Analytics. */
    @Volatile
    var sink: (name: String, facts: Map<String, String>) -> Unit = { _, _ -> }

    fun log(name: String, course: String? = null, chapter: String? = null) {
        require(name in names) { "Not a NeuGo event: $name" }
        val facts = buildMap {
            course?.let { put(COURSE, it) }
            chapter?.let { put(CHAPTER, it) }
        }
        try {
            sink(name, facts)
        } catch (e: Exception) {
            // Counting must never break learning.
        }
    }
}
