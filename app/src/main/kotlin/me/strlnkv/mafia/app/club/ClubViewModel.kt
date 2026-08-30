package me.strlnkv.mafia.app.club

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import me.strlnkv.mafia.data.ClubPlayer
import me.strlnkv.mafia.data.Gender
import me.strlnkv.mafia.data.PlayerRepository

data class ClubUiState(
    val players: List<ClubPlayer> = emptyList(),
    val error: String? = null,
    /**
     * false — клуб ещё не читали. Пустой клуб и непрочитанный клуб выглядят одинаково,
     * а отвечать на них надо по-разному: на первый — словами о том, зачем его заполнять,
     * на второй — молчанием до прихода списка.
     */
    val loaded: Boolean = false,
)

/**
 * Клуб существует затем, чтобы `Seat.playerId` было чем заполнять — без него партия
 * не попадёт в будущую статистику. Отставка — не удаление: `PlayerRepository.retire`
 * только гасит `active`, и партии, сыгранные с этим игроком, остаются в архиве.
 *
 * Состояние экрана держит полный список (`observeAll`) — отставленные видны и здесь,
 * помеченными, а не пропадают. Кто попадёт в выбор при рассадке, решает экран
 * рассадки через `observeActive`; клуб этим списком не распоряжается.
 *
 * Пустое короткое имя или пустая вторая форма означают «поставь по правилу», а не пустое
 * имя за столом: правило здесь последнее слово только тогда, когда своего слова нет.
 */
class ClubViewModel(private val repository: PlayerRepository) {

    private val _state = MutableStateFlow(ClubUiState())
    val state: StateFlow<ClubUiState> = _state

    suspend fun refresh() {
        _state.value = _state.value.copy(
            players = repository.observeAll().first(),
            error = null,
            loaded = true,
        )
    }

    suspend fun add(
        name: String,
        shortName: String = "",
        accusative: String = "",
        gender: Gender? = null,
    ) {
        try {
            repository.add(
                name = name,
                shortName = shortName.ifBlank { name },
                accusative = accusative.ifBlank { accusativeOf(name) },
                gender = gender,
            )
        } catch (invalid: IllegalArgumentException) {
            _state.value = _state.value.copy(error = invalid.message)
            return
        }
        refresh()
    }

    suspend fun add(draft: PlayerDraft) =
        add(draft.name, draft.shortName, draft.accusative, draft.gender)

    /** Правка карточки целиком: правило по ней больше не проходит, кроме опустошённых полей. */
    suspend fun edit(id: String, name: String, shortName: String, accusative: String, gender: Gender?) {
        try {
            repository.edit(
                id = id,
                name = name,
                shortName = shortName.ifBlank { name },
                accusative = accusative.ifBlank { accusativeOf(name) },
                gender = gender,
            )
        } catch (invalid: IllegalArgumentException) {
            _state.value = _state.value.copy(error = invalid.message)
            return
        }
        refresh()
    }

    suspend fun edit(id: String, draft: PlayerDraft) =
        edit(id, draft.name, draft.shortName, draft.accusative, draft.gender)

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
