package me.strlnkv.mafia.app.main

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.common.MafiaButtonSize
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.app.theme.TypeMetrics

/**
 * Главный экран и высота, которой у телефона нет.
 *
 * Проверка пережила смену раскладки: считался столбец из семи кнопок, теперь считается
 * сетка два на три. **Модель поменялась, утверждение осталось то же** — экран обязан
 * помещаться, а если не помещается, обязан сказать это числом, а не обрезать. Столбец
 * не помещался на 320 × 480 с дефицитом 184.8 dp и терял нижнюю кнопку даже на
 * нарисованном 360 × 640; сетка платит высотой за половину ширины и просит вдвое меньше.
 *
 * Считается здесь, а не в экране, намеренно: **экран больше ничего не решает по числу,
 * он прокручивается.** Число нужно затем, чтобы говорить о дефекте вслух.
 *
 * Все числа сняты с самих файлов шрифтов ([TypeMetrics]), а не с оценки по средней ширине
 * знака: разница здесь не косметическая, «Игроки клуба» на 320 dp помещается в строку
 * с запасом в 1.75 dp, и оценка ошиблась бы стороной.
 */
class MainMenuFitTest {

    // ── Слова (Task 19, Stage 3) ────────────────────────────────────────────────
    //
    // `MainMenu` больше не хранит сами слова, только id ресурса — измерять ширину и считать
    // слова здесь можно только настоящим текстом, а resolve ресурса нужен `stringResource`,
    // которого у голого JVM-теста нет. Читается напрямую из `values-ru/`, тем же
    // способом, каким уже читает этот файл `AppIdentityTest`.
    private val RESUME = AppSourceTree.russianString("main_resume")
    private val CLUB = AppSourceTree.russianString("main_club")
    private val ROLES = AppSourceTree.russianString("main_roles")
    private val ARCHIVE = AppSourceTree.russianString("main_archive")
    private val STATS = AppSourceTree.russianString("main_stats")
    private val NEW_GAME = AppSourceTree.russianString("main_new_game")
    private val SETTINGS = AppSourceTree.russianString("main_settings")

    /** То же самое, что [MainMenu.TITLES], но словами, а не ресурсами — см. выше. */
    private val CELL_TITLES = listOf(CLUB, ROLES, ARCHIVE, STATS, NEW_GAME)

    // ── Замер ────────────────────────────────────────────────────────────────────

    /**
     * Заголовок сел со ступени `result` на `cue`: 44 sp занимали 52.8 dp и перерастали слот
     * шапки, который делят с настройками, ещё до того, как ведущий тронет системный шрифт.
     * 34 sp занимают 40.8 — в слот 48 они помещаются, и помещаются с воздухом.
     */
    @Test
    fun `заголовок помещается в слот шапки, а прежний не помещался`() {
        assertDp(40.8f, TypeMetrics.lineHeight(MainMenu.TITLE), "«Мафия» 34 sp Golos 600")
        assertTrue(TypeMetrics.lineHeight(MainMenu.TITLE) < MainMenu.HEADER, "заголовок перерос слот шапки")
        assertDp(21f, TypeMetrics.lineHeight(MainMenu.LABEL), "подпись клетки 15 sp")
    }

    /**
     * Самая длинная подпись — «Продолжить партию», и она **не помещается в клетку ни на одной
     * ширине**: даже на телефоне владельца ей нужно 151.3 dp при 156.8 доступных, а на 360
     * доступно 123. Это не дефект: клетка нарисована под две строки, и 96 dp у неё ровно
     * на две.
     */
    @Test
    fun `самая длинная подпись меряется, а не прикидывается`() {
        assertDp(151.3f, TypeMetrics.width(RESUME, MainMenu.LABEL), "«Продолжить партию» 15 sp Golos")
        assertDp(101.3f, TypeMetrics.width(CLUB, MainMenu.LABEL), "«Игроки клуба»")
        assertDp(84.3f, TypeMetrics.width(STATS, MainMenu.LABEL), "«Статистика»")

        assertDp(123f, labelWidth(360.dp), "подписи в клетке на 360 dp остаётся 123")
        assertDp(103f, labelWidth(320.dp), "на 320 dp — 103")
    }

