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
 * **The tolerance is ±1, not ±0 and not ±2.** At ±0, the sentence of
 * `ARCHITECTURE.md § Reference screens are separate activities, game screens are states of one`, which says the main activity resumes a game and the
 * archive does not, names two entities at its top level — `ArchiveActivity` and `MainActivity` — so the address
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
 * into the bare word `build` and calls that a match at distance one to any address into `app/build.gradle.kts`
 * — a false positive holding no information, since `build` occurs nearly everywhere. Only three
 * shapes of backtick span count as an entity: a bare identifier standing alone in its own
 * backtick span (`BackHandler`, `fallbackToDestructiveMigration`); `Type.member` where `Type` is
 * a class, object or interface this tree actually declares (`kotlin.jvm.*` is nobody's business
 * of this test's); and an assignment or a call, `` `val appVersion = "0.2.0"` ``,
 * `` `EXTRA_RESUME_GAME = "…"` ``, `` `implementation(project(":data"))` ``. An assignment is
 * still checked by its leading identifier — the name is the fact a citation beside it is making —
 * but a call is checked *whole*: `implementation` and `api` each sit on eight-plus consecutive
 * lines of the files that call them, so a call's callee name alone is not the citation's claim
 * and does not discriminate one call from its neighbours; the argument is. [entityOnLine] matches
 * a call's full text as a literal string rather than a `\b`-bounded word for exactly this reason —
 * the callee is a word but the whole call, parentheses and all, is not one. Matched through
 * [callOnLine], that literal text is compared once whitespace and a lawful trailing comma before
 * a closing bracket are normalised away, and across a small window of lines rather than one —
 * `implementation(project(":data"))` wrapped one argument per line, with or without the trailing
 * comma the language allows there, is the same citation as the one-line form and stays checkable
 * rather than reading as moved. A call with empty parens (`` `finish()` ``) is not this shape:
 * every instance this tree cites as an entity carries an actual argument, and admitting the empty
 * form pulled `finish` in as an entity nobody meant to check.
 *
 * **A parenthetical aside is checked against its own parenthetical, not the whole sentence.**
 * `"Inside `MainActivity` handlers exist for the board and for in-game sheets (`MafiaApp.kt`, `VoteScreen.kt`,
 * `FoulSheet.kt`, each with its lines and a full path in the document)"` names `MainActivity` before the parenthesis
 * and three addresses inside it, and `MainActivity` occurs at none of those lines — because
 * `MainActivity` is not what is being proven there, the three files are given as a citation list
 * *for* the claim, not a claim *about* each of the three individually. Splitting the sentence at
 * `(` and `)` and pairing an address only with an entity that shares its own bracket — or, for
 * an address that stands inline with no bracket at all, with an entity in that same inline flow
 * — is what tells a footnote apart from an entity that actually names the line. The same reading
 * is why an address alone in its own parenthesis, with an entity such as `` `signingConfig` `` standing
 * before the parenthesis and not inside it, is left unchecked by this test rather than paired across
 * the bracket: an unchecked address is a boundary honestly left alone, not a wrong answer.
 *
 * **An entity equal to the base name of the very file it would be checked against does not
 * count** — `` `ArchiveActivity` `` beside `` `ArchiveActivity.kt:113` `` only ever lands on the
 * one line the class itself is declared on, which is a fact about every address into that file
 * and not about this one.
 *
 * **What this test does not hold, and says so rather than papering over it:** the three
 * addresses into `app/build.gradle.kts` cited for the packaging task
 * (`ARCHITECTURE.md § Where a built APK lands`) sit in a sentence naming no backticked entity at all — `builds/`,
 * `` `consigliere-<version>-<build>-<variant>.apk` `` and `` `assemble*` `` are paths and a glob,
 * not an entity any of the three shapes above admits. That they exist is `DocAddressTest`'s to
 * prove, and that they name the copy task's own lines is `PackagingAddressTest`'s; this test is
 * silent about them by construction, not by oversight.
 *
 * Shares [DocAddresses] with `DocAddressTest`: the document list ([StandingDocuments.all]),
 * the backtick and fence parsing, the `Kind` classification, path resolution and the `N`/`N-M`/`N,M` line-spec reader.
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
        val withLine = DocAddresses.addresses.count {
            it.kind == Kind.FILE_LINE || it.kind == Kind.BASE_LINE || it.kind == Kind.CONTINUATION
        }
        assertTrue(
            // The floor stood at 60 under a population in the seventies until `CLAUDE.md` gave
            // its stories to the pages that own them and the checking section moved to a page
            // with its trail of history addresses cut; the population then read 57 in this
            // message, and the floor keeps roughly the old proportion under it rather than
            // sitting at the count.
            withLine >= 45,
            // Printing `DocAddresses.addresses.size` here once named a different, larger
            // population — every `FILE`/`DIR`/`MODULE`/`ENGINE_TASK`/`MEMBER` address too — while
            // the assertion above it counts only the three kinds that carry a line number.
            // `withLine` is exactly what the assertion tests, so it is exactly what the message
            // prints.
            "found $withLine addresses with a line number",
        )
        assertTrue(
            // Measured once as eight single-entity, twelve multi-entity and three dash-range
            // addresses, with no exception list needed for any of the three; the population has
            // fallen since, as `CLAUDE.md` stopped carrying its own copies of cited lines and the
            // pages were cut, and the message below prints the count it reads on every run. One
            // dash-range address no longer counts here: the one `Architecture/TheInterface.md`
            // gives to the `Screen` declarations of `AppState.kt`. Not because an entity was
            // excluded by [isTooCommonToDiscriminate] — that address stands in a parenthesis of its
            // own and the sentence's entities (`Screen`, `MainActivity`, `SCREEN_NAMES`) stand
            // outside it, so the address's scope holds no entity at all and the pairing is dropped
            // before any entity is weighed (see the class doc on `signingConfig`). Printing the
            // paired addresses shows that range is not among them.
            // The floor is set under the population, on purpose, rather than at it: a floor equal
            // to the population reddens on any lawful edit that removes a single citation, which
            // is not what this guard is for. The margin is this population's own small size
            // speaking, not a fraction of a larger one: losing a handful of these checkable
            // citations is already a large share of what this guard covers, which is a
            // regression it should still catch rather than tolerate.
            underContentCheck.size >= 16,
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
        for (doc in StandingDocuments.all()) {
            for ((lineRange, sentence) in sentencesOf(doc)) {
                val (byScope, entitiesByScope) = scopedAddressesAndEntities(sentence)
                for ((scope, addrs) in byScope) {
                    val entities = entitiesByScope[scope]?.distinct().orEmpty()
                    if (entities.isEmpty()) continue
                    for (addr in addrs) {
                        // An address that does not resolve to a file at all is a dead address —
                        // DocAddressTest's finding, not this one's — and must not read as "the
                        // entity is not on the cited line" (that is what an unresolved lookup
                        // used to be mistaken for: false, meaning "not found", meaning red).
                        val file = DocAddresses.resolve(addr.path) ?: continue
                        val candidates = checkableEntities(entities, addr, file) ?: continue
                        if (!specSatisfied(candidates, file, addr.spec)) {
                            out += Finding(
                                doc, lineRange.first, "${addr.path}:${addr.spec}",
                                candidates.joinToString("/"),
                                "none of ${candidates.joinToString("/") { "`$it`" }} found in ${addr.path} at " +
                                    describeSpec(addr.spec),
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
     * `` `assemble*` `` beside the packaging task's addresses into `app/build.gradle.kts` name
     * none), or when
     * the only entity the scope names beside [addr] is the base name of the very file [addr]
     * points into — that is a fact about every address into that file, not about this one — or
     * when it is [isTooCommonToDiscriminate] in the very file [addr] points into.
     *
     * A scope naming more than one entity is not skipped: rather than inventing which of several
     * names one particular address is "about", every address in the scope is checked against all
     * of them at once — the layer-cost table's `` `Game` ``/`` `nightRaw` ``/`` `claimRaw` ``
     * beside three addresses is exactly such a sentence, and each of those three addresses does
     * carry at least one of the three names nearby, which is the weaker, honest claim their
     * shared sentence actually makes.
     */
    private fun checkableEntities(entities: List<String>, addr: AddrRef, file: File): List<String>? {
        val candidates = entities
            .filterNot { it == file.nameWithoutExtension }
            .filterNot { isTooCommonToDiscriminate(it, file) }
        return candidates.ifEmpty { null }
    }

    /**
     * An entity that stands on this many lines of the very file its own citation points into
     * cannot place that citation anywhere in particular. Measured against this tree, `Screen`
     * stands on a large share of the lines of `AppState.kt`, while the widest entity this test
     * otherwise holds an opinion about (`LocalIndication`, `SCREEN_NAMES`) stands on a handful of
     * lines of its own file; [TOO_COMMON_LINES] sits with headroom on both sides of that gap.
     * Excluded here rather than counted as coverage: a dash range this wide is satisfied by such
     * an entity on nearly any block of that width in the file, proved once by moving a citation
     * to a block holding `exitsOnBack` and `go` — navigation, not the screen declarations — and
     * finding it still green. In today's documents `Screen` is never put to this question (its
     * sentence gives the `AppState.kt` ranges a scope without entities); what the function
     * excludes today are words that stand on many lines of the file cited, `import` beside
     * `SettingsActivity.kt` and `GradleException` beside `app/build.gradle.kts`, the second
     * beside entities that remain.
     */
    private fun isTooCommonToDiscriminate(entity: String, file: File): Boolean {
        val word = entityRegex(entity)
        return file.readLines().count { word.containsMatchIn(it) } >= TOO_COMMON_LINES
    }

    /** [mismatches] with no distinction of *which* entity failed — the population `DocLineTest`
     * actually holds an opinion about, for the canary. */
    private val underContentCheck: List<Pair<String, AddrRef>> by lazy {
        val out = mutableListOf<Pair<String, AddrRef>>()
        for (doc in StandingDocuments.all()) {
            for ((_, sentence) in sentencesOf(doc)) {
                val (byScope, entitiesByScope) = scopedAddressesAndEntities(sentence)
                for ((scope, addrs) in byScope) {
                    val entities = entitiesByScope[scope]?.distinct().orEmpty()
                    if (entities.isEmpty()) continue
                    for (addr in addrs) {
                        val file = DocAddresses.resolve(addr.path) ?: continue
                        if (checkableEntities(entities, addr, file) != null) out += doc to addr
                    }
                }
            }
        }
        out
    }

    /**
     * Every comma-joined part of [spec] must be satisfied on its own — a comma names several
     * independent citations sharing one sentence (the pair of lines of `MafiaApp.kt` that
     * `Architecture/TheInterface.md` cites, say), each of which the
     * entity must be found beside. A dash-joined part inside it names a block instead: the
     * entity must occur somewhere within the block's own lines, with no tolerance added past
     * either end, since widening the window there would check lines the citation never named.
     */
    private fun specSatisfied(entities: List<String>, file: File, spec: String): Boolean =
        spec.split(",").all { part ->
            if ('-' in part) {
                val (a, b) = part.split("-").map { it.trim().toInt() }
                (a..b).any { line -> entities.any { entityOnLine(it, file, line, tolerance = 0) } }
            } else {
                val line = part.trim().toInt()
                entities.any { entityOnLine(it, file, line, tolerance = TOLERANCE) }
            }
        }

    /** The failure message's own account of what [spec] was actually checked against — a dash
     * part is a block searched whole, at zero tolerance, and saying "±$TOLERANCE" of it would
     * describe a check this test does not run; a comma part is one line, checked at ±[TOLERANCE]
     * exactly as the message used to claim for every part alike. */
    private fun describeSpec(spec: String): String = spec.split(",").joinToString(", ") { part ->
        if ('-' in part) "block $part of $spec (no tolerance — a range is checked whole)" else "line $part (±$TOLERANCE)"
    }

    /** `\b` is only meaningful beside a word character — wrapping it around a call-form entity's
     * closing `)` asks for a transition that never happens, and the whole match would then never
     * fire, at either end. Each side of the anchor is judged on its own end of [entity]: a bare
     * identifier or a member name keeps `\b` on both sides, exactly as before; a call form
     * (`` `implementation(project(":data"))` ``) starts on a letter but ends on punctuation, so
     * only its start gets the anchor and its end is matched on the literal characters alone —
     * which still discriminates, because the escaped literal already pins the exact text. Shared
     * with [isTooCommonToDiscriminate], which asks the same question over a whole file rather
     * than one line. */
    private fun entityRegex(entity: String): Regex {
        fun isWordChar(c: Char) = c.isLetterOrDigit() || c == '_'
        val prefix = if (entity.firstOrNull()?.let(::isWordChar) == true) "\\b" else ""
        val suffix = if (entity.lastOrNull()?.let(::isWordChar) == true) "\\b" else ""
        return Regex(prefix + Regex.escape(entity) + suffix)
    }

    /**
     * A bare identifier or a member name is still matched one line at a time, `\b`-anchored,
     * exactly as before. A call form is different: `entityRegex` pins its exact characters, but a
     * lawful reformat — wrapping `` `implementation(project(":data"))` `` across several lines,
     * with or without Kotlin's trailing comma — keeps the citation correct while moving those
     * characters off the one line the naive check reads. [callOnLine] is what a call form is
     * checked with instead; a non-call entity never reaches it.
     */
    private fun entityOnLine(entity: String, file: File, line: Int, tolerance: Int): Boolean {
        val lines = file.readLines()
        if (CALL_FORM.matches(entity)) {
            return (line - tolerance..line + tolerance).any { l ->
                val idx = l - 1
                idx in lines.indices && callOnLine(entity, lines, idx)
            }
        }
        val word = entityRegex(entity)
        for (l in (line - tolerance)..(line + tolerance)) {
            val idx = l - 1
            if (idx in lines.indices && word.containsMatchIn(lines[idx])) return true
        }
        return false
    }

    /**
     * Whether [entity] — a call form — starts on line [startIdx] itself, not merely somewhere
     * inside the block of up to [CALL_WINDOW_LINES] lines beginning there. Growing the window one
     * line at a time and checking after each line finds the call's normalised text at a fixed
     * character offset that later appended lines only extend past, never move — so the offset
     * [entity] is first found at is checked once, against the normalised length of line
     * [startIdx] alone: an offset inside that first line is the citation this test means, and an
     * offset reached only once a later line's characters are folded in names a call that starts
     * on that later line, not on [startIdx]. Before this anchor, growing the window and checking
     * `contains` on the whole accumulated text let a call several lines below [startIdx] read as
     * present at [startIdx] too, and at every start point between the two: a citation passed
     * under the old check for a call that in fact sat eight lines below it (history in d5b4799),
     * because the search only ever grew forward and never required the match to begin where it
     * started looking.
     */
    private fun callOnLine(entity: String, lines: List<String>, startIdx: Int): Boolean {
        val target = normalizeCall(entity)
        val anchor = normalizeCall(lines[startIdx]).length
        val block = StringBuilder()
        for (i in startIdx until minOf(startIdx + CALL_WINDOW_LINES, lines.size)) {
            block.append(lines[i]).append('\n')
            val idx = normalizeCall(block.toString()).indexOf(target)
            if (idx != -1) return idx < anchor
        }
        return false
    }

    /** Strips whitespace, then collapses a trailing comma sitting directly before a closing
     * bracket — the one difference Kotlin's own trailing-comma syntax can lawfully add to a call
     * split across lines, and not a difference in what the call means. */
    private fun normalizeCall(s: String): String {
        val noWhitespace = s.filterNot { it.isWhitespace() }
        var cur = noWhitespace
        while (true) {
            val next = cur.replace(",)", ")")
            if (next == cur) return cur
            cur = next
        }
    }

    /**
     * [doc], as sentences with the line range each one covers. A fenced block is blanked (kept
     * as empty lines, so line numbers do not shift) rather than dropped — `MOTION_SPEC.md` lists
     * files inside one precisely because they were deleted, and no sentence should be built by
     * reading across that boundary.
     *
     * A markdown table row is blanked out of the flowing prose the same way, and returned
     * separately as a sentence of its own, one row at a time: a table row holds no closing
     * period, cells are joined by `|` rather than by grammar, and the layer-cost table in
     * `Architecture/HowTheCheckingIsArranged.md` reading two of its rows as one sentence let an entity from one row
     * (`checkStep`) validate an address cited in its neighbour (`FacadeFuzzTest.kt:61`) — a row
     * is the unit this table's own author wrote a claim inside, exactly as a sentence is for
     * prose.
     */
    private fun sentencesOf(doc: String): List<Pair<IntRange, String>> {
        val lines = DocAddresses.documents.first { it.first == doc }.second
        val lineStart = IntArray(lines.size + 1)
        val text = StringBuilder()
        val tableRow = BooleanArray(lines.size)
        val walked = StandingDocuments.walk(lines.joinToString("\n"))
        for ((i, line) in lines.withIndex()) {
            lineStart[i] = text.length
            // A fence marker line is fenced on both sides of its toggle (`StandingDocuments.walk`):
            // its three literal backtick characters would otherwise unbalance every inline span
            // parity for the rest of the document.
            val fenced = walked[i].fenced
            tableRow[i] = !fenced && line.trim().startsWith("|")
            if (!fenced && !tableRow[i]) text.append(line)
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
        // A hard keyword matches `BARE_IDENTIFIER`'s shape (all letters) but names nothing —
        // `` `null` `` beside `Theme.kt:290` reads as an entity today and, because it is a
        // keyword, is bound to occur near almost any address into any file that uses it at all,
        // proving nothing about that particular line.
        if (span in KOTLIN_KEYWORDS) return null
        BARE_IDENTIFIER.matchEntire(span)?.let { return span }
        ASSIGNMENT_FORM.matchEntire(span)?.let { return it.groupValues[1] }
        // The whole span, not the leading identifier alone: `implementation` and `api` each sit
        // on eight-plus consecutive lines of the files that use them, so trimming to the callee's
        // name checked the wrong, non-discriminating word, and any address within a page of the
        // real one read as a match. The full call (`` `implementation(project(":data"))` ``) is
        // the citation's own claim and is what [entityOnLine] is actually asked to find.
        CALL_FORM.matchEntire(span)?.let { return span }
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

        /** Kotlin's hard keywords — the shape `BARE_IDENTIFIER` accepts is also every one of
         * these, and a keyword denotes no declared thing this test could ever place a citation
         * against. */
        val KOTLIN_KEYWORDS = setOf(
            "as", "break", "class", "continue", "do", "else", "false", "for", "fun", "if", "in",
            "interface", "is", "null", "object", "package", "return", "super", "this", "throw",
            "true", "try", "typealias", "val", "var", "when", "while",
        )

        /** How many lines of its own file an entity may stand on before it stops discriminating
         * one citation from another — see [isTooCommonToDiscriminate] for the measurement this
         * floor is set against. */
        const val TOO_COMMON_LINES = 10

        /** How many lines [callOnLine] joins, at most, looking for a call form that started
         * wrapped across several — derived from what the standing documents actually cite rather
         * than asserted as a round number: the widest [wrappedLineCount] of any call-form entity
         * they name today, read fresh on every run through [citedCallForms] rather than pinned
         * to a count copied here that a new citation could outgrow silently. Every call-form
         * entity this tree cites today (`` `implementation(project(":data"))` ``,
         * `` `api(project(":engine"))` ``, `` `repeat(GAMES)` ``) takes a single argument, so
         * this reads 3 — the call's own opening line, its one argument's line, and the closing
         * `)` alone, Kotlin's own trailing-comma style. No headroom is added on top: a citation
         * gaining a second argument tomorrow raises this bound with it on the next run, which is
         * what a derived number buys over a chosen one. [MIN_CALL_WINDOW_LINES] is the floor
         * used only if these documents ever cited no call-form entity at all. */
        val CALL_WINDOW_LINES: Int by lazy {
            citedCallForms().maxOfOrNull(::wrappedLineCount) ?: MIN_CALL_WINDOW_LINES
        }

        /** Every call-form backtick span the standing documents cite, read the same raw way
         * [DocAddresses.SPAN] reads every backtick span, filtered to the one shape [CALL_FORM]
         * admits. A fenced block is not excluded here — an example call inside one still bounds
         * how long a wrapped call this test must be ready to find, which is a safe direction for
         * this measurement to be wrong in, unlike checking the fenced text as a live citation. */
        private fun citedCallForms(): List<String> =
            DocAddresses.documents.flatMap { (_, lines) -> lines }
                .flatMap { DocAddresses.SPAN.findAll(it).map { m -> m.groupValues[1] } }
                .filter { CALL_FORM.matches(it) }
                .distinct()

        /** [call]'s own line count wrapped one top-level argument per line, Kotlin's trailing-
         * comma style: the call's opening line, one line per top-level argument, and the closing
         * `)` alone. */
        private fun wrappedLineCount(call: String): Int = 2 + topLevelArgCount(call)

        /** The number of arguments [call]'s outermost parentheses hold, split on a comma at
         * depth zero only — a comma inside a nested call (`project(":data")` carries none, but a
         * future argument might) must not be counted as a second top-level argument. */
        private fun topLevelArgCount(call: String): Int {
            val inner = call.substring(call.indexOf('(') + 1, call.length - 1)
            if (inner.isBlank()) return 0
            var depth = 0
            var count = 1
            for (c in inner) when (c) {
                '(' -> depth++
                ')' -> depth--
                ',' -> if (depth == 0) count++
            }
            return count
        }

        /** The floor [CALL_WINDOW_LINES] falls back to if these documents ever cited no
         * call-form entity at all — two boundary lines plus one argument, the smallest a call
         * wrapped onto several lines can be. */
        const val MIN_CALL_WINDOW_LINES = 3
    }
}
