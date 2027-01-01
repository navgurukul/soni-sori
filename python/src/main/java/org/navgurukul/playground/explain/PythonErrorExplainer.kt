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
        val right: String? = null
    )

    private val userLine = Regex("""File "<string>", line (\d+)""")
    private val lastLine = Regex("""^([A-Za-z_][A-Za-z0-9_.]*)(?::\s?(.*))?$""")
    private val quoted = Regex("""'([^']*)'""")
    private val blockStart = Regex("""^\s*(if|elif|else|for|while|def|class|try|except|finally|with)\b""")

    /** Returns null when [stackTrace] is not a Python error at all. */
    fun explain(stackTrace: String, code: String): Explanation? {
        val lines = stackTrace.trim().lines().map { it.trimEnd() }.filter { it.isNotBlank() }
        val last = lines.lastOrNull()?.trim() ?: return null
        val match = lastLine.find(last) ?: return null
        val type = match.groupValues[1].substringAfterLast('.')
        if (!type.endsWith("Error") && !type.endsWith("Exception") && type != "KeyboardInterrupt" && type != "StopIteration") return null
        val message = match.groupValues[2].trim()
        val line = userLine.findAll(stackTrace).lastOrNull()?.groupValues?.get(1)?.toIntOrNull()
        val source = line?.let { code.lines().getOrNull(it - 1) }?.trim().orEmpty()
        val known = byType(type, message, source, code, line)
        return known ?: Explanation(
            errorType = type, line = line,
            title = "Python stopped with $type",
            what = if (message.isEmpty()) "Python could not finish running your code." else "Python says: $message",
            fix = if (line != null) "Read line $line slowly, one word at a time. Then run again." else "Read your code slowly, one line at a time. Then run again.",
            picture = sourceChips(source)
        )
    }

    private fun byType(type: String, m: String, src: String, code: String, line: Int?): Explanation? {
        fun make(title: String, what: String, fix: String, picture: List<Chip> = sourceChips(src), wrong: String? = null, right: String? = null) =
            Explanation(type, line, title, what, fix, picture, wrong, right)
        val names = quoted.findAll(m).map { it.groupValues[1] }.toList()
        return when (type) {
            "NameError", "UnboundLocalError" -> {
                val name = names.firstOrNull().orEmpty()
                val close = closestName(name, code)
                if (type == "UnboundLocalError") make(
                    "'$name' is used before it gets a value",
                    "Inside this function, '$name' is read before any value is put in it.",
                    "Give '$name' a value before the line that uses it.",
                    listOf(Chip(name.ifEmpty { "name" }, ChipKind.BAD), Chip("= ?", ChipKind.MISSING)),
                    "def add():\n    total = total + 1", "def add():\n    total = 0\n    total = total + 1"
                ) else make(
                    "Python does not know the name '$name'",
                    "You used '$name', but nothing with this name was made before this line.",
                    when {
                        close != null -> "Did you mean '$close'? Check the spelling. Small and capital letters are different in Python."
                        else -> "Check the spelling. If it is a variable, give it a value first. If it is text, put it inside quotes."
                    },
                    listOfNotNull(Chip(name.ifEmpty { "name" }, ChipKind.BAD), close?.let { Chip(it, ChipKind.MISSING) }),
                    "print(nmae)", "name = \"Asha\"\nprint(name)"
                )
            }
            "IndentationError", "TabError" -> when {
                "expected an indented block" in m -> make(
                    "This line needs spaces at the start",
                    "The line above ends with a colon ( : ). The lines under it belong to it, so they must start with 4 spaces.",
                    "Put 4 spaces at the start of this line.",
                    listOf(Chip("␣␣␣␣", ChipKind.MISSING), Chip(src.ifEmpty { "your line" })),
                    "if age > 18:\nprint(\"adult\")", "if age > 18:\n    print(\"adult\")"
                )
                "unexpected indent" in m -> make(
                    "This line has extra spaces at the start",
                    "Python uses the spaces at the start of a line to group lines. This line starts further in than it should.",
                    "Remove the extra spaces at the start of this line, so it lines up with the line above.",
                    listOf(Chip("␣␣", ChipKind.BAD), Chip(src.ifEmpty { "your line" })),
                    "name = \"Asha\"\n    print(name)", "name = \"Asha\"\nprint(name)"
                )
                else -> make(
                    "The spaces at the start do not line up",
                    "Lines in the same group must start with the same number of spaces. This line does not match the lines around it.",
                    "Use 4 spaces for each level. Do not mix the Tab key and spaces.",
                    listOf(Chip("␣␣␣", ChipKind.BAD), Chip("␣␣␣␣", ChipKind.MISSING)),
                    "if ok:\n    print(1)\n  print(2)", "if ok:\n    print(1)\n    print(2)"
                )
            }
            "SyntaxError" -> syntax(m, src, ::make)
            "TypeError" -> when {
                "can only concatenate" in m || ("unsupported operand" in m && "'str'" in m) -> make(
                    "Text and a number cannot be joined like this",
                    "One side is text and the other side is a number. Python does not guess which one you want.",
                    "To join them as text, change the number with str( ). To add them as numbers, change the text with int( ).",
                    listOf(Chip("\"text\""), Chip("+", ChipKind.BAD), Chip("number")),
                    "age = 15\nprint(\"Age: \" + age)", "age = 15\nprint(\"Age: \" + str(age))"
                )
                "unsupported operand" in m -> make(
                    "These two values cannot be used together like this",
                    "Python says: $m",
                    "Check what is inside each value with print(type(x)). Change one of them so both are the same kind.",
                    names.take(2).flatMapIndexed { i, n -> if (i == 0) listOf(Chip(n)) else listOf(Chip("✗", ChipKind.BAD), Chip(n)) }
                )
                "not callable" in m -> make(
                    "This is not a function, so it cannot be called",
                    "You put brackets ( ) after something that is a ${names.firstOrNull() ?: "value"}, not a function.",
                    "Remove the brackets, or check if you used a function name like print or list as a variable name.",
                    listOf(Chip(src.substringBefore("(").takeLast(16).ifEmpty { "value" }), Chip("( )", ChipKind.BAD)),
                    "total = 5\ntotal()", "total = 5\nprint(total)"
                )
                "not subscriptable" in m -> make(
                    "You cannot take one item out of this value",
                    "Square brackets [ ] work on lists, text and dictionaries. This value is a ${names.firstOrNull() ?: "different kind"}.",
                    "Check that the variable holds a list or text before using [ ].",
                    listOf(Chip(names.firstOrNull() ?: "value"), Chip("[ ]", ChipKind.BAD)),
                    "n = 25\nprint(n[0])", "n = \"25\"\nprint(n[0])"
                )
                "positional argument" in m || "required" in m -> make(
                    "The function got the wrong number of values",
                    "Python says: $m",
                    "Count the values between the brackets when you call the function. They must match the names in the def line.",
                    listOf(Chip("def f(a, b)"), Chip("f(1)", ChipKind.BAD)),
                    "def add(a, b):\n    return a + b\nadd(2)", "def add(a, b):\n    return a + b\nadd(2, 3)"
                )
                "not supported between" in m -> make(
                    "These two values cannot be compared",
                    "You compared a ${names.getOrNull(1) ?: "value"} with a ${names.getOrNull(2) ?: "different kind of value"}.",
                    "Make both sides the same kind. input( ) always gives text, so use int(input( )) for a number.",
                    listOf(Chip(names.getOrNull(1) ?: "text"), Chip(names.firstOrNull() ?: "<", ChipKind.BAD), Chip(names.getOrNull(2) ?: "number")),
                    "age = input()\nif age > 18:", "age = int(input())\nif age > 18:"
                )
                "not iterable" in m -> make(
                    "You cannot loop over this value",
                    "A for loop needs a group of things, like a list, text or range( ). This value is a single ${names.firstOrNull() ?: "thing"}.",
                    "To repeat a number of times, use range( ).",
                    listOf(Chip("for i in"), Chip(names.firstOrNull() ?: "value", ChipKind.BAD)),
                    "for i in 5:\n    print(i)", "for i in range(5):\n    print(i)"
                )
                else -> null
            }
            "ValueError" -> when {
                "invalid literal for int" in m || "could not convert string to float" in m -> make(
                    "This text cannot be changed into a number",
                    "You asked Python to turn ${names.lastOrNull()?.let { "'$it'" } ?: "some text"} into a number, but it is not written like a number.",
                    "Use only digits, like 25. Check what the user typed before changing it.",
                    listOf(Chip(names.lastOrNull()?.let { "\"$it\"" } ?: "\"abc\"", ChipKind.BAD), Chip("→ number")),
                    "int(\"ten\")", "int(\"10\")"
                )
                else -> null
            }
            "ZeroDivisionError" -> make(
                "You cannot divide by zero",
                "The number after / or % is 0 on this line. No number can be divided by zero.",
                "Check the value before dividing. If it can be 0, use an if to skip the division.",
                listOf(Chip("number"), Chip("÷"), Chip("0", ChipKind.BAD)),
                "print(10 / 0)", "n = 0\nif n != 0:\n    print(10 / n)"
            )
            "IndexError" -> make(
                "That position is not in the " + (if ("string" in m) "text" else "list"),
                "Positions start at 0. A list with 3 items has positions 0, 1 and 2. You asked for a position that does not exist.",
                "Use a smaller position. len( ) tells you how many items there are, and the last position is len( ) - 1.",
                listOf(Chip("0"), Chip("1"), Chip("2"), Chip("3 ?", ChipKind.BAD)),
                "names = [\"a\", \"b\", \"c\"]\nprint(names[3])", "names = [\"a\", \"b\", \"c\"]\nprint(names[2])"
            )
            "KeyError" -> {
                val key = m.trim()
                make(
                    "The dictionary has no key $key",
                    "You asked for the key $key, but the dictionary does not have it.",
                    "Check the spelling of the key. Small and capital letters are different. Use .get( ) if the key may be missing.",
                    listOf(Chip("{ … }"), Chip("[$key]", ChipKind.BAD)),
                    "d = {\"name\": \"Asha\"}\nprint(d[\"Name\"])", "d = {\"name\": \"Asha\"}\nprint(d[\"name\"])"
                )
            }
            "AttributeError" -> make(
                "This value cannot do '${names.lastOrNull() ?: "that"}'",
                "You wrote a dot and then '${names.lastOrNull() ?: "a name"}', but a ${names.firstOrNull() ?: "value like this"} does not have it.",
                "Check the spelling after the dot. Also check that the variable holds the kind of value you think it does.",
                listOf(Chip(names.firstOrNull() ?: "value"), Chip("." + (names.lastOrNull() ?: "name"), ChipKind.BAD)),
                "name = \"asha\"\nname.uppercase()", "name = \"asha\"\nname.upper()"
            )
            "ModuleNotFoundError", "ImportError" -> make(
                "Python cannot find ${names.firstOrNull()?.let { "'$it'" } ?: "this module"}",
                "The name after import is not a module that this app has.",
                "Check the spelling. This playground has the modules that come with Python, like math and random.",
                listOf(Chip("import"), Chip(names.firstOrNull() ?: "module", ChipKind.BAD)),
                "import maths", "import math"
            )
            "RecursionError" -> make(
                "The function keeps calling itself and never stops",
                "A function that calls itself needs a case where it stops. Here it went on too long.",
                "Add an if that returns without calling the function again.",
                listOf(Chip("f( )"), Chip("→ f( )"), Chip("→ f( ) …", ChipKind.BAD)),
                "def count(n):\n    return count(n - 1)", "def count(n):\n    if n == 0:\n        return 0\n    return count(n - 1)"
            )
            "EOFError" -> make(
                "The program was waiting for input",
                "input( ) asked for something, but nothing was typed.",
                "Run again and type your answer in the input box, then press enter.",
                listOf(Chip("input( )"), Chip("…", ChipKind.MISSING))
            )
            else -> null
        }
    }

    private fun syntax(
        m: String, src: String,
        make: (String, String, String, List<Chip>, String?, String?) -> Explanation
    ): Explanation {
        val needsColon = blockStart.containsMatchIn(src) && !src.substringBefore("#").trimEnd().endsWith(":")
        return when {
            "expected ':'" in m || (needsColon && "invalid syntax" in m) -> make(
                "A colon ( : ) is missing at the end of this line",
                "Lines that start with if, else, for, while or def must end with a colon.",
                "Add : at the end of this line.",
                listOf(Chip(src.ifEmpty { "if x > 5" }), Chip(":", ChipKind.MISSING)),
                "if age > 18\n    print(\"adult\")", "if age > 18:\n    print(\"adult\")"
            )
            "was never closed" in m || "unexpected EOF" in m -> {
                val open = quoted.find(m)?.groupValues?.get(1) ?: "("
                val close = mapOf("(" to ")", "[" to "]", "{" to "}")[open] ?: ")"
                make(
                    "A bracket was opened but not closed",
                    "Every $open needs a matching $close. One is missing.",
                    "Count the brackets on this line and add the missing $close.",
                    listOf(Chip(src.ifEmpty { "print(\"hi\"" }), Chip(close, ChipKind.MISSING)),
                    "print(\"hello\"", "print(\"hello\")"
                )
            }
            "unmatched" in m || "does not match opening" in m -> make(
                "There is an extra or wrong closing bracket",
                "A closing bracket on this line has no matching opening bracket.",
                "Count the brackets. Each ( needs one ), each [ needs one ].",
                sourceChips(src), "print(\"hello\"))", "print(\"hello\")"
            )
            "unterminated string" in m || "EOL while scanning" in m -> make(
                "The text is missing its closing quote",
                "Text must start and end with the same quote mark. This line starts a text but does not end it.",
                "Add the closing quote at the end of the text.",
                listOf(Chip(src.ifEmpty { "print(\"hello)" }), Chip("\"", ChipKind.MISSING)),
                "print(\"hello)", "print(\"hello\")"
            )
            "Missing parentheses" in m -> make(
                "print needs brackets",
                "In Python 3, print is a function. What you want to print goes inside ( ).",
                "Put brackets around what you want to print.",
                listOf(Chip("print"), Chip("(", ChipKind.MISSING), Chip("…"), Chip(")", ChipKind.MISSING)),
                "print \"hello\"", "print(\"hello\")"
            )
            "Maybe you meant '=='" in m || "cannot assign to" in m -> make(
                "Use == to compare, not =",
                "A single = puts a value in a variable. To check if two things are equal, Python uses ==.",
                "Change = to == in the comparison.",
                listOf(Chip("if x"), Chip("=", ChipKind.BAD), Chip("==", ChipKind.MISSING)),
                "if age = 18:", "if age == 18:"
            )
            "invalid character" in m -> make(
                "There is a character Python does not accept",
                "This often happens when code is copied from a document or chat, where quotes are curly ( “ ” ) and not straight ( \" ).",
                "Delete the quote marks on this line and type them again from the keyboard.",
                sourceChips(src), "print(“hello”)", "print(\"hello\")"
            )
            else -> make(
                "Python cannot read this line",
                "Something on this line is not written the way Python expects. It can also be the line just above.",
                "Check for a missing bracket, quote, comma or colon on this line and the line above.",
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
