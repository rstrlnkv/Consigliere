package me.strlnkv.mafia.app.settings

import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.common.REASON_LENGTH_CAP
import me.strlnkv.mafia.data.DataImport
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The import result line the host reads is **one line, and no longer than the app's own frame
 * plus one capped value per slot** — however long, however many-lined, and in whatever language
 * the file he picked was written (Task 19, Stage 5, part B, repair round, tester's confirmation
 * round).
 *
 * `RefusalWrapperTest` requires a caught failure to go through `reasonOf(`; that is the source
 * saying who calls the door. This file is the behaviour on the other side of it, and it is the
 * half `RefusalWrapperTest` cannot have: the values under test are not chosen by this app at
 * all. Every one of them — a `SerializationException`'s message (kotlinx.serialization inlines
 * the failing document into it), a player's name, a game id, a role id, the ids a duplicate
 * names — is a field of the file the host picked, written by whoever wrote that file. An
 * imported file is the one input to this program nobody in the tree authored, and until the
 * repair round it reached `SettingsActivity`'s note verbatim and unbounded.
 *
 * **Both languages, and every one of the six shapes, through the real `importProblemText` and
 * the real string pack.** Both languages because the six new templates are multi-slot and
 * `RefusalWrapperTest`'s third rule follows only the single-argument `Template.format(reasonOf(`
 * shape — the gap the engineer named himself. A Russian template that lost its `%2$s` would
 * swallow the reason silently, and the assertions below go red on that as surely as on an
 * uncapped one, because what they require is that the value arrive **whole up to the cap** and
 * not merely that it be short.
 *
 * **Nothing here writes `200`.** The cap is read from its own declaration,
 * [REASON_LENGTH_CAP] — a number written again in a check is a check that reddens on a lawful
 * edit and says nothing when the cap is deleted. And the assertion is `== REASON_LENGTH_CAP`
 * rather than `<=`: `<=` passes when the value never arrives at all, which is the other way a
 * template can be wrong.
 */
class ImportProblemCapTest {

    /**
     * A character that stands for "text the file's author chose", counted by its longest
     * unbroken run in the result. A run and not a length, because the frame around it is the
     * app's own words and their length is not this check's business; a run measures exactly the
     * foreign stretch and nothing else.
     */
    private val mark = 'x'

    /** Longer than the cap by enough that a cap off by a few characters is still caught. */
    private val overlong = mark.toString().repeat(REASON_LENGTH_CAP * 2 + 7)

    /** The same value as a block: what a multi-line refusal or a hand-typed name looks like. */
    private val manyLined = "over\r\n\n  under"
    private val oneLined = "over under"

    /**
     * Whatever a two-slot shape's *other* slot holds while one slot is under test: a value
     * short enough never to be capped, and written in digits, so no assertion below can mistake
     * this file's own filler for a word the program put there.
     */
    private val filler = "0"

    /**
     * Every shape of "the file's author left this field empty" — the set is a type fact
     * ([String.isNotBlank]) and not a value one, so a check written against `""` alone would
     * miss the two below it, exactly as `?:` missed `""` for a `null`-checked message.
     */
    private val blanks = listOf("" to "empty", " " to "one space", "\n\n" to "two line breaks")

    private val languages = listOf(
        "ru" to russianExportImportWords(),
        "en" to englishExportImportWords(),
    )

    @Test
    fun `a refusal longer than the cap reaches the host capped, whole and on one line`() {
        for ((language, words) in languages) {
            for (problem in withCause(RuntimeException(overlong))) {
                val shown = shownToHost(problem, words)
                assertEquals(
                    REASON_LENGTH_CAP,
                    longestRun(shown),
                    "$language, ${nameOf(problem)}: the caught refusal must arrive whole up to " +
                        "REASON_LENGTH_CAP and stop there — \"$shown\"",
                )
            }
            for (problem in withCause(RuntimeException(manyLined))) {
                val shown = shownToHost(problem, words)
                assertEquals(
                    1,
                    shown.lines().size,
                    "$language, ${nameOf(problem)}: a refusal written over several lines must " +
                        "reach the host as one — \"$shown\"",
                )
                assertTrue(
                    oneLined in shown,
                    "$language, ${nameOf(problem)}: collapsing the lines must keep the words and " +
                        "put one space where the break was — \"$shown\"",
                )
            }
        }
    }

