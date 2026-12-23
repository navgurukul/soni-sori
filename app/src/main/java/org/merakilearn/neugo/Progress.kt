package org.merakilearn.neugo

import android.content.Context

/**
 * What a learner has finished, worked out from the set of page ids they have done.
 * Plain Kotlin, no Android: the rules are tested in ProgressTest.
 */
class Progress(val done: Set<String>) {

    fun isDone(page: Page) = page.id in done

    fun doneIn(chapter: Chapter) = chapter.pages.count { it.id in done }

    fun isDone(chapter: Chapter) = chapter.pages.isNotEmpty() && doneIn(chapter) == chapter.pages.size

    /** Where to open a chapter: its first page not done yet, or the start once all are done. */
    fun resumeIndex(chapter: Chapter): Int = chapter.pages.indexOfFirst { it.id !in done }.coerceAtLeast(0)

    /** The chapter to go on with: the first one not finished. Null when the course is finished or empty. */
    fun nextChapter(course: Course): Chapter? = course.chapters.firstOrNull { !isDone(it) }

    /** 0 to 100, by pages. */
    fun percent(course: Course): Int {
        val pages = course.pages
        if (pages.isEmpty()) return 0
        return pages.count { it.id in done } * 100 / pages.size
    }
}

/** Progress is kept on the phone, with no sign-in (PRD 6.1). */
class ProgressStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("neugo_progress", Context.MODE_PRIVATE)

    fun read() = Progress(prefs.getStringSet(KEY_DONE, emptySet())!!.toSet())

    fun markDone(pageId: String): Progress {
        val next = read().done + pageId
        prefs.edit().putStringSet(KEY_DONE, next).apply()
        return Progress(next)
    }

    private companion object {
        // Never rename: learners' progress is stored under this key.
        const val KEY_DONE = "done_page_ids"
    }
}
