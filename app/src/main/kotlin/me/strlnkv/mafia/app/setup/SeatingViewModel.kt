package me.strlnkv.mafia.app.setup

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.first
import me.strlnkv.mafia.app.common.SeatView
import me.strlnkv.mafia.data.ClubPlayer
import me.strlnkv.mafia.data.SettingsRepository
import me.strlnkv.mafia.engine.Seat
import me.strlnkv.mafia.engine.SeatNo

/**
 * Одно место за столом до того, как оно превратилось в `Seat` движка. Пустое место
 * (`name` пуст) не рассажено, и это нормальное, а не ошибочное состояние — экран
 * заполняется по одному.
 *
 * [shortName] — **имя за столом**: то, которым ведущий зовёт человека вслух. У игрока клуба
 * оно своё (`ClubPlayer.shortName`), у гостя совпадает с полным: гость вводится одним полем,
 * и придумывать за ведущего сокращение здесь некому.
 *
 * **В движок уходит именно оно** ([seats]), а не паспортное [name]. Плитка места помещает
 * около 60 dp — «Кирилл» 57.8, «Светлана» 72.4 уже нет, — и лечится это данными, а не
 * кеглем (`ARCHITECTURE.md § A seat's name is drawn whole or start-first, and never vanishes`). Поле было объявлено ещё в прошлой редакции и до плитки не доезжало:
 * ведущий правил «Александру» на «Сашу», а за столом всё равно видел пустую плитку.
 * Полное имя от этого не теряется — оно живёт в клубе, и партия связана с ним `playerId`,
 * а не строкой.
 */
data class SeatSlot(
    val name: String = "",
    val playerId: String? = null,
    val shortName: String = name,
    /**
     * Прозвище на эту партию — то, чем человека зовут сегодня и только сегодня. Живёт
     * в месте, а не в клубе: один и тот же игрок бывает «Доктором» вчера и «Шумом» сегодня,
     * и клубу такое знать незачем (`Seat.nickname`).
     *
     * Пустое — прозвища не брали, и это обычный случай: большинство партий играют именами.
     */
    val nickname: String = "",
    /**
     * Фамилия из карточки клуба — единственное, чем приложение умеет развести тёзок
     * само (`Twins.tableNames`). У гостя её нет, и это рабочее состояние: тёзок-гостей
     * разводит ведущий прозвищем.
     */
    val surname: String = "",
) {
    val isSeated: Boolean get() = name.isNotBlank()

    /** Чем зовут за столом: прозвище, если дано, иначе короткое имя (`Seat.spokenName`). */
    val spokenName: String get() = nickname.ifBlank { shortName }

    /**
     * Место движка для позиции [no] (нумерация с единицы).
     *
     * Собирается здесь, а не в двух местах экрана, потому что «каким именем зовут за столом»
     * решает `Seat.spokenName` — и схема стола обязана рисовать под фишкой то же самое, что
     * потом произнесёт ночь. Своя копия `ifBlank` в разметке разошлась бы с движком молча.
     */
    fun toSeat(no: Int, mark: String = ""): Seat = Seat(SeatNo(no), shortName, playerId, nickname, mark)
}

