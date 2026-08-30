package me.strlnkv.mafia.app.night

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.common.GameTypeScale
import me.strlnkv.mafia.app.common.SeatGridForm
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
 *  26   вопрос — и ответ проверки в нём же
 *   ∞   воздух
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

    /**
     * **Между инсетом статуса и первой строкой ленты фаз — 12 dp** (§7а).
     *
     * Лента стояла вплотную под инсетом и читалась как продолжение системной полосы. Это
     * не украшение: верхний край — единственное место экрана, где контент соседствует
     * с чужими пикселями, и граница между ними обязана быть видимой.
     *
     * Отдельным числом, а не выросшим [TOP_PAD]: десятка — отступ самого ритма, двенадцать —
     * граница с системой. Слить их значит потерять, какое из двух правит следующая правка.
     */
    val TOP_GAP = 12.dp

    val TOP_PAD = 10.dp

    /** Строка заголовка колонки — нарисованная. Настоящую высоту снимает замер (см. [SlotRows]). */
    val RIBBON_HEAD_ROW = 14.dp

    /** Волосяная линия под заголовком: 7 до неё, 8 после. Числа ритма, а не текста. */
    private val RIBBON_HEAD_RULE = 7.dp
    private val RIBBON_HEAD_GAP = 8.dp

    /** Заголовок колонки с линейкой под ним: 14 текста, 7 до линии, 8 после. */
    val RIBBON_HEAD = RIBBON_HEAD_ROW + RIBBON_HEAD_RULE + RIBBON_HEAD_GAP

    /** Строка роли в колонке — нарисованная. Пол, а не ответ: настоящую даёт замер. */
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

    /**
     * Две строки **по нарисованным восемнадцати** — пол ленты и ничего больше.
     *
     * Числом высота полосы была ровно один раз, и это была ошибка: на системном масштабе 1.5
     * строка роли занимает около 27 dp, две — около 54, а полоса держала 36. Формально
     * не обрезка — колонка прокручивается внутри себя, — но **ведущему не видно, что она
     * прокручивается**, и «Дон» под «Мафией» выглядит срезанным пополам. Разницы между
     * «обрезано» и «выглядит обрезанным» для него нет.
     *
     * Настоящая высота снимается замером ([SlotRows.ribbonRoles]) тем же `TextMeasurer`,
     * которым лента потом и рисуется.
     */
    val RIBBON_ROLES_HEIGHT = RIBBON_ROW * RIBBON_ROLES
    val RIBBON = RIBBON_HEAD + RIBBON_ROLES_HEIGHT

    /** Зазор вокруг группы. Первое, чем платят на низком экране (§7а). */
    val GAP_AROUND_GROUP = 28.dp

    /** Зазор внутри группы — не платят никогда: он и есть группировка. */
    val GAP_INSIDE_GROUP = 8.dp

    /**
     * Реплика: два ряда по 38, на компактной шкале — по 32. Ряд «Просыпается» скрывается
     * вторым шагом сжатия.
     */
    val CUE_ROW = 38.dp
    val CUE_ROW_COMPACT = 32.dp
    val CUE_SLOT = CUE_ROW * 2
    val CUE_SLOT_COMPACT = CUE_ROW_COMPACT * 2

    val ACTION_SLOT = 18.dp
    val ACTION_SLOT_COMPACT = 16.dp
    val QUESTION_SLOT = 26.dp
    val QUESTION_SLOT_COMPACT = 22.dp

    /**
     * Слоты по шкале. Слот считается **по кеглю, который в нём стоит**, — иначе компактная
     * реплика жила бы в полном слоте, и вся экономия шкалы уходила бы в воздух.
     */
    fun cueRow(scale: GameTypeScale): Dp =
        if (scale == GameTypeScale.COMPACT) CUE_ROW_COMPACT else CUE_ROW

    fun cueSlot(scale: GameTypeScale): Dp =
        if (scale == GameTypeScale.COMPACT) CUE_SLOT_COMPACT else CUE_SLOT

    fun actionSlot(scale: GameTypeScale): Dp =
        if (scale == GameTypeScale.COMPACT) ACTION_SLOT_COMPACT else ACTION_SLOT

    fun questionSlot(scale: GameTypeScale): Dp =
        if (scale == GameTypeScale.COMPACT) QUESTION_SLOT_COMPACT else QUESTION_SLOT

    /**
     * **Отдельного слота у ответа проверки нет.** Карточка стоила 122 dp резерва — слот
     * вопроса 26, сама карточка 76 и отступ 20, — и резервировать их приходилось на всю
     * ночь: появляющаяся карточка сдвигает сетку между шагами, а сетка обязана стоять
     * на месте все шесть шагов (§7). Сто двадцать два зарезервированных dp — больше,
     * чем даёт вся лестница уплотнения.
     *
     * Вопрос и ответ — **один ход разговора и занимают одну строку**: [QUESTION_SLOT]
     * держит и то, и другое, смену состояния несут появление знака и переход `textDim`
     * → `text`, а не размер (§7а, §8). Резерв упал со 122 dp до 26.
     */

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
    ): Dp = TOP_GAP + TOP_PAD + ribbon + gapAroundGroup + cueSlot + GAP_INSIDE_GROUP + actionSlot +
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
        val scale: GameTypeScale = GameTypeScale.FULL,
        val cueRow: Dp = cueRow(scale),
        val action: Dp = actionSlot(scale),
        val question: Dp = questionSlot(scale),
        val ribbonHeadRow: Dp = RIBBON_HEAD_ROW,
        val ribbonRow: Dp = RIBBON_ROW,
    ) {
        /** Слот никогда не меньше нарисованного: ритм задаёт пол, замер — рост. */
        val cueTwoRows: Dp get() = maxOf(cueSlot(scale), cueRow * 2)
        val cueOneRow: Dp get() = maxOf(cueRow(scale), cueRow)
        val actionSlot: Dp get() = maxOf(actionSlot(scale), action)
        val questionSlot: Dp get() = maxOf(questionSlot(scale), question)

        /** Заголовок колонки с линейкой под ним — по замеру строки заголовка. */
        val ribbonHead: Dp get() = maxOf(RIBBON_HEAD_ROW, ribbonHeadRow) + RIBBON_HEAD_RULE + RIBBON_HEAD_GAP

        /**
         * **Полоса ролей ровно в две измеренные строки.** Пол — по строке, а не по полосе:
         * иначе замер 27 дал бы полосу max(36, 54) — верно случайно, — а замер 17 дал бы
         * max(36, 34) = 36, то есть строку с половиной чужого воздуха.
         */
        val ribbonRoles: Dp get() = maxOf(RIBBON_ROW, ribbonRow) * RIBBON_ROLES

        /** Вся лента: заголовок и две строки под ним. */
        val ribbon: Dp get() = ribbonHead + ribbonRoles
    }

    /**
     * **Лента до заголовков: колонки все, имена ролей уходят.** Третья ступень лестницы,
     * минус полоса ролей — 36 dp при масштабе 1.0, вдвое больше прежних восемнадцати.
     *
     * Число тут нарисованное; ступень считается по [SlotRows.ribbonRoles], и на масштабе 1.5
     * она стоит около 54 dp. Оттого третья ступень и включается **по замеру**: две строки
     * выросли, места им не хватило — лента переходит к заголовкам. К высоте экрана это
     * отношения не имеет.
     *
     * Прежняя третья ступень была «лента в одну строку, только текущая фаза», и это
     * **худший из возможных разменов**: лента существует, чтобы ведущий видел форму ночи
     * и своё место в ней, и первым же уплотнением она этой способности лишалась. Терялся
     * контекст, а оставалась деталь — при том что деталь дублируется: текущая роль стоит
     * рядом в 34 sp самым крупным текстом экрана.
     *
     * Правильный размен обратный, и он ещё и вдвое выгоднее: ведущий по-прежнему видит,
     * что ночь состоит из блока, чёрных, проверок и защиты, и что он сейчас на третьей
     * из четырёх.
     */
    val RIBBON_HEADS_ONLY = RIBBON - RIBBON_ROLES_HEIGHT

    /**
     * Экран, на котором мерена вся §7: 360 dp в ширину. Числа раздела сказаны про него,
     * и умолчание стоит здесь ровно затем, чтобы их можно было проверять теми же словами,
     * какими они написаны.
     */
    val DRAWN_WIDTH = 360.dp

    /** Ужатый зазор вокруг группы. Внутренний зазор 8 не трогается: он и есть группировка. */
    private val TIGHT_GAP = 20.dp

    /**
     * Шапка, ужатая ровно настолько, насколько не хватило высоты.
     *
     * [fits] здесь больше нет намеренно: **отказа нет ни на одном шаге**. Раскладка всегда
     * возвращает то, что рисовать, — уступки кончаются полом касания, а не словами «стол
     * не помещается».
     */
    data class NightFit(
        /** Номер ступени лестницы, 0 — нетронутая шапка. Часть ответа, а не служебное поле. */
        val step: Int,
        val gapAroundGroup: Dp,
        val cueSlot: Dp,
        val ribbon: Dp,
        val actionSlot: Dp,
        val questionSlot: Dp,
        val showWakeVerb: Boolean,
        val ribbonHeadsOnly: Boolean,
    )

    /**
     * Раскладка целиком: шапка и форма сетки под ней.
     *
     * @param strained уступки кончились, и плитка зажата полом касания. Сетка тогда
     *   прокручивается — но не срезается: молча резать не разрешается нигде.
     */
    data class NightLayout(
        val fit: NightFit,
        val grid: SeatGridForm,
        val strained: Boolean,
    ) {
        /**
         * **Чего стоила эта раскладка** — по фиксированному порядку §7а: ступени шапки
         * дешевле перестройки сетки, поэтому две строки прибавляют сразу через всю лестницу.
         *
         * Число это не рисуют и не показывают. Оно тут затем, что «порядок уступок
         * фиксирован» — утверждение проверяемое, и проверяется оно ровно им: чем больше
         * высоты, тем меньше цена, и ни на одном шаге наоборот.
         */
        val cost: Int get() = fit.step + if (grid.sideScroll) LADDER_STEPS else 0
    }

    /** Ступеней в лестнице шапки — по ним и считается цена раскладки. */
    const val LADDER_STEPS = 4

    /**
     * **Четыре уступки, и отказа среди них нет** (§7а).
     *
     * Прежняя редакция при нехватке места отказывалась вести стол и предлагала убрать
     * игроков. Это неверно по существу: **ведущий не может убрать человека из-за стола,
     * потому что телефон низкий.** Стол на шестнадцать обязан показываться на любом
     * устройстве, где приложение запускается, включая 320 × 480.
     *
     * 1. **высота плитки** — до целевых 56 dp; ширина не трогается вовсе;
     * 2. **лестница шапки** — зазоры 28 → 20 (−16), верхняя строка реплики, лента
     *    до заголовков (−36); ступень стоит **ровно то, что стоит убранное**: на компактной
     *    шкале строка реплики это 32 dp, а не 38, и вычитать надо её, а не число из таблицы;
     * 3. **две строки с боковой прокруткой** — сетка 2 × ⌈N/2⌉, и лестница отрабатывает
     *    заново с самого верха;
     * 4. **пол 48 dp** — минимум касания M3, ниже не опускаемся.
     *
     * Порядок фиксирован намеренно: **один и тот же стол на одном и том же телефоне обязан
     * выглядеть одинаково от партии к партии**, иначе выученная позиция места перестаёт быть
     * выученной. Поэтому решение принимается по столу, экрану и шкале — и никогда по тому,
     * какой шаг сейчас открыт.
     *
     * Лестница отрабатывает заново, а не продолжается с той ступени, на которой оборвалась:
     * две строки — уступка дороже любой ступени шапки, и платить сперва обеими значило бы
     * отдавать шапку там, где хватило бы одной перестройки сетки.
     *
     * **Попадание считается по плитке, а не по сумме слотов.** Лестница даёт фиксированные
     * 72 dp, а дефицит фиксированным не является: плитка растёт с шириной, ряды растут
     * с плиткой, бюджет высоты не растёт, — и на 411 × 731 не хватало 86 dp, которых
     * в лестнице нет и не будет.
     */
    fun layout(
        available: Dp,
        seats: Int,
        screenWidth: Dp = DRAWN_WIDTH,
        rows: SlotRows = SlotRows(),
    ): NightLayout {
        val columns = SeatGridMetrics.columns(seats)
        val gridRows = SeatGridMetrics.rows(seats, columns)
        val tileWidth = SeatGridMetrics.tileWidthOnScreen(screenWidth, columns)
        val ladder = ladder(rows)

        ladder.forEach { step ->
            val height = tileHeight(step, available, tileWidth, gridRows)
            if (height >= SeatGridMetrics.TARGET) {
                return NightLayout(step, form(columns, gridRows, tileWidth, height), strained = false)
            }
        }

        // Третья уступка имеет смысл только там, где рядов больше двух: при ⌈N/cols⌉ ≤ 2
        // перестройка в две строки не убирает ни одного ряда, а колонок добавляет.
        val rebuild = gridRows > 2
        val finalColumns = if (rebuild) (seats + 1) / 2 else columns
        val finalRows = if (rebuild) 2 else gridRows

        if (rebuild) {
            ladder.forEach { step ->
                val height = tileHeight(step, available, tileWidth, finalRows)
                if (height >= SeatGridMetrics.TARGET) {
                    return NightLayout(
                        step,
                        form(finalColumns, finalRows, tileWidth, height, sideScroll = true),
                        strained = false,
                    )
                }
            }
        }

        val last = ladder.last()
        val wanted = tileHeight(last, available, tileWidth, finalRows)
        return NightLayout(
            last,
            form(finalColumns, finalRows, tileWidth, wanted.coerceAtLeast(SeatGridMetrics.FLOOR), rebuild),
            strained = wanted < SeatGridMetrics.FLOOR,
        )
    }

    /**
     * Ступени шапки, от нетронутой к самой ужатой. Список, а не цепочка условий: порядок
     * уступок — это и есть решение, и он обязан читаться сверху вниз одним взглядом.
     */
    private fun ladder(rows: SlotRows): List<NightFit> {
        val two = rows.cueTwoRows
        val one = rows.cueOneRow
        val act = rows.actionSlot
        val ask = rows.questionSlot
        // Лента идёт за замером на всех ступенях, включая третью: **на неё переходят потому,
        // что двум измеренным строкам не хватило места**, а не потому, что экран низкий.
        val full = rows.ribbon
        val heads = rows.ribbonHead
        return listOf(
            NightFit(0, GAP_AROUND_GROUP, two, full, act, ask, showWakeVerb = true, ribbonHeadsOnly = false),
            NightFit(1, TIGHT_GAP, two, full, act, ask, showWakeVerb = true, ribbonHeadsOnly = false),
            NightFit(2, TIGHT_GAP, one, full, act, ask, showWakeVerb = false, ribbonHeadsOnly = false),
            NightFit(3, TIGHT_GAP, one, heads, act, ask, showWakeVerb = false, ribbonHeadsOnly = true),
        )
    }

    private fun form(
        columns: Int,
        rows: Int,
        tileWidth: Dp,
        tileHeight: Dp,
        sideScroll: Boolean = false,
    ) = SeatGridForm(columns, rows, tileWidth, tileHeight, sideScroll)

    /**
     * Сколько высоты остаётся сетке на этом шаге лестницы.
     */
    fun gridSpace(
        available: Dp,
        fit: NightFit,
    ): Dp = available -
        headerAndControls(fit.gapAroundGroup, fit.cueSlot, fit.ribbon, fit.actionSlot, fit.questionSlot)

    /** Плитка, которую просит этот шаг лестницы, — **до пола**: по ней и решают, попал ли шаг. */
    private fun tileHeight(fit: NightFit, available: Dp, tileWidth: Dp, rows: Int): Dp =
        SeatGridMetrics.tileHeight(tileWidth, gridSpace(available, fit), rows)
}
