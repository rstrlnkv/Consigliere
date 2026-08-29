package me.strlnkv.mafia.app

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import me.strlnkv.mafia.data.GameArchive
import me.strlnkv.mafia.engine.Game
import me.strlnkv.mafia.engine.GameState
import me.strlnkv.mafia.engine.NightAction
import me.strlnkv.mafia.engine.NightOutcome
import me.strlnkv.mafia.engine.NightPlanner
import me.strlnkv.mafia.engine.NightStep
import me.strlnkv.mafia.engine.RoleCatalog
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
    private val id: String,
    private val game: Game,
    val catalog: RoleCatalog,
    private val archive: GameArchive,
) {

    private val _state = MutableStateFlow(game.state)
    val state: StateFlow<GameState> = _state

    suspend fun commitNight(actions: List<NightAction>): NightOutcome =
        record { game.commitNight(actions) }

    suspend fun commitVote(rounds: List<VoteRound>, raiseAllAnswer: Boolean? = null): VoteStep =
        record { game.commitVote(rounds, raiseAllAnswer) }

    suspend fun endDay() = record { game.endDay() }

    suspend fun removePlayer(seat: SeatNo, reason: me.strlnkv.mafia.engine.RemovalReason) =
        record { game.removePlayer(seat, reason) }

    suspend fun undo() = record { game.undo() }

    suspend fun finish(finishedAt: Long) {
        game.finish()
        _state.value = game.state
        archive.save(id, game, finishedAt)
    }

    fun winState(): WinState = game.winState()

    fun nightPlan(): List<NightStep> = NightPlanner.plan(game.state, catalog)

    fun allowedTargets(step: NightStep, actorSeat: SeatNo): List<SeatNo> =
        NightPlanner.allowedTargets(game.state, catalog, step, actorSeat)

    private suspend fun <T> record(move: () -> T): T {
        val result = move()
        _state.value = game.state
        archive.save(id, game, finishedAt = null)
        return result
    }
}
