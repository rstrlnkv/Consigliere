package me.strlnkv.mafia.app.common

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.theme.Golos
import me.strlnkv.mafia.app.theme.MafiaPalette
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.app.theme.PlexMono
import me.strlnkv.mafia.app.theme.TypeMetrics
import me.strlnkv.mafia.engine.SeatNo

/**
 * Плитка места — единственный компонент, который нельзя купить у Material, и единственный,
 * который ведущий читает боковым зрением в темноте. Проверяется здесь не то, как она
 * выглядит, а то, **чем состояния отличаются друг от друга**: на скриншоте разница между
 * `textInert` и `textDim` не видна, а за столом она означает разницу между трупом и живым.
 */
class SeatGridTest {

    private val colors = MafiaPalette

    private fun tile(
        dead: Boolean = false,
        eligible: Boolean = true,
        selected: Boolean = false,
    ) = SeatTile(seatNo = SeatNo(7), name = "Глеб", dead = dead, eligible = eligible, selected = selected)

    private fun ink(
        dead: Boolean = false,
        eligible: Boolean = true,
        selected: Boolean = false,
    ) = seatTileInk(seatState(tile(dead, eligible, selected)), colors)

    private fun assertDp(expected: Float, actual: Dp, hint: String = "") {
        assertTrue(
            abs(actual.value - expected) < 0.5f,
            "ожидалось ${expected} dp, получено ${actual.value} dp $hint",
        )
    }

    // ── Недопустимая цель против мёртвой ─────────────────────────────────────────

    /**
     * Дефект, ради которого писался этот файл: `hole = dead || !eligible` схлопывал два
     * разных состояния в одно, и живой игрок, недоступный на этом шаге, был нарисован
     * контрастом трупа. Пометка смерти его отличала — но она была единственным отличием,
     * а одной пометки на периферии мало: форма выше цвета, но не выше двух каналов ([[the-seat-tile#A seat tile's states are dealt by peripheral legibility]]).
     */
    @Test
    fun `недопустимая цель не покрашена как мёртвая`() {
        val blocked = ink(eligible = false)
        val dead = ink(dead = true)

        assertNotEquals(dead.number, blocked.number, "цифра недопустимой цели не должна быть цифрой трупа")
        assertNotEquals(dead.name, blocked.name, "имя недопустимой цели не должно быть именем трупа")
        assertNotEquals(dead.border, blocked.border, "граница — второй по силе канал, и она обязана их разводить")
    }

    /**
     * `textInert` (2.77:1) зарезервирован за неприкасаемым. Недопустимая цель — живой
     * человек, который через шаг снова станет доступен, и ниже `textDim` (6.4:1) он
     * опускаться не имеет права ([[light-colour-and-type#Inert is only for what cannot be touched]]).
     */
    @Test
    fun `textInert достаётся только мёртвому`() {
        for (state in SeatState.entries) {
            val ink = seatTileInk(state, colors)
            if (state == SeatState.DEAD) {
                assertEquals(colors.textInert, ink.number)
                assertEquals(colors.textInert, ink.name)
            } else {
                assertNotEquals(colors.textInert, ink.number, "$state носит цвет трупа на цифре")
                assertNotEquals(colors.textInert, ink.name, "$state носит цвет трупа на имени")
            }
        }
    }

    @Test
    fun `недопустимая цель остаётся на месте — с границей и на textDim`() {
        val blocked = ink(eligible = false)

        assertEquals(colors.textDim, blocked.number)
        assertEquals(colors.textDim, blocked.name)
        assertEquals(colors.hairline, blocked.border, "outlineVariant: место на столе, а не дыра")
        assertFalse(blocked.skull, "череп — знак смерти, а не недоступности")
        assertFalse(blocked.tappable)
    }

    @Test
    fun `у мёртвого снята граница и погашен значок`() {
        val dead = ink(dead = true)

        assertNull(dead.border)
        assertTrue(dead.skull)
        assertFalse(dead.glyph)
        assertFalse(dead.tappable)
    }

    /**
     * Знак фракции покойной плитке не рисуют — угол занят черепом. Раскрывать сторону
     * умершего это не запрещает: на открытом столе (доска, разбор ночи, конец партии)
     * фракцию несёт сам череп, и без этого выходило, что раскрыты только живые. Там,
     * где фракция месту не передана вовсе, череп остаётся `textInert`.
     *
     * Разница видна только в вызове.
     */
    @Test
    fun `череп покойной плитки красится фракцией, когда она известна`() {
        val source = AppSourceTree.file("app/src/main/kotlin/me/strlnkv/mafia/app/common/SeatGrid.kt").readText()
        val call = source.substringAfter("if (ink.skull)").substringBefore("if (tile.actingColor")

        assertTrue("tile.faction?.let { factionColor(it) }" in call, "череп снова одного цвета на всех столах")
        assertTrue("colors.textInert" in call, "череп без фракции потерял свой цвет")
    }

    /** «Значок роли гасится только смертью» (§08 макетов): недопустимая цель его сохраняет. */
    @Test
    fun `значок фракции гасит только смерть`() {
        assertTrue(ink().glyph)
        assertTrue(ink(selected = true).glyph)
        assertTrue(ink(eligible = false).glyph)
        assertFalse(ink(dead = true).glyph)
    }

    // ── Остальные состояния ──────────────────────────────────────────────────────

    /**
     * **Светлота достаётся имени, а не номеру.** Номер дублирует то, что сетка уже сообщает
     * позицией, — порядок построчный и он же порядок рассадки; имя не дублирует ничего.
     * Пока `text` носил номер, самый сильный из оставшихся каналов тратился на известное
     * из координаты плитки.
     */
    @Test
    fun `живое место — граница outline, имя text, номер textDim`() {
        val live = ink()

        assertEquals(colors.border, live.border)
        assertEquals(colors.text, live.name)
        assertEquals(colors.textDim, live.number)
        assertTrue(live.tappable)
    }

    @Test
    fun `выбранное место — полная инверсия`() {
        val chosen = ink(selected = true)

        assertEquals(colors.text, chosen.fill)
        assertEquals(colors.ground, chosen.name)
        assertEquals(colors.ground.copy(alpha = 0.5f), chosen.number, "номер тем же цветом на 50 %")
        assertNull(chosen.border, "инвертированная плитка и есть граница")
    }

