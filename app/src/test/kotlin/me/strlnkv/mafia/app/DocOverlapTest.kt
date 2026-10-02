package me.strlnkv.mafia.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * No two of the standing documents — `CLAUDE.md`, the hub, each page it links, `README.md` and
 * `MOTION_SPEC.md`, as [StandingDocuments.all] names them — may quietly become one paragraph
 * written twice.
 *
 * **The metric is the longest contiguous verbatim run, not a shingle count.** A shingle count
 * needs an allowance list the moment two documents share a deliberate refrain rather than a
 * copy — `README.md` and `ARCHITECTURE.md` both say "one person one phone a dark room" on
 * purpose, six or seven words at a time — and a check that needs a list of exceptions is
 * refused (`ARCHITECTURE.md § Registries instead of a promise`). A run length needs none: the
 * refrain never runs past seven words in a row, and a copied paragraph does.
 *
 * **Two numbers from one measurement, in [DashBudgetTest]'s idiom** — a ceiling with its own
 * number, and the very thing that set it named rather than left for the reader to trust:
 * - [LONGEST_RUN] is the ceiling on the longest run of words, in order, that any two documents
 *   share word for word. It is the longest run the documents hold, found as the worst pair's
 *   `longestRun` in this test's own failure message when the ceiling is set to `0`.
 * - [RUNS_OF_TEN] is how many runs of at least [RUN_FLOOR] words exist across all pairs.
 *   A ceiling on the longest run alone would silently let a new copy a word shorter than the
 *   longest stand beside it; counting every run at or above the floor is what a single number
 *   cannot catch. Its value is the total that `no more runs of ten words or more exist than are already accounted for` prints when its ceiling is set to `0`.
 *
 * **Why the counting floor is ten and not something smaller.** The deliberate refrain sits entirely
 * inside 6–7 words and falls below ten on its own account, with no exception list required to
 * exempt it; a floor under it would count the refrain as a copy.
 *
 * **Reading the prose.** A fence is skipped whole (its content is a command meant to recur
 * verbatim, not prose); a heading (`#`) and a table row (`|…`) are not prose and would match
 * each other on structure alone; a backtick span is removed rather than kept, because an
 * address (`app/build.gradle.kts:565`) is not prose either and two documents citing the same file share no
 * meaning by doing so; the heading a `CLAUDE.md` pointer names (`→ § <heading>`) is a reference
 * and not prose either, it must be written verbatim and the hub and its page list the same
 * words, so it is blanked, and only it, the order's own words before the arrow staying
 * counted. What is left is lower-cased and split into letter-only words — digits and
 * punctuation are not part of a "same words in the same order" claim.
 *
 * **The canary is a fraction, not a count**, for the reason `AppSourceTree`'s own doc-comment
 * gives: a reader that has quietly stopped seeing most of a document passes a ceiling for free,
 * over almost no text. Both floors are checked per document: a word floor derived from the
 * document's own size ([BYTES_PER_WORD]), well under what each document actually holds, and a
 * floor on the fraction of its non-empty lines that survive
 * fence/heading/table filtering — an over-aggressive reader (one that, say, mistook every
 * bullet for a table row) would collapse that fraction long before it changed a run count.
 *
 * **Policy: report only.** This test moves no prose. A run between two documents is a decision
 * about which of them a sentence belongs to — a decision for a person, named in the failure
 * message, not an edit this test makes on their behalf.
 */
class DocOverlapTest {

    @Test
    fun `the reader is actually reading the documents`() {
        assertTrue(DOCS.size > StandingDocuments.FIXED.size, "no page of the hub is compared — only ${DOCS}")
        for (doc in DOCS) {
            val words = wordsOf(doc)
            val floor = StandingDocuments.text(doc).toByteArray(Charsets.UTF_8).size / BYTES_PER_WORD
            assertTrue(
                words.size >= floor && floor > 0,
                "$doc yielded only ${words.size} words, floor is $floor — the reader is looking at almost nothing",
            )
        }
        for ((doc, fraction) in DOCS.map { it to keptFractionOf(it) }) {
            assertTrue(
                fraction >= LEAST_KEPT,
                "$doc: only ${"%.0f".format(fraction * 100)}% of its non-empty lines survived " +
                    "fence/heading/table filtering, floor is ${"%.0f".format(LEAST_KEPT * 100)}% — " +
                    "the reader is being judged on a fraction of itself",
            )
        }
    }

