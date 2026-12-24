package org.merakilearn.ui.neugo

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.android.ext.android.inject
import org.merakilearn.R
import org.merakilearn.core.navigator.MerakiNavigator
import org.merakilearn.core.navigator.Mode
import org.merakilearn.datasource.UserRepo
import android.content.Context
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import org.merakilearn.neugo.ContentPack
import org.merakilearn.neugo.ContentStore
import org.merakilearn.neugo.Course
import org.merakilearn.neugo.Progress
import org.merakilearn.neugo.ProgressStore
import org.merakilearn.neugo.RateRule
import org.merakilearn.neugo.RenameNoteStore
import org.merakilearn.neugo.RateStore
import org.merakilearn.core.events.NeuGoEvents
import androidx.compose.runtime.LaunchedEffect
import org.merakilearn.ui.onboarding.OnBoardingActivity

/**
 * NeuGo Academy: opens straight into learning, with no sign-in.
 * Home is the list of courses, Playground has its own tab, and Me is the signed-in part.
 */
class NeuGoHomeActivity : AppCompatActivity() {

    private val navigator: MerakiNavigator by inject()
    private val userRepo: UserRepo by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            NeuGoEvents.log(NeuGoEvents.APP_OPEN)
            RateStore(this).update(RateRule::opened)
        }
        val actions = Actions(
            python = { code -> navigator.openPlayground(this, code = code, isFromCourse = code != null) },
            typing = { keys, id ->
                navigator.launchTypingApp(this, if (keys == null) Mode.Playground else Mode.Course(keys.toList(), id.orEmpty()))
            },
            userName = { userName },
            homeAsked = { homeAsked },
            signIn = { OnBoardingActivity.showLoginScreen(this) },
            signOut = { lifecycleScope.launch { if (userRepo.logOut()) userName = null } },
            isInstalled = { pkg -> packageManager.getLaunchIntentForPackage(pkg) != null },
            openApp = { pkg -> packageManager.getLaunchIntentForPackage(pkg)?.let(::startActivity) },
            install = { pkg -> view("market://details?id=$pkg", "https://play.google.com/store/apps/details?id=$pkg") },
            video = { id -> view("vnd.youtube:$id", "https://www.youtube.com/watch?v=$id") },
            link = { url -> view(url) },
            rate = { view("market://details?id=$packageName", "https://play.google.com/store/apps/details?id=$packageName") },
        )
        setContent { NeuGoTheme { NeuGoApp(actions) } }
    }

    /** The signed-in person's name, or null. Read again on every return, so signing in shows at once. */
    private var userName by mutableStateOf<String?>(null)

    override fun onResume() {
        super.onResume()
        userName = if (userRepo.isUserLoggedIn()) userRepo.getCurrentUser()?.name.orEmpty() else null
    }

    /** Goes up each time something asks for Home, for example a finished sign-in. */
    private var homeAsked by mutableStateOf(0)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_HOME, false)) homeAsked++
    }

    companion object {
        private const val EXTRA_HOME = "neugo_home"

        /**
         * Comes back to the screen the learner left. With [home] it shows Home instead, which is
         * where a learner lands after signing in.
         */
        fun launch(context: Context, home: Boolean = false) {
            context.startActivity(
                Intent(context, NeuGoHomeActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    .putExtra(EXTRA_HOME, home)
            )
        }
    }

    /** Opens the first address something on the phone can show. */
    private fun view(vararg urls: String) {
        for (url in urls) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                return
            } catch (e: ActivityNotFoundException) {
                // try the next address
            }
        }
    }
}

