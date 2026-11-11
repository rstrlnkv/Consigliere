package me.strlnkv.mafia.app.deal

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.common.FakeTextLayout
import me.strlnkv.mafia.app.common.seatGridForm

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

    /** Task 19, Stage 3: the template `cue`/`cueSlot` now take from the caller, read by key. */
    private val cueTemplate = AppSourceTree.russianString("deal_cue_wakes")

    /** Ширина реплики на нарисованных 360 dp: поля экрана 24 с каждой стороны. */
    private val drawn = FakeTextLayout(width = 312.dp)

    private fun slotOn(role: String, layout: FakeTextLayout = drawn) =
        IntroRhythm.cueSlot(cueTemplate, role, roles - role, layout::height)

    /**
     * Шаги ночи различаются именно тем, чего боятся: короткая реплика против длинной.
     * Без этого утверждения тест ниже проверял бы, что два одинаковых числа равны.
     */
    @Test
    fun `реплики шагов правда разной высоты`() {
        assertEquals(1, drawn.rows(IntroRhythm.cue(cueTemplate, "Дон")), "«Просыпается Дон» обязано вставать в один ряд")
        assertEquals(2, drawn.rows(IntroRhythm.cue(cueTemplate, "Мафия")), "«Просыпается Мафия» обязано вставать в два ряда")
    }

    @Test
    fun `слот одной высоты на самом коротком и на самом длинном имени состава`() {
        val shortest = slotOn("Дон")
        val longest = slotOn("Мафия")

        assertEquals(longest, shortest, "слот реплики поехал между шагами — сетка под ним уедет тоже")
        assertEquals(
            drawn.height(IntroRhythm.cue(cueTemplate, "Мафия")),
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
            drawn.height(IntroRhythm.cue(cueTemplate, "Мафия")),
            IntroRhythm.cueSlot(cueTemplate, "Мафия", listOf("Дон"), drawn::height),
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

        assertEquals(2, narrow.rows(IntroRhythm.cue(cueTemplate, "Дон")), "на узком экране в два ряда встаёт и «Дон»")
        assertEquals(narrow.height(IntroRhythm.cue(cueTemplate, "Мафия")), slotOn("Дон", narrow))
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
        assertEquals(drawn.height(IntroRhythm.cue(cueTemplate, "Мафия")), IntroRhythm.cueSlot(cueTemplate, "Мафия", emptyList(), drawn::height))
    }

    // ── Сама сетка, а не слот над ней ────────────────────────────────────────────

    /**
     * Слот проверялся, а сетка — нет, и дефект жил ровно в этом зазоре: слот стоял намертво,
     * а **сетка внутри отданной ей рамки вставала в её верх**. На мастере ночи это не было
     * видно, потому что там рамка равна росту сетки; тут рамкой служит остаток `weight(1f)`,
     * и на 448 × 997 со столом на четыре под сеткой оставалось 374 dp пустоты.
     *
     * Считается тем же, чем считает экран: `IntroRhythm` даёт вертикальный ритм, `seatGridForm`
     * — рост сетки в отданной рамке, и низ сетки есть низ рамки, потому что сетка к нему
     * прижата ([[the-game-screens-on-any-phone#The seat grid stands at the bottom, above the buttons]], `SeatGrid`).
     */
    private fun gridTop(
        available: Dp,
        width: Dp,
        seats: Int,
        role: String,
        layout: FakeTextLayout = drawn,
    ): Dp {
        val cueSlot = IntroRhythm.cueSlot(cueTemplate, role, roles - role, layout::height)
        val above = IntroRhythm.aboveGrid(
            headerRow = layout.height("Ночь знакомства"),
            cueSlot = cueSlot,
            questionRow = layout.height("Кто это?"),
        )
        val box = available - above - IntroRhythm.BELOW_GRID
        val grid = seatGridForm(seats, width, box)
        // Прижата к низу: верх сетки — это низ рамки минус её рост.
        return above + (box - grid.height).coerceAtLeast(0.dp)
    }

    /**
     * **Верх сетки один и тот же на каждом шаге ночи знакомства.** Это то же утверждение,
     * ради которого закреплён весь ритм мастера ночи, — только доведённое до самой сетки,
     * а не до слота над ней.
     *
     * Проверяется мутацией дважды: сделать слот реплики шаговым (`cueSlot(role, emptyList())`)
     * — верх поедет между «Доном» и «Мафией»; снять прижатие к низу (вернуть в `gridTop`
     * просто `above`) — верх перестанет зависеть от роста сетки, и вместе с ним перестанет
     * держаться низ, ради которого написано правило ([[the-game-screens-on-any-phone#The seat grid stands at the bottom, above the buttons]]).
     */
    @Test
    fun `верх сетки совпадает на всех шагах ночи знакомства`() {
        for (available in listOf(480.dp, 640.dp, 800.dp, 997.dp)) {
            for (seats in listOf(4, 9, 10, 16)) {
                val tops = roles.map { gridTop(available, 400.dp, seats, it) }.distinct()
                assertEquals(
                    1,
                    tops.size,
                    "$seats мест на высоте $available: верх сетки поехал между шагами — $tops",
                )
            }
        }
    }

    /**
     * И **низ сетки стоит там, где кончается экран за вычетом нижнего ряда**, — то есть
     * сетка прижата к низу, а не висит под шапкой. Это и есть проверенная мутацией разница
     * между «рамка занимает остаток» и «сетка занимает верх рамки».
     */
    @Test
    fun `низ сетки — это низ рамки, а не низ шапки`() {
        val available = 997.dp
        val seats = 4
        val top = gridTop(available, 400.dp, seats, "Мафия")
        val cueSlot = IntroRhythm.cueSlot(cueTemplate, "Мафия", roles - "Мафия", drawn::height)
        val above = IntroRhythm.aboveGrid(
            headerRow = drawn.height("Ночь знакомства"),
            cueSlot = cueSlot,
            questionRow = drawn.height("Кто это?"),
        )
        val grid = seatGridForm(seats, 400.dp, available - above - IntroRhythm.BELOW_GRID)

        assertEquals(
            available - IntroRhythm.BELOW_GRID,
            top + grid.height,
            "низ сетки не совпал с низом рамки — значит сетка стоит не там, где её ищет палец",
        )
        assertTrue(top > above, "на высоком экране сетке есть куда опуститься, иначе тест пуст")
    }
}
