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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext
import org.koin.android.ext.android.inject
import org.merakilearn.R
import org.merakilearn.core.datasource.Config
import org.merakilearn.core.navigator.MerakiNavigator
import org.merakilearn.core.navigator.Mode
import org.merakilearn.datasource.UserRepo
import android.content.Context
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import org.merakilearn.neugo.Chapter
import org.merakilearn.neugo.ContentPack
import org.merakilearn.neugo.ContentRefresh
import org.merakilearn.neugo.ContentStore
import org.merakilearn.neugo.Course
import org.merakilearn.neugo.CourseLang
import org.merakilearn.neugo.CourseLangStore
import org.merakilearn.neugo.GoogleAccount
import org.merakilearn.neugo.Level
import org.merakilearn.neugo.Member
import org.merakilearn.neugo.MemberData
import org.merakilearn.neugo.MemberPath
import org.merakilearn.neugo.EllaSync
import org.merakilearn.neugo.EllaView
import org.merakilearn.neugo.DeleteResult
import org.merakilearn.neugo.MemberSync
import org.merakilearn.neugo.Referral
import org.merakilearn.neugo.Progress
import org.merakilearn.neugo.ProgressStore
import org.merakilearn.neugo.RateRule
import org.merakilearn.neugo.RenameNoteStore
import org.merakilearn.neugo.RateStore
import org.merakilearn.neugo.SyncState
import org.merakilearn.core.events.NeuGoEvents
import androidx.compose.runtime.LaunchedEffect
import org.merakilearn.ui.onboarding.OnBoardingActivity
import org.navgurukul.progress.SharedProgress

/**
 * NeuGo Academy: opens straight into learning, with no sign-in.
 * Home is the list of courses, Playground has its own tab, and Me is the signed-in part.
 */
class NeuGoHomeActivity : AppCompatActivity() {

    private val navigator: MerakiNavigator by inject()
    private val userRepo: UserRepo by inject()
    private val config: Config by inject()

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
            isMember = { memberEmail != null },
            memberEmail = { memberEmail },
            resumed = { resumed },
            referral = { Referral.parse(userRepo.installReferrer) },
            homeAsked = { homeAsked },
            signIn = { OnBoardingActivity.showLoginScreen(this) },
            signOut = {
                lifecycleScope.launch {
                    // Send what waits while we still can. With no internet it stays in their own file.
                    withTimeoutOrNull(5000) { withMember { sync, course -> sync.sendWaiting(course) } }
                    GoogleAccount.client(this@NeuGoHomeActivity).signOut()
                    if (userRepo.logOut()) readUser()
                }
            },
            deleteAccount = {
                val result = memberEmail?.let { MemberSync.of(this, it).deleteAccount() } ?: DeleteResult.SIGN_IN_AGAIN
                if (result == DeleteResult.DONE) {
                    // Google forgets that this app was allowed in, then the app signs out as usual.
                    GoogleAccount.client(this).revokeAccess()
                    if (userRepo.logOut()) readUser()
                }
                result
            },
            isInstalled = { pkg -> packageManager.getLaunchIntentForPackage(pkg) != null },
            openApp = { pkg -> packageManager.getLaunchIntentForPackage(pkg)?.let(::startActivity) },
            install = { pkg -> view("market://details?id=$pkg", "https://play.google.com/store/apps/details?id=$pkg") },
            video = { id -> view("vnd.youtube:$id", "https://www.youtube.com/watch?v=$id") },
            link = { url -> view(url) },
            share = { text ->
                startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null))
            },
            rate = { view("market://details?id=$packageName", "https://play.google.com/store/apps/details?id=$packageName") },
            // The same address the old Meraki profile screen opened; it can be changed without a release.
            privacy = { navigator.openCustomTab(config.getValue(Config.PRIVACY_POLICY), this) },
        )
        setContent { NeuGoTheme { NeuGoApp(actions) } }
    }

    /** The signed-in person's name, or null. Read again on every return, so signing in shows at once. */
    private var userName by mutableStateOf<String?>(null)

    /** Their email when they signed in with a NeuGo or NavGurukul account, else null. */
    private var memberEmail by mutableStateOf<String?>(null)

    /** Goes up on every return to the app, which is when progress is shared with the website. */
    private var resumed by mutableStateOf(0)

    override fun onResume() {
        super.onResume()
        readUser()
        resumed++
    }

    override fun onStop() {
        super.onStop()
        lifecycleScope.launch { withMember { sync, course -> sync.left(course) } }
    }

    private suspend fun withMember(use: suspend (MemberSync, Course) -> Unit) {
        val email = memberEmail ?: return
        val course = withContext(Dispatchers.IO) { ContentStore.load(applicationContext) }.memberCourse ?: return
        use(MemberSync.of(this, email), course)
    }

    private fun readUser() {
        val user = if (userRepo.isUserLoggedIn()) userRepo.getCurrentUser() else null
        userName = if (userRepo.isUserLoggedIn()) user?.name.orEmpty() else null
        memberEmail = user?.email?.takeIf(Member::isMember)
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
    /** True when they are signed in with a NeuGo or NavGurukul account. */
    val isMember: () -> Boolean,
    /** That account's email; null when they are not a member. */
    val memberEmail: () -> String?,
    /** A count that goes up on every return to the app. */
    val resumed: () -> Int,
    /** The link this app was installed from. */
    val referral: () -> Referral,
    /** A count that goes up when Home is asked for from outside these screens. */
    val homeAsked: () -> Int,
    val signIn: () -> Unit,
    val signOut: () -> Unit,
    /** Deletes a member's NeuGo account and data, on the website and here, and signs them out. */
    val deleteAccount: suspend () -> DeleteResult,
    val isInstalled: (pkg: String) -> Boolean,
    val openApp: (pkg: String) -> Unit,
    val install: (pkg: String) -> Unit,
    val video: (youtubeId: String) -> Unit,
    /** Opens a link from a lesson in the browser. */
    val link: (url: String) -> Unit,
    /** Offers text to the phone's other apps, such as WhatsApp or Gmail. */
    val share: (text: String) -> Unit,
    /** Opens this app's page on Play, to rate it. */
    val rate: () -> Unit,
    /** Opens the privacy policy. */
    val privacy: () -> Unit,
)

