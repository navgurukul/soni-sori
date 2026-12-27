package org.merakilearn.neugo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    @Test
    fun `NeuGo's nineteen modules are there, in order, with their pictures in the app`() {
        val neugo = pack.course("neugo")!!
        assertEquals(19, neugo.chapters.size)
        assertEquals("welcome", neugo.chapters.first().id)
        assertEquals("ai-tools", neugo.chapters.last().id)
        val assets = listOf("src/main/assets/", "app/src/main/assets/").map(::File).first { it.exists() }
        CourseLang.entries.flatMap { neugo.inLang(it).chapters }.forEach { chapter ->
            val pictures = chapter.pages.flatMap { it.blocks }.filter { it.t == "img" }
            assertTrue(chapter.id, pictures.isNotEmpty())
            pictures.forEach { assertTrue(it.url, File(assets, it.url!!.removePrefix("file:///android_asset/")).exists()) }
        }
    }

    @Test
    fun `a module that asks for work ends with its assessment, in every language`() {
        val neugo = pack.course("neugo")!!
        CourseLang.entries.flatMap { neugo.inLang(it).chapters }.forEach { chapter ->
            val tasks = chapter.pages.filter { it.task }
            if (MemberPath.asksForWork(chapter.id)) {
                assertEquals(chapter.id, listOf("${chapter.id}-assessment"), tasks.map { it.id })
                assertEquals(chapter.id, chapter.pages.lastIndex, chapter.taskIndex)
            } else {
                assertTrue(chapter.id, tasks.isEmpty())
                assertEquals(-1, chapter.taskIndex)
            }
        }
        assertEquals(15, neugo.pages.count { it.task })
        assertTrue(pack.courses.filter { it.id != "neugo" }.flatMap { it.pages }.none { it.task })
    }

    @Test
    fun `links in the NeuGo modules sit inside their paragraph`() {
        val linked = CourseLang.entries.flatMap { pack.course("neugo")!!.inLang(it).pages }.flatMap { it.blocks }.filter { it.links.isNotEmpty() }
        assertTrue(linked.isNotEmpty())
        linked.forEach { b -> b.links.forEach { assertTrue(b.v, it.s < it.e && it.e <= b.v!!.length && it.url.startsWith("http")) } }
    }

    @Test
    fun `a page keeps its id in every language, so progress survives a change of language`() {
        val neugo = pack.course("neugo")!!
        CourseLang.entries.forEach { lang -> assertEquals(lang.id, neugo.pages.map { it.id }, neugo.inLang(lang).pages.map { it.id }) }
    }

    @Test
    fun `all of NeuGo is in Marathi, and what is not in Hinglish yet stays in English`() {
        val neugo = pack.course("neugo")!!
        assertFalse(neugo.isPartial(CourseLang.MARATHI))
        assertTrue(neugo.isPartial(CourseLang.HINGLISH))
        assertEquals(CourseLang.entries.toList(), neugo.langs("induction"))
        assertEquals(listOf(CourseLang.ENGLISH, CourseLang.MARATHI), neugo.langs("gmail"))
        assertEquals(neugo.chapter("gmail"), neugo.inLang(CourseLang.HINGLISH).chapter("gmail"))
        CourseLang.entries.flatMap { neugo.inLang(it).pages }.forEach { assertTrue(it.id, !it.title.isNullOrBlank() && it.blocks.isNotEmpty()) }
    }

    @Test
    fun `Python and Typing are in English only, so they offer no choice of language`() {
        listOf("python", "typing").forEach { assertEquals(listOf(CourseLang.ENGLISH), pack.course(it)!!.langs()) }
    }
}
