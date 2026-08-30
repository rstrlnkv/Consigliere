package me.strlnkv.mafia.app.common

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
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
     * контрастом трупа. Диагональ его отличала — но она была единственным отличием,
     * а диагональ живёт на волосяной линии и на дешёвой матрице может не отрисоваться.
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
     * опускаться не имеет права (§2).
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
        assertFalse(blocked.diagonal, "диагональ — знак смерти, а не недоступности")
        assertFalse(blocked.tappable)
    }

    @Test
    fun `у мёртвого снята граница и погашен значок`() {
        val dead = ink(dead = true)

        assertNull(dead.border)
        assertTrue(dead.diagonal)
        assertFalse(dead.glyph)
        assertFalse(dead.tappable)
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

    // ── Диагональ ────────────────────────────────────────────────────────────────

    /**
     * 1.5 dp, а не 1. На mdpi 1 dp при 40 % — это один пиксель на 40 %, который может
     * не отрисоваться вовсе; тогда мёртвое место отличается от живого только светлотой
     * текста, то есть каналом предпоследним по периферийной читаемости.
     */
    @Test
    fun `диагональ толще волосяной линии`() {
        assertTrue(
            SeatGridMetrics.DEAD_DIAGONAL >= 2.dp,
            "диагональ ${SeatGridMetrics.DEAD_DIAGONAL} — под 45° полный пиксель гарантирован только от 2 dp",
        )
    }

    // ── Размер плитки ────────────────────────────────────────────────────────────

    /** Числа — из таблицы §7а спеки, посчитанной для реальных телефонов. */
    @Test
    fun `плитка вычисляется по ширине экрана`() {
        assertDp(62f, SeatGridMetrics.tileWidthOnScreen(320.dp), "320 dp — нижняя граница реальных телефонов")
        assertDp(72f, SeatGridMetrics.tileWidthOnScreen(360.dp), "360 dp — как нарисовано")
        assertDp(80f, SeatGridMetrics.tileWidthOnScreen(393.dp), "Pixel")
        assertDp(85f, SeatGridMetrics.tileWidthOnScreen(411.dp))
    }

    @Test
    fun `высота идёт за шириной`() {
        assertDp(69f, SeatGridMetrics.tileHeight(SeatGridMetrics.tileWidthOnScreen(320.dp)))
        assertDp(80f, SeatGridMetrics.tileHeight(SeatGridMetrics.tileWidthOnScreen(360.dp)))
        assertDp(89f, SeatGridMetrics.tileHeight(SeatGridMetrics.tileWidthOnScreen(393.dp)))
    }

    /**
     * Потолок не декоративный: сетка шириной 600 dp уводит первое место из-под большого
     * пальца, а приложение обещает быть одноручным.
     */
    @Test
    fun `от 480 dp плитка упирается в потолок`() {
        assertDp(96f, SeatGridMetrics.tileWidthOnScreen(480.dp))
        assertDp(96f, SeatGridMetrics.tileWidthOnScreen(800.dp), "планшет не растягивает сетку")
        assertDp(107f, SeatGridMetrics.tileHeight(SeatGridMetrics.tileWidthOnScreen(480.dp)))
    }

    @Test
    fun `пол не достигается ни на одном телефоне и всё же есть`() {
        assertDp(56f, SeatGridMetrics.tileWidthOnScreen(200.dp), "страховка, а не режим")
        assertTrue(SeatGridMetrics.tileWidthOnScreen(320.dp) > SeatGridMetrics.MIN)
    }

    /**
     * Ряд занимает ровно свою ширину — остаток уходит в поля, а не в плитки. Иначе
     * «центрируется» превращается в «растягивается», и потолок ничего не значит.
     */
    @Test
    fun `ряд не шире экрана и не растягивается`() {
        for (screen in listOf(320.dp, 360.dp, 393.dp, 411.dp, 480.dp, 800.dp)) {
            val tile = SeatGridMetrics.tileWidthOnScreen(screen)
            val row = SeatGridMetrics.rowWidth(tile, 4)
            assertTrue(row <= screen - SeatGridMetrics.SIDE * 2, "ряд $row не влезает в $screen")
        }
        assertDp(408f, SeatGridMetrics.rowWidth(96.dp, 4), "четыре по 96 плюс три промежутка")
    }

    @Test
    fun `колонок три при девяти местах и четыре дальше`() {
        assertEquals(3, SeatGridMetrics.columns(6))
        assertEquals(3, SeatGridMetrics.columns(9))
        assertEquals(4, SeatGridMetrics.columns(10))
        assertEquals(4, SeatGridMetrics.columns(16))
    }

    /**
     * **Три колонки при N ≤ 9 — это 96 × 107, а не 96 × 94.** Своей нарисованной плитки
     * у трёхколоночной сетки нет: эта сетка не нарисована ни в одном макете — ровно поэтому
     * в трёх документах стояло три разных числа, а в коде четвёртое. Пропорция одна: 72 × 80.
     */
    @Test
    fun `три колонки — та же пропорция, что и четыре`() {
        val tile = SeatGridMetrics.tileWidthOnScreen(360.dp, columns = 3)
        assertDp(96f, tile, "98.67 упирается в потолок 96")
        assertDp(107f, SeatGridMetrics.tileHeight(tile))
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
     * 50 на 320 dp — не помещалось уже при масштабе 1.0, и срезалось молча (§7а).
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
     * на 320 это 50. От этого зависит, какое имя стоит, а какое едет маятником — «Светлана»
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
     * Окно, по которому решают «влезло», и окно, по которому едет маятник, — **одно и то же**.
     * Пока их было два (`tile − 6` при замере и `tile − 12` при ходе), имя длиной ровно между
     * ними считалось влезшим и рисовалось шире плитки.
     */
    @Test
    fun `вместимость и ход маятника меряются одним окном`() {
        for (tile in listOf(56.dp, 62.dp, 72.dp, 84.75.dp, 96.dp)) {
            assertDp(0f, SeatNameRule.travel(SeatNameRule.room(tile), tile), "плитка $tile")
        }
    }

    /**
     * Маятник — единственная петлевая анимация приложения, и допустима она только днём.
     * Ночью движущийся источник света в тёмной комнате не окупается ничем, поэтому там
     * имя, которое не влезло, просто исчезает.
     */
    @Test
    fun `маятник живёт только на голосовании`() {
        assertEquals(SeatNameFit.MARQUEE, SeatNameRule.fit(78.dp, 72.dp, voting = true))
        assertEquals(SeatNameFit.HIDDEN, SeatNameRule.fit(78.dp, 72.dp, voting = false))
    }

    @Test
    fun `влезшее имя не ездит ни днём ни ночью`() {
        assertEquals(SeatNameFit.WHOLE, SeatNameRule.fit(58.dp, 72.dp, voting = true))
        assertEquals(SeatNameFit.WHOLE, SeatNameRule.fit(58.dp, 72.dp, voting = false))
    }

    /** Ход маятника считается от окна, не доезжающего до краёв 6 dp с каждой стороны. */
    @Test
    fun `маятник проезжает ровно невлезшее`() {
        assertDp(18f, SeatNameRule.travel(78.dp, 72.dp), "78 − (72 − 12)")
        assertDp(0f, SeatNameRule.travel(40.dp, 72.dp), "влезшему ездить некуда")
    }

    // ── Плитка по высоте ─────────────────────────────────────────────────────────

    /**
     * **Второй член формулы §7а.** Бюджет ряда переводится обратно в ширину пропорцией 72/80,
     * и на 411 × 731 со столом на шестнадцать это даёт 68 вместо 84.75.
     */
    @Test
    fun `плитка считается по высоте не хуже, чем по ширине`() {
        // 683 доступно, 355 шапка с кнопками, обычный шаг: сетке остаётся 328.
        assertDp(68f, SeatGridMetrics.wantedTile(411.dp - 48.dp, 328.dp, seats = 16))
        // Тот же экран на шаге проверки: 96 dp уходят слоту ответа.
        assertDp(46.8f, SeatGridMetrics.wantedTile(411.dp - 48.dp, 232.dp, seats = 16))
    }

    /**
     * Ниже пола плитка не опускается, но **решение принимается по числу до пола**: зажатую
     * плитку не отличить от помещающейся, и отказ тогда получался бы обрезкой.
     */
    @Test
    fun `пол зажимает плитку, но не прячет отказ`() {
        assertDp(56f, SeatGridMetrics.tileWidth(411.dp - 48.dp, 232.dp, seats = 16))
        assertTrue(SeatGridMetrics.wantedTile(411.dp - 48.dp, 232.dp, seats = 16) < SeatGridMetrics.MIN)
    }

    /** Высоты вдоволь — берёт своё первый член, и плитка та же, что была нарисована. */
    @Test
    fun `при избытке высоты плитка остаётся той, что по ширине`() {
        assertDp(72f, SeatGridMetrics.wantedTile(360.dp - 48.dp, 2000.dp, seats = 16))
        assertDp(96f, SeatGridMetrics.wantedTile(800.dp - 48.dp, 2000.dp, seats = 16), "потолок держит")
    }

    /**
     * **Потолок 96 включается с 456 dp, а не с 480.** 480 стояло в таблице §7а строкой
     * «480 и шире» и читалось порогом, хотя порог наступает на 24 dp раньше.
     */
    @Test
    fun `потолок наступает с 456 dp`() {
        assertDp(96f, SeatGridMetrics.tileWidthOnScreen(SeatGridMetrics.CEILING_WIDTH))
        assertTrue(SeatGridMetrics.tileWidthOnScreen(455.dp) < SeatGridMetrics.MAX)
        assertEquals(456.dp, SeatGridMetrics.CEILING_WIDTH)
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
            SeatGridMetrics.rowWidth(tile, 4) <= 411.dp - SeatGridMetrics.SIDE * 2,
            "ряд ${SeatGridMetrics.rowWidth(tile, 4)} не влезает в поле ${411.dp - SeatGridMetrics.SIDE * 2}",
        )
        assertTrue(
            SeatGridMetrics.rowWidth(85.dp, 4) > 411.dp - SeatGridMetrics.SIDE * 2,
            "округлённая до 85 плитка обязана не влезать — иначе проверка выше ничего не проверяет",
        )
    }
}
