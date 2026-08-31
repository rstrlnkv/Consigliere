package me.strlnkv.mafia.app.stats

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.common.measuredTextWidth
import me.strlnkv.mafia.app.common.percentText

/**
 * Колонки таблицы статистики.
 *
 * **Ширина колонки считается по тому, что в ней стоит.** Заголовок «партий» набран `micro`
 * 11 sp, и в Golos Text 500 он занимает 38.555 dp; у колонки в 44 dp под текст остаётся 40,
 * то есть запас 1.4 dp — заголовок перестаёт помещаться на масштабе 1.037, первым же шагом
 * системной настройки шрифта. Колонки правовыровнены, и наезжает он **влево, на числа
 * соседней колонки**, а не в пустоту.
 *
 * Проверка дизайна назвала этой колонке 32 dp и заключила, что заголовок не помещается уже
 * при 1.0. Для 32 dp это верно с запасом; колонка здесь никогда не была 32.
 *
 * Числа в колонках короче заголовков ровно до трёхзначного счёта партий, поэтому меряется
 * и то и другое: у таблицы, где ширину задаёт только заголовок, первая же сотня партий
 * ломает колонку молча.
 */
object StatsColumns {

    /** Отступ между колонками — он же поле клетки слева. */
    val GAP = 4.dp

    /** Нарисованные ширины. Пол, а не ответ: замер их перекрывает при первом же масштабе. */
    val COUNT_DRAWN = 44.dp
    val RATE_DRAWN = 44.dp

    /**
     * Имени в строке оставляется не меньше этого. 88 dp — число из §7: столько заняла
     * колонка имени на плитке, и туда «влезают все реалистичные имена». Ниже строка
     * перестаёт быть строкой: имя ужимается до многоточия, а потом и до нуля — то есть
     * до молчаливой обрезки, которой в приложении нет нигде.
     *
     * Пять числовых колонок по 44 и имя не помещаются в 272 dp, то есть **на телефоне
     * шириной 320 таблица едет вбок уже при масштабе 1.0.** Это не побочный эффект правки,
     * а то, что там и было: имени оставалось 52 dp, около шести знаков, и остальное
     * срезалось многоточием.
     *
     * **Это пол, а не ширина колонки.** Число из §7 снято с колонки, в которой стояло
     * **имя**; с фамилией оно своё обещание не держит: «Лена Петрова» в `label` 13 sp
     * занимает 94.4 dp и в 88 не помещается уже при масштабе 1.0, а «Александра Петрова» —
     * 141.7. Поэтому колонка имени меряется по тому, что в ней стоит, ровно как числовые
     * (см. [column] и [rememberStatsColumns]), а 88 остаётся полом для клуба из коротких имён.
     */
    val NAME_MIN = 88.dp

    /** Ширина колонки: не меньше нарисованной и не меньше самого широкого её содержимого. */
    fun column(drawn: Dp, widest: Dp): Dp = maxOf(drawn, widest + GAP)

    /**
     * Ширина всей строки таблицы. Когда колонок с именем вместе больше, чем есть экрана,
     * таблица становится шире экрана и **прокручивается вбок целиком** — шапка и строки
     * одной прокруткой, иначе колонки разъехались бы между заголовком и числами.
     *
     * Прокрутка, а не обрез: ровно тот же выбор, что у ленты фаз (§7а). Имя входит сюда
     * померенным по самому длинному в клубе — иначе прокрутка была бы честной для чисел
     * и лживой для имён, которые она же и обрезала бы многоточием.
     */
    fun tableWidth(available: Dp, name: Dp, count: Dp, rate: Dp): Dp =
        maxOf(available, name + count * 2 + rate * 3)
}

/** Ширины, посчитанные по содержимому этой таблицы при этом системном масштабе. */
@Immutable
data class StatsColumnWidths(val name: Dp, val count: Dp, val rate: Dp)

/**
 * Померить колонки по тому, что в них встанет.
 *
 * Меряется `TextMeasurer` — тем же движком, которым таблица потом и рисуется. Пересчёт
 * «кегль × масштаб × средняя ширина знака» промахнулся бы дважды: и по метрикам гарнитуры,
 * и по кривой системного масштаба, которую Android правит от версии к версии.
 *
 * Считается по всей таблице разом, а не по строке: колонка, у которой ширина своя в каждой
 * строке, — это не колонка.
 *
 * Имя меряется наравне с числами. До фамилии это было незачем: имя занимало столько, сколько
 * оставалось, и §7 обещал, что в 88 dp «влезают все реалистичные имена». С фамилией обещание
 * перестало держаться на самом коротком реалистичном примере, и колонка перешла на то же
 * правило, что и остальные, — ширина по содержимому.
 */
@Composable
fun rememberStatsColumns(
    table: List<PlayerStats>,
    headerStyle: TextStyle,
    figureStyle: TextStyle,
    nameStyle: TextStyle,
): StatsColumnWidths {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current

    // Самое широкое в колонке — либо заголовок, либо самое длинное число под ним.
    // Моноширинными числа набраны затем, чтобы столбец не плясал от строки к строке,
    // так что длиннее — значит шире, и мерить достаточно самое длинное.
    val widestCount = remember(table) {
        table.flatMap { listOf(it.games, it.wins) }.maxOrNull()?.toString().orEmpty()
    }
    val widestRate = remember(table) {
        table.flatMap { listOf(it.red, it.black, it.neutral) }
            .map { percentText(it.winRate) }
            .maxByOrNull { it.length }
            .orEmpty()
    }
    // Самое длинное имя ищется замером, а не по числу знаков: «Ш» и «і» одной длины строки
    // занимают разную ширину, и клуб, где длиннее всех «Илья Ш.», получил бы колонку по нему.
    val names = remember(table) { table.map { it.name } }

    return remember(measurer, density, headerStyle, figureStyle, nameStyle, names, widestCount, widestRate) {
        fun header(text: String) = measuredTextWidth(measurer, density, headerStyle, text)
        fun figure(text: String) =
            if (text.isEmpty()) 0.dp else measuredTextWidth(measurer, density, figureStyle, text)

        StatsColumnWidths(
            name = StatsColumns.column(
                StatsColumns.NAME_MIN,
                names.maxOfOrNull { measuredTextWidth(measurer, density, nameStyle, it) } ?: 0.dp,
            ),
            count = StatsColumns.column(
                StatsColumns.COUNT_DRAWN,
                maxOf(header(COUNT_HEADERS[0]), header(COUNT_HEADERS[1]), figure(widestCount)),
            ),
            rate = StatsColumns.column(
                StatsColumns.RATE_DRAWN,
                maxOf(
                    header(RED_SIGN),
                    header(BLACK_SIGN),
                    header(NEUTRAL_SIGN),
                    figure(widestRate),
                ),
            ),
        )
    }
}

/** Заголовки счётных колонок. Список — затем, что по нему же меряется их ширина. */
internal val COUNT_HEADERS = listOf("партий", "побед")

/**
 * Фракции — три примитива, и в шапке таблицы стоят они же: круг у красных, ромб у чёрных,
 * треугольник у нейтралов. Здесь это знаки шрифта, а не нарисованные фигуры: проход
 * Material 3 заменит их настоящими, и колонки от этого не сдвинутся.
 */
internal const val RED_SIGN = "●"
internal const val BLACK_SIGN = "◆"
internal const val NEUTRAL_SIGN = "▲"
