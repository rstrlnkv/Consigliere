package me.strlnkv.mafia.app.main

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.StateFlow
import me.strlnkv.mafia.app.GameSession
import me.strlnkv.mafia.data.ArchivedGame
import me.strlnkv.mafia.data.GameArchive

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
class MainViewModel(private val archive: GameArchive,
    /** Свёртка архива идёт не на главном потоке: она линейна по числу партий (AUDIT 2.4). */
    private val background: CoroutineDispatcher = Dispatchers.Default,
) {

    private val _state = MutableStateFlow(MainUiState())
    val state: StateFlow<MainUiState> = _state

    suspend fun refresh() = withContext(background) {
        val unfinished = archive.unfinished()
        if (unfinished == null || !unfinished.readable) {
            _state.value = MainUiState(resumable = null)
            return@withContext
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
    suspend fun resume(): GameSession? = withContext(background) {
        val id = state.value.resumable?.id ?: return@withContext null

        return@withContext try {
            GameSession.restore(id, archive)
        } catch (broken: IllegalArgumentException) {
            _state.value = MainUiState(error = "Недоигранную партию не удалось прочитать: ${broken.message}")
            null
        }
    }
}