    /**
     * The two ceilings below are both `<=`, and a comparison that finds nothing satisfies them
     * for free: with [RUN_FLOOR] raised to 10000 — one edit, no other change — the whole of this
     * file ran green, both canaries above included, having compared four documents and reported
     * no run at all. What the reader canary holds is that the *words* arrive; nothing held that
     * the comparison over them is alive.
     *
     * The fixture is the assertion: two word sequences built to share one block and nothing else,
     * with a prefix and a suffix that differ so the block's own ends are what bound the run. A
     * finder that is alive reports exactly that one run, at exactly that length; a finder that is
     * dead, or one whose floor has been raised above anything these documents could hold, reports
     * none. No document, no number of this tree's is read here — the fixture carries both.
     */
    @Test
    fun `the comparison finds the run it is given, and finds none where there is none`() {
        val shared = SHARED_BLOCK.split(" ")
        val runs = commonRuns(
            listOf("prefix", "of", "the", "first") + shared + listOf("tail", "of", "the", "first"),
            listOf("something", "else", "entirely") + shared + listOf("and", "a", "different", "tail"),
        )
        assertEquals(
            listOf(shared.size),
            runs.map { it.length },
            "a pair built to share one run of ${shared.size} words was read as ${runs.map { it.length }} — " +
                "either the run finder is dead, or RUN_FLOOR ($RUN_FLOOR) now stands above any run " +
                "these documents can hold, and both ceilings below are green over nothing",
        )
        assertEquals(
            emptyList(),
            commonRuns(listOf("alpha", "bravo", "charlie"), listOf("delta", "echo", "foxtrot")).map { it.length },
            "a pair sharing no word at all was read as holding a run — the finder is matching " +
                "something other than the words it was given",
        )
    }

    @Test
    fun `no verbatim run between two documents exceeds the ceiling`() {
        val worst = pairResults.maxByOrNull { it.longestRun }!!
        assertTrue(
            worst.longestRun <= LONGEST_RUN,
            "${worst.a} x ${worst.b}: a run of ${worst.longestRun} words, ceiling is $LONGEST_RUN. " +
                "Point at the one copy instead of restating it, or, if the run is a " +
                "deliberate refrain, raise the number here and name it: «${worst.longestExcerpt}»",
        )
    }

    @Test
    fun `no more runs of ten words or more exist than are already accounted for`() {
        val total = pairResults.sumOf { it.runsOfTen }
        assertTrue(
            total <= RUNS_OF_TEN,
            "$total runs of at least $RUN_FLOOR words across all pairs, ceiling is " +
                "$RUNS_OF_TEN. A single ceiling on the longest run does not catch a new run " +
                "hiding under it — raise this number and name the new run, or remove the copy.\n" +
                pairResults.joinToString("\n") { "${it.a} x ${it.b}: ${it.runsOfTen}" },
        )
    }

    // MARK: - Reading

    /** One run of [length] words shared verbatim, starting at word [aStart] in the first
     * document of its pair and [bStart] in the second. */
    private data class Run(val length: Int, val aStart: Int, val bStart: Int)

    /** One pair of documents, with every run of at least [RUN_FLOOR] words between them. */
    private data class PairResult(val a: String, val b: String, val runs: List<Run>, val aWords: List<String>) {
        val longestRun: Int get() = runs.maxOfOrNull { it.length } ?: 0
        val runsOfTen: Int get() = runs.size
        val longestExcerpt: String
            get() {
                val worst = runs.maxByOrNull { it.length } ?: return ""
                return aWords.subList(worst.aStart, worst.aStart + worst.length).joinToString(" ")
            }
    }

    private val pairResults: List<PairResult> by lazy {
        val byDoc = DOCS.associateWith { wordsOf(it) }
        val out = mutableListOf<PairResult>()
        for (i in DOCS.indices) {
            for (j in (i + 1) until DOCS.size) {
                val a = DOCS[i]
                val b = DOCS[j]
                val runs = commonRuns(byDoc.getValue(a), byDoc.getValue(b))
                out += PairResult(a, b, runs, byDoc.getValue(a))
            }
        }
        out
    }

    /**
     * Every maximal run of at least [RUN_FLOOR] words [a] and [b] share, in order. Standard
     * longest-common-substring dynamic programming over word sequences, kept to one row at a
     * time — [a] and [b] are a few thousand words each, and the full matrix would be tens of
     * millions of cells for no benefit this test reads. `dp[j]` after processing word `i-1` of
     * [a] holds the length of the run ending at that word and word `j-1` of [b]; a cell counts
     * as a finding only when it cannot be extended one word further right, which is what tells
     * a run's own end from every shorter prefix of the same run sharing its start.
     */
    private fun commonRuns(a: List<String>, b: List<String>): List<Run> {
        val n = a.size
        val m = b.size
        var prev = IntArray(m + 1)
        val out = mutableListOf<Run>()
        for (i in 1..n) {
            val cur = IntArray(m + 1)
            for (j in 1..m) {
                cur[j] = if (a[i - 1] == b[j - 1]) prev[j - 1] + 1 else 0
                val length = cur[j]
                if (length >= RUN_FLOOR) {
                    val extendsRight = i < n && j < m && a[i] == b[j]
                    if (!extendsRight) {
                        out += Run(length, i - length, j - length)
                    }
                }
            }
            prev = cur
        }
        return out
    }

    /** [doc]'s prose, as lower-cased letter-only words — a fence, a heading, a table row, a
     * backtick span and, in `CLAUDE.md`, the heading text of a pointer all discarded first, per
     * this file's own doc comment. */
    private fun wordsOf(doc: String): List<String> {
        val text = proseTextOf(doc)
        val withoutSpans = BACKTICK_SPAN.replace(text, " ")
        return WORD.findAll(withoutSpans.lowercase()).map { it.value }.toList()
    }

