package me.strlnkv.mafia.app.setup

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.first
import me.strlnkv.mafia.data.CustomRoleRepository
import me.strlnkv.mafia.data.HostSettings
import me.strlnkv.mafia.data.MAX_FOUL_LIMIT
import me.strlnkv.mafia.data.SettingsRepository
import me.strlnkv.mafia.engine.DealMode
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.RoleId
import me.strlnkv.mafia.engine.RosterError
import me.strlnkv.mafia.engine.RosterSuggester
import me.strlnkv.mafia.engine.RosterValidator
import me.strlnkv.mafia.engine.RosterWarning
import me.strlnkv.mafia.engine.TableConfig

data class TableSetupUiState(
    val playerCount: Int = SeatViewModel.DEFAULT_PLAYER_COUNT,
    val roster: Map<RoleId, Int> = emptyMap(),
    val dealMode: DealMode = DealMode.MANUAL,
    val firstNightIsIntro: Boolean = true,
    val firstDayNoVote: Boolean = false,
    val raiseAllOnTie: Boolean = true,
    val skipVoteOnMajority: Boolean = false,
    val factionMayShootItsOwn: Boolean = false,
    /** Сколько фолов до удаления. Ноль — за этим столом фолы не считают. */
    val foulLimit: Int = 4,
    val errors: List<RosterError> = emptyList(),
    val warnings: List<RosterWarning> = emptyList(),
) {
    /** Ошибки блокируют игру, предупреждения — нет: ведущий может знать то, чего не знает движок. */
    val canStart: Boolean get() = errors.isEmpty()
}

/**
 * Здесь работают `RosterSuggester` и `RosterValidator`, и разница между ними — весь экран:
 * подсказчик предлагает состав по числу игроков, validator судит любой состав — предложенный
 * или руками правленный — по одним и тем же правилам.
 *
 * **Число игроков этот экран получает, а не задаёт.** Оно приходит с рассадки готовым
 * ([SeatViewModel]) и здесь не меняется вовсе: ведущий сперва видит, кто пришёл, и уже
 * на этот состав решает, сколько мафии. Прежде порядок был обратный, и число игроков он был
 * обязан назвать до того, как их посчитал.
 *
 * Отсюда же и то, чего здесь больше нет: степпера «Игроков» и метода, который двигал бы
 * число вместе с составом. Единственное, что подсказчик трогает по своей воле, — состав
 * на **старте** экрана, и только когда запомненному верить нечему ([rememberedState]).
 *
 * **Task 19, Stage 3.** [minPlayersMessage] is `R.string.setup_min_players_below_floor`'s
 * `String.format` template — a view model has no `Context`, so the caller resolves it once,
 * before construction, the same shape [me.strlnkv.mafia.app.main.MainViewModel.unreadable]
 * already draws.
 */
