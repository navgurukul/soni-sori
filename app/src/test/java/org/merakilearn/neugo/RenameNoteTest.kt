package org.merakilearn.neugo

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RenameNoteTest {

    @Test
    fun `someone who updated from Meraki sees the note`() {
        val had = RenameNote.hadMeraki(decided = null, firstInstallTime = 100, lastUpdateTime = 900)
        assertTrue(RenameNote.shouldShow(had, dismissed = false))
    }

    @Test
    fun `someone who installs NeuGo Academy new does not`() {
        val had = RenameNote.hadMeraki(decided = null, firstInstallTime = 100, lastUpdateTime = 100)
        assertFalse(RenameNote.shouldShow(had, dismissed = false))
    }

    @Test
    fun `a new install stays new after later updates`() {
        // decided on the first open; a later update does not change it
        val had = RenameNote.hadMeraki(decided = false, firstInstallTime = 100, lastUpdateTime = 5000)
        assertFalse(RenameNote.shouldShow(had, dismissed = false))
    }

    @Test
    fun `the note goes away for good once it is closed`() {
        assertFalse(RenameNote.shouldShow(hadMeraki = true, dismissed = true))
    }
}
