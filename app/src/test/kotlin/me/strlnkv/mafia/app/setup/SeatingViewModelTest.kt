package me.strlnkv.mafia.app.setup

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.common.SeatView
import me.strlnkv.mafia.data.ClubPlayer

class SeatViewModelTest {

    private val gleb = ClubPlayer(id = "p1", name = "Глеб", active = true)
    private val anna = ClubPlayer(id = "p2", name = "Анна", active = true)
    private val sasha = ClubPlayer(id = "p3", name = "Александра", shortName = "Саша", active = true)

    // Task 19, Stage 3: assignClubPlayer's message has no default (a view model has no
    // Context) — no test here reads `.error`'s text, so an arbitrary placeholder is enough,
    // the same shape FullGameTest draws for MainViewModel's `unreadable`.
    private fun SeatViewModel.assignClubPlayer(index: Int, player: ClubPlayer) =
        assignClubPlayer(index, player, alreadySeatedMessage = "seat taken")

    @Test
    fun `seats number from one with no gaps`() {
        val vm = SeatViewModel(seatCount = 3)
        vm.assignGuest(0, "Игрок А")
        vm.assignGuest(1, "Игрок Б")
        vm.assignGuest(2, "Игрок В")

        assertEquals(listOf(1, 2, 3), vm.seats().map { it.no.value })
    }

    @Test
    fun `a club player picked into a seat carries their playerId`() {
        val vm = SeatViewModel(seatCount = 1)
        vm.assignClubPlayer(0, gleb)

        val seat = vm.seats().single()
        assertEquals("p1", seat.playerId)
        assertEquals("Глеб", seat.name)
    }

    @Test
    fun `a hand-typed guest carries no playerId, and that is fine`() {
        val vm = SeatViewModel(seatCount = 1)
        vm.assignGuest(0, "Гость")

        assertNull(vm.seats().single().playerId)
    }

    @Test
    fun `next is blocked until every seat is taken`() {
        val vm = SeatViewModel(seatCount = 4)
        assertFalse(vm.state.canProceed, "ещё никто не рассажен")

        listOf("Игрок А", "Игрок Б", "Игрок В").forEachIndexed(vm::assignGuest)
        assertFalse(vm.state.canProceed, "рассажены трое из четырёх")

        vm.assignGuest(3, "Игрок Г")
        assertTrue(vm.state.canProceed)
    }

    // ── Места заводят и убирают здесь ────────────────────────────────────────────
    //
    // Число игроков рождается на рассадке: ведущий сперва видит, кто пришёл, и только потом
    // собирает на этих людей состав ролей. Границы 4…24 переехали сюда вместе с числом.

    @Test
    fun `a seat added lands empty at the end and numbers itself`() {
        val vm = SeatViewModel(seatCount = 4)
        vm.assignGuest(0, "Аня")

        vm.addSeat()

        assertEquals(5, vm.state.slots.size)
        assertEquals(5, vm.state.requiredCount, "счётчик «занято … из …» считает по самим местам")
        assertFalse(vm.state.slots.last().isSeated, "новое место приходит пустым")
        assertEquals("Аня", vm.state.slots.first().name, "заведённые люди от нового места не двигаются")
    }

    @Test
    fun `the seat removed is the last one`() {
        val vm = SeatViewModel(seatCount = 5)
        listOf("Аня", "Боря", "Вера", "Гоша", "Дина").forEachIndexed(vm::assignGuest)

        vm.removeSeat()

        assertEquals(listOf("Аня", "Боря", "Вера", "Гоша"), vm.state.slots.map { it.name })
    }

