package me.strlnkv.mafia.app.club

import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import me.strlnkv.mafia.data.ClubPlayer
import me.strlnkv.mafia.data.PlayerRepository

/**
 * Тестовый двойник [PlayerRepository]. Robolectric не нужен: правила («имя не пустое»,
 * «отставка не удаляет») повторяют `RoomPlayerRepository` ровно настолько, чтобы тест
 * ViewModel проверял её обработку ошибок, а не саму реализацию хранилища.
 */
class FakePlayerRepository : PlayerRepository {

    private val _all = MutableStateFlow<List<ClubPlayer>>(emptyList())

    override fun observeAll(): Flow<List<ClubPlayer>> = _all

    override fun observeActive(): Flow<List<ClubPlayer>> = _all.map { players -> players.filter { it.active } }

    override suspend fun add(name: String): ClubPlayer {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "У игрока должно быть имя" }

        val player = ClubPlayer(id = UUID.randomUUID().toString(), name = trimmed, active = true)
        _all.value = _all.value + player
        return player
    }

    override suspend fun rename(id: String, name: String) {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "У игрока должно быть имя" }
        _all.value = _all.value.map { if (it.id == id) it.copy(name = trimmed) else it }
    }

    override suspend fun retire(id: String) {
        _all.value = _all.value.map { if (it.id == id) it.copy(active = false) else it }
    }

    override suspend fun unretire(id: String) {
        _all.value = _all.value.map { if (it.id == id) it.copy(active = true) else it }
    }
}
