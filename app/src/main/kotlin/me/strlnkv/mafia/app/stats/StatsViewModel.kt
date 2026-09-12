package me.strlnkv.mafia.app.stats

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import me.strlnkv.mafia.app.common.reasonOf
import me.strlnkv.mafia.data.ArchivedGame
import me.strlnkv.mafia.data.GameArchive
import me.strlnkv.mafia.data.PlayerRepository
import me.strlnkv.mafia.engine.GameEvent
import me.strlnkv.mafia.engine.RoleCatalog

data class StatsUiState(
    /** Кого не звали дольше всех — первое, на что смотрит ведущий перед вечером. */
    val notCalled: List<PlayerStats> = emptyList(),
    val table: List<PlayerStats> = emptyList(),
    /** Сколько партий в архиве всего. */
    val total: Int = 0,
    /** Сколько из них пошло в счёт. */
    val counted: Int = 0,
    /** Закрытые партии, сыгранные одними гостями: приписать их в клубе некому. */
    val guestOnly: Int = 0,
    /** Незакрытые: победителя нет, считать нечего. */
    val unfinished: Int = 0,
    /** Нечитаемые: записаны более новой сборкой или испорчены. */
    val unreadable: Int = 0,
    /** Пояс, в котором экран печатает дату последней партии. */
    val zone: ZoneId = ZoneId.systemDefault(),
    /** Сегодняшний день — от него отсчитываются «сегодня» и «вчера» в подписях. */
    // `LocalDate.EPOCH` — Java 9, а на Android она появилась только в API 36.
    // При `minSdk 26` обращение к ней роняет приложение на старте: поля просто нет.
    val today: LocalDate = LocalDate.ofEpochDay(0),
    /** false — архив ещё не читали. Пустой экран и пустая статистика это разные вещи. */
    val loaded: Boolean = false,
    /**
     * Чтение отказало. **Третье состояние, а не оттенок пустого:** без него экран при
     * отказе репозитория говорил «Считать пока нечего» — то есть врал спокойным текстом.
     * Клуб и архив такое состояние держат с самого начала.
     */
    val error: String? = null,
)

/**
 * Статистика клуба по архиву партий.
 *
 * **Считается из архива, а не из отдельной таблицы** — записанное решение проекта.
 * Счётчики, которые велись бы параллельно с игрой, разошлись бы с историей при первой же
 * отмене хода, и разошлись бы молча.
 *
 * Архив читается **одним снимком на открытие экрана** (`observeAll().first()`), как в
 * `ArchiveViewModel`. Свёртка всех партий — работа не на каждый кадр: подписка пересчитывала
 * бы весь клуб при каждом автосохранении идущей партии. Когда партий станет столько, что и
 * один такой проход будет заметен, лечится это страницами, а не полем в базе.
 *
 * Клуб берётся целиком (`observeAll`, не `observeActive`): отставленный игрок из клуба ушёл,
 * а из архива — нет, и его партии в таблице остаются. Звать его больше некуда — за это
 * отвечает [notCalledLately].
 */
