package org.merakilearn.neugo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import org.merakilearn.neugo.ContentRefresh.Outcome

/** The daily content check: what it keeps, what it refuses, and that a failure changes nothing. */
class ContentRefreshTest {

    private val bundledJson = listOf("src/main/assets/neugo/content.json", "app/src/main/assets/neugo/content.json")
        .map(::File).first { it.exists() }.readText()
    private val bundled = ContentStore.parse(bundledJson)
    private fun withVersion(v: Int) = bundledJson.replaceFirst("\"version\": ${bundled.version}", "\"version\": $v")
        .replaceFirst("\"version\":${bundled.version}", "\"version\":$v")

    private class Fake(val v: () -> Int, val body: () -> String) : ContentRefresh.Api {
        var contentCalls = 0
        override fun version() = v()
        override fun content(): String { contentCalls++; return body() }
    }

    private val now = 1_000 * ContentRefresh.DAY
    private var saved: String? = null
    private var asked: Long? = null
    private fun run(api: ContentRefresh.Api?, current: Int = bundled.version, lastAsked: Long = 0) =
        ContentRefresh(api) { now }.run(current, lastAsked, { saved = it }, { asked = it })

    @Test
    fun `with no address set it does nothing`() {
        assertEquals(Outcome.OFF, run(null))
        assertNull(saved); assertNull(asked)
    }

    @Test
    fun `it asks at most once a day`() {
        val api = Fake({ error("must not be called") }, { error("must not be called") })
        assertEquals(Outcome.TOO_SOON, run(api, lastAsked = now - ContentRefresh.DAY + 1))
        assertEquals(Outcome.UP_TO_DATE, run(Fake({ bundled.version }, { "" }), lastAsked = now - ContentRefresh.DAY))
    }

    @Test
    fun `a last time in the future does not stop the check`() {
        assertEquals(Outcome.UP_TO_DATE, run(Fake({ bundled.version }, { "" }), lastAsked = now + 5 * ContentRefresh.DAY))
    }

    @Test
    fun `the same version is not downloaded`() {
        val api = Fake({ bundled.version }, { error("must not be called") })
        assertEquals(Outcome.UP_TO_DATE, run(api))
        assertEquals(0, api.contentCalls); assertNull(saved); assertEquals(now, asked)
    }

    @Test
    fun `a newer good pack is kept, and the store then uses it`() {
        val newer = withVersion(bundled.version + 1)
        assertEquals(Outcome.SAVED, run(Fake({ bundled.version + 1 }, { newer })))
        assertEquals(newer, saved); assertEquals(now, asked)
        assertEquals(bundled.version + 1, ContentStore.pick(bundled, saved).version)
    }

    @Test
    fun `a pack that is not fit to show is refused`() {
        val noAnswer = withVersion(bundled.version + 1).replaceFirst(Regex("\"correct\":\\s*\\[\\s*\\d+\\s*]"), "\"correct\": []")
        assertTrue(noAnswer != withVersion(bundled.version + 1))
        assertEquals(Outcome.BAD_PACK, run(Fake({ bundled.version + 1 }, { noAnswer })))
        assertNull(saved)
        val next = bundled.version + 1
        assertEquals(Outcome.BAD_PACK, run(Fake({ next }, { """{"version": $next, "courses": []}""" })))
        assertNull(saved)
    }

    @Test
    fun `a pack older than its version call says is refused`() {
        assertEquals(Outcome.BAD_PACK, run(Fake({ bundled.version + 1 }, { bundledJson })))
        assertNull(saved)
    }

    @Test
    fun `no network, a server error or an answer that is not content changes nothing`() {
        assertEquals(Outcome.FAILED, run(Fake({ throw java.io.IOException("no network") }, { "" })))
        assertEquals(Outcome.FAILED, run(Fake({ bundled.version + 1 }, { throw java.io.IOException("HTTP 503") })))
        assertEquals(Outcome.FAILED, run(Fake({ bundled.version + 1 }, { "<html>Bad gateway</html>" })))
        assertNull(saved); assertNull(asked)
    }

    @Test
    fun `the pack that ships in the app is fit to show`() {
        assertNull(ContentCheck.problem(bundled))
    }

    @Test
    fun `a saved pack that is broken, unfit or older falls back to the one in the app`() {
        assertEquals(bundled.version, ContentStore.pick(bundled, null).version)
        assertEquals(bundled.version, ContentStore.pick(bundled, "{ not json").version)
        assertEquals(bundled.version, ContentStore.pick(bundled, """{"version": 99, "courses": []}""").version)
        assertEquals(bundled.version, ContentStore.pick(bundled, bundledJson).version)
    }
}
