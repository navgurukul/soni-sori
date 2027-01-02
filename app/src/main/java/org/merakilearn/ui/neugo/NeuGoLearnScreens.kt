package org.merakilearn.ui.neugo

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import org.merakilearn.neugo.DeleteResult
import android.util.Log
import android.widget.ImageView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.text.style.TextAlign
import org.merakilearn.BuildConfig
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.bumptech.glide.Glide
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.ClickableText
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.YouTubePlayer
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.options.IFramePlayerOptions
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.listeners.AbstractYouTubePlayerListener
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.views.YouTubePlayerView
import org.merakilearn.R
import org.merakilearn.neugo.Block
import org.merakilearn.neugo.Chapter
import org.merakilearn.neugo.ContentPack
import org.merakilearn.neugo.Course
import org.merakilearn.neugo.CourseLang
import org.merakilearn.neugo.LessonWords
import org.merakilearn.neugo.Page
import org.merakilearn.neugo.Progress

private val Mono = FontFamily.Monospace
private val GreenWash = Color(0xFFE3F1E4)
private val GreenDeep = Color(0xFF2E7D32)

/** A course: its chapters, which are done, and the one to go on with. */
@Composable
fun CourseScreen(
    course: Course, progress: Progress, lang: CourseLang, onLang: (CourseLang) -> Unit,
    onBack: () -> Unit, onChapter: (Chapter) -> Unit,
) {
    val next = progress.nextChapter(course)
    InLanguage(lang, course.langs()) {
    WithLangSheet(course.langs(), lang, onLang) { chip ->
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Dims.gutter, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        TopBar(course.name, word("neugo_back"), onBack, chip)
        if (course.isPartial(lang)) Note(word("neugo_lang_partial", lang.label), size = 14f)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ProgressBar(progress.percent(course) / 100f, Modifier.weight(1f))
            Txt("${progress.percent(course)}%", sans(14.sp, FontWeight.Bold))
        }
        Label(word("neugo_chapters"))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            course.chapters.forEachIndexed { i, chapter ->
                ChapterRow(i + 1, chapter, done = progress.isDone(chapter), now = chapter == next, started = progress.doneIn(chapter) > 0) { onChapter(chapter) }
            }
        }
        Note(word("neugo_progress_note"), size = 14f)
    }
    }
    }
}

/**
 * The fixed words of what is inside, in the language the lesson is read in and not the phone's. When
 * the chosen language is not one of [langs] the lesson is in English, so the words are too.
 */
private val LocalWords = compositionLocalOf { LessonWords.english }

@Composable
private fun InLanguage(chosen: CourseLang, langs: List<CourseLang>, content: @Composable () -> Unit) {
    val here = if (chosen in langs) chosen else CourseLang.ENGLISH
    CompositionLocalProvider(LocalWords provides LessonWords.of(here), content = content)
}

@Composable
private fun word(key: String, vararg args: Any) = LessonWords.text(LocalWords.current, key, *args)

@Composable
private fun ChapterRow(number: Int, chapter: Chapter, done: Boolean, now: Boolean, started: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier.fillMaxWidth().testTag("chapter_${chapter.id}").press(onClick = onClick).clip(shape)
            .background(if (now) NeuGo.blush else NeuGo.white).border(1.5.dp, if (now) NeuGo.brand else NeuGo.line, shape)
            .heightIn(min = 64.dp).padding(start = 12.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(if (done) GreenWash else if (now) NeuGo.brand else NeuGo.pinkWash),
            contentAlignment = Alignment.Center,
        ) {
            if (done) Icon(R.drawable.ic_neugo_tick, GreenDeep, 20.dp)
            else Txt("$number", display(18.sp), color = if (now) NeuGo.white else NeuGo.pinkDeep)
        }
        Txt(chapter.name, sans(16.sp, FontWeight.Bold), Modifier.weight(1f))
        when {
            done -> Txt(word("neugo_done"), sans(14.sp, FontWeight.Bold), color = GreenDeep)
            now -> Pill(word(if (started) "neugo_continue" else "neugo_start"))
            else -> Icon(R.drawable.ic_neugo_next, NeuGo.inkA(0.62f), 20.dp)
        }
    }
}

