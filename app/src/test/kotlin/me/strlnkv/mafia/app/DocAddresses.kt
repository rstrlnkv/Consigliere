package me.strlnkv.mafia.app

import java.io.File

/**
 * The address machine shared by `DocAddressTest` — *does this address exist* — and
 * `DocLineTest` — *does this address point at what it says it does*. Extracted here so the
 * two checks read one definition of what a `path:line` address in the four standing
 * documents is, rather than each growing its own copy that drifts (`CLAUDE.md:82`).
 *
 * What lives here: the [DOCS] list, backtick parsing with a fenced block skipped
 * ([addresses]), the classification a span falls into ([Kind], [kindOf]), path resolution to
 * one [File], including a unique match by base name ([resolve], with [existsAsFile] and
 * [lineCountOf] built on it), parsing of a line spec of the shape `N`, `N-M` or `N,M`
 * ([lineNumbers]), and splitting a document into sentences ([sentencesOf]) — the window
 * `DocLineTest` reads an address and its entity from.
 */
internal object DocAddresses {

    val DOCS = listOf("CLAUDE.md", "ARCHITECTURE.md", "README.md", "MOTION_SPEC.md")

    /** `.claude` and `build` excluded at any depth for the reason `CLAUDE.md:12` gives:
     * several whole copies of the tree live under the first, the second holds nothing a
     * fresh clone has. */
    val EXCLUDED_DIRS = setOf(".claude", "build", ".git", ".gradle", ".idea", ".kotlin", ".superpowers")

    enum class Kind { FILE, DIR, FILE_LINE, BASE_LINE, CONTINUATION, MEMBER, MODULE, ENGINE_TASK }

    data class Addr(val doc: String, val line: Int, val text: String, val kind: Kind) {
        override fun toString(): String = "$doc:$line `$text`"
    }

    val documents: List<Pair<String, List<String>>> by lazy {
        DOCS.map { name ->
            val f = AppSourceTree.file(name)
            name to if (f.isFile) f.readLines() else emptyList()
        }
    }

    /**
     * Every address in every document, in one pass — [Kind.CONTINUATION] included, which
     * `DocAddressTest`'s own existence check treats as [Kind.FILE_LINE]/[Kind.BASE_LINE]
     * once resolved against the block's last full path (`lastPath`, the local variable below —
     * not a linkable member, so it is named in backticks rather than a KDoc `[]` link).
     *
     * A fence holds addresses named *because they are gone* (`MOTION_SPEC.md` lists deleted
     * files there) and is skipped, exactly as the single-document version this replaces did.
     */
    val addresses: List<Addr> by lazy {
        val out = mutableListOf<Addr>()
        for ((doc, lines) in documents) {
            var fenced = false
            var lastPath: String? = null
            lines.forEachIndexed { i, line ->
                if (line.startsWith("```")) {
                    fenced = !fenced
                    return@forEachIndexed
                }
                if (fenced) return@forEachIndexed
                SPAN.findAll(line).forEach { m ->
                    val span = m.groupValues[1]
                    val kind = kindOf(span)
                    if (kind == Kind.FILE_LINE) lastPath = span.substringBeforeLast(":")
                    if (kind != null) {
                        out += Addr(doc, i + 1, span, kind)
                    } else if (CONTINUATION.matches(span) && lastPath != null) {
                        out += Addr(doc, i + 1, "$lastPath:${span.removePrefix(":")}", Kind.CONTINUATION)
                    }
                }
            }
        }
        out
    }

    /** `FILE` and `FILE_LINE` must be tried before `DIR`, or every `.kt` path lands in the directory bucket. */
    fun kindOf(s: String): Kind? = when {
        MODULE.matches(s) -> Kind.MODULE
        ENGINE_TASK.matches(s) -> Kind.ENGINE_TASK
        FILE_LINE.matches(s) && rooted(s) -> Kind.FILE_LINE
        BASE_LINE.matches(s) -> Kind.BASE_LINE
        FILE.matches(s) && rooted(s) -> Kind.FILE
        SRC_DIR.matches(s) -> Kind.DIR
        MEMBER.matches(s) -> Kind.MEMBER
        else -> null // not an address: prose, a bare name, a command
    }

    /**
     * A genuine repository path's first segment names something that actually sits at the
     * repository root — `app`, `engine`, `data`, `docs`, `settings.gradle.kts`. This is what
     * tells `context.filesDir/debug-generated.txt` (a runtime path on the phone, not a path in
     * this tree) apart from an address, without an exception list naming that one span: the root
     * is read, not enumerated. A span with no `/` at all has nothing to check here.
     */
    fun rooted(s: String): Boolean {
        val path = s.substringBefore(':')
        if ('/' !in path) return true
        return AppSourceTree.file(path.substringBefore('/')).exists()
    }