    /**
     * **Границы держит рассадка, и держит их у самой двери вперёд**, а не только на кнопках,
     * которые двигают число. Стол на трёх человек не бывает, стол на двадцать пять — тоже.
     */
    @Test
    fun `the table holds between four and twenty four seats`() {
        val small = SeatViewModel(seatCount = SeatViewModel.MIN_PLAYER_COUNT)
        assertFalse(small.state.canRemoveSeat, "ниже четырёх убирать нечего")
        small.removeSeat()
        assertEquals(SeatViewModel.MIN_PLAYER_COUNT, small.state.slots.size, "стол ушёл ниже своего пола")

        val big = SeatViewModel(seatCount = SeatViewModel.MAX_PLAYER_COUNT)
        assertFalse(big.state.canAddSeat, "выше двадцати четырёх добавлять некуда")
        big.addSeat()
        assertEquals(SeatViewModel.MAX_PLAYER_COUNT, big.state.slots.size, "стол перерос свой потолок")
    }

    /**
     * Мест меньше четырёх не бывает, и **дальше такой стол не пускает сама рассадка** —
     * даже если все его места заняты. Проверка стоит на `canProceed`, а не только на кнопке
     * «−»: собранное мимо кнопок состояние (восстановлением, тестом, следующей правкой
     * экрана) не должно уметь увезти в движок партию на двоих.
     */
    @Test
    fun `a table below the floor does not proceed even when every seat is taken`() {
        val vm = SeatViewModel(seatCount = 2)
        vm.assignGuest(0, "Аня")
        vm.assignGuest(1, "Боря")

        assertFalse(vm.state.canProceed, "стол на двоих дальше рассадки не идёт")
    }

    /**
     * **Стол, переросший схему, не роняет экран, а становится списком.** Схема несёт 16 мест
     * квадратом, а стол собирается до 24: семнадцатое место убирает вид «Стол» целиком,
     * и это происходит под пальцем ведущего, который жмёт «+», а не при открытии экрана.
     */
    @Test
    fun `a seat past the schema limit drops the table view to the list`() {
        val vm = SeatViewModel(seatCount = 16)
        vm.setView(SeatView.TABLE)
        assertEquals(SeatView.TABLE, vm.state.shownView)
        assertEquals(TableShape.SQUARE, vm.state.shape, "16 мест несёт только квадрат")

        vm.addSeat()

        assertFalse(vm.state.canShowTable, "17 мест не несёт ни одна форма")
        assertEquals(SeatView.LIST, vm.state.shownView, "экран обязан показать список, а не пустую схему")

        // Место убрали обратно — вид возвращается: ведущий его выбирал, и отменять за него нечего.
        vm.removeSeat()
        assertEquals(SeatView.TABLE, vm.state.shownView)
        assertEquals(TableShape.SQUARE, vm.state.shape)
    }

    /**
     * **Форма, которую стол перерос, меняется на несущую сразу**, а не в тот кадр, когда
     * схема нарисует слипшиеся имена. Двенадцать мест несёт «с торцами», тринадцать — уже нет.
     */
    @Test
    fun `a shape outgrown by the table gives way to one that carries it`() {
        val vm = SeatViewModel(seatCount = 12)
        assertEquals(TableShape.WITH_HEADS, vm.state.shape)

        vm.addSeat()

        assertEquals(TableShape.FACING_ONLY, vm.state.shape, "«с торцами» тринадцать мест не несёт")
        assertTrue(vm.state.shape in vm.state.tableShapes)
    }

    /** Порядок мест от нового места не сбивается: номер — это позиция в списке. */
    @Test
    fun `seats keep numbering from one after seats are added and removed`() {
        val vm = SeatViewModel(seatCount = 4)
        listOf("Аня", "Боря", "Вера", "Гоша").forEachIndexed(vm::assignGuest)
        vm.addSeat()
        vm.assignGuest(4, "Дина")
        vm.removeSeat()
        vm.addSeat()
        vm.assignGuest(4, "Егор")

        assertEquals(listOf(1, 2, 3, 4, 5), vm.seats().map { it.no.value })
        assertEquals(listOf("Аня", "Боря", "Вера", "Гоша", "Егор"), vm.seats().map { it.name })
    }

