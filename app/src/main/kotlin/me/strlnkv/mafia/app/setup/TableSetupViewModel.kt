package me.strlnkv.mafia.app.setup

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.first
import me.strlnkv.mafia.data.CustomRoleRepository
import me.strlnkv.mafia.data.HostSettings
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
    val playerCount: Int = TableSetupViewModel.DEFAULT_PLAYER_COUNT,
    val roster: Map<RoleId, Int> = emptyMap(),
    val dealMode: DealMode = DealMode.MANUAL,
    val firstNightIsIntro: Boolean = true,
    val firstDayNoVote: Boolean = false,
    val raiseAllOnTie: Boolean = true,
    val skipVoteOnMajority: Boolean = false,
    val factionMayShootItsOwn: Boolean = false,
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
 * Подсказчик трогает состав только тогда, когда число игроков **действительно меняется** —
 * [setPlayerCount] с тем же значением, что уже стоит, ничего не делает. Без этой защиты
 * повторный вызов с тем же числом (например, если экран по ошибке дёрнет колбэк повторно
 * при перерисовке) тихо стёр бы состав, правленный руками, откатив его к подсказке.
 * Сама по себе перерисовка это не вызывает: `setPlayerCount` — не вычисление из состояния
 * экрана, а прямой ответ на нажатие степпера, и recomposition ничего не нажимает.
 */
class TableSetupViewModel(
    val catalog: RoleCatalog,
    private val settings: SettingsRepository,
    remembered: HostSettings = HostSettings(),
) {

    var state: TableSetupUiState by mutableStateOf(rememberedState(remembered))
        private set

    fun setPlayerCount(count: Int) {
        if (count == state.playerCount) return
        applyRoster(playerCount = count, roster = RosterSuggester.suggest(count))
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

    fun tableConfig(): TableConfig = state.let { s ->
        TableConfig(
            roster = s.roster,
            dealMode = s.dealMode,
            firstNightIsIntro = s.firstNightIsIntro,
            firstDayNoVote = s.firstDayNoVote,
            raiseAllOnTie = s.raiseAllOnTie,
            skipVoteOnMajority = s.skipVoteOnMajority,
            factionMayShootItsOwn = s.factionMayShootItsOwn,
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
     *   встретил бы новичка нулём ролей на десять мест и мёртвым «Дальше»; подсказка честнее.
     */
    private fun rememberedState(saved: HostSettings): TableSetupUiState {
        val playerCount = saved.lastPlayerCount.coerceIn(MIN_PLAYER_COUNT, MAX_PLAYER_COUNT)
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
        ): TableSetupViewModel =
            TableSetupViewModel(customRoles.catalog(), settings, settings.observe().first())

        const val DEFAULT_PLAYER_COUNT = 10
        const val MIN_PLAYER_COUNT = 4
        const val MAX_PLAYER_COUNT = 24
    }
}
