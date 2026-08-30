package me.strlnkv.mafia.app.vote

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.common.GameTypeScale
import me.strlnkv.mafia.app.common.MafiaButtonSize
import me.strlnkv.mafia.app.common.SeatGridForm
import me.strlnkv.mafia.app.common.SeatGridMetrics
import me.strlnkv.mafia.app.common.SeatTileContent
import me.strlnkv.mafia.app.common.pinnedHeaderSlot
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.engine.SeatNo

/**
 * Шапка дневного голосования: тексты её строк и высоты их слотов.
 *
 * Правило то же, что держит мастера ночи (`NightRhythm`) и ночь знакомства (`IntroRhythm`):
 * **сетка стоит на одном месте все круги**, иначе выученная позиция места перестаёт быть
 * выученной. На голосовании оно было не применено ни к одной из трёх строк: заголовок
 * («Голосуем» против «Перестрелка · …»), строка счёта и появляющаяся строка предупреждения
 * рисовались обычным `Text` над сеткой, и верх сетки ездил между кругами.
 *
 * Три вещи, которые здесь сделаны и которых не было:
 *
 * 1. **Резервируется максимум, а не фактическое.** Каждый слот считается по всему набору
 *    строк, какие он может показать за день, а не по той, что стоит в нём сейчас. Ровно это
 *    и делает [pinnedHeaderSlot].
 * 2. **Строка предупреждения занимает своё место всегда**, пустая, когда сказать нечего, —
 *    то же правило, по которому на ночи знакомства всегда занято место под строку отказа.
 * 3. **Набор ограничен в данных, а не в раскладке.** Заголовок перестрелки раньше перечислял
 *    выставленные места и рос вместе с их числом: пять мест — третий ряд, и слот пришлось бы
 *    считать по столу, которого ещё нет. Теперь заголовок называет фазу и число участников,
 *    а какие это места — видно на сетке под ним, где они и подсвечены (`eligible`). Это тот же
 *    ход, что короткое имя за столом на плитке: чинится содержимое, а не слот.
 *
 * Ни одного числа в dp здесь нет намеренно. Высота слота зависит и от ширины экрана, и от
 * системного масштаба шрифта, и обе кривые приложению не принадлежат (§7): слот снимается
 * замером, а константа была бы верна на одной ширине и одном масштабе и молча неверна
 * на остальных.
 */
object VoteRhythm {

    // ── Заголовок круга (11) ─────────────────────────────────────────────────────

    const val VOTING = "Голосуем"

    /**
     * Заголовок перестрелки. Называет фазу и **число** выставленных мест, а не сами места.
     *
     * Перечислять места нельзя не из-за длины строки, а из-за того, что длина эта заранее
     * неизвестна: набор мест перестрелки складывается по ходу дня, и слот, посчитанный
     * по нему, менялся бы вместе с ним. «Выставлено», а не «мест», — чтобы обойтись без
     * склонения числительного: «2 места» и «5 мест» это две формы, а форм у слота быть
     * не должно.
     */
    fun runoffTitle(standing: Int): String = "Перестрелка · выставлено $standing"

    fun title(runoff: Boolean, standing: Int): String =
        if (runoff) runoffTitle(standing) else VOTING

    /**
     * Все заголовки, какие стол из [seats] мест может показать за день голосования.
     *
     * Набор конечный и заморожен рассадкой — ровно то, чего у прошлого заголовка не было.
     * В перестрелке стоят как минимум двое: круг с одним выставленным местом не перестрелка,
     * а решённое голосование.
     */
    fun titles(seats: Int): List<String> =
        listOf(VOTING) + (2..seats).map(::runoffTitle)

    fun titleSlot(current: String, seats: Int, measure: (String) -> Dp): Dp =
        pinnedHeaderSlot(current, titles(seats), measure)

    // ── Строка счёта круга (11) ──────────────────────────────────────────────────

    fun scoreLine(cast: Any, alive: Any, notVoted: Any): String =
        "подано $cast · живых $alive · не голосовали $notVoted"

