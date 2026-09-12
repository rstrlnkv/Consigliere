package me.strlnkv.mafia.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Every `§` a source of the three modules writes names a heading that a markdown under `docs/`
 * actually has.
 *
 * **Why not `ARCHITECTURE.md §` and `CLAUDE.md §`.** The family the development standard names
 * — a document naming itself before `§` — is, in this tree, `command grep -rn 'ARCHITECTURE.md
 * §\|CLAUDE.md §'` over `app`, `engine` and `data`: zero occurrences. Narrowing this guard to
 * that family would leave it one pointer wide (`2026-08-29-app-design.md §2`, on `DocOverlapTest`'s
 * own KDoc), and a guard is not written for one pointer. What this tree actually writes instead
 * is a bare `§N` beside the word this tree uses for a design document, or, on most sites, with
 * no document named at all — `command grep -rc '§' app/src engine/src data/src --include='*.kt'
 * --include='*.xml'` finds where; each undocumented site is owed a document by hand, one
 * decision about content
 * apiece, and not a check. What *is* measurable the same way `EverySectionNamedInTheCodeExists`
 * measures `ARCHITECTURE §`/`CLAUDE §` is narrower but real: **the number after `§` must be a
 * heading number some markdown under `docs/` still has.**
 *
 * **Why `docs/` and not the whole tree.** `MOTION_SPEC.md` carries a section number several
 * source files still cite from an earlier edition — already a known-dead citation, named and
 * quarantined by `MOTION_SPEC.md` itself (its fenced list of the files that still write it) and
 * read by `DocAddressTest`'s own `CITATION` pattern — a different, document-aware check for a
 * different family of pointer. This paragraph does not spell that citation out — writing it here
 * would make this very file a new site the quarantine list does not name, which is exactly the
 * finding `DocAddressTest` exists to catch. Reading `MOTION_SPEC.md`, `ARCHITECTURE.md` and
 * `CLAUDE.md` for a bare heading number here would make this guard silently agree that citation
 * is alive because *some* document happens to have a matching heading, which is exactly the
 * document-blindness the quarantine list exists to name instead. This guard's heading source is
 * `docs/` alone, and it does not attempt what the quarantine list already does better.
 *
 * **The leading-zero family is excluded by form, not by a list.** `docs/design/icon.html §02`
 * and `foundations.html §07` are the HTML mock-ups' own numbering, zero-padded to two digits,
 * and no markdown in this tree ever writes a heading `## 02.` — a leading zero followed by
 * another digit is not a shape any real heading takes here. [TOKEN] therefore never extracts
 * one: its digit group is `\d+`, which happily reads `07`, but [isMockupNumbering] turns every
 * *zero-padded* token away from the pass/fail assertion before it is judged, while still
 * counting it in the canary below — a token read and set aside is a fact this test knows about
 * itself, not a token the reader silently never saw. The bare token `0` is not this shape and is
 * not excluded: `docs/reviews/2026-08-31-doska-ui-ux-2.md` genuinely has a heading numbered `0`
 * for it to mean, and hiding a one-digit token behind the same exclusion as a two-digit one
 * would have hidden that citation from judgement too, correct or not. Every site behind the
 * zero-padded tokens (`command grep -rn '§02\|§07\|§08' app/src engine/src data/src
 * --include='*.kt' --include='*.xml'`) was read by hand: each one names its mock-up in words or
 * by an `.html` file name, and they return to scope only when the mock-ups are numbered again,
 * which is the
 * owner's decision and not a check's.
 *
 * **`SourceLexer` is deliberately not used here.** It offers `codeView` (comments blanked) and
 * `literals`; neither yields comment text, and every pointer this guard reads lives in a
 * comment. Reading raw text instead is correct by the language, not a shortcut around it: `§`
 * is not a legal Kotlin identifier character, so a `§` anywhere in a `.kt` file already sits
 * inside a comment or a string literal — there is no third place for it to hide that a lexer's
 * comment-aware view would need to rule out. One accepted risk this reading carries: the regex
 * literal at `DocAddressTest.kt`'s own `CITATION` pattern spells `§\s?\d+` as characters, and
 * [TOKEN] requires a digit immediately after `§` — so that literal's `§` is followed by a
 * backslash, not a digit, and yields no token today. A second pattern literal carrying `§` in
 * this tree is this guard's trigger to revisit that assumption.
 *
 * **Result, measured against this tree**: six pointers are dead — the token `8а` (written with
 * a leading `§` at `NightViewModel.kt:24,33`) and the token `8б` (likewise at
 * `GameOverScreen.kt:51`, `NightSummaryScreen.kt:59`, `NightBoard.kt:61`) cite a letter a
 * heading in `docs/specs/2026-08-29-app-design.md` never grew, its own section 8 carrying no
 * sub-letter at all; the token `10a` (`app/src/main/res/values/strings.xml:86`) spells its letter in the Latin
 * alphabet where the heading it means, `## 10а.` in `docs/specs/2026-08-30-visual-system.md`,
 * spells it in Cyrillic — two characters that look identical and are not. All six are fixed in
 * the same commit this guard lands in, because a guard proving itself on its own tree's real
 * defects is the proof this test's authors are required to show, not a separate step. This
 * paragraph deliberately never writes any of the three dead tokens with their own leading `§`:
 * this very file is itself one of the sources [pointers] walks, and a live example would be a
 * fourth kind of dead pointer, of this test's own making, on top of the three it exists to name.
 */