    /** The fraction of [doc]'s non-empty lines that are prose by this file's own reading —
     * neither a fence marker nor fenced content, neither a heading nor a table row. */
    private fun keptFractionOf(doc: String): Double {
        var nonEmpty = 0
        var kept = 0
        for (line in StandingDocuments.walk(StandingDocuments.text(doc))) {
            val trimmed = line.text.trim()
            if (trimmed.isEmpty()) continue
            nonEmpty++
            if (line.fenced) continue
            if (trimmed.startsWith("#")) continue
            if (trimmed.startsWith("|")) continue
            kept++
        }
        return if (nonEmpty == 0) 0.0 else kept.toDouble() / nonEmpty
    }

    /** [doc]'s lines, fence markers and fenced content, headings and table rows all dropped —
     * the shared first pass [wordsOf] and [keptFractionOf] both read the same rule from. */
    private fun proseTextOf(doc: String): String {
        val out = StringBuilder()
        for (line in StandingDocuments.walk(StandingDocuments.text(doc))) {
            val trimmed = line.text.trim()
            if (trimmed.isEmpty() || line.fenced) continue
            if (trimmed.startsWith("#")) continue
            if (trimmed.startsWith("|")) continue
            out.append(if (doc == StandingDocuments.CLAUDE) withoutPointerText(line.text) else line.text).append('\n')
        }
        return out.toString()
    }

    /**
     * [line] with the heading text of every pointer it carries blanked, the order's own words
     * and an unresolvable "pointer" left as they are. [StandingDocuments.Pointer] finds the
     * pointers and resolves the headings — the bare ones against the hub and its pages, the
     * named ones against their document — so there is one reading of a pointer and not a second
     * dialect here. Blanked by position, in spaces, so the line keeps its length.
     */
    private fun withoutPointerText(line: String): String {
        val found = StandingDocuments.Pointer.arrow(line).first.map { it to "ARCHITECTURE" } +
            StandingDocuments.Pointer.named(line).map { it.rest to it.document }
        val out = StringBuilder(line)
        for ((rest, document) in found) {
            val heading = StandingDocuments.Pointer.resolve(
                rest,
                StandingDocuments.headingsOf(document).map { it.text },
            ) ?: continue
            val at = line.indexOf(rest) + rest.indexOf(heading)
            out.replace(at, at + heading.length, " ".repeat(heading.length))
        }
        return out.toString()
    }

    private companion object {

        /** The standing documents this guard compares, pairwise. */
        val DOCS: List<String> by lazy { StandingDocuments.all() }

        /**
         * The longest verbatim run tolerated between any two documents.
         *
         * Set to the longest run the standing documents hold, read from the failure message of
         * this test with the ceiling at `0`; the run it names is `CLAUDE.md` ×
         * `Architecture/HowTheCheckingIsArranged.md`, a rule's own words kept in both. Raise it
         * only beside a named reason a new run is legitimate; the number is not a target.
         */
        const val LONGEST_RUN = 11

        /**
         * The one shared block the finder's own fixture is built around — more words than [RUN_FLOOR], which
         * stand in no document of this tree, so that what the fixture proves is the comparison
         * and never the corpus. Longer than [RUN_FLOOR] on purpose: a fixture sized off
         * [RUN_FLOOR] would grow with it and stay green on the very edit that silences the
         * comparison.
         */
        const val SHARED_BLOCK =
            "verbatim fixture sequence never written anywhere else inside any standing document"

        /** A run of at least this many words counts toward [RUNS_OF_TEN]. Below it, shared
         * vocabulary between two documents about one system is ordinary and not a copy. */
        const val RUN_FLOOR = 10

        /**
         * How many runs of at least [RUN_FLOOR] words are tolerated across all pairs.
         *
         * Set to the total `no more runs of ten words or more exist than are already accounted for` prints, with its per-pair lines, when this ceiling is
         * `0`. [LONGEST_RUN] alone would let a new copy shorter than the longest stand unseen;
         * this is what a single ceiling cannot catch.
         *
         * The heading a `CLAUDE.md` pointer names is not counted: a pointer must carry it
         * character for character, and the hub's line and the page list the same headings, so
         * those would be runs that no edit could remove (see [wordsOf]).
         */
        const val RUNS_OF_TEN = 4

        /**
         * A document's prose must yield at least one word per this many bytes of its file, or
         * the run comparison above is reading almost nothing of it. Derived from the size rather
         * than written per document, because a floor per name has to grow with every page the
         * hub links, and the one set for `CLAUDE.md` before it became a list of pointers stood
         * above what the slimmed file holds. These documents ran at roughly seven to nine bytes a
         * word when the floor was set — a word with its spaces, backtick spans and markup — so
         * twenty leaves room for a document dense with addresses and none for a
         * reader that lost most of one.
         */
        const val BYTES_PER_WORD = 20

        /** The least fraction of a document's non-empty lines this reader may discard before
         * the run comparison above is judging a document on a fraction of itself. */
        const val LEAST_KEPT = 0.5

        val BACKTICK_SPAN = Regex("`[^`]*`")
        val WORD = Regex("[a-zа-яё]+")
    }
}
