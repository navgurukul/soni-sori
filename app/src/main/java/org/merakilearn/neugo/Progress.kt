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

    /** Every page of the course is done. A course with no pages here, such as one that opens another app, never is. */
    fun isDone(course: Course) = course.pages.isNotEmpty() && course.pages.all { it.id in done }

    /**
     * The course to offer when [after] is finished: the next one in the list that has lessons here and
     * is not finished, looking below it first and then from the top. Null when there is none.
     */
    fun nextCourse(courses: List<Course>, after: Course): Course? {
        val at = courses.indexOfFirst { it.id == after.id }
        if (at < 0) return null
        return (courses.drop(at + 1) + courses.take(at)).firstOrNull { it.pages.isNotEmpty() && !isDone(it) }
    }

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

    fun markDone(pageId: String) = markDone(listOf(pageId))

    // Locked: the website's answer can come while the learner finishes a page.
    fun markDone(pageIds: Collection<String>): Progress = synchronized(Lock) {
        val next = read().done + pageIds
        prefs.edit().putStringSet(KEY_DONE, next).apply()
        Progress(next)
    }

    /**
     * Two members can share a phone. When another [account] signs in, the pages of the shared course
     * ([pageIds]) are put away for the last one and theirs are brought back. What was read before
     * anyone signed in goes to the first who does. Other courses stay as they are.
     */
    fun switchTo(account: String, pageIds: Set<String>): Progress = synchronized(Lock) {
        val last = prefs.getString(KEY_ACCOUNT, null)
        val now = read()
        if (last == account) return now
        val edit = prefs.edit().putString(KEY_ACCOUNT, account)
        if (last == null) {
            edit.apply()
            return now
        }
        val next = (now.done - pageIds) + prefs.getStringSet(KEY_AWAY + account, emptySet())!!
        edit.putStringSet(KEY_AWAY + last, now.done intersect pageIds).remove(KEY_AWAY + account).putStringSet(KEY_DONE, next).apply()
        return Progress(next)
    }

    /** Forgets what [account] has read, when they delete their account. Others who share the phone keep theirs. */
    fun forget(account: String) = synchronized(Lock) {
        val edit = prefs.edit().remove(KEY_AWAY + account)
        val last = prefs.getString(KEY_ACCOUNT, null)
        if (last == null || last == account) edit.remove(KEY_DONE).remove(KEY_ACCOUNT)
        edit.commit()
    }

    private companion object Lock {
        // Never rename: learners' progress is stored under this key.
        const val KEY_DONE = "done_page_ids"
        const val KEY_ACCOUNT = "account"
        const val KEY_AWAY = "done_page_ids_"
    }
}