class StatsViewModel(
    private val archive: GameArchive,
    private val players: PlayerRepository,
    /**
     * Words this view model has no `Context` to resolve — Task 19, Stage 5, part B, tester's
     * third round: the same shape [me.strlnkv.mafia.app.club.ClubViewModel]'s
     * `playerSaveFailedTemplate` already draws, for `players.observeAll()`'s own refusal.
     */
    private val clubReadFailedTemplate: String,
    /** [clubReadFailedTemplate]'s twin for `archive.observeAll()`'s own refusal. */
    private val archiveReadFailedTemplate: String,
    /**
     * What both templates above fall back to when the caught exception's own `message` is
     * `null` — `common/Refusal.kt`, resolved by the same caller as the templates.
     */
    private val refusalReasonUnknown: String,
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val now: () -> Long = System::currentTimeMillis,
    /** Свёртка архива идёт не на главном потоке: она линейна по числу партий (AUDIT 2.4). */
    private val background: CoroutineDispatcher = Dispatchers.Default,
) {

    private val _state = MutableStateFlow(StatsUiState())
    val state: StateFlow<StatsUiState> = _state

    // Свёртка идёт не на главном потоке (`background`), а чтение обоих источников
    // остаётся под разбором ошибок: сломанный архив показывается строкой, а не падением.
    suspend fun refresh() = withContext(background) {
        // Task 19, Stage 3: this field is set and never read by any screen — `StatsScreen.kt`
        // has no `state.error` display, unlike `ClubScreen.kt`'s (noted, not fixed — out of
        // this task's scope). Framed through a localized template regardless (Task 19, Stage 5,
        // part B, tester's third round): the widened RefusalWrapperTest scan catches a raw
        // glued message on any screen, read or not, and a field with no consumer is still
        // not licence for the string it holds to be a hard-coded English sentence.
        val club = try {
            players.observeAll().first()
        } catch (broken: Exception) {
            _state.value = StatsUiState(
                loaded = true,
                error = clubReadFailedTemplate.format(reasonOf(broken, refusalReasonUnknown)),
            )
            return@withContext
        }
        val archived = try {
            archive.observeAll().first()
        } catch (broken: Exception) {
            _state.value = StatsUiState(
                loaded = true,
                error = archiveReadFailedTemplate.format(reasonOf(broken, refusalReasonUnknown)),
            )
            return@withContext
        }

        val counted = mutableListOf<CountedGame>()
        var unfinished = 0
        var unreadable = 0
        var guestOnly = 0

        for (game in archived) {
            when (val read = read(game)) {
                is Read.Counted -> counted += read.game
                Read.Guests -> guestOnly++
                Read.Unfinished -> unfinished++
                Read.Unreadable -> unreadable++
            }
        }

        val table = tally(counted, club)
        val today = Instant.ofEpochMilli(now()).atZone(zone).toLocalDate()
        _state.value = StatsUiState(
            notCalled = notCalledLately(table, todayStart = today.atStartOfDay(zone).toInstant().toEpochMilli()),
            table = table,
            total = archived.size,
            counted = counted.size,
            unfinished = unfinished,
            unreadable = unreadable,
            guestOnly = guestOnly,
            zone = zone,
            today = today,
            loaded = true,
        )
    }

    /** Четыре судьбы записи, и все четыре — рабочие состояния экрана, а не его отказы. */
    private sealed interface Read {
        data class Counted(val game: CountedGame) : Read

        /**
         * Закрытая партия, за столом которой не было ни одного человека из клуба.
         * Считать её «пошедшей в счёт» значит сказать «в счёт: 3 партии из 3» над
         * таблицей, где у каждого по две: партия была, приписать её некому.
         */
        data object Guests : Read
        data object Unfinished : Read
        data object Unreadable : Read
    }

    /**
     * Ни одна запись не имеет права уронить экран. Нечитаемая пропускается и попадает
     * в счётчик наверху — тихо не считать её значит показать «по 4 партиям из 14» там,
     * где на самом деле их 13, и никто не узнает, куда делась партия.
     */
    private suspend fun read(game: ArchivedGame): Read {
        if (!game.readable) return Read.Unreadable

        return try {
            val events = archive.loadEvents(game.id) ?: return Read.Unreadable
            val counted = countedGame(events, playedAt = game.startedAt) ?: return Read.Unfinished
            if (counted.seats.isEmpty()) Read.Guests else Read.Counted(counted)
        } catch (broken: IllegalArgumentException) {
            // Сюда же приходит SerializationException — она наследует IllegalArgumentException.
            Read.Unreadable
        }
    }
}

/**
 * Партия в том виде, в каком её считает статистика, или `null` — если считать нечего.
 *
 * `null` значит ровно одно: **партия не закрыта**. У неё нет `GameFinished`, значит нет
 * победителя, и засчитать её победой, поражением или ничьей — выдумка. У владельца архива
 * такие партии составляют большинство, так что это основной путь, а не редкий.
 *
 * Ничья — это `GameFinished(winner = null)`, и от незакрытой партии она отличается наличием
 * самого события: живых не осталось — настоящий исход, а не «неизвестно».
 *
 * Бросает `IllegalArgumentException` на записи, которую нельзя разобрать, — ровно как
 * `Game.from`. Ловит это [StatsViewModel], для которого такая запись не исключение,
 * а строка счётчика.
 *
 * Партия не переигрывается редьюсером: нужны только `TableSet`, `RolesAssigned` и
 * `GameFinished`, и `GameArchive.loadEvents` заведён ровно под этот проход.
 */
internal fun countedGame(events: List<GameEvent>, playedAt: Long): CountedGame? {
    // Task 19, Stage 3: these three messages are never shown — `read()` above catches
    // `IllegalArgumentException` and discards the text, keeping only `Read.Unreadable`. Not
    // visible text, so translated in place rather than moved to a resource.
    val table = events.filterIsInstance<GameEvent.TableSet>().firstOrNull()
        ?: throw IllegalArgumentException("Game has no TableSet event")

    val finished = events.filterIsInstance<GameEvent.GameFinished>().lastOrNull() ?: return null

    val assigned = events.filterIsInstance<GameEvent.RolesAssigned>().lastOrNull()
        ?: throw IllegalArgumentException("Closed game has no role assignment")

    // Каталог — из этой же записи: роли могли с тех пор поменяться, а архив читается
    // как записан. `RoleCatalog.role` бросает на неизвестной роли, и это верно: партия,
    // в которой роль места не восстановить, посчитана быть не может.
    val catalog = RoleCatalog.of(table.roles)

    val seats = table.seats.mapNotNull { seat ->
        // Гость. У него нет клубного идентификатора, и приписать партию некому.
        val playerId = seat.playerId ?: return@mapNotNull null
        val roleId = assigned.bySeat[seat.no]
            ?: throw IllegalArgumentException("Closed game has no role at seat ${seat.no.value}")
        val role = catalog.role(roleId)
        CountedSeat(playerId = playerId, roleId = role.id, roleName = role.name, faction = role.faction)
    }

    return CountedGame(playedAt = playedAt, winner = finished.winner, seats = seats)
}
