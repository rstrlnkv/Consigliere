package me.strlnkv.mafia.app.archive

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import me.strlnkv.mafia.engine.EndingCause
import me.strlnkv.mafia.app.common.FactionWords
import me.strlnkv.mafia.app.common.factionLabel
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.GameEnding
import me.strlnkv.mafia.engine.Phase

/**
 * Words to what the archive knows by structure. Same trick as `night/NightText.kt` and the
 * name cases: the engine knows nothing of language and should not — `EndingCause` names the
 * rule that fired, and the screen picks the phrase, resolved once by the caller into
 * [ArchiveWords] (Task 19, Stage 3) since these are plain functions with no `Context`.
 *
 * The second line's dictionary is exactly five values, one per `WinChecker` outcome plus
 * "the game is not over". There is no sixth, and there should not be one: a phrase with no
 * matching rule is a fact the app invented.
 */

/** The game's second line: why it ended — or why its row will not open. */
fun outcomeLine(outcome: ArchiveOutcome, words: ArchiveWords): String = when (outcome) {
    is ArchiveOutcome.Ended -> causeLine(outcome.ending, words)
    is ArchiveOutcome.Interrupted -> words.interruptedTemplate.format(phasePhrase(outcome.at, words))
    is ArchiveOutcome.Unreadable ->
        if (outcome.recordedByNewerBuild) words.recordedNewerBuild else words.recordUnreadable
}

/**
 * What to do about an unreadable row — a hint, not a button. The row has no delete
 * (`ArchiveEntry.deletable`). The hint follows the cause: a game recorded by a newer build is told to
 * update the app, a record whose events do not read is told its data is still there.
 */
fun unreadableHint(outcome: ArchiveOutcome.Unreadable, words: ArchiveWords): String =
    if (outcome.recordedByNewerBuild) words.hintUpdateApp else words.hintDataIntact

/**
 * The question's title before deletion.
 *
 * **An unfinished game is named unfinished, and that is not pedantry.** "Continue" marks
 * exactly one row in the whole archive, and it is the very game the host will sit back down
 * to after a break. "Delete the game?" on that row would tell the truth and stay silent about
 * the consequence: whoever agrees gets not a missing row in the list, but the end of a game
 * still in progress.
 */
fun deleteTitle(entry: ArchiveEntry, words: ArchiveWords): String =
    if (entry.resumable) words.deleteTitleUnfinished else words.deleteTitle

/**
 * What stands under the title: first which game this is, then what it will cost.
 *
 * The first line is the same words the game is named by in the list. The host called the
 * question from the row and must recognise it there, not check the time from memory.
 *
 * The statistics are named alongside the archive: the game leaves them too, and there is
 * nowhere else to learn that from the word "delete".
 */
fun deleteBody(entry: ArchiveEntry, zone: ZoneId, words: ArchiveWords, factionWords: FactionWords): List<String> = buildList {
    add("${gameLine(entry, zone, words, factionWords)} · ${outcomeLine(entry.outcome, words)}")
    if (entry.resumable) {
        add(words.deleteUnfinishedNote)
    }
    add(words.deleteFinalNote)
}

/**
 * `TABLE_CLEARED` says **"no mafia left"**, not "the blacks".
 *
 * This is a line about one particular game, not the name of a group on a game screen, and
 * the cause of a game's end is not named by a colour ([[how-the-words-are-chosen#One fact has one name, and a verdict is not a colour]]):
 * the host must not hold "no mafia left" in the main flow and "the blacks" in the archive. The
 * argument is stronger still by arithmetic: the colour dictionary does not cover the domain —
 * a neutral has no colour at all, and `LAST_NEUTRAL` right next to it already speaks as an
 * outcome.
 */
private fun causeLine(ending: GameEnding, words: ArchiveWords): String = when (ending.cause) {
    EndingCause.PARITY -> words.causeParityTemplate.format(phasePhrase(ending.at, words))
    EndingCause.TABLE_CLEARED -> words.causeTableCleared
    EndingCause.LAST_NEUTRAL -> words.causeLastNeutral
    EndingCause.NO_ONE_ALIVE -> words.causeNoOneAlive
}

