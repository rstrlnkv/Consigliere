package me.strlnkv.mafia.app.deal

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.DealMode
import me.strlnkv.mafia.engine.Game
import me.strlnkv.mafia.engine.GameEvent
import me.strlnkv.mafia.engine.Phase
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.RoleId
import me.strlnkv.mafia.engine.Seat
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.TableConfig

class DealViewModelTest {

    private val catalog = RoleCatalog.builtIn()

    /** Спортивная десятка: дон, две мафии, шериф, доктор и пятеро мирных. */
    private val sportRoster = mapOf(
        BuiltInRoles.DON to 1,
        BuiltInRoles.MAFIA to 2,
        BuiltInRoles.SHERIFF to 1,
        BuiltInRoles.DOCTOR to 1,
        BuiltInRoles.CIVILIAN to 5,
    )

    private val smallRoster = mapOf(BuiltInRoles.SHERIFF to 1, BuiltInRoles.MAFIA to 1, BuiltInRoles.CIVILIAN to 1)
    private val seats = (1..3).map { Seat(SeatNo(it), "И$it") }
    private val tenSeats = (1..10).map { Seat(SeatNo(it), "И$it") }

    /**
     * Task 19, Stage 3: `DealViewModel` has no `Context` of its own, so the words `markSeat`/
     * `finish` write into `state.error` come from the caller — read here from
     * `values-ru/strings.xml` by key, the way the rest of this migration's tests do, and
     * never as a second, hand-typed copy.
     */
    private val words = DealWords(
        seatTakenWith = AppSourceTree.russianString("deal_seat_taken_with"),
        seatTaken = AppSourceTree.russianString("deal_seat_taken"),
        roleFull = AppSourceTree.russianString("deal_role_full"),
        incompleteManual = AppSourceTree.russianString("deal_incomplete_manual"),
        incompleteApp = AppSourceTree.russianString("deal_incomplete_app"),
        seatUnnamedTemplate = AppSourceTree.russianString("common_seat_unnamed"),
    )

    private fun manualVm(
        roster: Map<RoleId, Int> = smallRoster,
        onSeats: List<Seat> = seats,
    ) = DealViewModel(onSeats, TableConfig(roster, DealMode.MANUAL), catalog, DealMode.MANUAL, words)

    private fun sportVm() = manualVm(sportRoster, tenSeats)

    private fun appVm(random: Random = Random(1)) =
        DealViewModel(seats, TableConfig(smallRoster, DealMode.APP_DEALS), catalog, DealMode.APP_DEALS, words, random)

    /** Отметить места за роль, о которой спрашивают сейчас, и перейти к следующему вопросу. */
    private fun DealViewModel.answer(vararg seatNumbers: Int) {
        seatNumbers.forEach { markSeat(SeatNo(it)) }
        nextRole()
    }

    // ------------------------------------------------------------------ ночь знакомства

    @Test
    fun `the questions follow the wake order, one per role of the roster`() {
        val vm = sportVm()

        assertEquals(
            listOf(BuiltInRoles.MAFIA, BuiltInRoles.DON, BuiltInRoles.SHERIFF, BuiltInRoles.DOCTOR),
            vm.state.questions.map { it.roleId },
            "спрашивают в том порядке, в каком фракции просыпаются",
        )
        assertEquals(BuiltInRoles.MAFIA, vm.state.currentQuestion?.roleId, "первым просыпается тот, кто первым в списке")
    }

    /**
     * Самый ценный тест плана: без него ведущего заставят вводить пятерых мирных руками.
     * Мирные ночью не встают, ведущий их не видит — и не должен о них отвечать.
     */
    @Test
    fun `a role that never wakes is not asked about and takes the seats left over`() {
        val vm = sportVm()
        assertTrue(vm.state.questions.none { it.roleId == BuiltInRoles.CIVILIAN })

        vm.answer(1, 2)     // мафия
        vm.answer(3)        // дон
        vm.answer(4)        // шериф
        vm.markSeat(SeatNo(5)) // доктор — последний вопрос, «дальше» за ним уже нет

        assertTrue(vm.state.manualCanFinish)
        val dealt = vm.finish()
        assertEquals(tenSeats.map { it.no }.toSet(), dealt.keys)
        assertEquals(sportRoster, dealt.values.groupingBy { it }.eachCount())
        assertEquals(
            listOf(6, 7, 8, 9, 10),
            dealt.filterValues { it == BuiltInRoles.CIVILIAN }.keys.map { it.value }.sorted(),
            "неотмеченные места достались мирным по остатку",
        )
    }

