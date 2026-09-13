package me.strlnkv.mafia.app

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * [AppSourceTree.stripComments] run over the files it is given, asserting the properties its
 * callers stand on rather than the shapes it was written for.
 *
 * [CommentFilterTest] is the shape-by-shape proof against an inline fixture: it says the scanner
 * answers correctly on the constructs somebody thought of. This one says nothing about any
 * construct. It feeds the scanner the whole tree — every `.kt` and `.kts` under the three modules
 * plus the build files themselves — and requires structural invariants of the answer, so a shape
 * nobody thought of is caught by the property it breaks instead of by a fixture that does not
 * carry it. The third invariant holds over a smaller set, for the reason given under it.
 *
 * **Invariant one: the answer is the same size as the question.** Every reader of this scanner
 * reports a `file:line` — `PackagingAddressTest` compares the lines two documents cite against the
 * lines the build file declares, `PackagingCacheTest` names the line a task body reads a script
 * declaration on. Both are true only while stripping a comment moves no character to another line.
 * The scanner promises this by blanking rather than dropping; the promise is worth what a check on
 * it is worth, and the filter it replaced — a per-line regex that dropped a whole line — broke it
 * on every file with a comment in it.
 *
 * **Invariant two: no file leaves the scan inside a comment.** A comment that opens and never
 * closes blanks the rest of the file, and a guard searching that file then finds nothing and says
 * nothing — the silent direction of being wrong, and unbounded: one line of input costs every line
 * after it. The probe appends a marker to the file and requires it to survive, which it does
 * exactly when the scan reached the end of the file outside a comment.
 *
 * **Invariant three: no file a reader of this scanner actually reads leaves the scan outside
 * `CODE`.** Stronger than invariant two — outside `CODE` covers ending inside a string or a
 * character literal as well as inside a comment — and asserted over a smaller set, because
 * tree-wide it is false today and over the read set it is true. Two shapes still desynchronise
 * the scan, neither of them a template and neither repaired here: a backtick-quoted identifier
 * holding an apostrophe (`CommentFilterTest.kt`'s own name for its `` `a block comment's body…` ``
 * test) is read by `CODE` as opening a character literal, since this scanner has no notion of a
 * backtick-quoted identifier at all; and a raw string whose content ends in more than three
 * consecutive quote characters (`AppStringsCoverageTest.kt:38`,
 * `` Regex("""\bname="([^"]+)"""") ``) closes on the first three quotes of that run rather than
 * the last three, which is where real Kotlin closes it. Both live only under `src/test` today,
 * which no reader of this scanner reads — hence the smaller set rather than a repair.
 *
 * **What it buys over invariant two, measured rather than argued.** Once the scan is a quote out of
 * step, real code is read as string content *and real string content is read as code* — so a block
 * comment's open marker sitting inside an ordinary string literal opens a comment that never closes,
 * and every line after it is blanked. (Written as "open marker" here rather than the two characters
 * themselves, because the sequence written literally in this KDoc opens a nested comment for the
 * compiler reading this file — Kotlin nests them.) That end state was reached on `MainActivity.kt`
 * by the four-quote regex above followed by a string literal carrying that open marker, and with a
 * hard-coded `.coerceAtLeast(120f)` after it [me.strlnkv.mafia.app.common.RefreshRateTest] passed at
 * EXIT=0 — five tests run, none failed — over the literal it exists to catch, its own
 * character-count canary surviving because the file is blanked from the desynchronising line and not
 * from the top. Invariant two catches *that* state, the finished damage, since the comment runs to
 * end of file. What it cannot catch is the desynchronisation itself: the four-quote regex alone in
 * `MainActivity.kt`, and a single backtick-quoted identifier holding an apostrophe alone, each leave
 * invariant two green and only this one red. Those are the states in which every string in the file
 * is already being searched as code and every line of code as a string, one added open marker away
 * from the silent case above.
 *
 * **What it does not promise.** Ending in `CODE` is a necessary condition of a synchronised scan and
 * not a sufficient one: a file can lose step in the middle and regain it before the end, and then no
 * probe appended after the last character can tell. The same four-quote shape placed in
 * `app/build.gradle.kts` does exactly that and is *not* caught here. What covers the build file is
 * its two readers themselves: both open by asserting that what they search for is present —
 * `PackagingAddressTest` that each construct is found exactly once, `PackagingCacheTest` that a
 * registration and a body were found at all — so a blanked build file trips those before the search
 * ever runs. It is `RefreshRateTest` that asserts an *absence*, which a blanked file grants for free,
 * and `:app`'s own sources are what it reads. Hence this set, and hence a check here rather than a
 * fourth canary there.
 *
 * Every file read here is already a declared Gradle input of this task (`app/build.gradle.kts`,
 * the `engineMainSources`, `dataMainSources`, `engineTestSources`, `dataTestSources`,
 * `appMainKotlinSources`, `appDebugKotlinSources`, `appTestKotlinSources` and `standingDocuments`
 * properties), so an edit to any of them re-runs this check instead of leaving it UP-TO-DATE.
 */
class CommentScannerTreeTest {

    @Test
    fun `the scan reads the whole tree and not a handful of files`() {
        assertTrue(
            kotlinFiles().size > MIN_FILES,
            "the scan found only ${kotlinFiles().size} Kotlin files under " +
                "${AppSourceTree.repoRoot().absolutePath} — a filter checked against almost nothing " +
                "passes on everything",
        )
        for (path in BUILD_FILES) {
            assertTrue(
                AppSourceTree.file(path).isFile,
                "no $path under ${AppSourceTree.repoRoot().absolutePath} — the build files are what " +
                    "`codeLines` is actually pointed at, and this scan would be missing them",
            )
        }
    }

    @Test
    fun `stripping a comment moves no character onto another line`() {
        val moved = kotlinFiles().mapNotNull { file ->
            val text = file.readText()
            val code = AppSourceTree.stripComments(text)
            val newlines = text.count { it == '\n' }
            val strippedNewlines = code.count { it == '\n' }
            when {
                code.length != text.length ->
                    "${relative(file)}: ${text.length} characters in, ${code.length} out"
                strippedNewlines != newlines ->
                    "${relative(file)}: $newlines lines in, $strippedNewlines out"
                else -> null
            }
        }
        assertEquals(
            emptyList(), moved,
            "A comment was dropped rather than blanked, so every line below it in these files now " +
                "stands at a different number than the file on disk carries it on. Every `file:line` " +
                "a guard reading this scanner reports is off by that much.",
        )
    }

    @Test
    fun `no file leaves the scan inside a comment`() {
        val swallowed = kotlinFiles()
            .filter { MARKER !in AppSourceTree.stripComments(it.readText() + "\n$MARKER\n") }
            .map { relative(it) }
        assertEquals(
            emptyList(), swallowed,
            "The scan of these files reaches the end of the file still inside a comment, so every " +
                "line from wherever that comment opened is blank to any guard reading them. A search " +
                "over such a file finds nothing and reports nothing — it goes green on a tree it " +
                "never read. Find where the scanner thinks a comment opens: a block-comment marker " +
                "inside a string the scanner did not recognise as one is the shape that does this.",
        )
    }

    /**
     * The read set, not the whole tree: `:app`'s two source sets — which hold `MainActivity.kt`,
     * every file of the module a source guard may be pointed at next, and nothing under
     * `src/test` — plus the three build files, which is what the two packaging guards read.
     * Taken as whole source sets rather than as the two paths read today, so a reader added
     * anywhere in `:app`'s own code is covered without an edit here.
     */
    private fun readFiles(): List<File> =
        (AppSourceTree.appFiles() + BUILD_FILES.map { AppSourceTree.file(it) }.filter { it.isFile })
            .distinctBy { it.path }
            .sortedBy { it.path }

    @Test
    fun `the read set is the module and not a handful of files`() {
        assertTrue(
            readFiles().size > MIN_READ_FILES,
            "the read set resolved to only ${readFiles().size} files under " +
                "${AppSourceTree.repoRoot().absolutePath} — the invariant below would hold of " +
                "almost nothing and pass on everything",
        )
        for (path in BUILD_FILES) {
            assertTrue(
                AppSourceTree.file(path).isFile,
                "no $path under ${AppSourceTree.repoRoot().absolutePath} — the build files are half " +
                    "of what the readers of this scanner are pointed at, and this set would be " +
                    "missing them",
            )
        }
    }

    @Test
    fun `no file a reader of this scanner reads leaves the scan outside code`() {
        val desynchronised = readFiles().filter { file ->
            val text = file.readText()
            // Ends in CODE exactly when both hold: a bare marker appended to the file survives
            // (the scan is not inside a comment) and the same marker behind a line-comment marker
            // does not (the scan is not inside a string or a character literal, where a comment
            // marker is only text). Either alone is half the property.
            val outsideComment = MARKER in AppSourceTree.stripComments(text + "\n" + MARKER + "\n")
            val insideCode = MARKER !in AppSourceTree.stripComments(text + "\n// " + MARKER + "\n")
            !(outsideComment && insideCode)
        }.map { relative(it) }
        assertEquals(
            emptyList(), desynchronised,
            "The scan of these files ends outside code — inside a string, a character literal or a " +
                "comment — so from wherever it lost step, this scanner reads the file's strings as " +
                "code and its code as strings. A block-comment opener inside an ordinary string " +
                "literal then blanks every line after it, and a guard asserting an absence over such " +
                "a file passes having read nothing: `RefreshRateTest` did, at EXIT=0, over a " +
                "hard-coded refresh rate. Two shapes are known to do this and are named in this " +
                "file's own doc — a backtick-quoted identifier holding an apostrophe, and a raw " +
                "string whose content ends in more than three consecutive quote characters. Either " +
                "teach `AppSourceTree.stripComments` the shape, or write the line another way.",
        )
    }

    private fun relative(file: File): String =
        file.path.removePrefix(AppSourceTree.repoRoot().path).removePrefix("/")

    private fun kotlinFiles(): List<File> =
        (AppSourceTree.projectFiles().filter { it.extension == "kt" || it.extension == "kts" } +
            BUILD_FILES.map { AppSourceTree.file(it) }.filter { it.isFile })
            .distinctBy { it.path }
            .sortedBy { it.path }

    private companion object {
        /** The build files, which `AppSourceTree.projectFiles()` does not walk and which are the
         * files `codeLines` is actually pointed at today. */
        val BUILD_FILES = listOf("app/build.gradle.kts", "engine/build.gradle.kts", "data/build.gradle.kts")

        /** Appended after a file's own text: it survives the scan exactly when the scan ended
         * outside a comment. A word no source file carries, so its presence means only this. */
        const val MARKER = "zzScanEndProbe"

        /** A floor on what was read, so a tree the roots did not resolve against fails here rather
         * than letting both invariants hold vacuously of an empty list. */
        const val MIN_FILES = 200

        /** The same floor for the read set of invariant three, well under `:app`'s own file count:
         * an unresolved root returns a deliberately non-existent path, whose walk is empty, and an
         * empty read set satisfies "every file ends in CODE" on nothing at all. */
        const val MIN_READ_FILES = 100
    }
}