    /**
     * Иерархия обязана быть **одна на все состояния**: инверсия меняет цвета, а не то,
     * что на плитке главное. Иначе выбранная плитка читается по другому правилу,
     * чем все соседние.
     */
    @Test
    fun `имя нигде не тусклее номера`() {
        for (state in SeatState.entries) {
            val ink = seatTileInk(state, colors)
            assertTrue(
                ink.name.alpha >= ink.number.alpha,
                "$state: номер не может быть заметнее имени",
            )
        }
    }

    /** Заливка — самый сильный канал, и достаётся она ровно одному состоянию. */
    @Test
    fun `заливку получает только выбранное`() {
        for (state in SeatState.entries) {
            val expected = if (state == SeatState.SELECTED) colors.text else androidx.compose.ui.graphics.Color.Transparent
            assertEquals(expected, seatTileInk(state, colors).fill, "заливка $state")
        }
    }

    // ── Приоритет при столкновении ───────────────────────────────────────────────

    @Test
    fun `мёртвое бьёт всё`() {
        assertEquals(SeatState.DEAD, seatState(tile(dead = true, selected = true)))
        assertEquals(SeatState.DEAD, seatState(tile(dead = true, eligible = false)))
    }

    /** Шагнул назад, цель стала недопустимой — выбор снимается, а не спорит с ней. */
    @Test
    fun `недопустимое бьёт выбранное`() {
        assertEquals(SeatState.INELIGIBLE, seatState(tile(eligible = false, selected = true)))
    }

    /**
     * **Линейка уступает двум состояниям из трёх, и доводы у них разные.**
     *
     * Мёртвому — мёртвый не ходит, линейка сказала бы неправду. Выбранному — плитка
     * инвертирована целиком, и полоска цветом фракции по светлому фону перестаёт читаться
     * полоской.
     *
     * Недопустимой цели — не уступает: «не цель» и «ходит сейчас» — разные вопросы, и несут
     * их разные каналы, тусклое имя и полоска внизу. Прежний приоритет гасил линейку и здесь,
     * и на шаге мафии с запретом стрелять в своих подсветки группы не оставалось ни у кого.
     */
    @Test
    fun `линейка уступает мёртвому и выбранному, но не недопустимой цели`() {
        assertEquals(
            mapOf(
                SeatState.LIVE to true,
                SeatState.INELIGIBLE to true,
                SeatState.SELECTED to false,
                SeatState.DEAD to false,
            ),
            SeatState.entries.associateWith { seatTileInk(it, colors).ruler },
        )
    }

    @Test
    fun `недопустимая цель линейку сохраняет, мёртвый и выбранный — нет`() {
        assertTrue(ink(eligible = false).ruler, "шаг мафии: свои недоступны как цель, но встают")
        assertFalse(ink(dead = true).ruler)
        assertFalse(ink(selected = true).ruler)
        assertTrue(ink().ruler, "иначе запрет исполнился бы, убрав линейку вовсе")
    }

    /**
     * Половина правила, которую нельзя выразить одной плиткой: линейка появляется там, где
     * реплика не определяет место. Считается не размер действующей группы, а число носителей
     * произнесённого слова — «Мафия» носит вся группа, «Доктор» носят оба доктора.
     */
    @Test
    fun `линейку получает слово, у которого носителей больше одного`() {
        assertFalse(actingRulerShown(0))
        assertFalse(actingRulerShown(1), "единственного носителя называет речь, а не подсветка")
        assertTrue(actingRulerShown(2), "двое носят одно слово — словом их уже не развести")
        assertTrue(actingRulerShown(3))
    }

    /**
     * **Линейка рисуется внутри плитки и обрезается её радиусом.** Нарисованная
     * прямоугольником во всю ширину, она выезжает из-под скругления 16 dp двумя углами
     * и читается подчёркиванием под карточкой — случайной полосой, а не состоянием.
     *
     * Проверяется исходный текст, потому что проверять нечего больше: разница между
     * обрезанной и необрезанной линейкой живёт в двух углах по 16 dp и на скриншоте
     * теста не отличается ни от чего.
     */
    @Test
    fun `линейка обрезается формой плитки`() {
        val body = composableBody("ActingRuler")

        // Форма приходит параметром: под пальцем плитка меняет радиус, и линейка обязана
        // ехать вместе с ней. Обрезка по своей собственной константе разошлась бы с плиткой
        // ровно на те 138 мс, что идёт морф, — то есть на каждое нажатие.
        assertTrue("clip(shape)" in body, "линейка обязана обрезаться формой плитки: $body")
        assertTrue(
            "ActingRuler(color = tile.actingColor, shape = shape)" in composableBody("SeatTileView"),
            "плитка перестала отдавать линейке свою форму — под пальцем они разъедутся",
        )
        assertTrue("Alignment.BottomCenter" in body, "и стоять по нижнему краю внутри неё")
        assertTrue(
            "SeatGridMetrics.ACTING_RULER" in body,
            "толщина берётся из метрик, а не пишется числом в вёрстке",
        )
        assertTrue(
            SeatGridMetrics.ACTING_RULER >= 2.dp,
            "линейка ${SeatGridMetrics.ACTING_RULER} — полный пиксель гарантирован от 2 dp",
        )
    }

    /** Вторая половина: кому линейка достаётся, вёрстка не решает — она спрашивает `ink`. */
    @Test
    fun `вёрстка спрашивает про линейку у ink, а не у полей плитки`() {
        val body = composableBody("SeatTileView")

        assertTrue(
            "ink.ruler" in body,
            "приоритет разбирается в seatTileInk; условие в вёрстке — второе место правды",
        )
        assertFalse(
            "actingColor != null && !tile.dead" in body,
            "прежнее условие знало только про смерть и пропускало недопустимую цель",
        )
    }

