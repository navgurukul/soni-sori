package org.navgurukul.playground.explain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExplainTextsTest {

    private val slot = Regex("""\{\d\}""")
    private val devanagari = Regex("""[\u0900-\u097F]""")
    private val others = mapOf(
        "hi" to ExplainTexts.hindi,
        "mr" to ExplainTexts.marathi,
        "hinglish" to ExplainTexts.hinglish
    )

    private fun trace(line: Int, last: String) =
        "Traceback (most recent call last):\n  File \"<string>\", line $line, in <module>\n$last\n"

    /** One error of every kind the explainer knows, plus one it does not. */
    private val errors = listOf(
        "NameError: name 'nmae' is not defined",
        "UnboundLocalError: local variable 'total' referenced before assignment",
        "IndentationError: expected an indented block",
        "IndentationError: unexpected indent",
        "IndentationError: unindent does not match any outer indentation level",
        "SyntaxError: expected ':'",
        "SyntaxError: '(' was never closed",
        "SyntaxError: unmatched ')'",
        "SyntaxError: unterminated string literal (detected at line 1)",
        "SyntaxError: Missing parentheses in call to 'print'. Did you mean print(...)?",
        "SyntaxError: invalid syntax. Maybe you meant '==' or ':=' instead of '='?",
        "SyntaxError: invalid character '“' (U+201C)",
        "SyntaxError: invalid syntax",
        "TypeError: can only concatenate str (not \"int\") to str",
        "TypeError: unsupported operand type(s) for -: 'list' and 'int'",
        "TypeError: 'int' object is not callable",
        "TypeError: 'int' object is not subscriptable",
        "TypeError: add() missing 1 required positional argument: 'b'",
        "TypeError: '>' not supported between instances of 'str' and 'int'",
        "TypeError: 'int' object is not iterable",
        "ValueError: invalid literal for int() with base 10: 'ten'",
        "ZeroDivisionError: division by zero",
        "IndexError: list index out of range",
        "IndexError: string index out of range",
        "KeyError: 'Name'",
        "AttributeError: 'str' object has no attribute 'uppercase'",
        "ModuleNotFoundError: No module named 'maths'",
        "RecursionError: maximum recursion depth exceeded",
        "EOFError: EOF when reading a line",
        "OverflowError: math range error",
        "TimeoutError"
    )

    @Test fun everyLanguageHasEveryKey() {
        others.forEach { (lang, table) ->
            assertEquals("keys of $lang", ExplainTexts.english.keys, table.keys)
        }
    }

    @Test fun everyLanguageKeepsTheSameSlots() {
        ExplainTexts.english.forEach { (key, english) ->
            val want = slot.findAll(english).map { it.value }.toSortedSet()
            others.forEach { (lang, table) ->
                assertEquals("$lang $key", want, slot.findAll(table.getValue(key)).map { it.value }.toSortedSet())
            }
        }
    }

    @Test fun noSentenceIsEmpty() {
        (others + ("en" to ExplainTexts.english)).forEach { (lang, table) ->
            table.forEach { (key, text) -> assertTrue("$lang $key", text.isNotBlank()) }
        }
    }

    @Test fun everyErrorIsExplainedInEveryLanguageWithNoSlotLeft() {
        listOf("en", "hi", "mr", "hinglish").forEach { lang ->
            errors.forEach { last ->
                val e = PythonErrorExplainer.explain(trace(1, last), "print(nmae)", lang)!!
                listOf(e.title, e.what, e.fix, e.labels.heading, e.labels.line!!, e.labels.fix, e.labels.wrong, e.labels.right)
                    .forEach { assertFalse("$lang: $last -> $it", slot.containsMatchIn(it)) }
                assertTrue(e.title.isNotBlank() && e.what.isNotBlank() && e.fix.isNotBlank())
            }
        }
    }

    @Test fun hindiAndMarathiAreWrittenInDevanagari() {
        listOf("hi", "mr").forEach { lang ->
            errors.forEach { last ->
                val e = PythonErrorExplainer.explain(trace(1, last), "print(nmae)", lang)!!
                assertTrue("$lang title: ${e.title}", devanagari.containsMatchIn(e.title))
                assertTrue("$lang fix: ${e.fix}", devanagari.containsMatchIn(e.fix))
                assertTrue(devanagari.containsMatchIn(e.labels.heading))
            }
        }
    }

    @Test fun hinglishUsesLatinLetters() {
        errors.forEach { last ->
            val e = PythonErrorExplainer.explain(trace(1, last), "print(nmae)", "hinglish")!!
            assertFalse(devanagari.containsMatchIn(e.title + e.what + e.fix + e.labels.heading))
        }
    }

    @Test fun theLanguagesGiveDifferentWords() {
        val titles = listOf("en", "hi", "mr", "hinglish").map {
            PythonErrorExplainer.explain(trace(1, "ZeroDivisionError: division by zero"), "print(1/0)", it)!!.title
        }
        assertEquals(4, titles.toSet().size)
    }

    @Test fun anUnknownOrMissingLanguageIsEnglish() {
        val english = PythonErrorExplainer.explain(trace(2, "ZeroDivisionError: division by zero"), "a\nb")!!
        listOf(null, "", "ta", "EN", " en ").forEach {
            assertEquals(english, PythonErrorExplainer.explain(trace(2, "ZeroDivisionError: division by zero"), "a\nb", it))
        }
        assertEquals("You cannot divide by zero", english.title)
        assertEquals("What went wrong", english.labels.heading)
        assertEquals("Line 2", english.labels.line)
    }

    @Test fun theLearnersOwnWordsStayAsTyped() {
        val e = PythonErrorExplainer.explain(trace(2, "NameError: name 'nmae' is not defined"), "name = 1\nprint(nmae)", "mr")!!
        assertTrue(e.title.contains("'nmae'"))
        assertTrue(e.fix.contains("'name'"))
        assertEquals("ओळ 2", e.labels.line)
        assertEquals("print(nmae)", e.wrong)
    }

    @Test fun aKeyThatLooksLikeASlotIsNotFilledTwice() {
        val e = PythonErrorExplainer.explain(trace(1, "SyntaxError: '{' was never closed"), "d = {", "hi")!!
        assertTrue(e.what.contains("{") && e.what.contains("}"))
    }
}
