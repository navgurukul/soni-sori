package org.merakilearn.ui.neugo

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.merakilearn.R
import org.merakilearn.neugo.Centre
import org.merakilearn.neugo.Chapter
import org.merakilearn.neugo.EllaState
import org.merakilearn.neugo.EllaView
import org.merakilearn.neugo.Level
import org.merakilearn.neugo.MemberData
import org.merakilearn.neugo.MemberPath
import org.merakilearn.neugo.SyncState
import org.merakilearn.neugo.Work
import org.merakilearn.neugo.WorkRule

/**
 * The NeuGo tab, for people signed in with a NeuGo or NavGurukul account (see Member).
 * It works from what is on the phone; Tracker.kt keeps that the same as the NeuGo website.
 */
@Composable
fun NeuGoTab(
    path: MemberPath, mine: MemberData, sync: SyncState, waiting: Boolean, picked: Centre?,
    onSignIn: () -> Unit, onCheck: () -> Unit,
    onRead: (Chapter) -> Unit, onWork: () -> Unit, onWorkFor: (Chapter) -> Unit, onCentre: (Centre) -> Unit,
    /** The member's level in Ella (null hides the card), the Google account they are signed in with, and whether Ella is on the phone. */
    ella: EllaView? = null, account: String = "", hasElla: Boolean = false,
    onElla: () -> Unit = {}, onCheckElla: () -> Unit = {},
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = Dims.gutter, end = Dims.gutter, top = 28.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column {
            Title(stringResource(R.string.neugo_tab_member), size = 32)
            Note(stringResource(R.string.neugo_member_note), size = 16f)
        }
        SyncNote(sync, waiting, onSignIn, onCheck)
        LevelCard(path, onRead, onWorkFor)
        Card(Modifier.fillMaxWidth().testTag("member_work").press(onClick = onWork), gap = 4.dp) {
            Txt(stringResource(R.string.neugo_member_work), display(20.sp, lineHeight = 25.sp))
            Note(stringResource(R.string.neugo_member_work_note))
            Txt(
                stringResource(R.string.neugo_member_work_count, path.workChapters.count { it.id in mine.work }, path.workChapters.size),
                sans(15.sp, FontWeight.Bold), color = NeuGo.brandDeep,
            )
        }
        if (ella != null) EllaCard(ella, account, hasElla, onSignIn, onElla, onCheckElla)
        CentreCard(mine.siteCentre, picked, onCentre)
    }
}

/**
 * The communication level, which is the member's level in Ella. Without one it says what to do:
 * sign in to Ella with the same Google account.
 */
@Composable
private fun EllaCard(ella: EllaView, account: String, hasElla: Boolean, onSignIn: () -> Unit, onElla: () -> Unit, onCheck: () -> Unit) {
    val level = ella.level
    val open = stringResource(if (hasElla) R.string.neugo_ella_open else R.string.neugo_ella_get)
    Card(Modifier.fillMaxWidth().testTag("member_ella"), gap = 8.dp) {
        Label(stringResource(R.string.neugo_ella_title))
        if (level != null) {
            Column {
                Txt(stringResource(R.string.neugo_ella_level, level.number, level.of), display(28.sp, lineHeight = 34.sp), Modifier.testTag("ella_level"))
                Txt(level.name, sans(17.sp, FontWeight.Bold), color = NeuGo.brandDeep)
            }
            Note(stringResource(R.string.neugo_ella_from))
            TextLink(open, Modifier.testTag("ella_open"), color = NeuGo.brandDeep, onClick = onElla)
            TextLink(stringResource(R.string.neugo_ella_check), Modifier.testTag("ella_check"), onClick = onCheck)
        } else when (ella.state) {
            // Not asked yet, or Ella does not know this account: the same two steps.
            EllaState.WAITING, EllaState.NOT_IN_ELLA -> {
                Note(stringResource(R.string.neugo_ella_sign_in, account), Modifier.testTag("ella_sign_in"), color = NeuGo.ink)
                MainButton(open, "ella_open", bg = NeuGo.pink, lip = NeuGo.pinkDeep, onClick = onElla)
                TextLink(stringResource(R.string.neugo_ella_check), Modifier.testTag("ella_check"), onClick = onCheck)
            }
            EllaState.FAILED -> {
                Note(stringResource(R.string.neugo_ella_failed), Modifier.testTag("ella_failed"), color = NeuGo.pinkDeep)
                TextLink(stringResource(R.string.neugo_ella_check), Modifier.testTag("ella_check"), onClick = onCheck)
            }
            EllaState.SIGN_IN_AGAIN -> {
                Note(stringResource(R.string.neugo_ella_google), Modifier.testTag("ella_google"), color = NeuGo.pinkDeep)
                TextLink(stringResource(R.string.neugo_me_sign_in), Modifier.testTag("ella_google_sign_in"), onClick = onSignIn)
                TextLink(stringResource(R.string.neugo_ella_check), Modifier.testTag("ella_check"), onClick = onCheck)
            }
            EllaState.DONE -> Unit // always comes with a level
        }
    }
}