    @Test
    fun `a record's own id or name longer than the cap reaches the host capped, whole and on one line`() {
        for ((language, words) in languages) {
            for (problem in withField(overlong)) {
                val shown = shownToHost(problem, words)
                assertEquals(
                    REASON_LENGTH_CAP,
                    longestRun(shown),
                    "$language, ${nameOf(problem)}: the record's own identifier is the file " +
                        "author's text too and must be capped by the same number — \"$shown\"",
                )
            }
            for (problem in withField(manyLined)) {
                val shown = shownToHost(problem, words)
                assertEquals(
                    1,
                    shown.lines().size,
                    "$language, ${nameOf(problem)}: an identifier written over several lines must " +
                        "reach the host as one — \"$shown\"",
                )
                assertTrue(
                    oneLined in shown,
                    "$language, ${nameOf(problem)}: collapsing the lines must keep the words and " +
                        "put one space where the break was — \"$shown\"",
                )
            }
        }
    }

    /**
     * Every [DataImport.ImportProblem] shape that carries a value the file's author chose is
     * driven above — read from `:data`'s own declarations and not from a list kept here, so a
     * seventh shape carrying a seventh foreign field is red on the day it is declared rather
     * than on the day somebody remembers this file.
     *
     * The two exempt shapes are named with the reason each is exempt, and they are the whole of
     * the exemption: `NewerVersion` carries an `Int`, which has no length to cap, and nothing
     * else here is exempt at all.
     */
    @Test
    fun `every import problem shape that carries the file's own text is driven here`() {
        val declared = SUBTYPE.findAll(AppSourceTree.file(DATA_IMPORT).readText())
            .map { it.groupValues[1] }
            .toList()
        assertTrue(
            declared.isNotEmpty(),
            "no `data class … : ImportProblem()` found in $DATA_IMPORT — this check is looking " +
                "at nothing and would be green over a shape that never reached it",
        )
        val driven = (withCause(RuntimeException("any")) + withField("any")).map(::nameOf).toSet()
        assertEquals(
            emptyList(),
            declared.filterNot { it in driven || it in NO_FOREIGN_TEXT },
            "an ImportProblem shape carries a value chosen by the imported file's author and is " +
                "not driven by this check; add it above or name it in NO_FOREIGN_TEXT with its reason",
        )
    }

    /**
     * `:data`'s `erasuresIn` (pinned in `AnExportComesBackTest`) decides which
     * [DataImport.ImportProblem.WouldOnlyErase] is checked, and named, first when a file would
     * erase two kinds at once; that ordering says nothing to the host unless the screen also
     * reads only the first one. `SettingsActivity.kt:315` does — `report.problems.firstOrNull()`
     * — but nothing before this test held that it must stay that call: `lastOrNull()`, a sort,
     * or a filter on the same list would leave every check in this file and in
     * `AnExportComesBackTest` green while telling the host about a different problem than the
     * one `erasuresIn`'s order put first (tester's confirmation round).
     *
     * Anchored on the call `report.problems.firstOrNull()` and not on the bare name
     * `firstOrNull` — a bare name has superstrings, and this same file's own
     * `.filterNot { it in driven }`-style code a few lines up shows how easily an unrelated use
     * would keep a bare-name check green over a switched call (the rule against
     * anchoring on a bare name, [[how-the-checking-is-arranged#What makes a check]]).
     */
    @Test
    fun `the screen reads report's own first import problem`() {
        val source = AppSourceTree.stripComments(AppSourceTree.file(SETTINGS_ACTIVITY).readText())
        assertTrue(
            "report.problems.firstOrNull()" in source,
            "$SETTINGS_ACTIVITY must call report.problems.firstOrNull() — the order erasuresIn " +
                "checks its three kinds in only reaches the host through this one call",
        )
    }

