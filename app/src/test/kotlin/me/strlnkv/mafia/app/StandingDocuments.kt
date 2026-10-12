package me.strlnkv.mafia.app

/**
 * The standing documents, named once: which they are, how one is walked line by line outside
 * its fences, what its headings are, and how a section pointer into one is read.
 *
 * Three checks kept their own list of the documents (`DocAddresses`, `DocOverlapTest`,
 * `PackagingAddressTest`) and the document checks walked fences in their own dialects — two
 * of them trimming a line before looking for a fence (`DocOverlapTest` and `SectionPointerTest`
 * as they stood), the others not. With `ARCHITECTURE.md` a hub
 * whose pages live under [PAGES], a fourth copy of the list would have had to learn the pages
 * too, and the first copy that did not would have stayed green over a page it never read.
 * The shape is Helm's `Tests/Support/StandingDocuments.swift`, outside this tree.
 *
 * The rules this reads are `ARCHITECTURE.md § How these pages are kept`.
 */
internal object StandingDocuments {

    const val HUB = "ARCHITECTURE.md"

    /** The flat directory the hub's pages live in. */
    const val PAGES = "Architecture"

    const val CLAUDE = "CLAUDE.md"

    const val MOTION = "MOTION_SPEC.md"

    /** `CLAUDE.md`, the hub, `README.md` and the declared addition. `CHANGELOG.md` is declared
     * absent in the crew's project file — there has been no release — and so is not here. */
    val FIXED = listOf(CLAUDE, HUB, "README.md", MOTION)

    /** [FIXED] and the pages the hub links, repo-relative, the pages in link order — what the
     * hub links, not what the directory happens to hold; `DocPagesTest` compares the two. */
    fun all(): List<String> = FIXED + linkedPages(text(HUB))

    /** A document's text by its repo-relative path; a missing file reads as `""`, which every
     * caller's canary turns into a failure rather than a pass over nothing. */
    fun text(path: String): String {
        val file = AppSourceTree.file(path)
        return if (file.isFile) file.readText() else ""
    }

    /** The repo-relative pages [hub] links, in link order. */
    fun linkedPages(hub: String): List<String> = PAGE_LINK.findAll(hub).map { it.groupValues[1] }.toList()

    /**
     * One line of a document: its 1-based [number], its [text], whether it is [fenced] — a
     * fence marker counts as fenced on both sides of its toggle, since it is never content —
     * and the [heading] it opens, if it is a heading outside a fence.
     */
    data class Line(val number: Int, val text: String, val fenced: Boolean, val heading: String?)

    /**
     * The one fence and heading walker. A fence opens on a line whose trimmed start is three
     * backticks or three tildes and closes on the same kind — the other kind inside it is
     * content; a `# comment` inside a shell block is not a section, and counting it would let
     * a pointer at it resolve.
     */
    fun walk(text: String): List<Line> {
        var open: String? = null
        return text.lines().mapIndexed { i, raw ->
            val kind = FENCES.firstOrNull { raw.trimStart().startsWith(it) }
            val marker = kind != null && (open == null || open == kind)
            if (marker) open = if (open == null) kind else null
            val inFence = marker || open != null
            val heading = if (inFence) null else HEADING.matchEntire(raw.trimStart())?.groupValues?.get(1)
            Line(i + 1, raw, inFence, heading)
        }
    }

    /** The headings of [text] outside fences, as written, longest first — so a short heading
     * that is a prefix of a longer one never wins a match the longer one deserved. */
    fun headings(text: String): List<String> =
        walk(text).mapNotNull { it.heading }.sortedByDescending { it.length }

    /** The lines under [heading] up to the next heading of any level, both exclusive, or
     * `null` when [text] has no such heading. */
    fun section(heading: String, text: String): List<String>? {
        val lines = walk(text)
        val start = lines.indexOfFirst { it.heading == heading }
        if (start < 0) return null
        val rest = lines.drop(start + 1)
        val end = rest.indexOfFirst { it.heading != null }.let { if (it < 0) rest.size else it }
        return rest.take(end).map { it.text }
    }

