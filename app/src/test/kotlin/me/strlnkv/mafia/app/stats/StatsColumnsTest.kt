package me.strlnkv.mafia.app.stats

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.R
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.app.theme.TypeMetrics

/**
 * Шапка таблицы статистики: слово «партий» и колонка, которая его держит.
 *
 * Проверка дизайна назвала колонке 32 dp при кегле 11 sp и заключила, что заголовок
 * не помещается **уже при масштабе 1.0**. Замер по файлу шрифта показывает две вещи сразу:
 *
 * - для 32 dp вывод верен и с запасом — «партий» занимает 38.6 dp, а под текст в такой
 *   колонке осталось бы 28;
 * - **но колонка в приложении никогда не была 32 dp: она 44.** Под текст там 40, и заголовок
 *   помещается — ровно до масштаба 1.0215, то есть до первого же шага системной настройки.
 *
 * Разница между «сломано сейчас» и «ломается на 1.02» на экране неразличима, а в отчёте это
 * два разных дефекта. Поэтому число берётся замером, а не оценкой: у оценки по средней
 * ширине знака «партий» выходит около 30 dp — и колонка выглядит просторной.
 *
 * Колонки правовыровнены, так что наезжает заголовок **влево, на числа соседней колонки**,
 * а не в пустое поле.
 */
class StatsColumnsTest {

    // Task 19, Stage 3: read from values-ru/ by key — the same word the column
    // measures in production once `stats_column_games`/etc. are resolved there, never a
    // second, hand-typed copy (AppSourceTree.russianString). Without this, an English literal
    // in the Kotlin source would have kept this suite green while measuring the wrong
    // language — the exact failure the plan calls out for this file.
    private val GAMES = AppSourceTree.russianString("stats_column_games")
    private val WINS = AppSourceTree.russianString("stats_column_wins")
    private val PLAYER = AppSourceTree.russianString("stats_column_player")

    /** Что остаётся тексту в нарисованной колонке: 44 минус поле 4. */
    private val drawnTextWidth = StatsColumns.COUNT_DRAWN - StatsColumns.GAP

    // ── Замер ────────────────────────────────────────────────────────────────────

    /**
     * «партий» в Golos Text 500 при 11 sp — 38.555 dp по таблице `HVAR` файла; AWT рисует
     * default instance и даёт 38.390, поправка на ось — плюс 2 % с запасом (см.
     * [TypeMetrics]). Оценка по средней ширине знака давала около тридцати.
     */
    @Test
    fun `заголовки колонок меряются, а не прикидываются`() {
        assertDp(39.16f, TypeMetrics.width(GAMES, MafiaType.micro), "«партий» 11 sp")
        assertDp(33.44f, TypeMetrics.width(WINS, MafiaType.micro), "«побед» 11 sp")
        assertDp(32.09f, TypeMetrics.width(PLAYER, MafiaType.micro), "«игрок» 11 sp")

        // Task 19, Stage 3: COUNT_HEADERS held the words themselves; COUNT_HEADER_RES holds
        // their resource ids instead, and `TableHeader`/`rememberStatsColumns` both resolve
        // the same list — so "меряется то же, что рисуется" is now a structural fact about
        // which ids they share, not a value pinned here a second time.
        assertEquals(
            listOf(R.string.stats_column_games, R.string.stats_column_wins),
            COUNT_HEADER_RES,
            "меряется то же, что рисуется",
        )
    }

    /**
     * **Числа проверки дизайна подтверждаются для их 32 dp и не подтверждаются для наших 44.**
     * Заголовок ломает колонку не при 1.0, а при 1.0215 — и это всё равно дефект: масштаб
     * 1.15 стоит у половины владельцев телефонов.
     */
    @Test
    fun `в назначенные 32 dp заголовок не влезает, а в нарисованные 44 влезает до 1,02`() {
        val header = TypeMetrics.width(GAMES, MafiaType.micro)

        assertTrue(header > 32.dp - StatsColumns.GAP, "в колонку 32 dp заголовок не помещается и при 1.0")
        assertTrue(header <= drawnTextWidth, "в колонку 44 dp — помещается")
        assertDp(0.84f, drawnTextWidth - header, "весь запас нарисованной колонки")

        assertTrue(TypeMetrics.width(GAMES, MafiaType.micro, fontScale = 1.02f) <= drawnTextWidth)
        assertTrue(TypeMetrics.width(GAMES, MafiaType.micro, fontScale = 1.03f) > drawnTextWidth)
    }

    // ── Правило ──────────────────────────────────────────────────────────────────