    /**
     * A slot the imported file left **blank** — `""`, `" "`, `"\n\n"` — reaches the host as the
     * app's own word for "nothing was written there" and never as a sentence that stops at its
     * own punctuation (Task 19, Stage 5, part B, tester's confirmation round, K1).
     *
     * `reasonOf` learned this for a caught `Throwable`'s message in the round before; every
     * other foreign value — `DuplicateId.ids`, `UnknownGender.playerName`, `UnknownGender
     * .gender`, `BrokenGame.gameId`, `BrokenRole.roleId` — reaches text through
     * `cappedForDisplay` instead, and blankness is a property of the *type* and not of one
     * value, so the whole family is driven here rather than the one field it was first seen in.
     *
     * **Two assertions, because neither alone is the rule.** Every template in both packs ends
     * in its last slot, so a blank value in the *last* slot leaves the line ending at a colon —
     * that is what `trimEnd().last().isLetterOrDigit()` catches, and it is the thing a host
     * actually sees. A blank value in a *leading* slot (`UnknownGender.playerName`) leaves a
     * well-formed ending and an empty hole in the middle, which only the presence of
     * `settings_import_value_blank` catches. Both, or the check passes on half its own family.
     *
     * Nothing here pins a sentence: what is required is that the word resolved from the pack
     * under test appears, whichever pack that is, so a lawful edit to either wording stays green.
     */
    @Test
    fun `a value the file left blank reaches the host as a word and not as a sentence stopping at its own punctuation`() {
        everyForeignSlotIsDriven()
        for ((language, words) in languages) {
            for ((blank, shape) in blanks) {
                for (problem in withField(blank)) {
                    val shown = shownToHost(problem, words)
                    assertTrue(
                        words.importValueBlank in shown,
                        "$language, ${nameOf(problem)}, $shape: a field the file's author left " +
                            "blank must reach the host as settings_import_value_blank and not as " +
                            "a hole in the sentence — \"$shown\"",
                    )
                    assertTrue(
                        shown.trimEnd().last().isLetterOrDigit(),
                        "$language, ${nameOf(problem)}, $shape: the line must end in a word and " +
                            "not at the punctuation that introduces a value which never came — " +
                            "\"$shown\"",
                    )
                }
            }
        }
    }

    /**
     * [withField]'s canary: one entry per `String` (or `List<String>`) field `:data`'s own
     * declarations give an `ImportProblem`, counted from the source rather than listed here.
     *
     * The registry test above works by shape and cannot see a *second* foreign field added to a
     * shape already driven — which is exactly what `UnknownGender.gender` was in this round: a
     * new slot on a shape the list already named. Called from the check that needs it rather
     * than standing as a test of its own, because on its own it is a statement about a fixture.
     */
    private fun everyForeignSlotIsDriven() {
        val source = AppSourceTree.file(DATA_IMPORT).readText()
        val declared = SUBTYPE_FIELDS.findAll(source).associate { subtype ->
            subtype.groupValues[1] to FOREIGN_SLOT.findAll(subtype.groupValues[2]).count()
        }
        assertTrue(
            declared.isNotEmpty(),
            "no `data class … : ImportProblem()` found in $DATA_IMPORT — the slot count below " +
                "would be a comparison of two empty maps and green over everything",
        )
        assertEquals(
            declared.filterValues { it > 0 },
            withField("any").groupingBy(::nameOf).eachCount(),
            "each field of an ImportProblem typed String or List<String> is a value the imported " +
                "file's author wrote, and withField must drive one variant per such field",
        )
    }

    /**
     * A Russian host reads the import line in Russian, whatever the file he picked was written
     * in — no word of it comes from `:data` (Task 19, Stage 5, part B, tester's confirmation
     * round, K2).
     *
     * `UnknownGender` used to carry an `IllegalArgumentException` `:data` invented for the
     * occasion, with an English sentence inside it; the repair made the gender value plain data,
     * so the only English that could reach a Russian screen is English somebody puts back into
     * what a problem carries. The check is structural and drives the whole family rather than
     * the one shape repaired: every foreign value handed in here is written in digits, so **any**
     * run of Latin letters in the result came from the program and not from the file, and the
     * Russian pack contributes none. It pins no sentence — both halves survive any lawful
     * rewording of `values-ru`.
     */
    @Test
    fun `no English word from data reaches the Russian host through an import problem`() {
        val words = russianExportImportWords()
        val foreign = "1234567"
        for (problem in withField(foreign) + withCause(RuntimeException(foreign))) {
            val shown = shownToHost(problem, words)
            assertTrue(
                foreign in shown,
                "${nameOf(problem)}: the file's own value must reach the host whole — \"$shown\"",
            )
            assertEquals(
                emptyList(),
                LATIN_RUN.findAll(shown).map { it.value }.toList(),
                "${nameOf(problem)}: the Russian host's import line is built from values-ru and " +
                    "from the file's own text, and the file wrote no Latin letter here, so every " +
                    "run below was put there by the program — \"$shown\"",
            )
        }
    }

    /** The line `SettingsActivity`'s import note actually holds: the frame around the problem. */
    private fun shownToHost(problem: DataImport.ImportProblem, words: ExportImportWords): String =
        words.importFailedTemplate.format(importProblemText(problem, words))

