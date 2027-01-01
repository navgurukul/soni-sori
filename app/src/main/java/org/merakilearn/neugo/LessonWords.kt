package org.merakilearn.neugo

import java.util.Locale

/**
 * The fixed words on the chapter list and the lesson pages ("Next", "That's right."), in every
 * language a course can be read in, so they are in the same language as the lesson around them.
 *
 * They are kept here and not read from the string resources of another language, because Play gives
 * a phone only the resources of the phone's own languages: on a phone set to English the Hindi
 * resources are not installed. The keys are the names of the same strings in strings.xml, and a test
 * keeps English and Hindi here equal to those files.
 */
object LessonWords {

    val english = mapOf(
        "neugo_back" to "Back",
        "neugo_chapters" to "Chapters",
        "neugo_lang_partial" to "Only some chapters are in %1\$s so far. The rest open in English.",
        "neugo_done" to "Done",
        "neugo_start" to "Start",
        "neugo_continue" to "Continue",
        "neugo_progress_note" to "Open to everyone. Your progress is saved on this phone.",
        "neugo_page_of" to "%1\$s · %2\$d of %3\$d",
        "neugo_try_it" to "Try it",
        "neugo_run_code" to "Run Code",
        "neugo_next" to "Next",
        "neugo_finish_chapter" to "Finish chapter",
        "neugo_watch_video" to "Watch the video",
        "neugo_quiz_label" to "Question",
        "neugo_quiz_right" to "That's right.",
        "neugo_quiz_wrong" to "Not quite. The right answer is marked.",
        "neugo_work_add_yours" to "Add your work",
        "neugo_read_in" to "Read in",
        "neugo_course_finished_title" to "Congratulations!",
        "neugo_course_finished_text" to "You finished the %1\$s course.",
        "neugo_course_finished_next" to "Next course: %1\$s",
        "neugo_course_finished_home" to "Go to Home",
        "neugo_open" to "Open",
        "neugo_install" to "Install",
    )

    val hindi = mapOf(
        "neugo_back" to "पीछे",
        "neugo_chapters" to "चैप्टर",
        "neugo_lang_partial" to "अभी कुछ ही चैप्टर %1\$s में हैं। बाकी अंग्रेज़ी में खुलेंगे।",
        "neugo_done" to "हो गया",
        "neugo_start" to "शुरू करें",
        "neugo_continue" to "आगे बढ़ें",
        "neugo_progress_note" to "सबके लिए खुला है। आपकी प्रगति इसी फ़ोन में सेव होती है।",
        "neugo_page_of" to "%1\$s · %3\$d में से %2\$d",
        "neugo_try_it" to "करके देखें",
        "neugo_run_code" to "कोड चलाएँ",
        "neugo_next" to "अगला",
        "neugo_finish_chapter" to "चैप्टर पूरा करें",
        "neugo_watch_video" to "वीडियो देखें",
        "neugo_quiz_label" to "सवाल",
        "neugo_quiz_right" to "बिल्कुल सही।",
        "neugo_quiz_wrong" to "यह सही नहीं है। सही जवाब पर निशान लगा है।",
        "neugo_work_add_yours" to "अपना काम जोड़ें",
        "neugo_read_in" to "भाषा चुनें",
        "neugo_course_finished_title" to "बधाई हो!",
        "neugo_course_finished_text" to "आपने %1\$s कोर्स पूरा कर लिया।",
        "neugo_course_finished_next" to "अगला कोर्स: %1\$s",
        "neugo_course_finished_home" to "होम पर जाएँ",
        "neugo_open" to "खोलें",
        "neugo_install" to "इंस्टॉल करें",
    )

    val marathi = mapOf(
        "neugo_back" to "मागे",
        "neugo_chapters" to "चॅप्टर",
        "neugo_lang_partial" to "सध्या काहीच चॅप्टर %1\$s मध्ये आहेत. बाकीचे इंग्रजीत उघडतील.",
        "neugo_done" to "पूर्ण झाले",
        "neugo_start" to "सुरू करा",
        "neugo_continue" to "पुढे चला",
        "neugo_progress_note" to "सर्वांसाठी खुले आहे. तुमची प्रगती याच फोनमध्ये सेव्ह होते.",
        "neugo_page_of" to "%1\$s · %3\$d पैकी %2\$d",
        "neugo_try_it" to "करून पहा",
        "neugo_run_code" to "कोड चालवा",
        "neugo_next" to "पुढे",
        "neugo_finish_chapter" to "चॅप्टर पूर्ण करा",
        "neugo_watch_video" to "व्हिडिओ पहा",
        "neugo_quiz_label" to "प्रश्न",
        "neugo_quiz_right" to "अगदी बरोबर.",
        "neugo_quiz_wrong" to "हे बरोबर नाही. बरोबर उत्तरावर खूण केली आहे.",
        "neugo_work_add_yours" to "तुमचे काम जोडा",
        "neugo_read_in" to "भाषा निवडा",
        "neugo_course_finished_title" to "अभिनंदन!",
        "neugo_course_finished_text" to "तुम्ही %1\$s कोर्स पूर्ण केला.",
        "neugo_course_finished_next" to "पुढचा कोर्स: %1\$s",
        "neugo_course_finished_home" to "होमवर जा",
        "neugo_open" to "उघडा",
        "neugo_install" to "इन्स्टॉल करा",
    )

    val hinglish = mapOf(
        "neugo_back" to "Peeche",
        "neugo_chapters" to "Chapters",
        "neugo_lang_partial" to "Abhi kuch hi chapters %1\$s mein hain. Baaki English mein khulenge.",
        "neugo_done" to "Ho gaya",
        "neugo_start" to "Shuru karein",
        "neugo_continue" to "Aage badhein",
        "neugo_progress_note" to "Sabke liye khula hai. Aapki progress isi phone mein save hoti hai.",
        "neugo_page_of" to "%1\$s · %3\$d mein se %2\$d",
        "neugo_try_it" to "Karke dekhein",
        "neugo_run_code" to "Code chalayein",
        "neugo_next" to "Aage",
        "neugo_finish_chapter" to "Chapter poora karein",
        "neugo_watch_video" to "Video dekhein",
        "neugo_quiz_label" to "Sawaal",
        "neugo_quiz_right" to "Bilkul sahi.",
        "neugo_quiz_wrong" to "Yeh sahi nahi hai. Sahi jawab par nishaan laga hai.",
        "neugo_work_add_yours" to "Apna kaam jodein",
        "neugo_read_in" to "Bhasha chunein",
        "neugo_course_finished_title" to "Badhai ho!",
        "neugo_course_finished_text" to "Aapne %1\$s course poora kar liya.",
        "neugo_course_finished_next" to "Agla course: %1\$s",
        "neugo_course_finished_home" to "Home par jaayein",
        "neugo_open" to "Kholein",
        "neugo_install" to "Install karein",
    )

    fun of(lang: CourseLang) = when (lang) {
        CourseLang.ENGLISH -> english
        CourseLang.HINDI -> hindi
        CourseLang.MARATHI -> marathi
        CourseLang.HINGLISH -> hinglish
    }

    /** A sentence from one language's table, with its %1\$s and %2\$d filled in. */
    fun text(words: Map<String, String>, key: String, vararg args: Any): String =
        words.getValue(key).let { if (args.isEmpty()) it else String.format(Locale.ROOT, it, *args) }
}