    /** A heading and the repo-relative file it is written in. */
    data class Heading(val text: String, val file: String)

    /**
     * The headings a pointer names by the bare document name before the section sign:
     * `ARCHITECTURE` is the hub and every page it links, `CLAUDE` and `MOTION_SPEC` their own
     * file. Duplicates are kept, not collapsed, so a heading written twice is seen as two.
     */
    fun headingsOf(document: String): List<Heading> {
        val files = when (document) {
            "ARCHITECTURE" -> listOf(HUB) + linkedPages(text(HUB))
            "CLAUDE" -> listOf(CLAUDE)
            "MOTION_SPEC" -> listOf(MOTION)
            else -> error("$document is not a document whose headings a pointer names")
        }
        return files.flatMap { file -> headings(text(file)).map { Heading(it, file) } }
            .sortedByDescending { it.text.length }
    }

    /**
     * How a section pointer is read. One parser serves the documents and the code: a heading
     * is matched exactly and ends at a terminator — `.`, `,`, `;`, `:`, `)`, `]`, a line end,
     * the next section sign, an arrow or the end of the text, one closing mark (a backtick, a
     * quote, an asterisk) allowed between the heading and the terminator. A pointer that is
     * only a prefix of a heading, or a heading followed by prose with no punctuation, is dead;
     * the price is that such prose has to be punctuated.
     */
    object Pointer {

        /** A pointer that names its document: the bare name, an optional `.md`, an optional
         * closing backtick, then the sign. Group 1 is the key [headingsOf] reads. */
        val NAMED = Regex("""\b(ARCHITECTURE|CLAUDE|MOTION_SPEC)(?:\.md)?`?[ \t]*§""")

        /** A document name that the next section sign belongs to — what tells a named pointer
         * after an arrow from a bare one. */
        private val NAMED_BEFORE = Regex("""\b(?:ARCHITECTURE|CLAUDE|MOTION_SPEC)(?:\.md)?`?[ \t]*$""")

        private const val SIGN = '§'
        private const val ARROW = '→'
        private val CLOSERS = setOf('`', '"', '»', '”', '*', '\'')
        private val TERMINATORS = setOf('.', ',', ';', ':', ')', ']', '\n')

        /** Markdown soft breaks: a newline between two non-blank lines becomes a space, a
         * quote marker dropped; a blank line, a list item, a table row and a heading stay. */
        private val SOFT_BREAK = Regex("""(?<=\S)[ \t]*\n[ \t]*(?:>[ \t]*)?(?=\S)(?![-*+|#][ \t]|\d+\.[ \t]|#)""")

