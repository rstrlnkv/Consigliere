package me.strlnkv.mafia.app.club

import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import me.strlnkv.mafia.app.common.Evening
import me.strlnkv.mafia.data.ArchivedGame
import me.strlnkv.mafia.data.ClubPlayer
import me.strlnkv.mafia.data.GameArchive
import me.strlnkv.mafia.data.Gender
import me.strlnkv.mafia.data.PlayerRepository

data class ClubUiState(
    val players: List<ClubPlayer> = emptyList(),
    /**
     * Кто играл сегодня гостем и в клубе не состоит — именами, потому что больше о нём
     * ничего и не известно. Пустой список — обычное состояние: секции просто нет.
     */
    val guests: List<String> = emptyList(),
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
 * **Архив читается тем же экраном, и ради одной секции.** Гость — это место без `playerId`
 * в сыгранной партии, и живёт он в архиве, а не в клубе: другого места, где его имя вообще
 * записано, нет. Читается снимком на открытие экрана (`observeAll().first()`), как в архиве
 * и в статистике, и только по партиям сегодняшнего вечера — разбирать весь архив ради двух
 * строк незачем.
 */
class ClubViewModel(
    private val repository: PlayerRepository,
    private val archive: GameArchive,
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val now: () -> Long = System::currentTimeMillis,
) {

    private val _state = MutableStateFlow(ClubUiState())
    val state: StateFlow<ClubUiState> = _state

    suspend fun refresh() {
        val club = repository.observeAll().first()
        _state.value = _state.value.copy(
            players = club,
            guests = guestsTonight(club),
            error = null,
            loaded = true,
        )
    }

    /**
     * Гости сегодняшнего вечера. «Сегодня» — вечер, а не календарные сутки: партия,
     * начатая в час ночи, сыграна тем же вечером, что и предыдущая в одиннадцать,
     * и граница у этого одна на приложение ([Evening]).
     *
     * Незакрытая партия считается наравне с доигранной: гость за столом побывал, чем
     * партия кончилась — не про него.
     */
    private suspend fun guestsTonight(club: List<ClubPlayer>): List<String> {
        val tonight = Evening.of(now(), zone)
        val names = archive.observeAll().first()
            .filter { Evening.of(it.startedAt, zone) == tonight }
            .sortedByDescending { it.startedAt }
            .flatMap { seatedGuests(it) }

        return guestsToAdmit(names, club)
    }

    /**
     * Ни одна запись не имеет права уронить клуб: нечитаемая партия отдаёт пустой список.
     * Счётчика пропущенным здесь нет намеренно — в отличие от статистики, где число в шапке
     * без него необъяснимо. Секция гостей ничего не считает, она предлагает; о нечитаемых
     * записях говорит архив, и говорить о них дважды незачем.
     */
    private suspend fun seatedGuests(game: ArchivedGame): List<String> {
        if (!game.readable) return emptyList()

        return try {
            guestNames(archive.loadEvents(game.id).orEmpty())
        } catch (broken: IllegalArgumentException) {
            // Сюда же приходит SerializationException — она наследует IllegalArgumentException.
            emptyList()
        }
    }

    suspend fun add(
        name: String,
        shortName: String = "",
        accusative: String = "",
        gender: Gender? = null,
    ) {
        try {
            repository.add(
                name = name,
                shortName = shortName.ifBlank { name },
                accusative = accusative.ifBlank { accusativeOf(name) },
                gender = gender,
            )
        } catch (invalid: IllegalArgumentException) {
            _state.value = _state.value.copy(error = invalid.message)
            return
        }
        refresh()
    }

    suspend fun add(draft: PlayerDraft) =
        add(draft.name, draft.shortName, draft.accusative, draft.gender)

    /** Правка карточки целиком: правило по ней больше не проходит, кроме опустошённых полей. */
    suspend fun edit(id: String, name: String, shortName: String, accusative: String, gender: Gender?) {
        try {
            repository.edit(
                id = id,
                name = name,
                shortName = shortName.ifBlank { name },
                accusative = accusative.ifBlank { accusativeOf(name) },
                gender = gender,
            )
        } catch (invalid: IllegalArgumentException) {
            _state.value = _state.value.copy(error = invalid.message)
            return
        }
        refresh()
    }

    suspend fun edit(id: String, draft: PlayerDraft) =
        edit(id, draft.name, draft.shortName, draft.accusative, draft.gender)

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