/**
 * A screen that can be read in more than one language. [content] gets the chip to put at the end of
 * its top bar; tapping the chip opens a sheet from the bottom, over the screen, with every language.
 * With only one language there is nothing to choose, so no chip shows. When the chosen language is
 * not one of them the text is in English, so English is marked.
 */
@Composable
private fun WithLangSheet(
    langs: List<CourseLang>, chosen: CourseLang, onPick: (CourseLang) -> Unit, content: @Composable (chip: (@Composable () -> Unit)?) -> Unit,
) {
    val here = if (chosen in langs) chosen else CourseLang.ENGLISH
    var open by rememberSaveable { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        content(if (langs.size > 1) ({ LangChip(here) { open = true } }) else null)
        if (open) LangSheet(langs, here, onClose = { open = false }) {
            open = false
            onPick(it)
        }
    }
}

@Composable
private fun LangChip(here: CourseLang, onOpen: () -> Unit) {
    val title = word("neugo_read_in")
    Row(
        Modifier.testTag("lang_chip").semantics { contentDescription = "$title: ${here.label}" }.press(onClick = onOpen)
            .clip(CircleShape).background(NeuGo.white).border(1.5.dp, NeuGo.brand, CircleShape)
            .heightIn(min = 44.dp).padding(start = 12.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(R.drawable.ic_neugo_globe, NeuGo.brandDeep, 18.dp)
        // one line always, so the chip keeps its shape on a narrow phone or with large text
        BasicText(here.label, style = sans(14.sp, FontWeight.Bold, color = NeuGo.brandDeep), maxLines = 1, softWrap = false)
    }
}

/** The sheet the chip opens. A tap outside it, or Back, closes it without a change. */
@Composable
private fun LangSheet(langs: List<CourseLang>, here: CourseLang, onClose: () -> Unit, onPick: (CourseLang) -> Unit) {
    val quiet = remember { MutableInteractionSource() }
    val shown = remember { MutableTransitionState(false).apply { targetState = true } }
    BackHandler(onBack = onClose)
    Box(
        Modifier.fillMaxSize().background(NeuGo.ink.copy(alpha = 0.45f)).clickable(quiet, indication = null, onClick = onClose),
        contentAlignment = Alignment.BottomCenter,
    ) {
        AnimatedVisibility(shown, enter = slideInVertically { it }) {
            Column(
                // no wider than a phone on a tablet or a phone on its side, and it scrolls when the
                // screen is short or the text is large, so every language can always be reached
                Modifier.widthIn(max = 560.dp).fillMaxWidth().testTag("lang_sheet").clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(NeuGo.white)
                    // a tap on the sheet itself is not a tap outside it
                    .clickable(quiet, indication = null) {}
                    .verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(Modifier.align(Alignment.CenterHorizontally).size(width = 40.dp, height = 4.dp).clip(CircleShape).background(NeuGo.line))
                Label(word("neugo_read_in"), Modifier.padding(start = 12.dp, top = 10.dp, bottom = 4.dp))
                langs.forEach { lang ->
                    val on = lang == here
                    Row(
                        Modifier.fillMaxWidth().testTag("lang_${lang.id}").semantics { selected = on }.press { onPick(lang) }
                            .clip(RoundedCornerShape(18.dp)).background(if (on) NeuGo.blush else Color.Transparent)
                            .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Txt(lang.label, sans(18.sp, if (on) FontWeight.Bold else FontWeight.Medium), Modifier.weight(1f), color = if (on) NeuGo.brandDeep else NeuGo.ink)
                        if (on) Icon(R.drawable.ic_neugo_tick, NeuGo.brandDeep, 22.dp)
                    }
                }
            }
        }
    }
}

/**
 * Shown once, when the last page of a course is finished: well done, and where to go next.
 * [next] is the course to go on with, or null when there is none left.
 */
@Composable
fun CourseFinishedScreen(course: Course, next: Course?, lang: CourseLang, onNext: (Course) -> Unit, onHome: () -> Unit) {
    InLanguage(lang, course.langs()) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Dims.gutter, vertical = 24.dp).testTag("course_finished"),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(112.dp).clip(CircleShape).background(NeuGo.pinkWash).border(3.dp, NeuGo.pink, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Sparkle(56.dp, NeuGo.pink) }
        Spacer(Modifier.height(4.dp))
        Txt(word("neugo_course_finished_title"), display(30.sp), align = TextAlign.Center)
        Txt(word("neugo_course_finished_text", course.name), sans(18.sp, FontWeight.Medium), color = NeuGo.muted, align = TextAlign.Center)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Stat("${course.chapters.size}", word("neugo_chapters"), NeuGo.brand)
            Stat("100%", word("neugo_done"), NeuGo.green)
        }
        Spacer(Modifier.height(8.dp))
        if (next != null) {
            MainButton(word("neugo_course_finished_next", next.name), "finished_next", icon = R.drawable.ic_neugo_next) { onNext(next) }
            MainButton(word("neugo_course_finished_home"), "finished_home", bg = NeuGo.white, lip = NeuGo.line, fg = NeuGo.brand, onClick = onHome)
        } else MainButton(word("neugo_course_finished_home"), "finished_home", onClick = onHome)
    }
    }
}

