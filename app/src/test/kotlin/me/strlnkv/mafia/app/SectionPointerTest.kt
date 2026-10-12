package me.strlnkv.mafia.app

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.StandingDocuments.Pointer

/**
 * In the source of the three modules a reason is addressed by name, and the section sign
 * stands in one of four forms, nowhere else.
 *
 * **The fact held.** A pointer into a standing document names a heading
 * (`ARCHITECTURE.md`, `CLAUDE.md`, `MOTION_SPEC.md`, then the sign and the heading): that
 * form is `DocPointerTest`'s, which resolves it against the headings. What is left for this
 * class is every other sign, and each one is exactly one of:
 *  1. **named**, the form above — not judged here;
 *  2. **numbered** — the sign and a number — which is lawful only when its owner is named
 *     right beside it and the owner has that number. An owner is a file name before the sign
 *     (a name with a `/` is a path from the root, a bare name is the one file of that name
 *     under `docs/`; a markdown has its numbered headings, an HTML mock-up its section
 *     numbers), or the word for a mock-up, «макет», before the sign or after the number, and
 *     then the number must be in some mock-up of `docs/design/`;
 *  3. **free** — the sign and a word, in no named form: a pointer nothing reads;
 *  4. a **mention** — the sign followed by neither a letter nor a digit — the character itself,
 *     as in a constant, a pattern or a quoted word.
 * Forms 2 without an owner and 3 are refused in `no section sign in the source stands outside
 * a pointer`; a numbered sign whose owner is not found, or has no such number, in `every
 * numbered pointer names a section its document has`. Nothing is counted: there is no floor
 * on the population and no list of the sites that are let through.
 *
 * **How the file reads itself.** The sign is written here only as the constant [S], so that
 * the fixtures can build every form without this file being one of the sites it judges; the
 * KDoc says "the sign". That is the mention form's use, and it replaces an exception list.
 *
 * **What it does not catch**, by the owner standing only right beside the sign: the second
 * number of a range, whether the section says what the comment claims, and the signs inside
 * the papers under `docs/`. The word «макет» resolves weakly: the number is sought in any
 * mock-up. The mock-up numbers are read from two class names of the markup (`sec-num` and
 * `n`); the canary below goes red if the markup changes and they read nothing.
 *
 * **The walk** is [Pointer.sources], the one `DocPointerTest` reads, joined the same way, so
 * a pointer wrapped over a comment line is one pointer. Joining takes no sign out, so the
 * k-th sign of the joined text is the k-th of the file, which gives the line of a finding.
 */
class SectionPointerTest {

    @Test
    fun `the walk reads sources, named pointers and the numbering of the mock-ups`() {
        val sources = Pointer.sources()
        assertTrue(sources.isNotEmpty(), "the walk found no source — every sign would pass for free")
        val verdicts = sources.flatMap { (_, joined) -> scan(joined) }.map { it.verdict }
        assertTrue(verdicts.any { it is Verdict.Named }, "no named pointer was read from the source — the walk reads nothing")
        assertTrue(AppSourceTree.docsFiles().isNotEmpty(), "nothing under docs/ — a numbered pointer could not be judged")
        assertTrue(mockupNumbers().isNotEmpty(), "no section number was read from the mock-ups — the markup has changed")
        assertTrue(verdicts.any { it is Verdict.Lawful }, "no numbered pointer was read as lawful — the owner reader reads nothing")
    }

    @Test
    fun `no section sign in the source stands outside a pointer`() {
        val loose = findings { it is Verdict.NoOwner || it is Verdict.Free }
        assertEquals(
            emptyList(),
            loose,
            "a section sign that no document is named beside, or that no check reads — name the " +
                "heading as `<DOCUMENT>.md` and the sign and the heading, or name the mock-up beside the number",
        )
    }

    @Test
    fun `every numbered pointer names a section its document has`() {
        val dead = findings { it is Verdict.OwnerMissing || it is Verdict.NoSuchNumber }
        assertEquals(emptyList(), dead, "a numbered pointer whose document is missing, ambiguous or without that number")
    }