    /**
     * Тело composable по балансу фигурных скобок: аргумент или ветка, переехавшая
     * на другую строку, обязана остаться в той же функции.
     */
    private fun composableBody(name: String): String {
        val text = seatGridSource.readText()
        // Приёмник у функции может быть (`BoxScope.ActingRuler`), а может не быть.
        val at = Regex("""fun\s+(?:\w+\.)?$name\(""").find(text)?.range?.first ?: -1
        assertTrue(at >= 0, "в SeatGrid.kt нет $name — проверка смотрит в пустоту")
        var i = text.indexOf('{', at)
        var depth = 0
        val start = i
        while (i < text.length) {
            if (text[i] == '{') depth++
            if (text[i] == '}') {
                depth--
                if (depth == 0) break
            }
            i++
        }
        return text.substring(start, i)
    }

    private val seatGridSource: File = run {
        AppSourceTree.file("app/src/main/kotlin/me/strlnkv/mafia/app/common/SeatGrid.kt")
    }

    private val scrollingNameSource: File = run {
        AppSourceTree.file("app/src/main/kotlin/me/strlnkv/mafia/app/common/ScrollingName.kt")
    }

    /** Тест, не нашедший исходника, зелен по той же причине, по какой зелен тест без утверждений. */
    @Test
    fun `проверка правда видит SeatGrid`() {
        assertTrue(seatGridSource.isFile, "не найден SeatGrid.kt из ${System.getProperty("user.dir")}")
        assertTrue(scrollingNameSource.isFile, "не найден ScrollingName.kt — правило имени ищут не там")
    }

    // ── Куда сетка встаёт в отданной ей рамке ────────────────────────────────────