@Composable
private fun Stat(number: String, label: String, color: Color) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier.clip(shape).background(NeuGo.white).border(1.5.dp, NeuGo.line, shape).padding(horizontal = 18.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Txt(number, display(22.sp), color = color)
        Txt(label, sans(13.sp, FontWeight.Medium), color = NeuGo.muted)
    }
}

/** One page of a chapter: a lesson to read, or a quiz question. */
@Composable
fun PageScreen(
    course: Course, chapter: Chapter, index: Int, actions: Actions, lang: CourseLang, onLang: (CourseLang) -> Unit, done: Boolean,
    onBack: () -> Unit, onDone: (Page) -> Unit, onPrev: () -> Unit, onNext: () -> Unit,
    /** Opens where a NeuGo student adds their work for this chapter. Null for everyone else. */
    onWork: (() -> Unit)? = null,
) {
    val page = chapter.pages[index]
    val last = index == chapter.pages.lastIndex
    InLanguage(lang, course.langs(chapter.id)) {
    val nextText = word(if (last) "neugo_finish_chapter" else "neugo_next")
    // A quiz question remembers the answer picked, so turning the phone does not lose it.
    var picked by rememberSaveable(page.id) { mutableStateOf<Int?>(null) }

    WithLangSheet(course.langs(chapter.id), lang, onLang) { chip ->
    Column(Modifier.fillMaxSize()) {
      Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = Dims.gutter).padding(top = 20.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TopBar(chapter.name, word("neugo_back"), onBack, chip)
            ProgressBar((index + 1f) / chapter.pages.size)
            Note(word("neugo_page_of", course.name, index + 1, chapter.pages.size), color = NeuGo.muted, size = 14f)
        }
        // key: a new page starts scrolled to its top
        key(page.id) {
            Column(
                Modifier.weight(1f).fillMaxWidth().padding(top = 10.dp).verticalScroll(rememberScrollState()).padding(top = 6.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (page.isQuiz) Quiz(page, picked) { id ->
                    picked = id
                    onDone(page)
                } else Lesson(page, actions, runnable = course.tryIn == "python", typing = course.tryIn == "typing")
                if (page.task && onWork != null) MainButton(word("neugo_work_add_yours"), "add_work") {
                    onDone(page)
                    onWork()
                }
            }
        }
      }
        // Meraki's bar: a line across the screen, Back at the left edge and Next at the right.
        // A question shows Next once it is answered, now or on an earlier visit.
        Box(Modifier.fillMaxWidth().height(1.dp).background(NeuGo.line))
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (index > 0) StepButton(word("neugo_back"), "prev", R.drawable.ic_neugo_back, NeuGo.muted, iconFirst = true, onClick = onPrev)
            Spacer(Modifier.weight(1f))
            if (!page.isQuiz || picked != null || done) StepButton(nextText, "next", R.drawable.ic_neugo_next, NeuGo.brand, iconFirst = false) {
                onDone(page)
                onNext()
            }
            // keeps the bar's height when neither button shows
            Spacer(Modifier.height(56.dp))
        }
    }
    }
    }
}

@Composable
private fun StepButton(text: String, tag: String, icon: Int, color: Color, iconFirst: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.testTag(tag).press(onClick = onClick).heightIn(min = 56.dp).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (iconFirst) Icon(icon, color, 18.dp)
        Txt(text, display(16.sp), color = color)
        if (!iconFirst) Icon(icon, color, 18.dp)
    }
}

