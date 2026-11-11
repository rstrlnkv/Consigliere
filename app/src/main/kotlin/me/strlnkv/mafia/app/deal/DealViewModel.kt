package me.strlnkv.mafia.app.deal

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.random.Random
import me.strlnkv.mafia.app.common.SeatNames
import me.strlnkv.mafia.engine.DealMode
import me.strlnkv.mafia.engine.IntroSlot
import me.strlnkv.mafia.engine.NightPlanner
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.RoleDealer
import me.strlnkv.mafia.engine.RoleId
import me.strlnkv.mafia.engine.Seat
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.TableConfig

data class DealUiState(
    val mode: DealMode,
    val seats: List<Seat>,
    val roster: Map<RoleId, Int>,
    /**
     * Вопросы ночи знакомства в порядке пробуждения. Пусто в режиме приложения:
     * там роли раздаёт `RoleDealer`, и спрашивать ведущего не о чем.
     */
    val questions: List<IntroSlot> = emptyList(),
    /** Роль, которая достаётся неотмеченным местам по остатку, или null — если её нет. */
    val remainder: RoleId? = null,
    val questionIndex: Int = 0,
    val manualAssignments: Map<SeatNo, RoleId> = emptyMap(),
    val appAssignments: Map<SeatNo, RoleId> = emptyMap(),
    val shownSeats: Set<SeatNo> = emptySet(),
    val currentSeatIndex: Int = 0,
    val error: String? = null,
) {
    val currentQuestion: IntroSlot? get() = questions.getOrNull(questionIndex)

    val isLastQuestion: Boolean get() = questionIndex >= questions.lastIndex

    /** Места, названные за роль, о которой спрашивают сейчас. */
    val markedNow: Set<SeatNo>
        get() = currentQuestion?.let { question ->
            manualAssignments.filterValues { it == question.roleId }.keys
        } ?: emptySet()

    /** Места, названные за прошлые роли: следующей роли они не предлагаются, стоят дырами. */
    val namedEarlier: Set<SeatNo> get() = manualAssignments.keys - markedNow

    val currentRoleIsFull: Boolean get() = markedNow.size == (currentQuestion?.count ?: 0)

    /**
     * Расклад целиком: названное ведущим плюс остаток. Роль, которая ночью не встаёт,
     * ведущего не спрашивают вовсе — её носителями становятся все места, что остались.
     */
    val manualDeal: Map<SeatNo, RoleId>
        get() {
            if (remainder == null) return manualAssignments
            val rest = seats.map { it.no }.filterNot { it in manualAssignments }
            return manualAssignments + rest.associateWith { remainder }
        }

    /**
     * «Готово» открывается, только когда роздан весь состав: `Game.assignRoles` требует
     * полного совпадения с ростером и откажет, а доводить ведущего до отказа нельзя.
     */
    val manualCanFinish: Boolean
        get() = manualDeal.let { deal ->
            seats.all { it.no in deal } && deal.values.groupingBy { it }.eachCount() == roster
        }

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
 * Два режима: либо роли раздаёт приложение, либо ведущий записывает их в ночь знакомства.
 *
 * Ручной режим спрашивает не «место 1 — какая роль?», а «просыпается мафия — кто это?».
 * За столом происходит именно второе: карты розданы физически, ведущий ролей не знает
 * и узнаёт их, пока фракции встают знакомиться. Отсюда и порядок вопросов — порядок
 * пробуждения, и он не свой, а тот же, по которому потом пойдёт мастер ночи
 * (`NightPlanner.introOrder`; второй копии этой сортировки в приложении нет).
 *
 * Показ роли (режим приложения) экран **не хранит** здесь как «сейчас видна или нет» —
 * это преднамеренно: живой тумблер press/release живёт локальным состоянием композиции
 * в `DealScreen`, чтобы скрытие роли происходило в том же кадре, что и отпускание пальца,
 * без крюка через пересборку по `StateFlow`/`mutableStateOf` этой модели. `markShown`
 * фиксирует только необратимый факт «место это видело» — то, что нужно, чтобы решить,
 * можно ли закончить раздачу.
 */

/**
 * Words [DealViewModel] needs but has no `Context` to resolve — Task 19, Stage 3: a plain
 * class takes the resolved word from whichever caller does have a scope, the same shape
 * `MainViewModel.unreadable` already draws. Every field keeps its `%1$s`/`%2$s`/`%2$d`
 * placeholder unresolved, since the seat name and the role name are not known until the host
 * acts; a plain `String.format` fills it where [DealViewModel] uses it, the same text
 * `stringResource(id, ...)` would have produced.
 */
data class DealWords(
    /** "%1$s already named: %2$s" — [it] is a case-inflected name, never translated. */
    val seatTakenWith: String,
    /** "Already named: %1$s — %2$s" — the nominative form, for a name with no inflection. */
    val seatTaken: String,
    /** "«%1$s» takes %2$d. Take the mark off if you named the wrong seat." */
    val roleFull: String,
    val incompleteManual: String,
    val incompleteApp: String,
    /** `common/SeatNames.kt`'s own fallback for a seat with no known name, borrowed back so
     * [DealViewModel]'s own club-less table can build one (Task 19, Stage 3). */
    val seatUnnamedTemplate: String,
)

class DealViewModel(
    private val seats: List<Seat>,
    private val config: TableConfig,
    private val catalog: RoleCatalog,
    mode: DealMode,
    private val words: DealWords,
    /**
     * Источник случайности раздачи. По умолчанию — `Random.Default`: это не зерно от
     * времени, а общий генератор, продвигающий своё состояние с каждым вызовом, поэтому
     * две партии, начатые даже в одну и ту же миллисекунду, не получат одинаковый расклад.
     * Параметр существует ради тестов, которым нужен воспроизводимый расклад — не ради
     * ещё одного способа посеять партию временем.
     */
    private val random: Random = Random.Default,
    /**
     * Имена мест для строк ошибок. По умолчанию — имена самой рассадки: вторая форма
     * в них выведена правилом, а не взята из карточки клуба. Настоящему столу это значение
     * подставляет корень приложения, у которого клуб под рукой; умолчание существует
     * для стола, у которого клуба нет вовсе, — и оно ровно то же, что достаётся гостю.
     */
    private val names: SeatNames = SeatNames.of(seats, unnamedTemplate = words.seatUnnamedTemplate),
) {

    private val roster: Map<RoleId, Int> = config.roster

    /**
     * Роли состава, которые ночью не встают, — самая многочисленная первой. Она и станет
     * остатком; равные по числу разводятся идентификатором, чтобы порядок был один и тот же
     * при каждом построении экрана.
     */
    private val sleeping: List<IntroSlot> = roster
        .filterValues { it > 0 }
        .filterKeys { catalog.role(it).abilities.isEmpty() }
        .map { (role, count) -> IntroSlot(role, count) }
        .sortedWith(compareByDescending<IntroSlot> { it.count }.thenBy { it.roleId.value })

    /**
     * О ком ведущего спрашивают. Все, кто ночью встаёт, — в порядке пробуждения; из тех,
     * кто не встаёт, — все, кроме одной.
     *
     * Заполнить по остатку можно ровно одну роль: неотмеченные места достаются ей целиком.
     * Пока непросыпающаяся роль в составе одна (обычный стол: мирные), спрашивать о ней
     * нечего — ведущий её носителей ночью не видит. Две и больше — остаток неделим, и все,
     * кроме самой многочисленной, возвращаются в вопросы: спросить лишнее хуже, чем
     * записать расклад, которого не было.
     */
    private val questions: List<IntroSlot> =
        NightPlanner.introOrder(config, catalog) + sleeping.drop(1)

    var state: DealUiState by mutableStateOf(
        DealUiState(
            mode = mode,
            seats = seats,
            roster = roster,
            questions = if (mode == DealMode.MANUAL) questions else emptyList(),
            remainder = if (mode == DealMode.MANUAL) sleeping.firstOrNull()?.roleId else null,
        )
    )
        private set

    /**
     * В режиме приложения раздача — не действие ведущего, а факт стола: карты уже «розданы»
     * в ту секунду, когда стол собран (ручной режим ждёт руки ведущего, поэтому здесь
     * ветвление именно по `mode`). Раньше это было обязанностью вызывающего кода — вызвать
     * `dealByApp()` после создания модели, и единственным местом, где это происходило,
     * оказались тесты: экран получал пустой `appAssignments`, `role` в `DealScreen` был
     * всегда `null`, и долгое нажатие не могло показать роль ни при каких обстоятельствах.
     * Инвариант конструктора устраняет этот зазор — модели неоткуда появиться без готового
     * расклада.
     */
    init {
        if (mode == DealMode.APP_DEALS) dealByApp()
    }

    /**
     * Раздача, поднятая из сохранённого состояния после пересоздания активности.
     *
     * Самое дорогое здесь — `app`: роли, которые приложение уже раздало и часть игроков
     * уже видела. Раздать заново значило бы показать им другие роли (AUDIT 1.3).
     */
    fun restore(
        questionIndex: Int,
        currentSeatIndex: Int,
        manual: Map<SeatNo, RoleId>,
        app: Map<SeatNo, RoleId>,
        shown: Set<SeatNo>,
    ) {
        val known = seats.map { it.no }.toSet()
        state = state.copy(
            questionIndex = questionIndex.coerceIn(0, state.questions.lastIndex.coerceAtLeast(0)),
            currentSeatIndex = currentSeatIndex.coerceIn(0, seats.lastIndex.coerceAtLeast(0)),
            manualAssignments = manual.filterKeys { it in known }.filterValues(catalog::contains),
            appAssignments = app.filterKeys { it in known }.filterValues(catalog::contains).ifEmpty { state.appAssignments },
            shownSeats = shown.filter { it in known }.toSet(),
            error = null,
        )
    }

    /**
     * Ведущий назвал место за роль, о которой спрашивают. Повторный тап снимает отметку:
     * ошибиться на слух легко, и отменить ответ ведущий должен на том же жесте.
     */
    fun markSeat(seat: SeatNo) {
        val question = state.currentQuestion ?: return
        val held = state.manualAssignments[seat]

        when {
            held == question.roleId ->
                state = state.copy(manualAssignments = state.manualAssignments - seat, error = null)

            // Кого именно уже назвали — именем: ведущий держит в голове человека, а не
            // координату, и переводить номер обратно в человека посреди раздачи ему незачем
            // ([[how-the-words-are-chosen#A name stands where a seat number would]]). Глагол безличный («назвали», не «назван») — рода строка не знает.
            //
            // Второй формы у прозвища нет, и тогда строка становится назывной: «Уже назвали:
            // Шум — Шериф». Тот же обход, что у неизвестного рода в разборе, — переписывается
            // фраза, а не выдумывается падеж.
            held != null ->
                state = state.copy(
                    error = names.accusative(seat)
                        ?.let { words.seatTakenWith.format(it, catalog.role(held).name) }
                        ?: words.seatTaken.format(names.nominative(seat), catalog.role(held).name),
                )

            state.markedNow.size >= question.count ->
                state = state.copy(
                    error = words.roleFull.format(catalog.role(question.roleId).name, question.count),
                )

            else ->
                state = state.copy(
                    manualAssignments = state.manualAssignments + (seat to question.roleId),
                    error = null,
                )
        }
    }

    /** Следующая роль. Пока названы не все места этой, спрашивать следующую не о чем. */
    fun nextRole() {
        if (!state.currentRoleIsFull || state.isLastQuestion) return
        state = state.copy(questionIndex = state.questionIndex + 1, error = null)
    }

    /** Назад к прошлой роли: ведущий заметил промах уже на следующей, и починить его нужно здесь. */
    fun previousRole() {
        if (state.questionIndex == 0) return
        state = state.copy(questionIndex = state.questionIndex - 1, error = null)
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
            check(state.manualCanFinish) { words.incompleteManual }
            state.manualDeal
        }
        DealMode.APP_DEALS -> {
            check(state.appDealCanFinish) { words.incompleteApp }
            state.appAssignments
        }
    }
}
