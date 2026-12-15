package me.strlnkv.mafia.app.club

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import me.strlnkv.mafia.data.ClubPlayer

/**
 * Поиск по клубу: когда он появляется и что находит.
 *
 * Порог — не вкус: строка поиска отнимает у списка 56 dp, и на четырнадцати именах
 * это плата за случай, которого нет.
 */
class ClubSearchTest {

    private val club = listOf(
        ClubPlayer(id = "1", name = "Александра", shortName = "Саша", surname = "Петрова", active = true),
        ClubPlayer(id = "2", name = "Кирилл", shortName = "Кир", surname = "Дёмин", active = true),
        ClubPlayer(id = "3", name = "Настя", shortName = "Настя", surname = "Ким", active = true),
    )

    @Test
    fun `a player id cannot collide with the guest section`() {
        val ids = listOf("guests", "guest-A", "in-club")
        val keys = ids.map(::clubRowKey) + ids
        assertEquals(keys.size, keys.distinct().size)
    }

    @Test
    fun `поле появляется с двадцати человек`() {
        assertFalse(clubSearchShown(14), "поле поиска пришло на четырнадцати именах")
        assertFalse(clubSearchShown(19))
        assertTrue(clubSearchShown(20), "на двадцати поле обязано быть")
        assertTrue(clubSearchShown(60))
    }

    /** Пустой запрос — весь список. Пустота на пустом запросе читается как поломка клуба. */
    @Test
    fun `пустой запрос показывает всех`() {
        assertEquals(club, clubSearch(club, ""))
        assertEquals(club, clubSearch(club, "   "))
    }

    /** Ведущий помнит человека то полным именем, то коротким, то фамилией. */
    @Test
    fun `находит по любому из имён`() {
        assertEquals(listOf(club[0]), clubSearch(club, "александр"))
        assertEquals(listOf(club[0]), clubSearch(club, "саш"))
        assertEquals(listOf(club[0]), clubSearch(club, "петров"))
    }

    @Test
    fun `регистр и пробелы по краям не важны`() {
        assertEquals(listOf(club[1]), clubSearch(club, "  КИР  "))
    }

    @Test
    fun `не нашлось — пустой список, а не весь клуб`() {
        assertEquals(emptyList(), clubSearch(club, "Глеб"))
    }
}
