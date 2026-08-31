package me.strlnkv.mafia.app.common

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree

/**
 * **Растушёвка края — одна на край.**
 *
 * Обрыв без растушёвки читается как конец списка, и §7а лечит это градиентом в фон:
 * у правого края ленты фаз, у правого края боковой прокрутки, у нижнего края сетки мест.
 * Полоска отвечает на единственный вопрос — «там дальше есть ещё?» — и отвечает тем, что
 * фон гаснет не сразу.
 *
 * Второй градиент в том же месте отвечает на тот же вопрос **дважды**, и ответ портится:
 * два раза «в фон» — это фон, наступивший вдвое раньше, то есть съеденный ряд вместо
 * подсказки. Увидеть это на кадре нельзя: разница между одним градиентом и двумя — это
 * разница в скорости гашения, а не в форме.
 *
 * Ровно это и стояло в сетке мест. Две ветки клали растушёвку низа порознь: обычная сетка
 * — сорок dp по признаку `plan.scrolls`, общий хвост — двенадцать по признаку
 * `plan.height > maxHeight`. Признаки не исключают друг друга; на зажатой раскладке
 * выполнялись оба. Хуже того, две копии **спорили о числе** — и каждая объясняла своё
 * число в KDoc, ссылаясь на одно и то же §7а.
 *
 * Поэтому проверяется исходный текст: вертикальный градиент в приложении — один,
 * и живёт он там, где ему положено.
 */
class FeatherTest {

    /**
     * Кому позволено гасить фон **вниз** — с причиной, а не с разрешением.
     *
     * Горизонтальных растушёвок в приложении несколько (лента фаз, боковая прокрутка,
     * бегущее имя), и они на разных экранах: спорить им не о чем. Вертикальная одна,
     * и это не совпадение — снизу у сетки ровно один край.
     */
    private val allowed = mapOf(
        "common/SeatGrid.kt" to "нижний край сетки мест: единственная растушёвка вниз во всём приложении",
    )

    private val sources = AppSourceTree.files()

    @Test
    fun `the test is actually looking at the sources`() {
        assertTrue(sources.size >= 20, "файлов нашлось всего ${sources.size} — проверка смотрит в пустоту")
        assertTrue(
            sources.any { "verticalGradient" in it.readText() },
            "вертикального градиента не нашлось ни одного — так не бывает, растушёвка низа есть",
        )
    }

    @Test
    fun `фон гаснет вниз только у сетки мест`() {
        val guilty = sources
            .filter { "Brush.verticalGradient" in code(it) }
            .map { it.toRelativeString(AppSourceTree.root()) }
            .filterNot { it in allowed }
        assertEquals(
            emptyList(),
            guilty,
            "фон гаснет вниз ещё где-то: $guilty. Растушёвка отвечает на «там есть ещё?», " +
                "и второй ответ на тот же вопрос гасит фон вдвое быстрее — это съеденный ряд, " +
                "а не подсказка. Разрешено: ${allowed.keys}",
        )
    }

    @Test
    fun `у сетки мест растушёвка низа рисуется одним местом`() {
        val text = code(AppSourceTree.file("$SEAT_GRID"))
        assertEquals(
            1,
            Regex("Brush\\.verticalGradient").findAll(text).count(),
            "в сетке мест снова несколько вертикальных градиентов. До правки их было два — " +
                "40 dp по признаку `scrolls` и 12 dp по признаку `height > maxHeight`; " +
                "признаки не исключают друг друга, и на зажатой раскладке рисовались оба.",
        )
        assertEquals(
            1,
            Regex("fun BoxScope\\.BottomFeather").findAll(text).count(),
            "растушёвок низа снова несколько штук — они разойдутся в числе, как разошлись раньше",
        )
    }

    /** Комментарии выброшены: объяснение растушёвки — не растушёвка. */
    private fun code(file: java.io.File): String = file.readText()
        .replace(Regex("""/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL), " ")
        .lines()
        .joinToString("\n") { it.substringBefore("//") }

    private companion object {
        const val SEAT_GRID = "app/src/main/kotlin/me/strlnkv/mafia/app/common/SeatGrid.kt"
    }
}