class SectionPointerTest {

    @Test
    fun `the canary reads real sources and real headings`() {
        val sources = sourceFiles()
        assertTrue(
            sources.size >= MIN_SOURCES_WALKED,
            "only ${sources.size} `.kt`/`.xml` sources under app, data and engine — the walk found almost nothing",
        )

        val found = pointers(sources)
        assertTrue(
            found.size >= MIN_OCCURRENCES,
            "only ${found.size} `§` pointers were read — the reader is looking at almost nothing",
        )
        assertTrue(
            found.map { it.token }.toSet().size >= MIN_DISTINCT_TOKENS,
            "only ${found.map { it.token }.toSet().size} distinct `§` tokens were read",
        )

        val docs = AppSourceTree.docsFiles()
        assertTrue(
            docs.isNotEmpty(),
            "no markdown was found under docs/ — an empty directory would pass every pointer for free",
        )
        val headings = headingNumbers(docs)
        assertTrue(
            headings.size >= MIN_HEADINGS,
            "only ${headings.size} numbered headings were read under docs/ — the reader is looking at almost nothing",
        )
    }

    /**
     * The canary above counts what was **read**; this one counts what is actually **judged**.
     * The two are not the same number, and the gap between them is where a whole guard can go
     * quiet: [isMockupNumbering] stands between the reader and the assertion, and with it
     * widened to hold every token — one edit, `|| true`, nothing else touched — the pass/fail
     * test below ran green over an empty list while every floor above stayed satisfied, because
     * each of them counts `found`, before the exclusion.
     *
     * The floors are set well under today's population, not at it, so that an exclusion growing
     * by one honest shape does not redden them, and an exclusion that has swallowed the
     * population does. Read the population itself as the same commands read it, rather than
     * from a number copied here that a later commit could leave stale and silent:
     * `command grep -rhoE '§[0-9]+[a-zA-Zа-яёА-ЯЁ]*' app/src engine/src data/src --include='*.kt'
     * --include='*.xml' | wc -l` for occurrences read and `| sort -u | wc -l` for distinct
     * tokens; pipe either through `grep -vE '^§[0][0-9]'` first for what survives
     * [isMockupNumbering] to reach the judged counts below. The exclusion's leading digit sits in
     * its own character class rather than bare, on purpose: `§` immediately followed by a digit
     * is exactly the shape [TOKEN] reads as a live pointer, and this file's own doc comment
     * forbids writing one here three times over — a plain-digit spelling of this same exclusion
     * would have made this very comment the fourth. A shell reads the two forms identically; only
     * this source's own reader does not.
     */
    @Test
    fun `the exclusion sets aside a shape, not the population`() {
        val judged = pointers(sourceFiles()).filterNot { isMockupNumbering(it.token) }
        assertTrue(
            judged.size >= MIN_JUDGED_OCCURRENCES,
            "only ${judged.size} `§` pointers survive the exclusion to be judged at all, floor is " +
                "$MIN_JUDGED_OCCURRENCES — the check below is green over what is left, not over what was read",
        )
        assertTrue(
            judged.map { it.token }.toSet().size >= MIN_JUDGED_TOKENS,
            "only ${judged.map { it.token }.toSet().size} distinct `§` tokens survive the exclusion, " +
                "floor is $MIN_JUDGED_TOKENS",
        )
    }

    @Test
    fun `every section a source points at is a heading some document under docs still has`() {
        val headings = headingNumbers(AppSourceTree.docsFiles()).toSet()
        val dead = pointers(sourceFiles())
            .filterNot { isMockupNumbering(it.token) }
            .filter { it.token !in headings }
        assertEquals(
            emptyList(),
            dead,
            "${dead.size} `§` pointer(s) name a section no markdown under docs/ has:\n" +
                dead.joinToString("\n") { "${it.file}:${it.line} — §${it.token}" } +
                "\nEither the section is owed to the document the pointer means, or the letter " +
                "was written wrong — neither is fixed by deleting the pointer.",
        )
    }

    // MARK: - Reading

    private data class Pointer(val file: String, val line: Int, val token: String)

    private fun sourceFiles() = AppSourceTree.projectFiles().filter { it.extension == "kt" || it.extension == "xml" }

