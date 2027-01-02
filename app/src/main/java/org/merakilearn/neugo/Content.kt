package org.merakilearn.neugo

import android.content.Context
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi

/**
 * NeuGo Academy's course content: courses > chapters > pages.
 *
 * For now it ships inside the app (assets/neugo/content.json, built by tools/neugo_content_pack.py).
 * The new NeuGo backend will serve the same shape, so only [ContentStore] changes then.
 * Ids never change: learners' saved progress is keyed by page id.
 */
@JsonClass(generateAdapter = true)
data class ContentPack(val version: Int, val courses: List<Course>) {
    fun course(id: String) = courses.firstOrNull { it.id == id }

    /** The course a chapter is read in. */
    fun courseWith(chapterId: String) = courses.firstOrNull { it.chapter(chapterId) != null }

    /**
     * The chapters of the NeuGo levels as one course, in the levels' order, whichever courses they
     * are read in. A member's level, work and shared progress are about these, so chapters can move
     * between courses without touching them. Its id opens no course. Null when the pack has none.
     */
    val memberCourse: Course? by lazy {
        val chapters = Level.entries.flatMap { it.chapterIds }.mapNotNull { id -> courseWith(id)?.chapter(id) }
        if (chapters.isEmpty()) null else Course(id = "member", name = "NeuGo", kind = "lessons", chapters = chapters)
    }
}

@JsonClass(generateAdapter = true)
data class Course(
    val id: String,
    val name: String,
    /** "lessons": chapters to read here. "app": the course lives in another app, [appPackage]. */
    val kind: String,
    /** Which playground a lesson's "Try it" opens: "python", "typing" or none. */
    @Json(name = "try") val tryIn: String? = null,
    @Json(name = "package") val appPackage: String? = null,
    /** In English. */
    val chapters: List<Chapter> = emptyList(),
    /**
     * The chapters written in other languages, by [CourseLang.id]. A chapter and its pages keep their
     * English ids, so what a learner has finished stays finished when they change language.
     */
    val translations: Map<String, List<Chapter>> = emptyMap(),
) {
    val opensApp get() = kind == "app"
    val pages get() = chapters.flatMap { it.pages }
    fun chapter(id: String) = chapters.firstOrNull { it.id == id }

    /** The languages this course, or one chapter of it, can be read in. English always is. */
    fun langs(chapterId: String? = null) = CourseLang.entries.filter { lang ->
        lang == CourseLang.ENGLISH || translations[lang.id].orEmpty().any { chapterId == null || it.id == chapterId }
    }

    /** True when some chapters are not written in this language yet. */
    fun isPartial(lang: CourseLang) = lang in langs() && chapters.any { lang !in langs(it.id) }

    /** The course to read in this language. A chapter not written in it yet stays in English. */
    fun inLang(lang: CourseLang): Course {
        val own = translations[lang.id].orEmpty().associateBy { it.id }
        return if (own.isEmpty()) this else copy(chapters = chapters.map { own[it.id] ?: it })
    }
}

@JsonClass(generateAdapter = true)
data class Chapter(val id: String, val name: String, val pages: List<Page>) {
    /** Where the chapter's assessment is, or -1 when it has none. */
    val taskIndex get() = pages.indexOfFirst { it.task }
}

/** One screen of a chapter: a lesson to read, or one quiz question. */
@JsonClass(generateAdapter = true)
data class Page(
    val id: String,
    val type: String,
    // lesson
    val title: String? = null,
    val blocks: List<Block> = emptyList(),
    /** Typing lessons: the keys this lesson drills. */
    val keys: String? = null,
    // quiz
    val q: String? = null,
    val code: String? = null,
    val options: List<Option> = emptyList(),
    val correct: List<Int> = emptyList(),
    val why: String? = null,
    /** True for a chapter's assessment: the work a NeuGo student makes and sends to their mentor. */
    val task: Boolean = false,
) {
    val isQuiz get() = type == "quiz"
}

