package org.merakilearn.neugo

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.koin.java.KoinJavaComponent
import org.merakilearn.datasource.UserRepo

/**
 * When the phone may ask the website for something. As few requests as possible:
 *  - saving is always on the phone, and never waits for a network
 *  - work is sent at once; chapters read are sent together, when the learner leaves the app or
 *    after [READ_WAIT_MINUTES]
 *  - the answer to sending also brings the website's news, so the two are one request
 *  - with nothing to send, the website is asked at most once in [ASK_EVERY_MINUTES]
 *  - with no internet nothing is asked; Android starts [SyncWorker] when it is back
 */
object SyncRule {
    const val READ_WAIT_MINUTES = 10L
    const val ASK_EVERY_MINUTES = 15L

    /** An account the website does not know will not become a student in a few minutes. */
    const val ASK_UNKNOWN_EVERY_MINUTES = 6 * 60L

    fun mayAsk(state: SyncState, lastAsked: Long, now: Long): Boolean {
        val wait = if (state == SyncState.NOT_ON_SITE) ASK_UNKNOWN_EVERY_MINUTES else ASK_EVERY_MINUTES
        // A clock that was set back must not stop it for good.
        return now < lastAsked || now - lastAsked >= TimeUnit.MINUTES.toMillis(wait)
    }

    /** Whether to send what is waiting. Only an account the website does not know is held back. */
    fun maySend(state: SyncState, lastAsked: Long, now: Long) = state != SyncState.NOT_ON_SITE || mayAsk(state, lastAsked, now)
}

/** One member's data on this phone, for the screens and for [SyncWorker]. There is one per account. */
class MemberSync private constructor(private val context: Context, private val email: String) {
    private val store = MemberStore(context, email)
    private val progress = ProgressStore(context)
    private val oneAtATime = Mutex()
    private val _data = MutableStateFlow(store.read())
    private val _state = MutableStateFlow(store.syncState())

    val data: StateFlow<MemberData> get() = _data
    val state: StateFlow<SyncState> get() = _state

    var centre: Centre?
        get() = store.centre()
        set(value) = store.saveCentre(value!!)

    @Synchronized
    private fun change(edit: (MemberData) -> MemberData) {
        _data.value = store.write(edit(_data.value))
    }

    fun saveWork(chapterId: String, work: Work) {
        change { it.copy(work = it.work + (chapterId to work), unsent = it.unsent + chapterId) }
        SyncWorker.schedule(context, soon = true)
    }

    /** Only for work that has not reached the website. */
    fun removeWork(chapterId: String) = change { it.copy(work = it.work - chapterId, unsent = it.unsent - chapterId) }

    fun chapterRead() = SyncWorker.schedule(context, soon = false)

    /** The member opened the app or came back to it. */
    suspend fun arrived(course: Course) {
        store.claim(progress, course)
        if (SyncRule.mayAsk(state.value, store.lastAsked(), System.currentTimeMillis()) && online()) run(course)
        // What still waits is sent by Android once there is internet.
        if (waiting(course)) SyncWorker.schedule(context, soon = false)
    }

    /** The member left the app: send what they read, in one go. */
    fun left(course: Course) {
        if (waiting(course)) SyncWorker.schedule(context, soon = true)
    }

    fun waiting(course: Course) = !_data.value.toSend(course, progress.read()).isEmpty

    /** Sends only if something waits. False when it should be tried again later. */
    suspend fun sendWaiting(course: Course): Boolean {
        if (!waiting(course) || !SyncRule.maySend(state.value, store.lastAsked(), System.currentTimeMillis())) return true
        return run(course, onlyIfWaiting = true) != SyncState.FAILED
    }

    /** The member asked to check now. */
    suspend fun checkNow(course: Course) {
        if (online()) run(course) else _state.value = SyncState.FAILED
    }

    /**
     * Deletes the account on the website and then on this phone. The phone's copy goes only once the website
     * has said it is done, so a failed try loses nothing. Not stopped half way if the screen goes away.
     */
    suspend fun deleteAccount(): DeleteResult = withContext(NonCancellable + Dispatchers.IO) {
        // In turn with the other requests: work still being sent must not arrive after the account is gone.
        oneAtATime.withLock {
            val result = TrackerApi.of(context, email).deleteAccount()
            if (result == DeleteResult.DONE) {
                SyncWorker.cancel(context)
                store.forget(progress)
                EllaSync.forget(context, email)
                _data.value = MemberData()
                _state.value = SyncState.WAITING
                forget(email)
            }
            result
        }
    }

    /** One request: sends what waits, if anything, and takes in the website's answer. */
    private suspend fun run(course: Course, onlyIfWaiting: Boolean = false): SyncState = oneAtATime.withLock {
        withContext(Dispatchers.IO) {
            // Another request may have sent it while this one stood in line.
            if (onlyIfWaiting && !waiting(course)) return@withContext state.value.takeIf { it != SyncState.FAILED } ?: SyncState.DONE
            val result = try {
                val sent = _data.value.toSend(course, progress.read())
                val site = TrackerApi.sync(context, email, sent)
                change { it.merged(sent, site) }
                progress.markDone(course.chapters.filter { it.id in _data.value.siteDone }.flatMap { it.pages }.map { it.id })
                SyncState.DONE
            } catch (e: SyncException) {
                e.state
            }
            _state.value = result
            if (result == SyncState.DONE || result == SyncState.NOT_ON_SITE) store.asked(result, System.currentTimeMillis())
            result
        }
    }

    private fun online(): Boolean {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        return manager.getNetworkCapabilities(manager.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
    }

    companion object {
        private val all = mutableMapOf<String, MemberSync>()

        fun of(context: Context, email: String): MemberSync = synchronized(all) {
            all.getOrPut(MemberStore.accountKey(email)) { MemberSync(context.applicationContext, email) }
        }

        private fun forget(email: String) = synchronized(all) { all.remove(MemberStore.accountKey(email)) }
    }
}

/** Sends what waits, once there is internet, even when the app is closed. Makes no request when nothing waits. */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val users: UserRepo = KoinJavaComponent.get(UserRepo::class.java)
        val email = (if (users.isUserLoggedIn()) users.getCurrentUser()?.email else null)?.takeIf(Member::isMember)
        // Signed out: their work waits in their own file until they sign in again.
        val course = email?.let { withContext(Dispatchers.IO) { ContentStore.load(applicationContext) }.memberCourse } ?: return Result.success()
        val sent = MemberSync.of(applicationContext, email).sendWaiting(course)
        // After a few tries it is left for the next time the app is opened.
        return if (sent || runAttemptCount >= 5) Result.success() else Result.retry()
    }

    companion object {
        private const val NAME = "neugo_member_sync"

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(NAME)
        }

        /** [soon] replaces a longer wait. There is never more than one waiting, and it sends everything. */
        fun schedule(context: Context, soon: Boolean) {
            val request = OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
            if (!soon) request.setInitialDelay(SyncRule.READ_WAIT_MINUTES, TimeUnit.MINUTES)
            WorkManager.getInstance(context)
                .enqueueUniqueWork(NAME, if (soon) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP, request.build())
        }
    }
}