    /** Every `§` token in [files], read as raw text — see this file's own doc comment for why
     * a comment-aware lexer buys nothing here. */
    private fun pointers(files: List<java.io.File>): List<Pointer> {
        val root = AppSourceTree.repoRoot()
        val out = mutableListOf<Pointer>()
        for (file in files) {
            file.readLines().forEachIndexed { i, line ->
                for (match in TOKEN.findAll(line)) {
                    out += Pointer(file.relativeTo(root).path, i + 1, match.groupValues[1])
                }
            }
        }
        return out
    }

    /** Every numbered heading `docs`' own markdown files write, one entry per heading line —
     * not deduplicated, so the canary above counts what was actually read rather than the
     * smaller set of distinct numbers a duplicate heading number would otherwise hide behind.
     * A fenced block is skipped, as `DocAddresses.addresses` and `DocLineTest`'s own reader
     * skip one: a `# 99.` written inside a ``` fence as an example is not a heading `docs/` has,
     * and reading through the fence would revive whatever dead pointer names it. */
    private fun headingNumbers(docs: List<java.io.File>): List<String> {
        val out = mutableListOf<String>()
        for (file in docs) {
            var fenced = false
            for (raw in file.readLines()) {
                if (raw.trimStart().startsWith("```")) {
                    fenced = !fenced
                    continue
                }
                if (fenced) continue
                val trimmed = raw.trimStart()
                if (!trimmed.startsWith("#")) continue
                val text = trimmed.trimStart('#').trim()
                val match = HEADING_NUMBER.find(text) ?: continue
                out += match.groupValues[1]
            }
        }
        return out
    }

    /** A *zero-padded* token — a leading `0` followed by another digit — is the HTML mock-ups'
     * own numbering (`§02`, `§07`, `§08`); see this file's own doc comment for why the exclusion
     * is a shape and not a list. The bare token `0` is not this shape: it is one digit, not a
     * pad, and `docs/reviews/2026-08-31-doska-ui-ux-2.md:22` genuinely has a heading `## 0.` for
     * it to mean. */
    private fun isMockupNumbering(token: String): Boolean = token.length >= 2 && token[0] == '0'

    private companion object {

        /** `§` followed immediately by a digit — no whitespace allowed between them, which is
         * exactly what keeps the `§\s?\d+` regex literal in `DocAddressTest.kt` from reading as
         * a pointer of its own (its `§` is followed by a backslash). The digit group may carry
         * trailing letters, Cyrillic or Latin, the shape every real heading sub-number in this
         * tree takes (`7а`, `9г`, `10а`) — and the token `10a`'s own Latin letter still matches
         * this shape, which is exactly what lets it fail against a Cyrillic heading rather than
         * never being read at all. The letter class is `*`, not `?`: a token is read to its own
         * end rather than truncated at one letter, because a truncated read can itself land on a
         * real heading and turn a typo into a false green — a token one letter past a real
         * sub-heading (its first letter matching, its second not) used to be read short, as just
         * that real sub-heading, and pass; read whole, [HEADING_NUMBER] (itself capped at one
         * trailing letter, matching every heading this tree actually writes) can never satisfy a
         * token of two trailing letters, so it reddens honestly instead of confirming the typo. A
         * token with two or more trailing letters is unsatisfiable by any heading this reader
         * could ever produce, and that is correct: an unsatisfiable red names a typo in a minute,
         * where a truncated read had hidden one. This comment does not spell such a token out
         * with its own leading `§`, for the reason the class doc above gives for not spelling out
         * the three real dead ones either: writing one here would make this file itself a source
         * [pointers] reads it from. */
        val TOKEN = Regex("""§(\d+[а-яёА-ЯЁa-zA-Z]*)""")

        /** A markdown heading's own leading number, at the very start of its text after the
         * `#` markers and surrounding space are stripped — a heading beginning `"7а. …"` yields
         * `7а`, one beginning `"10. …"` yields `10`. A decimal sub-heading (`"1.1. …"`) yields
         * its whole-number prefix, which is harmless: no `§` token in this tree is ever shaped
         * like a decimal, so a heading of that shape can only ever confirm a whole number this
         * guard already accepts on other grounds. */
        val HEADING_NUMBER = Regex("""^(\d+[а-яёА-ЯЁa-zA-Z]?)\.""")

        const val MIN_SOURCES_WALKED = 200

        /** Floors on the population that reaches the assertion, past [isMockupNumbering] — read
         * by the same two commands the KDoc on `the exclusion sets aside a shape, not the
         * population` gives, piped through its `grep -vE` exclusion, rather than a count copied
         * here that a later `§` fix or addition could leave stale and silent. */
        const val MIN_JUDGED_OCCURRENCES = 500
        const val MIN_JUDGED_TOKENS = 15
        const val MIN_OCCURRENCES = 500
        const val MIN_DISTINCT_TOKENS = 20
        const val MIN_HEADINGS = 50
    }
}
