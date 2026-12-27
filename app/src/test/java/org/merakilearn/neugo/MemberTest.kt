package org.merakilearn.neugo

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MemberTest {

    private val course = ContentStore.parse(File("src/main/assets/neugo/content.json").readText()).course("neugo")!!
    private fun read(vararg chapters: String) = Progress(chapters.flatMap { id -> course.chapter(id)!!.pages.map { it.id } }.toSet())
    private val someWork = Work("https://docs.google.com/x")

    @Test
    fun `only NeuGo and NavGurukul accounts are members`() {
        assertTrue(Member.isMember("asha@neugo.academy"))
        assertTrue(Member.isMember(" Asha@NavGurukul.org "))
        listOf(null, "", "asha@gmail.com", "@neugo.academy", "neugo.academy", "a@neugo.academy.evil.com", "a@fakeneugo.academy", "a@neugo.academy@gmail.com")
            .forEach { assertFalse("$it", Member.isMember(it)) }
    }

    @Test
    fun `a NeuGo link names the centre`() {
        val pune = Referral.parse("utm_source=neugo&utm_campaign=pune")
        assertTrue(pune.fromNeuGo)
        assertEquals(Centre.PUNE, pune.centre)
        assertEquals(Centre.IGATPURI, Referral.parse("utm_source%3Dneugo%26utm_campaign%3DIgatpuri").centre)
        assertNull(Referral.parse("utm_source=neugo&utm_campaign=delhi").centre)
    }

    @Test
    fun `other installs are not from NeuGo`() {
        listOf(null, "", "%", "utm_source=google-play&utm_medium=organic", "utm_source=other&utm_campaign=pune").forEach {
            assertFalse("$it", Referral.parse(it).fromNeuGo)
            assertNull("$it", Referral.parse(it).centre)
        }
    }

    @Test
    fun `every NeuGo chapter is in one level, in the course's order`() {
        assertEquals(course.chapters.map { it.id }, Level.entries.flatMap { it.chapterIds })
    }

    @Test
    fun `fifteen chapters ask for work`() {
        assertEquals(15, MemberPath(course, Progress(emptySet()), emptyMap()).workChapters.size)
    }

    @Test
    fun `a new member starts at Start`() {
        val path = MemberPath(course, Progress(emptySet()), emptyMap())
        assertEquals(Level.START, path.level)
        assertEquals("welcome", path.next?.id)
        assertFalse(path.nextIsWork)
    }

    @Test
    fun `reading the start chapters opens Level A, and a chapter with work needs its link too`() {
        val progress = read("welcome", "culture", "culture-activities", "induction")
        val without = MemberPath(course, progress, emptyMap())
        assertEquals(Level.A, without.level)
        assertEquals("induction", without.next?.id)
        assertTrue(without.nextIsWork)
        assertEquals(0, without.doneIn(Level.A))

        val with = MemberPath(course, progress, mapOf("induction" to someWork))
        assertEquals(1, with.doneIn(Level.A))
        assertEquals("google-workspace", with.next?.id)
        assertFalse(with.nextIsWork)
    }

    @Test
    fun `work without reading does not finish a chapter`() {
        assertEquals(0, MemberPath(course, Progress(emptySet()), mapOf("canva" to someWork)).doneIn(Level.C))
    }

    @Test
    fun `saved work counts the assessment page as read, and nothing else`() {
        val gmail = course.chapter("gmail")!!
        val lessons = Progress(gmail.pages.filter { !it.task }.map { it.id }.toSet())
        assertFalse(MemberPath(course, lessons, emptyMap()).isDone(gmail))
        assertTrue(MemberPath(course, lessons, mapOf("gmail" to someWork)).isDone(gmail))
        val oneLeft = Progress(gmail.pages.drop(1).map { it.id }.toSet())
        assertFalse(MemberPath(course, oneLeft, mapOf("gmail" to someWork)).isDone(gmail))
    }

    @Test
    fun `everything done leaves nothing next`() {
        val ids = course.chapters.map { it.id }
        val path = MemberPath(course, read(*ids.toTypedArray()), ids.associateWith { someWork })
        assertNull(path.next)
        assertEquals(Level.D, path.level)
    }

    @Test
    fun `links are cleaned, and anything else is refused`() {
        assertEquals("https://docs.google.com/document/d/a_b-1/edit?usp=sharing#h", WorkRule.cleanLink(" https://docs.google.com/document/d/a_b-1/edit?usp=sharing#h "))
        assertEquals("https://canva.com/x", WorkRule.cleanLink("canva.com/x"))
        listOf("", "my work", "hello", "ftp://a.com/x", "javascript:alert(1)", "https://", "https://localhost").forEach { assertNull(it, WorkRule.cleanLink(it)) }
    }

    @Test
    fun `the shared text has the chapter, the link and the note`() {
        assertEquals("NeuGo: Canva\nhttps://canva.com/x\nPlease check", WorkRule.shareText("Canva", Work("https://canva.com/x", "Please check")))
        assertEquals("NeuGo: Canva\nhttps://canva.com/x", WorkRule.shareText("Canva", Work("https://canva.com/x")))
    }
}
