package me.strlnkv.mafia.app

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Every backtick address the four documents give, checked against the tree that actually exists.
 *
 * A backtick span is not one thing. Measured over `CLAUDE.md`, `ARCHITECTURE.md`, `README.md`
 * and `MOTION_SPEC.md`, roughly a third of them are prose, a bare type name, a bare member or a
 * command — `Flow.map`, `ANDROID_SERIAL`, `./gradlew test lint` — and checking those too was
 * measured at 28 false reds and zero real defects, payable only in an exception list of the
 * shape `CLAUDE.md:70` forbids by name: *a rule with more exceptions than cases is checking
 * something other than what it is named for*. So this test does not ask "does this name exist
 * somewhere" — it classifies each span first, by what shape it is, and checks only the shapes
 * that name one fixed place: a path, a `path:line`, a bare `Name.kt:line`, a `Type.member`, a
 * module, an `:engine` task, or a directory under `<module>/src/`.
 *
 * What stays deliberately unchecked, each for a stated reason:
 * 1. A bare name with no path and no type — `wakeOrder`, `NightPlanner` alone — because a
 *    substring has superstrings (`CLAUDE.md:71`) and a name-only check needs the exception list
 *    refusal 1 forbids.
 * 2. A cited line being *code* rather than KDoc — several addresses in this tree deliberately
 *    point at a comment, because the reason for a rule lives in the comment next to it.
 * 3. Anything about what a document must not contain — `CLAUDE.md:87` already forbids writing a
 *    count into prose, and a guard over prose content guards nothing a human does not already own.
 * 4. A span inside a fenced block — `MOTION_SPEC.md` lists files precisely because they were
 *    *deleted*; an existence check over them would have been red on the day they were written.
 * 5. Kotlin visibility (`private`/`public`) — one defect caught, a parser to keep afterwards; the
 *    `Type.member` form already covers what visibility would have argued about.
 * 6. `Type.member` where the tree does not declare `Type` at all — `Activity`, `Flow`,
 *    `LocalDate` are the platform's or the standard library's, and a question the tree cannot
 *    answer is not this test's to ask.
 */
class DocAddressTest {

    @Test
    fun `the test is actually looking at the documents`() {
        assertEquals(
            DOCS,
            documents.filter { it.second.isNotEmpty() }.map { it.first },
            "at least one of the four documents was not read — the test is looking at nothing",
        )
        assertTrue(
            addresses.count { it.kind == Kind.FILE } >= 40,
            "found ${addresses.count { it.kind == Kind.FILE }} file paths",
        )
        assertTrue(
            addresses.count { it.kind == Kind.FILE_LINE } >= 20,
            "found ${addresses.count { it.kind == Kind.FILE_LINE }} path:line addresses",
        )
        assertTrue(
            addresses.count { it.kind == Kind.MEMBER } >= 4,
            "found ${addresses.count { it.kind == Kind.MEMBER }} Type.member addresses",
        )
        assertTrue(declarations.size >= 200, "found ${declarations.size} declared types")
    }

    @Test
    fun `every path the documents name as a file exists`() {
        val dead = addresses.filter { it.kind == Kind.FILE }.filterNot { existsAsFile(it.text) }
        assertEquals(
            emptyList(),
            dead,
            "a document names a file the tree does not have:\n${dead.joinToString("\n")}",
        )
    }

    @Test
    fun `every directory the documents name exists`() {
        val dead = addresses.filter { it.kind == Kind.DIR }.filterNot { AppSourceTree.file(it.text).isDirectory }
        assertEquals(
            emptyList(),
            dead,
            "a document names a directory the tree does not have:\n${dead.joinToString("\n")}",
        )
    }

    @Test
    fun `every cited line is inside the file it names`() {
        val dead = addresses.filter { it.kind == Kind.FILE_LINE || it.kind == Kind.BASE_LINE }.mapNotNull { a ->
            val path = a.text.substringBeforeLast(":")
            val spec = a.text.substringAfterLast(":")
            val length = lineCountOf(path)
            when {
                length == null -> "$a — the file does not exist, or its bare name is not unique in the tree"
                maxLineOf(spec) > length -> "$a — the file has only $length lines"
                else -> null
            }
        }
        assertEquals(
            emptyList(),
            dead,
            "a document cites a line past the end of its file:\n${dead.joinToString("\n")}",
        )
    }

    @Test
    fun `every module and engine task the documents name is registered`() {
        val dead = addresses.filter { it.kind == Kind.MODULE || it.kind == Kind.ENGINE_TASK }.mapNotNull { a ->
            val name = a.text.substringAfterLast(":")
            val known = when (a.kind) {
                Kind.MODULE -> name in includedModules
                else -> name in engineTasks
            }
            if (known) null else "$a — not registered in " +
                if (a.kind == Kind.MODULE) "settings.gradle.kts" else "engine/build.gradle.kts"
        }
        assertEquals(
            emptyList(),
            dead,
            "a document names a module or an :engine task the build does not have:\n${dead.joinToString("\n")}",
        )
    }