    @Test
    fun `the same club member cannot be seated twice`() {
        val vm = SeatViewModel(seatCount = 2)
        vm.assignClubPlayer(0, gleb)

        vm.assignClubPlayer(1, gleb)

        assertNotNull(vm.state.error, "второе место не должно тихо забрать того же игрока")
        assertEquals(1, vm.state.slots.count { it.playerId == gleb.id })
        assertNull(vm.state.slots[1].playerId, "второе место осталось пустым")
    }

    @Test
    fun `reassigning a slot to the player already sitting there is not a duplicate`() {
        val vm = SeatViewModel(seatCount = 1)
        vm.assignClubPlayer(0, gleb)

        vm.assignClubPlayer(0, gleb)

        assertNull(vm.state.error)
        assertEquals("p1", vm.state.slots[0].playerId)
    }

    @Test
    fun `moving a seated club player elsewhere frees their old seat for someone else`() {
        val vm = SeatViewModel(seatCount = 2)
        vm.assignClubPlayer(0, gleb)

        vm.assignClubPlayer(1, gleb)
        assertNotNull(vm.state.error)

        vm.assignGuest(0, "")
        vm.assignClubPlayer(1, gleb)

        assertNull(vm.state.error)
        assertEquals("p1", vm.state.slots[1].playerId)
    }

    @Test
    fun `dragging reorders seats and the order sticks`() {
        val vm = SeatViewModel(seatCount = 3)
        vm.assignGuest(0, "Первый")
        vm.assignGuest(1, "Второй")
        vm.assignGuest(2, "Третий")

        vm.move(from = 0, to = 2)

        assertEquals(listOf("Второй", "Третий", "Первый"), vm.seats().map { it.name })
        assertEquals(listOf(1, 2, 3), vm.seats().map { it.no.value })
    }

    /**
     * **A stale index is ignored, not thrown.** A drag that started before the count shrank
     * under the finger — a removed seat, a redraw that landed late — hands `move`/`swap` an
     * index the list no longer has. `addSeat`/`removeSeat` answer a count past their own
     * bound the same way: nothing happens, and there is no host mistake to report.
     */
    @Test
    fun `a stale move index is ignored, not thrown`() {
        val vm = SeatViewModel(seatCount = 3)
        vm.assignGuest(0, "First")
        vm.assignGuest(1, "Second")
        vm.assignGuest(2, "Third")
        val before = vm.state.slots

        vm.move(from = 5, to = 1)
        vm.move(from = 1, to = 5)

        assertEquals(before, vm.state.slots, "a move naming a seat that is not there changed the table")
    }

    /**
     * Главное отличие обмена от сдвига цепочки: за столом пересаживаются парами. Сдвиг,
     * подставленный вместо обмена, прошёл бы любую проверку на «эти двое поменялись» —
     * ловится он только тем, что все остальные остались на своих местах.
     */
    @Test
    fun `swapping two seats moves exactly those two and leaves everyone else alone`() {
        val vm = SeatViewModel(seatCount = 5)
        val before = listOf("Первый", "Второй", "Третий", "Четвёртый", "Пятый")
        before.forEachIndexed { index, name -> vm.assignGuest(index, name) }

        vm.swap(1, 4)

        assertEquals(
            listOf("Первый", "Пятый", "Третий", "Четвёртый", "Второй"),
            vm.seats().map { it.name },
        )
    }

    @Test
    fun `swapping is the same whichever of the two is taken first`() {
        val vm = SeatViewModel(seatCount = 4)
        listOf("А", "Б", "В", "Г").forEachIndexed { index, name -> vm.assignGuest(index, name) }

        vm.swap(3, 0)

        assertEquals(listOf("Г", "Б", "В", "А"), vm.seats().map { it.name })
    }