/**
 * The first line: who won, when it started and how many played.
 *
 * **The winner is named in one word, not a phrase** — and the earlier argument against a
 * phrase is not overturned by this, only sharpened. The argument was: "the mafia won",
 * repeated down the whole archive, has to be read, while three diamonds in a row are seen
 * without reading. That is true precisely of a phrase: long, it turns into texture and eats
 * the start of the line, where the time stands.
 *
 * One word behaves differently. "Black" stands first, lines up in a column and reads with
 * the same glance as the mark — while the mark stays put and still holds the anchor for that
 * glance. A word is needed where the mark is not enough: an unreadable row has no mark at
 * all, and a draw's mark is silent.
 */
fun gameLine(entry: ArchiveEntry, zone: ZoneId, words: ArchiveWords, factionWords: FactionWords): String {
    // A winner exists only for a finished game: an interrupted one has none at all, a draw
    // has none for anyone, and an unreadable one cannot be told apart.
    val winner = (entry.outcome as? ArchiveOutcome.Ended)?.ending?.winner?.let { factionLabel(it, factionWords) }
    val tail = "${timeText(entry.startedAt, zone, words.locale)} · ${playersText(entry.playerCount, words)}"
    return if (winner == null) tail else "$winner · $tail"
}

/**
 * Who won, in words. The faction mark's caption in the archive row and the game card's line.
 *
 * An unfinished game has no winner at all — the archive was built for it; `null` here means
 * a draw: no one left alive, the game was played, and no one won.
 */
fun winnerText(winner: Faction?, words: ArchiveWords): String = when (winner) {
    Faction.RED -> words.winnerRed
    Faction.BLACK -> words.winnerBlack
    Faction.NEUTRAL -> words.winnerNeutral
    null -> words.draw
}

/**
 * The faction mark's caption in the row — the one TalkBack reads aloud.
 *
 * A game with no winner has no mark, but it does have a caption: a row whose mark slot is
 * silent would read aloud as if nothing were known about its outcome. The words here are
 * short and about the whole row — the detail lives in the second line, and the mark has no
 * reason to repeat it.
 */
fun markLabel(outcome: ArchiveOutcome, words: ArchiveWords): String = when (outcome) {
    is ArchiveOutcome.Ended -> winnerText(outcome.ending.winner, words)
    is ArchiveOutcome.Interrupted -> words.markUnfinished
    is ArchiveOutcome.Unreadable -> words.markUnreadable
}

fun playersText(count: Int, words: ArchiveWords): String = words.playerCount(count)

fun timeText(startedAt: Long, zone: ZoneId, locale: Locale): String =
    time(locale).format(Instant.ofEpochMilli(startedAt).atZone(zone))

/**
 * The counter at the top. Unreadable games are named right in it: silently not counting them
 * would make the counter say 31 while 30 are visible, and no one would learn where a game went.
 */
fun archiveCount(total: Int, unreadable: Int, words: ArchiveWords): String {
    val games = words.gameCount(total)
    return when {
        unreadable == 0 -> games
        unreadable == 1 -> words.oneUnreadableTemplate.format(games)
        else -> "$games · ${words.unreadableCount(unreadable)}"
    }
}

/**
 * The game card's counters — its own line, not sharing one with the end cause.
 *
 * The cause and the numbers answer different questions, and glued into one line the numbers
 * crowd out precisely the cause: a design session already caught a card where "night 4"
 * pushed out "parity on the fourth night".
 */
fun cardCounters(seats: Int, nights: Int, events: Int, words: ArchiveWords): String = listOf(
    words.seatCount(seats),
    words.nightCount(nights),
    words.eventCount(events),
).joinToString(" · ")

/**
 * "3 votes" — in a voting round and in the city's refusal to vote.
 *
 * Its only caller, [voteDayPhase] in `GameCard.kt`, is shared with `night/NightBoard.kt`'s
 * "Votes" segment (Task 19, Stage 3, part B): both sides pass the same [ArchiveWords] they
 * already resolve for the rest of the day/vote phase, so this function needed no signature
 * change beyond the words parameter itself.
 */
