package me.strlnkv.mafia.app

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.DocAddresses.Kind

/**
 * `DocAddressTest` proves a cited line *exists*. This proves it is the line the document says it
 * is — that when the sentence carrying a `path:line` also names an entity in backticks, that
 * entity is actually on the cited line, within one.
 *
 * **The window is a sentence**, not a paragraph and not a list item: measured against a block
 * (a whole bullet, a table row), the wider window pardoned three real lies — `DataModule.kt:45`,
 * cited twice for a comment that in fact sits two lines below, went green inside its bullet's
 * block because *some* line of the block happened to hold the named entity. A sentence is the
 * span this document's own prose actually keeps one claim inside; a colon, a semicolon or an
 * em dash joins clauses of one sentence in this style on purpose and is not a boundary here —
 * only `.`, `!`, `?` (followed by space or the sentence just ending) and a blank line are.
 *
 * **The tolerance is ±1, not ±0 and not ±2.** At ±0, `ARCHITECTURE.md:341`'s own sentence
 * names two entities at its top level — `ArchiveActivity` and `MainActivity` — so the address
 * `MafiaApp.kt:425` is checked against both under the multi-entity rule below, and neither
 * name sits on line 425 itself: it opens the `rememberLauncherForActivityResult` call, and
 * `ArchiveActivity` (inside `ArchiveActivity.EXTRA_RESUME_GAME`) is one line lower, on 426 —
 * a real citation, wrongly failed at ±0. At ±2, a stale `DataModule.kt:45` (blank) would have
 * read green by accident, next to the two lines that actually carry the comment. ±1 is the
 * point with no false red and no pardoned lie this tree could be measured to have.
 *
 * **A scope naming more than one entity is checked too, against all of them at once, not
 * skipped.** Requiring one specific entity to pair with one specific address invents a
 * pairing nobody wrote when a scope names several — the layer-cost table's `Game`/`nightRaw`/
 * `claimRaw` beside three addresses is exactly such a sentence. What every one of those
 * addresses' own sentences actually claims, though, is weaker and checkable without a guess:
 * *the cited line carries at least one entity of the scope*. An address failing that — none of
 * the scope's names anywhere near it — is a citation into the wrong place regardless of which
 * name it was "supposed" to be about, so the check holds without inventing which one.
 *
 * **A dash range is checked the same way, against every line it spans.** `N-M` names a block
 * rather than one line, so tolerance is not added past its own ends — the claim is "the entity
 * is somewhere in these lines", and widening the window would check lines the citation never
 * named. `DocAddressTest` already proves the range itself exists; this test asks whether the
 * entity beside it is actually inside it.
 *
 * **An entity, not any word.** Unrestricted identifier extraction turns `app/build.gradle.kts`
 * into the bare word `build` and calls that a match at distance one to `app/build.gradle.kts:172`
 * — a false positive holding no information, since `build` occurs nearly everywhere. Only three
 * shapes of backtick span count as an entity: a bare identifier standing alone in its own
 * backtick span (`BackHandler`, `fallbackToDestructiveMigration`); `Type.member` where `Type` is
 * a class, object or interface this tree actually declares (`kotlin.jvm.*` is nobody's business
 * of this test's); and the leading identifier of an assignment or a call —
 * `` `val appVersion = "0.2.0"` ``, `` `EXTRA_RESUME_GAME = "…"` ``, `` `implementation(project(":data"))` ``.
 * A call with empty parens (`` `finish()` ``) is not this shape: every instance this tree cites
 * as an entity carries an actual argument, and admitting the empty form pulled `finish` in as an
 * entity nobody meant to check.
 *
 * **A parenthetical aside is checked against its own parenthetical, not the whole sentence.**
 * `"Inside `MainActivity` handlers exist for the board and for in-game sheets (`MafiaApp.kt:583,598`,
 * `VoteScreen.kt:1085,1329`, `FoulSheet.kt:59`)."` names `MainActivity` before the parenthesis and
 * three addresses inside it, and `MainActivity` occurs at none of those six lines — because
 * `MainActivity` is not what is being proven there, the three files are given as a citation list
 * *for* the claim, not a claim *about* each of the three individually. Splitting the sentence at
 * `(` and `)` and pairing an address only with an entity that shares its own bracket — or, for
 * an address that stands inline with no bracket at all, with an entity in that same inline flow
 * — is what tells a footnote apart from an entity that actually names the line. The same reading
 * is why `` `app/build.gradle.kts:106` `` alone in its own parenthesis, with `` `signingConfig` ``
 * standing before it and not inside it, is left unchecked by this test rather than paired across
 * the bracket: an unchecked address is a boundary honestly left alone, not a wrong answer.
 *
 * **An entity equal to the base name of the very file it would be checked against does not
 * count** — `` `ArchiveActivity` `` beside `` `ArchiveActivity.kt:113` `` only ever lands on the
 * one line the class itself is declared on, which is a fact about every address into that file
 * and not about this one.
 *
 * **What this test does not hold, and says so rather than papering over it:** three of the
 * addresses this tree's `CLAUDE.md`/`ARCHITECTURE.md` cite for the packaging task
 * (`app/build.gradle.kts:220`, `:226`, `:229-230`) sit in a sentence naming no backticked entity
 * at all — `builds/`, `` `consigliere-<version>-<build>-<variant>.apk` `` and `` `assemble*` ``
 * are paths and a glob, not an entity any of the three shapes above admits. Their correctness is
 * `DocAddressTest`'s to prove (the lines exist) and a reader's to have checked by hand; this test
 * is silent about them by construction, not by oversight.
 *
 * Shares [DocAddresses] with `DocAddressTest`: the document list, the backtick and fence
 * parsing, the `Kind` classification, path resolution and the `N`/`N-M`/`N,M` line-spec reader.
 * This test rewrites none of `DocAddressTest`'s existence checks — a dead address is still that
 * test's finding, not this one's.
 */
