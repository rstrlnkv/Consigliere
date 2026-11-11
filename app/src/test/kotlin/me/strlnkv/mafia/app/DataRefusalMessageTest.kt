package me.strlnkv.mafia.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import me.strlnkv.mafia.app.archive.ArchiveEntry
import me.strlnkv.mafia.app.archive.ArchiveOutcome
import me.strlnkv.mafia.app.archive.ArchiveViewModel
import me.strlnkv.mafia.app.archive.testArchiveWords
import me.strlnkv.mafia.app.club.ClubViewModel
import me.strlnkv.mafia.app.common.GenderedPhrase
import me.strlnkv.mafia.app.common.testFactionWords
import me.strlnkv.mafia.app.main.MainViewModel
import me.strlnkv.mafia.app.night.testNightWords
import me.strlnkv.mafia.app.over.SeatFateWords
import me.strlnkv.mafia.app.stats.StatsViewModel
import me.strlnkv.mafia.data.ArchivedGame
import me.strlnkv.mafia.data.ClubPlayer
import me.strlnkv.mafia.data.GameArchive
import me.strlnkv.mafia.data.Gender
import me.strlnkv.mafia.data.PlayerRepository
import me.strlnkv.mafia.engine.Game
import me.strlnkv.mafia.engine.GameEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/**
 * `RefusalWrapperTest` reads the source; this file drives the real `:data` seam, the one
 * `RefusalWrapperTest`'s own doc comment says it does not re-derive (Task 19, Stage 5, part B).
 *
 * One decision, both halves of it here, because they are the same decision: a `:data` refusal
 * the type permits must never reach the host as a frame with nothing in it. `Throwable.message`
 * is `String?`, and nothing narrows it further — `GameArchive.load`/`loadEvents` name
 * `IllegalArgumentException` and `SerializationException` (which *is* one) in their own
 * contract, `PlayerRepository.add`/`edit` the first, and none of those types constrains the
 * message to exist or to hold a letter. So three instances are legal at exactly the same door:
 *
 * - `null` — the second round's finding: `ArchiveViewModel.resume`/`.open` showed the host the
 *   literal word "null" where `ClubViewModel.add` already had a fallback;
 * - `""` and `" "` — its brother, found the same way in the fourth round: `?:` tests for null
 *   and not for blankness, so a refusal carrying either was formatted into the template as
 *   itself and the host read a sentence that stopped at its own colon.
 *
 * The file sits one package up from any of the screens it drives, because it is a check about
 * a group and belongs to the group [[how-the-checking-is-arranged#What makes a check]]: the group is every view model that frames a
 * `:data` refusal, and it spans `…app.club`, `…app.stats`, `…app.archive` and `…app.main`.
 *
 * **The assertion is structural, not a sentence.** Each view model is handed [FALLBACK] as its
 * "unknown reason" word, and what is required of `state.error` is that [FALLBACK] is *in* it —
 * the fallback was reached and reached the host. Nothing here pins the template, the wording or
 * the shape of the frame around it: a lawful edit to any of those leaves this green, while a
 * fallback that stops being reached, or one that is reached and says nothing, goes red at every
 * site at once.
 */
class DataRefusalMessageTest {

    /**
     * A `PlayerRepository` refusing with exactly [message] — `null`, `""` and `" "` are the
     * three instances its own contract permits, and it is the doubles and not the check that
     * change between the two halves below.
     */
    private class RefusingRepository(private val message: String?) : PlayerRepository {
        override fun observeAll(): Flow<List<ClubPlayer>> = flow { throw IllegalArgumentException(message) }
        override fun observeActive(): Flow<List<ClubPlayer>> = MutableStateFlow(emptyList())

        override suspend fun add(
            name: String,
            shortName: String,
            accusative: String,
            surname: String,
            gender: Gender?,
        ): ClubPlayer = throw IllegalArgumentException(message)

        override suspend fun edit(
            id: String,
            name: String,
            shortName: String,
            accusative: String,
            surname: String,
            gender: Gender?,
        ): Unit = throw IllegalArgumentException(message)

        override suspend fun retire(id: String) = Unit
        override suspend fun unretire(id: String) = Unit
        override suspend fun delete(id: String) = Unit
    }

    /** A club that answers, so a check aimed at the archive's own refusal reaches it. */
    private class EmptyRepository : PlayerRepository {
        override fun observeAll(): Flow<List<ClubPlayer>> = MutableStateFlow(emptyList())
        override fun observeActive(): Flow<List<ClubPlayer>> = MutableStateFlow(emptyList())

        override suspend fun add(
            name: String,
            shortName: String,
            accusative: String,
            surname: String,
            gender: Gender?,
        ): ClubPlayer = throw IllegalStateException("not called")

        override suspend fun edit(
            id: String,
            name: String,
            shortName: String,
            accusative: String,
            surname: String,
            gender: Gender?,
        ): Unit = throw IllegalStateException("not called")

        override suspend fun retire(id: String) = Unit
        override suspend fun unretire(id: String) = Unit
        override suspend fun delete(id: String) = Unit
    }

