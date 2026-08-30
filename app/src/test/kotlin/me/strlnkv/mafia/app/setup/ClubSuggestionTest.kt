package me.strlnkv.mafia.app.setup

import me.strlnkv.mafia.data.ClubPlayer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Поведение подсказки из клуба — без экрана: то, что она предлагает, зависит только
 * от клуба, уже занятых людей и набранного в поле.
 */
class ClubSuggestionTest {

    private val dasha = ClubPlayer(id = "p1", name = "Даша", active = true)
    private val dima = ClubPlayer(id = "p2", name = "Дима", active = true)
    private val sasha = ClubPlayer(id = "p3", name = "Александра", shortName = "Саша", active = true)
    private val alena = ClubPlayer(id = "p4", name = "Алёна", active = true)
    private val gleb = ClubPlayer(id = "p5", name = "Глеб", active = true)
    private val club = listOf(dasha, dima, sasha, alena, gleb)

    private fun hints(query: String, seated: Set<String> = emptySet()) =
        ClubSuggestion.of(club, seated, query).map { it.name }

    /**
     * Кнопки в строке больше нет, и пустое поле — единственная оставшаяся дверь в клуб
     * для ведущего, который его наизусть не помнит. «Ничего не набрано» значит «ещё
     * не начали», а не «ничего не подошло».
     */
    @Test
    fun `пустое поле показывает клуб, а не молчит`() {
        assertEquals(listOf("Даша", "Дима", "Александра", "Алёна"), hints(""))
    }

    @Test
    fun `подсказка не длиннее предела`() {
        assertTrue(club.size > ClubSuggestion.LIMIT, "клуб в тесте короче предела — тест ничего не меряет")
        assertEquals(ClubSuggestion.LIMIT, hints("").size)
    }

    @Test
    fun `подсказка идёт по началу имени`() {
        assertEquals(listOf("Даша", "Дима"), hints("Д"))
        assertEquals(listOf("Даша"), hints("Даш"))
    }

    /** Ведущий печатает то, как зовёт человека за столом, а не паспортное. */
    @Test
    fun `имя за столом ищется наравне с полным`() {
        assertEquals(listOf("Александра"), hints("Саш"))
        assertEquals(listOf("Александра"), hints("Алекс"))
    }

    @Test
    fun `регистр не имеет значения`() {
        assertEquals(listOf("Даша"), hints("даш"))
        assertEquals(listOf("Даша"), hints("ДАШ"))
    }

    /** `ё` живёт на телефоне долгим нажатием, и «Алена» — это та же Алёна. */
    @Test
    fun `ё и е — одна буква`() {
        assertEquals(listOf("Алёна"), hints("Ален"))
        assertEquals(listOf("Алёна"), hints("Алён"))
    }

    /**
     * Начало имени, а не любое вхождение: иначе «сан» доставал бы «Александру», и подсказка
     * начала бы отвечать на то, чего ведущий не спрашивал.
     */
    @Test
    fun `середина имени подсказку не поднимает`() {
        assertEquals(emptyList(), hints("сан"), "«сан» не должен доставать «Александру»")
        assertEquals(emptyList(), hints("ша"), "и конец имени тоже не начало")
        assertEquals(emptyList(), hints("леб"))
    }

    @Test
    fun `пробелы по краям набранного не считаются`() {
        assertEquals(listOf("Даша"), hints("  Даш "))
    }

    /** Кто уже за столом, того подсказка не предлагает: второе место он всё равно не займёт. */
    @Test
    fun `уже сидящих клуб не предлагает`() {
        assertEquals(listOf("Дима"), hints("Д", seated = setOf(dasha.id)))
        assertEquals(listOf("Александра", "Алёна", "Глеб"), hints("", seated = setOf(dasha.id, dima.id)))
    }

    /**
     * **Главное про точное совпадение.** Набранная руками «Даша» — гость: строка совпала,
     * а человек не связан. Погасить тут подсказку значило бы отобрать единственный способ
     * сказать «это наша Даша, из клуба», и партия тихо выпала бы из её статистики.
     */
    @Test
    fun `точное совпадение подсказку не гасит`() {
        assertEquals(listOf("Даша"), hints("Даша"))
        assertEquals(listOf("Александра"), hints("Саша"), "и по имени за столом тоже")
    }

    /** Гость — имя, которого в клубе нет. Подсказке на него ответить нечем, и она молчит. */
    @Test
    fun `гостю подсказка не мешает`() {
        assertEquals(emptyList(), hints("Пётр"))
    }

    @Test
    fun `пустой клуб не подсказывает ничего`() {
        assertEquals(emptyList(), ClubSuggestion.of(emptyList(), emptySet(), ""))
        assertEquals(emptyList(), ClubSuggestion.of(emptyList(), emptySet(), "Даша"))
    }

    /** Порядок клуба — порядок клуба: подсказка его не пересортировывает. */
    @Test
    fun `порядок клуба сохраняется`() {
        assertEquals(club.take(ClubSuggestion.LIMIT).map { it.name }, hints(""))
    }
}