data class SeatingUiState(
    val slots: List<SeatSlot> = emptyList(),
    val error: String? = null,
    val view: SeatView = SeatView.LIST,
    val shape: TableShape = TableShape.WITH_HEADS,
) {
    val seatedCount: Int get() = slots.count { it.isSeated }

    /**
     * Сколько мест за столом. **Считается по самим местам, а не хранится рядом с ними**:
     * пока число приезжало из настройки стола, оно было отдельным полем и совпадало с длиной
     * списка по договорённости. Теперь места заводят и убирают здесь ([SeatViewModel.addSeat],
     * [SeatViewModel.removeSeat]), и второе число разошлось бы с первым в первом же кадре
     * после «убрать место».
     */
    val requiredCount: Int get() = slots.size

    val canAddSeat: Boolean get() = slots.size < SeatViewModel.MAX_PLAYER_COUNT

    val canRemoveSeat: Boolean get() = slots.size > SeatViewModel.MIN_PLAYER_COUNT

    /**
     * Кого правило тёзок развести не смогло: полные тёзки, гости с одним именем, двое
     * с одним прозвищем. Пусто — за столом каждого зовут своим именем.
     */
    val twins: List<Int> get() = unresolvedTwins(slots)

    /**
     * Все места заняты, мест столько, сколько бывает за столом, и за столом нет двух
     * одинаковых имён.
     *
     * Границы стоят **здесь, на двери вперёд**, а не только на кнопках, которые их двигают.
     * Пока число игроков задавала настройка стола, границу держал её степпер; теперь его нет,
     * и оставить проверку одним лишь `enabled` у «+» и «−» значило бы, что стол на двух
     * человек уедет в движок, если места заведены мимо кнопок — восстановлением, тестом
     * или следующей правкой экрана.
     *
     * Тёзки стоят на той же двери и по той же причине: фамилию приложение дописывает само
     * (`tableNames`), а там, где и она не разводит, ответ есть только у ведущего.
     */
    val canProceed: Boolean
        get() = slots.size in SeatViewModel.MIN_PLAYER_COUNT..SeatViewModel.MAX_PLAYER_COUNT &&
            seatedCount == slots.size &&
            twins.isEmpty()

    /**
     * Формы, которыми схема несёт **этот** стол, в порядке переключателя. Пусто — вида «Стол»
     * на таком столе нет.
     *
     * Это **включённые** сегменты переключателя, а не весь его состав: показывает он всегда
     * все четыре ([TableShape.OFFERED]), потому что форма, пропавшая из ряда, — это форма,
     * которую ведущий будет искать (макет 04d).
     *
     * Схема 360 × 470 несёт 12 мест «с торцами», 14 «только напротив», 14 кругом и 16
     * квадратом, а стол собирается до 24 ([SeatViewModel.MAX_PLAYER_COUNT]). Выше
     * предела соседние ячейки расходятся меньше чем на ячейку, то есть имя под одной фишкой
     * наезжает на соседнюю.
     *
     * **Это заглушка, а не правило.** Пока раскладка на больших столах не решена, ведущему
     * с семнадцатью игроками честнее не показывать схему вовсе, чем показать сомкнувшуюся.
     * Решится раскладка — отсюда уйдёт всё, кроме списка форм.
     */
    val tableShapes: List<TableShape> get() = TableShape.OFFERED.filter { TableSchema.carries(it, slots.size) }

    /** Есть ли на этом столе что показывать в виде «Стол». */
    val canShowTable: Boolean get() = tableShapes.isNotEmpty()

    /**
     * Вид, который экран показывает **на самом деле**.
     *
     * Решение живёт здесь, а не в экране, чтобы у модели и у разметки не было двух разных
     * мнений: состояние, собранное мимо [SeatViewModel] — восстановлением или тестом, —
     * тоже не должно уметь открыть схему, которой нет.
     */
    val shownView: SeatView
        get() = if (view == SeatView.TABLE && !canShowTable) SeatView.LIST else view
}

/**
 * Кто сегодня за столом и на каком месте — **и сколько мест за столом вообще**.
 *
 * Число игроков живёт здесь, а не в настройке стола, и это порядок работы ведущего:
 * сперва он видит, кто пришёл, и только потом решает, сколько мафии на этот состав.
 * Прежде он был обязан назвать число до того, как их посчитал, — а состав ролей
 * настройка стола теперь **читает** отсюда ([TableSetupViewModel]).
 *
 * Отсюда же добавление и удаление мест ([addSeat], [removeSeat]) и границы 4…24
 * ([MIN_PLAYER_COUNT], [MAX_PLAYER_COUNT]): контрол стоит там, где кончается его власть.
 *
 * Место убирается **последнее**, а не выбранное: номер места — это позиция в списке,
 * список заполняют сверху вниз, и «убрать место» с выбором означало бы дыру в нумерации,
 * которую пришлось бы тут же зашивать сдвигом. Ушедший из-за стола человек убирается
 * не удалением места, а пересадкой ([move]) вниз — тем же жестом, каким его туда сажали.
 *
 * Номер места — это позиция в списке ([seats] нумерует по индексу, `+1`), а не что-то,
 * что закрепляется за игроком навсегда. Поэтому перетаскивание ([move]) само по себе
 * гарантирует «без дыр»: пока список слотов не меняет длину, номера остаются 1..N.
 */