    /**
     * Заполнить по остатку можно только одну роль. Если непросыпающихся ролей в составе
     * две и больше, остаток неделим — спрашиваются все, кроме самой многочисленной.
     */
    @Test
    fun `with two sleeping roles all but the most numerous of them are asked`() {
        val roster = mapOf(
            BuiltInRoles.MAFIA to 1,
            BuiltInRoles.SHERIFF to 1,
            BuiltInRoles.MAYOR to 2,
            BuiltInRoles.CIVILIAN to 4,
        )
        val vm = manualVm(roster, (1..8).map { Seat(SeatNo(it), "И$it") })

        assertEquals(
            listOf(BuiltInRoles.MAFIA, BuiltInRoles.SHERIFF, BuiltInRoles.MAYOR),
            vm.state.questions.map { it.roleId },
            "мэр ночью не встаёт, но и остатком быть не может: мирных больше",
        )

        vm.answer(1)
        vm.answer(2)
        vm.markSeat(SeatNo(3))
        vm.markSeat(SeatNo(4))

        assertEquals(roster, vm.finish().values.groupingBy { it }.eachCount())
    }

    @Test
    fun `a role takes exactly as many seats as the roster gives it`() {
        val vm = sportVm()

        vm.markSeat(SeatNo(1))
        vm.markSeat(SeatNo(2))
        assertTrue(vm.state.currentRoleIsFull, "мафии в составе двое — оба места названы")

        vm.markSeat(SeatNo(3))

        assertNotNull(vm.state.error)
        assertEquals(
            setOf(SeatNo(1), SeatNo(2)),
            vm.state.markedNow,
            "третье место не встало: мафии в составе двое",
        )
    }

    @Test
    fun `a seat already named is not offered to the next role`() {
        val vm = sportVm()
        vm.answer(1, 2)

        assertEquals(setOf(SeatNo(1), SeatNo(2)), vm.state.namedEarlier)

        vm.markSeat(SeatNo(1))

        assertNotNull(vm.state.error, "место 1 уже мафия, доном ему не быть")
        assertTrue(vm.state.markedNow.isEmpty())
    }

    @Test
    fun `unmarking a seat frees it for another role`() {
        val vm = sportVm()
        vm.markSeat(SeatNo(1))
        vm.markSeat(SeatNo(2))

        vm.markSeat(SeatNo(2)) // повторный тап снимает отметку

        assertEquals(setOf(SeatNo(1)), vm.state.markedNow)
        assertNull(vm.state.error)
        assertFalse(vm.state.currentRoleIsFull)

        vm.markSeat(SeatNo(3))
        assertEquals(setOf(SeatNo(1), SeatNo(3)), vm.state.markedNow)
    }

    @Test
    fun `naming the same seat again after taking the mark off is not an error`() {
        val vm = sportVm()
        vm.markSeat(SeatNo(1))
        vm.markSeat(SeatNo(1))
        vm.markSeat(SeatNo(1))

        assertEquals(setOf(SeatNo(1)), vm.state.markedNow)
        assertNull(vm.state.error)
    }

    @Test
    fun `the next question waits until the role has all its seats`() {
        val vm = sportVm()
        vm.markSeat(SeatNo(1))

        vm.nextRole()

        assertEquals(BuiltInRoles.MAFIA, vm.state.currentQuestion?.roleId, "вторая мафия ещё не названа")
    }

    /** Ведущий тапнул мимо и заметил это уже на следующей роли — дорога назад обязана быть. */
    @Test
    fun `going back to the previous role lets the host fix a mistake`() {
        val vm = sportVm()
        vm.answer(1, 2)
        assertEquals(BuiltInRoles.DON, vm.state.currentQuestion?.roleId)

        vm.previousRole()

        assertEquals(BuiltInRoles.MAFIA, vm.state.currentQuestion?.roleId)
        assertEquals(setOf(SeatNo(1), SeatNo(2)), vm.state.markedNow, "отметки мафии на месте")

        vm.markSeat(SeatNo(2))
        vm.markSeat(SeatNo(3))
        vm.nextRole()

        assertEquals(setOf(SeatNo(1), SeatNo(3)), vm.state.namedEarlier)
    }

