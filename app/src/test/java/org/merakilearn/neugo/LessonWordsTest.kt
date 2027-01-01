package org.merakilearn.neugo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The fixed words of the lesson pages: every language has all of them, and they fill in the same way. */
class LessonWordsTest {

    private val slot = Regex("""%\d\$[sd]""")

    /** The strings of one strings.xml, by name, as the app would show them. */
    private fun strings(folder: String): Map<String, String> {
        val file = listOf("src/main/res/$folder/strings.xml", "app/src/main/res/$folder/strings.xml").map(::File).first { it.exists() }
        return Regex("""<string name="(\w+)">(.*?)</string>""").findAll(file.readText())
            .associate { it.groupValues[1] to it.groupValues[2].replace("\\'", "'") }
    }

    @Test
    fun `every language has every word`() {
        CourseLang.entries.forEach { assertEquals("keys of ${it.id}", LessonWords.english.keys, LessonWords.of(it).keys) }
    }

    @Test
    fun `no word is empty`() {
        CourseLang.entries.forEach { lang -> LessonWords.of(lang).forEach { (key, text) -> assertTrue("${lang.id} $key", text.isNotBlank()) } }
    }

    @Test
    fun `every language fills in the same things`() {
        LessonWords.english.forEach { (key, text) ->
            val want = slot.findAll(text).map { it.value }.toSortedSet()
            CourseLang.entries.forEach { assertEquals("${it.id} $key", want, slot.findAll(LessonWords.of(it).getValue(key)).map { s -> s.value }.toSortedSet()) }
        }
    }

    @Test
    fun `English and Hindi are the same as in the app's strings`() {
        val english = strings("values")
        val hindi = strings("values-hi")
        LessonWords.english.forEach { (key, text) -> assertEquals(key, english[key], text) }
        LessonWords.hindi.forEach { (key, text) -> assertEquals(key, hindi[key], text) }
    }

    @Test
    fun `Hinglish is in English letters, and Hindi and Marathi are not`() {
        val devanagari = Regex("[\\u0900-\\u097F]")
        LessonWords.hinglish.forEach { (key, text) -> assertFalse(key, devanagari.containsMatchIn(text)) }
        listOf(LessonWords.hindi, LessonWords.marathi).forEach { it.forEach { (key, text) -> assertTrue(key, devanagari.containsMatchIn(text)) } }
    }

    @Test
    fun `the page count reads in the order of each language`() {
        assertEquals("Python · 2 of 30", LessonWords.text(LessonWords.english, "neugo_page_of", "Python", 2, 30))
        assertEquals("Python · 30 में से 2", LessonWords.text(LessonWords.hindi, "neugo_page_of", "Python", 2, 30))
        assertEquals("Python · 30 पैकी 2", LessonWords.text(LessonWords.marathi, "neugo_page_of", "Python", 2, 30))
        assertEquals("Python · 30 mein se 2", LessonWords.text(LessonWords.hinglish, "neugo_page_of", "Python", 2, 30))
    }
}