/** What the screens can ask the rest of the app to do. */
class Actions(
    /** Opens the Python playground, with a lesson's code when given. */
    val python: (code: String?) -> Unit,
    /** Opens typing practice, on a lesson's keys when given. */
    val typing: (keys: String?, lessonId: String?) -> Unit,
    /** The signed-in person's name; null when nobody is signed in. */
    val userName: () -> String?,
    /** A count that goes up when Home is asked for from outside these screens. */
    val homeAsked: () -> Int,
    val signIn: () -> Unit,
    val signOut: () -> Unit,
    val isInstalled: (pkg: String) -> Boolean,
    val openApp: (pkg: String) -> Unit,
    val install: (pkg: String) -> Unit,
    val video: (youtubeId: String) -> Unit,
    /** Opens a link from a lesson in the browser. */
    val link: (url: String) -> Unit,
    /** Opens this app's page on Play, to rate it. */
    val rate: () -> Unit,
)

/**
 * The screens and the way between them. The place is one saved string, a back stack like
 * "home|course/python|page/python/c89/3", so it survives rotation and the app being put away.
 */
@Composable
fun NeuGoApp(actions: Actions) {
    val context = LocalContext.current
    val pack by produceState<ContentPack?>(null) { value = withContext(Dispatchers.IO) { ContentStore.load(context) } }
    val store = remember { ProgressStore(context) }
    var progress by remember { mutableStateOf(store.read()) }
    var stack by rememberSaveable { mutableStateOf("home") }
    val rateStore = remember { RateStore(context) }
    var rate by remember { mutableStateOf(rateStore.read()) }
    val signedIn = actions.userName() != null
    val renameStore = remember { RenameNoteStore(context) }
    var showRename by remember { mutableStateOf(renameStore.shouldShow()) }

    val homeAsked = actions.homeAsked()
    LaunchedEffect(homeAsked) { if (homeAsked > 0) stack = "home" }

    val routes = stack.split("|")
    val here = routes.last().split("/")
    // These read `stack` when they are called, never a copy from an earlier frame, so a button that
    // Compose did not redraw still goes to the right place.
    fun go(route: String) { stack = "$stack|$route" }
    fun back() { stack = stack.split("|").dropLast(1).joinToString("|").ifEmpty { "home" } }
    fun swap(route: String) { stack = (stack.split("|").dropLast(1) + route).joinToString("|") }
    BackHandler(enabled = routes.size > 1) { back() }

    Box(Modifier.fillMaxSize().background(NeuGo.bg).safeDrawingPadding()) {
        val content = pack
        if (content != null) {
        fun open(course: Course) {
            val pkg = course.appPackage
            when {
                !course.opensApp -> go("course/${course.id}")
                pkg != null && actions.isInstalled(pkg) -> actions.openApp(pkg)
                else -> go("app/${course.id}")
            }
        }
        when (here[0]) {
            "play" -> PlaygroundTab(content, actions, onOpen = { open(it) })
            "me" -> MeTab(actions)
            // Signing out while here leaves nothing to show, so it falls back to Me.
            "neugo" -> if (signedIn) NeuGoTab() else MeTab(actions)
            "course" -> content.course(here[1])?.let { course ->
                CourseScreen(course, progress, onBack = { back() }) { chapter -> go("page/${course.id}/${chapter.id}/${progress.resumeIndex(chapter)}") }
            }
            "page" -> {
                val course = content.course(here[1])
                val chapter = course?.chapter(here[2])
                val index = here[3].toInt()
                if (course != null && chapter != null) {
                    PageScreen(
                        course, chapter, index, actions, onBack = { back() },
                        done = progress.isDone(chapter.pages[index]),
                        onDone = { page ->
                            if (!page.isQuiz && !progress.isDone(page)) NeuGoEvents.log(NeuGoEvents.LESSON_COMPLETE, course.id, chapter.id)
                            progress = store.markDone(page.id)
                        },
                        onPrev = { swap("page/${course.id}/${chapter.id}/${index - 1}") },
                        onNext = { if (index + 1 < chapter.pages.size) swap("page/${course.id}/${chapter.id}/${index + 1}") else back() },
                    )
                }
            }
            "app" -> content.course(here[1])?.let { AppCourseScreen(it, actions, onBack = { back() }) }
            else -> HomeTab(
                content, progress, onMe = { stack = "me" }, onOpen = { open(it) },
                showRate = RateRule.shouldShow(rate, progress.done.size),
                onRate = {
                    NeuGoEvents.log(NeuGoEvents.RATE_CARD_TAPPED)
                    rate = rateStore.update(RateRule::rated)
                    actions.rate()
                },
                onRateLater = { rate = rateStore.update(RateRule::dismissed) },
                showRename = showRename,
                onRenameSeen = {
                    renameStore.dismiss()
                    showRename = false
                },
            )
        }
        if (here[0] == "home" || here[0] == "play" || here[0] == "me" || here[0] == "neugo") {
            TabBar(
                Modifier.align(Alignment.BottomCenter), here[0], member = signedIn,
                onHome = { stack = "home" }, onPlay = { stack = "play" }, onMember = { stack = "neugo" }, onMe = { stack = "me" },
            )
        }
        }
    }
}