    @Test
    fun `finish refuses while the roster is not dealt whole`() {
        val vm = sportVm()
        assertFalse(vm.state.manualCanFinish)

        vm.answer(1, 2)
        vm.answer(3)
        assertFalse(vm.state.manualCanFinish, "шериф и доктор ещё не названы")

        assertFailsWith<IllegalStateException> { vm.finish() }
    }

    @Test
    fun `manual mode view model has nothing assigned on construction`() {
        // Ручной режим ждёт руки ведущего: карты уже розданы физически, и раздача в init
        // здесь была бы неверна — расклад остаётся пустым до первого названного места.
        val vm = manualVm()

        assertTrue(vm.state.manualAssignments.isEmpty())
        assertTrue(vm.state.appAssignments.isEmpty())
    }

    /**
     * Движок раздачу проверяет: `Game.assignRoles` требует полного совпадения с составом.
     * Экран обязан отдавать ему расклад, который тот примет, а не доводить до отказа.
     */
    @Test
    fun `what the night wrote down is a deal the engine accepts, and the night itself is recorded`() {
        val vm = sportVm()
        vm.answer(1, 2)
        vm.answer(3)
        vm.answer(4)
        vm.markSeat(SeatNo(5))

        val game = Game(catalog)
        val config = TableConfig(sportRoster, DealMode.MANUAL, firstNightIsIntro = true)
        game.start(config, tenSeats, sportRoster.keys.map(catalog::role))
        game.assignRoles(vm.finish())

        // Ночь знакомства только что прошла — её и записываем, пустой ночью без заявок.
        game.commitNight(emptyList())

        assertEquals(Phase.Day(1), game.state.phase, "партия идёт сразу в день 1")
        assertTrue(
            game.events.any { it is GameEvent.NightResolved && it.night == 1 },
            "первая ночь была и обязана стоять в архиве",
        )
    }

    // ------------------------------------------------------------------ раздача приложением

    @Test
    fun `app mode view model has a full deal the moment it is built, no dealByApp needed`() {
        // Именно этот пробел и был багом: раньше только тест вызывал `dealByApp()`, а
        // экран получал пустое `appAssignments`. Тут намеренно нет вызова `dealByApp()` —
        // проверяется, что раздача происходит сама, как только модель построена.
        val vm = appVm()

        assertEquals(seats.map { it.no }.toSet(), vm.state.appAssignments.keys)
        assertEquals(smallRoster, vm.state.appAssignments.values.groupingBy { it }.eachCount())
    }

    @Test
    fun `dealByApp redeals, still producing a full deal matching the roster`() {
        val vm = appVm()

        vm.dealByApp()

        assertEquals(seats.map { it.no }.toSet(), vm.state.appAssignments.keys)
        assertEquals(smallRoster, vm.state.appAssignments.values.groupingBy { it }.eachCount())
    }

    @Test
    fun `two view models with different seeds deal differently`() {
        val bigRoster = mapOf(BuiltInRoles.MAFIA to 3, BuiltInRoles.CIVILIAN to 7)
        val bigSeats = (1..10).map { Seat(SeatNo(it), "И$it") }
        val config = TableConfig(bigRoster, DealMode.APP_DEALS)

        val a = DealViewModel(bigSeats, config, catalog, DealMode.APP_DEALS, words, Random(1))
        val b = DealViewModel(bigSeats, config, catalog, DealMode.APP_DEALS, words, Random(2))

        assertFalse(a.state.appAssignments == b.state.appAssignments)
    }

    @Test
    fun `a role counts as shown only after the long press, and finishing requires showing everyone`() {
        val vm = appVm()
        assertFalse(vm.state.appDealCanFinish)

        vm.markShown(SeatNo(1))
        assertFalse(vm.state.appDealCanFinish, "показано только одно из трёх")

        vm.markShown(SeatNo(2))
        vm.markShown(SeatNo(3))
        assertTrue(vm.state.appDealCanFinish)
    }

    @Test
    fun `finish in app mode refuses until everyone has seen their role`() {
        val vm = appVm()

        assertFailsWith<IllegalStateException> { vm.finish() }
    }

    @Test
    fun `walking the seats in app mode advances one at a time and stops at the last`() {
        val vm = appVm()
        assertEquals(SeatNo(1), vm.state.currentSeat?.no)

        vm.advance()
        assertEquals(SeatNo(2), vm.state.currentSeat?.no)

        vm.advance()
        assertEquals(SeatNo(3), vm.state.currentSeat?.no)

        vm.advance()
        assertEquals(SeatNo(3), vm.state.currentSeat?.no, "с последнего места дальше идти некуда")
    }
}
