package me.strlnkv.mafia.app.club

import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import me.strlnkv.mafia.data.ClubPlayer
import me.strlnkv.mafia.data.Gender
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

    override suspend fun add(
        name: String,
        shortName: String,
        accusative: String,
        surname: String,
        gender: Gender?,
    ): ClubPlayer {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "A player must have a name" }

        val player = ClubPlayer(
            id = UUID.randomUUID().toString(),
            name = trimmed,
            shortName = shortName.trim().ifEmpty { trimmed },
            accusative = accusative.trim().ifEmpty { trimmed },
            surname = surname.trim(),
            gender = gender,
            active = true,
        )
        _all.value = _all.value + player
        return player
    }

    override suspend fun edit(
        id: String,
        name: String,
        shortName: String,
        accusative: String,
        surname: String,
        gender: Gender?,
    ) {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "A player must have a name" }
        _all.value = _all.value.map {
            if (it.id != id) {
                it
            } else {
                it.copy(
                    name = trimmed,
                    shortName = shortName.trim().ifEmpty { trimmed },
                    accusative = accusative.trim().ifEmpty { trimmed },
                    surname = surname.trim(),
                    gender = gender,
                )
            }
        }
    }

    override suspend fun retire(id: String) {
        _all.value = _all.value.map { if (it.id == id) it.copy(active = false) else it }
    }

    override suspend fun unretire(id: String) {
        _all.value = _all.value.map { if (it.id == id) it.copy(active = true) else it }
    }

    override suspend fun delete(id: String) {
        _all.value = _all.value.filterNot { it.id == id }
    }
}