    /** Клубный игрок, переехавший на другое место, остаётся клубным — иначе партия выпадет из его статистики. */
    @Test
    fun `a club player swapped to another seat keeps their playerId`() {
        val vm = SeatViewModel(seatCount = 3)
        vm.assignClubPlayer(0, gleb)
        vm.assignGuest(1, "Гость")
        vm.assignClubPlayer(2, anna)

        vm.swap(0, 1)

        val seats = vm.seats()
        assertEquals("Гость", seats[0].name)
        assertNull(seats[0].playerId, "гость и после пересадки без playerId")
        assertEquals("Глеб", seats[1].name)
        assertEquals("p1", seats[1].playerId, "Глеб переехал вместе со своим playerId")
        assertEquals("p2", seats[2].playerId, "Анну обмен не касался")
    }

    /**
     * **Короткое имя доезжает до плитки.** Поле `shortName` было объявлено ещё в прошлой
     * редакции и в движок не уходило: ведущий правил «Александру» на «Сашу», а на плитке
     * по-прежнему стояла «Александра» — 92.3 dp в поле 60, то есть одно начало имени с краем,
     * уходящим в затухание (`ARCHITECTURE.md § A seat's name is drawn whole or start-first, and never vanishes`).
     *
     * Проверяется именно место движка: плитку строят из него, и лечится теснота данными,
     * а не кеглем.
     */
    @Test
    fun `the short name is the name the engine seat carries`() {
        val vm = SeatViewModel(seatCount = 2)
        vm.assignClubPlayer(0, sasha)
        vm.assignGuest(1, "Гость")

        assertEquals("Саша", vm.seats()[0].name, "в место едет имя за столом, а не паспортное")
        assertEquals("Александра", vm.state.slots[0].name, "в списке рассадки остаётся полное")
        assertEquals("p3", vm.seats()[0].playerId, "полное имя не теряется — партия связана с клубом по id")
        assertEquals("Гость", vm.seats()[1].name, "у гостя короткое имя и есть полное")
    }

    /** Короткое имя за столом переезжает вместе с человеком, а не остаётся на месте. */
    @Test
    fun `the table short name travels with the player`() {
        val vm = SeatViewModel(seatCount = 2)
        vm.assignClubPlayer(0, sasha)
        vm.assignGuest(1, "Гость")

        assertEquals("Саша", vm.state.slots[0].shortName, "из клуба берётся короткое имя за столом")

        vm.swap(0, 1)

        assertEquals("Саша", vm.state.slots[1].shortName)
        assertEquals("Александра", vm.state.slots[1].name, "в списке остаётся полное имя")
        assertEquals("Саша", vm.seats()[1].name, "и в место движка едет короткое, с нового места")
    }

    /** Меняется картинка, кто где сидит, — не нумерация. */
    @Test
    fun `a swap does not renumber the seats`() {
        val vm = SeatViewModel(seatCount = 4)
        listOf("А", "Б", "В", "Г").forEachIndexed { index, name -> vm.assignGuest(index, name) }

        vm.swap(0, 3)

        assertEquals(listOf(1, 2, 3, 4), vm.seats().map { it.no.value })
        assertEquals(4, vm.state.slots.size, "мест столько же, сколько было")
    }

    /** Same rule as `move`: an index the table no longer carries is ignored, not thrown. */
    @Test
    fun `a stale swap index is ignored, not thrown`() {
        val vm = SeatViewModel(seatCount = 2)
        vm.assignClubPlayer(0, gleb)
        val before = vm.state.slots

        vm.swap(0, 9)
        vm.swap(9, 0)
        vm.swap(-1, 1)

        assertEquals(before, vm.state.slots, "a swap naming a seat that is not there changed the table")
    }