@Composable
private fun Lesson(page: Page, actions: Actions, runnable: Boolean, typing: Boolean) {
    Txt(page.title.orEmpty(), display(24.sp, lineHeight = 29.sp))
    page.keys?.let { keys ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            keys.forEach { KeyCap(if (it == ' ') "space" else it.toString()) }
            // Typing has no code to run; its practice opens from here, beside the keys.
            if (typing) {
                Spacer(Modifier.weight(1f))
                SmallButton(word("neugo_try_it"), "try_it") { actions.typing(keys, page.id) }
            }
        }
    }
    page.blocks.forEach { LessonBlock(it, actions, runnable) }
}

@Composable
private fun SmallButton(text: String, tag: String, onClick: () -> Unit) {
    Row(
        Modifier.testTag(tag).press(onClick = onClick).clip(CircleShape).background(NeuGo.brand).heightIn(min = 40.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(R.drawable.ic_neugo_play, NeuGo.white, 14.dp)
        Txt(text, display(15.sp), color = NeuGo.white)
    }
}

@Composable
private fun KeyCap(text: String) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier.clip(shape).background(NeuGo.white).border(1.5.dp, NeuGo.line, shape).heightIn(min = 44.dp).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) { Txt(text, TextStyle(fontFamily = Mono, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = NeuGo.pinkDeep)) }
}

@Composable
private fun LessonBlock(b: Block, actions: Actions, runnable: Boolean) {
    when (b.t) {
        "h" -> Txt(b.v.orEmpty(), display(if (b.big) 21.sp else 17.sp, lineHeight = if (b.big) 26.sp else 22.sp))
        "p" -> Paragraph(b, actions)
        // As in Meraki: only Python examples get Run Code, and it opens the same code in the playground.
        "code" -> Code(b.v.orEmpty(), onRun = if (runnable && b.lang == "python") ({ actions.python(b.v) }) else null)
        "img" -> AndroidView(
            factory = { ImageView(it).apply { adjustViewBounds = true; contentDescription = b.alt } },
            update = { Glide.with(it).load(b.url).into(it) },
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)),
        )
        "video" -> b.id?.let { Video(it.trim(), actions) }
        "table" -> Table(b)
        "app" -> b.id?.let { pkg ->
            val installed = actions.isInstalled(pkg)
            AppRow(pkg.substringAfterLast('.'), b.v.orEmpty(), installed, 0, about = b.alt, open = word("neugo_open"), install = word("neugo_install")) { if (installed) actions.openApp(pkg) else actions.install(pkg) }
        }
    }
}

@Composable
private fun Paragraph(b: Block, actions: Actions) {
    val style = sans(17.sp, FontWeight.Normal, lineHeight = 26.sp)
    val text = b.v.orEmpty()
    if (b.links.isEmpty()) {
        Txt(text, style)
        return
    }
    val linked = buildAnnotatedString {
        append(text)
        b.links.forEach {
            addStyle(SpanStyle(color = NeuGo.pink, fontWeight = FontWeight.SemiBold, textDecoration = TextDecoration.Underline), it.s, it.e)
            addStringAnnotation("url", it.url, it.s, it.e)
        }
    }
    ClickableText(linked, style = style.copy(color = NeuGo.ink)) { at ->
        linked.getStringAnnotations("url", at, at).firstOrNull()?.let { actions.link(it.item) }
    }
}

/** The video plays here on the page, as in Meraki. If it cannot, a button opens it in YouTube. */
@Composable
private fun Video(id: String, actions: Actions) {
    val owner = LocalLifecycleOwner.current
    var failed by remember(id) { mutableStateOf(false) }
    if (failed) {
        MainButton(
            word("neugo_watch_video"), "video", icon = R.drawable.ic_neugo_play,
            bg = NeuGo.pink, lip = NeuGo.pinkDeep,
        ) { actions.video(id) }
        return
    }
    key(id) {
        AndroidView(
            factory = { context ->
                YouTubePlayerView(context).apply {
                    // Started by hand with the video's id: started without one, the player stops with
                    // "Invalid video id" and stays black.
                    enableAutomaticInitialization = false
                    owner.lifecycle.addObserver(this)
                    val listener = object : AbstractYouTubePlayerListener() {
                        override fun onError(youTubePlayer: YouTubePlayer, error: PlayerConstants.PlayerError) {
                            Log.w("NeuGoVideo", "video $id cannot play here: $error")
                            failed = true
                        }
                    }
                    // YouTube refuses to play in a page that does not say which app it is in.
                    val options = IFramePlayerOptions.Builder().controls(1).origin("https://${context.packageName}").build()
                    initialize(listener, true, options, id)
                }
            },
            onRelease = {
                owner.lifecycle.removeObserver(it)
                it.release()
            },
            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(16.dp)).testTag("video_player"),
        )
    }
}

