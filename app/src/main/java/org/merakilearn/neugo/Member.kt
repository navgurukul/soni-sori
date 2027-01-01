package org.merakilearn.neugo

import android.content.Context
import java.net.URI
import java.net.URLDecoder

/**
 * The NeuGo member part of the app. Everything here is worked out and kept on the phone, so it works
 * with no network; Tracker.kt shares it with the NeuGo website. Plain Kotlin apart from
 * [MemberStore]; the rules are tested in MemberTest.
 */
object Member {
    private val domains = setOf("neugo.academy", "navgurukul.org")

    /** A member is someone signed in with a NeuGo or NavGurukul Google account. */
    fun isMember(email: String?): Boolean {
        val parts = email.orEmpty().trim().lowercase().split("@")
        return parts.size == 2 && parts[0].isNotEmpty() && parts[1] in domains
    }
}

/** A NeuGo centre. [id] is the word used in a referral link, and what is saved. */
enum class Centre(val id: String) {
    PUNE("pune"),
    IGATPURI("igatpuri");

    companion object {
        fun of(id: String?) = entries.firstOrNull { it.id == id?.trim()?.lowercase() }
    }
}

/**
 * The link a NeuGo student installs from:
 * play.google.com/store/apps/details?id=org.merakilearn&referrer=utm_source%3Dneugo%26utm_campaign%3Dpune
 *
 * Keep numbers out of it: the old Meraki sign-in reads any number in a referrer as a partner's id.
 * A link never makes someone a member, only signing in does.
 */
class Referral(val fromNeuGo: Boolean, val centre: Centre?) {
    companion object {
        fun parse(referrer: String?): Referral {
            val text = try {
                URLDecoder.decode(referrer.orEmpty(), "UTF-8")
            } catch (e: IllegalArgumentException) {
                ""
            }
            val parts = text.split("&").associate { it.substringBefore("=") to it.substringAfter("=", "") }
            val ours = parts["utm_source"].equals("neugo", ignoreCase = true)
            return Referral(ours, if (ours) Centre.of(parts["utm_campaign"]) else null)
        }
    }
}

/**
 * The levels of the NeuGo learning path, with the chapters of each, as the NeuGo Tracker has them.
 * [START] comes before Level A.
 */
enum class Level(val letter: String?, val chapterIds: List<String>) {
    START(null, listOf("welcome", "culture", "culture-activities")),
    A("A", listOf("induction", "google-workspace", "google-slides", "google-docs")),
    B(
        "B",
        listOf(
            "google-sheets", "gmail", "google-calendar", "google-meet", "google-drive",
            "google-forms", "google-sites", "microsoft-tools", "zoho",
        ),
    ),
    C("C", listOf("canva", "canva-ai")),
    D("D", listOf("ai-tools"));

    companion object {
        /** True for a chapter the levels count, which is one that is shared with the website. */
        fun has(chapterId: String) = entries.any { chapterId in it.chapterIds }
    }
}

/** Work a member saved for a chapter: a link to it, and a note for the mentor if they wrote one. */
data class Work(val link: String, val note: String = "")

/**
 * Where a member is on the path: from the pages they have read, the work they have saved, and the
 * chapters the website already counts as finished ([siteDone]).
 */
class MemberPath(
    private val course: Course, private val progress: Progress, private val work: Map<String, Work>,
    private val siteDone: Set<String> = emptySet(),
) {

    /** The chapters that ask for work, in order. The others are finished by reading them. */
    val workChapters = course.chapters.filter { asksForWork(it.id) }

    fun chapters(level: Level) = level.chapterIds.mapNotNull(course::chapter)

    fun isDone(chapter: Chapter) =
        chapter.id in siteDone || isRead(chapter) && (!asksForWork(chapter.id) || chapter.id in work)

    /**
     * Every page read. A member who has saved their work knows the task, so the assessment page counts
     * as read then: work saved before the app had these pages still finishes its chapter.
     */
    private fun isRead(chapter: Chapter) =
        chapter.pages.isNotEmpty() && chapter.pages.all { progress.isDone(it) || it.task && chapter.id in work }

    fun doneIn(level: Level) = chapters(level).count(::isDone)

    /** The first level with something left to do; the last one when all is done. */
    val level get() = Level.entries.firstOrNull { doneIn(it) < chapters(it).size } ?: Level.entries.last()

    /** What to do next, or null when the whole path is done. */
    val next get() = Level.entries.flatMap(::chapters).firstOrNull { !isDone(it) }

    /** True when [next] has been read and only its work is left. */
    val nextIsWork get() = next?.let(::isRead) ?: false

    companion object {
        private val readOnly = setOf("welcome", "culture", "culture-activities", "google-workspace")

        fun asksForWork(chapterId: String) = chapterId !in readOnly
    }
}

