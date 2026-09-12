package me.strlnkv.mafia.app.main

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.StateFlow
import me.strlnkv.mafia.app.GameSession
import me.strlnkv.mafia.app.common.reasonOf
import me.strlnkv.mafia.data.ArchivedGame
import me.strlnkv.mafia.data.GameArchive
import me.strlnkv.mafia.engine.Game
import me.strlnkv.mafia.engine.Phase

/**
 * Где стоит незакрытая партия: фаза и сколько человек ещё в игре.
 *
 * Считается из событий, которые всё равно читаются ради проверки читаемости —
 * второго обхода архива на это не требуется.
 */
data class Standing(val phase: Phase, val alive: Int, val total: Int)

data class MainUiState(
    val resumable: ArchivedGame? = null,
    val standing: Standing? = null,
    val error: String? = null,
)

/**
 * Состояние главного экрана. Настоящая работа здесь одна — «продолжить партию»: убедиться,
 * что недоигранная партия действительно читается, прежде чем предложить кнопку, нажатие
 * на которую тут же уронит экран.
 *
 * Битый архив — не исключение экрану, а состояние: ведущему нужен рабочий главный экран,
 * а не краш при запуске.
 *
 * **Task 19, Stage 3.** [unreadable] is the one word this class needs from resources, and it
 * is handed in by the caller rather than looked up here: a view model has no `Context`, and
 * Stage 2 already drew this line once for `CustomRoleRepository.catalog` — a resource is read
 * where there is a `Context` or a composable scope, never reached for from a plain class.
 * `MafiaApp.kt`, which builds this view model, has that scope and reads `R.string.main_unreadable`
 * with `stringResource` before the constructor call.
 *
 * [unreadableTemplate] is [unreadable]'s companion for the two places below that also carry the
 * broken archive's own message ([refresh], [resume]) — Task 19, Stage 5, part B: `:data`'s
 * refusal now stands inside a localized `%1$s` wrapper rather than glued onto [unreadable] by
 * hand with a bare `$` interpolation.
 *
 * [refusalReasonUnknown] is what [unreadableTemplate] falls back to when the caught exception's
 * own `message` is `null` (Stage 5, part B, tester's second round): a `:data` refusal reaching
 * here through `Game.from`/`GameSession.restore` is a legal instance with none, and
 * `broken::class.simpleName` — tried first — is nullable too (an anonymous subclass has none).
 * `common/Refusal.kt`, resolved by the same caller as [unreadableTemplate].
 */
class MainViewModel(
    private val archive: GameArchive,
    private val unreadable: String,
    private val unreadableTemplate: String,
    private val refusalReasonUnknown: String,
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
            //
            // **Отсюда же берётся всё, что нужно карточке продолжения.** Прежде разбор
            // событий делался ради одного `true` и выбрасывался; фаза и живые лежат
            // ровно в нём, и второго чтения архива на них не нужно.
            // `loadEvents` отдаёт null, когда запись не читается. Прежде результат
            // выбрасывался, и такая запись молча считалась годной — до первого нажатия
            // на «Продолжить».
            val events = archive.loadEvents(unfinished.id)
                ?: return@withContext run { _state.value = MainUiState(error = unreadable) }
            val replayed = Game.from(events)
            MainUiState(
                resumable = unfinished,
                standing = Standing(
                    phase = replayed.state.phase,
                    alive = replayed.state.alivePlayers.size,
                    total = replayed.state.players.size,
                ),
            )
        } catch (broken: IllegalArgumentException) {
            MainUiState(error = unreadableTemplate.format(reasonOf(broken, refusalReasonUnknown)))
        }
    }

    /** Восстанавливает сессию по партии из [MainUiState.resumable], или `null`, если продолжать нечего. */
    suspend fun resume(): GameSession? = withContext(background) {
        val id = state.value.resumable?.id ?: return@withContext null

        return@withContext try {
            GameSession.restore(id, archive)
        } catch (broken: IllegalArgumentException) {
            _state.value = MainUiState(error = unreadableTemplate.format(reasonOf(broken, refusalReasonUnknown)))
            null
        }
    }
}