/** Whether the phone and the website agree. */
@Composable
private fun SyncNote(sync: SyncState, waiting: Boolean, onSignIn: () -> Unit, onCheck: () -> Unit) {
    val text = when {
        sync == SyncState.NOT_ON_SITE -> R.string.neugo_sync_not_on_site
        sync == SyncState.SIGN_IN_AGAIN -> R.string.neugo_sync_sign_in
        waiting -> R.string.neugo_sync_waiting
        sync == SyncState.FAILED -> R.string.neugo_sync_failed
        sync == SyncState.WAITING -> R.string.neugo_sync_not_yet
        else -> R.string.neugo_sync_done
    }
    val fine = sync == SyncState.DONE || sync == SyncState.WAITING || waiting
    Column {
        Note(stringResource(text), Modifier.testTag("member_sync"), color = if (fine) NeuGo.ink else NeuGo.pinkDeep)
        // The link says what a tap does here, as "Check now" alone did not tell a member what is checked.
        val check = when (sync) {
            SyncState.NOT_ON_SITE -> R.string.neugo_sync_check_added
            SyncState.FAILED -> R.string.neugo_sync_check_again
            else -> R.string.neugo_sync_check_progress
        }
        if (sync != SyncState.SIGN_IN_AGAIN) TextLink(stringResource(check), Modifier.testTag("member_check"), onClick = onCheck)
        else TextLink(stringResource(R.string.neugo_me_sign_in), Modifier.testTag("member_sign_in"), onClick = onSignIn)
    }
}

@Composable
private fun levelName(level: Level) =
    level.letter?.let { stringResource(R.string.neugo_member_level_name, it) } ?: stringResource(R.string.neugo_member_level_start)

/** What the level teaches, in the website's words, so that the letter means something. */
@Composable
private fun levelAbout(level: Level) = stringResource(
    when (level) {
        Level.START -> R.string.neugo_level_about_start
        Level.A -> R.string.neugo_level_about_a
        Level.B -> R.string.neugo_level_about_b
        Level.C -> R.string.neugo_level_about_c
        Level.D -> R.string.neugo_level_about_d
    },
)

@Composable
private fun LevelCard(path: MemberPath, onRead: (Chapter) -> Unit, onWorkFor: (Chapter) -> Unit) {
    Card(Modifier.fillMaxWidth().testTag("member_level"), gap = 10.dp) {
        Column {
            Label(stringResource(R.string.neugo_member_level))
            Txt(levelName(path.level), display(28.sp, lineHeight = 34.sp))
            Note(stringResource(R.string.neugo_member_level_why), Modifier.testTag("member_level_why"))
        }
        Level.entries.forEach { level ->
            val done = path.doneIn(level)
            val all = path.chapters(level).size
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Txt(levelName(level), sans(15.sp, FontWeight.Bold), Modifier.weight(1f))
                    Note(stringResource(R.string.neugo_member_level_count, done, all), size = 14f)
                }
                Note(levelAbout(level), Modifier.testTag("level_about_${level.name}"), size = 14f)
                ProgressBar(if (all == 0) 0f else done.toFloat() / all, fill = if (done == all) NeuGo.green else NeuGo.brand)
            }
        }
        val next = path.next
        if (next == null) {
            Note(stringResource(R.string.neugo_member_all_done))
        } else {
            val toWork = path.nextIsWork
            Note(stringResource(if (toWork) R.string.neugo_member_next_work else R.string.neugo_course_next, next.name))
            MainButton(
                stringResource(if (toWork) R.string.neugo_member_add_work else R.string.neugo_continue), "member_next",
            ) { if (toWork) onWorkFor(next) else onRead(next) }
        }
    }
}

@Composable
private fun CentreCard(siteCentre: Centre?, picked: Centre?, onCentre: (Centre) -> Unit) {
    val centre = siteCentre ?: picked
    Card(Modifier.fillMaxWidth().testTag("member_centre"), gap = 10.dp) {
        Txt(stringResource(R.string.neugo_member_centre), display(20.sp, lineHeight = 25.sp))
        if (centre == null) Note(stringResource(R.string.neugo_member_centre_pick))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            // The website's centre is changed by an admin, not here.
            Centre.entries.filter { siteCentre == null || it == siteCentre }.forEach { c ->
                val on = c == centre
                Pill(
                    stringResource(if (c == Centre.PUNE) R.string.neugo_centre_pune else R.string.neugo_centre_igatpuri),
                    Modifier.testTag("centre_${c.id}").semantics { selected = on }.then(if (siteCentre == null) Modifier.press { onCentre(c) } else Modifier),
                    bg = if (on) NeuGo.brand else NeuGo.blush, fg = if (on) NeuGo.white else NeuGo.brandDeep,
                )
            }
        }
        if (centre != null) Note(stringResource(R.string.neugo_member_centre_hours))
    }
}

