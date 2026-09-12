package me.strlnkv.mafia.app.club

import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import me.strlnkv.mafia.app.FakeArchive
import me.strlnkv.mafia.data.ClubPlayer
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.Game
import me.strlnkv.mafia.engine.GameEvent
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.Seat
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.TableConfig

/**
 * «Играли гостями сегодня» — секция, которая существует ради одного действия и одного вечера.
 *
 * Три утверждения проверяются здесь, и каждое из них однажды можно было решить неверно:
 *
 * 1. **Гость — это место без `playerId`**, а не имя, которого нет в клубе. Связь между
 *    партией и человеком в архиве уже есть, и второе определение того же разошлось бы
 *    с первым на первом же тёзке.
 * 2. **«Сегодня» — это вечер**, а не календарные сутки: партия в 02:28 принадлежит вечеру,
 *    начавшемуся накануне. Граница одна на приложение (`Evening`), и архив режет список
 *    по ней же.
 * 3. **Повышение не переписывает историю.** У мест в сыгранных партиях `playerId` остаётся
 *    пустым: тогда приложение не знало, что это он. Секция говорит это вслух, и код обязан
 *    говорить то же самое.
 *
 * Время фиксировано вместе с часовым поясом — как в `ArchiveViewModelTest`: тест, читающий
 * пояс машины, проверял бы её настройку, а не разрез по вечерам.
 */
class GuestsTest {

    private val catalog = RoleCatalog.builtIn()
    private val zone = ZoneId.of("Europe/Moscow")

    /** Вечер 30 августа 2026 идёт уже вторые сутки — «сегодня» для всех проверок ниже. */
    private val now = at(day = 31, hour = 1, minute = 15)

