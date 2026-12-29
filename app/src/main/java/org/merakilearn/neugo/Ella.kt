package org.merakilearn.neugo

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.JsonDataException
import com.squareup.moshi.Moshi
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.merakilearn.BuildConfig

/**
 * A NeuGo member's communication level. It is the level Ella, our app for speaking English, has
 * for them: NeuGo does not work one out. Ella knows the member by the same Google account, so
 * they have to sign in to Ella with it first.
 *
 *   1. POST auth/v1/token?grant_type=id_token   the member's Google token for an Ella sign-in
 *   2. GET  functions/v1/ella/v1/levels          their place on Ella's level map (it only reads)
 *
 * The level is kept on the phone, so the tab shows it with no internet.
 */
data class EllaLevel(val number: Int, val of: Int, val name: String)

enum class EllaState {
    /** Not asked yet. */
    WAITING,
    DONE,
    /** Ella has no learner for this Google account: they have not signed in to Ella with it. */
    NOT_IN_ELLA,
    /** NeuGo's own Google sign-in has run out. */
    SIGN_IN_AGAIN,
    /** No network, or Ella did not answer. */
    FAILED,
}

/** What the tab shows: the level last read, if any, and how the last try ended. */
data class EllaView(val level: EllaLevel? = null, val state: EllaState = EllaState.WAITING)

class EllaException(val state: EllaState) : Exception(state.name)

@JsonClass(generateAdapter = true)
data class EllaLevels(val levels: List<EllaLevelRow> = emptyList()) {
    /** The level the learner is on. Ella marks exactly one as "current". */
    val current get() = levels.firstOrNull { it.state == "current" }?.let { EllaLevel(it.number, levels.size, it.name) }
}

@JsonClass(generateAdapter = true)
data class EllaLevelRow(val number: Int, val name: String, val state: String = "")

@JsonClass(generateAdapter = true)
data class EllaSession(@Json(name = "access_token") val accessToken: String, @Json(name = "expires_in") val expiresIn: Long = 0)

@JsonClass(generateAdapter = true)
data class EllaSignIn(val provider: String, @Json(name = "id_token") val idToken: String)

/** When the phone may ask Ella. A level moves slowly, so it is asked for rarely. */
object EllaRule {
    const val ASK_EVERY_MINUTES = 6 * 60L

    /** Someone told to sign in to Ella may do it and come straight back. */
    const val ASK_AGAIN_MINUTES = 15L

    fun mayAsk(state: EllaState, lastAsked: Long, now: Long): Boolean {
        val wait = if (state == EllaState.DONE) ASK_EVERY_MINUTES else ASK_AGAIN_MINUTES
        // A clock that was set back must not stop it for good.
        return now < lastAsked || now - lastAsked >= TimeUnit.MINUTES.toMillis(wait)
    }

    /** What Ella's answer to the level map means. */
    fun stateFor(code: Int) = when (code) {
        // 404 with code "no_learner": the account has no learner in Ella.
        404 -> EllaState.NOT_IN_ELLA
        else -> EllaState.FAILED
    }
}

/** Talks to Ella's server. [google] gives a current Google token for the member. */
class EllaApi(private val baseUrl: String, private val key: String, private val google: () -> String) {
    private val moshi = Moshi.Builder().build()

    /** The member's level, or an [EllaException] saying why there is none. Call it off the main thread. */
    fun level(): EllaLevel {
        try {
            val levels = Request.Builder().url(baseUrl + "functions/v1/ella/v1/levels").header("apikey", key)
                // Ella's server refuses old builds of its own app. This says the request is not from one.
                .header("x-ella-client", "neugo").header("Authorization", "Bearer ${session()}")
            client.newCall(levels.build()).execute().use { response ->
                if (response.code == 401) session = null
                if (!response.isSuccessful) throw EllaException(EllaRule.stateFor(response.code))
                return moshi.adapter(EllaLevels::class.java).fromJson(response.body!!.source())!!.current ?: throw EllaException(EllaState.FAILED)
            }
        } catch (e: IOException) {
            throw EllaException(EllaState.FAILED)
        } catch (e: JsonDataException) {
            throw EllaException(EllaState.FAILED)
        }
    }