class DocLineTest {

    @Test
    fun `the test is actually looking at the documents`() {
        val missing = DocAddresses.documents.filter { it.second.isEmpty() }.map { it.first }
        assertTrue(
            missing.isEmpty(),
            "missing or empty: ${missing.joinToString(", ")} — the test is looking at nothing",
        )
        assertTrue(
            DocAddresses.addresses.count {
                it.kind == Kind.FILE_LINE || it.kind == Kind.BASE_LINE || it.kind == Kind.CONTINUATION
            } >= 60,
            "found ${DocAddresses.addresses.size} supervised addresses",
        )
        assertTrue(
            // 8 single-entity + 12 multi-entity + 2 dash-range, measured on this tree with no
            // exception list needed for any of the three — the floor this guard should reach,
            // not the 8 the first cut of it happened to.
            underContentCheck.size >= 22,
            "found ${underContentCheck.size} addresses paired with a checkable entity",
        )
    }

    @Test
    fun `an entity named beside a cited line is on that line, within one`() {
        val findings = mismatches()
        assertEquals(
            emptyList(),
            findings,
            "an address and the entity its own sentence names disagree about the line:\n" +
                findings.joinToString("\n"),
        )
    }

    /** One address, paired with the entity its scope names, and the distance found. */
    private data class Finding(val doc: String, val line: Int, val addr: String, val entity: String, val why: String) {
        override fun toString(): String = "$doc:$line `$addr` / `$entity` — $why"
    }

    /** One `path:line` (or `path:N,M`/`path:N-M`) address, as read out of one scope of one sentence. */
    private data class AddrRef(val path: String, val spec: String, val raw: String)

    private val TOLERANCE = 1

