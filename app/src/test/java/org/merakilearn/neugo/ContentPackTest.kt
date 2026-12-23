package org.merakilearn.neugo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Checks the content pack that ships in the app, so a broken pack fails the build, not a learner. */
class ContentPackTest {

    private val pack = ContentStore.parse(
        listOf("src/main/assets/neugo/content.json", "app/src/main/assets/neugo/content.json")
            .map(::File).first { it.exists() }.readText()
    )

    @Test
    fun `python and typing are there with their chapters`() {
        assertEquals(9, pack.course("python")!!.chapters.size)
        assertEquals(4, pack.course("typing")!!.chapters.size)
        assertEquals("Variables", pack.course("python")!!.chapter("c89")!!.name)
    }

    @Test
    fun `page ids are unique, because progress is saved by page id`() {
        val ids = pack.courses.flatMap { it.pages }.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun `every quiz has one right answer that is among its options`() {
        val quizzes = pack.courses.flatMap { it.pages }.filter { it.isQuiz }
        assertTrue(quizzes.isNotEmpty())
        quizzes.forEach { q ->
            assertTrue(q.id, !q.q.isNullOrBlank() && q.options.size >= 2)
            assertEquals(q.id, 1, q.correct.size)
            assertTrue(q.id, q.options.any { it.id == q.correct.single() })
        }
    }

    @Test
    fun `every lesson has something to read and every typing lesson has keys`() {
        pack.courses.flatMap { it.pages }.filter { !it.isQuiz }.forEach {
            assertTrue(it.id, !it.title.isNullOrBlank() && it.blocks.isNotEmpty())
        }
        pack.course("typing")!!.pages.forEach { assertTrue(it.id, !it.keys.isNullOrEmpty()) }
        assertEquals(" fj", pack.course("typing")!!.chapter("c20")!!.pages[1].keys)
    }

    @Test
    fun `code keeps its line breaks and has no leftover html`() {
        val code = pack.course("python")!!.pages.flatMap { it.blocks }.filter { it.t == "code" }.map { it.v!! }
        assertTrue(code.any { "\n" in it })
        assertTrue(code.none { "<br" in it })
    }

    @Test
    fun `a course in another app names the app and has no chapters`() {
        val gp = pack.course("grammar-power")!!
        assertTrue(gp.opensApp)
        assertEquals("org.navgurukul.grammarpower", gp.appPackage)
        assertTrue(gp.chapters.isEmpty())
    }

    @Test
    fun `Python examples can be run and links sit inside their paragraph`() {
        val blocks = pack.course("python")!!.pages.flatMap { it.blocks }
        assertTrue(blocks.count { it.t == "code" && it.lang == "python" } > 200)
        val linked = blocks.filter { it.links.isNotEmpty() }
        assertTrue(linked.isNotEmpty())
        linked.forEach { b -> b.links.forEach { assertTrue(b.v, it.s < it.e && it.e <= b.v!!.length && it.url.startsWith("http")) } }
    }
}