    /**
     * Клетка на 360 dp — 151 × 96, ровно числа раздела 4 [[2026-08-30-visual-system]]. Ширина считается по ритму, а не берётся
     * константой: 151 это то, что осталось от 360 после полей 24 и промежутка 10, поделённое
     * пополам.
     */
    @Test
    fun `клетка на 360 dp выходит 151 на 96`() {
        assertDp(151f, cellWidth(360.dp), "ширина клетки")
        assertDp(96f, cellHeight(CLUB, 360.dp, 1f), "рост клетки в покое")
        assertDp(96f, cellHeight(RESUME, 360.dp, 1f), "две строки подписи ровно занимают 96")
    }

    /**
     * **96 — это сумма содержимого, а не назначенный квадрат.**
     *
     * Пол клетки считается по самому высокому, что в ней бывает: поля 13 сверху и снизу,
     * рисунок 20, воздух 8 и подпись. Одна строка просит 75, две — ровно 96, три — 117.
     * Совпадение двух строк с полом не случайность и не подгон: две строки и есть то,
     * во что встаёт самая длинная подпись набора на нарисованной ширине, и клетка нарисована
     * под неё.
     *
     * **Сорок восемь здесь нижняя граница счёта, а не ответ.** Цель касания клетка перекрывает
     * вдвое ([[buttons-and-shapes#The touch target is reserved outside the outline]]), и это не делает 48 её высотой: высоту задаёт содержимое.
     */
    @Test
    fun `пол клетки — сумма её содержимого`() {
        val frame = MainMenu.CELL_PAD_V * 2 + MainMenu.GLYPH + MainMenu.GLYPH_GAP
        val line = TypeMetrics.lineHeight(MainMenu.LABEL)

        assertDp(54f, frame, "поля, рисунок и воздух")
        assertDp(75f, frame + line, "одна строка подписи")
        assertDp(96f, frame + line * 2, "две строки")
        assertDp(117f, frame + line * 3, "три строки")

        assertEquals(MainMenu.CELL_MIN, frame + line * 2, "пол клетки разошёлся с суммой её содержимого")
        assertTrue(MainMenu.CELL_MIN > MafiaButtonSize.TOUCH, "48 — нижняя граница счёта, а не высота клетки")
    }

    /**
     * **Три строки подписи клетку растят, а не обрезаются.** Проверка нужна затем, что 96 dp
     * держат ровно две: 26 полей, 20 рисунка, 8 воздуха и 42 текста дают в точности 96,
     * и третья строка обязана уйти в рост.
     */
    @Test
    fun `третья строка растит клетку`() {
        assertEquals(3, rows(RESUME, MainMenu.LABEL, labelWidth(360.dp), 1.6f))
        assertDp(117f, cellHeight(RESUME, 360.dp, 1f, forcedRows = 3), "клетка под три строки")
        assertTrue(cellHeight(RESUME, 360.dp, 1f, forcedRows = 3) > MainMenu.CELL_MIN)
    }

    // ── Что просит экран ─────────────────────────────────────────────────────────

    /**
     * Сетка при системном масштабе 1.0 просит 308 dp **на любой ширине от 320**: подпись,
     * переехавшая в две строки, укладывается в те же 96, потому что 96 и есть 26 полей,
     * 20 рисунка, 8 воздуха и две строки по 21. Экран целиком просит 440 — 60 сверху,
     * 48 шапки, 308 сетки, 24 снизу.
     *
     * **На 280 dp сетка просит 329**, и это не исключение из правила, а само правило:
     * «Продолжить партию» перестаёт помещаться в две строки, нижняя строка вырастает
     * до 117, и сетка растёт вместе с ней вместо того, чтобы срезать подпись.
     */
    @Test
    fun `сетка просит 308 dp от 320 и выше, а экран 440`() {
        listOf(320, 360, 393, 411, 480).forEach { width ->
            assertDp(308f, gridHeight(width.dp, resumable = true), "сетка на $width dp")
        }
        assertDp(440f, required(360.dp, resumable = true), "экран целиком")

        assertDp(329f, gridHeight(280.dp, resumable = true), "сетка на 280 dp")
        assertEquals(3, rows(RESUME, MainMenu.LABEL, labelWidth(280.dp), 1f), "и вот почему")
    }

