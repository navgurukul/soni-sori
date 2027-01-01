package org.merakilearn.neugo

import android.content.Context
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.tasks.Tasks
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import java.io.IOException
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.merakilearn.BuildConfig
import org.merakilearn.R

/*
 * A member's progress is one record, shared with the NeuGo website (the neugo-dashboard repo), so
 * it is the same whichever they use. The phone stays the first place everything is saved: the app
 * works with no network, and what was done is sent when there is internet (MemberSync.kt).
 *
 * GET  api/app/progress  what the website has
 * POST api/app/progress  what was done here, answered with what the website has after saving it
 * DELETE api/app/account  deletes the student and everything the website has about them
 */

@JsonClass(generateAdapter = true)
data class TrackerReply(val data: TrackerProgress)

@JsonClass(generateAdapter = true)
data class TrackerProgress(val campus: String? = null, val modules: List<TrackerModule>, val refused: List<TrackerRefused> = emptyList())

/** [slug] is the chapter's id: the two are the same words on the website and in the app. */
@JsonClass(generateAdapter = true)
data class TrackerModule(val slug: String, val state: String, val attempt: TrackerAttempt? = null)

@JsonClass(generateAdapter = true)
data class TrackerAttempt(val submissionUrl: String = "", val note: String = "", val feedback: String = "")

@JsonClass(generateAdapter = true)
data class TrackerRefused(val slug: String)

@JsonClass(generateAdapter = true)
data class TrackerUpdate(val read: List<String>, val work: List<TrackerWork>) {
    val isEmpty get() = read.isEmpty() && work.isEmpty()
}

@JsonClass(generateAdapter = true)
data class TrackerWork(val slug: String, val submissionUrl: String, val note: String)

/** What the phone knows of a member: their work, and what the website last said. */
data class MemberData(
    val work: Map<String, Work> = emptyMap(),
    /** Chapters whose work was saved here and has not reached the website. */
    val unsent: Set<String> = emptySet(),
    /** Chapters the website counts as finished. */
    val siteDone: Set<String> = emptySet(),
    val feedback: Map<String, String> = emptyMap(),
    val siteCentre: Centre? = null,
) {
    /** What the website does not have yet. Chapters with work go when the work is saved, the others once read. */
    fun toSend(course: Course, progress: Progress) = TrackerUpdate(
        read = course.chapters.filter { !MemberPath.asksForWork(it.id) && it.id !in siteDone && progress.isDone(it) }.map { it.id },
        work = unsent.mapNotNull { id -> work[id]?.let { TrackerWork(id, it.link, it.note) } },
    )

    /** This, brought up to date with the website's answer to [sent]. Work saved here meanwhile is kept. */
    fun merged(sent: TrackerUpdate, site: TrackerProgress): MemberData {
        val refused = site.refused.map { it.slug }.toSet()
        val arrived = sent.work.filter { it.slug !in refused && work[it.slug] == Work(it.submissionUrl, it.note) }.map { it.slug }
        val stillUnsent = unsent - arrived.toSet()
        val attempts = site.modules.mapNotNull { m -> m.attempt?.takeIf { it.submissionUrl.isNotEmpty() }?.let { m.slug to it } }.toMap()
        return copy(
            work = work + attempts.filterKeys { it !in stillUnsent }.mapValues { Work(it.value.submissionUrl, it.value.note) },
            unsent = stillUnsent,
            siteDone = site.modules.filter { it.state == "completed" }.map { it.slug }.toSet(),
            feedback = attempts.mapValues { it.value.feedback }.filterValues { it.isNotBlank() } - stillUnsent,
            siteCentre = Centre.of(site.campus),
        )
    }
}

enum class SyncState {
    /** Not tried yet since the app was opened. */
    WAITING,
    DONE,
    /** No network, or the website did not answer. It is tried again by itself. */
    FAILED,
    /** The website has no student with this account, for example a mentor. The phone keeps everything itself. */
    NOT_ON_SITE,
    SIGN_IN_AGAIN,
}

/** How "Delete my account" ended. */
enum class DeleteResult {
    /** The website has nothing about them any more, and neither has this phone. */
    DONE,
    SIGN_IN_AGAIN,
    /** The website does not delete this account from the app: an admin, or a student whose account is off. */
    ASK_NEUGO,
    /** No network, or the website did not answer. Nothing was deleted here. */
    FAILED;