    /**
     * Самые широкие строки счёта, какие стол из [seats] мест может показать.
     *
     * Перебирать все тройки чисел незачем и нечестно дорого: ширина строки зависит
     * от **числа знаков** и от того, какие это знаки. Поэтому берётся по строке на цифру,
     * все числа — из этой цифры и максимальной для стола длины; максимум по десяти строкам
     * и есть самая широкая строка счёта, какая на этом столе бывает. Гадать, какая цифра
     * в Golos Text шире, не приходится: меряются все десять.
     *
     * Потолки: живых и не голосовавших не больше, чем мест за столом; поданных голосов —
     * вдвое больше, потому что голос мэра весит два.
     */
    fun widestScoreLines(seats: Int): List<String> = (0..9).map { digit ->
        scoreLine(widest(seats * 2, digit), widest(seats, digit), widest(seats, digit))
    }

    fun scoreSlot(current: String, seats: Int, measure: (String) -> Dp): Dp =
        pinnedHeaderSlot(current, widestScoreLines(seats), measure)

    /**
     * Стиль строки счёта: цифры **табличные**.
     *
     * Без `tnum` пропорциональные цифры Golos Text разной ширины, и строка счёта дёргается
     * при каждом поданном голосе — не по высоте (её держит слот), а по горизонтали, прямо
     * под глазами ведущего. Начертание в файле шрифта есть, поэтому это включение
     * существующей возможности, а не просьба к системе подобрать замену.
     *
     * Стиль живёт здесь, а не в `MafiaType`: ступень шкалы §3 не меняется, меняется способ
     * набирать в ней числа — и только на этих двух строках.
     */
    val scoreStyle: TextStyle = MafiaType.question.copy(fontFeatureSettings = "tnum")

    /**
     * Он же на компактной шкале: 20 → 17 (§7а). Шкала выбирается по измеренной доступной
     * высоте и применяется ко всем игровым экранам, где стоит сетка мест, — голосование
     * до сих пор не применяло её ни к одной своей строке.
     */
    fun scoreStyle(scale: GameTypeScale): TextStyle =
        scale.question.copy(fontFeatureSettings = "tnum")

    // ── Строка предупреждения круга (11) ─────────────────────────────────────────

    fun missedSkipLine(raised: Any, alive: Any, needed: Any): String =
        "Город не отказался голосовать: за пропуск $raised из $alive, нужно $needed"

    /**
     * Самые высокие строки предупреждения, какие стол из [seats] мест может показать.
     *
     * Та же мера, что у [widestScoreLines], и та же причина держать её здесь: строка
     * **появляется посреди круга**, и место под неё резервируется всегда, когда стол
     * вообще предлагает отказ. Без резерва она не сдвигает сетку — сетка стоит выше, —
     * а выталкивает за нижний край кнопки круга, то есть уносит с экрана «Подвести круг».
     */
    fun widestMissedSkipLines(seats: Int): List<String> = (0..9).map { digit ->
        val widest = widest(seats, digit)
        missedSkipLine(widest, widest, widest)
    }

    fun missedSkipSlot(seats: Int, measure: (String) -> Dp): Dp =
        widestMissedSkipLines(seats).maxOf(measure)

    // ── Лист выбора голосующих (11b) ─────────────────────────────────────────────

    fun voterPickerTitle(candidate: String): String = "Кто голосует за $candidate"

    /**
     * Тот же заголовок, когда у имени второй формы нет вовсе: место названо прозвищем,
     * а прозвище приложение спрашивало один раз и в именительном (`SeatNames`).
     *
     * Предлог уходит вместе с падежом — «Кто голосует за Шум» не собирается, — и на его
     * место встаёт назывное «кандидат — Шум». Тире здесь определение, «это есть то»: тот же
     * приём, которым разбор ночи обходит неизвестный род. Слово «кандидат» подставлено,
     * а не подразумевается: лист читают в темноте и быстро, и «Кто голосует — Шум» прочлось
     * бы как «голосует Шум».
     */
    fun voterPickerTitleNominal(candidate: String): String = "Кто голосует, кандидат — $candidate"

    /**
     * Заголовки листа по всем выставленным местам круга: лист открывают по одному кандидату
     * за раз, но за круг — по нескольким, и набор известен заранее.
     *
     * [title] отдаёт **готовый заголовок**, а не имя: за столом бывают и склоняемые имена,
     * и прозвища, и заголовки у них разной конструкции — выбирать её здесь значило бы
     * завести второе место, которое знает про вторую форму имени.
     */
    fun voterPickerTitles(standing: List<SeatNo>, title: (SeatNo) -> String): List<String> =
        standing.map(title)

