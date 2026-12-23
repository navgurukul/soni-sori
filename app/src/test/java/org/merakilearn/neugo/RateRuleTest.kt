package org.merakilearn.neugo

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RateRuleTest {

    @Test
    fun `a new learner is not asked`() {
        assertFalse(RateRule.shouldShow(RateState(), pagesDone = 0))
        assertFalse(RateRule.shouldShow(RateState(opens = 1), pagesDone = 10))
    }

    @Test
    fun `opening the app without learning is not enough`() {
        assertFalse(RateRule.shouldShow(RateState(opens = 20), pagesDone = 1))
    }

    @Test
    fun `asked after three opens and two finished pages`() {
        assertFalse(RateRule.shouldShow(RateState(opens = 2), pagesDone = 2))
        assertTrue(RateRule.shouldShow(RateState(opens = 3), pagesDone = 2))
    }

    @Test
    fun `not now hides the card for three more opens`() {
        var s = RateRule.dismissed(RateState(opens = 3))
        assertFalse(RateRule.shouldShow(s, pagesDone = 5))
        s = RateRule.opened(RateRule.opened(s))
        assertFalse(RateRule.shouldShow(s, pagesDone = 5))
        s = RateRule.opened(s)
        assertTrue(RateRule.shouldShow(s, pagesDone = 5))
    }

    @Test
    fun `never asked again after two not nows`() {
        var s = RateRule.dismissed(RateState(opens = 3))
        repeat(3) { s = RateRule.opened(s) }
        s = RateRule.dismissed(s)
        repeat(50) { s = RateRule.opened(s) }
        assertFalse(RateRule.shouldShow(s, pagesDone = 500))
    }

    @Test
    fun `never asked again after rating`() {
        val s = RateRule.rated(RateState(opens = 30))
        assertFalse(RateRule.shouldShow(s, pagesDone = 500))
    }
}
