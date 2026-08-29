package me.strlnkv.mafia.app.main

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import me.strlnkv.mafia.app.GameSession
import me.strlnkv.mafia.data.ArchivedGame
import me.strlnkv.mafia.data.GameArchive
import me.strlnkv.mafia.engine.Game
import me.strlnkv.mafia.engine.GameEvent
import me.strlnkv.mafia.engine.RoleCatalog

data class MainUiState(
    val resumable: ArchivedGame? = null,
    val error: String? = null,
)

/**
 * Состояние главного экрана. Настоящая работа здесь одна — «продолжить партию»: убедиться,
 * что недоигранная партия действительно читается, прежде чем предложить кнопку, нажатие
 * на которую тут же уронит экран.
 *
 * Битый архив — не исключение экрану, а состояние: ведущему нужен рабочий главный экран,
 * а не краш при запуске.
 */
class MainViewModel(private val archive: GameArchive) {

    private val _state = MutableStateFlow(MainUiState())
    val state: StateFlow<MainUiState> = _state

    suspend fun refresh() {
        val unfinished = archive.unfinished()
        if (unfinished == null || !unfinished.readable) {
            _state.value = MainUiState(resumable = null)
            return
        }

        _state.value = try {
            // Не только запись есть — она ещё и читается: `unfinished()` не разбирает
            // события, и битый архив всплывает только здесь.
            archive.loadEvents(unfinished.id)
            MainUiState(resumable = unfinished)
        } catch (broken: IllegalArgumentException) {
            MainUiState(error = "Недоигранную партию не удалось прочитать: ${broken.message}")
        }
    }

    /** Восстанавливает сессию по партии из [MainUiState.resumable], или `null`, если продолжать нечего. */
    suspend fun resume(): GameSession? {
        val id = state.value.resumable?.id ?: return null

        return try {
            val events = archive.loadEvents(id) ?: return null
            val tableSet = events.filterIsInstance<GameEvent.TableSet>().first()
            GameSession(id, Game.from(events), RoleCatalog.of(tableSet.roles), archive)
        } catch (broken: IllegalArgumentException) {
            _state.value = MainUiState(error = "Недоигранную партию не удалось прочитать: ${broken.message}")
            null
        }
    }
}