object WorkRule {
    /** The longest link and note the website takes. */
    const val MAX = 500

    /** The link as it should be saved, or null when it is not a web link. "docs.google.com/x" gets its https. */
    fun cleanLink(typed: String): String? {
        val text = typed.trim()
        if (text.isEmpty() || text.length > MAX - 8 || text.any(Char::isWhitespace)) return null
        val link = if ("://" in text) text else "https://$text"
        val uri = try {
            URI(link)
        } catch (e: java.net.URISyntaxException) {
            return null
        }
        val web = uri.scheme.equals("https", true) || uri.scheme.equals("http", true)
        return link.takeIf { web && uri.host.orEmpty().trim('.').contains('.') }
    }

    /** What is sent to the mentor when the member taps Share. */
    fun shareText(chapter: String, work: Work) = listOf("NeuGo: $chapter", work.link, work.note).filter { it.isNotBlank() }.joinToString("\n")
}

/**
 * One member's work and centre on this phone, and what the website last said. Each account has its
 * own file, so people who share a phone never see or send each other's.
 */
class MemberStore(context: Context, email: String) {
    private val account = accountKey(email)
    private val prefs = context.applicationContext.getSharedPreferences("neugo_member_$account", Context.MODE_PRIVATE)

    /** Gives this account its own course progress on a phone where someone else was signed in before. */
    fun claim(progress: ProgressStore, course: Course) = progress.switchTo(account, course.pages.map { it.id }.toSet())

    /** Removes everything this phone keeps for the account. */
    fun forget(progress: ProgressStore) {
        prefs.edit().clear().commit()
        progress.forget(account)
    }

    fun read() = MemberData(
        work = texts(LINK).mapValues { (id, link) -> Work(link, prefs.getString(NOTE + id, "").orEmpty()) },
        unsent = set(UNSENT),
        siteDone = set(SITE_DONE),
        feedback = texts(FEEDBACK),
        siteCentre = Centre.of(prefs.getString(SITE_CENTRE, null)),
    )

    fun write(data: MemberData): MemberData {
        prefs.edit().apply {
            prefs.all.keys.filter { it.startsWith(LINK) || it.startsWith(NOTE) || it.startsWith(FEEDBACK) }.forEach(::remove)
            data.work.forEach { (id, work) -> putString(LINK + id, work.link).putString(NOTE + id, work.note) }
            data.feedback.forEach { (id, text) -> putString(FEEDBACK + id, text) }
            putStringSet(UNSENT, data.unsent)
            putStringSet(SITE_DONE, data.siteDone)
            putString(SITE_CENTRE, data.siteCentre?.id)
        }.apply()
        return data
    }

    /** How the last request ended, and when the website was last asked. */
    fun syncState() = SyncState.entries.firstOrNull { it.name == prefs.getString(SYNC, null) } ?: SyncState.WAITING

    fun lastAsked() = prefs.getLong(ASKED, 0)

    fun asked(state: SyncState, at: Long) = prefs.edit().putString(SYNC, state.name).putLong(ASKED, at).apply()

    fun centre() = Centre.of(prefs.getString(CENTRE, null))

    fun saveCentre(centre: Centre) = prefs.edit().putString(CENTRE, centre.id).apply()

    private fun texts(prefix: String) = prefs.all.keys.filter { it.startsWith(prefix) }
        .associate { it.removePrefix(prefix) to prefs.getString(it, "").orEmpty() }

    private fun set(key: String) = prefs.getStringSet(key, emptySet())!!.toSet()

    companion object {
        // Never rename: members' work is stored under these, with the chapter's id.
        private const val LINK = "work_link_"
        private const val NOTE = "work_note_"
        private const val FEEDBACK = "feedback_"
        private const val UNSENT = "unsent"
        private const val SITE_DONE = "site_done"
        private const val SITE_CENTRE = "site_centre"
        private const val CENTRE = "centre"
        private const val SYNC = "sync_state"
        private const val ASKED = "last_asked"

        /** Names the account's file without writing the email in it. */
        fun accountKey(email: String) = java.util.UUID.nameUUIDFromBytes(email.trim().lowercase().toByteArray()).toString()
    }
}
