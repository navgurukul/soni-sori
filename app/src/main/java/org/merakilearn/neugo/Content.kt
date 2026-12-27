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

/** A piece of a lesson. t: h (heading), p (text), code, img, video (YouTube id), table. */
/** A link in a paragraph: the letters from [s] up to [e] open [url]. */
@JsonClass(generateAdapter = true)
data class Link(val s: Int, val e: Int, val url: String)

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

/** Where the content comes from. Today: the pack inside the app. */
object ContentStore {
    @Volatile private var pack: ContentPack? = null

    fun parse(json: String): ContentPack =
        Moshi.Builder().build().adapter(ContentPack::class.java).fromJson(json) ?: error("empty content pack")

    /** Reads and keeps the pack. Call off the main thread the first time. */
    fun load(context: Context): ContentPack = pack ?: synchronized(this) {
        pack ?: parse(context.assets.open("neugo/content.json").bufferedReader().use { it.readText() }).also { pack = it }
    }
}