class SeatViewModel(seatCount: Int) {

    var state: SeatingUiState by mutableStateOf(fitted(SeatingUiState(slots = List(seatCount) { SeatSlot() })))
        private set

    /** Рассадка, поднятая из сохранённого состояния после пересоздания активности. */
    constructor(restored: SeatingUiState) : this(restored.slots.size.coerceIn(MIN_PLAYER_COUNT, MAX_PLAYER_COUNT)) {
        if (restored.slots.size in MIN_PLAYER_COUNT..MAX_PLAYER_COUNT) state = fitted(restored)
    }
    /**
     * Ещё одно место в конец стола — пустое: пришёл человек, которого ещё не записали.
     *
     * Выше [MAX_PLAYER_COUNT] не заводит. Схема стола при этом кончается раньше границы
     * (16 мест квадратом), и переросший её стол **не роняет экран, а показывается списком**:
     * решает это [SeatingUiState.shownView], а форму подбирает [fitted].
     */
    fun addSeat() {
        if (!state.canAddSeat) return
        state = fitted(state.copy(slots = state.slots + SeatSlot(), error = null))
    }

    /** Последнее место долой — вместе с тем, кого на него успели записать. Ниже [MIN_PLAYER_COUNT] не убирает. */
    fun removeSeat() {
        if (!state.canRemoveSeat) return
        state = fitted(state.copy(slots = state.slots.dropLast(1), error = null))
    }

    /**
     * Игрок клуба несёт `playerId` в место — без него партия не попадёт в статистику.
     * Один и тот же игрок клуба не может сидеть на двух местах одновременно: если он уже
     * где-то сидит, попытка тихо его не двигает — место, откуда его хотели забрать, экран
     * должен освободить сам ([assignGuest] с пустым именем), и тогда пересадка пройдёт.
     *
     * **Task 19, Stage 3.** [alreadySeatedMessage] is `R.string.setup_seat_already_taken`'s
     * `String.format` template — this class has no `Context`, so the caller resolves it once
     * and hands it in at the point of use, the same shape [me.strlnkv.mafia.app.main.MainViewModel]
     * already draws for [me.strlnkv.mafia.app.main.MainViewModel.unreadable].
     */
    fun assignClubPlayer(index: Int, player: ClubPlayer, alreadySeatedMessage: String) {
        if (index !in state.slots.indices) return
        val elsewhere = state.slots.withIndex().any { (i, slot) -> i != index && slot.playerId == player.id }
        if (elsewhere) {
            state = state.copy(error = String.format(alreadySeatedMessage, player.name))
            return
        }
        // Прозвище переживает выбор из клуба: ведущий сперва пишет «Шум», а потом тапает
        // строку подсказки, чтобы связать место с карточкой, — это уточнение того же
        // человека, а не другой человек на том же стуле.
        setSlot(
            index,
            SeatSlot(
                name = player.name,
                playerId = player.id,
                shortName = player.shortName,
                nickname = state.slots[index].nickname,
                surname = player.surname,
            ),
        )
    }

    /**
     * Гость клуба не знает: `playerId` не заполняется, и это нормально. Пустое имя освобождает
     * место — **вместе с прозвищем**: прозвище было взято человеку, а не стулу, и остаться
     * на опустевшем месте оно не может.
     *
     * Пока имя набирают, прозвище на месте остаётся: этот метод зовут на **каждую букву**,
     * и пересоздание слота стирало бы прозвище тому, кто просто дописал фамилию.
     */
    fun assignGuest(index: Int, name: String) {
        if (index !in state.slots.indices) return
        val trimmed = name.trim()
        val kept = state.slots[index].nickname
        setSlot(index, if (trimmed.isEmpty()) SeatSlot() else SeatSlot(name = trimmed, nickname = kept))
    }

