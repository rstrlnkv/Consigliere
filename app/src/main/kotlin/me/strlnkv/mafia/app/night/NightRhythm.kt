package me.strlnkv.mafia.app.night

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.common.SeatGridMetrics

/**
 * Вертикальный ритм игрового экрана, §7. Числа собраны в одном месте не ради опрятности:
 * **все три слота шапки закреплены по высоте, и только поэтому сетка стоит на одном месте
 * все шесть шагов ночи.** Стоит одному из них поехать за содержимым — и выученная позиция
 * места перестаёт быть выученной.
 *
 * ```
 *  10   отступ
 *  65   лента фаз
 *  28   отступ вокруг группы
 *  76   реплика: два закреплённых ряда по 38
 *   8   отступ внутри группы
 *  18   подпись действия
 *  28   отступ вокруг группы
 *  26   вопрос
 *   ∞   воздух
 * [76]  ответ проверки — только на шагах CHECK
 *  20   отступ под ним
 * 256   сетка мест
 *  20   отступ
 *  56   кнопки
 *  20   отступ
 * ```
 *
 * Зазоров на всю шапку два: 8 внутри группы «Просыпается / Мафия / Стреляет» и 28 вокруг неё.
 * Раньше их было семь, и группировка читалась наизнанку.
 */
object NightRhythm {

    val TOP_PAD = 10.dp

    /** Лента фаз при двух ролях в самой длинной колонке — та, что нарисована в §7. */
    val RIBBON = 65.dp

    /** Заголовок колонки с линейкой под ним: 14 текста, 7 до линии, 8 после. */
    private val RIBBON_HEAD = 29.dp

    /** Строка роли в колонке. */
    private val RIBBON_ROW = 18.dp

    /**
     * Лента ровно такая, какую требует самая длинная колонка, но не ниже нарисованных 65.
     *
     * §7 задаёт 65 — это заголовок и **две** роли, ровно столько, сколько в макете. Стол
     * с пятью чёрными (мафия, дон, крёстный, тихушник, адвокат) законен, и на нём колонка
     * «Чёрные» длиннее: фиксированные 65 обрезали бы её молча, а молча резать не разрешается
     * нигде (§7а).
     *
     * Сетка от этого не едет между шагами: состав стола заморожен на рассадке, значит лента
     * одной высоты всю партию. Требование §7 — «сетка стоит на одном месте все шесть шагов
     * ночи», а не «лента ровно 65 на любом столе».
     */
    fun ribbonHeight(longestColumn: Int): Dp =
        maxOf(RIBBON, RIBBON_HEAD + RIBBON_ROW * longestColumn)

    /** Зазор вокруг группы. Первое, чем платят на низком экране (§7а). */
    val GAP_AROUND_GROUP = 28.dp

    /** Зазор внутри группы — не платят никогда: он и есть группировка. */
    val GAP_INSIDE_GROUP = 8.dp

    /** Реплика: два ряда по 38. Ряд «Просыпается» скрывается вторым шагом сжатия. */
    val CUE_ROW = 38.dp
    val CUE_SLOT = CUE_ROW * 2

    val ACTION_SLOT = 18.dp
    val QUESTION_SLOT = 26.dp

    /**
     * Ответ проверки — 76, не 88: карточка ровно такая же, как нарисована в §8 и в макете.
     * Слот стоит всегда, когда шаг — проверка, и пустует, пока цель не выбрана: иначе сетка
     * поехала бы вниз ровно в тот момент, когда ведущий на неё смотрит.
     */
    val ANSWER_SLOT = 76.dp
    val GAP_UNDER_ANSWER = 20.dp

    val GAP_UNDER_GRID = 20.dp

    /** Управление шагом — M (56), а не L (96): 96 съедали высоту, которая нужнее сетке (§10). */
    val CONTROLS = 56.dp
    val BOTTOM_PAD = 20.dp

    val SIDE_PAD = 24.dp

    /**
     * Всё, кроме сетки и слота ответа: 355 dp при полном ритме.
     *
     * Считается сложением, а не константой 355, — иначе первая же правка одного отступа
     * разошлась бы с числом, по которому решают, помещается ли стол.
     */
    fun headerAndControls(
        gapAroundGroup: Dp = GAP_AROUND_GROUP,
        cueSlot: Dp = CUE_SLOT,
        ribbon: Dp = RIBBON,
    ): Dp = TOP_PAD + ribbon + gapAroundGroup + cueSlot + GAP_INSIDE_GROUP + ACTION_SLOT +
        gapAroundGroup + QUESTION_SLOT + GAP_UNDER_GRID + CONTROLS + BOTTOM_PAD