    /**
     * **320 × 480 — телефон, на котором пропадали две нижние кнопки.** Столбцу не хватало
     * 184.8 dp: столько не отдать ни отступами, ни кеглем. Сетке не хватает 32 при трёх
     * кнопках навигации и 8 при жестах.
     *
     * Дефицит остался, и это честнее нуля: 480 dp высоты — телефон, на котором не помещается
     * почти ничего, и подгонять под него отступы значило бы разредить экран у всех остальных.
     * Число названо, экран прокручивается, клетки не пропадают.
     */
    @Test
    fun `на 320 x 480 сетка не помещается, но дефицит стал 32 вместо 184,8`() {
        val threeButtons = 480.dp - STATUS_BAR - THREE_BUTTON_NAV
        val gestures = 480.dp - STATUS_BAR - GESTURE_NAV

        assertDp(408f, threeButtons, "экран за вычетом статуса и трёх кнопок")
        assertDp(32f, required(320.dp, resumable = true) - threeButtons, "дефицит при трёх кнопках")
        assertDp(8f, required(320.dp, resumable = true) - gestures, "дефицит при жестах")
    }

    /**
     * **Нарисованный 360 × 640 сетку помещает, а столбец не помещал.** Ровно этот телефон
     * терял нижнюю кнопку с дефицитом 24.8 dp: дефект жил не на краю ассортимента. Теперь
     * у него 128 dp запаса.
     */
    @Test
    fun `нарисованный 360 x 640 с тремя кнопками сетку помещает`() {
        val usable = 640.dp - STATUS_BAR - THREE_BUTTON_NAV
        assertDp(568f, usable)
        assertTrue(required(360.dp, resumable = true) < usable, "сетка обязана помещаться здесь")
        assertDp(128f, usable - required(360.dp, resumable = true), "запас")
    }

    /**
     * Телефон владельца — 427.6 × 931.8 dp при системном масштабе 0.9. Это и есть приёмка:
     * правка не должна делать прокрутку там, где её видно, и обязана оставить сетку по центру.
     */
    @Test
    fun `на телефоне владельца экран помещается и сетка остаётся по центру`() {
        val usable = 931.8.dp - STATUS_BAR - GESTURE_NAV
        val asked = required(427.6.dp, resumable = true, fontScale = 0.9f)

        assertDp(440f, asked, "экран при масштабе 0.9")
        assertTrue(asked < usable, "на этом телефоне прокрутки быть не должно")
        assertDp(443.8f, usable - asked, "запас")
    }

    // ── Монотонность ─────────────────────────────────────────────────────────────

    /**
     * Уже экран — сетка не ниже. Проверка ловит «починку» подгонкой под одну ширину:
     * подпись, переехавшая на строку ниже, растит клетку, а не исчезает.
     */
    @Test
    fun `уже экран — сетка никогда не ниже`() {
        listOf(1f, 1.15f, 1.3f, 1.5f, 2f).forEach { scale ->
            var previous = 0.dp
            (480 downTo 280).forEach { width ->
                val asked = required(width.dp, resumable = true, fontScale = scale)
                assertTrue(
                    asked >= previous,
                    "на $width dp при масштабе $scale экран стал ниже, чем на ${width + 1}",
                )
                previous = asked
            }
        }
    }

    /** Крупнее системный шрифт — экран не ниже. Ни на одной ширине. */
    @Test
    fun `крупнее шрифт — экран никогда не ниже`() {
        listOf(320, 360, 393, 411, 480).forEach { width ->
            var previous = 0.dp
            var scale = 0.85f
            while (scale <= 2.0f) {
                val asked = required(width.dp, resumable = true, fontScale = scale)
                assertTrue(asked >= previous, "на $width dp масштаб $scale дал экран ниже предыдущего")
                previous = asked
                scale += 0.05f
            }
        }
    }

    /**
     * **Продолжение больше не стоит высоты, и в этом весь смысл перекладки.** В столбце
     * седьмая кнопка добавляла свои 68 dp; в сетке она делит строку с «Новой партией»,
     * а когда её нет, строку занимает одна клетка во всю ширину — и подпись в ней
     * переносится реже, а не чаще.
     */
    @Test
    fun `пустое состояние никогда не выше полного`() {
        listOf(280, 320, 360, 427).forEach { width ->
            listOf(1f, 1.3f, 1.6f, 2f).forEach { scale ->
                assertTrue(
                    required(width.dp, resumable = false, fontScale = scale) <=
                        required(width.dp, resumable = true, fontScale = scale),
                    "на $width dp при масштабе $scale экран без продолжения оказался выше",
                )
            }
        }
    }

