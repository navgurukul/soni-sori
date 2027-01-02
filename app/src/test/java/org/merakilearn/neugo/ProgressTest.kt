package org.merakilearn.neugo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressTest {

    private fun page(id: String) = Page(id = id, type = "lesson", title = id)
    private val one = Chapter("c1", "One", listOf(page("a"), page("b")))
    private val two = Chapter("c2", "Two", listOf(page("c"), page("d")))
    private val course = Course(id = "x", name = "X", kind = "lessons", chapters = listOf(one, two))

    @Test
    fun `a new learner starts at the first page of the first chapter`() {
        val p = Progress(emptySet())
        assertEquals(0, p.percent(course))
        assertEquals(one, p.nextChapter(course))
        assertEquals(0, p.resumeIndex(one))
        assertFalse(p.isDone(one))
    }

    @Test
    fun `a chapter resumes at its first page not done`() {
        assertEquals(1, Progress(setOf("a")).resumeIndex(one))
        assertEquals(0, Progress(setOf("b")).resumeIndex(one))
    }

    @Test
    fun `percent counts pages, and the next chapter is the first unfinished one`() {
        val p = Progress(setOf("a", "b", "c"))
        assertEquals(75, p.percent(course))
        assertTrue(p.isDone(one))
        assertEquals(two, p.nextChapter(course))
    }

    @Test
    fun `a finished course has no next chapter and a finished chapter reopens at its start`() {
        val p = Progress(setOf("a", "b", "c", "d"))
        assertEquals(100, p.percent(course))
        assertNull(p.nextChapter(course))
        assertEquals(0, p.resumeIndex(two))
    }

    @Test
    fun `pages from elsewhere and an empty course do not break the numbers`() {
        assertEquals(0, Progress(setOf("zzz")).percent(course))
        val empty = Course(id = "e", name = "E", kind = "app")
        assertEquals(0, Progress(setOf("a")).percent(empty))
        assertNull(Progress(emptySet()).nextChapter(empty))
        assertFalse(Progress(emptySet()).isDone(Chapter("c0", "Empty", emptyList())))
    }

    private fun lessons(id: String, vararg pages: String) =
        Course(id = id, name = id, kind = "lessons", chapters = listOf(Chapter("$id-c", id, pages.map(::page))))
    private val first = lessons("first", "f1", "f2")
    private val inApp = Course(id = "in-app", name = "In app", kind = "app")
    private val third = lessons("third", "t1")
    private val all = listOf(first, inApp, third)

    @Test
    fun `a course is finished when every page is done, and a course with no pages never is`() {
        assertFalse(Progress(setOf("f1")).isDone(first))
        assertTrue(Progress(setOf("f1", "f2")).isDone(first))
        assertFalse(Progress(setOf("f1", "f2")).isDone(inApp))
    }

    @Test
    fun `the next course is the one below with lessons here, passing over a course that opens an app`() {
        assertEquals(third, Progress(setOf("f1", "f2")).nextCourse(all, first))
    }

    @Test
    fun `after the last course, the next is one from the top that is not finished`() {
        assertEquals(first, Progress(setOf("t1")).nextCourse(all, third))
    }

    @Test
    fun `there is no next course when every course with lessons is finished`() {
        assertNull(Progress(setOf("f1", "f2", "t1")).nextCourse(all, third))
        assertNull(Progress(emptySet()).nextCourse(all, lessons("not-in-the-list", "z")))
    }
}
