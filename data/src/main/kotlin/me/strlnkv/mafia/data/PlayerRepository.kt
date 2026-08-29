package me.strlnkv.mafia.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

interface PlayerRepository {
    fun observeAll(): Flow<List<ClubPlayer>>
    fun observeActive(): Flow<List<ClubPlayer>>
    suspend fun add(name: String): ClubPlayer
    suspend fun rename(id: String, name: String)
    suspend fun retire(id: String)

    /** Отставка — не пожизненная: промах пальцем по отставленному игроку не должен быть окончательным. */
    suspend fun unretire(id: String)
}

internal class RoomPlayerRepository(private val dao: PlayerDao) : PlayerRepository {

    override fun observeAll(): Flow<List<ClubPlayer>> = dao.observeAll().map { it.map(::toClubPlayer) }

    override fun observeActive(): Flow<List<ClubPlayer>> = dao.observeActive().map { it.map(::toClubPlayer) }

    override suspend fun add(name: String): ClubPlayer {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "У игрока должно быть имя" }

        val player = ClubPlayer(id = UUID.randomUUID().toString(), name = trimmed, active = true)
        dao.insert(PlayerEntity(player.id, player.name, player.active))
        return player
    }

    override suspend fun rename(id: String, name: String) {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "У игрока должно быть имя" }
        dao.rename(id, trimmed)
    }

    /** Из клуба игрок уходит, из архива — нет: партии с ним и статистика по ним остаются. */
    override suspend fun retire(id: String) = dao.retire(id)

    override suspend fun unretire(id: String) = dao.unretire(id)
}

private fun toClubPlayer(entity: PlayerEntity) = ClubPlayer(entity.id, entity.name, entity.active)