    /**
     * The same stale-index question reaches every direct `slots[index]` read in this
     * class — `assignClubPlayer`, `assignGuest`, `setNickname` — and the answer is the
     * same one `move`/`swap` give: ignored, because there is no host mistake to name.
     */
    @Test
    fun `a stale index into assignClubPlayer, assignGuest or setNickname is ignored`() {
        val vm = SeatViewModel(seatCount = 2)
        vm.assignGuest(0, "First")
        val before = vm.state.slots

        vm.assignClubPlayer(9, gleb)
        vm.assignGuest(9, "Latecomer")
        vm.setNickname(9, "Nickname")

        assertEquals(before, vm.state.slots, "an assignment to a seat that is not there changed the table")
    }

    @Test
    fun `swapping a seat with itself changes nothing`() {
        val vm = SeatViewModel(seatCount = 2)
        vm.assignClubPlayer(0, gleb)
        val before = vm.state.slots

        vm.swap(0, 0)

        assertEquals(before, vm.state.slots)
    }

    /** Пустое место — тоже место: на схему пересаживают и в пустоту. */
    @Test
    fun `swapping with an empty seat leaves it empty and moves the player`() {
        val vm = SeatViewModel(seatCount = 2)
        vm.assignClubPlayer(0, gleb)

        vm.swap(0, 1)

        assertFalse(vm.state.slots[0].isSeated)
        assertEquals("p1", vm.state.slots[1].playerId)
    }

    /** Завёл имена списком, перешёл на стол — все на месте. */
    @Test
    fun `switching the view keeps everything typed into the list`() {
        val vm = SeatViewModel(seatCount = 3)
        vm.assignClubPlayer(0, gleb)
        vm.assignGuest(1, "Гость")
        val before = vm.state.slots

        vm.setView(SeatView.TABLE)

        assertEquals(SeatView.TABLE, vm.state.view)
        assertEquals(before, vm.state.slots)

        vm.setView(SeatView.LIST)

        assertEquals(SeatView.LIST, vm.state.view)
        assertEquals(before, vm.state.slots, "и обратно тоже ничего не потеряло")
    }

    /** Форма — картинка стола, а не рассадка: смена формы не двигает людей. */
    @Test
    fun `changing the table shape does not move anybody`() {
        val vm = SeatViewModel(seatCount = 3)
        listOf("А", "Б", "В").forEachIndexed { index, name -> vm.assignGuest(index, name) }
        val before = vm.state.slots

        vm.setShape(TableShape.FACING_ONLY)

        assertEquals(TableShape.FACING_ONLY, vm.state.shape)
        assertEquals(before, vm.state.slots)
    }

    /** Список умолчание: он для того, чтобы завести людей. */
    @Test
    fun `the list is the view a fresh table opens in`() {
        assertEquals(SeatView.LIST, SeatViewModel(seatCount = 10).state.view)
    }

    // ── «Заполнить из клуба» ─────────────────────────────────────────────────────

    private val club = listOf(gleb, anna, sasha)

    @Test
    fun `filling from the club seats everyone it can, top down`() {
        val vm = SeatViewModel(seatCount = 4)

        vm.fillFromClub(club)

        assertEquals(listOf("Глеб", "Анна", "Александра", ""), vm.state.slots.map { it.name })
        assertEquals(listOf("p1", "p2", "p3"), vm.state.slots.mapNotNull { it.playerId })
        assertEquals("Саша", vm.state.slots[2].shortName, "имя за столом приезжает вместе с человеком")
    }

    /**
     * **Единственное место экрана, где ведущий мог бы потерять набранное.** Потерять нечего
     * по устройству: занятое место пропускается, и проверка ловит именно это — гость,
     * набранный руками, стоит на своём месте после заполнения.
     */
    @Test
    fun `filling from the club never overwrites what the host typed`() {
        val vm = SeatViewModel(seatCount = 4)
        vm.assignGuest(0, "Гость")
        vm.assignGuest(2, "Пётр")

        vm.fillFromClub(club)

        assertEquals(listOf("Гость", "Глеб", "Пётр", "Анна"), vm.state.slots.map { it.name })
        assertNull(vm.state.slots[0].playerId, "гость остался гостем")
        assertNull(vm.state.slots[2].playerId)
    }

