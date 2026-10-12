package me.strlnkv.mafia.app.archive

import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import me.strlnkv.mafia.app.GameSession
import me.strlnkv.mafia.app.common.Evening
import me.strlnkv.mafia.app.common.FactionWords
import me.strlnkv.mafia.app.common.reasonOf
import me.strlnkv.mafia.data.ArchivedGame
import me.strlnkv.mafia.data.ClubPlayer
import me.strlnkv.mafia.data.GameArchive
import me.strlnkv.mafia.data.PlayerRepository
import me.strlnkv.mafia.app.night.NightWords
import me.strlnkv.mafia.app.over.SeatFateWords
import me.strlnkv.mafia.engine.Game
import me.strlnkv.mafia.engine.GameEnding
import me.strlnkv.mafia.engine.Phase

/**
 * Чем кончилась партия — в том виде, в каком это нужно строке списка.
 *
 * Три состояния, а не два: партия доиграна, партия прервана, запись не читается. Третье —
 * не ошибка экрана, а нормальное состояние строки; причин две, и `recordedByNewerBuild`
 * называет ту, что случилась: запись сделана более новой сборкой или её события не читаются.
 */
sealed interface ArchiveOutcome {

    /** Доиграна: причину и фазу посчитал движок, слова к ним подбирает [outcomeLine]. */
    data class Ended(val ending: GameEnding) : ArchiveOutcome

    /** Прервана на фазе [at] — победителя нет, есть только место, где партию оставили. */
    data class Interrupted(val at: Phase) : ArchiveOutcome

    /**
     * Не читается, и причин две. `recordedByNewerBuild` — запись сделана более новой
     * сборкой, и лечится она обновлением приложения. Вторая (пустая запись, испорченные
     * события) попадает сюда же со снятым флагом: строка обязана остаться на месте
     * в любом случае, а ей полагается свой текст, а не чужой, который солгал бы
     * про обновление.
     */
    data class Unreadable(val recordedByNewerBuild: Boolean) : ArchiveOutcome
}

data class ArchiveEntry(
    val id: String,
    val startedAt: Long,
    val playerCount: Int,
    val finished: Boolean,
    val outcome: ArchiveOutcome,
    /**
     * Продолжить можно **последнюю** незакрытую партию, и только её. Новая партия за столом
     * означает, что предыдущую бросили: она уходит в архив недоигранной и остаётся записью
     * о вечере, а не отложенным ходом. «Продолжить» существует ради закрытого приложения
     * и перерыва, а не ради возврата за позавчерашний стол.
     *
     * Поэтому поле, а не вычисляемое свойство: «последняя» — факт про **список**, и строка
     * в одиночку его не знает. Считается один раз в [ArchiveViewModel.refresh].
     */
    val resumable: Boolean = false,
) {
    /**
     * Карточка открывается и у незакрытой партии: разобрать можно и то, что успело
     * случиться, а «открыть только доигранные» отняло бы разбор ровно у тех партий,
     * ради которых архив и заводился. Не открывается только нечитаемая запись — там
     * читать нечего.
     */
    val openable: Boolean get() = outcome !is ArchiveOutcome.Unreadable

    /**
     * **Со строки архива нечитаемую запись удалить нельзя.**
     *
     * `deletable` отказывает при любой причине нечитаемости: запись сделана более новой
     * сборкой (`readable = false`); `loadEvents` не вернул события; события разобрались,
     * но их проигрыш (`Game.from`, `ending()`) бросил исключение. «Удалить» на такой строке
     * стёрло бы запись без возврата, — а выгрузка в настройках пишет и эту запись точным
     * текстом событий (`ARCHITECTURE.md § Export and import`), так что вынести байты наружу
     * можно. Импорт с заменой (`DataImport`) стирает весь архив, и эту запись вместе с ним.
     * Файл с такой записью импорт отклоняет целиком лишь тогда, когда `EventCodec.decode`
     * отказал над её событиями (схема новее или текст не читается); запись, которую кодек
     * читает, а `Game.from` не проигрывает, импорт принимает. Появится ли «Удалить»
     * на такой строке — открытое решение владельца. Пока оно не принято, у строки нет ни одной двери.
     */
    val deletable: Boolean get() = outcome !is ArchiveOutcome.Unreadable
}

/** Один вечер списка. [date] — календарный день, которому вечер принадлежит (см. [eveningOf]). */
data class ArchiveEvening(val date: LocalDate, val games: List<ArchiveEntry>)