/**
 * The screens and the way between them. The place is one saved string, a back stack like
 * "home|course/python|page/python/c89/3", so it survives rotation and the app being put away.
 */
@Composable
fun NeuGoApp(actions: Actions) {
    val context = LocalContext.current
    val pack by produceState<ContentPack?>(null) { value = withContext(Dispatchers.IO) { ContentStore.load(context) } }
    // After the content is on screen, ask the backend for newer content, at most once a day.
    // What it brings is used the next time the app opens, so a lesson never changes while it is read.
    LaunchedEffect(pack != null) { if (pack != null) withContext(Dispatchers.IO) { ContentRefresh.run(context) } }
    val langStore = remember { CourseLangStore(context) }
    var lang by remember { mutableStateOf(langStore.read()) }
    val store = remember { ProgressStore(context) }
    var progress by remember { mutableStateOf(store.read()) }
    var stack by rememberSaveable { mutableStateOf("home") }
    val rateStore = remember { RateStore(context) }
    var rate by remember { mutableStateOf(rateStore.read()) }
    val email = actions.memberEmail()
    val member = email != null
    val scope = rememberCoroutineScope()
    val session = remember(email) { email?.let { MemberSync.of(context, it) } }
    val mine by remember(session) { session?.data ?: MutableStateFlow(MemberData()) }.collectAsState()
    val sync by remember(session) { session?.state ?: MutableStateFlow(SyncState.WAITING) }.collectAsState()
    var centre by remember(session) { mutableStateOf(session?.centre) }
    // Null when the app was built without Ella's address: the card is not shown.
    val ellaSync = remember(email) { email?.takeIf { EllaSync.ready }?.let { EllaSync.of(context, it) } }
    val ella by remember(ellaSync) { ellaSync?.view ?: MutableStateFlow(EllaView()) }.collectAsState()
    // True from the tap on Ella's button until the member is back: they may have signed in there.
    var wentToElla by rememberSaveable { mutableStateOf(false) }
    val renameStore = remember { RenameNoteStore(context) }
    // Says so on Me once, after an account was deleted. Signing in again clears it.
    var deleted by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(member) { if (member) deleted = false }
    var showRename by remember { mutableStateOf(renameStore.shouldShow()) }

    val homeAsked = actions.homeAsked()
    LaunchedEffect(homeAsked) { if (homeAsked > 0) stack = "home" }

    // Members only: their progress is shared with the NeuGo website. SyncRule says when.
    val resumed = actions.resumed()
    LaunchedEffect(session, pack != null, resumed) {
        val course = pack?.memberCourse
        if (session != null && course != null) session.arrived(course)
        progress = store.read()
    }
    // Asking signs the member in to Ella's server, so it is done only after a tap: on "Check now", or here
    // when they are back from Ella's app. Coming back from Play without installing it does not count.
    LaunchedEffect(ellaSync, resumed) {
        if (wentToElla) {
            wentToElla = false
            if (actions.isInstalled(EllaSync.APP)) ellaSync?.checkNow()
        }
    }
    LaunchedEffect(mine) { progress = store.read() }

    // The course whose last page was done a moment ago, until its "finished" screen has been shown.
    var justFinished by rememberSaveable { mutableStateOf<String?>(null) }

    // How far the learner is in our other apps on this phone, which they share themselves (SharedProgress).
    // Read again on every return, so practice just done in one of them shows at once.
    val appProgress by produceState(emptyMap<String, SharedProgress.Summary>(), pack, resumed) {
        val packages = pack?.courses.orEmpty().filter { it.opensApp }.mapNotNull { it.appPackage }
        value = withContext(Dispatchers.IO) {
            packages.mapNotNull { pkg -> SharedProgress.read(context.applicationContext, pkg)?.let { pkg to it } }.toMap()
        }
    }

    val routes = stack.split("|")
    val here = routes.last().split("/")
    // These read `stack` when they are called, never a copy from an earlier frame, so a button that
    // Compose did not redraw still goes to the right place.
    fun go(route: String) { stack = "$stack|$route" }
    fun back() { stack = stack.split("|").dropLast(1).joinToString("|").ifEmpty { "home" } }
    fun swap(route: String) { stack = (stack.split("|").dropLast(1) + route).joinToString("|") }
    BackHandler(enabled = routes.size > 1) { back() }

    // The four tab screens have the bar under them; every other screen uses the whole height.
    val onTab = here[0] == "home" || here[0] == "play" || here[0] == "me" || here[0] == "neugo"
    val showBar = onTab && pack != null
    Column(
        Modifier.fillMaxSize().background(NeuGo.bg)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
    // The bar keeps clear of the phone's own bar at the bottom; without it the screen does.
    val bottom = if (showBar) Modifier else Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
    Box(Modifier.weight(1f).fillMaxWidth().then(bottom)) {
        val loaded = pack
        if (loaded != null) {
        val content = remember(loaded, lang) { loaded.copy(courses = loaded.courses.map { it.inLang(lang) }) }
        val onLang = { picked: CourseLang ->
            lang = picked
            langStore.save(picked)
        }
        fun open(course: Course) {
            val pkg = course.appPackage
            when {
                !course.opensApp -> go("course/${course.id}")
                pkg != null && actions.isInstalled(pkg) -> actions.openApp(pkg)
                else -> go("app/${course.id}")
            }
        }
        // The member screens are for members only. Signing out while on one falls back to Me.
        // They name chapters in the app's language, not the one picked for reading courses, so this
        // is `loaded`. These chapters have no Hindi names yet, so in Hindi they show in English.
        val course = if (member && here[0] in memberScreens) loaded.memberCourse else null
        if (course != null) {
            val path = MemberPath(course, progress, mine.work, mine.siteDone)
            val chapter = here.getOrNull(1)?.let(course::chapter)
            fun page(of: Chapter, index: Int) = "page/${loaded.courseWith(of.id)?.id}/${of.id}/$index"
            when {
                here[0] == "work" && chapter != null -> WorkScreen(
                    chapter, mine, sync, onBack = { back() },
                    // The task is a page of the chapter. Coming from that page, going back shows it again.
                    onTask = chapter.taskIndex.takeIf { it >= 0 }?.let { at ->
                        val page = page(chapter, at)
                        ({ if (stack.split("|").dropLast(1).lastOrNull() == page) back() else go(page) })
                    },
                    onSave = { session?.saveWork(chapter.id, it) },
                    onRemove = { session?.removeWork(chapter.id) },
                    onShare = actions.share,
                )
                here[0] == "work" -> WorkListScreen(path, mine, sync, onBack = { back() }) { go("work/${it.id}") }
                else -> NeuGoTab(
                    path, mine, sync, waiting = !mine.toSend(course, progress).isEmpty, centre ?: actions.referral().centre,
                    onSignIn = actions.signIn, onCheck = { scope.launch { session?.checkNow(course) } },
                    ella = ella.takeIf { ellaSync != null }, account = email.orEmpty(), hasElla = actions.isInstalled(EllaSync.APP),
                    onElla = {
                        wentToElla = true
                        if (actions.isInstalled(EllaSync.APP)) actions.openApp(EllaSync.APP) else actions.install(EllaSync.APP)
                    },
                    onCheckElla = { scope.launch { ellaSync?.checkNow() } },
                    onRead = { go(page(it, progress.resumeIndex(it))) },
                    onWork = { go("work") }, onWorkFor = { go("work/${it.id}") },
                    onCentre = {
                        centre = it
                        session?.centre = it
                    },
                )
            }
        } else when (here[0]) {
            "play" -> PlaygroundTab(content, actions, onOpen = { open(it) })
            "me", in memberScreens -> MeTab(actions, deleted) { go("delete") }
            "delete" -> if (member) DeleteAccountScreen(actions, onBack = { back() }) {
                deleted = true
                stack = "me"
            } else MeTab(actions, deleted) { }
            "course" -> content.course(here[1])?.let { course ->
                CourseScreen(course, progress, lang, onLang, onBack = { back() }) { chapter -> go("page/${course.id}/${chapter.id}/${progress.resumeIndex(chapter)}") }
            }
            "page" -> {
                val course = content.course(here[1])
                val chapter = course?.chapter(here[2])
                val index = here[3].toInt()
                if (course != null && chapter != null) {
                    PageScreen(
                        course, chapter, index, actions, lang, onLang, onBack = { back() },
                        done = progress.isDone(chapter.pages[index]),
                        onDone = { page ->
                            if (!page.isQuiz && !progress.isDone(page)) NeuGoEvents.log(NeuGoEvents.LESSON_COMPLETE, course.id, chapter.id)
                            val wasDone = progress.isDone(chapter)
                            val courseWasDone = progress.isDone(course)
                            progress = store.markDone(page.id)
                            if (!courseWasDone && progress.isDone(course)) justFinished = course.id
                            if (member && Level.has(chapter.id) && !wasDone && progress.isDone(chapter)) session?.chapterRead()
                        },
                        onPrev = { swap("page/${course.id}/${chapter.id}/${index - 1}") },
                        onNext = {
                            when {
                                index + 1 < chapter.pages.size -> swap("page/${course.id}/${chapter.id}/${index + 1}")
                                // The page that finished the course: well done, and the next course.
                                justFinished == course.id -> {
                                    justFinished = null
                                    swap("finished/${course.id}")
                                }
                                else -> back()
                            }
                        },
                        onWork = if (member && Level.has(chapter.id)) ({ go("work/${chapter.id}") }) else null,
                    )
                }
            }
            "finished" -> content.course(here[1])?.let { course ->
                CourseFinishedScreen(
                    course, progress.nextCourse(content.courses, course), lang,
                    onNext = {
                        stack = "home"
                        open(it)
                    },
                    onHome = { stack = "home" },
                )
            }
            "app" -> content.course(here[1])?.let { AppCourseScreen(it, actions, onBack = { back() }) }
            else -> HomeTab(
                content, progress, appProgress, onMe = { stack = "me" }, onOpen = { open(it) },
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
        }
    }
    if (showBar) {
        TabBar(
            here[0], member = member,
            onHome = { stack = "home" }, onPlay = { stack = "play" }, onMember = { stack = "neugo" }, onMe = { stack = "me" },
        )
    }
    }
}

private val memberScreens = setOf("neugo", "work")

/** Home: the list of courses, every card the same size. */
@Composable
private fun HomeTab(
    pack: ContentPack, progress: Progress, appProgress: Map<String, SharedProgress.Summary>, onMe: () -> Unit, onOpen: (Course) -> Unit,
    showRate: Boolean, onRate: () -> Unit, onRateLater: () -> Unit,
    showRename: Boolean, onRenameSeen: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = Dims.gutter, end = Dims.gutter, top = 20.dp, bottom = 24.dp),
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
        pack.courses.forEachIndexed { i, course -> CourseCard(course, i, progress, appProgress[course.appPackage]) { onOpen(course) } }
        if (showRate) RateCard(onRate, onRateLater)
    }
}