    /** Нарисованные 44 dp — пол: при масштабе 1.0 колонка остаётся такой, какой нарисована. */
    @Test
    fun `нарисованная ширина остаётся полом`() {
        assertEquals(
            StatsColumns.COUNT_DRAWN,
            StatsColumns.column(StatsColumns.COUNT_DRAWN, TypeMetrics.width(GAMES, MafiaType.micro)),
        )
    }

    /** Выше 1.02 колонка растёт за заголовком — и растёт ровно на замер, а не ступенькой. */
    @Test
    fun `выше порога колонка растёт за содержимым`() {
        val header = TypeMetrics.width(GAMES, MafiaType.micro, fontScale = 1.15f)
        val column = StatsColumns.column(StatsColumns.COUNT_DRAWN, header)

        assertDp(45.03f, header, "«партий» при масштабе 1.15")
        assertDp(49.03f, column, "колонка = заголовок плюс поле 4")
        assertTrue(column > StatsColumns.COUNT_DRAWN)
    }

    /**
     * Ширину задаёт не только заголовок: числа под ним длиннее заголовка начиная с сотни
     * партий, и колонка, посчитанная по одной шапке, сломалась бы на первой же длинной
     * серии — молча и через год после правки.
     */
    @Test
    fun `самое широкое в колонке решает, даже если это число`() {
        val header = TypeMetrics.width(GAMES, MafiaType.micro)
        val longFigure = header + 12.dp

        assertDp(
            (longFigure + StatsColumns.GAP).value,
            StatsColumns.column(StatsColumns.COUNT_DRAWN, maxOf(header, longFigure)),
            "колонку задало число, а не заголовок",
        )
    }

    /**
     * Телефон владельца — 427.6 dp в ширину при системном масштабе 0.9. Таблица там
     * помещается целиком и вбок не едет: приёмка на нём ничего не покажет, и это верный
     * результат, а не пустой.
     */
    @Test
    fun `на телефоне владельца таблица помещается и не едет вбок`() {
        val available = 427.6.dp - 24.dp * 2
        val count = StatsColumns.column(
            StatsColumns.COUNT_DRAWN,
            TypeMetrics.width(GAMES, MafiaType.micro, fontScale = 0.9f),
        )

        assertEquals(StatsColumns.COUNT_DRAWN, count, "при 0.9 держится пол")
        assertEquals(available, StatsColumns.tableWidth(available, StatsColumns.NAME_MIN, count, StatsColumns.RATE_DRAWN))
    }

    // ── Прокрутка вместо обрезки ─────────────────────────────────────────────────

    /**
     * Когда колонки с именем вместе шире экрана, таблица едет вбок целиком. Резать имя
     * до нуля, чтобы уместить пять колонок, — та же молчаливая обрезка, только по другой оси.
     */
    @Test
    fun `таблица шире экрана прокручивается, а не ужимает имя в ноль`() {
        val available = 320.dp - 24.dp * 2
        val count = StatsColumns.column(
            StatsColumns.COUNT_DRAWN,
            TypeMetrics.width(GAMES, MafiaType.micro, fontScale = 2f),
        )
        val table = StatsColumns.tableWidth(available, StatsColumns.NAME_MIN, count, StatsColumns.RATE_DRAWN)

        assertDp(82.32f, count, "колонка при масштабе 2.0")
        assertTrue(table > available, "таблица обязана стать шире экрана")
        assertDp(296.63f, table)
        assertTrue(
            table - count * 2 - StatsColumns.RATE_DRAWN >= StatsColumns.NAME_MIN,
            "имени осталось меньше минимума — значит, его всё-таки ужали",
        )
    }

    /** Пока помещается — таблица ровно по экрану: лишней прокрутки не заводится. */
    @Test
    fun `пока помещается, таблица шире экрана не становится`() {
        listOf(312, 360, 380, 480).forEach { available ->
            assertEquals(
                available.dp,
                StatsColumns.tableWidth(
                    available.dp,
                    StatsColumns.NAME_MIN,
                    StatsColumns.COUNT_DRAWN,
                    StatsColumns.RATE_DRAWN,
                ),
                "на $available dp завелась прокрутка на пустом месте",
            )
        }
    }

    /**
     * **И один случай, где она заводится при масштабе 1.0.** На телефоне шириной 320 dp
     * под таблицу остаётся 272, а пять числовых колонок по 44 с именем просят 308: имени
     * там доставалось 52 dp, то есть около шести знаков, а дальше многоточие. Теперь оно
     * получает свои 88, а таблица едет вбок.
     */
    @Test
    fun `на 320 dp таблица встала ровно в экран`() {
        val available = 320.dp - 24.dp * 2

        assertEquals(272.dp, available)
        // 308 → 272: три колонки процентов ушли, и на 320 dp таблица встала ровно в экран.
        assertEquals(
            272.dp,
            StatsColumns.tableWidth(
                available,
                StatsColumns.NAME_MIN,
                StatsColumns.COUNT_DRAWN,
                StatsColumns.RATE_DRAWN,
            ),
        )
    }