    /**
     * **Сетка прижата к низу рамки** ([[the-game-screens-on-any-phone#The seat grid stands at the bottom, above the buttons]]): плитки стоят над кнопками, потому что большой палец
     * достаёт нижнюю треть экрана не сгибаясь, а перехват телефона в темноте — это выпущенный
     * телефон.
     *
     * Рамка задаёт высоту, но не говорит, где эта высота стоит в остатке, — и не говорил
     * никто: сетка вставала в верх рамки. На мастере ночи это было не видно, потому что там
     * рамка равна росту сетки; там же, где рамкой служит остаток `weight(1f)` — ночь
     * знакомства и голосование, — сетка уезжала под шапку: на 448 × 997 со столом на четыре
     * под ней оставалось 374 dp пустоты.
     *
     * Проверяется текстом исходника, а не арифметикой: «где встала» решает `Alignment`,
     * и посчитать это числом было бы вторым определением того же — тем самым, которое
     * расходится молча. Мутация: вернуть `Alignment.TopCenter` — тест краснеет.
     */
    @Test
    fun `сетка стоит в низу отданной ей рамки, а не в верху`() {
        val code = seatGridSource.readText()
            .replace(Regex("""/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL), " ")
            .lines().joinToString("\n") { it.substringBefore("//") }

        // Только `TopCenter`: `TopStart` и `TopEnd` — это метки внутри плитки, знак фракции
        // и номер места, и к рамке сетки они отношения не имеют.
        assertFalse(
            "Alignment.TopCenter" in code,
            "сетку снова прижали к верху рамки — на экранах с остатком под ней повиснет пустота",
        )
        assertTrue(
            Regex("""\.align\(Alignment\.BottomCenter\)\s*\.width\(plan\.width\)""").containsMatchIn(code),
            "обычная сетка перестала быть прижатой к низу рамки",
        )
        assertTrue(
            Regex("""align\(Alignment\.BottomCenter\)\s*\.fillMaxWidth\(\)\s*\.clipToBounds\(\)""")
                .containsMatchIn(code),
            "сетка в две строки перестала быть прижатой к низу — уступка не вправе двигать стол",
        )
    }

    // ── Череп ────────────────────────────────────────────────────────────────────

    /**
     * Череп мал намеренно — но не настолько, чтобы перестать быть черепом. Рисунок
     * построен на сетке 14 единиц, глазницы в ней радиусом 1.15, штрих 1.1. При 12 dp
     * единица — 0.857 dp, глазница — диаметром 1.97 dp, штрих — 0.94. На mdpi это уже
     * меньше пикселя, и всё же 12 выбраны, а не 16: пометка стоит в углу плитки шириной
     * от 72 dp, и на 16 она начинает спорить с цифрой места за угол. Ниже 12 опускаться
     * нельзя — глазницы сольются с куполом, и останется пятно.
     */
    @Test
    fun `череп не мельче двенадцати`() {
        assertTrue(
            SeatGridMetrics.SKULL >= 12.dp,
            "череп ${SeatGridMetrics.SKULL}: ниже 12 dp глазницы сливаются с куполом",
        )
    }

    /**
     * Смерть — единственное состояние, которое рисует пометку. Проверка стоит здесь,
     * а не только на `DEAD`: недопустимая цель уже однажды была покрашена как труп,
     * и этот файл заведён ровно против такого схлопывания.
     */
    @Test
    fun `череп достаётся только мёртвому`() {
        for (state in SeatState.entries) {
            val ink = seatTileInk(state, colors)
            assertEquals(
                state == SeatState.DEAD,
                ink.skull,
                "$state и череп: пометка называет выбывшего, а не занятость места",
            )
        }
    }

    // ── Размер плитки ────────────────────────────────────────────────────────────

    /** Числа посчитаны для реальных телефонов ([[the-game-screens-on-any-phone#The tile takes its width from the screen and its height from the remainder]]). */
    @Test
    fun `плитка вычисляется по ширине экрана`() {
        assertDp(62f, SeatGridMetrics.tileWidthOnScreen(320.dp), "320 dp — нижняя граница реальных телефонов")
        assertDp(72f, SeatGridMetrics.tileWidthOnScreen(360.dp), "360 dp — как нарисовано")
        assertDp(80f, SeatGridMetrics.tileWidthOnScreen(393.dp), "Pixel")
        assertDp(85f, SeatGridMetrics.tileWidthOnScreen(411.dp))
    }

    @Test
    fun `высота идёт за шириной`() {
        assertDp(69f, SeatGridMetrics.proportionalHeight(SeatGridMetrics.tileWidthOnScreen(320.dp)))
        assertDp(80f, SeatGridMetrics.proportionalHeight(SeatGridMetrics.tileWidthOnScreen(360.dp)))
        assertDp(89f, SeatGridMetrics.proportionalHeight(SeatGridMetrics.tileWidthOnScreen(393.dp)))
    }

    /**
     * **Потолок стоит на контенте, а не на плитке.** Прежний потолок 96 dp делал не ту
     * работу, ради которой заводился: на 411 dp три колонки по 96 занимали 304 из 363,
     * и 59 dp справа не делали ничего. Ограничение на ряде целиком не оставляет дыр внутри
     * ряда, а «не уводить первое место из-под большого пальца» делает ровно так же.
     */
    @Test
    fun `потолок ограничивает контент, а не плитку`() {
        assertDp(480f, SeatGridMetrics.contentWidth(528.dp))
        assertDp(480f, SeatGridMetrics.contentWidth(800.dp), "планшет не растягивает сетку")
        assertDp(114f, SeatGridMetrics.tileWidthOnScreen(800.dp))
        assertDp(102f, SeatGridMetrics.tileWidthOnScreen(480.dp), "480 dp экрана — это ещё не потолок")
    }

    /**
     * **Дыры справа нет ни на одной ширине.** Это и есть «сетка занимает всю ширину
     * контента» ([[the-game-screens-on-any-phone#The tile takes its width from the screen and its height from the remainder]]): ряд равен контенту, а не помещается в него.
     */
    @Test
    fun `ряд занимает всю ширину контента`() {
        for (screen in listOf(320.dp, 360.dp, 393.dp, 411.dp, 480.dp, 528.dp, 800.dp)) {
            for (columns in listOf(3, 4)) {
                val tile = SeatGridMetrics.tileWidthOnScreen(screen, columns)
                assertDp(
                    SeatGridMetrics.contentWidth(screen).value,
                    SeatGridMetrics.rowWidth(tile, columns),
                    "$columns колонки на $screen оставили дыру справа",
                )
            }
        }
    }

    /**
     * По ширине пола у плитки нет ([[the-game-screens-on-any-phone#The tile takes its width from the screen and its height from the remainder]]): пол — это цель касания, и живёт он на **высоте**, куда
     * его и загоняет лестница уступок ([[the-game-screens-on-any-phone#A short screen is paid for in a fixed order, and refusal is not in it]]). Ширина при уступках не трогается вовсе.
     */
    @Test
    fun `пол живёт на высоте, а не на ширине`() {
        assertEquals(56.dp, SeatGridMetrics.TARGET)
        assertEquals(48.dp, SeatGridMetrics.FLOOR)
        assertTrue(
            SeatGridMetrics.tileWidthOnScreen(320.dp) > SeatGridMetrics.FLOOR,
            "на самом узком телефоне плитка и так шире пола касания",
        )
    }

    @Test
    fun `колонок три при девяти местах и четыре дальше`() {
        assertEquals(3, SeatGridMetrics.columns(6))
        assertEquals(3, SeatGridMetrics.columns(9))
        assertEquals(4, SeatGridMetrics.columns(10))
        assertEquals(4, SeatGridMetrics.columns(16))
    }

    /**
     * **Три колонки при N ≤ 9 — та же пропорция, что и четыре.** Своей нарисованной плитки
     * у трёхколоночной сетки нет: эта сетка не нарисована ни в одном макете — ровно поэтому
     * в трёх документах стояло три разных числа, а в коде четвёртое. Пропорция одна: 72 × 80.
     */
    @Test
    fun `три колонки — та же пропорция, что и четыре`() {
        val tile = SeatGridMetrics.tileWidthOnScreen(360.dp, columns = 3)
        assertDp(98.7f, tile, "три колонки во всю ширину контента, а не 96 с дырой")
        assertDp(109.6f, SeatGridMetrics.proportionalHeight(tile))
    }

    // ── Имя ──────────────────────────────────────────────────────────────────────

    /**
     * «Александра» — 92.3 dp в поле 60, и обрезок здесь читается хуже пустого места: он врёт
     * про длину, а по длине имени за столом узнают человека раньше, чем прочитают буквы.
     */
    @Test
    fun `имя рисуется целиком или не рисуется вовсе`() {
        val tile = 72.dp

        assertTrue(SeatNameRule.fits(nameWidth("Ира"), tile))
        assertTrue(SeatNameRule.fits(nameWidth("Кирилл"), tile))
        assertFalse(SeatNameRule.fits(nameWidth("Александра"), tile))
    }

    // ── Иерархия плитки ──────────────────────────────────────────────────────────

    /**
     * **Главное на плитке — имя, а не место.** Проверяется не то, как плитка выглядит,
     * а то, что кегль и вес расставлены в том же порядке, в каком расставлено внимание:
     * имя крупнее и тяжелее номера. Перевёрнутая иерархия — рабочий код, и на скриншоте
     * одной плитки она выглядит просто как плитка.
     */
    @Test
    fun `имя крупнее и тяжелее номера`() {
        assertEquals(15f, SeatTileType.name.fontSize.value, "имя 15 sp")
        assertEquals(FontWeight.SemiBold, SeatTileType.name.fontWeight, "600")
        assertEquals(Golos, SeatTileType.name.fontFamily, "имя — язык, а не колонка цифр")

        assertEquals(13f, SeatTileType.number.fontSize.value, "номер 13 sp")
        assertEquals(PlexMono, SeatTileType.number.fontFamily, "номер стоит в колонке — моноширинный")

        assertTrue(
            SeatTileType.name.fontSize.value > SeatTileType.number.fontSize.value,
            "имя обязано быть крупнее номера",
        )
        assertTrue(
            SeatTileType.name.fontWeight!!.weight > MafiaType.label.fontWeight!!.weight,
            "имя прибавило в весе, а не только в кегле",
        )
        assertTrue(
            SeatTileType.number.fontSize.value < MafiaType.seatNumber.fontSize.value,
            "номер ушёл с 28 sp в служебную метку",
        )
    }

    /**
     * Счёт голосов встаёт на место номера **по значимости**, а не только по координате:
     * 26 sp вместо 22. Иначе перестановка была бы перестановкой, а не сменой иерархии.
     */
    @Test
    fun `счёт голосов встаёт на место номера`() {
        assertEquals(26f, SeatTileType.count.fontSize.value)
        assertEquals(PlexMono, SeatTileType.count.fontFamily)
        assertTrue(
            SeatTileType.count.fontSize.value > MafiaType.count.fontSize.value,
            "счёт вырос с ${MafiaType.count.fontSize} — иначе он не главнее ничего",
        )
        assertTrue(
            SeatTileType.count.fontSize.value > SeatTileType.name.fontSize.value,
            "на голосовании считают руки, и счёт крупнее имени",
        )
    }

    /**
     * Счёт стоит на плитке **один**, и поэтому помещается на самом узком телефоне.
     * Прежнее лицо ставило номер 20 sp и счёт 22 sp одной строкой: 50.4 dp при внутренних
     * 50 на 320 dp — не помещалось уже при масштабе 1.0, и срезалось молча ([[the-game-screens-on-any-phone#Nothing is clipped in silence]]).
     */
    @Test
    fun `счёт помещается в плитку на 320 dp`() {
        val tile = SeatGridMetrics.tileWidthOnScreen(320.dp)
        val room = SeatNameRule.room(tile)

        assertTrue(
            TypeMetrics.width("16", SeatTileType.count) < room,
            "счёт ${TypeMetrics.width("16", SeatTileType.count)} не влезает в $room",
        )
        assertTrue(
            TypeMetrics.width("16", SeatTileType.number) < 20.dp,
            "номер в углу мельче любого поля, куда его ставят",
        )
    }

    // ── Предел имени ─────────────────────────────────────────────────────────────

    /**
     * **Предел имени — шесть букв, и он померен, а не назначен.** Мерено по самому файлу
     * `res/font/golos_text.ttf` ([TypeMetrics]), тем же шрифтом, каким приложение и набрано:
     * оценка по средней ширине глифа врёт в обе стороны и врёт молча.
     *
     * Числа — Golos 600 при 15 sp, поле плитки 60 dp (`72 − 12`). «Кирилл» 57.8 влезает,
     * «Светлана» 72.4 — нет.
     */
    @Test
    fun `шесть букв влезают, семь уже нет`() {
        assertDp(60f, SeatNameRule.room(72.dp), "поле под имя на плитке 360 dp")

        assertDp(28.9f, nameWidth("Аня"))
        assertDp(36.2f, nameWidth("Глеб"))
        assertDp(55.0f, nameWidth("Ульяна"))
        assertDp(57.8f, nameWidth("Кирилл"))
        assertDp(72.4f, nameWidth("Светлана"))
        assertDp(92.3f, nameWidth("Александра"))

        for (name in listOf("Аня", "Глеб", "Ульяна", "Кирилл")) {
            assertTrue(SeatNameRule.fits(nameWidth(name), 72.dp), "«$name» обязано влезать")
        }
        for (name in listOf("Светлана", "Александра")) {
            assertFalse(SeatNameRule.fits(nameWidth(name), 72.dp), "«$name» обязано не влезать")
        }
    }

    /**
     * Замер дизайна и наш — **об одном и том же файле шрифта**, и совпасть они обязаны.
     * Расходятся ровно на объявленный запас оси `wght`: Java ось выставить не умеет,
     * поэтому [TypeMetrics] прибавляет 4 % на весе 600 и прибавляет их **в сторону
     * воздуха, а не срезанной строки**.
     */
    @Test
    fun `наш замер сошёлся с замером дизайна`() {
        val drawn = mapOf(
            "Аня" to 28f,
            "Глеб" to 34f,
            "Ульяна" to 53f,
            "Кирилл" to 56f,
            "Светлана" to 70f,
            "Александра" to 90f,
        )

        for ((name, design) in drawn) {
            val ours = nameWidth(name).value
            assertTrue(ours >= design, "«$name»: наш замер $ours уже дизайнерских $design")
            assertTrue(
                ours <= (design + 1f) * 1.04f,
                "«$name»: наш замер $ours больше дизайнерских $design сверх запаса оси 4 %",
            )
        }
    }

    /**
     * **Монотонность по масштабу.** Системный шрифт растёт — имён на плитке становится
     * меньше, а не больше, и ни на одной ступени масштаба порядок не переворачивается.
     * Проверяется потому, что с Android 14 масштаб перестал быть множителем: крупные кегли
     * растут медленнее мелких, и «проверено на 1.0 и 1.3» больше не значит «проверено».
     */
    @Test
    fun `с ростом масштаба имён на плитке становится меньше`() {
        val tile = SeatGridMetrics.tileWidthOnScreen(360.dp)
        val names = listOf("Аня", "Глеб", "Лена", "Ульяна", "Кирилл", "Светлана", "Александра")

        var fitting = names.size + 1
        var previousWidth = 0f
        for (scale in listOf(0.85f, 1f, 1.15f, 1.3f, 1.5f, 2f)) {
            val width = TypeMetrics.width("Кирилл", SeatTileType.name, scale).value
            assertTrue(width > previousWidth, "на масштабе $scale имя не выросло")
            previousWidth = width

            val now = names.count { SeatNameRule.fits(TypeMetrics.width(it, SeatTileType.name, scale), tile) }
            assertTrue(now <= fitting, "на масштабе $scale влезло больше имён, чем на предыдущем")
            fitting = now
        }
        assertEquals(1, fitting, "на удвоенном шрифте остаётся одна «Аня» — 57.7 dp в поле 60")
    }

    /** Имя меряется тем же стилем, каким рисуется. */
    private fun nameWidth(name: String): Dp = TypeMetrics.width(name, SeatTileType.name)

    /**
     * **Ширина имени на плитке — `tile − 12`, а не 66 dp.** 66 верно на 360 dp и только там:
     * на 320 это 50. От этого зависит, какое имя стоит целиком, а какое обрезается, — «Светлана»
     * (58 dp) помещается на 360 и не помещается на 320.
     */
    @Test
    fun `поле под имя вычисляется от плитки, а не задано числом`() {
        assertDp(60f, SeatNameRule.room(72.dp), "плитка 360 dp")
        assertDp(50f, SeatNameRule.room(SeatGridMetrics.tileWidthOnScreen(320.dp)), "плитка 320 dp")
        assertDp(84f, SeatNameRule.room(96.dp), "на широком экране влезает больше — и это тоже вычисляется")

        assertTrue(SeatNameRule.fits(58.dp, SeatGridMetrics.tileWidthOnScreen(360.dp)), "Светлана на 360")
        assertFalse(SeatNameRule.fits(58.dp, SeatGridMetrics.tileWidthOnScreen(320.dp)), "Светлана на 320")
    }

    /**
     * Окно, по которому решают «влезло», названо **один раз**. Пока их было два
     * (`tile − 6` при замере и `tile − 12` при отрисовке), имя длиной ровно между ними
     * считалось влезшим и рисовалось шире плитки.
     */
    @Test
    fun `вместимость меряется одним окном`() {
        for (tile in listOf(56.dp, 62.dp, 72.dp, 84.75.dp, 96.dp)) {
            assertEquals(
                SeatNameFit.WHOLE,
                SeatNameRule.fit("Имя", SeatNameRule.room(tile), tile),
                "плитка $tile: имя ровно в окно перестало влезать",
            )
        }
    }

    /**
     * **Имя показывают и ночью.** Прежнее правило пускало длинное имя только на голосование, и ночью
     * невлезшее имя исчезало: место стояло с одним номером ровно в тот момент, когда ведущий
     * зовёт по имени и спрашивает, кого стреляют. Довод «движение в тёмной комнате
     * пережидают» верен по форме, но цена другой стороны в нём посчитана не была.
     *
     * Проверяется отсутствием входа: фазы у правила больше нет вовсе, и подставить её нечем.
     */
    @Test
    fun `невлезшее имя показывают на любом экране`() {
        assertEquals(SeatNameFit.CLIPPED, SeatNameRule.fit("Александрина", 78.dp, 72.dp))
        assertEquals(SeatNameFit.CLIPPED, SeatNameRule.fit("Александрина", 78.dp, 62.dp))
    }

    @Test
    fun `влезшее имя не ездит`() {
        assertEquals(SeatNameFit.WHOLE, SeatNameRule.fit("Кирилл", 58.dp, 72.dp))
    }

    /**
     * **Пустым место остаётся только там, где имени нет.** Исход у пустоты обязан быть
     * названным: пока её отсекал ранний выход из вёрстки, имя уходило с экрана мимо
     * перечисления — и именно так пропало имя на месте 1.
     */
    @Test
    fun `пустое имя — единственный повод оставить место без подписи`() {
        assertEquals(SeatNameFit.HIDDEN, SeatNameRule.fit("", 0.dp, 72.dp))
        assertEquals(SeatNameFit.HIDDEN, SeatNameRule.fit("   ", 0.dp, 72.dp))
    }

    /**
     * И обратное — **HIDDEN больше не достаётся имени ни на какой ширине**. Мутация:
     * вернуть ночи прежний исход, и любой из перебора покажет пустое место под именем.
     */
    @Test
    fun `имя не исчезает ни на одной плитке`() {
        for (tile in listOf(48.dp, 56.dp, 62.dp, 72.dp, 84.75.dp, 96.dp, 128.dp)) {
            for (measured in listOf(1.dp, 20.dp, 60.dp, 120.dp, 400.dp)) {
                assertTrue(
                    SeatNameRule.fit("Александрина", measured, tile) != SeatNameFit.HIDDEN,
                    "плитка $tile, имя шириной $measured: место осталось без подписи",
                )
            }
        }
    }

    /**
     * **Длинное имя выкладывается во всю длину и стоит началом наружу.**
     *
     * Два условия, и каждое ловилось отдельно, замером на телефоне владельца.
     *
     * Первое: `Text`, померенный потолком родителя, знает ровно столько букв, сколько влезло
     * в окно. Голосование, плитка 89 dp, полоса имени 265 px: у места 1 было 5 px чернил,
     * у места 5 — 24; у влезших имён рядом 72 и 94.
     *
     * Второе: строка длиннее окна встаёт в него **серединой**, если выравнивание отдано
     * родителю. Чернил тогда полное окно — первое условие выглядит выполненным, — но видно
     * «ndrina-Valen»: ни начала, ни конца. Начало имени различают в темноте, середину — нет.
     *
     * `wrapContentWidth(unbounded = true, align = Start)` называет оба условия одним
     * выражением. `requiredWidth` отвечал только за первое.
     *
     * Мутация: убрать `unbounded = true` или сменить `Alignment.Start` — тест краснеет.
     */
    @Test
    fun `длинное имя выкладывается целиком и от начала`() {
        val code = scrollingNameSource.readText()
            .replace(Regex("""/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL), " ")
            .lines().joinToString("\n") { it.substringBefore("//") }

        val faded = code.substringAfter("private fun FadedName(").substringBefore("\nprivate ")
        assertTrue(faded.isNotEmpty(), "длинного имени в исходнике нет — проверка смотрит в пустоту")
        assertTrue(
            "unbounded = true" in faded,
            "строка снова меряется окном: в окне окажется обрезок вместо начала имени",
        )
        assertTrue(
            "align = Alignment.Start" in faded,
            "имя съехало с начала строки — в окне окажется её середина",
        )
        // Ширина берётся из одного замера. Второй `measure` здесь означал бы, что решение
        // «не влезло» и вёрстка посчитаны по разным числам.
        assertTrue(
            "measure(" !in faded,
            "имя мерят второй раз — рядом с тем замером, по которому решали",
        )
    }