/** Home: the list of courses, every card the same size. */
@Composable
private fun HomeTab(
    pack: ContentPack, progress: Progress, onMe: () -> Unit, onOpen: (Course) -> Unit,
    showRate: Boolean, onRate: () -> Unit, onRateLater: () -> Unit,
    showRename: Boolean, onRenameSeen: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = Dims.gutter, end = Dims.gutter, top = 20.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Image(painterResource(R.drawable.neugo_logo), contentDescription = "NeuGo Academy", modifier = Modifier.height(40.dp))
            RoundButton(R.drawable.ic_neugo_user, stringResource(R.string.neugo_tab_me), "home_sign_in", onMe)
        }
        Column {
            Title(stringResource(R.string.neugo_home_hello), size = 32)
            Note(stringResource(R.string.neugo_home_title), size = 16f)
        }
        if (showRename) RenameCard(onRenameSeen)
        pack.courses.forEachIndexed { i, course -> CourseCard(course, i, progress) { onOpen(course) } }
        ComingCard()
        if (showRate) RateCard(onRate, onRateLater)
    }
}

/** Shown once to people who had Meraki, until they close it. RenameNote decides who that is. */
@Composable
private fun RenameCard(onSeen: () -> Unit) {
    Card(Modifier.fillMaxWidth().testTag("rename_card"), color = NeuGo.purpleWash, gap = 4.dp) {
        Txt(stringResource(R.string.neugo_rename_title), display(20.sp, lineHeight = 25.sp), color = NeuGo.purpleDeep)
        Note(stringResource(R.string.neugo_rename_note), color = NeuGo.ink, size = 15f)
        Pill(stringResource(R.string.neugo_rename_ok), Modifier.padding(top = 6.dp).testTag("rename_ok").press(onClick = onSeen), bg = NeuGo.purple)
    }
}

/**
 * A small card at the foot of Home, never a pop-up and never in the middle of a lesson.
 * RateRule decides when it shows.
 */
@Composable
private fun RateCard(onRate: () -> Unit, onLater: () -> Unit) {
    // Counted once each time the card comes on screen.
    LaunchedEffect(Unit) { NeuGoEvents.log(NeuGoEvents.RATE_CARD_SHOWN) }
    Card(Modifier.fillMaxWidth().testTag("rate_card"), gap = 4.dp) {
        Txt(stringResource(R.string.neugo_rate_title), display(20.sp, lineHeight = 25.sp))
        Note(stringResource(R.string.neugo_rate_note), size = 15f)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Pill(stringResource(R.string.neugo_rate_yes), Modifier.testTag("rate_yes").press(onClick = onRate))
            TextLink(stringResource(R.string.neugo_not_now), Modifier.testTag("rate_later"), onClick = onLater)
        }
    }
}

private val cardColours = listOf(
    NeuGo.brand to NeuGo.brandDeep,
    NeuGo.purple to NeuGo.purpleDeep,
    NeuGo.brandDeep to Color(0xFF8A0F45),
    NeuGo.purpleDeep to Color(0xFF2F1C66),
)

