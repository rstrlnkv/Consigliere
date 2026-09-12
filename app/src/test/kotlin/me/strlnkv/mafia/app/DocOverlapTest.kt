package me.strlnkv.mafia.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * No two of the four standing documents may quietly become one paragraph written twice.
 *
 * **The metric is the longest contiguous verbatim run, not a shingle count.** A shingle count
 * needs an allowance list the moment two documents share a deliberate refrain rather than a
 * copy — `README.md` and `ARCHITECTURE.md` both say "one person one phone a dark room" on
 * purpose, six or seven words at a time — and `CLAUDE.md`'s own "What not to do, and what
 * breaks if you do" rejects a check that needs a list of exceptions. A run length needs none:
 * measured over these four documents, the refrain never runs past seven words in a row, and
 * twenty-seven unquestionably do.
 *
 * **Two numbers from one measurement, in [DashBudgetTest]'s idiom** — a ceiling with its own
 * number, and the very thing that set it named rather than left for the reader to trust:
 * - [LONGEST_RUN] is the longest run of words, in order, that any two of the four documents
 *   share word for word. Today it is `ARCHITECTURE.md` × `CLAUDE.md`: "the tests run on the
 *   jvm where … is invisible to them by construction that is how" (the numbers filtered out
 *   as not-a-letter is what turns `android.*` and `minSdk 26` into "where" and "at" here).
 * - [RUNS_OF_TEN] is how many runs of at least [RUN_FLOOR] words exist across all six pairs.
 *   A ceiling on the longest run alone would silently let a new copy of twenty-six words stand
 *   next to the twenty-seven that already exist; counting every run at or above the floor is
 *   what a single number cannot catch.
 *
 * **Why the counting floor is ten and not something smaller.** The run-length distribution
 * measured across all six pairs of these four documents is ≥6: 36, ≥8: 16, **≥10: 12**, ≥12: 6,
 * ≥15: 3, ≥20: 2 — the deliberate refrain sits entirely inside 6–7 words and falls below ten on
 * its own account, with no exception list required to exempt it.
 *
 * **Reading the prose.** A fence is skipped whole (its content is a command meant to recur
 * verbatim, not prose); a heading (`#`) and a table row (`|…`) are not prose and would match
 * each other on structure alone; a backtick span is removed rather than kept, because an
 * address (`CLAUDE.md:82`) is not prose either and two documents citing the same file share no
 * meaning by doing so. What is left is lower-cased and split into letter-only words — digits and
 * punctuation are not part of a "same words in the same order" claim.
 *
 * **The canary is a fraction, not a count**, for the reason `AppSourceTree`'s own doc-comment
 * gives: a reader that has quietly stopped seeing most of a document passes a ceiling for free,
 * over almost no text. Both floors are checked per document: a word floor well under what each
 * document actually holds, and a floor on the fraction of its non-empty lines that survive
 * fence/heading/table filtering — an over-aggressive reader (one that, say, mistook every
 * bullet for a table row) would collapse that fraction long before it changed a run count.
 *
 * **Policy: report only.** This test moves no prose. Twenty-four of the runs the ceiling
 * currently tolerates sit between `ARCHITECTURE.md` and `CLAUDE.md`, and each is a decision
 * about which of the two documents' genres a sentence belongs to — a decision for a person,
 * named in the failure message, not an edit this test makes on their behalf.
 */
class DocOverlapTest {

