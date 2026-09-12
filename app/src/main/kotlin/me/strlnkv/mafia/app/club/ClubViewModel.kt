package me.strlnkv.mafia.app.club

import java.time.ZoneId
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import me.strlnkv.mafia.app.common.Evening
import me.strlnkv.mafia.app.common.GenderedPhrase
import me.strlnkv.mafia.app.common.accusativeOf
import me.strlnkv.mafia.app.common.reasonOf
import me.strlnkv.mafia.app.stats.CountedGame
import me.strlnkv.mafia.app.stats.PlayerStats
import me.strlnkv.mafia.app.stats.countedGame
import me.strlnkv.mafia.app.stats.tally
import me.strlnkv.mafia.data.ArchivedGame
import me.strlnkv.mafia.data.ClubPlayer
import me.strlnkv.mafia.data.GameArchive
import me.strlnkv.mafia.data.Gender
import me.strlnkv.mafia.data.PlayerRepository
import me.strlnkv.mafia.engine.GameEvent

data class ClubUiState(
    val players: List<ClubPlayer> = emptyList(),
    /**
     * Кто играл сегодня гостем и в клубе не состоит — именами, потому что больше о нём
     * ничего и не известно. Пустой список — обычное состояние: секции просто нет.
     */
    val guests: List<String> = emptyList(),
    /**
     * Сколько партий сыграл каждый — по идентификатору игрока.
     *
     * **Считается тем же сводом, что и экран статистики** ([tally]), а не вторым счётчиком:
     * два счётчика одного и того же расходятся молча и замечаются через месяц. Клубу нужны
     * из свода две величины на строку, и лишнее в `PlayerStats` тут не мешает — мешал бы
     * второй экземпляр правил счёта.
     *
     * Игрока без единой партии в карте нет только до первого чтения: [tally] проходит по
     * всему клубу и отдаёт строку каждому.
     */
    val records: Map<String, PlayerStats> = emptyMap(),
    val error: String? = null,
    /**
     * false — клуб ещё не читали. Пустой клуб и непрочитанный клуб выглядят одинаково,
     * а отвечать на них надо по-разному: на первый — словами о том, зачем его заполнять,
     * на второй — молчанием до прихода списка.
     */
    val loaded: Boolean = false,
)

/**
 * Клуб существует затем, чтобы `Seat.playerId` было чем заполнять — без него партия
 * не попадёт в будущую статистику. Отставка — не удаление: `PlayerRepository.retire`
 * только гасит `active`, и партии, сыгранные с этим игроком, остаются в архиве.
 *
 * Состояние экрана держит полный список (`observeAll`) — отставленные видны и здесь,
 * помеченными, а не пропадают. Кто попадёт в выбор при рассадке, решает экран
 * рассадки через `observeActive`; клуб этим списком не распоряжается.
 *
 * Пустое короткое имя или пустая вторая форма означают «поставь по правилу», а не пустое
 * имя за столом: правило здесь последнее слово только тогда, когда своего слова нет.
 *
 * **Архив читается тем же экраном, и ради двух вещей.** Гость — это место без `playerId`
 * в сыгранной партии, и живёт он в архиве, а не в клубе: другого места, где его имя вообще
 * записано, нет. Число партий в строке клуба — тот же архив, свёрнутый по игрокам.
 *
 * Читается он снимком на открытие экрана (`observeAll().first()`), как в архиве и в
 * статистике, и **одним проходом на обе задачи**: события каждой партии разбираются один
 * раз, а не по разу на секцию гостей и на счёт партий. Цена прохода известна и та же,
 * что у статистики, — свёртка всего архива; клуб открывают раз в вечер, и лечится это
 * страницами, а не полем в базе, когда партий станет столько, что проход будет заметен.
 */