    /**
     * Ровно тот масштаб, на котором «Продолжить партию» перестаёт помещаться в две строки
     * на узком телефоне. Число здесь не цель, а замер: важно, что порог существует и что
     * за ним клетка растёт, а не обрезается.
     */
    @Test
    fun `на 320 dp подпись переезжает в три строки на масштабе 1,12`() {
        assertEquals(2, rows(RESUME, MainMenu.LABEL, labelWidth(320.dp), 1.11f))
        assertEquals(3, rows(RESUME, MainMenu.LABEL, labelWidth(320.dp), 1.12f))

        assertDp(100.6f, cellHeight(RESUME, 320.dp, 1.11f))
        assertDp(124.6f, cellHeight(RESUME, 320.dp, 1.12f))
    }

    // ── Экран действительно тот, который посчитали ───────────────────────────────

    /**
     * Числа выше говорят, что экран местами не помещается; то, что он при этом **не теряется
     * молча**, стоит в самом экране. Проверяется исходный текст: на скриншоте одного телефона
     * экран без прокрутки выглядит ровно как экран с прокруткой.
     */
    @Test
    fun `экран прокручивается, а не обрезает содержимое`() {
        assertTrue(
            "verticalScroll(rememberScrollState())" in code,
            "прокрутка из главного экрана пропала — содержимое снова уедет молча",
        )
        assertTrue("heightIn(min = viewport)" in code, "экран перестал держать высоту окна")
    }

    /**
     * Воздух берётся из ритма, а не из раскладки: раскладка спрашивает [MainMenu.topAir]
     * и [MainMenu.bottomAir], и потому свойство «название не двигается» держится числом,
     * а не аккуратностью вёрстки.
     */
    @Test
    fun `воздух берётся из ритма`() {
        assertTrue("MainMenu.topAir(viewport, hasCard)" in code, "верхний воздух считается мимо ритма")
        assertTrue("MainMenu.bottomAir(viewport, hasCard)" in code, "нижний воздух считается мимо ритма")
    }


    /**
     * **Ряд ровный, пока равной доли хватает самой длинной подписи, и по нужде, когда нет.**
     *
     * Замер: на 360 dp равная доля даёт кнопке 72, «Статистика» просит 63.1 — до контура
     * остаётся 4.5 dp, и первый же щелчок системного шрифта уводит подпись за край.
     * На 320 dp доля 62, и подпись не влезает уже при масштабе 1.0.
     *
     * Уступка выбрана та, что дешевле: разная ширина плиток видна, но она честная —
     * кнопка шире там, где слово длиннее. Обрезка была бы дешевле на вид и запрещена ([[the-game-screens-on-any-phone#Nothing is clipped in silence]]).
     */
    @Test
    fun `мелкий ряд ровный, пока хватает, и по нужде, когда нет`() {
        assertTrue("smallRowEven(cell, labels.max())" in code, "ряд перестал спрашивать замер")
        assertTrue("smallCellNeed(labels[index])" in code, "ряд по нужде считает не по нужде")
        assertTrue(
            "height(MainMenu.SMALL_ROW)" in code,
            "мелкий ряд перестал держать свою высоту — подпись в две строки растянет его молча",
        )

        // Ступени считаются числом, а не описываются словами: на широком экране ряд ровный,
        // на узком — нет, и обе половины обязаны быть верны, иначе лестницы просто нет.
        val widest = TypeMetrics.width(STATS, MainMenu.SMALL_LABEL, 1f)
        assertFalse(
            smallRowEven(cell(360.dp), widest),
            "на 360 dp ряд снова считается ровным, а подпись там подходит к контуру вплотную",
        )
        // Лестница обязана иметь обе ступени: ряд, который «по нужде» всегда, — это
        // не лестница, а одна раскладка, и ровный ряд макета тогда недостижим.
        assertTrue(
            smallRowEven(cell(600.dp), widest),
            "ровная ступень недостижима ни на одной ширине — лестницы нет",
        )
    }

