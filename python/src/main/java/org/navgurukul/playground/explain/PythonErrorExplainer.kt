package org.navgurukul.playground.explain

/**
 * Turns a Python error into words a beginner can act on: what happened, how to fix it, a small
 * picture made of the learner's own code, and a wrong/right example.
 *
 * It only reads the error text and the code. It never changes what the playground runs or shows:
 * the explanation is shown under the error Python itself gave.
 */
object PythonErrorExplainer {

    enum class ChipKind { NORMAL, BAD, MISSING }

    /** One piece of the picture. BAD is the part that is wrong, MISSING is a part that should be there. */
    data class Chip(val text: String, val kind: ChipKind = ChipKind.NORMAL)

    data class Explanation(
        val errorType: String,
        val line: Int?,
        val title: String,
        val what: String,
        val fix: String,
        val picture: List<Chip> = emptyList(),
        val wrong: String? = null,
        val right: String? = null,
        val labels: Labels = Labels()
    )

    /** The fixed words on the card, in the language of the explanation. [line] is null when the line is not known. */
    data class Labels(
        val heading: String = "What went wrong",
        val line: String? = null,
        val fix: String = "How to fix it",
        val wrong: String = "Wrong",
        val right: String = "Right"
    )

    /** Looks a sentence up in one language's table and fills in {0}, {1}. */
    private class Texts(private val table: Map<String, String>) {
        operator fun invoke(key: String, vararg args: Any?): String {
            val text = table[key] ?: ExplainTexts.english.getValue(key)
            return slot.replace(text) { m -> args.getOrNull(m.groupValues[1].toInt())?.toString() ?: m.value }
        }
    }

    private val slot = Regex("""\{(\d)\}""")

    private val userLine = Regex("""File "<string>", line (\d+)""")
    private val lastLine = Regex("""^([A-Za-z_][A-Za-z0-9_.]*)(?::\s?(.*))?$""")
    private val quoted = Regex("""'([^']*)'""")
    private val blockStart = Regex("""^\s*(if|elif|else|for|while|def|class|try|except|finally|with)\b""")

    /**
     * Returns null when [stackTrace] is not a Python error at all.
     *
     * [lang] is the learner's reading language: "en", "hi", "mr" or "hinglish". Anything else is English.
     */
    fun explain(stackTrace: String, code: String, lang: String? = null): Explanation? {
        val lines = stackTrace.trim().lines().map { it.trimEnd() }.filter { it.isNotBlank() }
        val last = lines.lastOrNull()?.trim() ?: return null
        val match = lastLine.find(last) ?: return null
        val type = match.groupValues[1].substringAfterLast('.')
        if (!type.endsWith("Error") && !type.endsWith("Exception") && type != "KeyboardInterrupt" && type != "StopIteration") return null
        val message = match.groupValues[2].trim()
        val line = userLine.findAll(stackTrace).lastOrNull()?.groupValues?.get(1)?.toIntOrNull()
        val source = line?.let { code.lines().getOrNull(it - 1) }?.trim().orEmpty()
        val t = Texts(ExplainTexts.of(lang))
        val labels = Labels(t("l.heading"), line?.let { t("l.line", it) }, t("l.fix"), t("l.wrong"), t("l.right"))
        val known = byType(type, message, source, code, line, t, labels)
        return known ?: Explanation(
            errorType = type, line = line,
            title = t("unknown.title", type),
            what = if (message.isEmpty()) t("unknown.what.empty") else t("python.says", message),
            fix = if (line != null) t("unknown.fix.line", line) else t("unknown.fix"),
            picture = sourceChips(source),
            labels = labels
        )
    }