    /**
     * Слот заголовка листа: сетка внутри листа обязана стоять на месте между открытиями.
     * «Кто голосует за 3 — Александра» и «Кто голосует за 7 — Ян» — разной высоты на узком
     * экране, и без слота сетка ездила бы ровно на этот ряд.
     */
    fun voterPickerTitleSlot(current: String, others: List<String>, measure: (String) -> Dp): Dp =
        pinnedHeaderSlot(current, others, measure)

    // ── Отказ города голосовать (11c) ────────────────────────────────────────────

    fun skipScoreLine(raised: Any, alive: Any, needed: Any): String =
        "за пропуск $raised · живых $alive · нужно $needed"

    /** Та же мера, что у [widestScoreLines]: поднятых рук и нужных голов не больше, чем мест. */
    fun widestSkipScoreLines(seats: Int): List<String> = (0..9).map { digit ->
        val widest = widest(seats, digit)
        skipScoreLine(widest, widest, widest)
    }

    fun skipScoreSlot(current: String, seats: Int, measure: (String) -> Dp): Dp =
        pinnedHeaderSlot(current, widestSkipScoreLines(seats), measure)

    /**
     * Порог словами и правило мэра — одной постоянной строкой под счётом.
     *
     * Числа над ней отвечают «сколько», а не «почему»: «нужно 3» не говорит, откуда тройка,
     * и ведущий, у которого спросили за столом, считает половину в уме при десяти смотрящих.
     *
     * Мэр стоит здесь же и **всегда**, а не тогда, когда правило нарушили. В голосовании его
     * голос весит два, в отказе — один, и это ровно та разница, о которой вспоминают уже
     * после спора. Правило, о котором узнают только из отказа, — плохое правило.
     *
     * Строка одна на все состояния листа, поэтому и слот у неё один: расти ей больше не от
     * чего, кроме системного масштаба.
     */
    const val SKIP_RULE: String = "нужно строго больше половины живых · мэр весит один"

    // ── Лестница §7а на дневных экранах ──────────────────────────────────────────

    /**
     * Поля дневных экранов: `Column` голосования, листа и отказа стоит в 24 dp со всех сторон.
     * Число то же, что у [SeatGridMetrics.SIDE], и стоит здесь отдельно потому, что там оно
     * про поля **сетки**, а тут про поля **экрана**: совпадают они, а не выводятся друг из друга.
     */
    val SCREEN_PAD = 24.dp

    /** Пол строки «День N · голосование»: цель касания кнопки ширмы рядом с ней. */
    val DAY_ROW = MafiaButtonSize.TOUCH

    fun dayLine(day: Any): String = "День $day · голосование"

    /**
     * Рост строки дня: **не ниже цели касания, но и не ниже самой строки**.
     *
     * На 320 dp при масштабе 1.5 «День 1 · голосование» рядом с кнопкой ширмы встаёт
     * в два ряда и занимает 60 dp вместо 48. Сорок восемь были бы верны на нарисованном
     * телефоне и молча неверны на узком: сетка получила бы на двенадцать dp меньше,
     * чем ей насчитали, и нижний ряд ушёл бы под кнопки.
     */
    fun dayRowHeight(line: Dp): Dp = maxOf(DAY_ROW, line)

    val GAP_ABOVE_TITLE = 16.dp
    val GAP_ABOVE_SCORE = 8.dp
    val GAP_UNDER_HEADER = 16.dp
    val GAP_ABOVE_BUTTON = 8.dp

    /** Ужатый зазор — тот же, каким ужимается шапка мастера ночи внутри группы. */
    val TIGHT_GAP = 8.dp

    /** Кнопки круга — ступень M, как и всюду в партии. */
    val BUTTON = MafiaButtonSize.M.height

    /** Зазор между кнопками, когда они стоят в ряд. Тот же, что на листах. */
    val BUTTON_GAP = 12.dp