    /** Равная доля ряда на экране шириной [screen]. */
    private fun cell(screen: Dp): Dp =
        (screen - MainMenu.SIDE_PAD * 2 - MainMenu.SMALL_GAP * 3) / 4

    /**
     * **У подписи есть поле, и рост кнопки считается по содержимому.**
     *
     * Замечание владельца: «кнопки слишком мелкие, текст с глифом касается контура».
     * Внутри стоят рисунок 24, зазор 6 и подпись 14 — сорок четыре dp, — и на прежних
     * шестидесяти четырёх воздуха оставалось по десять сверху и снизу, вдвое меньше
     * самого содержимого.
     */
    @Test
    fun `в мелкой кнопке есть поля, и рост считается по содержимому`() {
        val content = MainMenu.SMALL_GLYPH + MainMenu.SMALL_INNER_GAP + MainMenu.SMALL_LABEL.lineHeight.value.dp
        val air = MainMenu.SMALL_ROW - content

        assertTrue(air >= content / 2, "воздуха в кнопке $air при содержимом $content — тесно")
        assertTrue("padding(horizontal = MainMenu.SMALL_PAD)" in code, "подпись снова упирается в контур")
        assertTrue("size = MainMenu.SMALL_GLYPH" in code, "рисунок мелкой кнопки перестал быть своего размера")
    }


    /**
     * Список подписей в [MainMenu] обязан оставаться тем же списком, что рисует экран:
     * по нему считается высота, и клетка, заведённая мимо него, вернула бы тот же дефект
     * в тишине.
     */
    @Test
    fun `подписи мелкого ряда экрану известны`() {
        // Task 19, Stage 3: имена стали `<area>_<what>Res`, а не самим словом, но проверка
        // всё так же смотрит в исходный текст, а не в значение — она про то, что экран знает
        // о нужном ключе, а не про то, что этот ключ сейчас говорит.
        listOf("clubShortRes", "rolesRes", "archiveShortRes", "statsRes").forEach { const ->
            assertTrue("MainMenu." + const in code, "подпись " + const + " экрану неизвестна")
        }
        // Кнопки рисуются циклом по списку, а не четырьмя вызовами подряд: ряд считает
        // ширины замером, и список — единственное место, где их четыре.
        assertEquals(
            4,
            Regex("Triple\\(stringResource\\(MainMenu\\.").findAll(code).count(),
            "справочников в мелком ряду стало не четыре",
        )
    }



    /**
     * **Залитая клетка — одна на экран, и в обоих состояниях.** `ButtonRegistryTest` считает
     * залитые по вызовам `MafiaButton`, а клетка сетки кнопкой лесенки не стала — значит,
     * главный экран выпал бы из-под того правила целиком. Считается здесь: два `filled = true`
     * в файле, и оба в разных ветках одного `if`.
     */
    @Test
    fun `заливка на экране ровно одна`() {
        // Заливок в файле две — карточка продолжения и «Новая партия», — но стоят они
        // в разных ветках одного `if (hasCard)`, и одновременно на экране их не бывает.
        assertEquals(
            1,
            Regex("background\\(colors\\.text").findAll(code).count(),
            "залитых поверхностей в файле не одна",
        )
        assertTrue(
            code.indexOf("if (hasCard) {") < code.indexOf("MafiaOutlinedButton("),
            "«Новая партия» уходит в контур не в ветке с карточкой",
        )
        assertTrue(
            "MafiaButton(" in code && "MafiaOutlinedButton(" in code,
            "«Новая партия» перестала менять вид по состоянию",
        )
    }


    /**
     * **Настройки в сетке не живут.** Шестая клетка отдана действию, а настройки уехали
     * в шапку; вернувшись в сетку, они снова отняли бы место у «Продолжить партию».
     */
    @Test
    fun `настройки стоят внизу отдельной строкой`() {
        assertTrue(MainMenu.settingsRes !in MainMenu.TITLES, "настройки вернулись в список клеток")
        assertTrue("SettingsRow" in code, "строки настроек внизу нет")
        assertTrue(
            "MainHeader" !in code,
            "круг настроек вернулся в шапку — это второй вход в то же место",
        )
    }


