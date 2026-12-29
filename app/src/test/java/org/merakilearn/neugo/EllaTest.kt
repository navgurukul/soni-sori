package org.merakilearn.neugo

import com.squareup.moshi.Moshi
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EllaTest {

    private fun levels(json: String) = Moshi.Builder().build().adapter(EllaLevels::class.java).fromJson(json)!!
    private val minute = TimeUnit.MINUTES.toMillis(1)

    @Test
    fun `the level is the one Ella marks as current`() {
        // As GET /v1/levels answers, with the fields this app does not read left in.
        val map = levels(
            """{"levels":[
                {"number":1,"name":"First Words","goal":"g","state":"done","percent":100,"steps":[]},
                {"number":2,"name":"Everyday Talk","goal":"g","state":"current","percent":40,"steps":[{"number":1,"title":"t","skills":[]}]},
                {"number":3,"name":"Share Stories","goal":"g","state":"next","percent":0,"steps":[]},
                {"number":4,"name":"Explain Ideas","goal":"g","state":"locked","percent":0,"steps":[]}
            ]}""",
        )
        assertEquals(EllaLevel(2, 4, "Everyday Talk"), map.current)
    }

    @Test
    fun `an answer with no current level gives none`() {
        assertNull(levels("""{"levels":[{"number":1,"name":"First Words","state":"open"}]}""").current)
        assertNull(levels("{}").current)
    }

    @Test
    fun `no learner in Ella is told apart from a failure`() {
        assertEquals(EllaState.NOT_IN_ELLA, EllaRule.stateFor(404))
        listOf(400, 401, 426, 500, 503).forEach { assertEquals(EllaState.FAILED, EllaRule.stateFor(it)) }
    }

    @Test
    fun `a level is asked for again only after six hours`() {
        val asked = 1_000_000_000L
        assertFalse(EllaRule.mayAsk(EllaState.DONE, asked, asked + 5 * 60 * minute))
        assertTrue(EllaRule.mayAsk(EllaState.DONE, asked, asked + 6 * 60 * minute))
    }

    @Test
    fun `someone not in Ella yet is asked about again after fifteen minutes`() {
        val asked = 1_000_000_000L
        assertFalse(EllaRule.mayAsk(EllaState.NOT_IN_ELLA, asked, asked + 14 * minute))
        assertTrue(EllaRule.mayAsk(EllaState.NOT_IN_ELLA, asked, asked + 15 * minute))
    }

    @Test
    fun `never asked, or a clock set back, asks now`() {
        assertTrue(EllaRule.mayAsk(EllaState.WAITING, 0, 1_000_000_000L))
        assertTrue(EllaRule.mayAsk(EllaState.DONE, 2_000_000_000L, 1_000_000_000L))
    }
}
