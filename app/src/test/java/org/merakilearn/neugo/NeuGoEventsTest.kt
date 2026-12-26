package org.merakilearn.neugo

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.merakilearn.core.events.NeuGoEvents

class NeuGoEventsTest {

    private val sent = mutableListOf<Pair<String, Map<String, String>>>()

    @After
    fun reset() {
        NeuGoEvents.sink = { _, _ -> }
    }

    @Test
    fun `event names fit Firebase's rules`() {
        // Firebase: up to 40 letters, digits and underscores, starting with a letter.
        NeuGoEvents.names.forEach { assertTrue(it, Regex("[a-z][a-z0-9_]{0,39}").matches(it)) }
    }

    @Test
    fun `an event carries only a course id and a chapter id`() {
        NeuGoEvents.sink = { name, facts -> sent += name to facts }
        NeuGoEvents.log(NeuGoEvents.LESSON_COMPLETE, course = "python", chapter = "c89")
        NeuGoEvents.log(NeuGoEvents.APP_OPEN)
        assertEquals(NeuGoEvents.LESSON_COMPLETE to mapOf("course" to "python", "chapter" to "c89"), sent[0])
        assertEquals(NeuGoEvents.APP_OPEN to emptyMap<String, String>(), sent[1])
    }

    @Test(expected = IllegalArgumentException::class)
    fun `an event that is not on the list is refused`() {
        NeuGoEvents.log("user_email")
    }

    @Test
    fun `a failing sink does not break the app`() {
        NeuGoEvents.sink = { _, _ -> throw IllegalStateException("no network") }
        NeuGoEvents.log(NeuGoEvents.PYTHON_RUN)
    }
}