/** Shown once to people who had Meraki, until they close it. RenameNote decides who that is. */
@Composable
private fun RenameCard(onSeen: () -> Unit) {
    Card(Modifier.fillMaxWidth().testTag("rename_card"), color = NeuGo.pinkWash, gap = 4.dp) {
        Txt(stringResource(R.string.neugo_rename_title), display(20.sp, lineHeight = 25.sp), color = NeuGo.pinkDeep)
        Note(stringResource(R.string.neugo_rename_note), color = NeuGo.ink, size = 15f)
        Pill(stringResource(R.string.neugo_rename_ok), Modifier.padding(top = 6.dp).testTag("rename_ok").press(onClick = onSeen), bg = NeuGo.pink)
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
    NeuGo.pink to NeuGo.pinkDeep,
    NeuGo.brandDeep to Color(0xFF5F2A94),
    NeuGo.pinkDeep to Color(0xFF96104A),
)

@Composable
private fun CourseCard(course: Course, index: Int, progress: Progress, inApp: SharedProgress.Summary?, onClick: () -> Unit) {
    val (bg, lip) = cardColours[index % cardColours.size]
    val shape = RoundedCornerShape(Dims.cardRadius)
    val next = progress.nextChapter(course)
    Box(Modifier.fillMaxWidth().testTag("course_${course.id}").press(onClick = onClick).clip(shape).background(lip).padding(bottom = 5.dp)) {
        Row(
            // At least as tall as Ella's card, and taller when the words need it: a narrow phone,
            // large text or a long name must not cut them.
            Modifier.fillMaxWidth().heightIn(min = 94.dp).clip(shape).background(bg).padding(start = 20.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Label(
                    if (course.opensApp) stringResource(R.string.neugo_course_videos)
                    else pluralStringResource(R.plurals.neugo_course_label, course.chapters.size, course.chapters.size),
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
                // An app that isn't here yet, or is too old to share its progress, keeps the "opens outside" icon.
                if (course.opensApp && inApp == null) Icon(R.drawable.ic_neugo_out, NeuGo.white, 22.dp)
                else Txt("${inApp?.percent() ?: progress.percent(course)}%", display(17.sp), color = NeuGo.white)
            }
        }
    }
}

/**
 * The tab bar. It is fixed to the bottom edge, under the screen and never over it, and every
 * tab shows its icon and its name. The tab we are on is in the brand colour.
 */
@Composable
private fun TabBar(
    here: String, member: Boolean,
    onHome: () -> Unit, onPlay: () -> Unit, onMember: () -> Unit, onMe: () -> Unit,
) {
    val tabs = buildList {
        add(TabItem("home", R.drawable.ic_neugo_home, stringResource(R.string.neugo_home_tab_home), "tab_home", onHome))
        add(TabItem("play", R.drawable.ic_neugo_code, stringResource(R.string.neugo_tab_playground), "tab_playground", onPlay))
        // The NeuGo tab is for members only (PRD 6.4).
        if (member) add(TabItem("neugo", R.drawable.ic_neugo_spark, stringResource(R.string.neugo_tab_member), "tab_member", onMember))
        add(TabItem("me", R.drawable.ic_neugo_user, stringResource(R.string.neugo_tab_me), "tab_me", onMe))
    }
    // Four names share a narrow phone, so a name grows a little with the phone's text size and
    // then stops.
    val density = LocalDensity.current
    // Synonym, the font for everything the interface says; Baloo 2 is for headings.
    val style = sans((13f * minOf(density.fontScale, TabTextScaleMax) / density.fontScale).sp, FontWeight.SemiBold)
    Column(Modifier.fillMaxWidth().background(NeuGo.white)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(NeuGo.line))
        Row(
            Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                .padding(horizontal = 4.dp),
        ) {
            tabs.forEach { tab ->
                val selected = tab.id == here
                val tint = if (selected) NeuGo.brand else NeuGo.inkA(0.62f)
                Column(
                    Modifier.weight(1f).height(TabHeight).testTag(tab.tag)
                        .semantics { contentDescription = tab.label }.press(onClick = tab.onClick),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
                ) {
                    Box(
                        Modifier.clip(CircleShape).background(if (selected) NeuGo.blush else Color.Transparent)
                            .padding(horizontal = 18.dp, vertical = 4.dp),
                    ) { Icon(tab.icon, tint, TabIcon) }
                    BasicText(
                        tab.label, style = style.merge(TextStyle(color = tint)),
                        maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private class TabItem(val id: String, val icon: Int, val label: String, val tag: String, val onClick: () -> Unit)

private val TabHeight = 64.dp
private val TabIcon = 24.dp
private const val TabTextScaleMax = 1.15f