    @Test
    fun `the reader tells the four forms and the three owners apart`() {
        fun verdict(text: String) = scan(text).single().verdict

        assertTrue(verdict("see ARCHITECTURE.md $S The button ladder.") is Verdict.Named)
        assertTrue(verdict("see `MOTION_SPEC.md` $S Measuring motion.") is Verdict.Named)

        assertTrue(verdict("from docs/design/icon.html ${S}02.") is Verdict.Lawful, "a path from the root")
        assertTrue(verdict("from `icon.html` ${S}02.") is Verdict.Lawful, "a bare file name, in backticks")
        assertTrue(verdict("from icon.html ${S}02–03") is Verdict.Lawful, "a range reads its first number")
        assertTrue(verdict("a name (`docs/specs/2026-08-30-visual-system.md` (${S}4)") is Verdict.Lawful, "a markdown and a bracket")
        assertTrue(verdict("до 16 dp (макет ${S}02)") is Verdict.Lawful, "the word before")
        assertTrue(verdict("по макету ${S}02") is Verdict.Lawful, "the word inflected")
        assertTrue(verdict("в ${S}07 макетов") is Verdict.Lawful, "the word after")

        assertTrue(verdict("числа ${S}4") is Verdict.NoOwner, "no owner beside")
        assertTrue(verdict("(${S}02)") is Verdict.NoOwner, "the zero does not admit a number")
        assertTrue(verdict("в ${S}07 и далее") is Verdict.NoOwner, "the word is not beside")
        assertTrue(verdict("nosuchmockup.html ${S}02") is Verdict.OwnerMissing, "no such file")
        assertTrue(verdict("docs/design/nosuch.html ${S}02") is Verdict.OwnerMissing, "no such path")
        assertTrue(verdict("icon.html ${S}99") is Verdict.NoSuchNumber, "the file has no such number")
        assertTrue(verdict("макет ${S}99") is Verdict.NoSuchNumber, "no mock-up has such a number")

        assertTrue(verdict("see $S The button ladder") is Verdict.Free)
        assertTrue(verdict("see $S\n The button ladder") is Verdict.Free, "across a line end")
        assertTrue(verdict("see $S  7") is Verdict.Free, "a number after two blanks is not a number")

        assertTrue(verdict("the character `$S`") is Verdict.Mention)
        assertTrue(verdict("a \"$S\" in a string") is Verdict.Mention)
        assertTrue(verdict("'$S'") is Verdict.Mention)
    }

    // MARK: - Reading

    private sealed interface Verdict {
        data object Named : Verdict
        data object Mention : Verdict
        data class Lawful(val owner: String) : Verdict
        data object NoOwner : Verdict
        data object Free : Verdict
        data class OwnerMissing(val name: String) : Verdict
        data class NoSuchNumber(val number: String, val owner: String) : Verdict
    }

    /** The [ordinal]-th sign of a text, counted from zero, and what it is. */
    private data class Found(val ordinal: Int, val at: Int, val verdict: Verdict)

    private fun scan(joined: String): List<Found> {
        val named = Pointer.NAMED.findAll(joined).map { it.range.last }.toSet()
        val out = mutableListOf<Found>()
        for (i in joined.indices) {
            if (joined[i] != S[0]) continue
            out += Found(out.size, i, verdict(joined, i, i in named))
        }
        return out
    }

    private fun verdict(joined: String, at: Int, named: Boolean): Verdict {
        if (named) return Verdict.Named
        val after = joined.substring(at + 1)
        val number = NUMBER.find(after)
        if (number != null) {
            val before = joined.substring(maxOf(0, at - WINDOW), at)
            return numbered(before, number.groupValues[1], after.substring(number.range.last + 1))
        }
        val next = after.firstOrNull { !it.isWhitespace() }
        return if (next != null && (next.isLetter() || next.isDigit())) Verdict.Free else Verdict.Mention
    }

