package me.strlnkv.mafia.app

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import me.strlnkv.mafia.app.deal.DealUiState
import me.strlnkv.mafia.app.roles.AbilityDraft
import me.strlnkv.mafia.app.roles.RoleDraft
import me.strlnkv.mafia.app.setup.SeatSlot
import me.strlnkv.mafia.app.setup.SeatViewModel
import me.strlnkv.mafia.data.ClubPlayer
import me.strlnkv.mafia.app.setup.SeatingUiState
import me.strlnkv.mafia.app.common.SeatView
import me.strlnkv.mafia.app.setup.TableSetupUiState
import me.strlnkv.mafia.app.setup.TableShape
import me.strlnkv.mafia.app.vote.VoteController
import me.strlnkv.mafia.app.vote.VoteControllerWords
import me.strlnkv.mafia.engine.DealMode
import me.strlnkv.mafia.engine.ActionKind
import me.strlnkv.mafia.engine.Actor
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.GameEvent
import me.strlnkv.mafia.engine.GameReducer
import me.strlnkv.mafia.engine.NightAction
import me.strlnkv.mafia.engine.Reveals
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.RoleId
import me.strlnkv.mafia.engine.Seat
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.TableConfig
import me.strlnkv.mafia.engine.TargetRule
import me.strlnkv.mafia.engine.VoteStep
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Черновики переживают круг «в Bundle и обратно» без потерь, а чужой список отбрасывают. */
class DraftsTest {

    // Words read from values-ru/ by key — the round trip below
    // never triggers a refusal, so any value would do, but a hand-typed one would still be
    // a second copy of a word that already lives in the resource pair.
    private val voteControllerWords = VoteControllerWords(
        closed = AppSourceTree.russianString("vote_error_closed"),
        inputLocked = AppSourceTree.russianString("vote_error_input_locked"),
        notCountable = AppSourceTree.russianString("vote_error_not_countable"),
        voterNotAlive = AppSourceTree.russianString("vote_error_voter_not_alive"),
        voterAlreadyCast = AppSourceTree.russianString("vote_error_voter_already_cast"),
        notStanding = AppSourceTree.russianString("vote_error_not_standing"),
        roundByName = AppSourceTree.russianString("vote_error_round_by_name"),
        negativeHands = AppSourceTree.russianString("vote_error_negative_hands"),
        handsExceedAlive = AppSourceTree.russianString("vote_error_hands_exceed_alive"),
        alreadyFinished = AppSourceTree.russianString("vote_error_already_finished"),
        awaitingRaiseAll = AppSourceTree.russianString("vote_error_awaiting_raise_all"),
        raiseAllNotAsked = AppSourceTree.russianString("vote_error_raise_all_not_asked"),
        skipNotOffered = AppSourceTree.russianString("vote_error_skip_not_offered"),
        skipStrangers = AppSourceTree.russianString("vote_error_skip_strangers"),
    )

    @Test
    fun `club namesakes keep their seat marks without saving surnames`() = runTest {
        val club = listOf(
            ClubPlayer("a", "Sam", surname = "Northfield", active = true),
            ClubPlayer("b", "Sam", surname = "Southfield", active = true),
        )
        val seating = SeatViewModel(5)
        club.forEachIndexed { index, player -> seating.assignClubPlayer(index, player, "duplicate") }
        val saved = Drafts.encodeSeating(seating.state)
        assertTrue(saved.none { line -> club.any { it.surname in line } })
        val delayed = flow {
            delay(100)
            emit(club.reversed())
        }
        val restored = SeatViewModel(assertNotNull(Drafts.restoreSeating(saved, delayed)))
        assertEquals(seating.seats(), restored.seats())
        val missing = assertNotNull(Drafts.decodeSeating(saved, club.drop(1)))
        assertTrue(missing.slots.first().surname.isEmpty())
    }