    /**
     * **Третья строка плитки не рисуется обрезком.**
     *
     * Правило то же, что у имени, а исход другой, и разница выведена, а не назначена: имя
     * за столом одно и его ждут целиком — поэтому обрез с растушёвкой; список рук читают взглядом
     * на спорном круге, и ждать, пока он проедет, ведущий не станет — поэтому число.
     *
     * Проверяется вёрстка, потому что решение принимается замером во время композиции:
     * ширина строки известна только `TextMeasurer` на устройстве.
     *
     * Мутация: вернуть безусловный `Text(text = tile.note` — тест краснеет.
     */
    @Test
    fun `третья строка плитки заменяется короткой, а не обрезается`() {
        val code = seatGridSource.readText()
            .replace(Regex("""/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL), " ")
            .lines().joinToString("\n") { it.substringBefore("//") }

        val line = code.substringAfter("private fun SeatNoteLine(").substringBefore("\n@Composable")
        assertTrue(line.isNotEmpty(), "строки заметки в исходнике нет — проверка смотрит в пустоту")
        // С веткой, а не по имени поля: `tile.noteShort` стоит ещё и ключом `remember`,
        // и проверка по одному имени осталась зелёной на выключенной подстановке.
        // Поймано мутацией.
        assertTrue(
            "-> tile.noteShort" in line,
            "короткая форма перестала подставляться — обрезок вернётся",
        )
        assertTrue(
            "SeatNameRule.room(tileWidth)" in line,
            "окно строки считается не так, как окно имени, — две мерки на одну плитку",
        )
        // Ни одна плитка не рисует заметку мимо этой проверки.
        assertEquals(
            0,
            Regex("""Text\(text = tile\.note""").findAll(code).count(),
            "заметка снова рисуется напрямую, минуя замер",
        )
    }

    /**
     * **Сетка ужимается до настоящей рамки, а не срезается ею.**
     *
     * Форму считает экран — по остатку, который он **предсказал**, — а рисуется она в рамке,
     * которую отдал `Column`. Между двумя числами набегает округление, и знака у него нет.
     * Недодача видна и стоит дорого: на телефоне владельца сетка просила 312.6 dp при рамке
     * 311.3, и последний ряд срезался нижним краем — у плиток 9 и 10 не было нижней границы
     * вовсе. С экрана это читается как «кнопки перекрывают сетку»: перекрытия нет, есть
     * срезанная строка.
     *
     * Ужимается только высота плитки: колонки и ряды заморожены рассадкой ([[the-game-screens-on-any-phone#A seat keeps its place from step to step and from game to game]]), место
     * обязано остаться на своей строке до конца партии.
     */
    @Test
    fun `сетка ужимается до рамки, не трогая колонки и ряды`() {
        val form = SeatGridForm(columns = 4, rows = 3, tileWidth = 88.7.dp, tileHeight = 98.8.dp)
        assertDp(312.6f, form.height, "стол на десять в три ряда")

        val fitted = form.fitInto(311.3.dp)
        assertTrue(fitted.height <= 311.3.dp, "сетка так и не влезла в рамку: ${fitted.height}")
        assertEquals(form.columns, fitted.columns, "ужимание тронуло колонки")
        assertEquals(form.rows, fitted.rows, "ужимание тронуло ряды")
        assertEquals(form.tileWidth, fitted.tileWidth, "ужимание тронуло ширину плитки")
    }

    /**
     * **Лишний dp остаётся пустым.** Рамка больше сетки — сетка не растягивается: иначе одна
     * и та же сетка была бы разной высоты на двух экранах одной ночи, а обратное обещано ([[the-game-screens-on-any-phone#Pinned header slots hold the seat grid still]]).
     */
    @Test
    fun `рамка больше сетки ничего не меняет`() {
        val form = SeatGridForm(columns = 4, rows = 3, tileWidth = 88.7.dp, tileHeight = 98.8.dp)

        assertEquals(form, form.fitInto(400.dp))
        assertEquals(form, form.fitInto(form.height), "рамка ровно по сетке — это не теснота")
    }

    /**
     * Ниже пола касания ужимание не идёт: там кончаются уступки и начинается прокрутка,
     * которая уже описана `SeatGridForm.scrolls`.
     */
    @Test
    fun `ужимание останавливается на полу касания`() {
        val form = SeatGridForm(columns = 4, rows = 4, tileWidth = 62.dp, tileHeight = 68.dp)
        val fitted = form.fitInto(100.dp)

        assertEquals(SeatGridMetrics.FLOOR, fitted.tileHeight, "плитка ушла ниже пола касания")
    }

    // ── Плитка по высоте ─────────────────────────────────────────────────────────

    /**
     * **Второй член формулы плитки ([[the-game-screens-on-any-phone#The tile takes its width from the screen and its height from the remainder]]): высоту задаёт остаток.** На 411 × 731 со столом
     * на шестнадцать сетке остаётся 328 dp на четыре ряда — 76 на ряд, и плитка встаёт
     * на 76, а не на 94.2, которых просила бы пропорция.
     */
    @Test
    fun `высоту задаёт остаток, а не ширина`() {
        val tile = SeatGridMetrics.tileWidthOnScreen(411.dp)

        assertDp(94.2f, SeatGridMetrics.proportionalHeight(tile), "пропорция просит столько")
        assertDp(76f, SeatGridMetrics.tileHeight(tile, gridHeight = 328.dp, rows = 4), "остаток даёт столько")
        assertDp(52f, SeatGridMetrics.tileHeight(tile, gridHeight = 232.dp, rows = 4), "и он же уводит под цель")
    }

    /**
     * **Пола у расчёта нет намеренно.** Зажатую полом плитку не отличить от помещающейся:
     * `coerceAtLeast` вернул бы 56 и там, где вышло 52, — и уступка, которой не хватило,
     * выглядела бы как уступка, которой хватило. Пол накладывает раскладка, дойдя
     * до последней ступени.
     */
    @Test
    fun `расчёт высоты не прячет нехватку под полом`() {
        val tile = SeatGridMetrics.tileWidthOnScreen(411.dp)

        assertTrue(SeatGridMetrics.tileHeight(tile, gridHeight = 180.dp, rows = 4) < SeatGridMetrics.FLOOR)
    }

    /**
     * **Плитка бывает шире, чем выше, и это выгода.** Имя стоит поперёк, и лишняя ширина
     * достаётся именно ему.
     */
    @Test
    fun `на низком экране плитка шире, чем выше`() {
        val tile = SeatGridMetrics.tileWidthOnScreen(411.dp)
        val height = SeatGridMetrics.tileHeight(tile, gridHeight = 260.dp, rows = 4)

        assertTrue(height < tile, "плитка $tile × $height обязана быть шире, чем выше")
        assertTrue(SeatNameRule.room(tile) > 60.dp, "лишняя ширина достаётся имени")
    }

    /** Отношение 80/72 остаётся **потолком** высоты и не превышается ни на одном экране. */
    @Test
    fun `отношение 80 к 72 не превышается никогда`() {
        for (screen in listOf(320.dp, 360.dp, 393.dp, 411.dp, 480.dp, 800.dp)) {
            for (seats in listOf(9, 10, 12, 16)) {
                val columns = SeatGridMetrics.columns(seats)
                val tile = SeatGridMetrics.tileWidthOnScreen(screen, columns)
                for (space in listOf(200, 400, 800, 4000)) {
                    val height = SeatGridMetrics.tileHeight(
                        tile,
                        gridHeight = space.dp,
                        rows = SeatGridMetrics.rows(seats, columns),
                    )
                    assertTrue(
                        height <= SeatGridMetrics.proportionalHeight(tile) + 0.01.dp,
                        "$seats мест на $screen при $space dp: плитка $tile × $height выше пропорции",
                    )
                }
            }
        }
    }

    /**
     * **Плитку не округляют до целых dp.** На 411 dp выходит 84.75, и 85 дают ряд на 1 dp
     * шире поля — сетка вылезает, а на скриншоте это выглядит как «чуть-чуть не так».
     */
    @Test
    fun `плитка не округляется до целых dp`() {
        val tile = SeatGridMetrics.tileWidthOnScreen(411.dp)

        assertTrue(tile.value % 1f != 0f, "плитка $tile округлена — ряд станет шире поля")
        assertTrue(
            SeatGridMetrics.rowWidth(tile, 4) <= SeatGridMetrics.contentWidth(411.dp),
            "ряд ${SeatGridMetrics.rowWidth(tile, 4)} не влезает в контент",
        )
        assertTrue(
            SeatGridMetrics.rowWidth(85.dp, 4) > SeatGridMetrics.contentWidth(411.dp),
            "округлённая до 85 плитка обязана не влезать — иначе проверка выше ничего не проверяет",
        )
    }

    /**
     * Форма, которой живёт `SeatGrid`, — тот же расчёт, а не его пересказ: колонки, ряды,
     * обе стороны плитки и рост сетки считаются одним кодом и потому не расходятся.
     */
    @Test
    fun `форма сетки считает то же, что и метрики`() {
        val form = seatGridForm(seats = 16, width = 411.dp - 48.dp, height = 328.dp)

        assertEquals(4, form.columns)
        assertEquals(4, form.rows)
        assertDp(84.75f, form.tileWidth)
        assertDp(76f, form.tileHeight)
        assertDp(328f, form.height, "четыре ряда по 76 и три промежутка по 8")
        assertDp(363f, form.width, "ряд равен контенту")
    }

    // ── Пол плитки считается по содержимому ──────────────────────────────────────

    /**
     * Замеры плитки на API 33, 320 × 480 и 360 × 640, системный масштаб 1.0 и 1.5.
     * Сняты `TextMeasurer`-ом на устройстве теми же стилями, которыми плитка рисуется, —
     * числа тут поэтому не назначены, а списаны с приёмки.
     */
    private fun voteFace(scale15: Boolean = false) = SeatTileContent(
        numberBand = if (scale15) 26.67.dp else 19.33.dp,
        count = if (scale15) 37.33.dp else 33.67.dp,
        name = if (scale15) 24.dp else 15.67.dp,
        note = if (scale15) 20.dp else 13.dp,
    )

    private fun nightFace() = SeatTileContent(numberBand = 19.33.dp, count = 0.dp, name = 15.67.dp, note = 0.dp)

    /**
     * **48 — нижняя граница счёта, а не ответ.** Ночная плитка держит одно имя и остаётся
     * на цели касания; плитка голосования держит счёт, имя и подпись под ним и просит 62.3.
     * Прижатая к 48, она режет имя собственным краем — тот самый дефект, ради которого
     * пол и стал считаться.
     */
    @Test
    fun `пол плитки считается по содержимому режима`() {
        assertDp(48f, nightFace().floor, "ночному лицу хватает цели касания")
        assertDp(62.34f, voteFace().floor, "лицо голосования просит счёт, имя и подпись")
        assertDp(81.33f, voteFace(scale15 = true).floor, "при системном масштабе 1.5 — 81.3")

        assertTrue(
            voteFace().floor > SeatGridMetrics.FLOOR,
            "если пол снова станет общими 48, плитка голосования опять начнёт резать имя",
        )
    }

    /**
     * Номер стоит **в углу, а не над столбиком**, и потому не прибавляется к нему,
     * а сравнивается с ним: прибавленный, он просил бы у плитки 81 dp там, где ей хватает 62.
     */
    @Test
    fun `номер сравнивается со столбиком, а не прибавляется к нему`() {
        val face = voteFace()

        assertDp(62.34f, face.stack, "счёт, имя и подпись — они и стоят друг под другом")
        assertDp(62.34f, face.height)
        assertTrue(face.numberBand < face.stack, "иначе проверка ниже ничего не проверяет")
        assertDp(48f, SeatTileContent(numberBand = 40.dp, count = 0.dp, name = 15.67.dp, note = 0.dp).floor)
        assertDp(
            60f,
            SeatTileContent(numberBand = 60.dp, count = 0.dp, name = 15.67.dp, note = 0.dp).height,
            "когда номер выше столбика, высоту задаёт он",
        )
    }

    /**
     * Умолчание формы — прежние 48: ночь и раздача считают свою геометрию сами и не должны
     * сдвинуться ни на dp от того, что у голосования появился свой пол.
     */
    @Test
    fun `форма без переданного пола держит цель касания`() {
        val default = seatGridForm(seats = 16, width = 312.dp, height = 120.dp)
        val voting = seatGridForm(seats = 16, width = 312.dp, height = 120.dp, floor = voteFace().floor)

        assertDp(48f, default.tileHeight, "пол по умолчанию — цель касания")
        assertDp(62.34f, voting.tileHeight, "переданный пол выше — плитка встаёт на него")
    }
}
