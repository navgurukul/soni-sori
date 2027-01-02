package org.merakilearn.neugo

import android.content.Context
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import org.merakilearn.BuildConfig
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Once a day, asks the NeuGo backend whether there is newer content, and if so downloads it,
 * checks it and keeps it on the phone. [ContentStore] uses it from the next time the app opens.
 *
 * Nothing here can stop learning: with no network, a server that is down or a pack that fails
 * [ContentCheck], the phone keeps the content it has.
 */
class ContentRefresh(
    private val api: Api?,
    private val now: () -> Long = System::currentTimeMillis,
) {
    /** The two calls of the NeuGo content API. Either may throw. */
    interface Api {
        fun version(): Int
        fun content(): String
    }

    enum class Outcome { OFF, TOO_SOON, UP_TO_DATE, SAVED, BAD_PACK, FAILED }

    /**
     * [current] is the version the phone holds. [lastAsked] is when the server last answered.
     * [save] keeps a good pack, [asked] records that the server answered.
     */
    fun run(current: Int, lastAsked: Long, save: (String) -> Unit, asked: (Long) -> Unit): Outcome {
        val api = api ?: return Outcome.OFF
        val time = now()
        // A clock set back must not stop the check for good, so a "last time" in the future is ignored.
        if (lastAsked in (time - DAY + 1)..time) return Outcome.TOO_SOON
        return try {
            if (api.version() <= current) {
                asked(time)
                return Outcome.UP_TO_DATE
            }
            val json = api.content()
            val pack = ContentStore.parse(json)
            // A bad pack is not asked for again today. It is fixed on the server by a new version.
            asked(time)
            if (pack.version <= current || ContentCheck.problem(pack) != null) return Outcome.BAD_PACK
            save(json)
            Outcome.SAVED
        } catch (e: Exception) {
            // No network, server down, or an answer that is not content. Try again next time the app opens.
            Outcome.FAILED
        }
    }

    companion object {
        const val DAY = 24 * 60 * 60 * 1000L
        private const val PREFS = "neugo_content"
        private const val LAST_ASKED = "last_asked"

        /** Runs the daily check for this app. Call off the main thread. */
        fun run(context: Context): Outcome {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val base = BuildConfig.NEUGO_API.trimEnd('/')
            return ContentRefresh(if (base.isEmpty()) null else HttpApi(base)).run(
                current = ContentStore.load(context).version,
                lastAsked = prefs.getLong(LAST_ASKED, 0),
                save = { json -> writeWhole(ContentStore.savedFile(context), json) },
                asked = { prefs.edit().putLong(LAST_ASKED, it).apply() },
            )
        }

        /** Writes beside the file and then swaps it in, so a half-written pack is never read. */
        private fun writeWhole(file: File, text: String) {
            file.parentFile?.mkdirs()
            val part = File(file.parentFile, file.name + ".part")
            part.writeText(text)
            if (!part.renameTo(file)) {
                part.delete()
                error("could not keep the new content")
            }
        }
    }
}

@JsonClass(generateAdapter = true)
data class ContentVersion(val version: Int)

/** The API over HTTP. Small waits and a size limit, since phones here are often on slow data. */
private class HttpApi(private val base: String) : ContentRefresh.Api {
    override fun version(): Int =
        Moshi.Builder().build().adapter(ContentVersion::class.java).fromJson(get("$base/neugo/content/version"))?.version
            ?: error("no version")

    override fun content(): String = get("$base/neugo/content")

    private fun get(url: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 10_000
            conn.readTimeout = 20_000
            conn.setRequestProperty("Accept", "application/json")
            if (conn.responseCode != 200) error("HTTP ${conn.responseCode}")
            val out = java.io.ByteArrayOutputStream()
            conn.inputStream.use { input ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    out.write(buffer, 0, n)
                    if (out.size() > MAX_BYTES) error("answer is too large")
                }
            }
            return out.toString("UTF-8")
        } finally {
            conn.disconnect()
        }
    }

    private companion object {
        const val MAX_BYTES = 20 * 1024 * 1024
    }
}