    @Test
    fun `seating survives the round trip`() {
        val state = SeatingUiState(
            slots = listOf(
                SeatSlot(name = "Глеб Иванов", playerId = "p1", shortName = "Глеб", nickname = "Гриб"),
                SeatSlot(),
                SeatSlot(name = "Гостья", shortName = "Гостья"),
            ),
            view = SeatView.TABLE,
            shape = TableShape.WITH_HEADS,
        )
        assertEquals(state, Drafts.decodeSeating(Drafts.encodeSeating(state)))
    }

    @Test
    fun `table survives the round trip without its report`() {
        val state = TableSetupUiState(
            playerCount = 9,
            roster = mapOf(BuiltInRoles.MAFIA to 2, BuiltInRoles.SHERIFF to 1, BuiltInRoles.CIVILIAN to 6),
            dealMode = DealMode.APP_DEALS,
            firstNightIsIntro = false,
            firstDayNoVote = true,
            raiseAllOnTie = false,
            skipVoteOnMajority = true,
            factionMayShootItsOwn = true,
            foulLimit = 3,
        )
        assertEquals(state, Drafts.decodeTable(Drafts.encodeTable(state)))
    }

    @Test
    fun `deal keeps what the players already saw`() {
        val state = DealUiState(
            mode = DealMode.APP_DEALS,
            seats = listOf(Seat(SeatNo(1), "А"), Seat(SeatNo(2), "Б")),
            roster = mapOf(BuiltInRoles.MAFIA to 1, BuiltInRoles.CIVILIAN to 1),
            appAssignments = mapOf(SeatNo(1) to BuiltInRoles.MAFIA, SeatNo(2) to BuiltInRoles.CIVILIAN),
            manualAssignments = mapOf(SeatNo(2) to BuiltInRoles.CIVILIAN),
            shownSeats = setOf(SeatNo(1)),
            currentSeatIndex = 1,
            questionIndex = 2,
        )
        val snapshot = Drafts.decodeDeal(Drafts.encodeDeal(state))!!
        assertEquals(state.appAssignments, snapshot.app)
        assertEquals(state.manualAssignments, snapshot.manual)
        assertEquals(state.shownSeats, snapshot.shown)
        assertEquals(1, snapshot.currentSeatIndex)
        assertEquals(2, snapshot.questionIndex)
    }

    @Test
    fun `night draft survives the round trip`() {
        val snapshot = Drafts.NightSnapshot(
            gameId = "g-1",
            night = 3,
            actions = listOf(
                NightAction(SeatNo(2), BuiltInRoles.MAFIA, 0, SeatNo(5)),
                NightAction(SeatNo(4), BuiltInRoles.SHERIFF, 0, SeatNo(2)),
            ),
            stepIndex = 1,
            actorIndex = 0,
        )
        assertEquals(snapshot, Drafts.decodeNight(Drafts.encodeNight(snapshot)))
    }

    @Test
    fun `vote draft survives the round trip, rounds in order`() {
        val snapshot = Drafts.VoteSnapshot(
            gameId = "g-1",
            day = 2,
            rounds = listOf(
                mapOf(SeatNo(1) to SeatNo(3), SeatNo(2) to SeatNo(4)),
                emptyMap(),
            ),
            roundCounts = listOf(emptyMap(), mapOf(SeatNo(3) to 2, SeatNo(4) to 1)),
            current = mapOf(SeatNo(5) to SeatNo(3)),
            currentCounts = emptyMap(),
            byCount = false,
            raiseAllAnswer = true,
            skipVoters = setOf(SeatNo(1), SeatNo(2)),
        )
        assertEquals(snapshot, Drafts.decodeVote(Drafts.encodeVote(snapshot)))
        val bare = snapshot.copy(
            raiseAllAnswer = null, skipVoters = null,
            rounds = emptyList(), roundCounts = emptyList(),
            current = emptyMap(), currentCounts = emptyMap(),
        )
        assertEquals(bare, Drafts.decodeVote(Drafts.encodeVote(bare)))
        val counted = snapshot.copy(current = emptyMap(), currentCounts = mapOf(SeatNo(3) to 4), byCount = true)
        assertEquals(counted, Drafts.decodeVote(Drafts.encodeVote(counted)))
    }