    @Test
    fun `the reader is actually reading the documents`() {
        for (doc in WORD_FLOOR.keys) {
            val words = wordsOf(doc)
            assertTrue(
                words.size >= WORD_FLOOR.getValue(doc),
                "$doc yielded only ${words.size} words, floor is ${WORD_FLOOR.getValue(doc)} — " +
                    "the reader is looking at almost nothing",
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
            "${worst.a} x ${worst.b}: a run of ${worst.longestRun} words, ceiling is $LONGEST_RUN " +
                "(§4). Point at the one copy instead of restating it, or, if the run is a " +
                "deliberate refrain, raise the number here and name it: «${worst.longestExcerpt}»",
        )
    }

    @Test
    fun `no more runs of ten words or more exist than are already accounted for`() {
        val total = pairResults.sumOf { it.runsOfTen }
        assertTrue(
            total <= RUNS_OF_TEN,
            "$total runs of at least $RUN_FLOOR words across all six pairs, ceiling is " +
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

    /** [doc]'s prose, as lower-cased letter-only words — a fence, a heading, a table row and a
     * backtick span all discarded first, per this file's own doc comment. */
    private fun wordsOf(doc: String): List<String> {
        val text = proseTextOf(doc)
        val withoutSpans = BACKTICK_SPAN.replace(text, " ")
        return WORD.findAll(withoutSpans.lowercase()).map { it.value }.toList()
    }

    /** The fraction of [doc]'s non-empty lines that are prose by this file's own reading —
     * neither a fence marker nor fenced content, neither a heading nor a table row. */
    private fun keptFractionOf(doc: String): Double {
        val lines = AppSourceTree.file(doc).readLines()
        var nonEmpty = 0
        var kept = 0
        var fenced = false
        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue
            nonEmpty++
            if (trimmed.startsWith("```")) {
                fenced = !fenced
                continue
            }
            if (fenced) continue
            if (trimmed.startsWith("#")) continue
            if (trimmed.startsWith("|")) continue
            kept++
        }
        return if (nonEmpty == 0) 0.0 else kept.toDouble() / nonEmpty
    }

    /** [doc]'s lines, fence markers and fenced content, headings and table rows all dropped —
     * the shared first pass [wordsOf] and [keptFractionOf] both read the same rule from. */
    private fun proseTextOf(doc: String): String {
        val lines = AppSourceTree.file(doc).readLines()
        var fenced = false
        val out = StringBuilder()
        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue
            if (trimmed.startsWith("```")) {
                fenced = !fenced
                continue
            }
            if (fenced) continue
            if (trimmed.startsWith("#")) continue
            if (trimmed.startsWith("|")) continue
            out.append(line).append('\n')
        }
        return out.toString()
    }

    private companion object {

        /** The four standing documents this guard compares, pairwise. */
        val DOCS = listOf("README.md", "ARCHITECTURE.md", "CLAUDE.md", "MOTION_SPEC.md")

        /**
         * The longest verbatim run tolerated between any two documents.
         *
         * 2026-09-12: set at 27 on first measurement — `ARCHITECTURE.md` × `CLAUDE.md`, "the
         * tests run on the jvm where … is invisible to them by construction that is how". Raise
         * it only beside a named reason a new run is legitimate; the number is not a target.
         */
        const val LONGEST_RUN = 27

        /**
         * The one shared block the finder's own fixture is built around — twelve words that
         * stand in no document of this tree, so that what the fixture proves is the comparison
         * and never the corpus. Longer than [RUN_FLOOR] on purpose: a fixture sized off
         * [RUN_FLOOR] would grow with it and stay green on the very edit that silences the
         * comparison.
         */
        const val SHARED_BLOCK =
            "verbatim fixture sequence never written anywhere else inside these four standing documents"

        /** A run of at least this many words counts toward [RUNS_OF_TEN]. Below it, shared
         * vocabulary between two documents about one system is ordinary and not a copy. */
        const val RUN_FLOOR = 10

        /**
         * How many runs of at least [RUN_FLOOR] words are tolerated across all six pairs.
         *
         * 2026-09-12: set at 12 on first measurement — 8 between `ARCHITECTURE.md` and
         * `CLAUDE.md`, 3 between `CLAUDE.md` and `MOTION_SPEC.md`, 1 between `README.md` and
         * `CLAUDE.md`. [LONGEST_RUN] alone would have let an unrelated twenty-six-word copy
         * stand unseen; this is what a single ceiling cannot catch.
         */
        const val RUNS_OF_TEN = 12

        /** The least words a document's own prose must yield, or the run comparison above is
         * reading almost nothing of it. Measured today: 769 / 3681 / 4600 / 1062. */
        val WORD_FLOOR: Map<String, Int> = mapOf(
            "README.md" to 500,
            "ARCHITECTURE.md" to 3000,
            "CLAUDE.md" to 4000,
            "MOTION_SPEC.md" to 800,
        )

        /** The least fraction of a document's non-empty lines this reader may discard before
         * the run comparison above is judging a document on a fraction of itself. */
        const val LEAST_KEPT = 0.5

        val BACKTICK_SPAN = Regex("`[^`]*`")
        val WORD = Regex("[a-zа-яё]+")
    }
}