    /** An Ella sign-in for the member, kept in memory until it runs out. Nothing of it is written to the phone. */
    private fun session(): String {
        session?.takeIf { System.currentTimeMillis() < it.second }?.let { return it.first }
        val body = moshi.adapter(EllaSignIn::class.java).toJson(EllaSignIn("google", google())).toRequestBody("application/json".toMediaType())
        val request = Request.Builder().url(baseUrl + "auth/v1/token?grant_type=id_token").header("apikey", key).post(body).build()
        client.newCall(request).execute().use { response ->
            // Ella refuses a Google token made for an app it does not know.
            if (!response.isSuccessful) throw EllaException(EllaState.FAILED)
            val got = moshi.adapter(EllaSession::class.java).fromJson(response.body!!.source())!!
            // Stop a minute early, so it does not run out on the way.
            session = got.accessToken to System.currentTimeMillis() + TimeUnit.SECONDS.toMillis((got.expiresIn - 60).coerceAtLeast(0))
            return got.accessToken
        }
    }

    private var session: Pair<String, Long>? = null

    companion object {
        private val client by lazy { OkHttpClient.Builder().callTimeout(30, TimeUnit.SECONDS).build() }
    }
}

/** The level and when Ella was last asked, in the member's own file. */
class EllaStore(context: Context, email: String) {
    private val prefs = context.applicationContext.getSharedPreferences("neugo_ella_${MemberStore.accountKey(email)}", Context.MODE_PRIVATE)

    fun read(): EllaView {
        val number = prefs.getInt(NUMBER, 0)
        val level = if (number > 0) EllaLevel(number, prefs.getInt(OF, 0), prefs.getString(NAME, "").orEmpty()) else null
        return EllaView(level, EllaState.entries.firstOrNull { it.name == prefs.getString(STATE, null) } ?: EllaState.WAITING)
    }

    fun lastAsked() = prefs.getLong(ASKED, 0)

    /** Keeps the answer. A level read earlier stays unless Ella says the account has no learner. */
    fun write(view: EllaView, at: Long) {
        prefs.edit().apply {
            putString(STATE, view.state.name).putLong(ASKED, at)
            if (view.level != null) putInt(NUMBER, view.level.number).putInt(OF, view.level.of).putString(NAME, view.level.name)
            else remove(NUMBER).remove(OF).remove(NAME)
        }.apply()
    }

    private companion object {
        const val NUMBER = "level_number"
        const val OF = "level_of"
        const val NAME = "level_name"
        const val STATE = "state"
        const val ASKED = "last_asked"
    }
}

/** One member's Ella level, for the NeuGo tab. There is one per account. */
class EllaSync private constructor(private val context: Context, private val email: String) {
    private val store = EllaStore(context, email)
    private val oneAtATime = Mutex()
    private val api = EllaApi(BuildConfig.ELLA_URL, BuildConfig.ELLA_KEY) { googleToken() }
    private val _view = MutableStateFlow(store.read())

    val view: StateFlow<EllaView> get() = _view

    /** The member opened the app or came back to it. */
    suspend fun arrived() {
        if (EllaRule.mayAsk(_view.value.state, store.lastAsked(), System.currentTimeMillis()) && online()) ask()
    }

    /** The member asked to check now, or came back from Ella. */
    suspend fun checkNow() {
        if (online()) ask() else _view.value = _view.value.copy(state = EllaState.FAILED)
    }

    private suspend fun ask() = oneAtATime.withLock {
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val next = try {
                EllaView(api.level(), EllaState.DONE)
            } catch (e: EllaException) {
                // Only "no learner" takes away a level read before; a failed try keeps showing it.
                EllaView(_view.value.level.takeIf { e.state != EllaState.NOT_IN_ELLA }, e.state)
            }
            // A failed try is not remembered, so the next visit asks again.
            if (next.state == EllaState.DONE || next.state == EllaState.NOT_IN_ELLA) store.write(next, now)
            _view.value = next
        }
    }

    private fun googleToken() = try {
        GoogleAccount.token(context, email)
    } catch (e: SyncException) {
        throw EllaException(if (e.state == SyncState.SIGN_IN_AGAIN) EllaState.SIGN_IN_AGAIN else EllaState.FAILED)
    }

    private fun online(): Boolean {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        return manager.getNetworkCapabilities(manager.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
    }

    companion object {
        /** Ella's app on Play. */
        const val APP = "org.navgurukul.ellatutor"

        private val all = mutableMapOf<String, EllaSync>()

        fun of(context: Context, email: String): EllaSync = synchronized(all) {
            all.getOrPut(MemberStore.accountKey(email)) { EllaSync(context.applicationContext, email) }
        }
    }
}
