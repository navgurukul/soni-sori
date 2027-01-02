package org.merakilearn.neugo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

    /** NeuGo's own courses: the nineteen modules, by what they teach. */
    private val neugo = listOf("neugo-induction", "digital-literacy", "data-literacy", "design", "ai-literacy").map { pack.course(it)!! }
    private fun chapters(lang: CourseLang) = neugo.flatMap { it.inLang(lang).chapters }

    @Test
    fun `the nineteen NeuGo modules are in five courses, each in one`() {
        assertEquals(listOf(4, 10, 2, 2, 1), neugo.map { it.chapters.size })
        assertEquals(listOf("google-sheets", "google-forms"), pack.course("data-literacy")!!.chapters.map { it.id })
        assertEquals(Level.entries.flatMap { it.chapterIds }.sorted(), neugo.flatMap { it.chapters }.map { it.id }.sorted())
    }

    @Test
    fun `chapter names follow the language, and app names stay as they are`() {
        fun name(lang: CourseLang, id: String) = chapters(lang).first { it.id == id }.name
        assertEquals("NeuGo में आपका स्वागत है", name(CourseLang.HINDI, "welcome"))
        assertEquals("NeuGo mein aapka swagat hai", name(CourseLang.HINGLISH, "welcome"))
        assertEquals("Google Docs", name(CourseLang.HINDI, "google-docs"))
        val heads = chapters(CourseLang.HINDI).flatMap { it.pages }.first { it.id == "google-sheets-assessment" }
            .blocks.flatMap { it.head }
        assertTrue(heads.isNotEmpty() && heads.none { it == "Column" || it == "No." })
    }

    @Test
    fun `long guides and the Google Sheets assessment are in the reader's language`() {
        fun blocks(lang: CourseLang, id: String) = chapters(lang).flatMap { it.pages }.first { it.id == id }.blocks
        fun marathi(text: String) = text.any { it in '\u0900'..'\u097F' }
        listOf("google-sheets-assessment", "induction-phase-0-macbook-exploration-guide", "google-docs-learning-resource-guide").forEach { id ->
            val blocks = blocks(CourseLang.MARATHI, id)
            // Names such as "Google Chrome" stay in English, whole sentences do not.
            assertEquals(id, emptyList<String>(), blocks.mapNotNull { it.v }.filter { !marathi(it) && it.split(" ").size > 7 })
            assertEquals(id, emptyList<String>(), blocks.flatMap { it.head }.filterNot(::marathi))
        }
        val english = blocks(CourseLang.ENGLISH, "google-sheets-assessment")
        val hinglish = Regex("\\b(hai|hain|mein|karein|banayein|aur)\\b")
        assertEquals(emptyList<String>(), (english.mapNotNull { it.v } + english.flatMap { it.cols.flatten() }).filter(hinglish::containsMatchIn))
    }

    @Test
    fun `a member's chapters are found in whichever course they are`() {
        val member = pack.memberCourse!!
        assertEquals(Level.entries.flatMap { it.chapterIds }, member.chapters.map { it.id })
        assertEquals("data-literacy", pack.courseWith("google-forms")!!.id)
        assertNull(pack.courseWith("nothing"))
        // The server may still send them as one course.
        val asOne = pack.copy(courses = listOf(Course("neugo", "NeuGo courses", "lessons", chapters = neugo.flatMap { it.chapters })))
        assertEquals(member.chapters, asOne.memberCourse!!.chapters)
        assertNull(pack.copy(courses = listOf(pack.course("python")!!)).memberCourse)
    }

    @Test
    fun `the English lesson opens our own apps`() {
        CourseLang.entries.forEach { lang ->
            val apps = chapters(lang).flatMap { it.pages }.first { it.id == "ai-tools-english-learning-and-speaking-practice" }.blocks.filter { it.t == "app" }
            assertEquals(listOf("Ella", "Grammar Power", "Word Power"), apps.map { it.v })
            assertEquals(listOf("org.navgurukul.ellatutor", "org.navgurukul.grammarpower", "org.navgurukul.wordpower"), apps.map { it.id })
            assertTrue(apps.none { it.alt.isNullOrBlank() })
        }
    }

    @Test
    fun `the NeuGo modules have their pictures in the app`() {
        val assets = listOf("src/main/assets/", "app/src/main/assets/").map(::File).first { it.exists() }
        CourseLang.entries.flatMap(::chapters).forEach { chapter ->
            val pictures = chapter.pages.flatMap { it.blocks }.filter { it.t == "img" }
            assertTrue(chapter.id, pictures.isNotEmpty())
            pictures.forEach { assertTrue(it.url, File(assets, it.url!!.removePrefix("file:///android_asset/")).exists()) }
        }
    }

    @Test
    fun `a module that asks for work ends with its assessment, in every language`() {
        CourseLang.entries.flatMap(::chapters).forEach { chapter ->
            val tasks = chapter.pages.filter { it.task }
            if (MemberPath.asksForWork(chapter.id)) {
                assertEquals(chapter.id, listOf("${chapter.id}-assessment"), tasks.map { it.id })
                assertEquals(chapter.id, chapter.pages.lastIndex, chapter.taskIndex)
            } else {
                assertTrue(chapter.id, tasks.isEmpty())
                assertEquals(-1, chapter.taskIndex)
            }
        }
        assertEquals(15, neugo.flatMap { it.pages }.count { it.task })
        assertTrue((pack.courses - neugo.toSet()).flatMap { it.pages }.none { it.task })
    }

    @Test
    fun `links in the NeuGo modules sit inside their paragraph`() {
        val linked = CourseLang.entries.flatMap(::chapters).flatMap { it.pages }.flatMap { it.blocks }.filter { it.links.isNotEmpty() }
        assertTrue(linked.isNotEmpty())
        linked.forEach { b -> b.links.forEach { assertTrue(b.v, it.s < it.e && it.e <= b.v!!.length && it.url.startsWith("http")) } }
    }

    @Test
    fun `a page keeps its id in every language, so progress survives a change of language`() {
        CourseLang.entries.forEach { lang -> assertEquals(lang.id, neugo.flatMap { it.pages }.map { it.id }, chapters(lang).flatMap { it.pages }.map { it.id }) }
    }

    @Test
    fun `all of NeuGo is in every language`() {
        (CourseLang.entries - CourseLang.ENGLISH).forEach { lang ->
            neugo.forEach {
                assertTrue(it.id, lang in it.langs() && !it.isPartial(lang))
                assertTrue(it.id, it.inLang(lang).chapters.none { chapter -> chapter == it.chapter(chapter.id) })
            }
        }
    }

    @Test
    fun `a module not written in a language yet stays in English`() {
        val digital = pack.course("digital-literacy")!!
        val some = digital.copy(translations = mapOf("hinglish" to digital.translations["hinglish"]!!.filter { it.id != "gmail" }))
        assertTrue(some.isPartial(CourseLang.HINGLISH))
        assertEquals(listOf(CourseLang.ENGLISH), some.langs("gmail"))
        assertEquals(digital.chapter("gmail"), some.inLang(CourseLang.HINGLISH).chapter("gmail"))
        // A language nothing is written in is not offered at all.
        assertEquals(listOf(CourseLang.ENGLISH), digital.copy(translations = emptyMap()).langs())
        CourseLang.entries.flatMap(::chapters).flatMap { it.pages }.forEach { assertTrue(it.id, !it.title.isNullOrBlank() && it.blocks.isNotEmpty()) }
    }

    @Test
    fun `all of Python is in every language, with the same code and the same right answers`() {
        val python = pack.course("python")!!
        CourseLang.entries.forEach { lang ->
            val pages = python.inLang(lang).pages
            assertTrue(lang.id, lang in python.langs() && !python.isPartial(lang))
            assertEquals(lang.id, python.pages.map { it.id }, pages.map { it.id })
            pages.zip(python.pages).forEach { (own, english) ->
                val at = "${lang.id} ${own.id}"
                assertEquals(at, english.code, own.code)
                assertEquals(at, english.correct, own.correct)
                assertEquals(at, english.options.map { it.id }, own.options.map { it.id })
                assertEquals(at, english.options.map { it.v.trim() }.toSet().size, own.options.map { it.v.trim() }.toSet().size)
                assertEquals(at, english.blocks.filter { it.t == "code" }, own.blocks.filter { it.t == "code" })
                (own.blocks.filter { it.links.isNotEmpty() }).forEach { b -> b.links.forEach { assertTrue(at, it.s < it.e && it.e <= b.v!!.length) } }
            }
        }
    }

    @Test
    fun `Python questions that once marked a wrong answer mark the right one`() {
        val right = mapOf(
            "s1484" to "yes", "s1573" to "['a', ['bb', 'cc', 'xx'], 'd']", "s1600" to "1,2,3,4,5,6,7", "s1705" to "10",
            "s1612" to """["w", "e", "l", "c", "o", "m", "e"]""", "s1708" to "12", "s1709" to "len(d)", "s1724" to "python",
        )
        val pages = pack.course("python")!!.pages.associateBy { it.id }
        right.forEach { (id, answer) ->
            val page = pages.getValue(id)
            assertEquals(id, answer, page.options.first { it.id == page.correct.single() }.v.trim())
        }
    }

    @Test
    fun `all of Typing is in every language, with the same pages and the same keys to practise`() {
        val typing = pack.course("typing")!!
        CourseLang.entries.forEach { lang ->
            val pages = typing.inLang(lang).pages
            assertTrue(lang.id, lang in typing.langs() && !typing.isPartial(lang))
            assertEquals(lang.id, typing.pages.map { it.id to it.keys }, pages.map { it.id to it.keys })
            pages.forEach { assertTrue("${lang.id} ${it.id}", !it.title.isNullOrBlank() && it.blocks.isNotEmpty()) }
            if (lang != CourseLang.ENGLISH) {
                pages.zip(typing.pages).forEach { (own, english) -> assertTrue("${lang.id} ${own.id}", own.blocks != english.blocks) }
            }
        }
    }

    @Test
    fun `typing lessons keep a space between a key and the word beside it`() {
        // The words once ran together, as in "use ofkeysfandj".
        val glued = Regex("[a-z]keys|keys[a-z0-9;]|keqys")
        pack.course("typing")!!.pages.flatMap { it.blocks }.forEach { assertTrue(it.v, !glued.containsMatchIn(it.v!!)) }
    }
}