    private fun mismatches(): List<Finding> {
        val out = mutableListOf<Finding>()
        for (doc in DocAddresses.DOCS) {
            for ((lineRange, sentence) in sentencesOf(doc)) {
                val (byScope, entitiesByScope) = scopedAddressesAndEntities(sentence)
                for ((scope, addrs) in byScope) {
                    val entities = entitiesByScope[scope]?.distinct().orEmpty()
                    if (entities.isEmpty()) continue
                    for (addr in addrs) {
                        val candidates = checkableEntities(entities, addr) ?: continue
                        if (!specSatisfied(candidates, addr.path, addr.spec)) {
                            out += Finding(
                                doc, lineRange.first, "${addr.path}:${addr.spec}",
                                candidates.joinToString("/"),
                                "none of ${candidates.joinToString("/") { "`$it`" }} within ±$TOLERANCE of ${addr.spec} in ${addr.path}",
                            )
                        }
                    }
                }
            }
        }
        return out
    }

    /**
     * The entities a scope's addresses are checked against — `null` when the scope names no
     * entity at all (an honest boundary: `` `builds/` ``, `` `consigliere-<version>-…` ``,
     * `` `assemble*` `` beside `app/build.gradle.kts:220`/`:226`/`:229-230` name none), or when
     * the only entity the scope names beside [addr] is the base name of the very file [addr]
     * points into — that is a fact about every address into that file, not about this one.
     *
     * A scope naming more than one entity is not skipped: rather than inventing which of several
     * names one particular address is "about", every address in the scope is checked against all
     * of them at once — the layer-cost table's `` `Game` ``/`` `nightRaw` ``/`` `claimRaw` ``
     * beside three addresses is exactly such a sentence, and each of those three addresses does
     * carry at least one of the three names nearby, which is the weaker, honest claim their
     * shared sentence actually makes.
     */
    private fun checkableEntities(entities: List<String>, addr: AddrRef): List<String>? {
        val candidates = entities.filterNot { it == File(addr.path).nameWithoutExtension }
        return candidates.ifEmpty { null }
    }

    /** [mismatches] with no distinction of *which* entity failed — the population `DocLineTest`
     * actually holds an opinion about, for the canary. */
    private val underContentCheck: List<Pair<String, AddrRef>> by lazy {
        val out = mutableListOf<Pair<String, AddrRef>>()
        for (doc in DocAddresses.DOCS) {
            for ((_, sentence) in sentencesOf(doc)) {
                val (byScope, entitiesByScope) = scopedAddressesAndEntities(sentence)
                for ((scope, addrs) in byScope) {
                    val entities = entitiesByScope[scope]?.distinct().orEmpty()
                    if (entities.isEmpty()) continue
                    for (addr in addrs) {
                        if (checkableEntities(entities, addr) != null) out += doc to addr
                    }
                }
            }
        }
        out
    }

    /**
     * Every comma-joined part of [spec] must be satisfied on its own — a comma names several
     * independent citations sharing one sentence (`MafiaApp.kt:583,598`), each of which the
     * entity must be found beside. A dash-joined part inside it names a block instead: the
     * entity must occur somewhere within the block's own lines, with no tolerance added past
     * either end, since widening the window there would check lines the citation never named.
     */
    private fun specSatisfied(entities: List<String>, path: String, spec: String): Boolean =
        spec.split(",").all { part ->
            if ('-' in part) {
                val (a, b) = part.split("-").map { it.trim().toInt() }
                (a..b).any { line -> entities.any { entityOnLine(it, path, line, tolerance = 0) } }
            } else {
                val line = part.trim().toInt()
                entities.any { entityOnLine(it, path, line, tolerance = TOLERANCE) }
            }
        }

    private fun entityOnLine(entity: String, path: String, line: Int, tolerance: Int): Boolean {
        val file = AppSourceTree.file(path)
        if (!file.isFile) return false // DocAddressTest already names a dead path; not this test's finding
        val lines = file.readLines()
        val word = Regex("""\b${Regex.escape(entity)}\b""")
        for (l in (line - tolerance)..(line + tolerance)) {
            val idx = l - 1
            if (idx in lines.indices && word.containsMatchIn(lines[idx])) return true
        }
        return false
    }

