package org.navgurukul.playground.explain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.navgurukul.playground.explain.PythonErrorExplainer.ChipKind

class PythonErrorExplainerTest {

    private fun trace(line: Int, last: String, syntax: Boolean = false) = buildString {
        append("Traceback (most recent call last):\n")
        append("  File \"/data/user/0/app/files/chaquopy/main.py\", line 6, in main\n    exec(codeSnippet)\n")
        if (syntax) append("  File \"<string>\", line $line\n    x\n    ^\n")
        else append("  File \"<string>\", line $line, in <module>\n")
        append(last).append("\n")
    }

    private fun explain(code: String, line: Int, last: String, syntax: Boolean = false) =
        PythonErrorExplainer.explain(trace(line, last, syntax), code)!!

    @Test fun nameErrorSuggestsTheCloseName() {
        val e = explain("name = \"Asha\"\nprint(nmae)", 2, "NameError: name 'nmae' is not defined")
        assertEquals(2, e.line)
        assertTrue(e.title.contains("'nmae'"))
        assertTrue(e.fix.contains("'name'"))
        assertEquals(ChipKind.BAD, e.picture.first().kind)
    }

    @Test fun nameErrorWithPython312Hint() {
        val e = explain("prnt(1)", 1, "NameError: name 'prnt' is not defined. Did you mean: 'print'?")
        assertTrue(e.title.contains("'prnt'"))
        assertTrue(e.fix.contains("'print'"))
    }

    @Test fun missingColon() {
        val e = explain("if 5 > 2\n    print(1)", 1, "SyntaxError: expected ':'", syntax = true)
        assertTrue(e.title.contains("colon"))
        assertEquals(":", e.picture.last().text)
        assertEquals(ChipKind.MISSING, e.picture.last().kind)
    }

    @Test fun missingColonOnOlderPython() {
        val e = explain("for i in range(3)\n    print(i)", 1, "SyntaxError: invalid syntax", syntax = true)
        assertTrue(e.title.contains("colon"))
    }

    @Test fun bracketNeverClosed() {
        val e = explain("print(\"hi\"", 1, "SyntaxError: '(' was never closed", syntax = true)
        assertTrue(e.title.contains("bracket"))
        assertEquals(")", e.picture.last().text)
    }

    @Test fun squareBracketNeverClosed() {
        val e = explain("a = [1, 2", 1, "SyntaxError: '[' was never closed", syntax = true)
        assertEquals("]", e.picture.last().text)
    }

    @Test fun missingQuote() {
        val e = explain("print(\"hi)", 1, "SyntaxError: unterminated string literal (detected at line 1)", syntax = true)
        assertTrue(e.title.contains("quote"))
    }

    @Test fun indentationErrors() {
        assertTrue(explain("if True:\nprint(1)", 2, "IndentationError: expected an indented block after 'if' statement on line 1", true).title.contains("needs spaces"))
        assertTrue(explain("a = 1\n    print(a)", 2, "IndentationError: unexpected indent", true).title.contains("extra spaces"))
        assertTrue(explain("if True:\n    a=1\n  b=2", 3, "IndentationError: unindent does not match any outer indentation level", true).title.contains("line up"))
    }

    @Test fun textPlusNumber() {
        val e = explain("print(\"Age: \" + 15)", 1, "TypeError: can only concatenate str (not \"int\") to str")
        assertTrue(e.fix.contains("str( )"))
        val e2 = explain("print(15 + \"a\")", 1, "TypeError: unsupported operand type(s) for +: 'int' and 'str'")
        assertTrue(e2.title.contains("Text and a number"))
    }

    @Test fun divideByZero() {
        val e = explain("print(10 / 0)", 1, "ZeroDivisionError: division by zero")
        assertTrue(e.title.contains("zero"))
        assertEquals(ChipKind.BAD, e.picture.last().kind)
    }

    @Test fun indexAndKey() {
        assertTrue(explain("a=[1]\nprint(a[3])", 2, "IndexError: list index out of range").title.contains("list"))
        assertTrue(explain("a='x'\nprint(a[3])", 2, "IndexError: string index out of range").title.contains("text"))
        assertTrue(explain("d={}\nd['Name']", 2, "KeyError: 'Name'").title.contains("'Name'"))
    }

    @Test fun valueAndAttribute() {
        assertTrue(explain("int('ten')", 1, "ValueError: invalid literal for int() with base 10: 'ten'").what.contains("'ten'"))
        val e = explain("'a'.uppercase()", 1, "AttributeError: 'str' object has no attribute 'uppercase'")
        assertTrue(e.title.contains("'uppercase'"))
    }

    @Test fun lineComesFromTheDeepestFrameOfTheLearnersCode() {
        val t = "Traceback (most recent call last):\n  File \"main.py\", line 6, in main\n    exec(codeSnippet)\n" +
            "  File \"<string>\", line 4, in <module>\n  File \"<string>\", line 2, in f\nZeroDivisionError: division by zero\n"
        assertEquals(2, PythonErrorExplainer.explain(t, "def f():\n    return 1/0\n\nf()")!!.line)
    }

    @Test fun unknownErrorStillGetsAPlainCard() {
        val e = explain("x", 1, "LookupError: something odd")
        assertEquals("LookupError", e.errorType)
        assertTrue(e.what.contains("something odd"))
        assertNull(e.wrong)
    }

    @Test fun everyKnownCardHasWordsAndNoEmptyChips() {
        val cases = listOf(
            "NameError: name 'x' is not defined", "UnboundLocalError: local variable 'x' referenced before assignment",
            "TypeError: 'int' object is not callable", "TypeError: 'int' object is not subscriptable",
            "TypeError: f() missing 1 required positional argument: 'b'", "TypeError: '>' not supported between instances of 'str' and 'int'",
            "TypeError: 'int' object is not iterable", "TypeError: something new", "ValueError: something new",
            "ModuleNotFoundError: No module named 'maths'", "RecursionError: maximum recursion depth exceeded",
            "EOFError: EOF when reading a line", "SyntaxError: invalid syntax", "SyntaxError: unmatched ')'",
            "SyntaxError: Missing parentheses in call to 'print'. Did you mean print(...)?",
            "SyntaxError: invalid syntax. Maybe you meant '==' or ':=' instead of '='?",
            "SyntaxError: invalid character '“' (U+201C)", "TabError: inconsistent use of tabs and spaces in indentation", "KeyError: 3"
        )
        cases.forEach { last ->
            val e = PythonErrorExplainer.explain(trace(1, last), "x = 1")
            assertNotNull(last, e)
            assertTrue(last, e!!.title.isNotBlank() && e.what.isNotBlank() && e.fix.isNotBlank())
            assertTrue(last, e.picture.none { it.text.isBlank() })
        }
    }

    @Test fun notAnErrorGivesNothing() {
        assertNull(PythonErrorExplainer.explain("", "x"))
        assertNull(PythonErrorExplainer.explain("hello world", "x"))
    }
}
