package me.strlnkv.mafia.app.deal

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.random.Random
import me.strlnkv.mafia.engine.DealMode
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.RoleDealer
import me.strlnkv.mafia.engine.RoleId
import me.strlnkv.mafia.engine.Seat
import me.strlnkv.mafia.engine.SeatNo

data class DealUiState(
    val mode: DealMode,
    val seats: List<Seat>,
    val roster: Map<RoleId, Int>,
    val manualAssignments: Map<SeatNo, RoleId> = emptyMap(),
    val appAssignments: Map<SeatNo, RoleId> = emptyMap(),
    val shownSeats: Set<SeatNo> = emptySet(),
    val currentSeatIndex: Int = 0,
    val error: String? = null,
) {
    /** В ручном режиме «дальше» открывается, только когда у каждого места есть роль. */
    val manualCanFinish: Boolean get() = seats.all { manualAssignments.containsKey(it.no) }

    /**
     * В режиме приложения «дальше» открывается, только когда каждое место **видело** свою
     * роль — долгим нажатием, не просто получило её при раздаче. Раздать и показать —
     * разные события: `appAssignments` заполняется целиком за один вызов `dealByApp`,
     * а `shownSeats` растёт по одному месту за раз, пока телефон идёт по кругу.
     */
    val appDealCanFinish: Boolean get() = appAssignments.isNotEmpty() && shownSeats.containsAll(seats.map { it.no })

    val currentSeat: Seat? get() = seats.getOrNull(currentSeatIndex)
    val isLastSeat: Boolean get() = currentSeatIndex >= seats.lastIndex
}

/**
 * Два режима раздачи из вопроса 5 брейнсторма. В ручном карты уже розданы физически,
 * и ведущий вбивает, кто есть кто; движок здесь не проверяет состав вовсе —
 * `GameReducer.RolesAssigned` кладёт `bySeat` как есть, без сверки с ростером
 * (см. `engine/GameReducer.kt`), так что отказ второму шерифу — забота этого экрана,
 * а не подстраховка снизу. В режиме приложения раздаёт `RoleDealer`.
 *
 * Показ роли (режим приложения) экран **не хранит** здесь как "сейчас видна или нет" —
 * это преднамеренно: живой тумблер press/release живёт локальным состоянием композиции
 * в `DealScreen`, чтобы скрытие роли происходило в том же кадре, что и отпускание пальца,
 * без крюка через пересборку по `StateFlow`/`mutableStateOf` этой модели. `markShown`
 * фиксирует только необратимый факт «место это видело» — то, что нужно, чтобы решить,
 * можно ли закончить раздачу.
 */
class DealViewModel(
    private val seats: List<Seat>,
    private val roster: Map<RoleId, Int>,
    private val catalog: RoleCatalog,
    mode: DealMode,
    /**
     * Источник случайности раздачи. По умолчанию — `Random.Default`: это не зерно от
     * времени, а общий генератор, продвигающий своё состояние с каждым вызовом, поэтому
     * две партии, начатые даже в одну и ту же миллисекунду, не получат одинаковый расклад.
     * Параметр существует ради тестов, которым нужен воспроизводимый расклад — не ради
     * ещё одного способа посеять партию временем.
     */
    private val random: Random = Random.Default,
) {

    var state: DealUiState by mutableStateOf(DealUiState(mode = mode, seats = seats, roster = roster))
        private set

    /**
     * В режиме приложения раздача — не действие ведущего, а факт стола: карты уже «розданы»
     * в ту секунду, когда стол собран (ручной режим ждёт руки ведущего в `assignManual`,
     * поэтому здесь ветвление именно по `mode`). Раньше это было обязанностью вызывающего
     * кода — вызвать `dealByApp()` после создания модели, и единственным местом, где это
     * происходило, оказались тесты: экран получал пустой `appAssignments`, `role` в
     * `DealScreen` был всегда `null`, и долгое нажатие не могло показать роль ни при каких
     * обстоятельствах. Инвариант конструктора устраняет этот зазор — модели неоткуда
     * появиться без готового расклада.
     */
    init {
        if (mode == DealMode.APP_DEALS) dealByApp()
    }

    /**
     * Назначить роль месту руками. Состав должен сойтись с раскладом — назначить роль
     * сверх её числа в ростере нельзя: движок это не проверит (см. класс KDoc), значит
     * проверяет экран.
     */
    fun assignManual(seat: SeatNo, role: RoleId) {
        val alreadyTaken = state.manualAssignments.count { (s, r) -> r == role && s != seat }
        val allowed = roster[role] ?: 0
        if (alreadyTaken >= allowed) {
            state = state.copy(error = "Все роли «${catalog.role(role).name}» уже розданы")
            return
        }
        state = state.copy(manualAssignments = state.manualAssignments + (seat to role), error = null)
    }

    /**
     * Раздать (или перераздать) роли по случайности. Для первой раздачи в режиме приложения
     * это уже сделано в `init` — вызывать отсюда наружу имеет смысл только ради явного
     * «перераздать», если ведущий решит начать заново, поэтому функция остаётся публичной.
     */
    fun dealByApp() {
        val dealt = RoleDealer.deal(roster, seats, random)
        state = state.copy(appAssignments = dealt, shownSeats = emptySet(), currentSeatIndex = 0)
    }

    /** Роль считается показанной только после долгого нажатия — вызывать на старте жеста, не на тапе. */
    fun markShown(seat: SeatNo) {
        state = state.copy(shownSeats = state.shownSeats + seat)
    }

    /** «Передай дальше»: следующее место в обходе. С последнего места дальше идти некуда. */
    fun advance() {
        if (!state.isLastSeat) state = state.copy(currentSeatIndex = state.currentSeatIndex + 1)
    }

    fun finish(): Map<SeatNo, RoleId> = when (state.mode) {
        DealMode.MANUAL -> {
            check(state.manualCanFinish) { "Не все места получили роль" }
            state.manualAssignments
        }
        DealMode.APP_DEALS -> {
            check(state.appDealCanFinish) { "Не все места видели свою роль" }
            state.appAssignments
        }
    }
}