    /**
     * Рост кнопки с подписью в [label] высотой: **не ниже ступени, но и не ниже подписи**.
     *
     * Ступень M рисуется на 56, и в ряду половинной ширины «Не голосовать» в одну строку
     * не встаёт: при `maxLines = 1` подпись обрезалась по правому краю и от неё оставалось
     * «Не». Кнопка держит высоту минимумом (`heightIn`), поэтому растёт вместе с подписью —
     * а раз растёт, то и в расчёт входит замером, а не числом 56.
     */
    fun buttonHeight(label: Dp): Dp = maxOf(BUTTON, label + MafiaButtonSize.TEXT_PAD * 2)

    /** Зазор между строкой счёта и строкой правила на отказе города (11c). */
    val SKIP_RULE_GAP = 2.dp

    /** Зазор над рядом кнопок на листах (11b, 11c). */
    val PICKER_BUTTON_GAP = 16.dp

    /**
     * Всё, что занимает лист (11b, 11c), кроме сетки: поля, [header] целиком, зазор под ним
     * и ряд кнопок.
     *
     * Лестницы у листов нет — отдавать им нечего, — но замер и прокрутка нужны им ровно так же:
     * §7а стоит **везде, где стоит сетка мест**, а не только на мастере ночи. Без него лист
     * на 320 × 480 терял нижний ряд так же молча, как круг.
     */
    fun pickerChrome(header: Dp): Dp =
        SCREEN_PAD * 2 + header + GAP_UNDER_HEADER + PICKER_BUTTON_GAP + BUTTON

    /**
     * Ступень лестницы круга (11): что именно на ней отдано.
     *
     * @param titleSlot высота слота заголовка на этой ступени.
     * @param buttonsInRow «Подвести круг» и «Не голосовать» встают в один ряд, а не столбиком.
     */
    data class RoundFit(
        val step: Int,
        val gapAboveTitle: Dp,
        val gapUnderHeader: Dp,
        val titleSlot: Dp,
        val buttonsInRow: Boolean,
        /**
         * Место под строку промаха занято всегда, даже когда сказать нечего.
         *
         * Отдаётся последней ступенью: строка эта стоит 52 dp при масштабе 1.0 и 103 при 1.5 —
         * больше, чем даёт вся остальная лестница. Отданная, она ничего не двигает: сетка
         * стоит **выше** неё и прижата к верху своего места, поэтому ни одно место не уезжает
         * ни на dp — сетка становится ниже и прокручивается, пока строка висит.
         */
        val reserveMissedSkip: Boolean,
    )

    /**
     * Замеры шапки круга — всё, что считает раскладку и не является сеткой.
     *
     * @param title слот заголовка по замеру: максимум по всем заголовкам, какие круг покажет.
     * @param titleFloor пол в два ряда из макета. Отдельно от [title] потому, что лестница
     *   отдаёт **пол**, а закрепление по замеру остаётся: сетка не ездит между кругами и после.
     * @param missedSkip слот строки «город не отказался», 0 dp на столе без отказа.
     * @param skipOffered у круга две кнопки, а не одна.
     */
    data class RoundSlots(
        val dayRow: Dp,
        val title: Dp,
        val titleFloor: Dp,
        val score: Dp,
        val missedSkip: Dp,
        /** Рост кнопки во всю ширину — по замеру её подписи. */
        val button: Dp,
        /** Рост той же кнопки в ряду половинной ширины: подпись там переносится. */
        val buttonInRow: Dp,
        val skipOffered: Boolean,
    )