/** Every chapter that asks for work, and whether its link is saved. */
@Composable
fun WorkListScreen(path: MemberPath, mine: MemberData, sync: SyncState, onBack: () -> Unit, onOpen: (Chapter) -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Dims.gutter, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TopBar(stringResource(R.string.neugo_member_work), stringResource(R.string.neugo_back), onBack)
        Note(stringResource(if (sync == SyncState.NOT_ON_SITE) R.string.neugo_work_private else R.string.neugo_work_shared))
        path.workChapters.forEach { chapter ->
            val saved = chapter.id in mine.work
            val shape = RoundedCornerShape(22.dp)
            Row(
                Modifier.fillMaxWidth().testTag("work_${chapter.id}").press { onOpen(chapter) }
                    .clip(shape).background(NeuGo.white).border(1.5.dp, NeuGo.line, shape)
                    .heightIn(min = 64.dp).padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Txt(chapter.name, display(18.sp, lineHeight = 22.sp))
                    if (chapter.id in mine.feedback) Note(stringResource(R.string.neugo_work_has_feedback), size = 14f)
                }
                Pill(
                    stringResource(if (saved) R.string.neugo_work_saved else R.string.neugo_work_add),
                    bg = if (saved) NeuGo.green else NeuGo.blush, fg = if (saved) NeuGo.white else NeuGo.brandDeep,
                )
            }
        }
    }
}

/** One chapter's work: paste a link and save it. The mentor sees it on the website, with their feedback shown here. */
@Composable
fun WorkScreen(
    chapter: Chapter, mine: MemberData, sync: SyncState,
    onBack: () -> Unit, onSave: (Work) -> Unit, onRemove: () -> Unit, onShare: (String) -> Unit,
    /** Opens the chapter's assessment. Null when the chapter has none. */
    onTask: (() -> Unit)? = null,
) {
    val saved = mine.work[chapter.id]
    val onSite = saved != null && chapter.id !in mine.unsent
    var link by rememberSaveable(chapter.id, saved) { mutableStateOf(saved?.link.orEmpty()) }
    var note by rememberSaveable(chapter.id, saved) { mutableStateOf(saved?.note.orEmpty()) }
    var wrong by rememberSaveable(chapter.id) { mutableStateOf(false) }
    val changed = link.trim() != saved?.link.orEmpty() || note.trim() != saved?.note.orEmpty()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Dims.gutter, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        TopBar(chapter.name, stringResource(R.string.neugo_back), onBack)
        if (onTask != null) TextLink(stringResource(R.string.neugo_work_see_task), Modifier.testTag("work_task"), color = NeuGo.brandDeep, onClick = onTask)
        Note(stringResource(R.string.neugo_work_how))
        Field(stringResource(R.string.neugo_work_link), link, "work_link", KeyboardType.Uri) { link = it; wrong = false }
        if (wrong) Note(stringResource(R.string.neugo_work_link_wrong), Modifier.testTag("work_wrong"), color = NeuGo.pinkDeep)
        Field(stringResource(R.string.neugo_work_note), note, "work_note", KeyboardType.Text, lines = 3) { note = it.take(WorkRule.MAX) }
        if (saved == null || changed) {
            MainButton(stringResource(R.string.neugo_work_save), "work_save") {
                val clean = WorkRule.cleanLink(link)
                if (clean == null) {
                    wrong = true
                } else {
                    link = clean
                    note = note.trim()
                    onSave(Work(clean, note))
                }
            }
        } else {
            Note(
                stringResource(
                    when {
                        onSite -> R.string.neugo_work_on_site
                        sync == SyncState.NOT_ON_SITE -> R.string.neugo_work_on_phone
                        else -> R.string.neugo_work_waiting
                    }
                ),
                Modifier.testTag("work_state"), color = NeuGo.ink,
            )
            MainButton(stringResource(R.string.neugo_work_share), "work_share") { onShare(WorkRule.shareText(chapter.name, saved)) }
        }
        mine.feedback[chapter.id]?.let {
            Card(Modifier.fillMaxWidth().testTag("work_feedback"), color = NeuGo.pinkWash, gap = 4.dp) {
                Label(stringResource(R.string.neugo_work_feedback))
                Txt(it, sans(16.sp, lineHeight = 22.sp))
            }
        }
        // Work the mentor already has can be replaced, not taken back.
        if (saved != null && !onSite) {
            TextLink(stringResource(R.string.neugo_work_remove), Modifier.testTag("work_remove")) {
                link = ""
                note = ""
                wrong = false
                onRemove()
            }
        }
    }
}

/** A labelled box to type in. */
@Composable
private fun Field(label: String, value: String, tag: String, keyboard: KeyboardType, lines: Int = 1, onChange: (String) -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Txt(label, sans(15.sp))
        Box(Modifier.fillMaxWidth().clip(shape).background(NeuGo.white).border(1.5.dp, NeuGo.line, shape)) {
            BasicTextField(
                value, onChange,
                Modifier.fillMaxWidth().testTag(tag).semantics { contentDescription = label }.padding(horizontal = 16.dp, vertical = 15.dp),
                textStyle = sans(16.sp, lineHeight = 22.sp), cursorBrush = SolidColor(NeuGo.brand),
                keyboardOptions = KeyboardOptions(keyboardType = keyboard), minLines = lines, singleLine = lines == 1,
            )
        }
    }
}
