package me.strlnkv.mafia.app.setup

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import me.strlnkv.mafia.data.ClubPlayer
import me.strlnkv.mafia.engine.Seat
import me.strlnkv.mafia.engine.SeatNo

/**
 * Одно место за столом до того, как оно превратилось в `Seat` движка. Пустое место
 * (`name` пуст) не рассажено, и это нормальное, а не ошибочное состояние — экран
 * заполняется по одному.
 */
data class SeatSlot(val name: String = "", val playerId: String? = null) {
    val isSeated: Boolean get() = name.isNotBlank()
}

data class SeatingUiState(
    val slots: List<SeatSlot> = emptyList(),
    val requiredCount: Int = 0,
    val error: String? = null,
) {
    val seatedCount: Int get() = slots.count { it.isSeated }

    /** Число рассаженных должно совпасть с составом из настройки стола, иначе «дальше» закрыта. */
    val canProceed: Boolean get() = requiredCount > 0 && seatedCount == requiredCount
}

/**
 * Кто сегодня за столом и на каком месте. Места — фиксированный список позиций 1..N,
 * N берётся из настройки стола: экран не решает, сколько человек играет, он их рассаживает.
 *
 * Номер места — это позиция в списке ([seats] нумерует по индексу, `+1`), а не что-то,
 * что закрепляется за игроком навсегда. Поэтому перетаскивание ([move]) само по себе
 * гарантирует «без дыр»: пока список слотов не меняет длину, номера остаются 1..N.
 */
class SeatingViewModel(requiredCount: Int) {

    var state: SeatingUiState by mutableStateOf(
        SeatingUiState(slots = List(requiredCount) { SeatSlot() }, requiredCount = requiredCount)
    )
        private set

    /**
     * Игрок клуба несёт `playerId` в место — без него партия не попадёт в статистику.
     * Один и тот же игрок клуба не может сидеть на двух местах одновременно: если он уже
     * где-то сидит, попытка тихо его не двигает — место, откуда его хотели забрать, экран
     * должен освободить сам ([assignGuest] с пустым именем), и тогда пересадка пройдёт.
     */
    fun assignClubPlayer(index: Int, player: ClubPlayer) {
        val elsewhere = state.slots.withIndex().any { (i, slot) -> i != index && slot.playerId == player.id }
        if (elsewhere) {
            state = state.copy(error = "«${player.name}» уже сидит за этим столом")
            return
        }
        setSlot(index, SeatSlot(name = player.name, playerId = player.id))
    }

    /** Гость клуба не знает: `playerId` не заполняется, и это нормально. Пустое имя освобождает место. */
    fun assignGuest(index: Int, name: String) {
        val trimmed = name.trim()
        setSlot(index, if (trimmed.isEmpty()) SeatSlot() else SeatSlot(name = trimmed))
    }

    fun move(from: Int, to: Int) {
        val mutable = state.slots.toMutableList()
        val item = mutable.removeAt(from)
        mutable.add(to, item)
        state = state.copy(slots = mutable)
    }

    /** Итоговые места движка. Вызывать только когда [SeatingUiState.canProceed] — иначе список неполон. */
    fun seats(): List<Seat> = state.slots.mapIndexed { index, slot ->
        Seat(SeatNo(index + 1), slot.name, slot.playerId)
    }

    private fun setSlot(index: Int, slot: SeatSlot) {
        val mutable = state.slots.toMutableList()
        mutable[index] = slot
        state = state.copy(slots = mutable, error = null)
    }
}
