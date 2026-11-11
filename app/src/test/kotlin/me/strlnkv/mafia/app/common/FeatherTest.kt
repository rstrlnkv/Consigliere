package me.strlnkv.mafia.app.common

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree

/**
 * **Растушёвка края — одна на край.**
 *
 * Обрыв без растушёвки читается как конец списка, и это лечится градиентом в фон:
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
 * число в KDoc, ссылаясь на одно и то же правило ([[the-game-screens-on-any-phone#An edge that hides more is feathered]]).
 *
 * Теперь правило держится **кодом, а не разрешением**: градиент объявлен один раз
 * в `common/Feather.kt`, и второму экрану, которому обрыв нужно пометить, копировать
 * нечего — он зовёт ту же функцию. Список ниже перечисляет зовущих: каждое имя в нём —
 * решение о том, что этот край и вправду обрывает содержимое.
 */
class FeatherTest {

    /**
     * Кому позволено гасить фон **вниз** — с причиной, а не с разрешением.
     *
     * Горизонтальных растушёвок в приложении несколько (лента фаз, боковая прокрутка,
     * бегущее имя), и они на разных экранах: спорить им не о чем. Вертикальная одна,
     * и это не совпадение — снизу у сетки ровно один край.
     */
    private val declared = "app/src/main/kotlin/me/strlnkv/mafia/app/common/Feather.kt"

    /** Кто зовёт `BottomFeather` — с причиной, а не с разрешением. */
    private val callers = mapOf(
        "common/SeatGrid.kt" to "нижний край сетки мест: последний ряд срезан рамкой",
        "common/FoulSheet.kt" to "список причин фола: на 411 × 891 он кончается на подписи «удаление сразу»",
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
    fun `вертикальный градиент объявлен ровно в одном файле`() {
        val guilty = sources
            .filter { "Brush.verticalGradient" in code(it) }
            .map { it.path.substringAfter("me/strlnkv/mafia/app/") }
        assertEquals(
            listOf("common/Feather.kt"),
            guilty,
            "фон гаснет вниз ещё где-то: $guilty. Растушёвка отвечает на «там есть ещё?», " +
                "и второй ответ на тот же вопрос гасит фон вдвое быстрее — это съеденный ряд, " +
                "а не подсказка. Экрану, которому нужен этот ответ, копировать нечего: " +
                "`BottomFeather` зовут, а не пишут заново.",
        )
    }

    @Test
    fun `зовущих растушёвку столько, сколько названо`() {
        val calling = sources
            .filter { "BottomFeather(" in code(it) }
            .map { it.path.substringAfter("me/strlnkv/mafia/app/") }
            .filterNot { it == "common/Feather.kt" }
            .sorted()

        assertEquals(
            callers.keys.sorted(),
            calling,
            "растушёвку низа зовёт кто-то неназванный: $calling. Каждый такой край — решение " +
                "о том, что содержимое там и вправду обрывается. Названные: $callers",
        )
    }

    @Test
    fun `растушёвка низа рисуется одним местом`() {
        val text = code(AppSourceTree.file(declared))
        assertEquals(
            1,
            Regex("Brush\\.verticalGradient").findAll(text).count(),
            "вертикальных градиентов снова несколько. До правки их было два — " +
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

    /**
     * Полоска гаснет в фон **своей** поверхности. Лист фолов лежит на `raised`, экран —
     * на `ground`, и один цвет на оба означал бы на листе тёмную ленту поверх пустого
     * места вместо растворённой последней строки (замер: фон 22, хвост полоски 14).
     */
    @Test
    fun `растушёвка красится фоном своей поверхности`() {
        val feather = code(AppSourceTree.file(declared))
        assertTrue(
            "color: Color = LocalMafiaColors.current.ground" in feather,
            "растушёвка снова гасит в один цвет на всех поверхностях",
        )

        val sheet = code(AppSourceTree.file("app/src/main/kotlin/me/strlnkv/mafia/app/common/FoulSheet.kt"))
        assertTrue("BottomFeather(colors.raised)" in sheet, "на поднятом листе полоска гаснет в фон экрана")
    }
}