    /**
     * Comments are stripped before a member is looked for, and that is not an optimisation: in
     * `NightPlanner.kt` the word `wakeOrder` occurs several times, most of them in KDoc and one
     * inside `byWakeOrder`, where a word boundary alone would not tell the two apart.
     */
    @Test
    fun `every member the documents write as a type and a member is in that type`() {
        val dead = addresses.filter { it.kind == Kind.MEMBER }.mapNotNull { a ->
            val (type, member) = a.text.removeSuffix("()").split(".", limit = 2)
            // A type the tree does not declare is foreign (`Activity`, `Flow`, `LocalDate`). This
            // is not an exception list but a question put to the tree, and it cannot go stale.
            val where = declarations[type] ?: return@mapNotNull null
            val word = Regex("""\b${Regex.escape(member)}\b""")
            if (where.any { word.containsMatchIn(uncommented(it.readText())) }) null
            else "$a — `$member` is not in ${where.joinToString { it.name }} outside comments"
        }
        assertEquals(
            emptyList(),
            dead,
            "a document names a member its type does not have:\n${dead.joinToString("\n")}",
        )
    }

    @Test
    fun `the sources citing MOTION_SPEC by a number are exactly the ones the document lists`() {
        val cited = allProjectFiles.filter { it.extension == "kt" || it.extension == "xml" }
            .flatMap { f ->
                f.readLines().withIndex()
                    .filter { (_, line) -> CITATION.containsMatchIn(line) }
                    .map { (i, _) -> "${f.relativeTo(AppSourceTree.repoRoot()).path}:${i + 1}" }
            }.toSortedSet()
        // The set is taken by shape, not by the document's own line numbers: the two fenced
        // blocks in MOTION_SPEC.md that list files precisely because they were deleted carry no
        // line number and never enter this set on either side.
        val declared = fencedLines("MOTION_SPEC.md").filter { PATH_LINE_ONLY.matches(it) }.toSortedSet()
        assertEquals(
            declared,
            cited,
            "the code and MOTION_SPEC.md disagree about who cites the spec by number",
        )
    }

    private enum class Kind { FILE, DIR, FILE_LINE, BASE_LINE, MEMBER, MODULE, ENGINE_TASK }

    private data class Addr(val doc: String, val line: Int, val text: String, val kind: Kind) {
        override fun toString(): String = "$doc:$line `$text`"
    }

    private val documents: List<Pair<String, List<String>>> by lazy {
        DOCS.map { name ->
            val f = AppSourceTree.file(name)
            name to if (f.isFile) f.readLines() else emptyList()
        }
    }

    /**
     * Spans in backticks — except those inside a triple-backtick fence. A fence holds addresses
     * the document names *because they are gone*: `MOTION_SPEC.md` lists deleted files there, and
     * an existence check would have been red from the day that paragraph was written.
     */
    private val addresses: List<Addr> by lazy {
        val out = mutableListOf<Addr>()
        for ((doc, lines) in documents) {
            var fenced = false
            lines.forEachIndexed { i, line ->
                if (line.startsWith("```")) {
                    fenced = !fenced
                    return@forEachIndexed
                }
                if (fenced) return@forEachIndexed
                SPAN.findAll(line).forEach { m ->
                    kindOf(m.groupValues[1])?.let { out += Addr(doc, i + 1, m.groupValues[1], it) }
                }
            }
        }
        out
    }

