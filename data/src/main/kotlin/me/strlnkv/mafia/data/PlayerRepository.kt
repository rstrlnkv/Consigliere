package me.strlnkv.mafia.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

interface PlayerRepository {
    fun observeAll(): Flow<List<ClubPlayer>>
    fun observeActive(): Flow<List<ClubPlayer>>

    /**
     * Короткое имя и вторая форма имени — забота того, кто заводит игрока: он их подставляет
     * правилом и показывает ведущему до сохранения. Умолчания здесь — не догадка, а имя как есть.
     *
     * Умолчание фамилии — пустая строка, и правила под неё нет: фамилию либо знают, либо
     * не спрашивали.
     */
    suspend fun add(
        name: String,
        shortName: String = name,
        accusative: String = name,
        surname: String = "",
        gender: Gender? = null,
    ): ClubPlayer

    /** Правка карточки целиком: все три имени, фамилия и род пишутся так, как их оставил ведущий. */
    suspend fun edit(
        id: String,
        name: String,
        shortName: String,
        accusative: String,
        surname: String,
        gender: Gender?,
    )

    suspend fun retire(id: String)

    /** Отставка — не пожизненная: промах пальцем по отставленному игроку не должен быть окончательным. */
    suspend fun unretire(id: String)

    /**
     * Удалить карточку насовсем — это **другое действие**, а не сильная отставка.
     *
     * Отставка говорит «больше не играет»: человек остаётся в клубе помеченным, его партии
     * считаются, вернуть его — одно касание. Удаление говорит «его не должно было быть»:
     * карточки не остаётся, и вернуть нечего.
     *
     * **Партии при этом не удаляются.** У мест в сыгранных партиях остаётся `playerId`,
     * которого больше нет ни в одной карточке, и человек в старой партии становится именем
     * без связи — тем же, чем в ней был гость. Статистика по нему пропадает: свод считает
     * по клубу, а его в клубе нет. Это осознанная цена удаления, и говорит о ней числом
     * диалог подтверждения.
     */
    suspend fun delete(id: String)
}

internal class RoomPlayerRepository(private val dao: PlayerDao) : PlayerRepository {

    override fun observeAll(): Flow<List<ClubPlayer>> = dao.observeAll().map { it.map(::toClubPlayer) }

    override fun observeActive(): Flow<List<ClubPlayer>> = dao.observeActive().map { it.map(::toClubPlayer) }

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
            // Пустая фамилия именем не подменяется: у короткого имени и второй формы
            // запасной вариант есть, у фамилии его нет — выдумывать её не из чего.
            surname = surname.trim(),
            gender = gender,
            active = true,
        )
        dao.insert(
            PlayerEntity(
                id = player.id,
                name = player.name,
                shortName = player.shortName,
                accusative = player.accusative,
                surname = player.surname,
                gender = player.gender?.name,
                active = player.active,
            ),
        )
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
        dao.edit(
            id = id,
            name = trimmed,
            shortName = shortName.trim().ifEmpty { trimmed },
            accusative = accusative.trim().ifEmpty { trimmed },
            surname = surname.trim(),
            gender = gender?.name,
        )
    }

    /** Из клуба игрок уходит, из архива — нет: партии с ним и статистика по ним остаются. */
    override suspend fun retire(id: String) = dao.retire(id)

    override suspend fun unretire(id: String) = dao.unretire(id)

    /** Уходит только карточка: таблица партий этим запросом не задета, каскада между ними нет. */
    override suspend fun delete(id: String) = dao.delete(id)
}

private fun toClubPlayer(entity: PlayerEntity) = ClubPlayer(
    id = entity.id,
    name = entity.name,
    shortName = entity.shortName,
    accusative = entity.accusative,
    surname = entity.surname,
    gender = enumOrNull<Gender>(entity.gender),
    active = entity.active,
)
