package me.strlnkv.mafia.app

/**
 * The Kotlin-source lexer for the tests that need a string's own text: the literals, their
 * decoded content and their character ranges, and the call-argument split built on them
 * (`LiteralLanguageTest`, `OrphanStringTest`, `ResourceLanguageTest`, `RefusalWrapperTest`,
 * `FormatArityTest`, `LocaleDerivationTest`). [AppSourceTree.stripComments] is a
 * view of this walk for callers that want only the comments gone: [codeView] as it is, or with
 * [Scan.literalContentSpans] blanked for its `blankLiterals` mode. It is not a second lexer.
 *
 * A raw string closes on the last three quotes of a run, as Kotlin does: `"""say hi""""` holds
 * `say hi"`. This walk knows a `//` and a `/* */` comment (nested), a `"""` raw string, a `\`
 * escape, a `${…}` template hole and a backtick-quoted identifier (code, to the next backtick
 * on its line, so an apostrophe in ``fun `a's`()`` opens no char literal). The walk never
 * takes a string's own text for code (a `//` or a quote inside a literal opens nothing);
 * [Scan.codeView] still holds that text as written, and a reader of code filters its matches
 * through [Scan.literalTextSpans]. One walk, one set of rules, four views of it:
 *
 * - [Scan.literals] — every string and char literal, with the line it opens on and its
 *   decoded text (a template hole reads as a single space).
 * - [Scan.codeView] — the source with comments blanked to spaces (newlines kept, so an
 *   offset still maps to the right line) and everything else, string and char literals
 *   included, left exactly as written.
 * - [Scan.literalTextSpans] — the character ranges of [codeView] that are a literal's own
 *   text and nothing else: not the quotes, and not a `${…}` hole's code. A regex match
 *   starting inside one of these is inside somebody's string, not in code that runs, and a
 *   caller that means to read code rather than prose filters those matches out — so a
 *   `const val`'s whole quoted sentence is one contiguous span, and the `.message` inside a real
 *   `"…${x.message}"` is not, because a template hole is carved out of the span the moment it
 *   opens.
 * - [Scan.literalContentSpans] — [literalTextSpans] plus the escapes between them: the spans
 *   that `stripComments(blankLiterals = true)` blanks, so a probe for a word reads code and
 *   not the prose of a literal.
 */
internal object SourceLexer {

    data class Literal(val line: Int, val text: String)

    data class Scan(
        val literals: List<Literal>,
        val codeView: String,
        val literalTextSpans: List<IntRange>,
        /** [literalTextSpans] plus the escapes between them: everything of a literal but its quotes and `${…}` code. */
        val literalContentSpans: List<IntRange>,
    )

    fun scan(source: String): Scan = Walker(source).run()

    /** True if [offset] falls inside one of [spans] — a match that starts in somebody's prose. */
    fun isInsideLiteralText(offset: Int, spans: List<IntRange>): Boolean = spans.any { offset in it }

    /**
     * The argument list of the call whose `(` stands at [open] in [code], split on the commas
     * that belong to that call and to nothing nested inside it: a trailing lambda's own commas,
     * an index into a map, a nested call all sit one level down and are stepped over, and a
     * comma inside a string literal is text.
     *
     * Here rather than beside a caller because two checks need the same reading and they are
     * about different things — [FormatArityTest] counts what a call passes, [LocaleDerivationTest]
     * reads what a locale was built from — and a splitter written twice is the shape this tree
     * has already paid for once ([SourceLexer]'s own reason for existing).
     *
     * `null` when the bracket never closes: a source this reading cannot take apart is not a
     * call with no arguments, and a caller must be able to tell the two apart rather than judge
     * the second as the first.
     *
     * Meant for [Scan.codeView], where comments are already blanked; a literal is skipped whole,
     * so it counts as one argument however much punctuation it holds.
     */
    fun argumentsAt(code: String, open: Int): List<String>? {
        if (open < 0 || open >= code.length || code[open] != '(') return null
        val arguments = mutableListOf<String>()
        val current = StringBuilder()
        var depth = 0
        var i = open
        while (i < code.length) {
            val c = code[i]
            when {
                c == '"' -> {
                    val end = literalEnd(code, i)
                    current.append(code, i, end)
                    i = end
                    continue
                }
                c in OPENING -> {
                    depth++
                    if (depth > 1) current.append(c)
                }
                c in CLOSING -> {
                    depth--
                    if (depth == 0) {
                        current.toString().trim().takeIf { it.isNotEmpty() }?.let { arguments += it }
                        return arguments
                    }
                    current.append(c)
                }
                c == ',' && depth == 1 -> {
                    arguments += current.toString().trim()
                    current.clear()
                }
                depth >= 1 -> current.append(c)
            }
            i++
        }
        return null
    }

    /**
     * The offset just past the string literal opening at [start] — a raw string or an escaped one.
     * Its raw-string close must agree with the walker's (the last three quotes of a run); it is
     * separate because it scans call arguments without a walker.
     */
    private fun literalEnd(code: String, start: Int): Int {
        if (code.startsWith(RAW, start)) {
            var close = code.indexOf(RAW, start + RAW.length)
            while (close >= 0 && code.startsWith("\"", close + RAW.length)) close++
            return if (close < 0) code.length else close + RAW.length
        }
        var i = start + 1
        while (i < code.length && code[i] != '"') {
            i += if (code[i] == '\\') 2 else 1
        }
        return minOf(i + 1, code.length)
    }

    private const val OPENING = "([{"
    private const val CLOSING = ")]}"

    private const val RAW = "\"\"\""

    private class Walker(private val s: String) {
        private var i = 0
        private var line = 1
        private val literals = mutableListOf<Literal>()
        private val spans = mutableListOf<IntRange>()
        private val content = mutableListOf<IntRange>()
        private val out = StringBuilder(s.length)

        fun run(): Scan {
            code(inTemplate = false)
            return Scan(literals, out.toString(), spans, content)
        }

        private fun step(n: Int = 1) = repeat(n) {
            if (i < s.length) {
                if (s[i] == '\n') line++
                i++
            }
        }

        /** Advances to [until], writing a space for every character but a newline. */
        private fun blank(until: Int) {
            while (i < until) {
                out.append(if (s[i] == '\n') '\n' else ' ')
                step()
            }
        }

        /** Code up to the end, or up to the `}` closing a `${` when [inTemplate]. */
        fun code(inTemplate: Boolean) {
            var depth = 0
            while (i < s.length) {
                when {
                    s.startsWith("//", i) -> blank(s.indexOf('\n', i).let { if (it < 0) s.length else it })
                    s.startsWith("/*", i) -> blockComment()
                    s.startsWith(RAW, i) -> string(RAW)
                    s[i] == '"' -> string("\"")
                    s[i] == '\'' -> char()
                    s[i] == '`' -> backtickName()
                    s[i] == '{' -> { depth++; out.append(s[i]); step() }
                    s[i] == '}' -> {
                        out.append(s[i])
                        step()
                        if (inTemplate && depth == 0) return
                        depth--
                    }
                    else -> { out.append(s[i]); step() }
                }
            }
        }

        /**
         * A backtick-quoted identifier: code, kept as written, running to the next backtick on
         * the same line. Nothing inside it opens a char literal, a string or a comment. A lone
         * backtick with no closing one on its line is left as a single code character.
         */
        private fun backtickName() {
            val lineEnd = s.indexOf('\n', i).let { if (it < 0) s.length else it }
            val closeAt = s.indexOf('`', i + 1)
            val end = if (closeAt in 0 until lineEnd) closeAt + 1 else i + 1
            out.append(s, i, end)
            step(end - i)
        }

        private fun blockComment() {
            val start = i
            step(2)
            var depth = 1
            while (i < s.length && depth > 0) {
                when {
                    s.startsWith("/*", i) -> { depth++; step(2) }
                    s.startsWith("*/", i) -> { depth--; step(2) }
                    else -> step()
                }
            }
            var j = start
            while (j < i) {
                out.append(if (s[j] == '\n') '\n' else ' ')
                j++
            }
        }

        /**
         * A string literal. [codeView] keeps it verbatim — a real fallback such as `?: ""`
         * must still read as the empty literal it is — while every stretch of its own text,
         * outside a `${…}` hole, is recorded as a span the caller may choose to treat as prose
         * rather than code.
         */
        private fun string(quote: String) {
            val opens = line
            val text = StringBuilder()
            out.append(s, i, i + quote.length)
            step(quote.length)
            var spanStart = i
            while (i < s.length && !(s.startsWith(quote, i) && !(quote == RAW && s.startsWith("\"", i + 3)))) {
                when {
                    quote != RAW && s[i] == '\\' -> {
                        if (i > spanStart) run { spans += spanStart until i; content += spanStart until i }
                        val escStart = i
                        text.append(escape())
                        content += escStart until i
                        out.append(s, escStart, i)
                        spanStart = i
                    }
                    s.startsWith("\${", i) -> {
                        if (i > spanStart) run { spans += spanStart until i; content += spanStart until i }
                        out.append(s, i, i + 2)
                        step(2)
                        code(inTemplate = true)
                        text.append(' ')
                        spanStart = i
                    }
                    else -> {
                        text.append(s[i])
                        out.append(s[i])
                        step()
                    }
                }
            }
            if (i > spanStart) run { spans += spanStart until i; content += spanStart until i }
            val close = minOf(i + quote.length, s.length)
            out.append(s, i, close)
            step(quote.length)
            literals += Literal(opens, text.toString())
        }

        /** A char literal, or a lone quote left as code when no closing quote follows closely. */
        private fun char() {
            val closeAt = s.indexOf('\'', i + 1)
            if (closeAt < 0 || closeAt - i > 8) {
                out.append(s[i])
                step()
                return
            }
            val opens = line
            val text = StringBuilder()
            out.append(s[i])
            step()
            var spanStart = i
            while (i < s.length && s[i] != '\'') {
                if (s[i] == '\\') {
                    if (i > spanStart) run { spans += spanStart until i; content += spanStart until i }
                    val escStart = i
                    text.append(escape())
                    content += escStart until i
                    out.append(s, escStart, i)
                    spanStart = i
                } else {
                    text.append(s[i])
                    out.append(s[i])
                    step()
                }
            }
            if (i > spanStart) run { spans += spanStart until i; content += spanStart until i }
            if (i < s.length) {
                out.append(s[i])
                step()
            }
            literals += Literal(opens, text.toString())
        }

        private fun escape(): Char =
            if (i + 5 < s.length && s[i + 1] == 'u') {
                val letter = s.substring(i + 2, i + 6).toInt(16).toChar()
                step(6)
                letter
            } else {
                val letter = s.getOrElse(i + 1) { ' ' }
                step(2)
                letter
            }
    }
}