    /**
     * A vote draft written by the build before counted hands were saved has no mode line: its
     * sixth line is the first ballot, or there is none. It may decode to nothing — `MafiaApp` then
     * opens the vote empty — or to exactly the vote it held, but never to a vote whose first
     * ballot was read as the mode flag and lost.
     */
    @Test
    fun `a vote draft from the build before counted hands is dropped or read whole, never misread`() {
        val held = Drafts.VoteSnapshot(
            gameId = "g-1",
            day = 2,
            rounds = listOf(mapOf(SeatNo(1) to SeatNo(3), SeatNo(2) to SeatNo(4))),
            roundCounts = listOf(emptyMap()),
            current = mapOf(SeatNo(5) to SeatNo(3)),
            currentCounts = emptyMap(),
            byCount = false,
            raiseAllAnswer = null,
            skipVoters = null,
        )
        val nothingCast = held.copy(rounds = emptyList(), roundCounts = emptyList(), current = emptyMap())
        for (snapshot in listOf(held, nothingCast)) {
            val written = Drafts.encodeVote(snapshot)
            val modeLine = written.indexOf(snapshot.byCount.toString())
            check(modeLine > 0) { "the draft carries no mode line — the probe looks at nothing" }
            val oldShape = written.filterIndexed { index, _ -> index != modeLine }

            val read = Drafts.decodeVote(oldShape)

            kotlin.test.assertTrue(read == null || read == snapshot, "an old vote draft was misread as $read; it held $snapshot")
        }
    }

    @Test
    fun `role form survives the round trip`() {
        val draft = RoleDraft(
            id = "consigliere",
            name = "Консильери",
            nameFeminine = "",
            faction = Faction.BLACK,
            abilities = listOf(
                AbilityDraft(action = ActionKind.CHECK, reveals = Reveals.EXACT_ROLE),
                AbilityDraft(action = ActionKind.ATTACK, actor = Actor.FACTION, target = TargetRule.NOT_SELF, sharesTargetWith = 0),
            ),
            wakeOrder = 26,
            editing = RoleId("consigliere"),
            idByHand = true,
        )
        assertEquals(draft, Drafts.decodeRoleDraft(Drafts.encodeRoleDraft(draft)))
    }

    @Test
    fun `a foreign or broken list is dropped, not thrown`() {
        assertNull(Drafts.decodeSeating(listOf("table", "1")))
        assertNull(Drafts.decodeNight(listOf("night", "g", "x")))
        assertNull(Drafts.decodeVote(emptyList()))
        assertNull(Drafts.decodeRoleDraft(listOf("role")))
    }

    @Test
    fun `the vote controller remembers the hands of every round it played`() {
        val catalog = RoleCatalog.builtIn()
        val roles = listOf(BuiltInRoles.MAFIA) + List(4) { BuiltInRoles.CIVILIAN }
        val roster = roles.groupingBy { it }.eachCount()
        val seats = roles.mapIndexed { i, _ -> Seat(SeatNo(i + 1), "Игрок ${i + 1}") }
        val config = TableConfig(roster)
        var state = GameReducer.fold(
            listOf(
                GameEvent.TableSet(config, seats, roster.keys.map(catalog::role)),
                GameEvent.RolesAssigned(roles.mapIndexed { i, r -> SeatNo(i + 1) to r }.toMap()),
                GameEvent.NightResolved(1, emptyList(), me.strlnkv.mafia.engine.NightOutcome(emptyList(), emptyList(), emptySet(), emptyList(), emptySet(), emptySet())),
            ),
            catalog,
        )
        val controller = VoteController(state, catalog, voteControllerWords)
        controller.castVote(SeatNo(1), SeatNo(2))
        controller.castVote(SeatNo(3), SeatNo(4))
        val step = controller.finishRound()
        assertEquals(listOf(SeatNo(2), SeatNo(4)), (step as VoteStep.Runoff).candidates)
        assertEquals(listOf(mapOf(SeatNo(1) to SeatNo(2), SeatNo(3) to SeatNo(4))), controller.ballotRounds)
        assertNull(controller.skipVoters)
    }
}