    /**
     * Сколько по вертикали занимает сетка на столе из [seats] мест при ширине экрана
     * [screenWidth].
     *
     * Правило здесь не повторяется, а **спрашивается** у [SeatGridMetrics] — у того самого
     * кода, которым `SeatGrid` себя и строит. Ритму рост сетки нужен до того, как сетка
     * измерена, но «нужен раньше» — причина позвать правило, а не переписать его: пока оно
     * стояло тут вторым экземпляром, три колонки и 96 dp были верны ровно на 360 dp,
     * а на 448 ритм резервировал под шестнадцать мест 344 вместо 442, и нижний ряд стола
     * молча уезжал под кнопки.
     *
     * Ширина экрана, а не ширина сетки: поля [SIDE_PAD] — те же 24, что вычитает
     * `SeatGridMetrics.SIDE`, и вычитаются они внутри.
     */
    fun gridHeight(seats: Int, screenWidth: Dp): Dp =
        SeatGridMetrics.gridHeightOnScreen(seats, screenWidth)

    /** Лента, ужатая до одной строки: только текущая фаза и роль в ней. */
    val RIBBON_SINGLE_ROW = 36.dp

    /**
     * Строка «стол не помещается» — две строки `note` по 21. Слот появляется только когда
     * сжимать больше нечего, и стоит на всех шагах разом: своя высота, а не всплывающая.
     */
    val NOTICE_SLOT = 42.dp

    /**
     * Меньше одного ряда плиток сетку не ужимают. Ниже этого места на экране не остаётся
     * вовсе, и честнее показать один ряд с прокруткой, чем полосу в четыре пикселя.
     */
    val MIN_GRID = 88.dp

    /**
     * Экран, на котором мерена вся §7: 360 dp в ширину. Числа раздела — 795 dp на шестнадцати
     * местах с проверкой, 355 на шапку с кнопками — сказаны про него, и умолчание стоит здесь
     * ровно затем, чтобы их можно было проверять теми же словами, какими они написаны.
     */
    val DRAWN_WIDTH = 360.dp

    /**
     * Сколько экрану нужно по вертикали при полном ритме. 16 мест на шаге проверки — 795 dp
     * на нарисованных 360, и это не край, а стол, который приложение обещает вести.
     */
    fun required(
        seats: Int,
        answerSlot: Boolean,
        longestColumn: Int = 2,
        screenWidth: Dp = DRAWN_WIDTH,
    ): Dp = required(GAP_AROUND_GROUP, CUE_SLOT, ribbonHeight(longestColumn), seats, answerSlot, screenWidth)

    private fun required(
        gap: Dp,
        cue: Dp,
        ribbon: Dp,
        seats: Int,
        answerSlot: Boolean,
        screenWidth: Dp,
    ): Dp =
        headerAndControls(gap, cue, ribbon) +
            gridHeight(seats, screenWidth) +
            if (answerSlot) ANSWER_SLOT + GAP_UNDER_ANSWER else 0.dp

    /**
     * Раскладка, ужатая ровно настолько, насколько не хватило высоты.
     *
     * [fits] `false` значит, что не хватило и после третьей ступени. Экран тогда **говорит
     * об этом**, а не режет: молча резать не разрешается нигде.
     */
    data class NightFit(
        val gapAroundGroup: Dp,
        val cueSlot: Dp,
        val ribbon: Dp,
        val showWakeVerb: Boolean,
        val ribbonSingleRow: Boolean,
        val fits: Boolean,
    )

    /**
     * Ужимать — **в фиксированном порядке**, шаг за шагом, до первого попадания:
     *
     * 1. зазоры вокруг группы 28 → 20, минус 16;
     * 2. верхняя строка реплики скрывается, остаётся имя группы, минус 38;
     * 3. лента фаз в одну строку, только текущая фаза, минус 29.
     *
     * Порядок фиксирован намеренно: **один и тот же стол на одном и том же телефоне обязан
     * выглядеть одинаково от партии к партии**, иначе выученная позиция места перестаёт быть
     * выученной. Поэтому решение принимается по столу и экрану — и никогда по тому, какой шаг
     * сейчас открыт: [answerSlot] считается по тому, бывают ли в этой ночи шаги проверки,
     * а не по тому, идёт ли проверка сейчас.
     */
    fun fit(
        available: Dp,
        seats: Int,
        answerSlot: Boolean,
        longestColumn: Int,
        screenWidth: Dp = DRAWN_WIDTH,
    ): NightFit {
        val fullRibbon = ribbonHeight(longestColumn)
        val ladder = listOf(
            NightFit(GAP_AROUND_GROUP, CUE_SLOT, fullRibbon, showWakeVerb = true, ribbonSingleRow = false, fits = true),
            NightFit(TIGHT_GAP, CUE_SLOT, fullRibbon, showWakeVerb = true, ribbonSingleRow = false, fits = true),
            NightFit(TIGHT_GAP, CUE_ROW, fullRibbon, showWakeVerb = false, ribbonSingleRow = false, fits = true),
            NightFit(TIGHT_GAP, CUE_ROW, RIBBON_SINGLE_ROW, showWakeVerb = false, ribbonSingleRow = true, fits = true),
        )

        ladder.forEach { step ->
            if (required(step.gapAroundGroup, step.cueSlot, step.ribbon, seats, answerSlot, screenWidth) <= available) {
                return step
            }
        }
        return ladder.last().copy(fits = false)
    }

    /** Ужатый зазор вокруг группы. Внутренний зазор 8 не трогается: он и есть группировка. */
    private val TIGHT_GAP = 20.dp
}
