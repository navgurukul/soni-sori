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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.merakilearn.R

/**
 * The NeuGo tab, for signed-in people (PRD 6.4).
 *
 * Only the frame is here: one row for each part the PRD lists, each marked "Coming".
 * Nothing in it talks to a server yet. To build a part, replace its [MemberRow] with the real
 * screen and get its data from the Tracker backend.
 *
 * Not decided yet: how the app knows a signed-in person is a NeuGo member. Until then the tab
 * shows for everyone who is signed in.
 */
@Composable
fun NeuGoTab() {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = Dims.gutter, end = Dims.gutter, top = 28.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column {
            Title(stringResource(R.string.neugo_tab_member), size = 32)
            Note(stringResource(R.string.neugo_member_note), size = 16f)
        }
        MemberRow("member_level", R.string.neugo_member_level, R.string.neugo_member_level_note)
        MemberRow("member_attendance", R.string.neugo_member_attendance, R.string.neugo_member_attendance_note)
        MemberRow("member_challenges", R.string.neugo_member_challenges, R.string.neugo_member_challenges_note)
        MemberRow("member_pass", R.string.neugo_member_pass, R.string.neugo_member_pass_note)
        MemberRow("member_centre", R.string.neugo_member_centre, R.string.neugo_member_centre_note)
    }
}

/** One part of the member tab that is not built yet. */
@Composable
private fun MemberRow(tag: String, title: Int, note: Int) {
    val shape = RoundedCornerShape(22.dp)
    Row(
        Modifier.fillMaxWidth().testTag(tag).clip(shape).background(NeuGo.white).border(1.5.dp, NeuGo.line, shape)
            .heightIn(min = 72.dp).padding(start = 12.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(NeuGo.purpleWash), contentAlignment = Alignment.Center) {
            Icon(R.drawable.ic_neugo_spark, NeuGo.purple, 22.dp)
        }
        Column(Modifier.weight(1f)) {
            Txt(stringResource(title), display(18.sp, lineHeight = 22.sp))
            Note(stringResource(note), size = 14f)
        }
        Pill(stringResource(R.string.neugo_coming), bg = NeuGo.purpleWash, fg = NeuGo.purpleDeep)
    }
}