    /** `FILE` and `FILE_LINE` must be tried before `DIR`, or every `.kt` path lands in the directory bucket. */
    private fun kindOf(s: String): Kind? = when {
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
    private fun rooted(s: String): Boolean {
        val path = s.substringBefore(':')
        if ('/' !in path) return true
        return AppSourceTree.file(path.substringBefore('/')).exists()
    }

    /**
     * A file address is checked against its literal path first — that is what covers the four
     * documents naming one another and the build files at the repository root. Only when no
     * literal path exists does a bare name (`NightBoard.kt`, `screens.html`) fall back to a
     * search of the whole tree by basename, and only a *unique* match counts: two files sharing a
     * name make the address ambiguous, which is a dead address by another name.
     */
    private fun existsAsFile(path: String): Boolean {
        if (AppSourceTree.file(path).isFile) return true
        if ('/' in path) return false
        return repoFiles.count { it.name == path } == 1
    }

    private fun lineCountOf(path: String): Int? {
        val direct = AppSourceTree.file(path)
        if (direct.isFile) return direct.readLines().size
        if ('/' in path) return null
        return repoFiles.filter { it.name == path }.singleOrNull()?.readLines()?.size
    }

    private fun maxLineOf(spec: String): Int =
        spec.split(",").flatMap { it.split("-") }.maxOf { it.trim().toInt() }

    private fun uncommented(text: String): String =
        text.replace(BLOCK_COMMENT, " ").replace(LINE_COMMENT, "")

    private fun fencedLines(doc: String): List<String> {
        val out = mutableListOf<String>()
        var fenced = false
        for (line in AppSourceTree.file(doc).readLines()) {
            if (line.startsWith("```")) {
                fenced = !fenced
                continue
            }
            if (fenced) out += line.trim()
        }
        return out
    }

    /** Every source directory a `Type.member` or a `path:line` address might resolve against. */
    private val moduleSourceDirs = listOf(
        "engine/src/main/kotlin", "engine/src/test/kotlin",
        "data/src/main/kotlin", "data/src/test/kotlin",
        AppSourceTree.MODULE, AppSourceTree.DEBUG_MODULE, "app/src/test/kotlin",
    )

    private val allKotlinSources: List<File> by lazy {
        moduleSourceDirs.map { AppSourceTree.file(it) }.filter { it.isDirectory }
            .flatMap { it.walkTopDown().filter { f -> f.isFile && f.extension == "kt" } }
            .sortedBy { it.path }
    }

    /** Type name to the file(s) that declare it, read off `class`/`object`/`interface`, comments stripped. */
    private val declarations: Map<String, List<File>> by lazy {
        allKotlinSources
            .flatMap { f -> DECL.findAll(uncommented(f.readText())).map { it.groupValues[1] to f } }
            .groupBy({ it.first }, { it.second })
    }

    /** All files under the three modules' `src/`, every extension — what `MOTION_SPEC` citations are read from. */
    private val allProjectFiles: List<File> by lazy {
        listOf("engine/src", "data/src", "app/src").map { AppSourceTree.file(it) }.filter { it.isDirectory }
            .flatMap { it.walkTopDown().filter { f -> f.isFile } }
            .sortedBy { it.path }
    }

    /**
     * The whole tree, for resolving a bare filename by basename. `.claude` and `build` are
     * excluded by name at any depth for the same reason `CLAUDE.md:12` gives: several whole
     * copies of the tree live under the first, and the second holds nothing a fresh clone has.
     */
    private val repoFiles: List<File> by lazy {
        AppSourceTree.repoRoot().walkTopDown()
            .onEnter { it.name !in EXCLUDED_DIRS }
            .filter { it.isFile }
            .toList()
    }

    private val includedModules: Set<String> by lazy {
        INCLUDE.findAll(AppSourceTree.file("settings.gradle.kts").readText()).map { it.groupValues[1] }.toSet()
    }

    private val engineTasks: Set<String> by lazy {
        REGISTERED_TASK.findAll(AppSourceTree.file("engine/build.gradle.kts").readText())
            .map { it.groupValues[1] }.toSet()
    }

    private companion object {
        val DOCS = listOf("CLAUDE.md", "ARCHITECTURE.md", "README.md", "MOTION_SPEC.md")
        val EXCLUDED_DIRS = setOf(".claude", "build", ".git", ".gradle", ".idea", ".kotlin", ".superpowers")

        val SPAN = Regex("`([^`\n]+)`")
        const val EXT = "kt|kts|md|xml|txt|json|html|properties|pro"
        val MODULE = Regex("""^(?:\./gradlew )?:(app|data|engine)$""")
        val ENGINE_TASK = Regex("""^(?:\./gradlew )?:engine:([a-z]+)$""")
        val FILE_LINE = Regex("""^([\w./-]+/[\w.-]+\.($EXT)):(\d+(?:[-,]\d+)*)$""")
        val BASE_LINE = Regex("""^(\.?[\w-]+(?:\.\w+)?):(\d+(?:[-,]\d+)*)$""")
        val FILE = Regex("""^[\w./-]+\.($EXT)$""")

        /** A directory is checked only under `src/`: everything else is a build product, absent from a fresh clone. */
        val SRC_DIR = Regex("""^(app|data|engine)/src/[\w./-]*$""")
        val MEMBER = Regex("""^[A-Z]\w*\.[A-Za-z_]\w*(\(\))?$""")
        val BLOCK_COMMENT = Regex("""/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL)
        val LINE_COMMENT = Regex("""//[^\n]*""")
        val DECL = Regex("""\b(?:class|object|interface)\s+([A-Z]\w*)""")
        val CITATION = Regex("""MOTION_SPEC(\.md)?.{0,4}§\s?\d+|MOTION_SPEC [A-Z]\d+""")
        val PATH_LINE_ONLY = Regex("""^[\w./-]+\.\w+:\d+$""")
        val INCLUDE = Regex("""include\(":(\w+)"\)""")
        val REGISTERED_TASK = Regex("""tasks\.register<JavaExec>\("(\w+)"\)""")
    }
}