    private fun numbered(before: String, number: String, afterNumber: String): Verdict {
        val file = FILE_BEFORE.find(before)?.groupValues?.get(1)
        if (file != null) {
            val owner = ownerFile(file) ?: return Verdict.OwnerMissing(file)
            return if (number in numbersOf(owner)) Verdict.Lawful(file) else Verdict.NoSuchNumber(number, file)
        }
        if (WORD_BEFORE.containsMatchIn(before) || WORD_AFTER.containsMatchIn(afterNumber)) {
            return if (number in mockupNumbers()) Verdict.Lawful(MOCKUPS) else Verdict.NoSuchNumber(number, MOCKUPS)
        }
        return Verdict.NoOwner
    }

    /** The one file [name] means: a path from the root, or the only file of that name under
     * `docs/`; `null` when there is none or more than one. */
    private fun ownerFile(name: String): File? {
        if ('/' in name) return AppSourceTree.file(name).takeIf { it.isFile }
        return AppSourceTree.docsFiles().filter { it.name == name }.singleOrNull()
    }

    private val numbers = mutableMapOf<File, Set<String>>()

    /** The section numbers [file] has: the numbered headings of a markdown outside fences, the
     * `sec-num` and rail numbers of an HTML mock-up; nothing for any other file. */
    private fun numbersOf(file: File): Set<String> = numbers.getOrPut(file) {
        when (file.extension) {
            "md" -> StandingDocuments.walk(file.readText()).mapNotNull { it.heading }
                .mapNotNull { HEADING_NUMBER.find(it)?.groupValues?.get(1) }.toSet()
            "html" -> HTML_NUMBER.findAll(file.readText()).map { it.groupValues[1] }.toSet()
            else -> emptySet()
        }
    }

    private fun mockupNumbers(): Set<String> =
        AppSourceTree.docsFiles().filter { it.extension == "html" && it.parentFile?.name == "design" }
            .flatMap { numbersOf(it) }.toSet()

    /** Every sign of the source whose verdict [wanted] takes, as `path:line — reason: text`. */
    private fun findings(wanted: (Verdict) -> Boolean): List<String> =
        Pointer.sources().flatMap { (path, joined) ->
            val hits = scan(joined).filter { wanted(it.verdict) }
            if (hits.isEmpty()) return@flatMap emptyList()
            val raw = AppSourceTree.file(path).readText()
            val signs = raw.indices.filter { raw[it] == S[0] }
            hits.map { hit ->
                val line = raw.substring(0, signs[hit.ordinal]).count { it == '\n' } + 1
                val context = joined.substring(hit.at, minOf(joined.length, hit.at + 50)).replace('\n', ' ')
                "$path:$line — ${reason(hit.verdict)}: $context"
            }
        }

    private fun reason(verdict: Verdict): String = when (verdict) {
        Verdict.NoOwner -> "no document of the tree is named beside it"
        Verdict.Free -> "a sign in a form nobody reads"
        is Verdict.OwnerMissing -> "the file ${verdict.name} is not found or its name is not unique"
        is Verdict.NoSuchNumber -> "${verdict.owner} has no such number as ${verdict.number}"
        else -> error("$verdict is lawful")
    }

    private companion object {
        const val S = "§"

        const val MOCKUPS = "the mock-ups under docs/design"

        /** How far back from a sign its owner is looked for. */
        const val WINDOW = 300

        /** The number after a sign: one optional blank, then digits and any trailing letters. */
        val NUMBER = Regex("""^[ \t]?(\d+\p{L}*)""")

        /** A file name, then at most a closing backtick, blanks and an opening bracket, at the
         * very end of the text before the sign. */
        val FILE_BEFORE = Regex("""([A-Za-z0-9_./-]+\.(?:md|html))`?[ \t]*\(?$""")

        val WORD_BEFORE = Regex("""(?<!\p{L})макет\p{L}*[ \t]+$""")
        val WORD_AFTER = Regex("""^[ \t]+макет""")

        /** A markdown heading's own leading number: `"7а. …"` gives `7а`. */
        val HEADING_NUMBER = Regex("""^(\d+\p{L}?)\.""")

        /** The section number of a mock-up: the heading span, or the rail's. */
        val HTML_NUMBER = Regex("""<span class="(?:sec-num|n)">([^<]+)</span>""")
    }
}