/** A link in a paragraph: the letters from [s] up to [e] open [url]. */
@JsonClass(generateAdapter = true)
data class Link(val s: Int, val e: Int, val url: String)

/**
 * A piece of a lesson. t: h (heading), p (text), code, img, video (YouTube id), table, app (another
 * app of ours: its name in v, its id on Play in id, what it is for in alt).
 */
@JsonClass(generateAdapter = true)
data class Block(
    val t: String,
    val v: String? = null,
    val big: Boolean = false,
    val lang: String? = null,
    val url: String? = null,
    val alt: String? = null,
    val id: String? = null,
    /** Links inside a paragraph. */
    val links: List<Link> = emptyList(),
    val head: List<String> = emptyList(),
    val cols: List<List<String>> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class Option(val id: Int, val v: String)

/**
 * Whether a content pack is fit to show. A pack that comes over the network is checked with this
 * before it is kept, so a bad edit on the server never reaches a learner.
 */
object ContentCheck {
    /** Why this pack must not be used, or null when it is fine. */
    fun problem(pack: ContentPack): String? {
        if (pack.courses.none { it.pages.isNotEmpty() }) return "no course has any page"
        pack.courses.groupBy { it.id }.entries.firstOrNull { it.value.size > 1 }?.let { return "course ${it.key} is there twice" }
        val pages = pack.courses.flatMap { it.pages }
        pages.groupBy { it.id }.entries.firstOrNull { it.value.size > 1 }?.let { return "page ${it.key} is there twice" }
        for (course in pack.courses) {
            when (course.kind) {
                "lessons" -> Unit
                "app" -> if (course.appPackage.isNullOrBlank()) return "course ${course.id} names no app"
                else -> return "course ${course.id} is of an unknown kind"
            }
            if (course.id.isBlank() || course.name.isBlank()) return "a course has no id or no name"
            val own = course.chapters.map { it.id }.toSet()
            course.translations.values.flatten().firstOrNull { it.id !in own }?.let { return "chapter ${it.id} is translated but not in the course" }
        }
        for (page in pages + pack.courses.flatMap { c -> c.translations.values.flatten().flatMap { it.pages } }) {
            when (page.type) {
                "lesson" -> if (page.title.isNullOrBlank()) return "lesson ${page.id} has no title"
                "quiz" -> {
                    if (page.q.isNullOrBlank() || page.options.size < 2) return "question ${page.id} is not complete"
                    if (page.correct.isEmpty() || page.correct.any { right -> page.options.none { it.id == right } }) {
                        return "question ${page.id} has no right answer among its options"
                    }
                }
                else -> return "page ${page.id} is of an unknown type"
            }
        }
        return null
    }
}

/**
 * Where the content comes from: the pack inside the app, or a newer one that [ContentRefresh]
 * downloaded from the NeuGo backend and kept on the phone. The app never needs the network to open.
 */
object ContentStore {
    @Volatile private var pack: ContentPack? = null

    fun parse(json: String): ContentPack =
        Moshi.Builder().build().adapter(ContentPack::class.java).fromJson(json) ?: error("empty content pack")

    /** The downloaded pack is kept here, in the app's own storage. */
    fun savedFile(context: Context) = java.io.File(context.filesDir, "neugo/content.json")

    /** The newer of the two. A saved pack that cannot be read or is not fit to show counts as missing. */
    fun pick(bundled: ContentPack, saved: String?): ContentPack {
        val kept = saved?.let { runCatching { parse(it) }.getOrNull() }?.takeIf { ContentCheck.problem(it) == null }
        return if (kept != null && kept.version > bundled.version) kept else bundled
    }

    /** Reads and keeps the pack. Call off the main thread the first time. */
    fun load(context: Context): ContentPack = pack ?: synchronized(this) {
        pack ?: pick(
            parse(context.assets.open("neugo/content.json").bufferedReader().use { it.readText() }),
            savedFile(context).takeIf { it.exists() }?.let { runCatching { it.readText() }.getOrNull() },
        ).also { pack = it }
    }
}