    private fun at(day: Int, hour: Int, minute: Int = 0): Long =
        LocalDateTime.of(2026, 8, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

    private fun club(vararg names: String) = names.mapIndexed { i, name ->
        ClubPlayer(id = "id-$i", name = name, active = true)
    }

    /** Стол из переданных мест: одна мафия, остальные мирные — партии тут ровно для рассадки. */
    private fun game(seats: List<Seat>): Game {
        val roster = mapOf(BuiltInRoles.MAFIA to 1, BuiltInRoles.CIVILIAN to seats.size - 1)
        val game = Game(catalog)
        game.start(TableConfig(roster), seats, roster.keys.map(catalog::role))
        return game
    }

    private fun seat(no: Int, name: String, playerId: String? = null) = Seat(SeatNo(no), name, playerId)

    private suspend fun FakeArchive.put(id: String, startedAt: Long, seats: List<Seat>) {
        create(id, startedAt)
        save(id, game(seats), finishedAt = null)
    }

    // A test double, not the real word — Task 19, Stage 5, part B (see MainViewModelTest's
    // UNREADABLE_TEMPLATE for the same shape).
    private val PLAYER_SAVE_FAILED_TEMPLATE = "player save failed: %1\$s"

    // What [PLAYER_SAVE_FAILED_TEMPLATE] falls back to when the caught exception's own
    // `message` is `null` (Task 19, Stage 5, part B, tester's second round) — a test double.
    private val REFUSAL_REASON_UNKNOWN = "unknown reason"

    private fun viewModel(archive: FakeArchive, repository: FakePlayerRepository = FakePlayerRepository()) =
        ClubViewModel(repository, archive, PLAYER_SAVE_FAILED_TEMPLATE, REFUSAL_REASON_UNKNOWN, zone = zone, now = { now })

    // ── Гость — это место без playerId ───────────────────────────────────────────

    @Test
    fun `гостем считается место без клубного идентификатора, а не незнакомое имя`() {
        val events = game(
            listOf(
                seat(1, "Аня", playerId = "id-0"),
                seat(2, "Дима"),
                seat(3, "Света"),
            ),
        ).events

        assertEquals(listOf("Дима", "Света"), guestNames(events))
    }

    /**
     * Тёзка за столом — самый дорогой промах этой секции: клубная Аня сидела рядом с гостьей
     * Аней, и решение по имени объявило бы клубной обеих. Решает `playerId`, и обе строки
     * остаются на своих местах: одна в партии со статистикой, вторая — гостьей.
     */
    @Test
    fun `клубный игрок и его тёзка-гость за одним столом не путаются`() {
        val events = game(
            listOf(
                seat(1, "Аня", playerId = "id-0"),
                seat(2, "Аня"),
                seat(3, "Глеб", playerId = "id-1"),
            ),
        ).events

        assertEquals(listOf("Аня"), guestNames(events), "гость определяется идентификатором, а не именем")
    }

    @Test
    fun `пустое место гостем не считается`() {
        val seats = listOf(seat(1, "Дима"), seat(2, "  "), seat(3, "Глеб", playerId = "id-0"))
        assertEquals(listOf("Дима"), guestNames(game(seats).events))
    }

    @Test
    fun `партия без рассадки не роняет разбор`() {
        assertEquals(emptyList(), guestNames(emptyList<GameEvent>()))
    }

    // ── Кого предлагать заводить ─────────────────────────────────────────────────

    @Test
    fun `имя, которое клуб уже знает, второй строкой не предлагается`() {
        val names = listOf("Дима", "Света")

        assertEquals(listOf("Света"), guestsToAdmit(names, club("Дима", "Аня")))
    }

    /** Клубную «Александру» ведущий зовёт за столом «Сашей» — и «Саша» за вечер уже заведён. */
    @Test
    fun `короткое имя клубного игрока тоже считается знакомым`() {
        val club = listOf(
            ClubPlayer(id = "1", name = "Александра", shortName = "Саша", active = true),
        )

        assertEquals(emptyList(), guestsToAdmit(listOf("Саша"), club))
    }

    @Test
    fun `один гость трёх партий подряд стоит в списке один раз`() {
        val names = listOf("Дима", "Света", "дима", "Дима")

        assertEquals(listOf("Дима", "Света"), guestsToAdmit(names, club()))
    }

    @Test
    fun `отставленный игрок клуба вторым экземпляром не заводится`() {
        val retired = listOf(ClubPlayer(id = "1", name = "Света", active = false))

        assertEquals(
            emptyList(),
            guestsToAdmit(listOf("Света"), retired),
            "из клуба он ушёл, а из клуба же и не исчез: «+» завёл бы второго",
        )
    }

    // ── «Сегодня» — это вечер ────────────────────────────────────────────────────

    @Test
    fun `гости вечера собираются со всех его партий, включая заполночные`() = runTest {
        val archive = FakeArchive()
        archive.put("вечер, 23:40", at(day = 30, hour = 23, minute = 40), listOf(seat(1, "Дима"), seat(2, "Глеб", "id-0")))
        archive.put("вечер, 02:28", at(day = 31, hour = 2, minute = 28), listOf(seat(1, "Света"), seat(2, "Глеб", "id-0")))

        val vm = viewModel(archive)
        vm.refresh()

        assertEquals(
            listOf("Света", "Дима"),
            vm.state.value.guests,
            "партия в 02:28 сыграна тем же вечером, что и в 23:40 — свежая партия идёт первой",
        )
    }

    @Test
    fun `гость прошлого вечера в секции не стоит`() = runTest {
        val archive = FakeArchive()
        archive.put("вчера", at(day = 29, hour = 21), listOf(seat(1, "Дима"), seat(2, "Глеб", "id-0")))

        val vm = viewModel(archive)
        vm.refresh()

        assertEquals(
            emptyList(),
            vm.state.value.guests,
            "секция полезна ровно в тот вечер, когда гости ещё в памяти у ведущего",
        )
    }

    /**
     * Шесть утра — граница вечера, и она общая с архивом. Партия, начатая в 05:59,
     * принадлежит вечеру накануне, в 06:01 — уже сегодняшнему.
     */
    @Test
    fun `граница вечера у клуба та же, что у архива`() = runTest {
        val archive = FakeArchive()
        archive.put("до шести", at(day = 30, hour = 5, minute = 59), listOf(seat(1, "Рано"), seat(2, "Глеб", "id-0")))
        archive.put("после шести", at(day = 30, hour = 6, minute = 1), listOf(seat(1, "Поздно"), seat(2, "Глеб", "id-0")))

        val vm = viewModel(archive)
        vm.refresh()

        assertEquals(listOf("Поздно"), vm.state.value.guests)
    }

    @Test
    fun `нечитаемая партия не роняет клуб и не отнимает у него секцию`() = runTest {
        val archive = FakeArchive()
        archive.put("сломана", at(day = 30, hour = 21), listOf(seat(1, "Дима"), seat(2, "Глеб", "id-0")))
        archive.put("цела", at(day = 30, hour = 22), listOf(seat(1, "Света"), seat(2, "Глеб", "id-0")))
        archive.corrupt("сломана")

        val vm = viewModel(archive)
        vm.refresh()

        assertEquals(listOf("Света"), vm.state.value.guests)
        assertNull(vm.state.value.error, "нечитаемая партия — забота архива, а не сообщение на клубе")
    }

    @Test
    fun `вечер без гостей секции не заводит`() = runTest {
        val archive = FakeArchive()
        archive.put("клубный вечер", at(day = 30, hour = 21), listOf(seat(1, "Глеб", "id-0"), seat(2, "Аня", "id-1")))

        val vm = viewModel(archive)
        vm.refresh()

        assertEquals(emptyList(), vm.state.value.guests)
    }

    // ── Заведение в клуб ─────────────────────────────────────────────────────────

    @Test
    fun `гость заводится в клуб одним знаком и получает вторую форму имени по правилу`() = runTest {
        val archive = FakeArchive()
        archive.put("вечер", at(day = 30, hour = 22), listOf(seat(1, "Лена"), seat(2, "Глеб", "id-0")))

        val vm = viewModel(archive)
        vm.refresh()
        vm.admit("Лена")

        val added = vm.state.value.players.single()
        assertEquals("Лена", added.name)
        assertEquals("Лена", added.shortName, "сокращать за ведущего некому: имя как есть")
        assertEquals("Лену", added.accusative, "«Ночью город потерял Лену» — та же дверь, что у обычного заведения")
        assertTrue(added.active)
    }

    /**
     * Род не спрашивается и **не угадывается**: «Саша», «Женя», «Валя» ломают любое правило
     * по последней букве, а ошибка вылезает вслух за столом. `null` здесь — честное
     * «не спрошено», с которым приложение уже умеет говорить.
     */
    @Test
    fun `род заведённого гостя остаётся не спрошенным`() = runTest {
        val archive = FakeArchive()
        archive.put("вечер", at(day = 30, hour = 22), listOf(seat(1, "Женя"), seat(2, "Глеб", "id-0")))

        val vm = viewModel(archive)
        vm.refresh()
        vm.admit("Женя")

        assertNull(vm.state.value.players.single().gender)
    }

    @Test
    fun `заведённый гость уходит из секции сам`() = runTest {
        val archive = FakeArchive()
        archive.put("вечер", at(day = 30, hour = 22), listOf(seat(1, "Дима"), seat(2, "Света")))

        val vm = viewModel(archive)
        vm.refresh()
        vm.admit("Дима")

        assertEquals(listOf("Света"), vm.state.value.guests)
    }

    /**
     * **Главное обещание секции.** Подпись говорит «считать начнём с новых партий», и это
     * не оговорка на будущее, а описание того, что происходит: сыгранная партия остаётся
     * записанной ровно так, как была сыграна.
     */
    @Test
    fun `заведение в клуб не переписывает сыгранную партию`() = runTest {
        val archive = FakeArchive()
        archive.put("вечер", at(day = 30, hour = 22), listOf(seat(1, "Дима"), seat(2, "Глеб", "id-0")))

        val vm = viewModel(archive)
        vm.refresh()
        vm.admit("Дима")

        val seats = archive.loadEvents("вечер").orEmpty()
            .filterIsInstance<GameEvent.TableSet>()
            .single()
            .seats

        assertNull(
            seats.single { it.name == "Дима" }.playerId,
            "у места в сыгранной партии идентификатор остался пустым: тогда приложение не знало, что это он",
        )
    }
}