class ClubViewModel(
    private val repository: PlayerRepository,
    private val archive: GameArchive,
    /**
     * Words this view model has no `Context` to resolve — Task 19, Stage 5, part B: the same
     * shape [me.strlnkv.mafia.app.main.MainViewModel]'s `unreadableTemplate` already draws.
     * `PlayerRepository`'s own refusal ([add]/[edit]) is rare in ordinary use — the screen's
     * own `readyToAdd`/`readyToEdit` refuse a blank name first — and stands inside this
     * wrapper as the rare, English `:data` refusal it is.
     */
    private val playerSaveFailedTemplate: String,
    /**
     * What [playerSaveFailedTemplate] falls back to when the caught exception's own `message`
     * is `null` (Task 19, Stage 5, part B, tester's second round) — `PlayerRepository`'s
     * refusal is a `:data` exception, a legal instance with none, and `invalid::class.
     * simpleName` — tried first — is nullable too. `common/Refusal.kt`, resolved by the same
     * caller as [playerSaveFailedTemplate].
     */
    private val refusalReasonUnknown: String,
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val now: () -> Long = System::currentTimeMillis,
    /** Свёртка архива идёт не на главном потоке: она линейна по числу партий (AUDIT 2.4). */
    private val background: CoroutineDispatcher = Dispatchers.Default,
) {

    private val _state = MutableStateFlow(ClubUiState())
    val state: StateFlow<ClubUiState> = _state

    suspend fun refresh() = withContext(background) {
        val club = repository.observeAll().first()
        val read = readArchive()

        _state.value = _state.value.copy(
            players = club,
            guests = guestsToAdmit(read.guestsTonight, club),
            records = tally(read.counted, club).associateBy { it.playerId },
            error = null,
            loaded = true,
        )
    }

    /** Что клуб берёт из архива: имена гостей этого вечера и закрытые партии для счёта. */
    private class ArchiveRead {
        val guestsTonight = mutableListOf<String>()
        val counted = mutableListOf<CountedGame>()
    }

    /**
     * Один проход по архиву на обе задачи.
     *
     * «Сегодня» у гостей — вечер, а не календарные сутки: партия, начатая в час ночи,
     * сыграна тем же вечером, что и предыдущая в одиннадцать, и граница у этого одна
     * на приложение ([Evening]). Незакрытая партия гостя всё равно помнит: он за столом
     * побывал, чем партия кончилась — не про него. В счёт партий та же незакрытая
     * не идёт: победителя у неё нет, и записать её кому-то в победу было бы выдумкой
     * (об этом отвечает [countedGame], возвращая `null`).
     */
    private suspend fun readArchive(): ArchiveRead {
        val tonight = Evening.of(now(), zone)
        val read = ArchiveRead()

        for (game in archive.observeAll().first().sortedByDescending { it.startedAt }) {
            val events = eventsOf(game) ?: continue
            if (Evening.of(game.startedAt, zone) == tonight) read.guestsTonight += guestNames(events)
            countedOrNull(events, playedAt = game.startedAt)?.let { read.counted += it }
        }

        return read
    }

    /**
     * Ни одна запись не имеет права уронить клуб: нечитаемая партия отдаёт `null` и просто
     * не участвует. Счётчика пропущенным здесь нет намеренно — в отличие от статистики,
     * где число в шапке без него необъяснимо. Клуб ничего не считает вслух: о нечитаемых
     * записях говорит архив, и говорить о них дважды незачем.
     */
    private suspend fun eventsOf(game: ArchivedGame): List<GameEvent>? {
        if (!game.readable) return null

        return try {
            archive.loadEvents(game.id)
        } catch (broken: IllegalArgumentException) {
            // Сюда же приходит SerializationException — она наследует IllegalArgumentException.
            null
        }
    }

    /**
     * Партия, которую можно посчитать, — или `null`. Разбор бросает на записи, из которой
     * не восстановить роль места; для клуба это не исключение, а партия, которой в счёте
     * нет. Отдельно от [eventsOf] потому, что гостей такая запись всё-таки помнит: имена
     * лежат в `TableSet`, и терять их из-за неполной раздачи незачем.
     */
    private fun countedOrNull(events: List<GameEvent>, playedAt: Long): CountedGame? = try {
        countedGame(events, playedAt)
    } catch (broken: IllegalArgumentException) {
        null
    }

    suspend fun add(
        name: String,
        shortName: String = "",
        accusative: String = "",
        surname: String = "",
        gender: Gender? = null,
    ) {
        try {
            repository.add(
                name = name,
                shortName = shortName.ifBlank { name },
                accusative = accusative.ifBlank { accusativeOf(name) },
                // Пустая фамилия остаётся пустой: правила, которым её можно было бы
                // подставить, нет — есть только «не спрашивали».
                surname = surname,
                gender = gender,
            )
        } catch (invalid: IllegalArgumentException) {
            _state.value = _state.value.copy(
                error = playerSaveFailedTemplate.format(reasonOf(invalid, refusalReasonUnknown)),
            )
            return
        }
        refresh()
    }

    suspend fun add(draft: PlayerDraft) =
        add(draft.name, draft.shortName, draft.accusative, draft.surname, draft.gender)

    /** Правка карточки целиком: правило по ней больше не проходит, кроме опустошённых полей. */
    suspend fun edit(
        id: String,
        name: String,
        shortName: String,
        accusative: String,
        surname: String,
        gender: Gender?,
    ) {
        try {
            repository.edit(
                id = id,
                name = name,
                shortName = shortName.ifBlank { name },
                accusative = accusative.ifBlank { accusativeOf(name) },
                surname = surname,
                gender = gender,
            )
        } catch (invalid: IllegalArgumentException) {
            _state.value = _state.value.copy(
                error = playerSaveFailedTemplate.format(reasonOf(invalid, refusalReasonUnknown)),
            )
            return
        }
        refresh()
    }

    suspend fun edit(id: String, draft: PlayerDraft) =
        edit(id, draft.name, draft.shortName, draft.accusative, draft.surname, draft.gender)

    /** Без диалога подтверждения: обратимо по смыслу (партии остаются), и `unretire` — её пара. */
    suspend fun retire(id: String) {
        repository.retire(id)
        refresh()
    }

    suspend fun unretire(id: String) {
        repository.unretire(id)
        refresh()
    }

    /**
     * Удалить карточку насовсем. **Не сильная отставка, а другое действие:** отставка
     * говорит «больше не играет» и обратима одним касанием, удаление — «его не должно было
     * быть», и возвращать нечего.
     *
     * Партии при этом остаются: у мест в сыгранных партиях сохраняется `playerId`, которого
     * больше нет ни в одной карточке. Имя в архиве и в карточке партии никуда не денется —
     * оно записано в самой партии (`Seat.name`), а не берётся из клуба. Пропадает другое:
     * свод считает по клубу, и человека, которого в клубе нет, в статистике не будет.
     *
     * Об этой цене диалог подтверждения говорит числом — тем же, что стоит в строке клуба
     * ([ClubUiState.records]), а не вторым счётчиком.
     */
    suspend fun delete(id: String) {
        repository.delete(id)
        refresh()
    }

    /**
     * Гость становится игроком клуба — и ровно с этого момента, а не задним числом.
     * У мест в сыгранных партиях `playerId` остался пустым, и переписывать историю ради
     * статистики нельзя: приложение тогда не знало, что это он. Об этом секция и говорит
     * вслух, прямо над строками.
     *
     * Заводится он той же дверью, что и любой другой ([add]), и получает то же самое:
     * имя как есть, короткое имя — оно же, вторую форму — по правилу. **Род остаётся
     * не спрошенным**, и это не пропуск: угадать его по имени нельзя («Саша», «Женя»,
     * «Валя»), а спросить — значит подменить один знак формой. С неспрошенным родом
     * приложение уже умеет говорить — теми же словами, которыми карточка партии называет
     * судьбу гостя (`GenderedPhrase.genderless`). Дозаполняется он тапом по строке клуба,
     * когда ведущему будет до этого дело.
     */
    suspend fun admit(name: String) = add(name)
}
