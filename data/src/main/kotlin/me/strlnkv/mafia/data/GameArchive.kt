package me.strlnkv.mafia.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import me.strlnkv.mafia.engine.Engine
import me.strlnkv.mafia.engine.EventCodec
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.Game
import me.strlnkv.mafia.engine.GameEvent

interface GameArchive {
    fun observeAll(): Flow<List<ArchivedGame>>

    /**
     * Заводит строку архива до первого автосохранения. `startedAt` ставится один раз здесь,
     * а не при каждом `save` — тот вызывается десятки раз за партию, и любая его ошибка
     * молча переписала бы время начала.
     */
    /**
     * Завести партию — и, если она уже собрана, записать её той же строкой. Заведение и первая
     * запись двумя вызовами оставляли щель, в которой падение давало строку без событий:
     * «Продолжить» на главном показывал ошибку, архив — нечитаемую и неудаляемую партию.
     */
    suspend fun create(id: String, startedAt: Long, game: Game? = null)

    /** Партия должна быть заведена через `create` заранее — `save` только правит её. */
    suspend fun save(id: String, game: Game, finishedAt: Long?)

    /**
     * Партия по идентификатору, или null, если такой нет.
     *
     * Бросает, если запись есть, но прочитать её нельзя: она записана более новой версией
     * (`IllegalArgumentException`) или испорчена (`SerializationException`). Отличать «нет партии»
     * от «партия есть и сломана» вызывающему нужно: первое — обычное дело, второе — повод
     * предложить удалить запись, а не молча показать пустой экран.
     */
    suspend fun load(id: String): Game?

    /**
     * Сырые события партии без прогона через редьюсер — статистике нужны только
     * `TableSet`, `RolesAssigned` и `GameFinished`, а собирать ради них весь `GameState`
     * дороже, чем один раз пройтись по списку самому.
     *
     * Бросает при тех же условиях, что и `load`.
     */
    suspend fun loadEvents(id: String): List<GameEvent>?

    suspend fun unfinished(): ArchivedGame?
    suspend fun delete(id: String)
}

internal class RoomGameArchive(private val dao: GameDao) : GameArchive {

    override fun observeAll(): Flow<List<ArchivedGame>> = dao.observeAll().map { it.map(::toArchivedGame) }

    override suspend fun create(id: String, startedAt: Long, game: Game?) {
        dao.upsert(
            GameEntity(
                id = id,
                startedAt = startedAt,
                finishedAt = null,
                playerCount = game?.state?.players?.size ?: 0,
                winner = game?.state?.winner?.name,
                schemaVersion = Engine.SCHEMA_VERSION,
                events = EventCodec.encode(game?.events.orEmpty()),
            )
        )
    }

    override suspend fun save(id: String, game: Game, finishedAt: Long?) {
        val existing = checkNotNull(dao.byId(id)) {
            "Game $id was never created: call create(id, startedAt) first"
        }
        dao.upsert(
            existing.copy(
                finishedAt = finishedAt,
                playerCount = game.state.players.size,
                winner = game.state.winner?.name,
                schemaVersion = Engine.SCHEMA_VERSION,
                events = EventCodec.encode(game.events),
            )
        )
    }

    override suspend fun load(id: String): Game? {
        val row = readableRow(id) ?: return null
        return Game.from(EventCodec.decode(row.events))
    }

    override suspend fun loadEvents(id: String): List<GameEvent>? {
        val row = readableRow(id) ?: return null
        return EventCodec.decode(row.events)
    }

    private suspend fun readableRow(id: String): GameEntity? {
        val row = dao.byId(id) ?: return null
        require(row.schemaVersion <= Engine.SCHEMA_VERSION) {
            "The game was recorded by a newer version of the app: ${row.schemaVersion}"
        }
        return row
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
