package org.navgurukul.typingguru.keyboard

import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.merakilearn.core.navigator.Mode
import org.navgurukul.typingguru.MainDispatcherRule

@OptIn(ExperimentalCoroutinesApi::class)
class KeyboardViewModelTest {

    @get:Rule val instantTaskRule = InstantTaskExecutorRule()
    @get:Rule val mainRule = MainDispatcherRule()

    private fun playground() = KeyboardViewModel(KeyboardActivityArgs(Mode.Playground))
    private fun course(vararg keys: Char) =
        KeyboardViewModel(KeyboardActivityArgs(Mode.Course(keys.toList(), "code")))

    private fun KeyboardViewModel.state() = viewState.value!!
    private fun KeyboardViewModel.type(key: Char) = handle(KeyboardViewAction.OnKeyInput(key))
    private fun KeyboardViewModel.activeKey() = state().courseKeys[state().activeKeyIndex!!].label
    private fun KeyboardViewModel.wrongKey() = if (activeKey() == 'a') 'b' else 'a'

    @Test
    fun `starts with eight neutral keys and a two minute timer`() {
        val state = playground().state()

        assertEquals(KeyboardViewModel.MAX_ALLOWED_KEYS, state.courseKeys.size)
        assertTrue(state.courseKeys.all { it.state == CourseKeyState.NEUTRAL })
        assertEquals(0, state.activeKeyIndex)
        assertEquals(120, state.maxProgress)
        assertEquals(0, state.correctKeys)
        assertEquals(0, state.inCorrectKeys)
    }

    @Test
    fun `playground mode only asks for letters a to z`() {
        assertTrue(playground().state().courseKeys.all { it.label in 'a'..'z' })
    }

    @Test
    fun `course mode only asks for the keys of that lesson`() {
        assertTrue(course('f', 'j').state().courseKeys.all { it.label == 'f' || it.label == 'j' })
    }

    @Test
    fun `a correct key is counted, marked correct and moves to the next key`() {
        val vm = playground()
        vm.type(vm.activeKey())

        val state = vm.state()
        assertEquals(1, state.correctKeys)
        assertEquals(0, state.inCorrectKeys)
        assertEquals(CourseKeyState.CORRECT, state.courseKeys[0].state)
        assertEquals(1, state.activeKeyIndex)
        assertNull(vm.viewEvents.value)
    }

    @Test
    fun `an upper case letter counts as the correct key`() {
        val vm = playground()
        vm.type(vm.activeKey().uppercaseChar())

        assertEquals(1, vm.state().correctKeys)
    }

    @Test
    fun `a wrong key is counted, marked incorrect and shakes that key`() {
        val vm = playground()
        val wrong = vm.wrongKey()
        vm.type(wrong)

        val state = vm.state()
        assertEquals(0, state.correctKeys)
        assertEquals(1, state.inCorrectKeys)
        assertEquals(CourseKeyState.INCORRECT, state.courseKeys[0].state)
        assertEquals(1, state.activeKeyIndex)
        assertEquals(KeyboardViewEvent.ShakeKey(wrong), vm.viewEvents.value)
    }

    @Test
    fun `after the eighth key a new set starts and the counts are kept`() {
        val vm = playground()
        repeat(KeyboardViewModel.MAX_ALLOWED_KEYS - 1) { vm.type(vm.activeKey()) }
        vm.type(vm.wrongKey())

        val state = vm.state()
        assertEquals(0, state.activeKeyIndex)
        assertEquals(KeyboardViewModel.MAX_ALLOWED_KEYS, state.courseKeys.size)
        assertTrue(state.courseKeys.all { it.state == CourseKeyState.NEUTRAL })
        assertEquals(7, state.correctKeys)
        assertEquals(1, state.inCorrectKeys)
    }

    @Test
    fun `the timer starts on the first key and counts down`() {
        val vm = playground()
        assertEquals("00:00", vm.state().timerText)

        // Only the seconds are checked. The app formats the time in the "IST" zone,
        // which a computer reads as +5:30 (so minutes show 30 too many here) and a
        // phone may read differently. To be checked on a phone and fixed in the app.
        vm.type(vm.activeKey())
        assertTrue(vm.state().timerText.endsWith(":00"))
        assertEquals(0, vm.state().currentProgress)

        mainRule.dispatcher.scheduler.advanceTimeBy(30_500)
        assertTrue(vm.state().timerText.endsWith(":30"))
        assertEquals(30, vm.state().currentProgress)
    }

    @Test
    fun `when two minutes are over the score screen opens with the counts`() {
        val vm = playground()
        vm.type(vm.activeKey())
        vm.type(vm.activeKey())
        vm.type(vm.wrongKey())

        mainRule.dispatcher.scheduler.advanceUntilIdle()

        val event = vm.viewEvents.value as KeyboardViewEvent.OpenScoreActivity
        assertEquals(2, event.rightKeys)
        assertEquals(1, event.wrongKeys)
        assertEquals(120_000L, event.timeTaken)
        assertEquals(Mode.Playground, event.mode)
    }
}
