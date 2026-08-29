package me.strlnkv.mafia.engine

import kotlinx.serialization.Serializable

/**
 * `playerId` связывает место с игроком клуба. Без него склейка архива с ростером
 * идёт по имени, а это ломается на переименовании и на двух тёзках за одним столом.
 * Старые архивы прочитаются с `null` — обогатить их уже нечем.
 */
@Serializable
data class Seat(val no: SeatNo, val name: String, val playerId: String? = null)

sealed interface Phase {
    data object Setup : Phase
    data object RoleAssignment : Phase
    data class Night(val n: Int) : Phase
    data class Day(val n: Int) : Phase
    data class Vote(val n: Int) : Phase
    data object Finished : Phase
}

data class PlayerState(
    val seat: SeatNo,
    val name: String,
    val roleId: RoleId? = null,
    val alive: Boolean = true,
    val death: Death? = null,
    val usedAbilities: Set<Int> = emptySet(),
    val immortalityUsed: Boolean = false,
)

data class GameState(
    val config: TableConfig,
    val players: List<PlayerState>,
    val phase: Phase,
    val lastNightTargets: Map<SeatNo, SeatNo> = emptyMap(),
    val voteProtected: Set<SeatNo> = emptySet(),
    val winner: Faction? = null,
) {
    fun player(seat: SeatNo): PlayerState =
        players.firstOrNull { it.seat == seat }
            ?: throw IllegalArgumentException("Нет места ${seat.value}")

    val alivePlayers: List<PlayerState> get() = players.filter { it.alive }

    fun roleOf(seat: SeatNo, catalog: RoleCatalog): Role =
        catalog.role(player(seat).roleId ?: throw IllegalStateException("Роль не назначена: ${seat.value}"))
}