    /**
     * Прозвище на партию. Пустая строка снимает его — обратно к имени, без отдельной двери.
     *
     * Прозвище пустому месту не запрещено: ведущий заполняет строку в том порядке, в каком
     * ему удобно, а запрет означал бы, что набранное в поле молча пропадает. В партию оно
     * всё равно не уедет — незанятое место дальше рассадки не проходит
     * ([SeatingUiState.canProceed]).
     */
    fun setNickname(index: Int, nickname: String) {
        if (index !in state.slots.indices) return
        setSlot(index, state.slots[index].copy(nickname = nickname.trim()))
    }

    /**
     * «Заполнить из клуба»: разовое действие, которое сажает клуб по свободным местам сверху
     * вниз и **не трогает ни одного занятого**.
     *
     * Это единственное место экрана, где ведущий мог бы потерять уже набранное, — и потерять
     * тут нечего по устройству, а не по осторожности: занятое место пропускается, поэтому
     * ни затирания, ни вопроса «перезаписать?» не существует. Вопрос был бы честнее
     * затирания и всё равно хуже: он бы означал, что второй вариант ответа губителен.
     *
     * Пустое место — это `name` пуст; пробелы в поле пустым местом и остаются
     * ([assignGuest] их подрезает), так что случайно набранный пробел не запирает место.
     *
     * Клуб короче стола — сажает скольких может и оставляет остальные места пустыми:
     * «занято 5 из 10» посреди заполнения — рабочее состояние, а не ошибка. Уже сидящих
     * клубных игроков не сажает во второй раз: за столом человек один.
     */
    fun fillFromClub(club: List<ClubPlayer>) {
        val seated = state.slots.mapNotNull { it.playerId }.toSet()
        val queue = ArrayDeque(club.filterNot { it.id in seated })
        if (queue.isEmpty()) return

        val mutable = state.slots.toMutableList()
        for (index in mutable.indices) {
            if (mutable[index].isSeated) continue
            val player = queue.removeFirstOrNull() ?: break
            mutable[index] = SeatSlot(
                name = player.name,
                playerId = player.id,
                shortName = player.shortName,
                surname = player.surname,
            )
        }
        state = state.copy(slots = mutable, error = null)
    }

    /**
     * Пересадка двоих на виде «Стол»: за столом пересаживаются **парами**, а не сдвигают
     * цепочку. Сдвиг ([move]) — жест списка, где человека вставляют между двумя другими;
     * на схеме такой жест переселил бы половину стола ради одного обмена.
     *
     * Слот переезжает целиком — вместе с `playerId` и коротким именем. Иначе клубный игрок,
     * переехавший на другое место, стал бы гостем, и партия выпала бы из его статистики.
     * Номера мест не переназначаются: номер — это позиция в списке, меняется только то,
     * кто на ней сидит.
     *
     * A stale index from a drag that outlived its seat — the count shrank under the finger
     * between the gesture starting and landing — is ignored rather than thrown: the same
     * answer [addSeat]/[removeSeat] give a count past the bound, and [setView]/[setShape]
     * give a view or a shape this table does not carry. There is no host mistake to name
     * here, only a gesture the seat it pointed at has since outlived.
     */
    fun swap(a: Int, b: Int) {
        if (a == b) return
        if (a !in state.slots.indices || b !in state.slots.indices) return
        val mutable = state.slots.toMutableList()
        val keep = mutable[a]
        mutable[a] = mutable[b]
        mutable[b] = keep
        state = state.copy(slots = mutable, error = null)
    }

    /**
     * Переключение вида ничего не рассаживает заново: это две картинки одного стола.
     *
     * В вид «Стол» модель не встаёт, если схема этот стол не несёт
     * ([SeatingUiState.canShowTable]): экран такой сегмент и не рисует, но запрет живёт здесь —
     * иначе он держался бы только на том, что разметку никто не переписал.
     */
    fun setView(view: SeatView) {
        if (view == SeatView.TABLE && !state.canShowTable) return
        state = state.copy(view = view)
    }

    /**
     * Форма живёт только в виде «Стол» и людей не двигает — меняется рисунок, не рассадка.
     *
     * Форму, которой схема этот стол не несёт, поставить нельзя: на тринадцати местах «с
     * торцами» смыкает боковую колонку. Её сегмент на экране остаётся видимым и выключенным,
     * а запрет живёт здесь — иначе он держался бы только на том, что разметку не переписали.
     */
    fun setShape(shape: TableShape) {
        if (shape !in state.tableShapes) return
        state = state.copy(shape = shape)
    }