        /** A string literal split by `+`, the plus closing the first line or opening the next. */
        private val STRING_SPLIT = Regex(""""[ \t]*(?:\+[ \t]*\n|\n[ \t]*\+)[ \t]*"""")

        /** A KDoc line continuing the previous one; neither a closing marker nor a blank KDoc
         * line (a paragraph break) is joined. */
        private val KDOC_CONTINUATION = Regex("""\n[ \t]*\*(?!/)(?![ \t]*(?:\n|$))[ \t]?""")

        /** A `//` line continuing the previous one, a blank one excepted. */
        private val LINE_COMMENT_CONTINUATION = Regex("""\n[ \t]*//+(?![ \t]*(?:\n|$))[ \t]?""")

        /** [text] with markdown's soft line breaks joined, for a document or an XML comment. */
        fun joined(text: String): String = SOFT_BREAK.replace(text, " ")

        /** [text] of a Kotlin or Gradle file with its continuations joined: a string split by
         * `+`, then KDoc and `//` lines. A pointer ending a comment before code keeps its line
         * end, which terminates it. */
        fun joinedCode(text: String): String =
            LINE_COMMENT_CONTINUATION.replace(KDOC_CONTINUATION.replace(STRING_SPLIT.replace(text, ""), " "), " ")

        /** The Gradle files read as source beside the `.kt` and `.xml` ones. */
        val GRADLE_FILES = listOf(
            "settings.gradle.kts", "build.gradle.kts",
            "app/build.gradle.kts", "data/build.gradle.kts", "engine/build.gradle.kts",
        )

        /**
         * The one walk over the source of the three modules, shared by the two checks that read
         * it (`DocPointerTest` and `SectionPointerTest`): every `.kt` and `.xml` of their `src/`
         * and the [GRADLE_FILES], as the path from the root and the text joined by the reader
         * its kind of file needs — [joined] for `.xml`, [joinedCode] for the rest.
         */
        fun sources(): List<Pair<String, String>> {
            val root = AppSourceTree.repoRoot()
            val files = AppSourceTree.projectFiles().filter { it.extension == "kt" || it.extension == "xml" } +
                GRADLE_FILES.map { AppSourceTree.file(it) }.filter { it.isFile }
            return files.map { file ->
                val text = file.readText()
                file.relativeTo(root).path to if (file.extension == "xml") joined(text) else joinedCode(text)
            }
        }

        /** The heading [rest] — everything after a section sign — names among [headings], or
         * `null`. Headings are tried longest first. */
        fun resolve(rest: String, headings: List<String>): String? {
            var text = rest.trimStart(' ', '\t')
            if (text.firstOrNull()?.let { it in "«\"“`*" } == true) text = text.drop(1)
            for (heading in headings.sortedByDescending { it.length }) {
                if (!text.startsWith(heading)) continue
                var after = text.substring(heading.length)
                if (after.firstOrNull()?.let { it in CLOSERS } == true) after = after.drop(1)
                val next = after.firstOrNull() ?: return heading
                if (next in TERMINATORS) return heading
                val trimmed = after.trimStart(' ', '\t')
                if (trimmed.isEmpty() || trimmed[0] == SIGN || trimmed[0] == ARROW || trimmed[0] == '\n') return heading
            }
            return null
        }

        /** One named pointer: the document key and the text after its sign. */
        data class Named(val document: String, val rest: String)

        /** Every named pointer in [joined], which the caller has joined with [joined] or
         * [joinedCode] — only the caller knows which kind of file it read. */
        fun named(joined: String): List<Named> = NAMED.findAll(joined).map {
            val from = it.range.last + 1
            Named(it.groupValues[1], joined.substring(from, minOf(joined.length, from + REST_WINDOW)))
        }.toList()

        /**
         * The bare pointers of `CLAUDE.md`: every section sign after the first arrow of a line
         * that is not part of a named pointer, as the text up to the next sign. The second list
         * holds the lines carrying a sign outside that shape.
         */
        fun arrow(claude: String): Pair<List<String>, List<String>> {
            val pointers = mutableListOf<String>()
            val stray = mutableListOf<String>()
            for (line in claude.lines()) {
                if (SIGN !in line) continue
                val at = line.indexOf(ARROW)
                if (at < 0) {
                    stray += line
                    continue
                }
                if (SIGN in line.substring(0, at)) stray += line
                val parts = line.substring(at + 1).split(SIGN)
                for (i in 1 until parts.size) {
                    if (!NAMED_BEFORE.containsMatchIn(parts[i - 1])) pointers += parts[i]
                }
            }
            return pointers to stray
        }

        /** The text [named] keeps after a sign — longer than any heading, short enough for a
         * failure message. */
        private const val REST_WINDOW = 240
    }

    private val FENCES = listOf("```", "~~~")
    private val PAGE_LINK = Regex("""\]\(($PAGES/[A-Za-z0-9]+\.md)\)""")
    private val HEADING = Regex("""^#{1,6}[ \t]+(.*\S)[ \t]*$""")
}