@Composable
private fun Code(text: String, onRun: (() -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(NeuGo.ink)) {
        // As in Meraki, a long line wraps inside the box. Compose draws a tab with no width, so the
        // indentation is shown as spaces; Run Code still gets the code exactly as written.
        Txt(
            text.replace("\t", "    "),
            TextStyle(fontFamily = Mono, fontSize = 15.sp, lineHeight = 23.sp, color = NeuGo.white),
            Modifier.fillMaxWidth().padding(16.dp),
        )
        if (onRun != null) {
            Box(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp), contentAlignment = Alignment.CenterEnd) {
                SmallButton(word("neugo_run_code"), "run_code", onRun)
            }
        }
    }
}

@Composable
private fun Table(b: Block) {
    val shape = RoundedCornerShape(16.dp)
    val rows = b.cols.maxOfOrNull { it.size } ?: 0
    Column(Modifier.fillMaxWidth().clip(shape).background(NeuGo.white).border(1.5.dp, NeuGo.line, shape)) {
        Row(Modifier.fillMaxWidth().background(NeuGo.pinkWash)) {
            b.head.forEach { Txt(it, sans(14.sp, FontWeight.Bold), Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 10.dp)) }
        }
        repeat(rows) { r ->
            Row(Modifier.fillMaxWidth()) {
                b.cols.forEach { col ->
                    Txt(col.getOrElse(r) { "" }, sans(15.sp, FontWeight.Normal, lineHeight = 21.sp), Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 9.dp))
                }
            }
        }
    }
}

/** One question, one tap to answer. After the tap it shows the right answer and why. */
@Composable
private fun Quiz(page: Page, picked: Int?, onPick: (Int) -> Unit) {
    val right = page.correct.single()
    Label(word("neugo_quiz_label"), color = NeuGo.pink)
    Txt(page.q.orEmpty(), display(21.sp, lineHeight = 27.sp))
    page.code?.let { Code(it) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        page.options.forEach { o ->
            val shape = RoundedCornerShape(18.dp)
            val isRight = picked != null && o.id == right
            val isWrongPick = picked == o.id && o.id != right
            Row(
                Modifier.fillMaxWidth().testTag("option_${o.id}").press(enabled = picked == null) { onPick(o.id) }.clip(shape)
                    .background(if (isRight) GreenWash else if (isWrongPick) NeuGo.blush else NeuGo.white)
                    .border(1.5.dp, if (isRight) GreenDeep else if (isWrongPick) NeuGo.brand else NeuGo.line, shape)
                    .heightIn(min = 54.dp).padding(horizontal = 16.dp, vertical = 12.dp)
                    .alpha(if (picked != null && !isRight && !isWrongPick) 0.6f else 1f),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Txt(o.v, sans(16.sp, FontWeight.SemiBold, lineHeight = 22.sp), Modifier.weight(1f))
                if (isRight) Icon(R.drawable.ic_neugo_tick, GreenDeep, 20.dp)
            }
        }
    }
    if (picked != null) {
        val ok = picked == right
        Card(color = if (ok) GreenWash else NeuGo.blush, modifier = Modifier.fillMaxWidth().testTag("quiz_result"), gap = 4.dp) {
            Txt(
                word(if (ok) "neugo_quiz_right" else "neugo_quiz_wrong"),
                display(18.sp, lineHeight = 23.sp), color = if (ok) GreenDeep else NeuGo.brandDeep,
            )
            if (!page.why.isNullOrBlank()) Txt(page.why, sans(16.sp, FontWeight.Normal, lineHeight = 23.sp))
        }
    }
}