data class ArchiveUiState(
    val evenings: List<ArchiveEvening> = emptyList(),
    val total: Int = 0,
    val unreadable: Int = 0,
    // `LocalDate.EPOCH` — Java 9, а на Android она появилась только в API 36.
    // При `minSdk 26` обращение к ней роняет приложение на старте: поля просто нет.
    val today: LocalDate = LocalDate.ofEpochDay(0),
    /** Пояс, в котором считались вечера — им же экран печатает время начала. */
    val zone: ZoneId = ZoneId.systemDefault(),
    /** false — архив ещё не читали. Пустой экран и пустой архив это разные вещи. */
    val loaded: Boolean = false,
    val error: String? = null,
)

/**
 * Список партий, сгруппированный по вечерам.
 *
 * Архив читается одним снимком на открытие экрана (`observeAll().first()`), как и клуб:
 * список не обязан дёргаться под руками ведущего, а живая партия пишет в архив после
 * каждого хода — подписка перестраивала бы экран весь вечер зря.
 */
internal class ArchiveViewModel(
    private val archive: GameArchive,
    /**
     * Клуб нужен карточке партии: род игрока в событиях не записан, а раскрытие ролей
     * без него называет женщину «изгнан». Читается в момент открытия карточки — см. [open].
     */
    private val players: PlayerRepository,
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val now: () -> Long = System::currentTimeMillis,
    /** Свёртка архива идёт не на главном потоке: она линейна по числу партий (AUDIT 2.4). */
    private val background: CoroutineDispatcher = Dispatchers.Default,
    /**
     * Words this view model has no `Context` to resolve — Task 19, Stage 3: resolved once by
     * the composable caller ([ArchiveActivity]) and handed down, the same shape
     * [me.strlnkv.mafia.app.main.MainViewModel.unreadable] already draws.
     */
    private val words: ArchiveWords,
    /** [gameCard]'s own words, borrowed back from `over/Reveal.kt` where they were first
     * written (`ArchitectureTest.kt`: a word lives where it was first written) — the same phrases the
     * game-over screen already reads for "alive"/"gone"/"killed on night N". */
    private val fateWords: SeatFateWords,
    /** [gameCard]'s `claimText`/`buildSections` words (Task 19, Stage 3, part A), borrowed back
     * from `night/NightWords.kt` where they were first written. */
    private val nightWords: NightWords,
    /** [gameCard]'s `factionLabel`/`checkVerdict`/`factionActorNoun` words (Task 19, Stage 3),
     * borrowed back from `common/FactionText.kt` where they were first written. */
    private val factionWords: FactionWords,
) {

    private val _state = MutableStateFlow(ArchiveUiState())
    val state: StateFlow<ArchiveUiState> = _state

    suspend fun refresh() = withContext(background) {
        val read = archive.observeAll().first().map { entryFor(it) }

        // Кому достаётся «Продолжить». Незакрытая и самая свежая — и она же должна читаться:
        // иначе «последняя» тихо превратилась бы в «последняя из читаемых», и ведущий сел бы
        // доигрывать позавчерашний стол. Главный экран отвечает на этот вопрос так же —
        // `GameArchive.unfinished()` берёт самую свежую и проверяет, что она читается.
        val turn = read.filter { !it.finished }
            .maxByOrNull { it.startedAt }
            ?.takeIf { it.outcome !is ArchiveOutcome.Unreadable }

        val entries = read.map { it.copy(resumable = it.id == turn?.id) }
        val evenings = entries
            .groupBy { eveningOf(it.startedAt) }
            .map { (date, games) -> ArchiveEvening(date, games.sortedByDescending { it.startedAt }) }
            .sortedByDescending { it.date }

        _state.value = ArchiveUiState(
            evenings = evenings,
            total = entries.size,
            unreadable = entries.count { it.outcome is ArchiveOutcome.Unreadable },
            today = eveningOf(now()),
            zone = zone,
            loaded = true,
        )
    }

    /**
     * Сессия по выбранной партии, или null, если продолжать нечего. Сборка сессии не пишется
     * второй раз — она общая с главным экраном (`GameSession.restore`).
     */
    suspend fun resume(id: String): GameSession? = withContext(background) {
        try {
        GameSession.restore(id, archive)
    } catch (broken: IllegalArgumentException) {
        // `GameSession.restore` reaches `EventCodec.decode`, and a raw `kotlinx.serialization`
        // exception (`SerializationException` extends `IllegalArgumentException`) carries no
        // `message` by type — the fallback is total where `broken.message` is not
        // (Stage 5, part B, tester's second round).
        _state.value = _state.value.copy(
            error = words.readFailedTemplate.format(reasonOf(broken, words.refusalReasonUnknown)),
        )
        null
    }
    }

    /**
     * Карточка выбранной партии — весь её ход по фазам, или null, если запись прочитать
     * не удалось.
     *
     * Итог берётся из строки списка, а не считается заново: она его уже знает, и второй
     * вывод той же причины разошёлся бы с первым ровно тогда, когда правило поправят.
     *
     * [club] — весь клуб: он даёт карточке вторую форму имени, ту, что ведущий правил руками.
     * Пустой список — карточка назовёт игроков именами из рассадки, а склонит их правилом;
     * репозиторий модель ради этого не заводит, потому что клуб на экране архива уже читают.
     */
    suspend fun open(entry: ArchiveEntry, club: List<ClubPlayer> = emptyList()): GameCard? = withContext(background) {
        try {
        val events = archive.loadEvents(entry.id)
        if (events == null) {
            _state.value = _state.value.copy(error = words.gameNotFound)
            null
        } else {
            gameCard(events, entry.outcome, club, words, fateWords, nightWords, factionWords)
        }
    } catch (broken: IllegalArgumentException) {
        // Same seam as `resume`, through `archive.loadEvents` — see the comment there.
        _state.value = _state.value.copy(
            error = words.readFailedTemplate.format(reasonOf(broken, words.refusalReasonUnknown)),
        )
        null
    }
    }

    /**
     * Удалить партию насовсем. Список перечитывается сразу: «Продолжить» помечает **одну**
     * строку на весь архив, и после удаления этой одной право продолжать переходит
     * к следующей незакрытой — посчитать это заново может только [refresh].
     *
     * Нечитаемая запись сюда не приходит вовсе ([ArchiveEntry.deletable]), и проверка стоит
     * ещё раз здесь: экран прячет кнопку, а запрет обязан держаться не на том, что разметку
     * никто не переписал.
     */
    suspend fun delete(entry: ArchiveEntry) {
        if (!entry.deletable) return
        archive.delete(entry.id)
        refresh()
    }

    /**
     * Вечер, которому принадлежит партия. Правило и его обоснование живут в [Evening]:
     * то же «сегодня» спрашивает у него секция гостей в клубе, а две границы вечера
     * разошлись бы молча.
     */
    private fun eveningOf(millis: Long): LocalDate = Evening.of(millis, zone)

    private suspend fun entryFor(game: ArchivedGame) = ArchiveEntry(
        id = game.id,
        startedAt = game.startedAt,
        playerCount = game.playerCount,
        finished = game.finishedAt != null,
        outcome = outcomeOf(game),
    )

    /**
     * Причина конца — вывод из событий, и считает его движок: `Game.ending()` называет
     * сработавшее правило `WinChecker` и фазу решившего хода. Ни причины, ни фазы
     * в `ArchivedGame` нет, и денормализовать их в базу нельзя: события переигрываются
     * отменой, а записанное в базу разошлось бы с историей молча.
     *
     * Поэтому свёртка. Она делается один раз на открытие экрана и **не** повторяется на
     * каждом кадре: `refresh()` читает снимок, а не подписку, и состояние экрана готово
     * до первой отрисовки. Когда партий станет столько, что и один такой проход будет
     * заметен, лечится это страницами, а не полем в `GameEntity`.
     *
     * Ни одна партия не имеет права уронить список: строка нечитаемой остаётся на месте
     * и попадает в счёт наверху.
     */
    private suspend fun outcomeOf(game: ArchivedGame): ArchiveOutcome {
        if (!game.readable) return ArchiveOutcome.Unreadable(recordedByNewerBuild = true)

        return try {
            val events = archive.loadEvents(game.id)
                ?: return ArchiveOutcome.Unreadable(recordedByNewerBuild = false)
            val replayed = Game.from(events)
            val ending = replayed.ending()
            if (game.finishedAt != null && ending != null) {
                ArchiveOutcome.Ended(ending)
            } else {
                ArchiveOutcome.Interrupted(replayed.state.phase)
            }
        } catch (broken: IllegalArgumentException) {
            // Сюда же приходит SerializationException — она наследует IllegalArgumentException.
            ArchiveOutcome.Unreadable(recordedByNewerBuild = false)
        }
    }
}