fun votesText(count: Int, words: ArchiveWords): String = words.voteCount(count)

/**
 * An evening's heading in the list: when it was and how many games were played then.
 *
 * The count stands here, not on the game's own line, because the evening is the unit the
 * host remembers his history by: mafia is played in evenings of three or four games, and
 * "31 games" in a header does not answer that question.
 */
fun eveningHeading(date: LocalDate, today: LocalDate, games: Int, words: ArchiveWords): String =
    "${eveningTitle(date, today, words)} · ${words.gameCount(games)}"

/**
 * The heading alone, with no count.
 *
 * [today] is the evening under way right now, not the calendar's "today" — [words.today] and
 * [words.yesterday] (Task 19, Stage 3) are this function's own pair, sentence-initial; the
 * overload below takes the pair as plain strings so `stats/StatsText.kt`'s `lastCalledText`
 * can pass the mid-sentence pair its own [me.strlnkv.mafia.app.stats.StatsWords] resolves,
 * defined here first (`ArchitectureTest.kt`: a word lives where it was first written) and borrowed back
 * without either screen lower-casing the other's word.
 */
fun eveningTitle(date: LocalDate, today: LocalDate, words: ArchiveWords): String =
    eveningTitle(date, today, words.today, words.yesterday, words.locale)

/**
 * [eveningTitle]'s calendar-date fallback and its caller-supplied "today"/"yesterday" pair —
 * shared so a lower-case mid-sentence use does not have to derive its words from the
 * sentence-initial ones by calling `.lowercase()`, which is a Russian-only assumption: Russian
 * capitalises the sentence-initial word and not the mid-sentence one, a distinction English does
 * not need to make the same way, so each caller resolves its own pair of words and passes both
 * here.
 */
fun eveningTitle(
    date: LocalDate,
    today: LocalDate,
    todayWord: String,
    yesterdayWord: String,
    locale: Locale,
): String = when (date) {
    today -> todayWord
    today.minusDays(1) -> yesterdayWord
    else -> if (date.year == today.year) day(locale).format(date) else dayWithYear(locale).format(date)
}

/**
 * Where the game stood: "on the fourth night", "on the second day".
 *
 * The day and the vote are named alike: the vote is part of the day, and a separate phrase
 * for it would add nothing to a one-line caption.
 */
private fun phasePhrase(phase: Phase, words: ArchiveWords): String = when (phase) {
    Phase.Setup -> words.phaseSetup
    Phase.RoleAssignment -> words.phaseRoleAssignment
    is Phase.Night -> words.atNightTemplate.format(nightOrdinal(phase.n, words))
    is Phase.Day -> words.atDayTemplate.format(dayOrdinal(phase.n, words))
    Phase.Finished -> words.phaseFinished
}

private fun nightOrdinal(n: Int, words: ArchiveWords): String =
    words.nightOrdinals.getOrElse(n - 1) { words.nightOrdinalOverflowTemplate.format(n) }

/** The Russian preposition lives in [ArchiveWords.dayOrdinals] itself — see its KDoc. */
private fun dayOrdinal(n: Int, words: ArchiveWords): String =
    words.dayOrdinals.getOrElse(n - 1) { words.dayOrdinalOverflowTemplate.format(n) }

/**
 * The three calendar formatters, built per call from the language handed in rather than held as
 * three module-level constants built from a language this file chose.
 *
 * They were constants with a hard-coded Russian locale, and a locale is not a constant: the
 * resources may resolve to either pack, and a formatter that ignores that answers in a language
 * no word around it is written in. The locale comes from `common/ResourceLanguage.kt`'s
 * `resourceLocale()` — the pack's own — and is passed explicitly at every call, with no default
 * argument, because which language a caller is drawing is exactly what a default cannot know.
 *
 * Building rather than caching is measured, not assumed: `ofPattern` plus a `format` costs
 * about 120 ns warm on the JVM, against thirty rows of an archive list drawn once.
 */
private fun time(locale: Locale): DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", locale)

private fun day(locale: Locale): DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM", locale)

private fun dayWithYear(locale: Locale): DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", locale)