    private fun byType(type: String, m: String, src: String, code: String, line: Int?, t: Texts, labels: Labels): Explanation? {
        fun make(title: String, what: String, fix: String, picture: List<Chip> = sourceChips(src), wrong: String? = null, right: String? = null) =
            Explanation(type, line, title, what, fix, picture, wrong, right, labels)
        val names = quoted.findAll(m).map { it.groupValues[1] }.toList()
        return when (type) {
            "NameError", "UnboundLocalError" -> {
                val name = names.firstOrNull().orEmpty()
                val close = closestName(name, code)
                if (type == "UnboundLocalError") make(
                    t("unbound.title", name),
                    t("unbound.what", name),
                    t("unbound.fix", name),
                    listOf(Chip(name.ifEmpty { t("w.name") }, ChipKind.BAD), Chip("= ?", ChipKind.MISSING)),
                    "def add():\n    total = total + 1", "def add():\n    total = 0\n    total = total + 1"
                ) else make(
                    t("name.title", name),
                    t("name.what", name),
                    when {
                        close != null -> t("name.fix.close", close)
                        else -> t("name.fix")
                    },
                    listOfNotNull(Chip(name.ifEmpty { t("w.name") }, ChipKind.BAD), close?.let { Chip(it, ChipKind.MISSING) }),
                    "print(nmae)", "name = \"Asha\"\nprint(name)"
                )
            }
            "IndentationError", "TabError" -> when {
                "expected an indented block" in m -> make(
                    t("indent.expected.title"), t("indent.expected.what"), t("indent.expected.fix"),
                    listOf(Chip("␣␣␣␣", ChipKind.MISSING), Chip(src.ifEmpty { t("w.line") })),
                    "if age > 18:\nprint(\"adult\")", "if age > 18:\n    print(\"adult\")"
                )
                "unexpected indent" in m -> make(
                    t("indent.unexpected.title"), t("indent.unexpected.what"), t("indent.unexpected.fix"),
                    listOf(Chip("␣␣", ChipKind.BAD), Chip(src.ifEmpty { t("w.line") })),
                    "name = \"Asha\"\n    print(name)", "name = \"Asha\"\nprint(name)"
                )
                else -> make(
                    t("indent.mismatch.title"), t("indent.mismatch.what"), t("indent.mismatch.fix"),
                    listOf(Chip("␣␣␣", ChipKind.BAD), Chip("␣␣␣␣", ChipKind.MISSING)),
                    "if ok:\n    print(1)\n  print(2)", "if ok:\n    print(1)\n    print(2)"
                )
            }
            "SyntaxError" -> syntax(m, src, t, ::make)
            "TypeError" -> when {
                "can only concatenate" in m || ("unsupported operand" in m && "'str'" in m) -> make(
                    t("concat.title"), t("concat.what"), t("concat.fix"),
                    listOf(Chip("\"" + t("w.text") + "\""), Chip("+", ChipKind.BAD), Chip(t("w.number"))),
                    "age = 15\nprint(\"Age: \" + age)", "age = 15\nprint(\"Age: \" + str(age))"
                )
                "unsupported operand" in m -> make(
                    t("operand.title"), t("python.says", m), t("operand.fix"),
                    names.take(2).flatMapIndexed { i, n -> if (i == 0) listOf(Chip(n)) else listOf(Chip("✗", ChipKind.BAD), Chip(n)) }
                )
                "not callable" in m -> make(
                    t("callable.title"), t("callable.what", names.firstOrNull() ?: t("w.value")), t("callable.fix"),
                    listOf(Chip(src.substringBefore("(").takeLast(16).ifEmpty { t("w.value") }), Chip("( )", ChipKind.BAD)),
                    "total = 5\ntotal()", "total = 5\nprint(total)"
                )
                "not subscriptable" in m -> make(
                    t("subscript.title"), t("subscript.what", names.firstOrNull() ?: t("w.kind")), t("subscript.fix"),
                    listOf(Chip(names.firstOrNull() ?: t("w.value")), Chip("[ ]", ChipKind.BAD)),
                    "n = 25\nprint(n[0])", "n = \"25\"\nprint(n[0])"
                )
                "positional argument" in m || "required" in m -> make(
                    t("args.title"), t("python.says", m), t("args.fix"),
                    listOf(Chip("def f(a, b)"), Chip("f(1)", ChipKind.BAD)),
                    "def add(a, b):\n    return a + b\nadd(2)", "def add(a, b):\n    return a + b\nadd(2, 3)"
                )
                "not supported between" in m -> make(
                    t("compare.title"), t("compare.what", names.getOrNull(1) ?: t("w.value"), names.getOrNull(2) ?: t("w.kindValue")), t("compare.fix"),
                    listOf(Chip(names.getOrNull(1) ?: t("w.text")), Chip(names.firstOrNull() ?: "<", ChipKind.BAD), Chip(names.getOrNull(2) ?: t("w.number"))),
                    "age = input()\nif age > 18:", "age = int(input())\nif age > 18:"
                )
                "not iterable" in m -> make(
                    t("iter.title"), t("iter.what", names.firstOrNull() ?: t("w.thing")), t("iter.fix"),
                    listOf(Chip("for i in"), Chip(names.firstOrNull() ?: t("w.value"), ChipKind.BAD)),
                    "for i in 5:\n    print(i)", "for i in range(5):\n    print(i)"
                )
                else -> null
            }
            "ValueError" -> when {
                "invalid literal for int" in m || "could not convert string to float" in m -> make(
                    t("number.title"), t("number.what", names.lastOrNull()?.let { "'$it'" } ?: t("w.someText")), t("number.fix"),
                    listOf(Chip(names.lastOrNull()?.let { "\"$it\"" } ?: "\"abc\"", ChipKind.BAD), Chip("→ " + t("w.number"))),
                    "int(\"ten\")", "int(\"10\")"
                )
                else -> null
            }
            "ZeroDivisionError" -> make(
                t("zero.title"), t("zero.what"), t("zero.fix"),
                listOf(Chip(t("w.number")), Chip("÷"), Chip("0", ChipKind.BAD)),
                "print(10 / 0)", "n = 0\nif n != 0:\n    print(10 / n)"
            )
            "IndexError" -> make(
                t("index.title", if ("string" in m) t("w.text") else t("w.list")), t("index.what"), t("index.fix"),
                listOf(Chip("0"), Chip("1"), Chip("2"), Chip("3 ?", ChipKind.BAD)),
                "names = [\"a\", \"b\", \"c\"]\nprint(names[3])", "names = [\"a\", \"b\", \"c\"]\nprint(names[2])"
            )
            "KeyError" -> {
                val key = m.trim()
                make(
                    t("key.title", key), t("key.what", key), t("key.fix"),
                    listOf(Chip("{ … }"), Chip("[$key]", ChipKind.BAD)),
                    "d = {\"name\": \"Asha\"}\nprint(d[\"Name\"])", "d = {\"name\": \"Asha\"}\nprint(d[\"name\"])"
                )
            }
            "AttributeError" -> make(
                t("attr.title", names.lastOrNull() ?: t("w.that")),
                t("attr.what", names.lastOrNull() ?: t("w.aName"), names.firstOrNull() ?: t("w.valueLike")),
                t("attr.fix"),
                listOf(Chip(names.firstOrNull() ?: t("w.value")), Chip("." + (names.lastOrNull() ?: t("w.name")), ChipKind.BAD)),
                "name = \"asha\"\nname.uppercase()", "name = \"asha\"\nname.upper()"
            )
            "ModuleNotFoundError", "ImportError" -> make(
                t("module.title", names.firstOrNull()?.let { "'$it'" } ?: t("w.thisModule")), t("module.what"), t("module.fix"),
                listOf(Chip("import"), Chip(names.firstOrNull() ?: t("w.module"), ChipKind.BAD)),
                "import maths", "import math"
            )
            "RecursionError" -> make(
                t("recursion.title"), t("recursion.what"), t("recursion.fix"),
                listOf(Chip("f( )"), Chip("→ f( )"), Chip("→ f( ) …", ChipKind.BAD)),
                "def count(n):\n    return count(n - 1)", "def count(n):\n    if n == 0:\n        return 0\n    return count(n - 1)"
            )
            "EOFError" -> make(
                t("eof.title"), t("eof.what"), t("eof.fix"),
                listOf(Chip("input( )"), Chip("…", ChipKind.MISSING))
            )
            else -> null
        }
    }