    /**
     * Подписи клеток держатся в двух словах, как все подписи приложения ([[how-the-words-are-chosen#A caption does not retell its screen]]).
     * Считается здесь потому, что `ButtonLabelTest` разбирает вызовы кнопок, а клетка сетки кнопкой не является:
     * без этой проверки правило перестало бы касаться главного экрана молча.
     */
    @Test
    fun `подпись клетки держится в двух словах`() {
        (CELL_TITLES + RESUME + SETTINGS).forEach { title ->
            val words = title.split(' ').count { word -> word.any { it.isLetter() } }
            assertTrue(words <= 2, "подпись «$title» в $words слова, а подписи держатся в двух")
        }
    }

    // ── Арифметика ритма ─────────────────────────────────────────────────────────

    /**
     * Высота экрана при ширине [width] и системном масштабе [fontScale].
     *
     * Считается здесь, а не в приложении, потому что приложению это число больше не нужно:
     * оно прокручивается при любом. Проверке нужно — чтобы говорить о дефекте числом.
     */
    private fun required(width: Dp, resumable: Boolean, fontScale: Float = 1f): Dp =
        MainMenu.TOP_PAD +
            maxOf(MainMenu.HEADER, TypeMetrics.lineHeight(MainMenu.TITLE, fontScale)) +
            gridHeight(width, resumable, fontScale) +
            GRID_BOTTOM_PAD

    /** Высота сетки: три строки клеток и два промежутка между ними. */
    private fun gridHeight(width: Dp, resumable: Boolean, fontScale: Float = 1f): Dp {
        val rows = rowsOf(resumable)
        val heights = rows.map { row ->
            row.map { title ->
                val cell = if (row.size == 1) fullWidth(width) else cellWidth(width)
                cellHeight(title, width, fontScale, cellWidth = cell)
            }.max()
        }
        return heights.fold(0.dp) { sum, height -> sum + height } + MainMenu.GAP * (rows.size - 1)
    }

    /**
     * Строки сетки сверху вниз. Порядок тот же, что в экране: справочники в двух верхних,
     * действия в нижней. Продолжать нечего — нижняя строка становится одной клеткой
     * во всю ширину, а не мёртвой парой.
     */
    private fun rowsOf(resumable: Boolean): List<List<String>> = listOf(
        listOf(CLUB, ROLES),
        listOf(ARCHIVE, STATS),
        if (resumable) listOf(NEW_GAME, RESUME) else listOf(NEW_GAME),
    )

    /**
     * Рост клетки: [MainMenu.CELL_MIN] — пол, а не ответ. Выше него клетку поднимает текст:
     * поля, рисунок, воздух и столько строк подписи, сколько влезло в ширину.
     */
    private fun cellHeight(
        title: String,
        width: Dp,
        fontScale: Float,
        cellWidth: Dp = cellWidth(width),
        forcedRows: Int? = null,
    ): Dp {
        val lines = forcedRows
            ?: rows(title, MainMenu.LABEL, cellWidth - MainMenu.CELL_PAD_H * 2, fontScale)
        val content = MainMenu.CELL_PAD_V * 2 +
            MainMenu.GLYPH +
            MainMenu.GLYPH_GAP +
            TypeMetrics.lineHeight(MainMenu.LABEL, fontScale) * lines
        return maxOf(MainMenu.CELL_MIN, content)
    }

    /** Ширина клетки: от экрана отнимаются поля и промежуток, остаток пополам. */
    private fun cellWidth(screen: Dp): Dp =
        (screen - MainMenu.SIDE_PAD * 2 - MainMenu.GAP) / MainMenu.COLUMNS

    /** Клетка во всю строку — «Новая партия», когда продолжать нечего. */
    private fun fullWidth(screen: Dp): Dp = screen - MainMenu.SIDE_PAD * 2

    /** Сколько остаётся подписи внутри клетки. Контур ширины не занимает: он рисуется поверх. */
    private fun labelWidth(screen: Dp): Dp = cellWidth(screen) - MainMenu.CELL_PAD_H * 2

