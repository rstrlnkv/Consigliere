package me.strlnkv.mafia.app.club

import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.FakeArchive
import me.strlnkv.mafia.app.common.GenderedPhrase
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.Game
import me.strlnkv.mafia.engine.NightAction
import me.strlnkv.mafia.engine.RemovalReason
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.Seat
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.TableConfig

/**
 * Вторая строка строки клуба — счёт партий, и держится он на двух утверждениях.
 *
 * 1. **Счёт берётся из свода статистики, а не считается второй раз.** Два счётчика одного
 *    и того же расходятся молча: партия, которую статистика не берёт (незакрытая, гостевое
 *    место, нечитаемая запись), не имеет права появиться в клубе — и наоборот.
 * 2. **В строке только числа.** Она моноширинная затем, чтобы партии стояли колонкой вдоль
 *    списка; слово, попавшее в эту колонку, ломает ровно то, ради чего она заведена.
 *
 * Время и пояс фиксированы, как в `GuestsTest`: тест, читающий пояс машины, проверял бы
 * её настройку.
 */
class ClubRecordTest {

    // Task 19, Stage 3: words read from values-ru/strings.xml by key, never a second,
    // hand-typed copy (AppSourceTree.russianString) — the same shape StatsTextTest already
    // uses for StatsWords. plural() itself is untouched: only the literals it picks between
    // moved into resources.
    private val words = ClubWords(
        personOne = AppSourceTree.russianString("club_person_one"),
        personFew = AppSourceTree.russianString("club_person_few"),
        personMany = AppSourceTree.russianString("club_person_many"),
        gameOne = AppSourceTree.russianString("club_game_one"),
        gameFew = AppSourceTree.russianString("club_game_few"),
        gameMany = AppSourceTree.russianString("club_game_many"),
        noGames = AppSourceTree.russianString("club_delete_no_games"),
        playedOne = AppSourceTree.russianString("club_played_one"),
        playedFew = AppSourceTree.russianString("club_played_few"),
        playedMany = AppSourceTree.russianString("club_played_many"),
        statsWillGo = GenderedPhrase(
            AppSourceTree.russianString("club_stats_will_go_m"),
            AppSourceTree.russianString("club_stats_will_go_f"),
            AppSourceTree.russianString("club_stats_will_go_genderless"),
        ),
    )

    private val catalog = RoleCatalog.builtIn()
    private val zone = ZoneId.of("Europe/Moscow")
    private val now = at(day = 31, hour = 1)

