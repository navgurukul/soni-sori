package org.merakilearn.neugo

import android.content.Context

/**
 * The one-time note for people who had Meraki: "Meraki is now NeuGo Academy" (PRD, section 8:
 * a rename can confuse users, so the first open explains it).
 *
 * Who had Meraki is decided once, the first time this version opens: the app was on the phone
 * before (it was updated, not freshly installed). A person who installs NeuGo Academy new never
 * sees the note, also not after later updates. Plain Kotlin, tested in RenameNoteTest.
 */
object RenameNote {
    /** [hadMeraki] is null until it has been decided. */
    fun hadMeraki(decided: Boolean?, firstInstallTime: Long, lastUpdateTime: Long): Boolean =
        decided ?: (lastUpdateTime > firstInstallTime)

    fun shouldShow(hadMeraki: Boolean, dismissed: Boolean) = hadMeraki && !dismissed
}

/** Kept on the phone only. */
class RenameNoteStore(private val context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("neugo_notes", Context.MODE_PRIVATE)

    fun shouldShow(): Boolean {
        val decided = if (prefs.contains(KEY_HAD)) prefs.getBoolean(KEY_HAD, false) else null
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        val had = RenameNote.hadMeraki(decided, info.firstInstallTime, info.lastUpdateTime)
        if (decided == null) prefs.edit().putBoolean(KEY_HAD, had).apply()
        return RenameNote.shouldShow(had, prefs.getBoolean(KEY_DISMISSED, false))
    }

    fun dismiss() = prefs.edit().putBoolean(KEY_DISMISSED, true).apply()

    private companion object {
        const val KEY_HAD = "had_meraki"
        const val KEY_DISMISSED = "rename_note_dismissed"
    }
}
