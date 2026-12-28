package org.merakilearn.neugo

import android.content.Context

/** A language a course can be read in. [id] is its key in the content pack; [label] is the language's own name. */
enum class CourseLang(val id: String, val label: String) {
    ENGLISH("en", "English"),
    HINDI("hi", "हिंदी"),
    MARATHI("mr", "मराठी"),
    HINGLISH("hinglish", "Hinglish");

    companion object {
        fun of(id: String?) = entries.firstOrNull { it.id == id } ?: ENGLISH
    }
}

/** The reading language, kept on the phone. */
class CourseLangStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("neugo_course_lang", Context.MODE_PRIVATE)

    fun read() = CourseLang.of(prefs.getString("lang", null))

    fun save(lang: CourseLang) = prefs.edit().putString("lang", lang.id).apply()
}
