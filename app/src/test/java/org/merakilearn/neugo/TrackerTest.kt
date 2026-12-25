package org.merakilearn.neugo

import com.squareup.moshi.Moshi
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackerTest {

    private val course = ContentStore.parse(File("src/main/assets/neugo/content.json").readText()).course("neugo")!!
    private val nothing = TrackerUpdate(emptyList(), emptyList())
    private val link = "https://docs.google.com/x"
    private fun read(vararg chapters: String) = Progress(chapters.flatMap { id -> course.chapter(id)!!.pages.map { it.id } }.toSet())
    private fun done(slug: String, url: String = "", feedback: String = "") = TrackerModule(slug, "completed", TrackerAttempt(url, "", feedback))

    @Test
    fun `only what the website lacks is sent`() {
        val mine = MemberData(work = mapOf("canva" to Work(link, "hi"), "gmail" to Work(link)), unsent = setOf("canva"), siteDone = setOf("welcome"))
        val update = mine.toSend(course, read("welcome", "culture", "gmail", "zoho"))
        assertEquals(listOf("culture"), update.read)
        assertEquals(listOf(TrackerWork("canva", link, "hi")), update.work)
        assertTrue(MemberData().toSend(course, Progress(emptySet())).isEmpty)
    }

    @Test
    fun `half a chapter is not sent as read`() {
        assertTrue(MemberData().toSend(course, Progress(setOf(course.chapter("welcome")!!.pages.first().id))).isEmpty)
    }

    @Test
    fun `the website's progress shows in the app`() {
        val site = TrackerProgress("Pune", listOf(done("welcome"), done("canva", link, "Good"), TrackerModule("zoho", "locked")))
        val mine = MemberData().merged(nothing, site)
        assertEquals(setOf("welcome", "canva"), mine.siteDone)
        assertEquals(Work(link), mine.work["canva"])
        assertEquals("Good", mine.feedback["canva"])
        assertEquals(Centre.PUNE, mine.siteCentre)
        val path = MemberPath(course, Progress(emptySet()), mine.work, mine.siteDone)
        assertEquals(1, path.doneIn(Level.START))
        assertEquals("culture", path.next?.id)
    }

    @Test
    fun `sent work is settled, and refused work waits`() {
        val mine = MemberData(work = mapOf("canva" to Work(link), "zoho" to Work(link)), unsent = setOf("canva", "zoho"))
        val site = TrackerProgress(null, listOf(done("canva", link)), listOf(TrackerRefused("zoho")))
        val next = mine.merged(mine.toSend(course, Progress(emptySet())), site)
        assertEquals(setOf("zoho"), next.unsent)
        assertEquals(mine.work, next.work)
    }

    @Test
    fun `work changed while sending is kept and sent next time`() {
        val sent = MemberData(work = mapOf("canva" to Work(link)), unsent = setOf("canva")).toSend(course, Progress(emptySet()))
        val changed = MemberData(work = mapOf("canva" to Work("https://canva.com/new")), unsent = setOf("canva"))
        val next = changed.merged(sent, TrackerProgress(null, listOf(done("canva", link, "On the old one"))))
        assertEquals("https://canva.com/new", next.work["canva"]?.link)
        assertEquals(setOf("canva"), next.unsent)
        assertTrue(next.feedback.isEmpty())
    }

    @Test
    fun `a newer link from the website replaces the phone's`() {
        val mine = MemberData(work = mapOf("canva" to Work(link)))
        assertEquals("https://canva.com/new", mine.merged(nothing, TrackerProgress(null, listOf(done("canva", "https://canva.com/new")))).work["canva"]?.link)
    }

    @Test
    fun `the website's answer is read, with fields the app does not know`() {
        val json = """{"success":true,"data":{"skillLevel":"","completed":1,"total":19,"campus":"","modules":[
            {"slug":"welcome","state":"completed","completedBy":"level","attempt":null},
            {"slug":"canva","state":"completed","attempt":{"attemptNumber":1,"submissionUrl":"$link","note":"","feedback":""}}]}}"""
        val data = Moshi.Builder().build().adapter(TrackerReply::class.java).fromJson(json)!!.data
        assertEquals(link, data.modules[1].attempt?.submissionUrl)
    }

    @Test
    fun `each answer has its state`() {
        assertEquals(SyncState.SIGN_IN_AGAIN, TrackerApi.stateFor(401))
        assertEquals(SyncState.NOT_ON_SITE, TrackerApi.stateFor(404))
        assertEquals(SyncState.NOT_ON_SITE, TrackerApi.stateFor(403))
        assertEquals(SyncState.FAILED, TrackerApi.stateFor(503))
    }

    @Test
    fun `each account has its own file, without the email in its name`() {
        assertEquals(MemberStore.accountKey("Asha@neugo.academy "), MemberStore.accountKey("asha@neugo.academy"))
        assertNotEquals(MemberStore.accountKey("asha@neugo.academy"), MemberStore.accountKey("ravi@neugo.academy"))
    }

    @Test
    fun `the website is not asked again too soon`() {
        val minute = 60_000L
        val last = 1_000 * minute
        assertTrue(SyncRule.mayAsk(SyncState.WAITING, 0, last))
        assertFalse(SyncRule.mayAsk(SyncState.DONE, last, last + 14 * minute))
        assertTrue(SyncRule.mayAsk(SyncState.DONE, last, last + 15 * minute))
        assertTrue("clock set back", SyncRule.mayAsk(SyncState.DONE, last, last - minute))
    }

    @Test
    fun `waiting work is always sent, but an unknown account is left alone for hours`() {
        val minute = 60_000L
        val last = 1_000 * minute
        assertTrue(SyncRule.maySend(SyncState.DONE, last, last + minute))
        assertTrue(SyncRule.maySend(SyncState.FAILED, last, last + minute))
        assertFalse(SyncRule.maySend(SyncState.NOT_ON_SITE, last, last + 60 * minute))
        assertTrue(SyncRule.maySend(SyncState.NOT_ON_SITE, last, last + 360 * minute))
    }
}