    /** За столом человек один: кто уже сидит, того заполнение не сажает во второй раз. */
    @Test
    fun `filling from the club skips club members already seated`() {
        val vm = SeatViewModel(seatCount = 3)
        vm.assignClubPlayer(2, anna)

        vm.fillFromClub(club)

        assertEquals(listOf("Глеб", "Александра", "Анна"), vm.state.slots.map { it.name })
        assertEquals(1, vm.state.slots.count { it.playerId == anna.id })
    }

    /** Клуб короче стола — сажает скольких может: «занято 3 из 6» это работа, а не отказ. */
    @Test
    fun `a club shorter than the table leaves the rest of the seats empty`() {
        val vm = SeatViewModel(seatCount = 6)

        vm.fillFromClub(club)

        assertEquals(3, vm.state.seatedCount)
        assertEquals(6, vm.state.slots.size)
        assertFalse(vm.state.canProceed, "недозаполненный стол дальше не пускает")
    }

    /** Стол занят целиком — заполнять нечего, и трогать тоже. */
    @Test
    fun `filling a full table changes nothing`() {
        val vm = SeatViewModel(seatCount = 2)
        vm.assignGuest(0, "Первый")
        vm.assignGuest(1, "Второй")
        val before = vm.state.slots

        vm.fillFromClub(club)

        assertEquals(before, vm.state.slots)
    }

    /** Клуб целиком за столом — второго прохода не происходит. */
    @Test
    fun `filling twice does not seat anybody twice`() {
        val vm = SeatViewModel(seatCount = 6)
        vm.fillFromClub(club)
        val once = vm.state.slots

        vm.fillFromClub(club)

        assertEquals(once, vm.state.slots)
    }

    @Test
    fun `filling from an empty club changes nothing`() {
        val vm = SeatViewModel(seatCount = 3)
        vm.assignGuest(0, "Гость")
        val before = vm.state.slots

        vm.fillFromClub(emptyList())

        assertEquals(before, vm.state.slots)
    }

    /** Случайно набранный пробел место не запирает: `assignGuest` его подрезает, и место пусто. */
    @Test
    fun `a seat holding only spaces counts as empty`() {
        val vm = SeatViewModel(seatCount = 2)
        vm.assignGuest(0, "   ")

        vm.fillFromClub(club)

        assertEquals(listOf("Глеб", "Анна"), vm.state.slots.map { it.name })
    }

    /** Заполнение — успех, а не вторая половина неудачной попытки посадить кого-то. */
    @Test
    fun `filling from the club clears a stale error`() {
        val vm = SeatViewModel(seatCount = 3)
        vm.assignClubPlayer(0, gleb)
        vm.assignClubPlayer(1, gleb)
        assertNotNull(vm.state.error)

        vm.fillFromClub(club)

        assertNull(vm.state.error)
    }

    // --- Столы, которые схема не несёт -------------------------------------------------
    //
    // Схема 360 × 470 несёт 12 мест «с торцами», 14 «только напротив», 14 кругом и 16
    // квадратом, а стол собирается до 24 (`SeatViewModel.MAX_PLAYER_COUNT`). Пока
    // раскладка не решена, вид «Стол» на больших столах **не предлагается** — это заглушка,
    // а не правило.
    //
    // Формы, которые стол не несёт, из переключателя не пропадают: экран рисует все четыре
    // и гасит непроходящие. Здесь проверяется, какие из них **включены**.

    @Test
    fun `стол, который несут все четыре формы, включает все четыре`() {
        val vm = SeatViewModel(seatCount = 12)

        assertEquals(TableShape.OFFERED, vm.state.tableShapes)
        assertTrue(vm.state.canShowTable)
    }

