package org.navgurukul.typingguru.score

import android.content.res.Resources
import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.merakilearn.core.navigator.Mode
import org.mockito.Mockito
import org.navgurukul.commonui.resources.StringProvider

class ScoreViewModelTest {

    @get:Rule val instantTaskRule = InstantTaskExecutorRule()

    /** Stands in for the string resources: returns the accuracy number as "NN%". */
    private val strings = StringProvider(
        Mockito.mock(Resources::class.java) { call ->
            val args = call.arguments.drop(1).flatMap { if (it is Array<*>) it.toList() else listOf(it) }
            if (call.method.name == "getString") "${args.firstOrNull()}%" else null
        }
    )

    private fun score(right: Int, wrong: Int, millis: Long = 120_000L) =
        ScoreViewModel(ScoreActivityArgs(right, wrong, millis, Mode.Playground), strings).viewState.value!!

    @Test
    fun `speed is words of five keys per minute`() {
        // 100 keys = 20 words, in 2 minutes = 10 words per minute
        assertEquals(10, score(right = 100, wrong = 0).wpm)
    }

    @Test
    fun `wrong keys also count towards speed`() {
        assertEquals(10, score(right = 60, wrong = 40).wpm)
    }

    @Test
    fun `accuracy is the share of correct keys`() {
        assertEquals("100%", score(right = 80, wrong = 0).accuracy)
        assertEquals("75%", score(right = 75, wrong = 25).accuracy)
        assertEquals("0%", score(right = 0, wrong = 40).accuracy)
    }

    /** Seconds only: the minutes depend on how the device reads the "IST" zone. */
    @Test
    fun `time shows the seconds of the time taken`() {
        assertTrue(score(right = 10, wrong = 0, millis = 120_000L).timeTaken.endsWith(":00"))
        assertTrue(score(right = 10, wrong = 0, millis = 135_000L).timeTaken.endsWith(":15"))
    }

    @Test
    fun `no keys typed gives zero speed and zero accuracy`() {
        val state = score(right = 0, wrong = 0)

        assertEquals(0, state.wpm)
        assertEquals("0%", state.accuracy)
    }

    /**
     * Known weakness, not wanted behaviour: speed divides by whole minutes, so a
     * test shorter than one minute divides by zero. Today every test is exactly
     * two minutes, so learners never hit it. Change this test when that is fixed.
     */
    @Test(expected = ArithmeticException::class)
    fun `known weakness - a test shorter than one minute crashes the score screen`() {
        score(right = 50, wrong = 0, millis = 30_000L)
    }
}
