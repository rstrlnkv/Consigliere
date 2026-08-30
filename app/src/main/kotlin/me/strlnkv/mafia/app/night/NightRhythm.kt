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

    /** Заголовок колонки с линейкой под ним: 14 текста, 7 до линии, 8 после. */
    private val RIBBON_HEAD = 29.dp

    /** Строка роли в колонке. */
    val RIBBON_ROW = 18.dp

    /**
     * **Лента закреплена на двух строках.** Колонка выше двух ролей прокручивается внутри
     * себя — высота ленты от содержимого не зависит.
     *
     * Раньше лента росла за самой длинной колонкой, и внутри партии это было верно: состав
     * заморожен на рассадке, сетка между шагами не ездит. Довод дизайна сильнее: при
     * динамической высоте **ответ на вопрос «помещается ли стол» начинает зависеть
     * от содержимого редактора ролей**. Ведущий заводит шестую чёрную роль — и стол,
     * помещавшийся вчера, сегодня нет, без единой видимой причины; по жалобе это не отладить.
     *
     * Группировка по десяткам `wakeOrder` даёт до пяти чёрных (мафия, дон, адвокат, тихушник,
     * крёстный), и полный набор добавлял бы 54 dp к и без того не помещающемуся экрану.
     */
    val RIBBON_ROLES = 2
    val RIBBON_ROLES_HEIGHT = RIBBON_ROW * RIBBON_ROLES
    val RIBBON = RIBBON_HEAD + RIBBON_ROLES_HEIGHT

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

    /**
     * Строка «отменить голосование» — кнопка S (40) и зазор над ней.
     *
     * Своего слота в ритме у неё нет намеренно: она встаёт в **воздух** между вопросом
     * и сеткой, тот самый `∞` из схемы выше. На экране, где стол помещается, воздух её
     * и оплачивает — ни один закреплённый слот не меняет высоты, и сетка не двигается
     * ни на пиксель ни между шагами ночи, ни между ночами.
     *
     * Но воздух конечен, и там, где его нет, высоту строки обязаны увидеть и лестница
     * уплотнения, и строка «стол не помещается»: иначе шапка молча наедет на сетку — ровно
     * та тихая обрезка, против которой написан §7а. Поэтому высота снимается **до** [fit],
     * с самого доступного экрана ([availableFor]), а не вычитается потом у одной сетки.
     */
    val VOTE_UNDO = 40.dp

    /**
     * Сколько высоты остаётся ритму на экране [available], когда в шапке стоит строка
     * «отменить голосование». Без строки — ровно [available]: ночь, из которой
     * отменять нечего, считается теми же числами §7, какими считалась всегда.
     */
    fun availableFor(available: Dp, voteUndo: Boolean): Dp =
        if (voteUndo) available - VOTE_UNDO - GAP_INSIDE_GROUP else available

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
        actionSlot: Dp = ACTION_SLOT,
        questionSlot: Dp = QUESTION_SLOT,
    ): Dp = TOP_PAD + ribbon + gapAroundGroup + cueSlot + GAP_INSIDE_GROUP + actionSlot +
        gapAroundGroup + questionSlot + GAP_UNDER_GRID + CONTROLS + BOTTOM_PAD

    /**
     * Померенная высота одной строки каждого закреплённого слота.
     *
     * **Слот вмещает столько, сколько намерено, а не сколько назначено в dp** (§7). Умолчания —
     * нарисованные числа §7, и они же выходят при системном масштабе 1.0… почти: одна строка
     * реплики в Golos Text при 34 sp занимает 40 dp, а не 38, потому что шрифту под выносные
     * элементы нужно больше, чем задано интерлиньяжем. Прошлая редакция этого не видела —
     * `clipToBounds` срезал разницу молча, и ровно про это написан весь раздел.
     *
     * Разница не отменяет ритм, а входит в него: слот растёт на замер, шапка становится выше,
     * сетке остаётся меньше, плитка ужимается (§7а). Когда ужиматься уже некуда — отказ.
     */
    data class SlotRows(
        val cueRow: Dp = CUE_ROW,
        val action: Dp = ACTION_SLOT,
        val question: Dp = QUESTION_SLOT,
    ) {
        /** Слот никогда не меньше нарисованного: ритм задаёт пол, замер — рост. */
        val cueTwoRows: Dp get() = maxOf(CUE_SLOT, cueRow * 2)
        val cueOneRow: Dp get() = maxOf(CUE_ROW, cueRow)
        val actionSlot: Dp get() = maxOf(ACTION_SLOT, action)
        val questionSlot: Dp get() = maxOf(QUESTION_SLOT, question)
    }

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
    fun gridHeight(seats: Int, screenWidth: Dp): Dp {
        val columns = SeatGridMetrics.columns(seats)
        val rows = SeatGridMetrics.rows(seats, columns)
        val tile = SeatGridMetrics.tileWidthOnScreen(screenWidth, columns)
        return SeatGridMetrics.gridHeight(rows, SeatGridMetrics.proportionalHeight(tile))
    }

    /**
     * Лента, ужатая до одной строки: только текущая фаза и роль в ней.
     *
     * Заголовок и **одна** строка — то есть минус [RIBBON_ROW], 18 dp, а не 29. Третий шаг
     * лестницы был описан неверно, и вся лестница давала не 83 dp, а 72.
     */
    val RIBBON_SINGLE_ROW = RIBBON_HEAD + RIBBON_ROW

    /**
     * Строка «стол не помещается». Слот появляется только когда сжимать больше нечего,
     * и стоит на всех шагах разом: своя высота, а не всплывающая.
     *
     * **Строку, объясняющую, что ничего не срезано, срезать нельзя** — это ровно тот молчаливый
     * отказ, против которого написан §7а. Поэтому слот считается [noticeSlot] по содержимому
     * и ширине, а не стоит константой: закреплённые 42 dp были посчитаны на две строки `note`
     * при 360 dp, и на 320 та же фраза встаёт в три ряда, из которых третий выпадал за слот.
     *
     * По той же причине тире здесь пережило проход §9г, где такие же склейки стали двоеточием
     * и точкой: перенос считается по словам, а не по знакам, и «срезано:» без пробела перед
     * знаком переставляет перенос — на 360 dp при масштабе 1.15 фраза уезжает с трёх рядов
     * на четыре, и слот вырастает. Это уже размер, а не слово. Само тире при этом законное:
     * оно вводит следствие («ничего не срезано, потому что сетка прокручивается»).
     */
    const val NOTICE = "Стол не помещается целиком. Ничего не срезано — сетка прокручивается."

    /** Ряд `note`: интерлиньяж 21 при кегле 15. Масштаб шрифта растит и его. */
    private val NOTE_LINE = 21.dp

    /**
     * Средняя ширина знака `note` в Golos Text при кегле 15. Снята с самого файла шрифта
     * (`res/font/golos_text.ttf`), а не угадана: по фразам этого экрана выходит 8.07…8.18 dp.
     */
    private val NOTE_CHAR = 8.2.dp

    /**
     * Запас в два знака на строку. Средняя ширина знака — средняя, и на отдельной фразе
     * она промахивается в обе стороны; промахи стоят разного. Лишний ряд стоит 21 dp воздуха
     * в шапке, недостающий — строки, которая объясняет, что ничего не срезано.
     *
     * Двух знаков хватает ровно: с ними расчёт на всех ширинах от 180 до 520 dp и на всех
     * масштабах шрифта ни разу не насчитал рядов **меньше**, чем встаёт на самом деле,
     * и при этом совпал точно на каждой ширине из таблицы §7а — 320, 360, 393, 411, 480.
     */
    private const val NOTE_SLACK = 2

    /** Волосяная линия слева и 12 до текста — так устроен `ReasonNote`, которым строка рисуется. */
    private val NOTE_RULE = 13.dp

    /**
     * Высота строки «стол не помещается» на экране шириной [screenWidth] при системном
     * масштабе шрифта [fontScale].
     *
     * Масштаб входит дважды и в разные стороны: ряд становится выше, а знаки — шире, то есть
     * их влезает меньше. Считать только первое значило бы поймать 1.3 и проглядеть 1.15.
     */
    fun noticeSlot(screenWidth: Dp, fontScale: Float = 1f): Dp =
        NOTE_LINE * fontScale * noticeLines(NOTICE, screenWidth, fontScale)

    /**
     * Во сколько рядов встанет [text] на экране шириной [screenWidth]. Перенос жадный —
     * тот же, что у `Text`: слово целиком либо переезжает, либо, если само длиннее строки,
     * рвётся.
     */
    fun noticeLines(text: String, screenWidth: Dp, fontScale: Float = 1f): Int {
        val available = screenWidth - SIDE_PAD * 2 - NOTE_RULE
        val perLine = ((available / (NOTE_CHAR * fontScale)).toInt() - NOTE_SLACK).coerceAtLeast(1)

        var lines = 0
        var filled = 0
        text.split(' ').filter { it.isNotEmpty() }.forEach { word ->
            val withWord = if (filled == 0) word.length else filled + 1 + word.length
            when {
                withWord <= perLine -> filled = withWord
                // Слово не влезает даже в пустую строку — рвётся, и остаток продолжает эту.
                word.length > perLine -> {
                    if (filled > 0) lines++
                    lines += (word.length - 1) / perLine
                    filled = word.length % perLine
                    if (filled == 0) filled = perLine
                }
                else -> {
                    lines++
                    filled = word.length
                }
            }
        }
        return if (filled > 0) lines + 1 else lines.coerceAtLeast(1)
    }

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
        screenWidth: Dp = DRAWN_WIDTH,
    ): Dp = required(GAP_AROUND_GROUP, CUE_SLOT, RIBBON, seats, answerSlot, screenWidth)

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
        val actionSlot: Dp,
        val questionSlot: Dp,
        val showWakeVerb: Boolean,
        val ribbonSingleRow: Boolean,
        val fits: Boolean,
    )

    /**
     * Ужимать — **в фиксированном порядке**, шаг за шагом, до первого попадания:
     *
     * 1. зазоры вокруг группы 28 → 20, минус 16;
     * 2. верхняя строка реплики скрывается, остаётся имя группы, минус 38;
     * 3. лента фаз в одну строку, только текущая фаза, минус 18.
     *
     * Порядок фиксирован намеренно: **один и тот же стол на одном и том же телефоне обязан
     * выглядеть одинаково от партии к партии**, иначе выученная позиция места перестаёт быть
     * выученной. Поэтому решение принимается по столу и экрану — и никогда по тому, какой шаг
     * сейчас открыт: [answerSlot] считается по тому, бывают ли в этой ночи шаги проверки,
     * а не по тому, идёт ли проверка сейчас.
     *
     * **Попадание считается по плитке, а не по сумме слотов.** Лестница даёт фиксированные
     * 72 dp, а дефицит фиксированным не является: плитка растёт с шириной, ряды растут
     * с плиткой, бюджет высоты не растёт, — и на 411 × 731 не хватало 86 dp, которых
     * в лестнице нет и не будет. Уплотняется плитка (§7а, второй член формулы), а лестница
     * добирает ей высоты; шаг считается годным, когда плитка не ушла ниже пола 56.
     */
    fun fit(
        available: Dp,
        seats: Int,
        answerSlot: Boolean,
        screenWidth: Dp = DRAWN_WIDTH,
        rows: SlotRows = SlotRows(),
    ): NightFit {
        val two = rows.cueTwoRows
        val one = rows.cueOneRow
        val act = rows.actionSlot
        val ask = rows.questionSlot
        val ladder = listOf(
            NightFit(GAP_AROUND_GROUP, two, RIBBON, act, ask, showWakeVerb = true, ribbonSingleRow = false, fits = true),
            NightFit(TIGHT_GAP, two, RIBBON, act, ask, showWakeVerb = true, ribbonSingleRow = false, fits = true),
            NightFit(TIGHT_GAP, one, RIBBON, act, ask, showWakeVerb = false, ribbonSingleRow = false, fits = true),
            NightFit(TIGHT_GAP, one, RIBBON_SINGLE_ROW, act, ask, showWakeVerb = false, ribbonSingleRow = true, fits = true),
        )

        ladder.forEach { step ->
            if (tile(step, available, seats, answerSlot, screenWidth) >= SeatGridMetrics.TARGET) {
                return step
            }
        }
        return ladder.last().copy(fits = false)
    }

    /**
     * **Самый большой стол, который приложение берётся вести на этом экране.**
     *
     * Считается тем же кодом, что раскладку, — [fit] прогоняется по числам мест сверху вниз
     * до первого, который помещается. Прошлая редакция сравнивала высоту с числом 560
     * и резала стол до десяти; счёт показывает, что при 560 доступных шестнадцать мест
     * помещаются (плитка 56.9 после лестницы), а на 320 × 480 не помещается и стол на шесть.
     * **Порог — исход счёта, а не константа**, и свой он у каждой пары «экран — стол».
     *
     * Перебор, а не формула: обратить [fit] нельзя — в ней лестница из четырёх шагов,
     * скачок с трёх колонок на четыре и два пола сразу. Двадцать четыре прогона чистой
     * арифметики стоят меньше, чем второй экземпляр правила, который разойдётся с первым
     * молча (та же причина, по которой [gridHeight] спрашивает `SeatGridMetrics`,
     * а не повторяет его).
     *
     * Считается по **обычному шагу**, без слота ответа. Слот проверки — принадлежность шага,
     * а не ночи: там, где он не помещается, §7а уже отвечает строкой «стол не помещается»
     * и прокруткой сетки, и это не отказ вести стол. Отказ — это когда не помещается сама
     * ночь.
     */
    fun maxSeats(
        available: Dp,
        screenWidth: Dp = DRAWN_WIDTH,
        ceiling: Int,
        rows: SlotRows = SlotRows(),
    ): Int = (ceiling downTo 1).firstOrNull { seats ->
        fit(available, seats, answerSlot = false, screenWidth, rows).fits
    } ?: 0

    /**
     * Сколько высоты остаётся сетке на этом шаге лестницы. Строка «стол не помещается» сюда
     * не входит намеренно: она появляется **после** того, как лестница кончилась, и считать
     * её заранее значило бы отнимать место у того, что ещё могло влезть.
     */
    fun gridSpace(
        available: Dp,
        answerSlot: Boolean,
        fit: NightFit,
    ): Dp = available -
        headerAndControls(fit.gapAroundGroup, fit.cueSlot, fit.ribbon, fit.actionSlot, fit.questionSlot) -
        if (answerSlot) ANSWER_SLOT + GAP_UNDER_ANSWER else 0.dp

    /** Плитка, которую просит этот шаг лестницы, — до пола: по ней и решают, попал ли шаг. */
    private fun tile(
        fit: NightFit,
        available: Dp,
        seats: Int,
        answerSlot: Boolean,
        screenWidth: Dp,
    ): Dp {
        val columns = SeatGridMetrics.columns(seats)
        return SeatGridMetrics.tileHeight(
            tileWidth = SeatGridMetrics.tileWidthOnScreen(screenWidth, columns),
            gridHeight = gridSpace(available, answerSlot, fit),
            rows = SeatGridMetrics.rows(seats, columns),
        )
    }

    /** Ужатый зазор вокруг группы. Внутренний зазор 8 не трогается: он и есть группировка. */
    private val TIGHT_GAP = 20.dp
}
