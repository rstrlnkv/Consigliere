package me.strlnkv.mafia.app.archive

import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.FakeArchive
import me.strlnkv.mafia.app.club.FakePlayerRepository
import me.strlnkv.mafia.app.common.GenderedPhrase
import me.strlnkv.mafia.app.common.testFactionWords
import me.strlnkv.mafia.app.night.testNightWords
import me.strlnkv.mafia.app.over.SeatFateWords
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.Game
import me.strlnkv.mafia.engine.NightAction
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.RoleId
import me.strlnkv.mafia.engine.Seat
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.TableConfig

/**
 * Удаление партии — **единственное необратимое действие приложения**, и держат его три вещи
 * сразу: режим правки, вопрос перед действием и запрет на нечитаемой записи.
 *
 * Проверяется здесь то, что ломается молча:
 *
 * 1. **Право продолжать переезжает.** «Продолжить» помечает одну строку на весь архив;
 *    удалив её, ведущий обязан получить это право у следующей незакрытой, а не остаться
 *    без него на вечер.
 * 2. **Нечитаемую запись удалить нельзя.** Данные целы, испорчено чтение, и лечится оно
 *    обновлением. Запрет живёт и в модели, и в разметке: экран прячет кнопку, модель
 *    отказывается — иначе запрет держался бы только на том, что разметку не переписали.
 * 3. **Вопрос называет незакрытую партию незакрытой.** «Удалить партию?» на ней сказало бы
 *    правду и умолчало о последствии.
 */
class ArchiveDeleteTest {

    private val catalog = RoleCatalog.builtIn()

    // Task 19, Stage 4, part A: words read from values-ru/strings.xml's <plurals> by key
    // and category, never a second, hand-typed copy (ArchiveTestWords.testArchiveWords).
    private val words = testArchiveWords()

    private val fateWords = SeatFateWords(
        alive = GenderedPhrase(
            AppSourceTree.russianString("over_alive_m"),
            AppSourceTree.russianString("over_alive_f"),
            AppSourceTree.russianString("over_alive_genderless"),
        ),
        gone = GenderedPhrase(
            AppSourceTree.russianString("over_gone_m"),
            AppSourceTree.russianString("over_gone_f"),
            AppSourceTree.russianString("over_gone_genderless"),
        ),
        hostRemoved = GenderedPhrase(
            AppSourceTree.russianString("over_host_removed_m"),
            AppSourceTree.russianString("over_host_removed_f"),
            AppSourceTree.russianString("over_host_removed_genderless"),
        ),
        leftTable = GenderedPhrase(
            AppSourceTree.russianString("over_left_table_m"),
            AppSourceTree.russianString("over_left_table_f"),
            AppSourceTree.russianString("over_left_table_genderless"),
        ),
        killedAtTemplate = GenderedPhrase(
            AppSourceTree.russianString("over_killed_at_m"),
            AppSourceTree.russianString("over_killed_at_f"),
            AppSourceTree.russianString("over_killed_at_genderless"),
        ),
        votedOutAtTemplate = GenderedPhrase(
            AppSourceTree.russianString("over_voted_out_at_m"),
            AppSourceTree.russianString("over_voted_out_at_f"),
            AppSourceTree.russianString("over_voted_out_at_genderless"),
        ),
    )

    // Task 19, Stage 3, part A: words read from values-ru/strings.xml by key, the same shape
    // testRoleWords already draws.
    private val nightWords = testNightWords()
    private val factionWords = testFactionWords()

    private val zone = ZoneId.of("Europe/Moscow")
    private val now = at(day = 31, hour = 1)

    private fun at(day: Int, hour: Int): Long =
        LocalDateTime.of(2026, 8, day, hour, 0).atZone(zone).toInstant().toEpochMilli()

    private fun viewModel(archive: FakeArchive) = ArchiveViewModel(
        archive,
        FakePlayerRepository(),
        zone = zone,
        now = { now },
        words = words,
        fateWords = fateWords,
        nightWords = nightWords,
        factionWords = factionWords,
    )

    private fun game(roles: List<RoleId>): Game {
        val roster = roles.groupingBy { it }.eachCount()
        val game = Game(catalog)
        game.start(
            TableConfig(roster),
            roles.mapIndexed { i, _ -> Seat(SeatNo(i + 1), "Игрок ${i + 1}") },
            roster.keys.map(catalog::role),
        )
        game.assignRoles(roles.mapIndexed { i, role -> SeatNo(i + 1) to role }.toMap())
        return game
    }

    /** Мафия и трое мирных: партия брошена на втором дне. */
    private fun abandoned(): Game {
        val game = game(listOf(BuiltInRoles.MAFIA) + List(3) { BuiltInRoles.CIVILIAN })
        game.commitNight(listOf(NightAction(SeatNo(1), BuiltInRoles.MAFIA, 0, SeatNo(4))))
        game.endDay()
        return game
    }

    private suspend fun FakeArchive.put(id: String, startedAt: Long, finishedAt: Long? = null) {
        create(id, startedAt)
        save(id, abandoned(), finishedAt)
    }

    private fun ArchiveUiState.entry(id: String) =
        evenings.flatMap { it.games }.single { it.id == id }

    // ── Модель ───────────────────────────────────────────────────────────────────