    /**
     * [doc], as sentences with the line range each one covers. A fenced block is blanked (kept
     * as empty lines, so line numbers do not shift) rather than dropped — `MOTION_SPEC.md` lists
     * files inside one precisely because they were deleted, and no sentence should be built by
     * reading across that boundary.
     *
     * A markdown table row is blanked out of the flowing prose the same way, and returned
     * separately as a sentence of its own, one row at a time: a table row holds no closing
     * period, cells are joined by `|` rather than by grammar, and the layer-cost table
     * (`ARCHITECTURE.md`) reading two of its rows as one sentence let an entity from one row
     * (`checkStep`) validate an address cited in its neighbour (`FacadeFuzzTest.kt:61`) — a row
     * is the unit this table's own author wrote a claim inside, exactly as a sentence is for
     * prose.
     */
    private fun sentencesOf(doc: String): List<Pair<IntRange, String>> {
        val lines = DocAddresses.documents.first { it.first == doc }.second
        val lineStart = IntArray(lines.size + 1)
        val text = StringBuilder()
        var fenced = false
        val tableRow = BooleanArray(lines.size)
        for ((i, line) in lines.withIndex()) {
            lineStart[i] = text.length
            val fenceMarker = line.startsWith("```")
            if (fenceMarker) fenced = !fenced
            tableRow[i] = !fenced && !fenceMarker && line.trim().startsWith("|")
            // The fence marker line itself is never content, on either side of the toggle: a
            // closing ``` has already flipped `fenced` back to false by the time this runs, and
            // its three literal backtick characters would otherwise unbalance every inline span
            // parity for the rest of the document.
            if (!fenced && !fenceMarker && !tableRow[i]) text.append(line)
            text.append('\n')
        }
        lineStart[lines.size] = text.length
        fun lineOf(offset: Int): Int {
            var lo = 0
            var hi = lines.size - 1
            while (lo < hi) {
                val mid = (lo + hi + 1) / 2
                if (lineStart[mid] <= offset) lo = mid else hi = mid - 1
            }
            return lo + 1
        }

        // Backtick spans never end a sentence on a period they hold (`Engine.SCHEMA_VERSION`).
        val full = text.toString()
        val masked = buildString {
            var inSpan = false
            for (c in full) when {
                c == '`' -> { inSpan = !inSpan; append(c) }
                inSpan && (c == '.' || c == '!' || c == '?') -> append(' ')
                else -> append(c)
            }
        }
        val out = mutableListOf<Pair<IntRange, String>>()
        var start = 0
        var i = 0
        while (i < masked.length) {
            val c = masked[i]
            val sentenceEnd = (c == '.' || c == '!' || c == '?') &&
                (i + 1 >= masked.length || masked[i + 1].isWhitespace())
            val paragraphBreak = c == '\n' && masked.getOrNull(i + 1) == '\n'
            if (sentenceEnd) {
                out += lineOf(start)..lineOf(i) to full.substring(start, i + 1)
                start = i + 1
            } else if (paragraphBreak) {
                if (start < i) out += lineOf(start)..lineOf(i - 1) to full.substring(start, i)
                start = i + 1
            }
            i++
        }
        if (start < full.length) out += lineOf(start)..lineOf(full.length - 1) to full.substring(start)
        for ((i, line) in lines.withIndex()) {
            if (tableRow[i]) out += (i + 1)..(i + 1) to line
        }
        return out.filter { it.second.isNotBlank() }
    }

    /**
     * [sentence] split at `(`/`)` — a bracket entered outside every backtick span opens a new
     * scope, one deeper than the one it opened in, and every backtick span inside it belongs to
     * that scope rather than the sentence's own top-level (scope `0`). A `(` written *inside* a
     * backtick span (`` `implementation(project(":data"))` ``) is inert: spans are read whole,
     * never scanned character by character for brackets of their own.
     */
    private fun scopedSpans(sentence: String): List<Pair<Int, String>> {
        val out = mutableListOf<Pair<Int, String>>()
        val scopeStack = ArrayDeque<Int>().apply { addLast(0) }
        var nextScope = 1
        var i = 0
        while (i < sentence.length) {
            when (sentence[i]) {
                '`' -> {
                    val end = sentence.indexOf('`', i + 1)
                    if (end == -1) { i++; continue }
                    out += scopeStack.last() to sentence.substring(i + 1, end)
                    i = end + 1
                }
                '(' -> { scopeStack.addLast(nextScope); nextScope++; i++ }
                ')' -> { if (scopeStack.size > 1) scopeStack.removeLast(); i++ }
                else -> i++
            }
        }
        return out
    }

