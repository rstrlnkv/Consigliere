package me.strlnkv.mafia.app.club

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import me.strlnkv.mafia.data.ClubPlayer
import me.strlnkv.mafia.data.PlayerRepository

data class ClubUiState(
    val players: List<ClubPlayer> = emptyList(),
    val error: String? = null,
)

/**
 * Клуб существует затем, чтобы `Seat.playerId` было чем заполнять — без него партия
 * не попадёт в будущую статистику. Отставка — не удаление: `PlayerRepository.retire`
 * только гасит `active`, и партии, сыгранные с этим игроком, остаются в архиве.
 *
 * Состояние экрана держит полный список (`observeAll`) — отставленные видны и здесь,
 * помеченными, а не пропадают. Кто попадёт в выбор при рассадке, решает будущий экран
 * рассадки через `observeActive`; клуб этим списком не распоряжается.
 */
class ClubViewModel(private val repository: PlayerRepository) {

    private val _state = MutableStateFlow(ClubUiState())
    val state: StateFlow<ClubUiState> = _state

    suspend fun refresh() {
        _state.value = _state.value.copy(players = repository.observeAll().first(), error = null)
    }

    suspend fun add(name: String) {
        try {
            repository.add(name)
        } catch (invalid: IllegalArgumentException) {
            _state.value = _state.value.copy(error = invalid.message)
            return
        }
        refresh()
    }

    suspend fun rename(id: String, name: String) {
        try {
            repository.rename(id, name)
        } catch (invalid: IllegalArgumentException) {
            _state.value = _state.value.copy(error = invalid.message)
            return
        }
        refresh()
    }

    /** Без диалога подтверждения: обратимо по смыслу (партии остаются), и `unretire` — её пара. */
    suspend fun retire(id: String) {
        repository.retire(id)
        refresh()
    }

    suspend fun unretire(id: String) {
        repository.unretire(id)
        refresh()
    }
}
