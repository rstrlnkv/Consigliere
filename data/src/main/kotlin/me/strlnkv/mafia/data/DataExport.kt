package me.strlnkv.mafia.data

import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Выгрузка всего, что приложение помнит о клубе, — **одним файлом и в читаемом виде**.
 *
 * Страховки от потери телефона у клуба не было вовсе: архив живёт в базе приложения, и
 * вместе с телефоном пропадает всё, что клуб сыграл. Выгрузка эту дыру закрывает самым
 * дешёвым способом: файл, который ведущий кладёт куда хочет.
 *
 * **Партии выгружаются тем самым текстом, который лежит в базе**, а не пересобранным из
 * разобранных событий. Пересборка означала бы второй кодек рядом с `EventCodec`, и первым
 * же расхождением этих двух стала бы партия, которую выгрузили и не смогли прочесть обратно.
 * Версия схемы едет рядом с каждой партией по той же причине: без неё читатель не знает,
 * чем разбирать.
 *
 * **Настройки ведущего в выгрузку не идут.** Это свойства телефона — яркость, масштаб
 * шрифта, длина речи, — и восстанавливать их на другом телефоне бессмысленно; скрытые роли
 * едут, потому что это свойство клуба, а не устройства.
 */
@Serializable
data class DataExport(
    /** Версия формата **выгрузки**, а не формата партии: у партий своя, в каждой записи. */
    val version: Int = FORMAT_VERSION,
    val exportedAt: Long,
    val players: List<ExportedPlayer>,
    val games: List<ExportedGame>,
    val customRoles: List<ExportedRole>,
    val hiddenRoles: List<String>,
) {
    companion object {
        const val FORMAT_VERSION = 1
    }
}

@Serializable
data class ExportedPlayer(
    val id: String,
    val name: String,
    val shortName: String,
    val accusative: String,
    val surname: String,
    val gender: String?,
    val active: Boolean,
)

@Serializable
data class ExportedGame(
    val id: String,
    val startedAt: Long,
    val finishedAt: Long?,
    val playerCount: Int,
    val winner: String?,
    val schemaVersion: Int,
    /** События партии как они лежат в базе. Разбирать их — работа `EventCodec`. */
    val events: String,
)

@Serializable
data class ExportedRole(val id: String, val json: String)

/**
 * Собирает выгрузку. Отдельным типом, а не методом репозитория: выгрузка читает **все три**
 * хранилища сразу, и принадлежит она поэтому не одному из них, а сборке.
 *
 * @param at когда выгружено. Приходит снаружи, потому что часы — это тоже устройство:
 *   собранная здесь метка сделала бы результат невоспроизводимым, а тест — нечестным.
 */
class DataExporter internal constructor(
    private val players: PlayerRepository,
    private val games: GameDao,
    private val roles: CustomRoleDao,
    private val settings: SettingsRepository,
) {
    suspend fun snapshot(at: Long): DataExport = DataExport(
        exportedAt = at,
        players = players.observeAll().first().map { player ->
            ExportedPlayer(
                id = player.id,
                name = player.name,
                shortName = player.shortName,
                accusative = player.accusative,
                surname = player.surname,
                gender = player.gender?.name,
                active = player.active,
            )
        },
        games = games.observeAll().first().map { game ->
            ExportedGame(
                id = game.id,
                startedAt = game.startedAt,
                finishedAt = game.finishedAt,
                playerCount = game.playerCount,
                winner = game.winner,
                schemaVersion = game.schemaVersion,
                events = game.events,
            )
        },
        customRoles = roles.observeAll().first().map { ExportedRole(it.id, it.json) },
        hiddenRoles = settings.observe().first().hiddenRoles.map { it.value }.sorted(),
    )

    /**
     * Готовый текст файла.
     *
     * С отступами, а не в одну строку: файл этот открывают глазами — за тем и выгружают,
     * чтобы убедиться, что архив цел, — и одна строка на весь клуб не открывается ничем.
     */
    suspend fun json(at: Long): String = PRETTY.encodeToString(snapshot(at))

    private companion object {
        val PRETTY = Json { prettyPrint = true; encodeDefaults = true }
    }
}