    /**
     * The one place a `path:line` address is turned into a [File] — [existsAsFile], [lineCountOf]
     * and `DocLineTest`'s own line-content check all go through this, rather than each resolving
     * again: a literal path is checked first, which covers the four documents naming one another
     * and the build files at the repository root; only when no literal path exists does a bare
     * name (`NightBoard.kt`, `screens.html`) fall back to a search of the whole tree by basename,
     * and only a *unique* match counts — two files sharing a name make the address ambiguous,
     * which is a dead address by another name. `null` means neither resolves: a dead address,
     * which is [existsAsFile]'s and `DocAddressTest`'s finding to report, not a caller's to guess
     * at by re-deriving this same lookup with its own, possibly divergent, rule.
     */
    fun resolve(path: String): File? {
        val direct = AppSourceTree.file(path)
        if (direct.isFile) return direct
        if ('/' in path) return null
        return repoFiles.filter { it.name == path }.singleOrNull()
    }

    fun existsAsFile(path: String): Boolean = resolve(path) != null

    fun lineCountOf(path: String): Int? = resolve(path)?.readLines()?.size

    /** `N`, `N-M`, or a comma-joined list of either — every line a `:line` spec names. */
    fun lineNumbers(spec: String): List<Int> = spec.split(",").flatMap { part ->
        if ('-' in part) {
            val (a, b) = part.split("-").map { it.trim().toInt() }
            (a..b).toList()
        } else {
            listOf(part.trim().toInt())
        }
    }

    fun maxLineOf(spec: String): Int = lineNumbers(spec).max()

    /**
     * The whole tree, for resolving a bare filename by basename. `.claude` and `build` are
     * excluded by name at any depth for the same reason `CLAUDE.md:12` gives: several whole
     * copies of the tree live under the first, and the second holds nothing a fresh clone has.
     */
    val repoFiles: List<File> by lazy {
        AppSourceTree.repoRoot().walkTopDown()
            .onEnter { it.name !in EXCLUDED_DIRS }
            .filter { it.isFile }
            .toList()
    }

    /**
     * [text] split into sentences, a backtick span never broken apart even where it holds a
     * period — `` `Engine.SCHEMA_VERSION` `` or `` `app/build.gradle.kts:172` `` must not end a
     * sentence on their own account. A sentence ends on `.`, `!` or `?` followed by
     * whitespace-or-end, or on a blank line (a paragraph break with no closing punctuation).
     * Colons, semicolons and dashes do **not** end a sentence here: this tree's prose chains
     * clauses with them inside one sentence on purpose, and splitting on them would shrink the
     * window below what a citation and the entity it explains actually share.
     */
    fun sentencesOf(text: String): List<String> {
        val masked = buildString {
            var inSpan = false
            for (c in text) {
                when {
                    c == '`' -> { inSpan = !inSpan; append(c) }
                    inSpan && (c == '.' || c == '!' || c == '?') -> append(' ')
                    else -> append(c)
                }
            }
        }
        val out = mutableListOf<String>()
        var start = 0
        var i = 0
        while (i < masked.length) {
            val c = masked[i]
            val end = c == '.' || c == '!' || c == '?'
            val paragraphBreak = c == '\n' && masked.getOrNull(i + 1) == '\n'
            if (end && (i + 1 >= masked.length || masked[i + 1].isWhitespace())) {
                out += text.substring(start, i + 1)
                start = i + 1
            } else if (paragraphBreak) {
                if (start < i) out += text.substring(start, i)
                start = i + 1
            }
            i++
        }
        if (start < text.length) out += text.substring(start)
        return out.map { it.trim() }.filter { it.isNotEmpty() }
    }

    /** Every backtick span of [sentence] that is not itself an address — a candidate entity,
     * classified by [entityOf]. */
    fun candidateEntities(sentence: String): List<String> = SPAN.findAll(sentence).map { it.groupValues[1] }.toList()

    val SPAN: Regex = Regex("`([^`\n]+)`")
    const val EXT = "kt|kts|md|xml|txt|json|html|properties|pro"
    val MODULE = Regex("""^(?:\./gradlew )?:(app|data|engine)$""")
    val ENGINE_TASK = Regex("""^(?:\./gradlew )?:engine:([a-z]+)$""")
    val FILE_LINE = Regex("""^([\w./-]+/[\w.-]+\.($EXT)):(\d+(?:[-,]\d+)*)$""")
    val BASE_LINE = Regex("""^(\.?[\w-]+(?:\.\w+)?):(\d+(?:[-,]\d+)*)$""")
    val FILE = Regex("""^[\w./-]+\.($EXT)$""")
    val CONTINUATION = Regex("""^:(\d+(?:[-,]\d+)*)$""")

    /** A directory is checked only under `src/`: everything else is a build product, absent from a fresh clone. */
    val SRC_DIR = Regex("""^(app|data|engine)/src/[\w./-]*$""")
    val MEMBER = Regex("""^[A-Z]\w*\.[A-Za-z_]\w*(\(\))?$""")
    val INCLUDE = Regex("""include\(":(\w+)"\)""")
    val REGISTERED_TASK = Regex("""tasks\.register<JavaExec>\("(\w+)"\)""")
}