    /**
     * Every shape whose foreign text is a caught [Throwable]'s own message. `UnknownGender`
     * moved out of this list (Task 19, Stage 5, part B, tester's confirmation round): it no
     * longer carries a [Throwable] at all, so a caught cause's own message is not a value it
     * has left to be capped by.
     */
    private fun withCause(cause: Throwable) = listOf(
        DataImport.ImportProblem.Unreadable(cause),
        DataImport.ImportProblem.BrokenGame(filler, cause),
        DataImport.ImportProblem.BrokenRole(filler, cause),
    )

    /**
     * Every *slot* whose foreign text is a plain field of the file — a name, an id, a list of
     * ids, or (`UnknownGender`, moved here in the same round) the gender value itself.
     *
     * One entry per slot and not per shape: `UnknownGender` carries two fields the file's
     * author wrote, and a list by shape would have driven the first and left the second to be
     * discovered by a host. [everyForeignSlotIsDriven] counts the slots in `:data`'s own
     * declarations and requires exactly this many entries, so a seventh field is red here on
     * the day it is declared.
     *
     * Every sibling slot holds [filler] — short enough never to be capped, and holding no
     * Latin letter, which is what lets the Russian check below read a Latin run in the result
     * as "this came from the program".
     */
    private fun withField(text: String) = listOf(
        DataImport.ImportProblem.DuplicateId(DataImport.RowKind.PLAYER, listOf(text)),
        DataImport.ImportProblem.UnknownGender(text, filler),
        DataImport.ImportProblem.UnknownGender(filler, text),
        DataImport.ImportProblem.BrokenGame(text, RuntimeException(filler)),
        DataImport.ImportProblem.BrokenRole(text, RuntimeException(filler)),
    )

    /**
     * The shape's own name, by an exhaustive `when` — the compiler is the registry here, so a
     * seventh subtype stops this file from compiling rather than passing over it.
     */
    private fun nameOf(problem: DataImport.ImportProblem): String = when (problem) {
        is DataImport.ImportProblem.Unreadable -> "Unreadable"
        is DataImport.ImportProblem.NewerVersion -> "NewerVersion"
        is DataImport.ImportProblem.DuplicateId -> "DuplicateId"
        is DataImport.ImportProblem.NothingToRestore -> "NothingToRestore"
        is DataImport.ImportProblem.WouldOnlyErase -> "WouldOnlyErase"
        is DataImport.ImportProblem.UnknownGender -> "UnknownGender"
        is DataImport.ImportProblem.BrokenGame -> "BrokenGame"
        is DataImport.ImportProblem.BrokenRole -> "BrokenRole"
    }

    /** The longest unbroken run of [mark] in [text]. */
    private fun longestRun(text: String): Int {
        var best = 0
        var run = 0
        for (letter in text) {
            run = if (letter == mark) run + 1 else 0
            if (run > best) best = run
        }
        return best
    }

    private companion object {
        const val DATA_IMPORT = "data/src/main/kotlin/me/strlnkv/mafia/data/DataImport.kt"

        /** Where the host's own read of [DataImport.Report.problems] lives. */
        const val SETTINGS_ACTIVITY = "app/src/main/kotlin/me/strlnkv/mafia/app/settings/SettingsActivity.kt"

        /** `data class <Name>(…) : ImportProblem()` — the sealed class's own variants. */
        val SUBTYPE = Regex("""\bdata class (\w+)\s*\([^)]*\)\s*:\s*ImportProblem\(\)""")

        /** [SUBTYPE] keeping the parameter list as well — the slots, not only the shapes. */
        val SUBTYPE_FIELDS = Regex("""\bdata class (\w+)\s*\(([^)]*)\)\s*:\s*ImportProblem\(\)""")

        /**
         * One parameter of a subtype holding text the imported file's author wrote. A
         * `RowKind` is this app's own type, an `Int` has no length and a `Throwable` is
         * `reasonOf`'s ground, not `cappedForDisplay`'s.
         */
        val FOREIGN_SLOT = Regex(""":\s*(?:List<String>|String)(?![\w<])""")

        /** Any unbroken run of Latin letters — a word no Russian resource and no digits-only
         * fixture below could have produced. */
        val LATIN_RUN = Regex("[A-Za-z]+")

        /**
         * Shapes carrying nothing the file's author chose the length of. `WouldOnlyErase`
         * carries a `RowKind` (this app's own type) and an `Int` (the phone's own count,
         * never the file's) — same reason as `NewerVersion`. `NothingToRestore` carries no
         * field at all and is a `data object`, so [SUBTYPE] never matches it and it never
         * reaches `declared` in the first place.
         */
        val NO_FOREIGN_TEXT = setOf("NewerVersion", "WouldOnlyErase")
    }
}