    /**
     * A `GameArchive` refusing exactly as its own contract allows, with [message] for a message.
     * `unfinished` answers with a record `MainViewModel.refresh` will then try to read, which is
     * how that screen's own catch is reached at all.
     */
    private class RefusingArchive(private val message: String?) : GameArchive {
        override fun observeAll(): Flow<List<ArchivedGame>> = flow { throw IllegalArgumentException(message) }
        override suspend fun create(id: String, startedAt: Long, game: Game?) = Unit
        override suspend fun save(id: String, game: Game, finishedAt: Long?) = Unit
        override suspend fun load(id: String): Game? = throw IllegalArgumentException(message)
        override suspend fun loadEvents(id: String): List<GameEvent>? = throw IllegalArgumentException(message)
        override suspend fun unfinished(): ArchivedGame? = ArchivedGame(
            id = "g1",
            startedAt = 0L,
            finishedAt = null,
            playerCount = 10,
            winner = null,
            readable = true,
        )
        override suspend fun delete(id: String) = Unit
    }

    private val fateWords = GenderedPhrase("m", "f", "n").let { phrase ->
        SeatFateWords(phrase, phrase, phrase, phrase, phrase, phrase)
    }

    private val entry = ArchiveEntry(
        id = "g1",
        startedAt = 0L,
        playerCount = 0,
        finished = false,
        outcome = ArchiveOutcome.Unreadable(recordedByNewerBuild = false),
    )

    private fun archiveViewModel(message: String?) = ArchiveViewModel(
        archive = RefusingArchive(message),
        players = EmptyRepository(),
        words = testArchiveWords().copy(
            readFailedTemplate = "archive read failed: %1\$s",
            refusalReasonUnknown = FALLBACK,
        ),
        fateWords = fateWords,
        nightWords = testNightWords(),
        factionWords = testFactionWords(),
    )

    /**
     * Every view model that frames a `:data` refusal, each driven to the one state where it
     * frames one, keyed by the site that did the framing. Both halves below call this with a
     * different message and make the same demand of the answer — the two are one check with two
     * sets of doubles, not two checks.
     */
    private suspend fun shownBy(message: String?): Map<String, String> {
        val shown = linkedMapOf<String, String>()

        val club = ClubViewModel(
            RefusingRepository(message),
            RefusingArchive(message),
            "player save failed: %1\$s",
            FALLBACK,
        )
        club.add("x")
        shown["ClubViewModel.add"] = assertNotNull(club.state.value.error, "ClubViewModel.add showed nothing")

        val editing = ClubViewModel(
            RefusingRepository(message),
            RefusingArchive(message),
            "player save failed: %1\$s",
            FALLBACK,
        )
        editing.edit("id", "x", "", "", "", null)
        shown["ClubViewModel.edit"] = assertNotNull(editing.state.value.error, "ClubViewModel.edit showed nothing")

        val statsOnTheClub = StatsViewModel(
            RefusingArchive(message),
            RefusingRepository(message),
            "club read failed: %1\$s",
            "archive read failed: %1\$s",
            FALLBACK,
            background = Dispatchers.Unconfined,
        )
        statsOnTheClub.refresh()
        shown["StatsViewModel.refresh (club)"] =
            assertNotNull(statsOnTheClub.state.value.error, "StatsViewModel showed nothing for the club")

        val statsOnTheArchive = StatsViewModel(
            RefusingArchive(message),
            EmptyRepository(),
            "club read failed: %1\$s",
            "archive read failed: %1\$s",
            FALLBACK,
            background = Dispatchers.Unconfined,
        )
        statsOnTheArchive.refresh()
        shown["StatsViewModel.refresh (archive)"] =
            assertNotNull(statsOnTheArchive.state.value.error, "StatsViewModel showed nothing for the archive")

        val resuming = archiveViewModel(message)
        resuming.resume("g1")
        shown["ArchiveViewModel.resume"] =
            assertNotNull(resuming.state.value.error, "ArchiveViewModel.resume showed nothing")

        val opening = archiveViewModel(message)
        opening.open(entry)
        shown["ArchiveViewModel.open"] =
            assertNotNull(opening.state.value.error, "ArchiveViewModel.open showed nothing")

        val main = MainViewModel(RefusingArchive(message), "unreadable", "unreadable: %1\$s", FALLBACK)
        main.refresh()
        shown["MainViewModel.refresh"] =
            assertNotNull(main.state.value.error, "MainViewModel.refresh showed nothing")

        return shown
    }

    /**
     * The reason word each view model is handed, and the whole of what is asserted about what
     * the host reads. A site that offends is reported with its own text, so the red says which
     * screen and what stood on it.
     */
    private fun assertFellBackEverywhere(shown: Map<String, String>, shape: String) {
        assertEquals(
            emptyList(),
            shown.filterValues { FALLBACK !in it }.map { "${it.key} -> \"${it.value}\"" },
            "a display site did not fall back to its own reason word where the refusal's message " +
                "is $shape, " +
                "so the host reads a frame with nothing in it",
        )
    }

    @Test
    fun `a data refusal with no message at all reaches the host as the fallback reason`() = runTest {
        assertFellBackEverywhere(shownBy(null), "null")
    }

    @Test
    fun `a data refusal whose message is blank reaches the host as the fallback reason`() = runTest {
        assertFellBackEverywhere(shownBy(""), "empty")
        assertFellBackEverywhere(shownBy(" "), "only whitespace")
    }

    private companion object {
        /**
         * Not a word any resource holds: the check must be about this string arriving on screen
         * and not about today's Russian for "unknown reason", which is `:app`'s own business and
         * may be edited without this file noticing.
         */
        const val FALLBACK = "fallback-reason-sentinel"
    }
}
