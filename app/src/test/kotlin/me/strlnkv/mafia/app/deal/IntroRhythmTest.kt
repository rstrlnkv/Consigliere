package me.strlnkv.mafia.app.deal

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.common.FakeTextLayout

/**
 * **Сетка стоит на одном месте все шаги ночи знакомства.**
 *
 * Это то же требование, ради которого на мастере ночи закреплён весь ритм, и то же, ради
 * которого на этом самом экране всегда занято место под строку отказа: «иначе появившаяся
 * строка сдвигает сетку под пальцем ведущего». К реплике его не применили — она рисовалась
 * обычным `Text`, и на 360 dp «Просыпается Мафия» вставало в два ряда, а «Просыпается Дон» —
 * в один: верх сетки прыгал между шагами на 38 dp.
 */
class IntroRhythmTest {

    /** Состав ночи знакомства: одна короткая реплика, одна длинная. Замороженный список. */
    private val roles = listOf("Мафия", "Дон", "Шериф", "Доктор")

    /** Ширина реплики на нарисованных 360 dp: поля экрана 24 с каждой стороны. */
    private val drawn = FakeTextLayout(width = 312.dp)

    private fun slotOn(role: String, layout: FakeTextLayout = drawn) =
        IntroRhythm.cueSlot(role, roles - role, layout::height)

    /**
     * Шаги ночи различаются именно тем, чего боятся: короткая реплика против длинной.
     * Без этого утверждения тест ниже проверял бы, что два одинаковых числа равны.
     */
    @Test
    fun `реплики шагов правда разной высоты`() {
        assertEquals(1, drawn.rows(IntroRhythm.cue("Дон")), "«Просыпается Дон» обязано вставать в один ряд")
        assertEquals(2, drawn.rows(IntroRhythm.cue("Мафия")), "«Просыпается Мафия» обязано вставать в два ряда")
    }

    @Test
    fun `слот одной высоты на самом коротком и на самом длинном имени состава`() {
        val shortest = slotOn("Дон")
        val longest = slotOn("Мафия")

        assertEquals(longest, shortest, "слот реплики поехал между шагами — сетка под ним уедет тоже")
        assertEquals(
            drawn.height(IntroRhythm.cue("Мафия")),
            shortest,
            "слот обязан держать самую высокую реплику ночи, а не ту, что стоит сейчас",
        )
    }

    /**
     * Слот держит **и** текущий шаг: правило «максимум по всему, что тут встанет» ловит
     * и обратную ошибку — посчитать остальные шаги и забыть открытый.
     */
    @Test
    fun `слот держит и текущий шаг, а не только остальные`() {
        assertEquals(
            drawn.height(IntroRhythm.cue("Мафия")),
            IntroRhythm.cueSlot("Мафия", listOf("Дон"), drawn::height),
        )
    }

    /**
     * **Высота считается по замеру, а не по константе.** Проверяется мутацией: любое число,
     * вписанное вместо замера, обязано уронить этот тест — оно не может равняться сразу
     * и высоте на нарисованном экране, и высоте на экране с крупным системным шрифтом.
     *
     * Четыре раза за сессию невычисленная константа оказывалась неверной: «до 130 % всё
     * целое», диагональ 1.5 dp, кольцо 2.7, пол 560. Здесь константы нет ни полом, ни
     * потолком, и это утверждение проверяется, а не декларируется.
     */
    @Test
    fun `высота идёт за замером, а не за числом`() {
        val short = FakeTextLayout(width = 312.dp, rowHeight = 40.dp)
        val tall = FakeTextLayout(width = 312.dp, rowHeight = 57.dp)

        assertEquals(80.dp, slotOn("Дон", short), "слот на нарисованном ряде — два ряда по 40")
        assertEquals(114.dp, slotOn("Дон", tall), "слот на выросшем ряде — два ряда по 57")
        assertNotEquals(
            slotOn("Дон", short),
            slotOn("Дон", tall),
            "слот не заметил, что ряд стал выше, — значит высота взята числом, а не замером",
        )
    }

    /**
     * Ширина — второй вход замера, и его тоже нельзя подменить числом рядов: на узком
     * экране в два ряда встаёт уже и «Просыпается Дон», и слот обязан это увидеть.
     */
    @Test
    fun `высота идёт и за шириной экрана`() {
        // 320 dp минус поля 24 × 2. Расхождение шагов на узком было больше — там его и мерили.
        val narrow = FakeTextLayout(width = 272.dp)

        assertEquals(2, narrow.rows(IntroRhythm.cue("Дон")), "на узком экране в два ряда встаёт и «Дон»")
        assertEquals(narrow.height(IntroRhythm.cue("Мафия")), slotOn("Дон", narrow))
    }

    /**
     * Монотонность по системному масштабу: слот обязан только расти. Потолка у него нет —
     * слот, переставший расти за текстом, это молчаливая обрезка.
     */
    @Test
    fun `слот растёт по масштабу шрифта и не убывает`() {
        val scales = listOf(1f, 1.15f, 1.3f, 1.5f, 2f)
        val slots = scales.map { scale -> slotOn("Дон", FakeTextLayout(width = 312.dp, fontScale = scale)) }

        slots.zipWithNext().forEachIndexed { i, (lower, higher) ->
            assertTrue(
                higher >= lower,
                "слот усох при масштабе ${scales[i + 1]}: $lower → $higher — текст режется молча",
            )
        }
        assertTrue(slots.last() > slots.first(), "слот не заметил масштаба вовсе: $slots")
    }

    /** Ночь с единственным вопросом: слот — высота этой единственной реплики. */
    @Test
    fun `ночь с одним вопросом меряется по нему одному`() {
        assertEquals(drawn.height(IntroRhythm.cue("Мафия")), IntroRhythm.cueSlot("Мафия", emptyList(), drawn::height))
    }
}