    companion object {
        /**
         * What the website's answer means. A 404 counts as done only when it says there is no such person
         * ([code] "NO_RECORD"): a website without this endpoint also answers 404, and has deleted nothing.
         */
        fun of(status: Int, code: String?) = when {
            status == 200 || status == 404 && code == "NO_RECORD" -> DONE
            status == 401 -> SIGN_IN_AGAIN
            status == 403 -> ASK_NEUGO
            else -> FAILED
        }
    }
}

@JsonClass(generateAdapter = true)
data class TrackerProblem(val code: String? = null)

class SyncException(val state: SyncState) : Exception(state.name)

/** Talks to the website. Every call carries a fresh Google token, so the app keeps no password or session. */
class TrackerApi(private val baseUrl: String, private val token: () -> String) {
    private val moshi = Moshi.Builder().build()

    /** Sends [update], or only asks when there is nothing to send. Call it off the main thread. */
    fun sync(update: TrackerUpdate): TrackerProgress {
        val request = Request.Builder().url(baseUrl + "api/app/progress").header("Authorization", "Bearer ${token()}")
        if (!update.isEmpty) {
            request.post(moshi.adapter(TrackerUpdate::class.java).toJson(update).toRequestBody("application/json".toMediaType()))
        }
        try {
            client.newCall(request.build()).execute().use { response ->
                if (!response.isSuccessful) throw SyncException(stateFor(response.code))
                return moshi.adapter(TrackerReply::class.java).fromJson(response.body!!.source())!!.data
            }
        } catch (e: IOException) {
            throw SyncException(SyncState.FAILED)
        } catch (e: com.squareup.moshi.JsonDataException) {
            throw SyncException(SyncState.FAILED)
        }
    }

    /** Deletes the member's student record and all their data on the website. Call it off the main thread. */
    fun deleteAccount(): DeleteResult = try {
        val request = Request.Builder().url(baseUrl + "api/app/account").header("Authorization", "Bearer ${token()}").delete().build()
        client.newCall(request).execute().use { response ->
            val problem = if (response.isSuccessful) null else try {
                moshi.adapter(TrackerProblem::class.java).fromJson(response.body!!.source())
            } catch (e: com.squareup.moshi.JsonDataException) {
                null
            } catch (e: com.squareup.moshi.JsonEncodingException) {
                null
            }
            DeleteResult.of(response.code, problem?.code)
        }
    } catch (e: IOException) {
        DeleteResult.FAILED
    } catch (e: SyncException) {
        if (e.state == SyncState.SIGN_IN_AGAIN) DeleteResult.SIGN_IN_AGAIN else DeleteResult.FAILED
    }

    companion object {
        private val client by lazy { OkHttpClient.Builder().callTimeout(30, TimeUnit.SECONDS).build() }

        fun stateFor(code: Int) = when (code) {
            401 -> SyncState.SIGN_IN_AGAIN
            403, 404 -> SyncState.NOT_ON_SITE
            else -> SyncState.FAILED
        }

        suspend fun sync(context: Context, email: String, update: TrackerUpdate): TrackerProgress = withContext(Dispatchers.IO) {
            of(context, email).sync(update)
        }

        fun of(context: Context, email: String) = TrackerApi(BuildConfig.TRACKER_URL) { GoogleAccount.token(context, email) }
    }
}

/** The Google account picked on the sign-in screen. */
object GoogleAccount {
    fun client(context: Context): GoogleSignInClient = GoogleSignIn.getClient(
        context,
        GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail().requestIdToken(context.getString(R.string.server_client_id)).build(),
    )

    /** A current token for [email], without showing anything. Google renews it when the old one has run out. */
    fun token(context: Context, email: String): String {
        val account = try {
            Tasks.await(client(context).silentSignIn(), 20, TimeUnit.SECONDS)
        } catch (e: ExecutionException) {
            val signedOut = (e.cause as? ApiException)?.statusCode == CommonStatusCodes.SIGN_IN_REQUIRED
            throw SyncException(if (signedOut) SyncState.SIGN_IN_AGAIN else SyncState.FAILED)
        } catch (e: java.util.concurrent.TimeoutException) {
            throw SyncException(SyncState.FAILED)
        }
        // Never send one person's progress as another.
        if (!account.email.equals(email, ignoreCase = true)) throw SyncException(SyncState.SIGN_IN_AGAIN)
        return account.idToken ?: throw SyncException(SyncState.SIGN_IN_AGAIN)
    }
}