/** A course that lives in another of our apps, when that app is not on the phone. */
@Composable
fun AppCourseScreen(course: Course, actions: Actions, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = Dims.gutter, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        TopBar(course.name, stringResource(R.string.neugo_back), onBack)
        val shape = RoundedCornerShape(28.dp)
        Box(Modifier.fillMaxWidth().clip(shape).background(NeuGo.pinkDeep).padding(bottom = 6.dp)) {
            Box(Modifier.fillMaxWidth().clip(shape).background(NeuGo.pink)) {
                Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Label(stringResource(R.string.neugo_course), color = NeuGo.white)
                    Txt(stringResource(R.string.neugo_app_title, course.name), display(28.sp, lineHeight = 32.sp), color = NeuGo.white)
                    Note(stringResource(R.string.neugo_app_note), color = NeuGo.white, size = 16f)
                }
            }
        }
        Card(Modifier.fillMaxWidth(), gap = 4.dp) {
            Txt(stringResource(R.string.neugo_app_missing), display(20.sp, lineHeight = 25.sp))
            Note(stringResource(R.string.neugo_app_missing_note), size = 16f)
        }
        Spacer(Modifier.weight(1f))
        MainButton(stringResource(R.string.neugo_app_install), "install") { course.appPackage?.let(actions.install) }
        TextLink(stringResource(R.string.neugo_not_now), Modifier.align(Alignment.CenterHorizontally), onClick = onBack)
    }
}

/** The Playground tab: Python, Typing, and our other apps. */
@Composable
fun PlaygroundTab(pack: ContentPack, actions: Actions, onOpen: (Course) -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = Dims.gutter, end = Dims.gutter, top = 28.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column {
            Title(stringResource(R.string.neugo_tab_playground), size = 32)
            Note(stringResource(R.string.neugo_play_note), size = 16f)
        }
        Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PlayTile("Python", stringResource(R.string.neugo_play_python_label), R.drawable.ic_neugo_code, NeuGo.brand, NeuGo.brandDeep, "play_python", Modifier.weight(1f)) { actions.python(null) }
            PlayTile("Typing", stringResource(R.string.neugo_play_typing_label), R.drawable.ic_neugo_keys, NeuGo.pink, NeuGo.pinkDeep, "play_typing", Modifier.weight(1f)) { actions.typing(null, null) }
        }
        Txt(stringResource(R.string.neugo_more_apps), display(20.sp))
        val apps = pack.courses.filter { it.opensApp }
        apps.forEachIndexed { i, app ->
            AppRow(app.id, app.name, app.appPackage?.let(actions.isInstalled) == true, i) { onOpen(app) }
        }
        // Our other apps that are not courses here (PRD 6.5).
        otherApps.forEachIndexed { i, (name, pkg) ->
            val installed = actions.isInstalled(pkg)
            AppRow(pkg.substringAfterLast('.'), name, installed, apps.size + i) { if (installed) actions.openApp(pkg) else actions.install(pkg) }
        }
    }
}

/** Name on Play, and the app's id there. */
private val otherApps = listOf(
    "Ella" to "org.navgurukul.ellatutor",
)

// [open] and [install] are the button's words when the row sits in a lesson, which has its own language.
@Composable
private fun AppRow(
    id: String, name: String, installed: Boolean, index: Int, about: String? = null,
    open: String = stringResource(R.string.neugo_open), install: String = stringResource(R.string.neugo_install), onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    Row(
        Modifier.fillMaxWidth().testTag("app_$id").press(onClick = onClick).clip(shape).background(NeuGo.white)
            .border(1.5.dp, NeuGo.line, shape).padding(start = 12.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(if (index % 2 == 0) NeuGo.blush else NeuGo.pinkWash), contentAlignment = Alignment.Center) {
            Icon(R.drawable.ic_neugo_book, if (index % 2 == 0) NeuGo.brandDeep else NeuGo.pink, 22.dp)
        }
        Column(Modifier.weight(1f)) {
            Txt(name, display(18.sp, lineHeight = 22.sp))
            Note(about ?: stringResource(if (installed) R.string.neugo_on_phone else R.string.neugo_not_on_phone), size = 14f)
        }
        if (installed) Pill(open)
        else Pill(install, Modifier.border(1.5.dp, NeuGo.brand, CircleShape), bg = NeuGo.white, fg = NeuGo.brandDeep)
    }
}

