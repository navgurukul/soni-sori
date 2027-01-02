package org.merakilearn.neugo

import com.squareup.moshi.Moshi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EllaTest {

    private fun levels(json: String) = Moshi.Builder().build().adapter(EllaLevels::class.java).fromJson(json)!!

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
}
