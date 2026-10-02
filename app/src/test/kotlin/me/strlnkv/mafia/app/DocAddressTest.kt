package me.strlnkv.mafia.app

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.DocAddresses.Kind

/**
 * Every backtick address the standing documents give — `CLAUDE.md`, the hub `ARCHITECTURE.md`
 * and each page it links, `README.md` and `MOTION_SPEC.md`, as [StandingDocuments.all] names
 * them — checked against the tree that actually exists.
 *
 * A backtick span is not one thing. Measured over the four documents there were before the
 * hub had pages, roughly a third of them are prose, a bare type name, a bare member or a
 * command — `Flow.map`, `ANDROID_SERIAL`, `./gradlew test lint` — and checking those too was
 * measured at 28 false reds and zero real defects, payable only in an exception list of the
 * shape refused in `ARCHITECTURE.md § Registries instead of a promise`: *a rule with more
 * exceptions than cases is checking something other than what it is named for*. So this test does not ask "does this name exist
 * somewhere" — it classifies each span first, by what shape it is, and checks only the shapes
 * that name one fixed place: a path, a `path:line`, a bare `Name.kt:line`, a `Type.member`, a
 * module, an `:engine` task, or a directory under `<module>/src/`.
 *
 * The classification machine ([DocAddresses]) is shared with `DocLineTest`, which asks a
 * different question of the same addresses: not *does the line exist* but *is it the line the
 * document says it is*.
 *
 * What stays deliberately unchecked, each for a stated reason:
 * 1. A bare name with no path and no type — `wakeOrder`, `NightPlanner` alone — because a
 *    substring has superstrings (`ARCHITECTURE.md § What makes a check`), and a name-only check
 *    needs the exception list refused above.
 * 2. A cited line being *code* rather than KDoc — several addresses in this tree deliberately
 *    point at a comment, because the reason for a rule lives in the comment next to it.
 * 3. Anything about what a document must not contain — a count written into prose is refused by
 *    `ARCHITECTURE.md § How these pages are kept`, and a guard over prose content guards nothing a
 *    human does not already own.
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
            StandingDocuments.all(),
            DocAddresses.documents.filter { it.second.isNotEmpty() }.map { it.first },
            "at least one of the standing documents was not read — the test is looking at nothing",
        )
        assertTrue(
            DocAddresses.documents.any { it.first.startsWith("${StandingDocuments.PAGES}/") && it.second.isNotEmpty() },
            "no page of the hub was read — the addresses on the pages are checked by nothing",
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
        val dead = addresses.filter { it.kind == Kind.FILE }.filterNot { DocAddresses.existsAsFile(it.text) }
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

    /**
     * [Kind.CONTINUATION] joins this population — a bare `:178` inherits the path of the
     * block's last full address, and it is exactly as checkable against the file it resolved to
     * as a `path:line` written out in full.
     */
    @Test
    fun `every cited line is inside the file it names`() {
        val dead = addresses.filter {
            it.kind == Kind.FILE_LINE || it.kind == Kind.BASE_LINE || it.kind == Kind.CONTINUATION
        }.mapNotNull { a ->
            val path = a.text.substringBeforeLast(":")
            val spec = a.text.substringAfterLast(":")
            val length = DocAddresses.lineCountOf(path)
            when {
                length == null -> "$a — the file does not exist, or its bare name is not unique in the tree"
                DocAddresses.maxLineOf(spec) > length -> "$a — the file has only $length lines"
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

    /**
     * `MOTION_SPEC.md` carries named sections and no numbers, and a source once cited it by a
     * section number and by motion groups that only an earlier edition had — read by nobody,
     * because that form has no heading for `DocPointerTest` to resolve. The named form is that
     * test's; this pattern refuses the numbered one, so no source writes it again.
     */
    @Test
    fun `no source cites MOTION_SPEC by a number or a group`() {
        val sources = AppSourceTree.projectFiles().filter { it.extension == "kt" || it.extension == "xml" }
        assertTrue(sources.size >= 200, "only ${sources.size} sources were read — the walk found almost nothing")
        val cited = sources.flatMap { f ->
            f.readLines().withIndex()
                .filter { (_, line) -> CITATION.containsMatchIn(line) }
                .map { (i, _) -> "${f.relativeTo(AppSourceTree.repoRoot()).path}:${i + 1}" }
        }
        assertEquals(emptyList(), cited, "a source cites MOTION_SPEC.md by a number or a group it does not have")
    }

    /** This test's own view of [DocAddresses.addresses] — a `val` and not a re-read per test. */
    private val addresses get() = DocAddresses.addresses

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

    private fun uncommented(text: String): String =
        text.replace(BLOCK_COMMENT, " ").replace(LINE_COMMENT, "")

    private val includedModules: Set<String> by lazy {
        DocAddresses.INCLUDE.findAll(AppSourceTree.file("settings.gradle.kts").readText()).map { it.groupValues[1] }.toSet()
    }

    private val engineTasks: Set<String> by lazy {
        DocAddresses.REGISTERED_TASK.findAll(AppSourceTree.file("engine/build.gradle.kts").readText())
            .map { it.groupValues[1] }.toSet()
    }

    private companion object {
        val BLOCK_COMMENT = Regex("""/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL)
        val LINE_COMMENT = Regex("""//[^\n]*""")
        val DECL = Regex("""\b(?:class|object|interface)\s+([A-Z]\w*)""")
        val CITATION = Regex("""MOTION_SPEC(\.md)?.{0,4}§\s?\d+|MOTION_SPEC [A-Z]\d+""")
    }
}