    @Test
    fun `удалённая партия уходит и из архива, и из списка`() = runTest {
        val archive = FakeArchive()
        archive.put("a", at(30, 20), finishedAt = at(30, 21))
        archive.put("b", at(30, 22), finishedAt = at(30, 23))
        val vm = viewModel(archive)
        vm.refresh()

        vm.delete(vm.state.value.entry("a"))

        assertEquals(listOf("b"), vm.state.value.evenings.flatMap { it.games }.map { it.id })
        assertEquals(1, vm.state.value.total, "счётчик наверху считает то же, что видно в списке")
        assertNull(archive.load("a"), "запись обязана исчезнуть из самого архива, а не только с экрана")
    }

    /**
     * **Право продолжать переезжает к следующей незакрытой.** Считается оно про список
     * целиком, а не про строку, и без перечитывания осталось бы у партии, которой больше нет.
     */
    @Test
    fun `удалив незакрытую, ведущий получает право продолжить следующую`() = runTest {
        val archive = FakeArchive()
        archive.put("старая", at(30, 20))
        archive.put("свежая", at(30, 22))
        val vm = viewModel(archive)
        vm.refresh()
        assertEquals("свежая", vm.state.value.evenings.flatMap { it.games }.single { it.resumable }.id)

        vm.delete(vm.state.value.entry("свежая"))

        assertEquals(
            "старая",
            vm.state.value.evenings.flatMap { it.games }.single { it.resumable }.id,
            "право продолжать осталось у партии, которой больше нет",
        )
    }

    @Test
    fun `нечитаемую запись модель удалить отказывается`() = runTest {
        val archive = FakeArchive()
        archive.put("сломанная", at(30, 20), finishedAt = at(30, 21))
        archive.recordedByNewerBuild("сломанная")
        val vm = viewModel(archive)
        vm.refresh()

        val entry = vm.state.value.entry("сломанная")
        assertFalse(entry.deletable, "данные целы, испорчено только чтение — уничтожать нечего")

        vm.delete(entry)

        assertEquals(1, vm.state.value.total, "нечитаемая строка обязана остаться на месте")
        assertTrue(archive.stillThere("сломанная"), "запись обязана остаться в самом архиве")
    }

    // ── Слова вопроса ────────────────────────────────────────────────────────────

    @Test
    fun `вопрос про незакрытую партию называет её незакрытой`() = runTest {
        val archive = FakeArchive()
        archive.put("доигранная", at(30, 20), finishedAt = at(30, 21))
        archive.put("брошенная", at(30, 22))
        val vm = viewModel(archive)
        vm.refresh()

        val open = vm.state.value.entry("брошенная")
        val done = vm.state.value.entry("доигранная")

        assertEquals(words.deleteTitleUnfinished, deleteTitle(open, words))
        assertEquals(words.deleteTitle, deleteTitle(done, words))

        val body = deleteBody(open, zone, words, factionWords)
        assertTrue(
            words.deleteUnfinishedNote in body,
            "вопрос обязан назвать последствие, а не только действие: $body",
        )
        assertTrue(
            words.deleteUnfinishedNote !in deleteBody(done, zone, words, factionWords),
            "доигранной партии продолжать нечего — про «Продолжить» ей говорить незачем",
        )
    }

    /** Первой строкой стоит та же партия теми же словами, что в списке: её и позвали. */
    @Test
    fun `вопрос узнаётся по той же строке, что и в списке`() = runTest {
        val archive = FakeArchive()
        archive.put("а", at(30, 20), finishedAt = at(30, 21))
        val vm = viewModel(archive)
        vm.refresh()
        val entry = vm.state.value.entry("а")

        assertEquals(
            "${gameLine(entry, zone, words, factionWords)} · ${outcomeLine(entry.outcome, words)}",
            deleteBody(entry, zone, words, factionWords).first(),
        )
        assertEquals(
            words.deleteFinalNote,
            deleteBody(entry, zone, words, factionWords).last(),
            "цена действия названа целиком: партия уходит и из статистики, и навсегда",
        )
    }

    // ── Устройство экрана ────────────────────────────────────────────────────────

    private val source: String by lazy {
        AppSourceTree.file(PATH).readText()
    }

    @Test
    fun `the test is actually looking at the screen`() {
        assertTrue("fun ArchiveScreen(" in source, "не нашёлся экран архива — проверка смотрит в пустоту")
    }

    /**
     * **Удаление стоит за режимом, а не в каждой строке**, и у нечитаемой его нет вовсе.
     * Оба условия — про устройство, а не про результат: снимок экрана врёт про оба
     * одинаково, потому что оба видны только в состоянии, которое надо ещё выставить.
     */
    @Test
    fun `удаление живёт в режиме правки и обходит нечитаемую строку`() {
        assertTrue("ListModeButton(" in source, "у архива пропал режим правки, и «Удалить» вышло в каждую строку")
        assertTrue(
            "editing && entry.deletable" in source,
            "кнопка удаления перестала спрашивать и про режим, и про читаемость записи",
        )
        assertTrue(
            "!editing && entry.resumable" in source,
            "«Продолжить» перестало уступать место «Удалить» — в строке 56 dp встали две двери",
        )
        assertTrue("AlertDialog(" in source, "разрушающее действие осталось без вопроса")
    }

    private companion object {
        const val PATH = "app/src/main/kotlin/me/strlnkv/mafia/app/archive/ArchiveScreen.kt"
    }
}

/**
 * Есть ли запись в архиве вовсе. Спрашивается списком, а не `load`: у нечитаемой записи
 * `load` падает по построению, а сама строка при этом жива — именно это и надо увидеть.
 */
private suspend fun FakeArchive.stillThere(id: String): Boolean =
    observeAll().first().any { it.id == id }