    private fun at(day: Int, hour: Int, minute: Int = 0): Long =
        LocalDateTime.of(2026, 8, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

    /** Стол на троих: место 1 — мафия, места 2 и 3 — мирные. `null` на месте — гость. */
    private fun table(vararg playerIds: String?): Game {
        val roster = mapOf(BuiltInRoles.MAFIA to 1, BuiltInRoles.CIVILIAN to 2)
        val game = Game(catalog)
        game.start(
            TableConfig(roster),
            playerIds.mapIndexed { i, id -> Seat(SeatNo(i + 1), "Место ${i + 1}", id) },
            roster.keys.map(catalog::role),
        )
        game.assignRoles(
            mapOf(
                SeatNo(1) to BuiltInRoles.MAFIA,
                SeatNo(2) to BuiltInRoles.CIVILIAN,
                SeatNo(3) to BuiltInRoles.CIVILIAN,
            ),
        )
        return game
    }

    /** Мафия уводит место 3 — паритет, победа чёрных. */
    private fun wonByBlack(vararg playerIds: String?): Game = table(*playerIds).apply {
        commitNight(listOf(NightAction(SeatNo(1), BuiltInRoles.MAFIA, abilityIndex = 0, target = SeatNo(3))))
        finish()
    }

    /** Мафию сняли со стола — мафии не осталось, победа красных. */
    private fun wonByRed(vararg playerIds: String?): Game = table(*playerIds).apply {
        removePlayer(SeatNo(1), RemovalReason.HOST_DECISION)
        finish()
    }

    private suspend fun FakeArchive.put(id: String, game: Game, hour: Int, finished: Boolean = true) {
        val startedAt = at(day = 30, hour = hour)
        create(id, startedAt)
        save(id, game, finishedAt = if (finished) startedAt + 1 else null)
    }

    private fun viewModel(archive: FakeArchive, repository: FakePlayerRepository) =
        ClubViewModel(repository, archive, zone = zone, now = { now })

    /** Заводит клуб и отдаёт идентификаторы в том порядке, в каком названы имена. */
    private suspend fun club(repository: FakePlayerRepository, vararg names: String): List<String> {
        names.forEach { repository.add(name = it, shortName = it, accusative = it, gender = null) }
        return repository.observeAll().first().map { it.id }
    }

    // ── Слова к числам ───────────────────────────────────────────────────────────

    @Test
    fun `клуб считает людей по-русски`() {
        assertEquals("1 человек", clubCount(1, words))
        assertEquals("2 человека", clubCount(2, words))
        assertEquals("5 человек", clubCount(5, words))
        assertEquals("11 человек", clubCount(11, words), "одиннадцать — всегда «человек»")
        assertEquals("14 человек", clubCount(14, words))
        assertEquals("21 человек", clubCount(21, words))
    }

    @Test
    fun `строка счёта называет партии и долю побед`() {
        // Перед знаком процента — неразрывный пробел: тот же, что во всей статистике.
        assertEquals("18 партий · 61\u00A0%", clubRecord(games = 18, winRate = 0.61, words = words))
        assertEquals("22 партии · 45\u00A0%", clubRecord(games = 22, winRate = 0.45, words = words))
        assertEquals("1 партия · 100\u00A0%", clubRecord(games = 1, winRate = 1.0, words = words))
    }

    /**
     * У игрока без партий доли побед нет вовсе, и прочерк на её месте здесь не нужен:
     * в таблице статистики он держит колонку, а в строке клуба держать нечего. Ноль
     * процентов был бы обвинением в партиях, которых не было.
     */
    @Test
    fun `у игрока без партий процента нет`() {
        assertEquals("0 партий", clubRecord(games = 0, winRate = null, words = words))
    }

    /**
     * Колонка партий держится на том, что **каждая строка начинается с числа**. Отставку,
     * имя за столом и любое другое слово первая строка забирает себе; сюда они не попадают
     * ни при каких данных.
     */
    @Test
    fun `в строке счёта нет ничего, кроме чисел`() {
        val lines = listOf(
            clubRecord(games = 0, winRate = null, words = words),
            clubRecord(games = 1, winRate = 0.0, words = words),
            clubRecord(games = 31, winRate = 0.51, words = words),
        )

        for (line in lines) {
            assertTrue(Regex("^\\d").containsMatchIn(line), "«$line» не начинается с числа — колонка поедет")
            assertTrue(
                Regex("^\\d+ (партия|партии|партий)( · (\\d+\u00A0%|—))?$").matches(line),
                "«$line» несёт слово, которому в колонке чисел не место",
            )
        }
    }

    /** Моноширинная гарнитура — не украшение: без неё колонка чисел едет от строки к строке. */
    @Test
    fun `строка счёта набрана моноширинной гарнитурой`() {
        val source = File(sourceRoot, "club/ClubScreen.kt")
        assertTrue(source.isFile, "не найден ${source.path} — проверка смотрит в пустоту")
        assertTrue(
            // Не просто «PlexMono в файле»: имя приезжает импортом и переживает удаление
            // самого стиля. Проверяется присвоение — то место, которым строка и набирается.
            "fontFamily = PlexMono" in source.readText(),
            "вторая строка клуба перестала быть моноширинной — колонка партий поедет (макет §02)",
        )
    }

    // ── Числа приходят из архива, и те же самые, что у статистики ────────────────

    @Test
    fun `сыгранная партия попадает в строку игрока`() = runTest {
        val repository = FakePlayerRepository()
        val (mafia, civilian) = club(repository, "Глеб", "Аня")
        val archive = FakeArchive()
        archive.put("1", wonByBlack(mafia, civilian, null), hour = 20)
        archive.put("2", wonByRed(mafia, civilian, null), hour = 21)

        val vm = viewModel(archive, repository)
        vm.refresh()

        val records = vm.state.value.records
        assertEquals("2 партии · 50\u00A0%", clubRecord(records[mafia], words))
        assertEquals("2 партии · 50\u00A0%", clubRecord(records[civilian], words))
    }

    /**
     * Незакрытую партию не считает статистика — и клуб не имеет права посчитать: победителя
     * у неё нет, и записать её кому-то в победу или в поражение было бы выдумкой. У владельца
     * архива такие партии составляют большинство, так что это основной путь, а не край.
     */
    @Test
    fun `незакрытая партия в счёт не идёт`() = runTest {
        val repository = FakePlayerRepository()
        val (mafia, civilian) = club(repository, "Глеб", "Аня")
        val archive = FakeArchive()
        archive.put("брошенная", table(mafia, civilian, null), hour = 20, finished = false)

        val vm = viewModel(archive, repository)
        vm.refresh()

        assertEquals("0 партий", clubRecord(vm.state.value.records[mafia], words))
    }

    /** Нечитаемая запись не роняет клуб и не считается: читать в ней нечего. */
    @Test
    fun `нечитаемая запись счёт не ломает`() = runTest {
        val repository = FakePlayerRepository()
        val (mafia, civilian) = club(repository, "Глеб", "Аня")
        val archive = FakeArchive()
        archive.put("целая", wonByBlack(mafia, civilian, null), hour = 20)
        archive.put("новая сборка", wonByBlack(mafia, civilian, null), hour = 21)
        archive.recordedByNewerBuild("новая сборка")

        val vm = viewModel(archive, repository)
        vm.refresh()

        assertEquals("1 партия · 100\u00A0%", clubRecord(vm.state.value.records[mafia], words))
    }

    /**
     * Гость в счёт не идёт по построению: у его места нет клубного идентификатора, и приписать
     * партию некому. Проверяется здесь потому, что клуб — единственный экран, где гость
     * и клубный игрок стоят в одном списке.
     */
    @Test
    fun `гостевое место ничьего счёта не двигает`() = runTest {
        val repository = FakePlayerRepository()
        val (mafia, civilian) = club(repository, "Глеб", "Аня")
        val archive = FakeArchive()
        archive.put("с гостем", wonByBlack(mafia, null, civilian), hour = 20)

        val vm = viewModel(archive, repository)
        vm.refresh()

        assertEquals(2, vm.state.value.records.size, "в своде ровно клуб, и гостя в нём нет")
    }

    /** До первого чтения строки счёта нет вовсе: молчание честнее выдуманного нуля. */
    @Test
    fun `непрочитанный клуб счёта не показывает`() {
        assertNull(clubRecord(ClubUiState().records["кто угодно"], words))
    }

    private val sourceRoot: File = AppSourceTree.root(SOURCE_PATH)

    private companion object {
        const val SOURCE_PATH = "app/src/main/kotlin/me/strlnkv/mafia/app"
    }
}