@Composable
private fun PlayTile(name: String, label: String, icon: Int, bg: Color, lip: Color, tag: String, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(26.dp)
    Box(modifier.fillMaxHeight().testTag(tag).press(onClick = onClick).clip(shape).background(lip).padding(bottom = 5.dp)) {
        // The tile grows when its words need more room, and the two tiles stay the same height.
        Box(Modifier.fillMaxWidth().fillMaxHeight().clip(shape).background(bg)) {
            Icon(icon, NeuGo.white, 88.dp, Modifier.align(Alignment.BottomEnd).padding(0.dp).alpha(0.22f))
            Column(
                Modifier.fillMaxHeight().heightIn(min = 168.dp).padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Txt(name, display(26.sp, lineHeight = 29.sp), color = NeuGo.white)
                    Label(label, color = NeuGo.white)
                }
                Pill(stringResource(R.string.neugo_open), Modifier.padding(top = 14.dp), bg = NeuGo.white, fg = lip)
            }
        }
    }
}


/**
 * Me: signing in is optional, so this only says who is signed in and lets them sign in or out.
 * The NeuGo member part has its own tab (NeuGoMemberScreens.kt); referral links and batches are not built yet.
 */
@Composable
fun MeTab(actions: Actions, deleted: Boolean, onDelete: () -> Unit) {
    val name = actions.userName()
    // At least as tall as the screen, so the version line rests at the bottom; taller content scrolls.
    BoxWithConstraints(Modifier.fillMaxSize()) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight)
            .padding(start = Dims.gutter, end = Dims.gutter, top = 28.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Title(stringResource(R.string.neugo_tab_me), size = 32)
        if (deleted) Card(Modifier.fillMaxWidth().testTag("me_deleted"), color = NeuGo.blush) { Txt(stringResource(R.string.neugo_delete_done), sans(16.sp, lineHeight = 22.sp)) }
        if (name == null) {
            // The same place the "Signed in as" card takes, saying plainly that nobody is signed in.
            Card(Modifier.fillMaxWidth().testTag("me_signed_out"), padding = 22.dp, gap = 0.dp) {
                Box(
                    Modifier.align(Alignment.CenterHorizontally).size(64.dp).clip(CircleShape).background(NeuGo.blush),
                    contentAlignment = Alignment.Center,
                ) { Icon(R.drawable.ic_neugo_user, NeuGo.brand, 28.dp) }
                Spacer(Modifier.height(12.dp))
                Txt(stringResource(R.string.neugo_me_not_signed_in), display(22.sp), Modifier.fillMaxWidth(), align = TextAlign.Center)
                Spacer(Modifier.height(4.dp))
                Note(stringResource(R.string.neugo_me_optional), Modifier.fillMaxWidth(), size = 15f, align = TextAlign.Center)
                Spacer(Modifier.height(18.dp))
                MainButton(stringResource(R.string.neugo_me_sign_in), "me_sign_in") { actions.signIn() }
            }
            if (actions.referral().fromNeuGo) NeuGoAccountCard(R.string.neugo_me_from_link)
        } else {
            Card(Modifier.fillMaxWidth().testTag("me_signed_in"), gap = 4.dp) {
                Label(stringResource(R.string.neugo_me_signed_in))
                Txt(name, display(22.sp))
            }
            // A NeuGo student who picked a personal account by mistake needs to know why the tab is missing.
            if (!actions.isMember() && actions.referral().fromNeuGo) NeuGoAccountCard(R.string.neugo_me_wrong_account)
        }
        // The small things, in one card. The privacy policy is for everyone, signed in or not.
        Card(Modifier.fillMaxWidth(), padding = 0.dp, gap = 0.dp) {
            MeRow(R.drawable.ic_neugo_shield, stringResource(R.string.neugo_me_privacy), NeuGo.brand, NeuGo.ink, "me_privacy", opens = true) { actions.privacy() }
            if (name != null) {
                Box(Modifier.padding(horizontal = 20.dp).fillMaxWidth().height(1.dp).background(NeuGo.line))
                MeRow(R.drawable.ic_neugo_exit, stringResource(R.string.neugo_me_sign_out), NeuGo.pinkDeep, NeuGo.pinkDeep, "me_sign_out") { actions.signOut() }
            }
            if (actions.isMember()) {
                Box(Modifier.padding(horizontal = 20.dp).fillMaxWidth().height(1.dp).background(NeuGo.line))
                MeRow(R.drawable.ic_neugo_user, stringResource(R.string.neugo_delete), NeuGo.muted, NeuGo.muted, "me_delete", opens = true, onClick = onDelete)
            }
        }
        Spacer(Modifier.weight(1f))
        // Which build this is, for whoever is testing or helping a learner.
        Txt(
            stringResource(R.string.neugo_me_version, BuildConfig.VERSION_NAME), sans(13.sp), Modifier.fillMaxWidth().testTag("me_version"),
            color = NeuGo.muted, align = TextAlign.Center,
        )
    }
    }
}