@Composable
private fun CourseCard(course: Course, index: Int, progress: Progress, onClick: () -> Unit) {
    val (bg, lip) = cardColours[index % cardColours.size]
    val shape = RoundedCornerShape(Dims.cardRadius)
    val next = progress.nextChapter(course)
    Box(Modifier.fillMaxWidth().testTag("course_${course.id}").press(onClick = onClick).clip(shape).background(lip).padding(bottom = 5.dp)) {
        Row(
            Modifier.fillMaxWidth().height(94.dp).clip(shape).background(bg).padding(start = 20.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Label(
                    if (course.opensApp) stringResource(R.string.neugo_course_videos)
                    else stringResource(R.string.neugo_course_label, course.chapters.size),
                    color = NeuGo.white,
                )
                Txt(course.name, display(25.sp, lineHeight = 29.sp), color = NeuGo.white)
                Note(
                    when {
                        course.opensApp -> stringResource(R.string.neugo_course_opens_app, course.name)
                        next != null -> stringResource(R.string.neugo_course_next, next.name)
                        else -> stringResource(R.string.neugo_course_done)
                    },
                    color = NeuGo.white, size = 14f,
                )
            }
            Box(Modifier.size(54.dp).clip(CircleShape).background(NeuGo.white.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                if (course.opensApp) Icon(R.drawable.ic_neugo_out, NeuGo.white, 22.dp)
                else Txt("${progress.percent(course)}%", display(17.sp), color = NeuGo.white)
            }
        }
    }
}

/** Where NeuGo's own courses will sit once they are written. */
@Composable
private fun ComingCard() {
    val dash = Color(0xFFB9A7DA)
    Column(
        Modifier.fillMaxWidth().height(94.dp).drawBehind {
            drawRoundRect(
                dash, cornerRadius = CornerRadius(Dims.cardRadius.toPx()),
                style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))),
            )
        }.padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Label(stringResource(R.string.neugo_coming))
        Txt(stringResource(R.string.neugo_courses_new_title), display(25.sp, lineHeight = 29.sp), color = NeuGo.purpleDeep)
        Note(stringResource(R.string.neugo_courses_new_note), size = 14f)
    }
}

/** The floating tab bar. The tab we are on shows its name. */
@Composable
private fun TabBar(
    modifier: Modifier, here: String, member: Boolean,
    onHome: () -> Unit, onPlay: () -> Unit, onMember: () -> Unit, onMe: () -> Unit,
) {
    Row(
        modifier.padding(start = Dims.gutter, end = Dims.gutter, bottom = 18.dp).fillMaxWidth()
            .shadow(10.dp, CircleShape).clip(CircleShape).background(NeuGo.white).border(1.5.dp, NeuGo.line, CircleShape).padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // With four tabs the open one needs more of the bar for its name to fit.
        val wide = if (member) 2.2f else 1.7f
        Tab(R.drawable.ic_neugo_home, stringResource(R.string.neugo_home_tab_home), "tab_home", here == "home", wide, onHome)
        Tab(R.drawable.ic_neugo_code, stringResource(R.string.neugo_tab_playground), "tab_playground", here == "play", wide, onPlay)
        // The NeuGo tab is for signed-in people only (PRD 6.4).
        if (member) Tab(R.drawable.ic_neugo_spark, stringResource(R.string.neugo_tab_member), "tab_member", here == "neugo", wide, onMember)
        Tab(R.drawable.ic_neugo_user, stringResource(R.string.neugo_tab_me), "tab_me", here == "me", wide, onMe)
    }
}

@Composable
private fun RowScope.Tab(icon: Int, label: String, tag: String, selected: Boolean, wide: Float, onClick: () -> Unit) {
    Row(
        Modifier.weight(if (selected) wide else 1f).height(52.dp).testTag(tag).semantics { contentDescription = label }.press(onClick = onClick)
            .clip(CircleShape).background(if (selected) NeuGo.brand else Color.Transparent),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        Icon(icon, if (selected) NeuGo.white else NeuGo.inkA(0.62f), 24.dp)
        if (selected) Txt(label, display(16.sp), color = NeuGo.white)
    }
}