    @Test
    fun `форма, чей предел стол перерос, гаснет одна, а не тянет за собой остальные`() {
        val vm = SeatViewModel(seatCount = 13)

        assertEquals(
            listOf(TableShape.FACING_ONLY, TableShape.SQUARE, TableShape.CIRCLE),
            vm.state.tableShapes,
            "«с торцами» несёт только 12, остальные три — больше",
        )
        assertTrue(vm.state.canShowTable, "13 мест несут три формы из четырёх")
        assertEquals(
            TableShape.FACING_ONLY,
            vm.state.shape,
            "умолчание «с торцами» на этом столе не работает, форма обязана быть несущей",
        )
    }

    /**
     * **Пятнадцать и шестнадцать мест держит один квадрат** — и держал бы всё это время.
     * Пока квадрат до переключателя не доходил, эти два стола оставались списком, хотя
     * схема их несёт.
     */
    @Test
    fun `на столе, который несёт одна форма, остаётся она — и стол открывается в ней`() {
        for (seats in intArrayOf(15, 16)) {
            val vm = SeatViewModel(seatCount = seats)

            assertEquals(listOf(TableShape.SQUARE), vm.state.tableShapes, "$seats мест несёт только квадрат")
            assertTrue(vm.state.canShowTable, "$seats мест квадрат несёт")
            assertEquals(TableShape.SQUARE, vm.state.shape, "стол открывается формой, которая его несёт")
        }
    }

    @Test
    fun `стол, который не несёт ни одна форма, вида «Стол» не имеет`() {
        val vm = SeatViewModel(seatCount = 17)

        assertEquals(emptyList(), vm.state.tableShapes)
        assertFalse(vm.state.canShowTable, "17 мест не несёт ни одна из четырёх форм")
    }

    @Test
    fun `на такой стол не переключиться, даже если попросить`() {
        val vm = SeatViewModel(seatCount = 17)

        vm.setView(SeatView.TABLE)

        assertEquals(SeatView.LIST, vm.state.view, "модель не должна вставать в вид, которого нет")
        assertEquals(SeatView.LIST, vm.state.shownView)
    }

    @Test
    fun `форму, которой на этом столе нет, поставить нельзя`() {
        val vm = SeatViewModel(seatCount = 13)

        vm.setShape(TableShape.WITH_HEADS)

        assertEquals(TableShape.FACING_ONLY, vm.state.shape, "«с торцами» 13 мест не несёт")
    }

    @Test
    fun `вид «Стол», выставленный мимо модели, экран всё равно не покажет`() {
        // Состояние собирается руками, как его мог бы собрать restore или тест экрана:
        // решение «что показать» живёт в состоянии, а не в двух местах сразу.
        val state = SeatingUiState(
            slots = List(17) { SeatSlot() },
            view = SeatView.TABLE,
        )

        assertEquals(SeatView.LIST, state.shownView)
    }

    @Test
    fun `на столе, который схема несёт, вид «Стол» работает как работал`() {
        val vm = SeatViewModel(seatCount = 10)

        vm.setView(SeatView.TABLE)

        assertEquals(SeatView.TABLE, vm.state.view)
        assertEquals(SeatView.TABLE, vm.state.shownView)
    }

    // ── Прозвище на партию ───────────────────────────────────────────────────────

    @Test
    fun `прозвище уезжает в место и вытесняет имя за столом`() {
        val vm = SeatViewModel(seatCount = 1)
        vm.assignClubPlayer(0, sasha)
        vm.setNickname(0, "Шум")

        val seat = vm.seats().single()
        assertEquals("Шум", seat.nickname)
        assertEquals("Саша", seat.name, "имя за столом никуда не девается — оно нужно падежам")
        assertEquals("p3", seat.playerId, "связь с клубом прозвище не рвёт: партия обязана попасть в статистику")
        assertEquals("Шум", seat.spokenName)
    }

