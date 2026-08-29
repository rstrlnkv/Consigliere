package me.strlnkv.mafia.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import me.strlnkv.mafia.engine.Engine
import me.strlnkv.mafia.engine.EventCodec
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.Game

interface GameArchive {
    fun observeAll(): Flow<List<ArchivedGame>>
    suspend fun save(id: String, game: Game, startedAt: Long, finishedAt: Long?)

    /**
     * Партия по идентификатору, или null, если такой нет.
     *
     * Бросает, если запись есть, но прочитать её нельзя: она записана более новой версией
     * (`IllegalArgumentException`) или испорчена (`SerializationException`). Отличать «нет партии»
     * от «партия есть и сломана» вызывающему нужно: первое — обычное дело, второе — повод
     * предложить удалить запись, а не молча показать пустой экран.
     */
    suspend fun load(id: String): Game?
    suspend fun unfinished(): ArchivedGame?
    suspend fun delete(id: String)
}

internal class RoomGameArchive(private val dao: GameDao) : GameArchive {

    override fun observeAll(): Flow<List<ArchivedGame>> = dao.observeAll().map { it.map(::toArchivedGame) }

    /**
     * Время ставит вызывающий, а не хранилище: движок и архив остаются без часов,
     * и партию можно записать задним числом или прогнать в тесте с фиксированной датой.
     */
    override suspend fun save(id: String, game: Game, startedAt: Long, finishedAt: Long?) {
        dao.upsert(
            GameEntity(
                id = id,
                startedAt = startedAt,
                finishedAt = finishedAt,
                playerCount = game.state.players.size,
                winner = game.state.winner?.name,
                schemaVersion = Engine.SCHEMA_VERSION,
                events = EventCodec.encode(game.events),
            )
        )
    }

    override suspend fun load(id: String): Game? {
        val row = dao.byId(id) ?: return null
        require(row.schemaVersion <= Engine.SCHEMA_VERSION) {
            "Партия записана более новой версией приложения: ${row.schemaVersion}"
        }
        return Game.from(EventCodec.decode(row.events))
    }

    override suspend fun unfinished(): ArchivedGame? = dao.newestUnfinished()?.let(::toArchivedGame)

    override suspend fun delete(id: String) = dao.delete(id)
}

private fun toArchivedGame(entity: GameEntity) = ArchivedGame(
    id = entity.id,
    startedAt = entity.startedAt,
    finishedAt = entity.finishedAt,
    playerCount = entity.playerCount,
    winner = enumOrNull<Faction>(entity.winner),
    readable = entity.schemaVersion <= Engine.SCHEMA_VERSION,
)