    private fun syntax(
        m: String, src: String, t: Texts,
        make: (String, String, String, List<Chip>, String?, String?) -> Explanation
    ): Explanation {
        val needsColon = blockStart.containsMatchIn(src) && !src.substringBefore("#").trimEnd().endsWith(":")
        return when {
            "expected ':'" in m || (needsColon && "invalid syntax" in m) -> make(
                t("colon.title"), t("colon.what"), t("colon.fix"),
                listOf(Chip(src.ifEmpty { "if x > 5" }), Chip(":", ChipKind.MISSING)),
                "if age > 18\n    print(\"adult\")", "if age > 18:\n    print(\"adult\")"
            )
            "was never closed" in m || "unexpected EOF" in m -> {
                val open = quoted.find(m)?.groupValues?.get(1) ?: "("
                val close = mapOf("(" to ")", "[" to "]", "{" to "}")[open] ?: ")"
                make(
                    t("unclosed.title"), t("unclosed.what", open, close), t("unclosed.fix", open, close),
                    listOf(Chip(src.ifEmpty { "print(\"hi\"" }), Chip(close, ChipKind.MISSING)),
                    "print(\"hello\"", "print(\"hello\")"
                )
            }
            "unmatched" in m || "does not match opening" in m -> make(
                t("unmatched.title"), t("unmatched.what"), t("unmatched.fix"),
                sourceChips(src), "print(\"hello\"))", "print(\"hello\")"
            )
            "unterminated string" in m || "EOL while scanning" in m -> make(
                t("string.title"), t("string.what"), t("string.fix"),
                listOf(Chip(src.ifEmpty { "print(\"hello)" }), Chip("\"", ChipKind.MISSING)),
                "print(\"hello)", "print(\"hello\")"
            )
            "Missing parentheses" in m -> make(
                t("print.title"), t("print.what"), t("print.fix"),
                listOf(Chip("print"), Chip("(", ChipKind.MISSING), Chip("…"), Chip(")", ChipKind.MISSING)),
                "print \"hello\"", "print(\"hello\")"
            )
            "Maybe you meant '=='" in m || "cannot assign to" in m -> make(
                t("eq.title"), t("eq.what"), t("eq.fix"),
                listOf(Chip("if x"), Chip("=", ChipKind.BAD), Chip("==", ChipKind.MISSING)),
                "if age = 18:", "if age == 18:"
            )
            "invalid character" in m -> make(
                t("char.title"), t("char.what"), t("char.fix"),
                sourceChips(src), "print(“hello”)", "print(\"hello\")"
            )
            else -> make(
                t("syntax.title"), t("syntax.what"), t("syntax.fix"),
                sourceChips(src), null, null
            )
        }
    }

    private fun sourceChips(src: String): List<Chip> =
        if (src.isBlank()) emptyList() else listOf(Chip(if (src.length > 34) src.take(33) + "…" else src, ChipKind.BAD))

    private val identifier = Regex("""[A-Za-z_][A-Za-z0-9_]*""")
    private val builtins = listOf(
        "print", "input", "len", "range", "int", "str", "float", "list", "dict", "True", "False", "None",
        "sum", "min", "max", "type", "bool", "abs", "round", "sorted"
    )

    /** A name from the code (or a common built-in) that is one or two letters away from [name]. */
    internal fun closestName(name: String, code: String): String? {
        if (name.length < 2) return null
        val candidates = (identifier.findAll(code).map { it.value } + builtins).filter { it != name }.distinct()
        val best = candidates.map { it to distance(it.lowercase(), name.lowercase()) }
            .filter { it.second <= if (name.length <= 3) 1 else 2 }
            .minByOrNull { it.second }
        return best?.first
    }

    private fun distance(a: String, b: String): Int {
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val cur = IntArray(b.length + 1)
            cur[0] = i
            for (j in 1..b.length) {
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            }
            prev = cur
        }
        return prev[b.length]
    }
}