    /**
     * **Лестница круга — по §7а и в том же порядке, что у мастера ночи.**
     *
     * Раздел писался про «игровые экраны», имея в виду мастера, и голосование осталось
     * без лестницы вовсе: сетка получала остаток от `weight(1f)`, а помещается он или нет,
     * не спрашивал никто. На 320 × 480 остатка выходило 35 dp при нужных 216 — и стол
     * пропадал без единого слова.
     *
     * Ступени, от дешёвой к дорогой:
     *
     * 1. **зазоры** 16 → 8 над заголовком и под шапкой (−16);
     * 2. **пол заголовка в два ряда** — слот остаётся закреплённым по замеру, но перестаёт
     *    держать второй ряд там, где его никто не занимает;
     * 3. **кнопки круга в один ряд** (−64) — та же пара, что уже стоит рядом на листе выбора
     *    и на отказе города, то есть не новый вид, а тот же;
     * 4. **резерв под строку промаха** (−52 при масштабе 1.0, −103 при 1.5) — самая дорогая
     *    и потому последняя: без резерва строка забирает высоту у сетки, пока висит.
     *
     * Дневной экран платит именно этим, а не строкой счёта и не кнопкой ширмы: счёт —
     * то единственное, ради чего ведущий на экран и смотрит, а ширма это выход, и выход
     * с экрана не убирают.
     *
     * Порядок — по тому, что теряет **ведущий**, а не по числу dp. Ряд кнопок не теряет
     * ничего: обе кнопки на месте, обе полного роста. Отданный резерв стоит дороже —
     * пока строка висит, сетка прокручивается, — и потому стоит ниже, хотя даёт больше.
     */
    fun roundLadder(slots: RoundSlots): List<RoundFit> = listOf(
        RoundFit(0, GAP_ABOVE_TITLE, GAP_UNDER_HEADER, maxOf(slots.title, slots.titleFloor), false, true),
        RoundFit(1, TIGHT_GAP, TIGHT_GAP, maxOf(slots.title, slots.titleFloor), false, true),
        RoundFit(2, TIGHT_GAP, TIGHT_GAP, slots.title, false, true),
        RoundFit(3, TIGHT_GAP, TIGHT_GAP, slots.title, true, true),
        RoundFit(4, TIGHT_GAP, TIGHT_GAP, slots.title, true, false),
    )

    /**
     * Всё, что занимает экран круга, кроме сетки, на ступени [fit].
     *
     * Считается сложением, а не константой: первая же правка отступа разошлась бы с числом,
     * по которому решают, помещается ли стол, — и разошлась бы молча.
     */
    fun roundChrome(fit: RoundFit, slots: RoundSlots): Dp {
        val buttons = when {
            !slots.skipOffered -> GAP_ABOVE_BUTTON + slots.button
            fit.buttonsInRow -> GAP_ABOVE_BUTTON + slots.buttonInRow
            else -> GAP_ABOVE_BUTTON * 2 + slots.button * 2
        }
        val missed = if (fit.reserveMissedSkip && slots.missedSkip > 0.dp) {
            GAP_ABOVE_BUTTON + slots.missedSkip
        } else {
            0.dp
        }
        return SCREEN_PAD * 2 + slots.dayRow + fit.gapAboveTitle + fit.titleSlot +
            GAP_ABOVE_SCORE + slots.score + fit.gapUnderHeader + missed + buttons
    }

    /** Ступеней в лестнице круга — по ним считается цена раскладки ([Layout.cost]). */
    const val LADDER_STEPS = 5

    /**
     * Раскладка сетки на дневном экране: какая ступень лестницы взята и что рисовать.
     *
     * @param space сколько высоты досталось сетке на выбранной ступени. Не выводится
     *   обратно из [grid]: в зажатом случае сетка просит больше, чем ей отдали, и разница
     *   между «просит» и «отдано» — это и есть прокрутка.
     * @param strained уступки кончились, и плитка встала на свой пол. Сетка тогда
     *   прокручивается — но не срезается: молча резать не разрешается нигде.
     */
    data class Layout(
        val step: Int,
        val grid: SeatGridForm,
        val space: Dp,
        val strained: Boolean,
    ) {
        /**
         * **Чего стоила эта раскладка** — по фиксированному порядку §7а: ступени шапки
         * дешевле перестройки сетки, а вертикальная прокрутка дороже и её, потому что
         * забирает у места и строку, и столбец. Поэтому две строки прибавляют сразу через
         * всю лестницу, а зажатая сетка — через две.
         *
         * Число не рисуют: им проверяется, что порядок уступок и вправду фиксирован —
         * чем больше высоты, тем дешевле раскладка, и ни на одном шаге наоборот.
         */
        fun cost(steps: Int): Int =
            step + (if (grid.sideScroll) steps else 0) + (if (strained) steps * 2 else 0)
    }