    /**
     * **Набор имени прозвище не стирает.** `assignGuest` зовут на каждую нажатую букву,
     * и слот пересоздаётся целиком: без явного переноса ведущий, дописавший к «Лена»
     * фамилию, терял бы взятое минуту назад прозвище — молча и посреди строки.
     */
    @Test
    fun `прозвище переживает набор имени и выбор из клуба`() {
        val vm = SeatViewModel(seatCount = 1)
        vm.setNickname(0, "Шум")

        vm.assignGuest(0, "Ле")
        vm.assignGuest(0, "Лен")
        vm.assignGuest(0, "Лена")
        assertEquals("Шум", vm.state.slots.single().nickname)

        vm.assignClubPlayer(0, anna)
        assertEquals("Шум", vm.state.slots.single().nickname, "выбор из клуба уточняет человека, а не меняет его")
    }

    /** Место освободили — прозвище ушло вместе с человеком: оно было взято ему, а не стулу. */
    @Test
    fun `пустое место теряет прозвище`() {
        val vm = SeatViewModel(seatCount = 1)
        vm.assignGuest(0, "Лена")
        vm.setNickname(0, "Шум")

        vm.assignGuest(0, "")

        assertEquals("", vm.state.slots.single().nickname)
    }

    /** Пробелы в поле — это «прозвища не брали», а не прозвище из пробелов. */
    @Test
    fun `прозвище из пробелов остаётся пустым`() {
        val vm = SeatViewModel(seatCount = 1)
        vm.assignGuest(0, "Лена")
        vm.setNickname(0, "   ")

        assertEquals("Лена", vm.seats().single().spokenName)
    }

    /** Пересадка везёт слот целиком: человека переселили вместе с тем, как его сегодня зовут. */
    @Test
    fun `прозвище переезжает вместе с человеком`() {
        val vm = SeatViewModel(seatCount = 2)
        vm.assignGuest(0, "Лена")
        vm.setNickname(0, "Шум")
        vm.assignGuest(1, "Глеб")

        vm.swap(0, 1)
        assertEquals(listOf("", "Шум"), vm.seats().map { it.nickname })

        vm.move(1, 0)
        assertEquals(listOf("Шум", ""), vm.seats().map { it.nickname })
    }

    // --- Inputs the stale-index fix was never fed ---

    /**
     * The first index past the end — exactly `slots.size` — and the first below zero, at every door
     * that names a seat by index. The stale-index tests above feed 5 and 9 to tables of 2 and 3;
     * the boundary is where an off-by-one lives.
     */
    @Test
    fun `an index at exactly the seat count or below zero is ignored at every door`() {
        val vm = SeatViewModel(seatCount = 4)
        (0 until 4).forEach { vm.assignGuest(it, "Guest $it") }
        val before = vm.state.slots

        for (bad in listOf(before.size, -1)) {
            vm.move(bad, 0)
            vm.move(0, bad)
            vm.swap(bad, 0)
            vm.swap(0, bad)
            vm.assignGuest(bad, "Latecomer")
            vm.setNickname(bad, "Nick")
            vm.assignClubPlayer(bad, gleb)
        }

        assertEquals(before, vm.state.slots, "an index the table does not carry changed the table")
    }

    /**
     * The row of the seat just removed keeps its field focused for a frame, and the next keystroke
     * names a seat that is gone. It must neither bring the seat back nor land in a neighbour.
     */
    @Test
    fun `a keystroke into the seat just removed changes nothing`() {
        val vm = SeatViewModel(seatCount = 5)
        (0 until 5).forEach { vm.assignGuest(it, "Guest $it") }
        vm.removeSeat()
        val before = vm.state.slots

        vm.assignGuest(4, "Guest 4x")
        vm.setNickname(4, "Nick")
        vm.assignClubPlayer(4, gleb)

        assertEquals(before, vm.state.slots, "a keystroke into a removed seat changed the table")
    }
}