/** Says what goes and what stays, and deletes only on the button. */
@Composable
fun DeleteAccountScreen(actions: Actions, onBack: () -> Unit, onDeleted: () -> Unit) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<DeleteResult?>(null) }
    // Leaving half way would hide how it ended.
    BackHandler(enabled = busy) { }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Dims.gutter, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        TopBar(stringResource(R.string.neugo_delete), stringResource(R.string.neugo_back), onBack = { if (!busy) onBack() })
        Note(stringResource(R.string.neugo_delete_who, actions.memberEmail().orEmpty()), color = NeuGo.ink, size = 16f)
        Card(Modifier.fillMaxWidth(), gap = 8.dp) {
            Txt(stringResource(R.string.neugo_delete_goes), display(18.sp))
            listOf(R.string.neugo_delete_goes_site, R.string.neugo_delete_goes_work, R.string.neugo_delete_goes_phone).forEach {
                Txt("• " + stringResource(it), sans(16.sp, lineHeight = 22.sp))
            }
        }
        Card(Modifier.fillMaxWidth(), gap = 8.dp) {
            Txt(stringResource(R.string.neugo_delete_stays), display(18.sp))
            Txt("• " + stringResource(R.string.neugo_delete_stays_login), sans(16.sp, lineHeight = 22.sp))
        }
        Note(stringResource(R.string.neugo_delete_for_good), color = NeuGo.pinkDeep, size = 16f)
        when (result) {
            DeleteResult.FAILED -> R.string.neugo_delete_failed
            DeleteResult.SIGN_IN_AGAIN -> R.string.neugo_delete_sign_in
            DeleteResult.ASK_NEUGO -> R.string.neugo_delete_ask
            else -> null
        }?.let { Note(stringResource(it), Modifier.testTag("delete_problem"), color = NeuGo.ink, size = 16f) }
        if (busy) Note(stringResource(R.string.neugo_delete_busy), Modifier.testTag("delete_busy"), size = 16f)
        else MainButton(stringResource(R.string.neugo_delete_button), "delete_now", bg = NeuGo.pink, lip = NeuGo.pinkDeep) {
            busy = true
            scope.launch {
                val ended = actions.deleteAccount()
                busy = false
                if (ended == DeleteResult.DONE) onDeleted() else result = ended
            }
        }
        if (result == DeleteResult.SIGN_IN_AGAIN) TextLink(stringResource(R.string.neugo_me_sign_in), Modifier.testTag("delete_sign_in")) { actions.signIn() }
        if (!busy) TextLink(stringResource(R.string.neugo_delete_keep), Modifier.testTag("delete_keep").align(Alignment.CenterHorizontally), onClick = onBack)
    }
}

/** One row of the Me tab's card: an icon, what it does, and an arrow when it opens a page. */
@Composable
private fun MeRow(icon: Int, text: String, iconColor: Color, textColor: Color, tag: String, opens: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).press(onClick = onClick).testTag(tag).padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, iconColor, 22.dp)
        Txt(text, sans(16.sp, FontWeight.SemiBold), Modifier.weight(1f), color = textColor)
        if (opens) Icon(R.drawable.ic_neugo_next, NeuGo.muted, 18.dp)
    }
}

/** For people who installed from a NeuGo link: which account opens the NeuGo tab. */
@Composable
private fun NeuGoAccountCard(note: Int) {
    Card(Modifier.fillMaxWidth().testTag("me_neugo_student"), color = NeuGo.pinkWash) {
        Note(stringResource(note), color = NeuGo.ink, size = 15f)
    }
}
