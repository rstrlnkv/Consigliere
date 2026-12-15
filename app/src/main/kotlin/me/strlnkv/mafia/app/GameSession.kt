package me.strlnkv.mafia.app

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import me.strlnkv.mafia.data.GameArchive
import me.strlnkv.mafia.engine.Game
import me.strlnkv.mafia.engine.GameEvent
import me.strlnkv.mafia.engine.GameState
import me.strlnkv.mafia.engine.NightAction
import me.strlnkv.mafia.engine.NightOutcome
import me.strlnkv.mafia.engine.NightPlanner
import me.strlnkv.mafia.engine.NightStep
import me.strlnkv.mafia.engine.Phase
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.Seat
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.VoteRound
import me.strlnkv.mafia.engine.VoteStep
import me.strlnkv.mafia.engine.WinState

/**
 * Партия, идущая прямо сейчас. Экраны говорят только с ней.
 *
 * Каждый ход доезжает до архива немедленно. Батчить нечего: событий за партию десятки,
 * а «продолжить партию» после убитого приложения работает ровно настолько, насколько
 * свежая запись лежит в базе.
 */
class GameSession(
    /**
     * Идентификатор записи в архиве. Открыт наружу затем, что после пересоздания активности
     * партию восстанавливают **по нему** — второго места, где живёт «какая партия сейчас
     * идёт», в приложении нет и заводить его не надо.
     */
    val id: String,
    private val game: Game,
    val catalog: RoleCatalog,
    private val archive: GameArchive,
) {

    private val _state = MutableStateFlow(game.state)
    val state: StateFlow<GameState> = _state

    /**
     * История партии как есть. Экрану конца партии она нужна не ради красоты: в состоянии
     * от смерти остаётся только `DeathCause`, а «снят ведущим» и «ушёл со стола» — это
     * `RemovalReason`, который живёт только в событии, и номера ночей вместе с ним.
     */
    val events: List<GameEvent> get() = game.events

    /**
     * Рассадка, с которой партия начиналась. `PlayerState` несёт только имя, а связь места
     * с карточкой клуба (`playerId`) живёт в событии `TableSet` — и нужна она затем, чтобы
     * экраны называли игрока второй формой имени, правленной руками (см. `SeatNames`).
     */
    val seats: List<Seat>
        get() = game.events.filterIsInstance<GameEvent.TableSet>().firstOrNull()?.seats.orEmpty()

    suspend fun commitNight(actions: List<NightAction>): NightOutcome =
        record { game.commitNight(actions) }

    suspend fun commitVote(rounds: List<VoteRound>, raiseAllAnswer: Boolean? = null): VoteStep =
        record { game.commitVote(rounds, raiseAllAnswer) }

    /**
     * Город отказался голосовать. Отдельный ход, а не голосование с пустым результатом:
     * движок пишет его событием `VoteSkipped`. Через тот же `record`, что
     * и остальные ходы, — отмена и запись в архив работают здесь как везде.
     */
    suspend fun skipVote(votesFor: Int, rounds: List<VoteRound> = emptyList()) =
        record { game.skipVote(votesFor, rounds) }

    suspend fun endDay() = record { game.endDay() }

    suspend fun removePlayer(seat: SeatNo, reason: me.strlnkv.mafia.engine.RemovalReason) =
        record { game.removePlayer(seat, reason) }

    /**
     * Ведущий даёт фол. Возвращает `true`, если место выбыло этим фолом — по порогу стола
     * или потому, что причина дисквалифицирующая.
     *
     * Событие одно на нажатие, и отмена снимает ровно его: выбывание досчитывает свёртка.
     */
    suspend fun giveFoul(seat: SeatNo, reason: me.strlnkv.mafia.engine.FoulReason): Boolean =
        record { game.giveFoul(seat, reason) }

    suspend fun undo() = record { game.undo() }

    // Bind the action to this session and this event. A replacement vote on the same
    // day can have exactly the same contents as the one that a stale tap referred to.
    internal class VoteReplay(val day: Int, val session: GameSession, val event: GameEvent)

    internal fun voteToReplay(): VoteReplay? {
        val night = state.value.phase as? Phase.Night ?: return null
        if (night.n <= 1 || winState() != WinState.Continue) return null
        val log = events
        val event = log.lastOrNull()
        val day = when (event) {
            is GameEvent.VoteResolved -> event.day
            is GameEvent.VoteSkipped -> event.day
            else -> return null
        }
        if (day != night.n - 1) return null
        // Undo must land on the corresponding day, even for an imported event stream.
        val prior = log.subList(0, log.lastIndex).lastOrNull {
            it !is GameEvent.FoulGiven && it !is GameEvent.PlayerRemoved
        }
        if (prior !is GameEvent.NightResolved || prior.night != day) return null
        return VoteReplay(day, this, event)
    }

    private val replayLock = Mutex()

    internal suspend fun replayVote(replay: VoteReplay): Boolean = replayLock.withLock {
        if (replay.session !== this) return false
        val current = voteToReplay() ?: return false
        if (current.event !== replay.event || current.day != replay.day) return false

        // Stage this specific undo outside the live game. A failed save must leave
        // the night and the original replay action intact. Ordinary undo is unchanged.
        val day = Game.from(events.dropLast(1))
        if (day.state.phase != Phase.Day(current.day)) return false
        currentCoroutineContext().ensureActive()
        // Once the write starts, publish its result even if the screen leaves.
        withContext(NonCancellable) {
            archive.save(id, day, finishedAt = null)
            game.undo()
            _state.value = game.state
        }
        true
    }

    suspend fun finish(finishedAt: Long) = record(finishedAt) { game.finish() }

    // The winning move and the archive close are separate writes. A restart can land between them.
    internal suspend fun finishIfDecided(finishedAt: Long): Boolean {
        val phase = state.value.phase
        if (phase == Phase.Finished) return true
        if (phase !is Phase.Day && phase !is Phase.Night) return false
        if (winState() == WinState.Continue) return false
        finish(finishedAt)
        return true
    }

    fun winState(): WinState = game.winState()

    fun nightPlan(): List<NightStep> = NightPlanner.plan(game.state, catalog)

    fun allowedTargets(step: NightStep, actorSeat: SeatNo): List<SeatNo> =
        NightPlanner.allowedTargets(game.state, catalog, step, actorSeat)

    /**
     * Ход, не доехавший до диска, не состоялся.
     *
     * Публиковать состояние до записи нельзя: упадёт запись — экран уже показал ведущему,
     * что ход прошёл, а перезапуск вернёт партию на ход назад. Расхождение тихое,
     * и заметит его ведущий посреди игры.
     *
     * Откат делается только если ход добавил событие: `undo` сам событий не добавляет,
     * и снимать за него ещё одно значило бы отменить лишнее.
     */
    private suspend fun <T> record(finishedAt: Long? = null, move: () -> T): T {
        val before = game.events.size
        val result = move()

        try {
            archive.save(id, game, finishedAt)
        } catch (failure: Throwable) {
            if (game.events.size > before) game.undo()
            _state.value = game.state
            throw failure
        }

        _state.value = game.state
        return result
    }

    companion object {

        /**
         * Сессия по записи архива: партия восстанавливается из собственных событий, а каталог
         * ролей берётся из `TableSet` той же записи — роли могли с тех пор поменяться, а архив
         * читается как записан.
         *
         * Живёт здесь, а не на главном экране: продолжают партию с двух экранов — с главного
         * и из архива, — и второй экземпляр этой сборки разошёлся бы с первым молча. Партия
         * при этом одна и та же: обе двери ведут к последней незакрытой (см.
         * `ArchiveEntry.resumable`), а `restore` берёт `id` и не спрашивает, кто её выбрал.
         *
         * null — записи с таким `id` нет. Бросает `IllegalArgumentException`, если запись есть,
         * но прочитать её нельзя: записана более новой сборкой, испорчена или пуста.
         */
        suspend fun restore(id: String, archive: GameArchive): GameSession? {
            val events = archive.loadEvents(id) ?: return null
            // `Game.from` первым делом требует `TableSet` и внятно бросает без него —
            // поэтому `first()` ниже уже безопасен.
            val game = Game.from(events)
            val roles = events.filterIsInstance<GameEvent.TableSet>().first().roles
            return GameSession(id, game, RoleCatalog.of(roles), archive)
        }
    }
}