    // ── Фамилия в колонке имени ──────────────────────────────────────────────────

    /**
     * **88 dp — `StatsColumns.NAME_MIN`, и снято оно с колонки, где стояло имя.** С фамилией обещание
     * «влезают все реалистичные имена» перестаёт держаться на самом коротком реалистичном
     * примере: «Лена Петрова» в `label` 13 sp занимает 94.4 dp — больше пола, и это при
     * масштабе 1.0.
     *
     * Отсюда и правка: колонка имени меряется по содержимому, как числовые, а 88 остаётся
     * полом для клуба из одних коротких имён.
     */
    @Test
    fun `в пол колонки имени не помещается даже короткое «Имя Фамилия»`() {
        assertDp(33.79f, TypeMetrics.width("Лена", MafiaType.label), "«Лена» 13 sp")
        assertDp(94.42f, TypeMetrics.width("Лена Петрова", MafiaType.label), "«Лена Петрова» 13 sp")
        assertDp(141.66f, TypeMetrics.width("Александра Петрова", MafiaType.label), "«Александра Петрова» 13 sp")

        assertTrue(
            TypeMetrics.width("Лена", MafiaType.label) <= StatsColumns.NAME_MIN,
            "имя в пол помещалось — ради этого `StatsColumns.NAME_MIN` и снят с колонки имени",
        )
        assertTrue(
            TypeMetrics.width("Лена Петрова", MafiaType.label) > StatsColumns.NAME_MIN,
            "если «Лена Петрова» влезла в пол, мерить колонку имени было незачем",
        )
    }

    /** Колонка имени растёт за самым длинным именем клуба — тем же правилом, что числовые. */
    @Test
    fun `колонка имени считается по самому длинному имени клуба`() {
        val longest = TypeMetrics.width("Александра Петрова", MafiaType.label)

        assertDp(
            (longest + StatsColumns.GAP).value,
            StatsColumns.column(StatsColumns.NAME_MIN, longest),
            "колонку задало не самое длинное имя",
        )
        assertEquals(
            StatsColumns.NAME_MIN,
            StatsColumns.column(StatsColumns.NAME_MIN, TypeMetrics.width("Лена", MafiaType.label)),
            "клубу из коротких имён достался пол, и это верно",
        )
    }

    /**
     * **Телефон владельца платит за фамилию ноль.** 427.6 dp при масштабе 0.9: под таблицу
     * остаётся 379.6, числовые колонки берут 220, имени достаётся 159.6 — «Александра Петрова»
     * там занимает 127.5 и помещается с запасом. Приёмка на нём ничего не покажет, и это
     * верный результат, а не пустой.
     */
    @Test
    fun `на телефоне владельца фамилия помещается и вбок не гонит`() {
        val available = 427.6.dp - 24.dp * 2
        val name = StatsColumns.column(
            StatsColumns.NAME_MIN,
            TypeMetrics.width("Александра Петрова", MafiaType.label, fontScale = 0.9f),
        )

        assertDp(131.36f, name, "колонка имени при 0.9")
        assertEquals(
            available,
            StatsColumns.tableWidth(available, name, StatsColumns.COUNT_DRAWN, StatsColumns.RATE_DRAWN),
            "на телефоне владельца прокрутка завелась на пустом месте",
        )
    }

    /**
     * **А телефон на 360 dp — платит прокруткой.** Под таблицу там остаётся 312, числовые
     * колонки берут 220, имени осталось бы 92 — а «Александра Петрова» просит 141.7 уже при
     * масштабе 1.0. Выбор тот же, что у ленты фаз ([[the-game-screens-on-any-phone#Nothing is clipped in silence]]): прокрутка, а не обрез.
     */
    @Test
    fun `на 360 dp длинная фамилия больше не гонит таблицу вбок`() {
        val available = 360.dp - 24.dp * 2
        val name = StatsColumns.column(StatsColumns.NAME_MIN, TypeMetrics.width("Александра Петрова", MafiaType.label))
        val table = StatsColumns.tableWidth(available, name, StatsColumns.COUNT_DRAWN, StatsColumns.RATE_DRAWN)

        assertEquals(312.dp, available)
        assertDp(145.66f, name)
        // Три фракционные колонки ушли в карточку игрока, и таблица сузилась на 108 dp:
        // длинная фамилия на 360 dp больше не гонит её вбок.
        assertDp(312f, table, "таблица перестала помещаться на 360 dp")
        assertTrue(table <= available, "таблица без фракционных колонок обязана помещаться")
    }