    /**
     * List reorder: the seat at [from] moves to [to], the rest shift to close the gap.
     *
     * Same rule as [swap]: a stale index — the list shrank under the drag before it landed —
     * is ignored rather than thrown. Both indices name a seat that already exists, so both
     * are checked against [state]'s own [slots][SeatingUiState.slots] before either one moves:
     * [to] names the seat the dragged one lands on, never a position past the last seat.
     */
    fun move(from: Int, to: Int) {
        if (from !in state.slots.indices || to !in state.slots.indices) return
        val mutable = state.slots.toMutableList()
        val item = mutable.removeAt(from)
        mutable.add(to, item)
        state = state.copy(slots = mutable)
    }

    /**
     * Итоговые места движка. Вызывать только когда [SeatingUiState.canProceed] — иначе
     * список неполон.
     *
     * В место едет [SeatSlot.shortName]: все экраны партии — это стол, и имя на них
     * то, которым за столом зовут. Паспортное остаётся в клубе.
     *
     * **Тёзки разводятся здесь, один раз на стол.** Приписка фамилии считается по всему
     * столу сразу (`tableNames`), а не по месту, — соседа место о себе не знает. Дальше
     * различённое имя едет в партию как обычное: движок, доска, разбор и карточка партии
     * годы спустя зовут человека так же, как звал его вслух ведущий.
     */
    fun seats(): List<Seat> {
        val marks = tableMarks(state.slots)
        return state.slots.mapIndexed { index, slot -> slot.toSeat(index + 1, mark = marks[index]) }
    }

    private fun setSlot(index: Int, slot: SeatSlot) {
        val mutable = state.slots.toMutableList()
        mutable[index] = slot
        state = state.copy(slots = mutable, error = null)
    }

    companion object {

        /**
         * Стол, каким его оставила прошлая партия, — но только числом мест: **кто** за ним
         * сидел, рассадка не помнит намеренно, за столом пересаживаются и состав меняется.
         * Число же обычно то же самое, и заводить десять мест по одному каждый вечер —
         * самое утомительное, что этот экран умеет требовать.
         *
         * Записанное число подрезается границами: настройки переживают версии приложения,
         * и число, верное вчера, границам сегодняшним подчиняться не обязано.
         */
        suspend fun forNewTable(settings: SettingsRepository): SeatViewModel =
            SeatViewModel(settings.observe().first().lastPlayerCount.coerceIn(MIN_PLAYER_COUNT, MAX_PLAYER_COUNT))

        /**
         * Сколько мест бывает за столом. Границы переехали сюда из настройки стола вместе
         * с самим числом игроков и **остались теми же**: четыре — предел, ниже которого
         * партии нет вовсе, двадцать четыре — предел, выше которого её не ведёт ни один
         * известный формат.
         *
         * Схема стола кончается раньше — на 16 местах ([TableSchema.carries]), — и это
         * не вторая граница, а свойство одной из двух картинок: стол на восемнадцать
         * рассаживается списком.
         */
        const val MIN_PLAYER_COUNT = 4
        const val MAX_PLAYER_COUNT = 24

        /** Стол по умолчанию — спортивная десятка: с неё начинают, если помнить нечего. */
        const val DEFAULT_PLAYER_COUNT = 10

        /**
         * Форма, которой схема этот стол несёт. Зовётся всюду, где меняется длина списка
         * мест: форма, которую стол перерос, рисует схему со слипшимися именами, а не пустой
         * экран, — то есть молча.
         *
         * Стол, которого не несёт ни одна форма, форму сохраняет: менять её не на что,
         * а показан он будет списком ([SeatingUiState.shownView]). Убавят места обратно —
         * вернётся та, которую ведущий выбирал.
         */
        private fun fitted(state: SeatingUiState): SeatingUiState = when {
            state.tableShapes.isEmpty() -> state
            state.shape in state.tableShapes -> state
            else -> state.copy(shape = state.tableShapes.first())
        }
    }
}
