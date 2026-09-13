package me.strlnkv.mafia.app

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * [AppSourceTree.stripComments] run over every Kotlin file the repository holds, asserting the two
 * properties its callers stand on rather than the shapes it was written for.
 *
 * [CommentFilterTest] is the shape-by-shape proof against an inline fixture: it says the scanner
 * answers correctly on the constructs somebody thought of. This one says nothing about any
 * construct. It feeds the scanner the whole tree — every `.kt` and `.kts` under the three modules
 * plus the build files themselves — and requires two structural invariants of the answer, so a
 * shape nobody thought of is caught by the property it breaks instead of by a fixture that does
 * not carry it.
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
 * The stricter sibling — that the scan ends in `CODE` and not merely outside a comment — still
 * does not hold on this tree and is deliberately not asserted here. A `${…}` inside a string is
 * now parsed back into code ([AppSourceTree.stripComments]'s `TemplateFrame`), which closed one of
 * the 23 files that used to end the scan outside `CODE` this way. The other 22 end it there for
 * two different reasons, neither of them a template, named here rather than repaired: a
 * backtick-quoted identifier holding an apostrophe (`CommentFilterTest.kt`'s own name for its
 * `` `a block comment's body…` `` test) is read by `CODE` as opening a character literal, since
 * this scanner has no notion of a backtick-quoted identifier at all; and a raw string whose
 * content ends in more than three consecutive quote characters (`AppStringsCoverageTest.kt:38`,
 * `` Regex("""\bname="([^"]+)"""") ``) closes on the first three quotes of that run rather than
 * the last three, which is where real Kotlin closes it. Ending inside a string is the loud
 * direction: prose is then searched as code, which shows up as a guard naming a line it should
 * not — quieter than invariant two, whose marker survives a string verbatim and so does not catch
 * this direction at all.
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
    }
}