    /**
     * **Канарейка на замер.** Пока колонка имени была полом, а не замером, «Лена Петрова»
     * молча срезалась бы многоточием на телефоне в 360 dp — там, где таблица помещается
     * целиком и прокрутке взяться неоткуда. Проверка обязана это увидеть, иначе она сторожит
     * два случайно совпавших числа.
     */
    @Test
    fun `пол вместо замера возвращает молчаливую обрезку`() {
        val available = 360.dp - 24.dp * 2
        val byTheFloor = StatsColumns.tableWidth(
            available,
            StatsColumns.NAME_MIN,
            StatsColumns.COUNT_DRAWN,
            StatsColumns.RATE_DRAWN,
        )
        val nameGets = byTheFloor - StatsColumns.COUNT_DRAWN * 2 - StatsColumns.RATE_DRAWN * 3

        assertDp(92f, nameGets, "имени осталось бы с полом вместо замера")
        assertTrue(
            nameGets < TypeMetrics.width("Лена Петрова", MafiaType.label),
            "с полом вместо замера даже «Лена Петрова» помещалась — значит, мерить было незачем",
        )
    }

    // ── Монотонность ─────────────────────────────────────────────────────────────

    /**
     * Крупнее системный шрифт — колонка не уже. Проверка ловит «починку» подгонкой под один
     * масштаб: закреплённые 44 dp ровно ею и были.
     */
    @Test
    fun `крупнее шрифт — колонка никогда не уже`() {
        var previous = 0.dp
        var scale = 0.8f
        while (scale <= 2.0f) {
            val column = StatsColumns.column(
                StatsColumns.COUNT_DRAWN,
                TypeMetrics.width(GAMES, MafiaType.micro, scale),
            )
            assertTrue(column >= previous, "масштаб $scale дал колонку уже предыдущего")
            previous = column
            scale += 0.05f
        }
    }

    /** Шире содержимое — колонка не уже; шире колонки — таблица не уже. */
    @Test
    fun `шире содержимое — ни колонка, ни таблица не уже`() {
        var previousColumn = 0.dp
        var previousTable = 0.dp
        (10..120).forEach { widest ->
            val column = StatsColumns.column(StatsColumns.COUNT_DRAWN, widest.dp)
            val table = StatsColumns.tableWidth(272.dp, StatsColumns.NAME_MIN, column, StatsColumns.RATE_DRAWN)

            assertTrue(column >= previousColumn, "на содержимом $widest dp колонка стала уже")
            assertTrue(table >= previousTable, "на содержимом $widest dp таблица стала уже")
            previousColumn = column
            previousTable = table
        }
    }

    private fun assertDp(expected: Float, actual: Dp, hint: String = "") {
        assertTrue(
            abs(actual.value - expected) < 0.05f,
            "ожидалось $expected dp, получено ${actual.value} dp $hint",
        )
    }

    /**
     * **Шапка листа игрока стоит над своими числами.**
     *
     * Пока «партий» тянулось весом, оно прижималось к левому краю — вставало над столбцом
     * фракций, а числа партий шли под словом «побед». Шапка и строка обязаны иметь одну
     * разметку: те же ширины, тот же порядок, то же выравнивание по правому краю.
     * Разница видна только в вызове.
     */
    @Test
    fun `шапка листа игрока размечена так же, как его строка`() {
        val source = AppSourceTree
            .file("app/src/main/kotlin/me/strlnkv/mafia/app/stats/StatsScreen.kt")
            .readText()
        val table = source.substringAfter("private fun FactionTable(")

        assertFalse(
            """Text(text = stringResource(R.string.stats_column_games), style = MafiaType.micro, color = colors.textInert, modifier = Modifier.weight(1f))"""
                in table,
            "заголовок «партий» снова тянется весом и встаёт над колонкой фракций",
        )
        // Шесть: три числа строки, два заголовка над ними и ширина «доли», которая
        // накрывает столбец процента вместе с полоской.
        assertEquals(
            6,
            Regex("FIGURE_COL").findAll(table).count(),
            "колонки шапки и строки разъехались",
        )
        assertEquals(
            6,
            Regex("textAlign = TextAlign.End").findAll(table).count(),
            "числа и заголовки листа выравниваются по правому краю — иначе столбец не читается сверху вниз",
        )
    }
}