class TableSetupViewModel(
    val catalog: RoleCatalog,
    private val settings: SettingsRepository,
    playerCount: Int = SeatViewModel.DEFAULT_PLAYER_COUNT,
    remembered: HostSettings = HostSettings(),
    minPlayersMessage: String,
) {

    init {
        // Стол меньше четырёх мест — не стол, и `RosterSuggester` на нём бросает. Сюда такое
        // число попасть не может: дверь с рассадки открыта только при [SeatingUiState.canProceed],
        // который держит те же границы. Проверка стоит затем, что дверь однажды переставили —
        // и если её переставят снова, упасть должно здесь, с этой строкой, а не в подсказчике
        // ролей, который про рассадку ничего не знает.
        require(playerCount >= SeatViewModel.MIN_PLAYER_COUNT) {
            String.format(minPlayersMessage, playerCount)
        }
    }

    var state: TableSetupUiState by mutableStateOf(rememberedState(remembered, playerCount))
        private set

    /**
     * Состав и переключатели, поднятые из сохранённого состояния после пересоздания активности.
     * Ошибки и предупреждения пересчитываются: они зависят от каталога, а не от черновика.
     */
    fun restore(saved: TableSetupUiState) {
        state = state.copy(
            dealMode = saved.dealMode,
            firstNightIsIntro = saved.firstNightIsIntro,
            firstDayNoVote = saved.firstDayNoVote,
            raiseAllOnTie = saved.raiseAllOnTie,
            skipVoteOnMajority = saved.skipVoteOnMajority,
            factionMayShootItsOwn = saved.factionMayShootItsOwn,
            foulLimit = saved.foulLimit.coerceIn(0, MAX_FOUL_LIMIT),
        )
        applyRoster(
            playerCount = saved.playerCount.coerceAtLeast(SeatViewModel.MIN_PLAYER_COUNT),
            roster = saved.roster.filterKeys(catalog::contains).filterValues { it > 0 },
        )
    }

    fun setCount(role: RoleId, count: Int) {
        val roster = state.roster.toMutableMap()
        if (count <= 0) roster.remove(role) else roster[role] = count
        applyRoster(playerCount = state.playerCount, roster = roster)
    }

    /** Возвращает состав, который предложил бы подсказчик заново — то есть отменяет ручную правку. */
    fun resetToSuggestion() {
        applyRoster(playerCount = state.playerCount, roster = RosterSuggester.suggest(state.playerCount))
    }

    fun setDealMode(mode: DealMode) {
        state = state.copy(dealMode = mode)
    }

    fun setFirstNightIsIntro(value: Boolean) {
        state = state.copy(firstNightIsIntro = value)
    }

    fun setFirstDayNoVote(value: Boolean) {
        state = state.copy(firstDayNoVote = value)
    }

    fun setRaiseAllOnTie(value: Boolean) {
        state = state.copy(raiseAllOnTie = value)
    }

    fun setSkipVoteOnMajority(value: Boolean) {
        state = state.copy(skipVoteOnMajority = value)
    }

    fun setFactionMayShootItsOwn(value: Boolean) {
        state = state.copy(factionMayShootItsOwn = value)
    }

    /**
     * Порог фолов. Зажимается здесь, а не на кнопках: счётчик ±1 легко увести за край
     * длинным нажатием, а по этому числу человека выводят из партии.
     */
    fun setFoulLimit(value: Int) {
        state = state.copy(foulLimit = value.coerceIn(0, MAX_FOUL_LIMIT))
    }

    fun tableConfig(): TableConfig = state.let { s ->
        TableConfig(
            roster = s.roster,
            dealMode = s.dealMode,
            firstNightIsIntro = s.firstNightIsIntro,
            firstDayNoVote = s.firstDayNoVote,
            raiseAllOnTie = s.raiseAllOnTie,
            skipVoteOnMajority = s.skipVoteOnMajority,
            factionMayShootItsOwn = s.factionMayShootItsOwn,
            foulLimit = s.foulLimit,
        )
    }

    /**
     * Запоминает собранный стол — зовётся в момент, когда партия правда началась, а не когда
     * ведущий вышел с этого экрана: стол, брошенный на рассадке, не тот стол, за которым играли.
     *
     * Пишется трансформацией, а не целыми настройками: рядом в том же файле живут «не гасить
     * экран» и остальное, чего этот экран не знает и затирать не должен.
     */
    suspend fun rememberTable() {
        settings.update { saved ->
            saved.copy(
                lastPlayerCount = state.playerCount,
                dealMode = state.dealMode,
                firstNightIsIntro = state.firstNightIsIntro,
                firstDayNoVote = state.firstDayNoVote,
                raiseAllOnTie = state.raiseAllOnTie,
                skipVoteOnMajority = state.skipVoteOnMajority,
                factionMayShootItsOwn = state.factionMayShootItsOwn,
                foulLimit = state.foulLimit,
                lastRoster = state.roster,
            )
        }
    }

    private fun applyRoster(playerCount: Int, roster: Map<RoleId, Int>) {
        val report = RosterValidator.validate(roster, playerCount, catalog)
        state = state.copy(
            playerCount = playerCount,
            roster = roster,
            errors = report.errors,
            warnings = report.warnings,
        )
    }

    /**
     * Стол, каким его оставила прошлая партия. Ведущий за вечер играет три-четыре партии
     * одним и тем же составом, и вбивать его заново каждый раз — самое утомительное, что
     * этот экран умеет требовать.
     *
     * Две границы, за которыми сохранённому не верят:
     *
     * - **Роль могли удалить в редакторе** после того, как стол с ней сохранили. Оставить её
     *   в составе нельзя вдвойне: `catalog.role` на неизвестном идентификаторе бросает уже
     *   на старте партии, а до старта такая роль вовсе не видна на экране — строки счётчиков
     *   строятся по каталогу, и убрать её ведущему было бы нечем. Поэтому неизвестное
     *   выбрасывается, а недобор мест экран называет обычной ошибкой состава.
     * - **Пустой сохранённый состав** — это первый запуск, а не выбор ведущего. Пустой стол
     *   встретил бы новичка нулём ролей на десять мест и мёртвым «Раздать роли»; подсказка честнее.
     *
     * А вот **несовпадение с числом мест границей не считается, и подсказка его не затирает.**
     * С тех пор как число игроков приходит с рассадки, оно с запомненным составом совпадать
     * не обязано: вчера играли вдесятером, сегодня пришли одиннадцать. Соблазн подставить
     * в этом случае свежую подсказку велик, и он неверен: состав правлен руками, в нём стоят
     * самодельные роли, и заменить его целиком значит потерять вечер работы ради одного
     * недостающего мирного. Экран поступает как и раньше — называет недобор обычной ошибкой
     * состава («ролей 10, а игроков 11») и оставляет рядом живую кнопку «По умолчанию»,
     * которая ту же подстановку делает **по просьбе**, а не молча.
     */
    private fun rememberedState(saved: HostSettings, playerCount: Int): TableSetupUiState {
        val known = saved.lastRoster.filterKeys(catalog::contains).filterValues { it > 0 }
        val roster = known.ifEmpty { RosterSuggester.suggest(playerCount) }
        val report = RosterValidator.validate(roster, playerCount, catalog)
        return TableSetupUiState(
            playerCount = playerCount,
            roster = roster,
            dealMode = saved.dealMode,
            firstNightIsIntro = saved.firstNightIsIntro,
            firstDayNoVote = saved.firstDayNoVote,
            raiseAllOnTie = saved.raiseAllOnTie,
            skipVoteOnMajority = saved.skipVoteOnMajority,
            factionMayShootItsOwn = saved.factionMayShootItsOwn,
            foulLimit = saved.foulLimit,
            errors = report.errors,
            warnings = report.warnings,
        )
    }

    companion object {

        /**
         * Стол собирается тем каталогом, который есть у ведущего сейчас: встроенные роли
         * плюс заведённые им самим. Иначе роль, сохранённая редактором, до стола не доедет,
         * и редактор декоративен.
         *
         * Каталог снимается **один раз, здесь**, и дальше едет со столом — в раздачу,
         * в `Game`, в `GameSession`. Перечитывать его посреди партии нельзя: событие
         * `TableSet` несёт роли целиком именно затем, чтобы ведущий, поправивший роль
         * в редакторе, не менял исход уже сыгранной партии (см. KDoc `GameEvent.TableSet`).
         */
        suspend fun forNewTable(
            customRoles: CustomRoleRepository,
            settings: SettingsRepository,
            playerCount: Int,
            minPlayersMessage: String,
            builtIn: RoleCatalog = RoleCatalog.builtIn(),
        ): TableSetupViewModel =
            TableSetupViewModel(
                customRoles.catalog(builtIn),
                settings,
                playerCount,
                settings.observe().first(),
                minPlayersMessage = minPlayersMessage,
            )
    }
}