    /**
     * Во сколько строк встанет [text]. Перенос жадный и по словам — тот же, что у `Text`;
     * слово, которое само не влезает в строку, рвётся, а не пропадает.
     */
    private fun rows(text: String, style: TextStyle, available: Dp, fontScale: Float): Int {
        var rows = 1
        var line = ""
        text.split(' ').filter { it.isNotEmpty() }.forEach { word ->
            val candidate = if (line.isEmpty()) word else "$line $word"
            when {
                TypeMetrics.width(candidate, style, fontScale) <= available -> line = candidate
                else -> {
                    if (line.isNotEmpty()) rows++
                    line = word
                    var alone = TypeMetrics.width(word, style, fontScale)
                    while (alone > available) {
                        rows++
                        alone -= available
                    }
                }
            }
        }
        return rows
    }

    /** Полосы системы: статус около 24, жесты около 24, три кнопки около 48 (цифры теста; [[the-system-bars#The navigation mode is measured, not assumed]]). */
    private val STATUS_BAR = 24.dp
    private val GESTURE_NAV = 24.dp
    private val THREE_BUTTON_NAV = 48.dp

    /**
     * Нижнее поле **снятой сетки**, а не живого экрана.
     *
     * Проверки выше документируют дефект раскладки 2 × 3, которой на главном больше нет:
     * они считают, сколько та сетка просила и сколько ей не хватало. Числа в них
     * исторические, и брать слагаемое у живого `MainMenu.BOTTOM_PAD` нельзя — поле
     * текущего экрана меняется по своим доводам (его подняли, чтобы блок кнопок попадал
     * под большой палец), и от каждой такой правки падал бы замер снятой сетки.
     */
    private val GRID_BOTTOM_PAD: Dp = 24.dp

    private fun assertDp(expected: Float, actual: Dp, hint: String = "") {
        assertTrue(
            abs(actual.value - expected) < 0.5f,
            "ожидалось $expected dp, получено ${actual.value} dp $hint",
        )
    }

    /**
     * Исходный текст экрана **без комментариев**.
     *
     * Разница не косметическая: проверка «прокрутка на месте» искала слово `verticalScroll`
     * во всём файле, и удаление самого вызова её не роняло — слово оставалось в строке
     * импорта. То же и с `IntrinsicSize.Min`, о котором говорит KDoc клетки. Проверка,
     * читающая объяснение вместо кода, зелена ровно тогда, когда объяснение ещё не поправили.
     */
    private val code: String by lazy { withoutComments(mainScreen.readText()) }

    /** Комментарии долой, литералы целы: `//` внутри строки — не комментарий. */
    private fun withoutComments(text: String): String {
        val out = StringBuilder()
        var i = 0
        while (i < text.length) {
            when {
                text.startsWith("//", i) -> while (i < text.length && text[i] != '\n') i++
                text.startsWith("/*", i) ->
                    i = text.indexOf("*/", i + 2).takeIf { it >= 0 }?.plus(2) ?: text.length

                text[i] == '"' -> {
                    out.append(text[i])
                    i++
                    while (i < text.length && text[i] != '"' && text[i] != '\n') {
                        out.append(text[i])
                        i += if (text[i] == '\\') 2 else 1
                    }
                    if (i < text.length) {
                        out.append(text[i])
                        i++
                    }
                }

                else -> {
                    out.append(text[i])
                    i++
                }
            }
        }
        return out.toString()
    }

    private val mainScreen: File = run {
        AppSourceTree.file(PATH).also {
            assertTrue(it.isFile, "не найден $PATH — проверка смотрит в пустоту")
        }
    }

    private companion object {
        const val PATH = "app/src/main/kotlin/me/strlnkv/mafia/app/main/MainScreen.kt"
    }

    // ── Воздух вместо сетки ──────────────────────────────────────────────────────

    /**
     * Верхний воздух капнут, и потому **название не двигается**, когда появляется
     * карточка продолжения. Съедается только нижний воздух: действие и мелкий ряд
     * прижаты к низу, карточка растёт вверх.
     *
     * До разбора экран перестраивал под пальцем именно главную кнопку — строка из одной
     * клетки во всю ширину становилась двумя, и «Новая партия» уезжала вдвое.
     */
    @Test
    fun `название стоит на одном месте с карточкой и без неё`() {
        val viewport = 754.dp
        assertEquals(
            MainMenu.topAir(viewport, card = false),
            MainMenu.topAir(viewport, card = true),
            "название переехало при появлении карточки",
        )
    }

