package me.strlnkv.mafia.app.setup

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree

/**
 * Правило тёзок: фамилия разводит сама, а кого она не разводит — того разводит ведущий.
 */
class TwinsTest {

    // Task 19, Stage 3: read from values-ru/strings.xml by key, the same shape ClubRecordTest
    // already draws — never a second, hand-typed copy of the templates.
    private val quotedName = AppSourceTree.russianString("setup_twins_name_quoted")
    private val noteTemplate = AppSourceTree.russianString("setup_twins_note")

    private fun seat(short: String, surname: String = "", nickname: String = "") =
        SeatSlot(name = short, playerId = "id-$short-$surname", shortName = short, nickname = nickname, surname = surname)

    private fun twinsNote(slots: List<SeatSlot>): String? = twinsNote(slots, quotedName, noteTemplate)

    @Test
    fun `разные имена не трогают`() {
        val table = listOf(seat("Глеб", "Ветров"), seat("Оля", "Наумова"))

        assertEquals(listOf("Глеб", "Оля"), tableNames(table))
        assertEquals(emptyList(), unresolvedTwins(table))
    }

    /** Первая буква фамилии — обычный случай, и дальше неё правило не идёт. */
    @Test
    fun `тёзок разводит первая буква фамилии`() {
        val table = listOf(seat("Никита", "Кожин"), seat("Оля", "Наумова"), seat("Никита", "Вечеслов"))

        assertEquals(listOf("Никита К.", "Оля", "Никита В."), tableNames(table))
        assertEquals(emptyList(), unresolvedTwins(table))
    }

    /**
     * Фамилии на одну букву — берётся ровно столько, сколько нужно, а не вся фамилия:
     * имя произносят вслух, и лишняя буква в нём — лишний слог.
     */
    @Test
    fun `совпало начало фамилии — берётся следующая буква`() {
        val table = listOf(seat("Никита", "Кожин"), seat("Никита", "Круглов"))

        assertEquals(listOf("Никита Ко.", "Никита Кр."), tableNames(table))
    }

    /** Регистр к делу не относится: «кожин» и «Кожин» — одна фамилия. */
    @Test
    fun `регистр фамилии ничего не решает`() {
        val table = listOf(seat("Никита", "кожин"), seat("Никита", "Круглов"))

        assertEquals(listOf("Никита ко.", "Никита Кр."), tableNames(table))
    }

    /** Троих разводит тем же правилом, и каждого — своим кратчайшим началом. */
    @Test
    fun `троих тёзок разводит тоже фамилия`() {
        val table = listOf(seat("Никита", "Кожин"), seat("Никита", "Вечеслов"), seat("Никита", "Круглов"))

        assertEquals(listOf("Никита Ко.", "Никита В.", "Никита Кр."), tableNames(table))
        assertEquals(emptyList(), unresolvedTwins(table))
    }

    /** У гостя фамилии нет, у клубного есть — одной буквы хватает, чтобы развести обоих. */
    @Test
    fun `гостя и клубного тёзку разводит фамилия клубного`() {
        val table = listOf(seat("Никита"), seat("Никита", "Кожин"))

        assertEquals(listOf("Никита", "Никита К."), tableNames(table))
        assertEquals(emptyList(), unresolvedTwins(table))
    }

    /**
     * **Полные тёзки — вопрос к ведущему.** Двое гостей с одним именем, двое с одинаковой
     * фамилией: выдумать различие приложение не вправе, промолчать не может.
     */
    @Test
    fun `полных тёзок правило не разводит и говорит об этом`() {
        val guests = listOf(seat("Никита"), seat("Никита"))
        assertEquals(listOf("Никита", "Никита"), tableNames(guests))
        assertEquals(listOf(0, 1), unresolvedTwins(guests))

        val namesakes = listOf(seat("Никита", "Кожин"), seat("Никита", "Кожин"))
        assertEquals(listOf(0, 1), unresolvedTwins(namesakes))
    }

    /** Прозвище снимает вопрос — оно и есть ответ ведущего. */
    @Test
    fun `прозвище разводит там, где фамилия не смогла`() {
        val table = listOf(seat("Никита", nickname = "Шум"), seat("Никита"))

        assertEquals(listOf("Шум", "Никита"), tableNames(table))
        assertEquals(emptyList(), unresolvedTwins(table))
    }

    /** Два одинаковых прозвища — та же беда, что два одинаковых имени. */
    @Test
    fun `одинаковые прозвища тоже считаются тёзками`() {
        val table = listOf(seat("Глеб", "Ветров", nickname = "Шум"), seat("Оля", "Наумова", nickname = "Шум"))

        assertEquals(listOf(0, 1), unresolvedTwins(table))
    }

    /** К прозвищу фамилия не дописывается: слово придумал ведущий, и правило его не правит. */
    @Test
    fun `прозвищу фамилию не дописывают`() {
        val table = listOf(seat("Глеб", "Ветров", nickname = "Шум"), seat("Оля", "Наумова", nickname = "Шум"))

        assertEquals(listOf("Шум", "Шум"), tableNames(table))
    }

    /** Пустые места правилу не мешают: их за столом ещё нет. */
    @Test
    fun `пустые места правилу не мешают`() {
        val table = listOf(SeatSlot(), seat("Никита", "Кожин"), SeatSlot(), seat("Никита", "Вечеслов"))

        assertEquals(listOf("", "Никита К.", "", "Никита В."), tableNames(table))
        assertTrue(unresolvedTwins(table).isEmpty())
    }

    /** Заметка называет имя, а не место: место ведущий найдёт по имени, а их всё равно двое. */
    @Test
    fun `заметка называет имена, которые совпали`() {
        val table = listOf(seat("Никита"), seat("Никита"), seat("Оля", "Наумова"))

        assertEquals("За столом одинаково зовут: «Никита». Дай прозвище", twinsNote(table))
    }

    /** Пар несколько — имена перечислены, а просьба одна на всё сообщение. */
    @Test
    fun `две пары тёзок перечислены в одной строке`() {
        val table = listOf(seat("Никита"), seat("Никита"), seat("Оля"), seat("Оля"))

        assertEquals("За столом одинаково зовут: «Никита», «Оля». Дай прозвище", twinsNote(table))
    }

    /** Разведённому столу заметка не нужна вовсе. */
    @Test
    fun `на разведённом столе заметки нет`() {
        assertEquals(null, twinsNote(listOf(seat("Никита", "Кожин"), seat("Никита", "Вечеслов"))))
    }
}