    /**
     * [scopedSpans], classified into the addresses and the entities each scope names.
     *
     * A dash range (`25-34`) is kept as an address here, not dropped: [specSatisfied] checks it
     * against its own block of lines rather than against one line, so a range is a citation this
     * test can be wrong about too, not a silent boundary.
     */
    private fun scopedAddressesAndEntities(
        sentence: String,
    ): Pair<Map<Int, List<AddrRef>>, Map<Int, List<String>>> {
        val addrs = mutableMapOf<Int, MutableList<AddrRef>>()
        val entities = mutableMapOf<Int, MutableList<String>>()
        var lastPath: String? = null
        fun addAddr(scope: Int, path: String, spec: String, span: String) {
            addrs.getOrPut(scope) { mutableListOf() } += AddrRef(path, spec, span)
        }
        for ((scope, span) in scopedSpans(sentence)) {
            val kind = DocAddresses.kindOf(span)
            when {
                kind == Kind.FILE_LINE -> {
                    val path = span.substringBeforeLast(":")
                    lastPath = path
                    addAddr(scope, path, span.substringAfterLast(":"), span)
                }
                kind == Kind.BASE_LINE -> {
                    addAddr(scope, span.substringBeforeLast(":"), span.substringAfterLast(":"), span)
                }
                kind == null && DocAddresses.CONTINUATION.matches(span) -> {
                    lastPath?.let { path -> addAddr(scope, path, span.removePrefix(":"), span) }
                }
                kind == Kind.MEMBER -> {
                    val (type, member) = span.removeSuffix("()").split(".", limit = 2)
                    if (type in declaredTypes) entities.getOrPut(scope) { mutableListOf() } += member
                }
                kind == null -> {
                    entityOf(span)?.let { entities.getOrPut(scope) { mutableListOf() } += it }
                }
                else -> {} // FILE, DIR, MODULE, ENGINE_TASK — resolved elsewhere, not an entity here
            }
        }
        return addrs to entities
    }

    private fun entityOf(span: String): String? {
        BARE_IDENTIFIER.matchEntire(span)?.let { return span }
        ASSIGNMENT_FORM.matchEntire(span)?.let { return it.groupValues[1] }
        CALL_FORM.matchEntire(span)?.let { return it.groupValues[1] }
        return null
    }

    /** Every `class`/`object`/`interface` this tree declares — [Kind.MEMBER]'s `Type` must be
     * one of these, exactly as `DocAddressTest`'s own member check requires. */
    private val declaredTypes: Set<String> by lazy {
        AppSourceTree.projectFiles().filter { it.extension == "kt" }
            .flatMap { DECL.findAll(uncommented(it.readText())).map { m -> m.groupValues[1] } }
            .toSet()
    }

    private fun uncommented(text: String): String =
        text.replace(BLOCK_COMMENT, " ").replace(LINE_COMMENT, "")

    private companion object {
        val BARE_IDENTIFIER = Regex("""^[A-Za-z_]\w*$""")
        val ASSIGNMENT_FORM = Regex("""^(?:val\s+|var\s+)?([A-Za-z_]\w*)\s*=\s*\S.*$""")
        val CALL_FORM = Regex("""^([A-Za-z_]\w*)\(.+\)$""")
        val DECL = Regex("""\b(?:class|object|interface)\s+([A-Z]\w*)""")
        val BLOCK_COMMENT = Regex("""/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL)
        val LINE_COMMENT = Regex("""//[^\n]*""")
    }
}