    /**
     * Та же лестница, что у мастера ночи, и в том же порядке: **высота плитки → шапка →
     * две строки с боковой прокруткой → пол плитки** (§7а).
     *
     * @param chrome что занимает экран кроме сетки, ступень за ступенью — от нетронутой
     *   раскладки к самой ужатой. Лист выбора и отказ города передают одну ступень: отдавать
     *   им нечего, но замер и прокрутка нужны им ровно так же.
     * @param tileFloor пол плитки этого режима — замер содержимого, а не 48 dp
     *   ([SeatTileContent.floor]).
     */
    fun layout(
        available: Dp,
        seats: Int,
        screenWidth: Dp,
        chrome: List<Dp>,
        tileFloor: Dp,
    ): Layout {
        require(chrome.isNotEmpty()) { "Лестница пуста: раскладку не по чему считать" }
        val columns = SeatGridMetrics.columns(seats)
        val gridRows = SeatGridMetrics.rows(seats, columns)
        val tileWidth = SeatGridMetrics.tileWidthOnScreen(screenWidth, columns)
        // Цель та же, что у ночи, но не ниже пола режима: плитка, дошедшая до своего пола,
        // уже держит содержимое целиком, и требовать от неё 56 там, где содержимое просит 65,
        // значило бы мерить один режим меркой другого.
        val target = maxOf(SeatGridMetrics.TARGET, tileFloor)

        chrome.forEachIndexed { step, taken ->
            val space = available - taken
            if (tile(tileWidth, space, gridRows, tileFloor) >= target) {
                return Layout(step, form(columns, gridRows, tileWidth, tileFloor, space), space, false)
            }
        }

        // Третья уступка имеет смысл только там, где рядов больше двух: при ⌈N/cols⌉ ≤ 2
        // перестройка в две строки не убирает ни одного ряда, а колонок добавляет.
        val rebuild = gridRows > 2
        val finalColumns = if (rebuild) (seats + 1) / 2 else columns
        val finalRows = if (rebuild) 2 else gridRows

        if (rebuild) {
            chrome.forEachIndexed { step, taken ->
                val space = available - taken
                if (tile(tileWidth, space, finalRows, tileFloor) >= target) {
                    return Layout(
                        step,
                        form(finalColumns, finalRows, tileWidth, tileFloor, space, sideScroll = true),
                        space,
                        false,
                    )
                }
            }
        }

        // Уступки кончились. Плитка встаёт на свой пол, а сетка — **обычная, а не в две
        // строки**: боковая прокрутка забирает высоту, которой и так нет, и ниже пола
        // не опускается ни та, ни другая. Зато обычная сетка прокручивается по вертикали
        // сама, и все шестнадцать мест остаются доступны — срезанным не остаётся ни одно.
        val space = available - chrome.last()
        return Layout(
            chrome.lastIndex,
            form(columns, gridRows, tileWidth, tileFloor, space, scrolls = true),
            space,
            strained = true,
        )
    }

    /**
     * Высота плитки при этом бюджете.
     *
     * **Потолок пропорции поднимается до пола содержимого, когда они пересекаются.** На 320 dp
     * пропорция 80/72 даёт 68.9, а лицо голосования при системном масштабе 1.5 просит 84.3:
     * оставленный потолок означал бы обрезку имени краем плитки — то есть ровно то, против
     * чего написан §7. Форма плитки — предпочтение, вместимость — требование.
     */
    private fun tile(tileWidth: Dp, space: Dp, rows: Int, floor: Dp): Dp {
        val ceiling = maxOf(SeatGridMetrics.proportionalHeight(tileWidth), floor)
        return minOf(ceiling, SeatGridMetrics.heightBudget(space, rows))
    }

    private fun form(
        columns: Int,
        rows: Int,
        tileWidth: Dp,
        floor: Dp,
        space: Dp,
        sideScroll: Boolean = false,
        scrolls: Boolean = false,
    ) = SeatGridForm(
        columns = columns,
        rows = rows,
        tileWidth = tileWidth,
        tileHeight = tile(tileWidth, space, rows, floor).coerceAtLeast(floor),
        sideScroll = sideScroll,
        scrolls = scrolls,
    )

    /** Число из одной [digit], длиной с самое длинное число, какое здесь бывает. */
    private fun widest(max: Int, digit: Int): String =
        digit.toString().repeat(max.coerceAtLeast(1).toString().length)
}
