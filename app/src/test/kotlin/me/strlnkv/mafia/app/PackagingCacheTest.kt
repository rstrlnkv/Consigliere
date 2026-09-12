package me.strlnkv.mafia.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The body of every task `app/build.gradle.kts` registers reads only values declared inside the
 * block that registers it, never a declaration of the build script itself.
 *
 * **The failure this is the memory of.** `rename { "consigliere-$appVersion-$buildNumber-..." }`
 * read two script-level `val`s from inside a closure the `Copy` task keeps. To reach them the
 * generated closure class held a reference to the whole build script, and the configuration cache
 * — on for the whole build, `gradle.properties` — refuses to store one: every `assembleDebug` and
 * every `assembleRelease` ended in "cannot serialize Gradle script object references as these are
 * not supported with the configuration cache", naming `:app:collectDebugApk`. No APK could be
 * produced at all while that line stood.
 *
 * **Why a check and not a reading.** The defect passed the gate. `./gradlew test lint`, the pair
 * this project runs before a commit, was BUILD SUCCESSFUL with that line in place, and it will be
 * again: the copy tasks are registered lazily and are realised only by a task graph that contains
 * an `assemble*`, which `test lint` has not. Nothing the suite ran could see a tree whose APK
 * could not be built. Measured both ways on the repaired tree: with the closure restored to its
 * broken shape `./gradlew :app:assembleDebug` exits 1 on that message while `./gradlew test lint`
 * exits 0.
 *
 * **What is compared.** The declarations of the build script — every `val` at column zero, read
 * off the file rather than listed here, so one added tomorrow is covered without an edit — against
 * the text of every registered task's body, delimited by brace balance from the registering call.
 * A name is matched at word boundaries: `buildNumber` is not found inside `buildNumberExec`, and a
 * substring of a longer identifier is not a read of the shorter one.
 *
 * **What it does not do.** It cannot tell a closure the task keeps from a line the registration
 * runs once at configuration time, and it does not try: the whole body is held to the stricter
 * rule, which costs a hoisted local and is the discipline the repair already applied. It reads
 * one file, so a script object captured from any other build file is outside it. Neither limit is
 * a reason to read nothing: the block it guards is the one that failed.
 *
 * Comment lines are dropped before anything is searched or balanced. That is not tidiness — the
 * neighbouring `PackagingAddressTest` searches the same file with the comments left in, and a
 * comment that quoted the construct it documented reddened it over a build file that was correct.
 *
 * The build file is a declared Gradle input of this task (`app/build.gradle.kts`, the
 * `standingDocuments` property), so an edit to it re-runs this check instead of leaving it
 * UP-TO-DATE and green over a line it never read.
 */
class PackagingCacheTest {

    private data class Line(val number: Int, val text: String)

    @Test
    fun `the reader finds a registered task with a body in the build file`() {
        val code = codeLines()
        assertTrue(
            code.size > MIN_CODE_LINES,
            "$BUILD_FILE yielded only ${code.size} lines of code under " +
                "${AppSourceTree.repoRoot().absolutePath} — reading almost nothing",
        )
        assertTrue(
            scriptDeclarations(code).isNotEmpty(),
            "no `val` at column zero was found in $BUILD_FILE — the search below would compare " +
                "every task body against an empty set of names and pass on anything",
        )
        val registrations = registrations(code)
        assertTrue(
            registrations.isNotEmpty(),
            "no `tasks.register<...>` was found in $BUILD_FILE by $REGISTER — the search below " +
                "would read no body at all and pass on anything",
        )
        for (at in registrations) {
            assertTrue(
                bodyOf(code, at).isNotEmpty(),
                "the task registered at ${BUILD_FILE}:${code[at].number} has no body the brace " +
                    "balance could close — the reader is misreading the block, not finding it empty",
            )
        }
    }

    @Test
    fun `no registered task's body reads a declaration of the build script`() {
        val code = codeLines()
        val declarations = scriptDeclarations(code)
        val captured = mutableListOf<String>()
        for (at in registrations(code)) {
            val registeredAt = code[at].number
            for (line in bodyOf(code, at)) {
                for (name in declarations) {
                    if (Regex("""\b${Regex.escape(name)}\b""").containsMatchIn(line.text)) {
                        captured += "$BUILD_FILE:${line.number} reads `$name`, declared at " +
                            "column zero, inside the task registered at line $registeredAt"
                    }
                }
            }
        }
        assertEquals(
            emptyList(), captured,
            "A task body in $BUILD_FILE reads a declaration of the build script itself. A closure " +
                "the task keeps reaches such a value through a reference to the whole script, which " +
                "the configuration cache cannot store: `assembleDebug` and `assembleRelease` then " +
                "fail with \"cannot serialize Gradle script object references\" and no APK can be " +
                "built, while `./gradlew test lint` stays green and says nothing. Compute the value " +
                "into a local before `tasks.register` and let the body read the local.",
        )
    }

    /** Every line of the build file that is not a comment, each with the number it stands on.
     * Comments are dropped before the balance below counts a brace, so a brace inside prose
     * cannot open or close a body. */
    private fun codeLines(): List<Line> =
        AppSourceTree.file(BUILD_FILE)
            .also { assertTrue(it.isFile, "no $BUILD_FILE under ${AppSourceTree.repoRoot().absolutePath} — reading nothing") }
            .readLines()
            .mapIndexed { i, text -> Line(i + 1, text) }
            .filterNot { COMMENT.containsMatchIn(it.text) }

    /** The build script's own declarations: a `val` at column zero belongs to the script, while
     * one indented belongs to a block. Read off the file, never listed, so a declaration added
     * tomorrow is guarded without this file being edited. */
    private fun scriptDeclarations(code: List<Line>): List<String> =
        code.mapNotNull { DECLARATION.find(it.text)?.groupValues?.get(1) }

    private fun registrations(code: List<Line>): List<Int> =
        code.indices.filter { REGISTER.containsMatchIn(code[it].text) }

    /**
     * The body of the task registered on line [at] — from the line after the registering call to
     * the line whose closing brace brings the balance back to zero, that closing line excluded.
     * A string template's own braces are balanced, so a template neither opens nor closes a body.
     * An empty list means the braces never balanced, which the canary above reports.
     */
    private fun bodyOf(code: List<Line>, at: Int): List<Line> {
        var depth = 0
        val body = mutableListOf<Line>()
        for (i in at until code.size) {
            if (i > at) body += code[i]
            code[i].text.forEach { c ->
                if (c == '{') depth++ else if (c == '}') depth--
            }
            if (depth == 0) return if (i > at) body.dropLast(1) else emptyList()
        }
        return emptyList()
    }

    private companion object {
        const val BUILD_FILE = "app/build.gradle.kts"

        /** Anchored on the call with its type argument, not on the bare words: the file's own
         * prose names `tasks.register` without one, and a check that matched prose would read a
         * comment's braces for a task body. */
        val REGISTER = Regex("""tasks\.register<""")

        /** A `val` at column zero — the indentation is the scope. */
        val DECLARATION = Regex("""^val (\w+)""")

        /** A whole-line comment in either dialect, including a KDoc's continuation and its close. */
        val COMMENT = Regex("""^\s*(//|/\*|\*)""")

        /** A floor on what was read, so a truncated or unreadable build file fails here rather
         * than letting the searches find nothing and say nothing. */
        const val MIN_CODE_LINES = 100
    }
}