    /** Карточку принимает нижний воздух — весь остаток, и только он. */
    @Test
    fun `карточку принимает нижний воздух`() {
        val viewport = 754.dp
        val without = MainMenu.bottomAir(viewport, card = false)
        val with = MainMenu.bottomAir(viewport, card = true)
        assertDp(
            (MainMenu.CARD + MainMenu.CARD_GAP).value,
            without - with,
            "нижний воздух сел не на высоту карточки",
        )
    }

    /** На низком экране до потолка не достать, и доля не даёт воздуху уйти в минус. */
    @Test
    fun `на низком экране верхний воздух ужимается`() {
        assertTrue(
            MainMenu.topAir(432.dp, card = false) < MainMenu.TOP_AIR_CAP,
            "на 432 dp верхний воздух упёрся в потолок",
        )
        assertTrue(MainMenu.topAir(300.dp, card = true) >= 0.dp, "воздух ушёл в минус")
    }

    /**
     * **Кнопка занимает рост ряда, а не рост своего содержимого.**
     *
     * `weight` в `Row` задаёт ширину; по высоте `Row` детей не растягивает. Пока
     * `fillMaxHeight` не стоял, кнопка брала рост по содержимому — рисунок, зазор,
     * подпись, около пятидесяти dp, — а ряд честно стоял в свои 96 и пустовал снизу.
     * Число [MainMenu.SMALL_ROW] при этом ни на что не влияло: 64, 76 и 96 давали
     * на экране одно и то же.
     *
     * Замер на телефоне владельца (476 dpi): контур кнопки 149 px = 50.1 dp при
     * заявленных 96; «Новая партия» рядом — 167 px = 56.1 dp, ровно своя ступень.
     * Одна из двух кнопок слушалась числа, другая нет, и увидеть это можно было
     * только по пикселям кадра.
     */
    @Test
    fun `мелкая кнопка тянется на высоту ряда`() {
        val экран = AppSourceTree
            .file("app/src/main/kotlin/me/strlnkv/mafia/app/main/MainScreen.kt")
            .readText()
        val ряд = экран.substringAfter("private fun SmallRow(").substringBefore("\n}")

        assertTrue(ряд.isNotEmpty(), "не нашёлся ряд мелких кнопок — проверка смотрит в пустоту")
        assertTrue(
            "fillMaxHeight()" in ряд,
            "кнопка снова берёт рост по содержимому, и SMALL_ROW ни на что не влияет",
        )
        assertTrue(
            "height(MainMenu.SMALL_ROW)" in ряд,
            "ряд перестал задавать рост числом — тянуться кнопке стало не на что",
        )
    }


    /**
     * **Заголовок стоит по центру, а нижний блок поднят над краем.**
     *
     * Оба — решения владельца, и оба видны только на кадре: по вертикали заголовок
     * не сдвинулся ни на dp, а блок кнопок поднялся ровно на разницу полей.
     *
     * Проверка держит числом то, что иначе держалось бы памятью: поле снизу больше
     * поля сверху у боковых краёв, потому что большой палец достаёт нижнюю треть,
     * а не нижний край.
     */
    @Test
    fun `нижний блок поднят, а заголовок выровнен по центру`() {
        assertTrue(
            MainMenu.BOTTOM_PAD >= MainMenu.SIDE_PAD * 2,
            "нижнее поле ${MainMenu.BOTTOM_PAD} снова прижимает блок к краю экрана",
        )
        assertDp(MainMenu.SMALL_ROW.value - MainMenu.SMALL_GLYPH.value - 4f, MainMenu.BOTTOM_PAD,
            "подъём перестал читаться как «на кнопку выше»")

        val заголовок = AppSourceTree
            .file("app/src/main/kotlin/me/strlnkv/mafia/app/main/MainScreen.kt")
            .readText()
            .substringAfter("private fun MainTitle()")
            .substringBefore("\n}")

        assertTrue("Alignment.CenterHorizontally" in заголовок, "имя приложения снова прижато к левому полю")
        assertTrue("TextAlign.Center" in заголовок, "перенос имени лёг бы влево, а не по центру")
        assertTrue(
            "heightIn(min = MainMenu.TITLE_BLOCK)" in заголовок,
            "высота блока заголовка перестала держаться — ритм экрана поедет",
        )
    }

}