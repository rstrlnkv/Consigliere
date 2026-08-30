package me.strlnkv.mafia.app.setup

import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.common.MafiaButtonSize
import me.strlnkv.mafia.app.common.SeatColumn
import me.strlnkv.mafia.app.common.mafiaButtonTextStyle
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.app.theme.TypeMetrics

/**
 * Экран рассадки против макетов 04–04d — **словами макета, а не пересказом**.
 *
 * Проверка читает `screens.html` и сверяет с исходником экрана. Так написано потому, что
 * пересказанное требование живёт ровно до первой правки макета: строка «рассажено» простояла
 * в коде рядом с макетом, который просит «занято», и заметить это было нечем — обе редакции
 * читаются осмысленно, и снимок экрана врёт про обе одинаково.
 */
class SeatingScreenTest {

    private val root: File = run {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null && !File(dir, SCREENS).isFile) dir = dir.parentFile
        dir ?: File(".")
    }

    private val mockups: String by lazy { File(root, SCREENS).readText() }

    private val source: String by lazy {
        File(root, "app/src/main/kotlin/me/strlnkv/mafia/app/setup/SeatingScreen.kt").readText()
    }

    /** Плита макета целиком: от её `<div class="plate" id="…">` до следующей плиты. */
    private fun plate(id: String): String {
        val from = mockups.indexOf("""<div class="plate" id="$id">""")
        assertTrue(from >= 0, "в $SCREENS не нашлась плита «$id» — проверка смотрит в пустоту")
        val to = mockups.indexOf("""<div class="plate""", from + 1).takeIf { it > from } ?: mockups.length
        return mockups.substring(from, to)
    }

    @Test
    fun `проверка правда видит макет и экран`() {
        assertTrue(mockups.length > 10_000, "макеты не прочитались")
        assertTrue("fun SeatingScreen(" in source, "не нашёлся SeatingScreen — проверять нечего")
    }

    /**
     * **Счётчик отвечает на «всех ли посадили», и слово у него макетное.** «Рассажено» —
     * причастие от действия, которое ведущий как раз и совершает, и потому читается как
     * отчёт о работе; «занято» отвечает про **места**, то есть про то, о чём спрашивают.
     */
    @Test
    fun `счётчик рассадки говорит словом макета`() {
        assertTrue(
            "занято <span class=\"mono\">5</span> из <span class=\"mono\">10</span>" in plate("rassadka"),
            "макет 04 перестал называть счётчик — сверьте слово руками",
        )
        assertTrue(
            """text = "занято ${'$'}{state.seatedCount} из ${'$'}{state.requiredCount}",""" in source,
            "экран называет счётчик не так, как макет 04",
        )
        assertTrue("рассажено " !in source, "«рассажено» вернулось в экран")
    }

    /**
     * **Кнопка называет, куда ведёт, а не то, что она следующая.** «Дальше» верно на любом
     * экране и потому не говорит ничего; за рассадкой стоит раздача ролей, и все четыре
     * плиты макета подписывают кнопку ею.
     */
    @Test
    fun `кнопка внизу рассадки названа макетом`() {
        for (id in listOf("rassadka", "table", "drag", "round")) {
            assertTrue(
                """<button class="b b-m b-full">Раздать роли</button>""" in plate(id),
                "макет «$id» перестал подписывать кнопку «Раздать роли»",
            )
        }
        assertTrue("""text = "Раздать роли",""" in source, "кнопка рассадки названа не по макету")
        assertTrue(""""Дальше"""" !in source, "«Дальше» вернулось на рассадку")
    }

    /**
     * **Места заводят и убирают внизу экрана.** Правило владельца про органы управления:
     * действия живут в нижней части — там, где их достаёт большой палец. Проверяется порядок
     * в разметке: счётчик мест стоит после списка и перед главной кнопкой, а не в шапке
     * рядом с переключателем вида.
     */
    @Test
    fun `счётчик мест стоит внизу, между списком и главной кнопкой`() {
        val screen = source.substringAfter("fun SeatingScreen(").substringBefore("\nprivate fun ")
        val list = screen.indexOf("SeatingView.LIST -> LazyColumn(")
        val counter = screen.indexOf("SeatCounter(")
        val next = screen.indexOf("""text = "Раздать роли",""")

        assertTrue(list in 0 until counter, "счётчик мест поднялся выше списка")
        assertTrue(counter in 0 until next, "счётчик мест оказался ниже главной кнопки")
    }

    /**
     * **Знаки счётчика называются подписью, а не глифом.** Без неё TalkBack читает «минус»
     * и «плюс» — арифметику вместо того, что за столом станет одним стулом меньше. Ровно та же
     * причина, по которой подписаны ▲▼ в строке места.
     */
    @Test
    fun `знаки счётчика мест названы словами`() {
        for (label in listOf("Убрать место", "Добавить место")) {
            assertTrue(
                """contentDescription = "$label"""" in source,
                "знак счётчика мест остался без подписи: TalkBack прочитает фигуру",
            )
        }
    }

    /**
     * **Пара подписанных кнопок вместо знаков не встаёт, и это замер.** «Убрать место»
     * и «Добавить место» ступенью S просят 126.9 и 144.3 dp; вместе с зазором это 279.2 при
     * системном масштабе 1.0 — ещё влезает в 312, — и 341.2 при 1.3, то есть ряд перестаёт
     * помещаться у первого же ведущего, увеличившего шрифт. Знаки ± ширины не меняют вовсе:
     * растёт только число между ними, а ему отведено 28 dp минимума и ни одной границы сверху.
     */
    @Test
    fun `подписанные кнопки мест в строку не встают`() {
        assertDp(126.9f, sButton("Убрать место"))
        assertDp(144.3f, sButton("Добавить место"))

        val row = sButton("Убрать место") + sButton("Добавить место") + GAP
        assertDp(279.2f, row, "две подписанные кнопки и зазор")
        assertTrue(row < inner(360f), "при масштабе 1.0 они бы ещё поместились")

        val bigger = sButton("Убрать место", fontScale = 1.3f) + sButton("Добавить место", fontScale = 1.3f) + GAP
        assertDp(341.2f, bigger, "они же при первом шаге системного масштаба")
        assertTrue(bigger > inner(360f), "замер обязан показать, что при 1.3 ряд уже не влезает")
    }

    /**
     * А **счётчик мест помещается и при системном шрифте вдвое**: «Мест» просит 99 dp,
     * знаки ± по 32, число «24» — 52.8, зазоры 16. Итого 231.8 против 312. Иначе замер выше
     * доказывал бы только то, что одно плохо, ничего не сказав про выбранное.
     */
    @Test
    fun `счётчик мест держится даже при шрифте вдвое`() {
        val row = text("Мест", MafiaType.question, fontScale = 2f) +
            2 * MOVE_SIGN + 2 * GAP +
            maxOf(28f, text("24", MafiaType.count, fontScale = 2f))

        assertDp(231.8f, row, "строка счётчика мест при масштабе 2")
        assertTrue(row < inner(360f), "счётчик мест не помещается при шрифте вдвое")
    }

    // ── Переключатель формы ──────────────────────────────────────────────────────

    /**
     * **Форма из ряда не пропадает.** Довод макета 04d написан про опции круглого стола:
     * выключены, а не спрятаны, иначе при возврате к длинному столу ведущий не найдёт, куда
     * они делись. Экран делал ту же ошибку ступенью выше — прятал весь ряд, когда несущая
     * форма оставалась одна, — и лечится она тем же: ряд стоит всегда, гаснут сегменты.
     */
    @Test
    fun `ряд форм не прячется, когда несущая форма остаётся одна`() {
        assertTrue(
            "Выключены, а не спрятаны" in plate("round"),
            "макет 04d перестал требовать выключать вместо прятать",
        )
        assertTrue(
            "state.tableShapes.size > 1" !in source,
            "ряд форм снова прячется по числу вариантов",
        )
        assertTrue(
            "options = TableShape.OFFERED.map" in source,
            "переключатель показывает не все формы, а подмножество",
        )
        assertTrue(
            "enabled = { it in state.tableShapes }" in source,
            "непроходящие формы перестали гаснуть — либо исчезли, либо стали нажимаемыми",
        )
    }

    /**
     * **Четыре формы в одну строку не встают ни на одном телефоне** — и это замер, а не
     * опасение. Самая длинная подпись «Только напротив» просит 139 dp вместе с полями пилюли,
     * все четыре с зазорами — 394, а внутри полей 24 dp на телефоне 360 остаётся 312.
     *
     * Меряется самая длинная строка, какую слот может показать, а не образец: набор подписей
     * тут конечный и известен целиком, так что «самая длинная» — не оценка.
     */
    @Test
    fun `четыре формы не помещаются в одну строку`() {
        assertDp(139.4f, pill("Только напротив"), "самая длинная подпись формы")
        assertDp(94.6f, pill("С торцами"))
        assertDp(80.3f, pill("Квадрат"))
        assertDp(56.0f, pill("Круг"))

        val row = TableShape.OFFERED.sumOf { pill(shapeTitle(it)).toDouble() } + 3 * GAP
        assertDp(394.3f, row.toFloat(), "четыре пилюли и три зазора")
        assertTrue(row > inner(360f), "замер обязан показать, что в 312 dp это не влезает")
        assertTrue(row > inner(427.6f), "не влезает и на телефоне владельца")
    }

    /**
     * Раз не помещается — ряд обязан **переноситься**, а не обрезаться с края. `Row` в этом
     * месте не ужимает и не переносит: он рисует за пределом и молчит.
     */
    @Test
    fun `ряд форм переносится, а не обрезается`() {
        val segmented = source.substringAfter("private fun <T> Segmented(")
        assertTrue(segmented.isNotEmpty(), "не нашёлся Segmented — проверка смотрит в пустоту")
        assertTrue("FlowRow(" in segmented.take(600), "ряд пилюль перестал переноситься")
    }

    /**
     * **Перенос лечит до конца.** Одной пилюли на строке хватает на самом узком телефоне
     * проекта (320 dp) даже при системном шрифте вдвое: 255 dp против 272. Иначе перенос был
     * бы отсрочкой, а не решением, и подпись всё равно уехала бы за край.
     */
    @Test
    fun `самая длинная подпись помещается в строку одна — даже при шрифте вдвое`() {
        assertDp(254.8f, pill("Только напротив", fontScale = 2f), "«Только напротив» при масштабе 2")
        assertTrue(
            pill("Только напротив", fontScale = 2f) < inner(320f),
            "самая длинная подпись не помещается даже одна — перенос ничего не решает",
        )
    }

    // ── Прозвище на партию ───────────────────────────────────────────────────────

    /**
     * **Два поля в одну строку не встают, и это замер, а не опасение.**
     *
     * На телефоне 360 внутри полей экрана 24 строке остаётся 312; из них номер забирает
     * свой столбец, зазор до поля — 12, стрелки ▲▼ — 32 и ещё 8 на отбивку. Полю остаётся
     * 226.4. Разрезать их пополам с зазором значит дать каждому 77.2 dp под текст — а одна
     * только подсказка «Имя или гость» просит 118.6 **при системном масштабе 1.0**, то есть
     * не помещалась бы в свою же половину у ведущего, ничего не трогавшего в настройках.
     *
     * Меряется самая длинная строка, какую слот обязан показать, а не образец: подсказки
     * заданы кодом и известны целиком.
     */
    @Test
    fun `второе поле в ту же строку не помещается`() {
        assertDp(226.4f, fieldSlot(), "что остаётся полю в строке рассадки на 360 dp")
        assertDp(77.2f, sideBySide(), "текстовая часть каждого из двух полей в ряд")

        assertDp(118.6f, text("Имя или гость"), "подсказка поля имени")
        assertTrue(
            text("Имя или гость") > sideBySide(),
            "замер обязан показать, что подсказка имени в половину строки не влезает",
        )
        // И это не про длинную подсказку: половина строки не держит и обычного имени.
        assertDp(100.6f, text("Александра"))
        assertTrue(text("Александра") > sideBySide(), "в половину строки не влезает даже имя")
    }

    /**
     * Раз в строку не встаёт — прозвище стоит **второй строкой**, и там оба поля получают
     * прежние 194.4 dp под текст. Поле имени от этого не меняется вовсе: занавеска клуба
     * меряется по его ширине, и ужать поле значило бы ужать её.
     */
    @Test
    fun `второй строкой помещается и имя, и прозвище`() {
        assertDp(194.4f, oneField(), "текстовая часть поля, стоящего в строке одно")

        assertTrue(text("Имя или гость") < oneField(), "подсказка имени осталась на месте")
        assertTrue(text("Александра") < oneField())
        assertTrue(text("Крёстная мать") < oneField(), "прозвище в два слова помещается целиком")
    }

    /**
     * **Подсказка прозвища — одно слово.** «Прозвище на партию» просит 177 dp и при масштабе
     * 1.0 ещё помещается, а при 1.3 — уже 230 против 194.4, то есть обрезалась бы ровно
     * у того ведущего, который увеличил системный шрифт. «Прозвище» держится и на удвоенном.
     */
    @Test
    fun `подсказка прозвища выбрана по замеру, а не на слух`() {
        assertDp(230.1f, text("Прозвище на партию", fontScale = 1.3f))
        assertTrue(
            text("Прозвище на партию", fontScale = 1.3f) > oneField(),
            "длинная подсказка обрезалась бы на первом же шаге системного масштаба",
        )

        assertDp(172.9f, text("Прозвище", fontScale = 2f))
        assertTrue(text("Прозвище", fontScale = 2f) < oneField(), "короткая держится и при шрифте вдвое")
        assertTrue(
            """placeholder = { Text("Прозвище") }""" in source,
            "экран подписывает поле прозвища не тем словом, которое померено",
        )
    }

    /**
     * **Под фишкой стола стоит то же имя, каким место назовут ночью.** Схема рисует людей
     * до того, как партия началась, и `SeatNames` там ещё нет — но правило «прозвище, если
     * его взяли» обязано быть одно на оба места, иначе рассадка покажет «Лена», а первая же
     * ночь скажет «Шум». Правило живёт в `Seat.spokenName`, и проверяется тут именно то,
     * что схема зовёт его, а не пишет свой `ifBlank`.
     */
    @Test
    fun `имя под фишкой стола берётся тем же правилом, что и в партии`() {
        assertTrue(
            "TableSchema.nameUnderChip(it.toSeat(spot.seatNo).spokenName)" in source,
            "схема рассадки снова решает сама, каким именем звать место",
        )
        assertTrue(
            "nameUnderChip(it.shortName)" !in source,
            "под фишкой вернулось имя мимо прозвища",
        )
    }

    /** Ширина текста стилем поля ввода: `bodyLarge` темы — это `MafiaType.body` (§3). */
    private fun text(value: String, fontScale: Float = 1f): Float =
        TypeMetrics.width(value, MafiaType.body, fontScale).value

    /** Ширина текста заданным стилем шкалы §3. */
    private fun text(value: String, style: androidx.compose.ui.text.TextStyle, fontScale: Float = 1f): Float =
        TypeMetrics.width(value, style, fontScale).value

    /** Что остаётся полю в строке: экран минус номер, зазоры и стрелки. */
    private fun fieldSlot(): Float =
        inner(360f) - numberColumn() - NUMBER_GAP - ARROWS_GAP - MOVE_SIGN

    /** Текстовая часть поля, стоящего в строке одного. */
    private fun oneField(): Float = fieldSlot() - 2 * FIELD_PAD

    /** Текстовая часть каждого из двух полей, поставленных в строку рядом. */
    private fun sideBySide(): Float = (fieldSlot() - FIELD_GAP) / 2 - 2 * FIELD_PAD

    /** Столбец номера считается замером, а не числом, — как и на самом экране. */
    private fun numberColumn(): Float =
        SeatColumn.width(TypeMetrics.width("16", MafiaType.seatNumber)).value

    /** Ширина кнопки ступени S: подпись её кеглем плюс поля по 16 dp с каждой стороны. */
    private fun sButton(text: String, fontScale: Float = 1f): Float =
        TypeMetrics.width(text, mafiaButtonTextStyle(MafiaButtonSize.S, filled = false), fontScale).value +
            2 * MafiaButtonSize.S.padding.value

    /** Ширина пилюли: подпись стилем `label` плюс поля по 12 dp с каждой стороны. */
    private fun pill(text: String, fontScale: Float = 1f): Float =
        TypeMetrics.width(text, MafiaType.label, fontScale).value + 2 * PILL_PAD

    /** Что остаётся ряду внутри полей экрана 24 dp. */
    private fun inner(screenWidth: Float): Float = screenWidth - 2 * SCREEN_PAD

    private fun assertDp(expected: Float, actual: Float, hint: String = "") {
        assertTrue(
            abs(expected - actual) < 0.1f,
            "$hint: ожидалось $expected dp, замер дал $actual",
        )
    }

    private companion object {
        const val SCREENS = "docs/design/screens.html"

        /** Поля пилюли (`ChoicePill.PAD`) и зазор между ними в `Segmented`. */
        const val PILL_PAD = 12f
        const val GAP = 8f

        /** Поля экрана — 24 dp, и переключатель формы стоит внутри них. */
        const val SCREEN_PAD = 24f

        /** `SeatColumn.GAP` — от номера до поля. */
        const val NUMBER_GAP = 12f

        /** Отбивка поля от колонки стрелок и ширина самой стрелки (`MOVE_SIGN`). */
        const val ARROWS_GAP = 8f
        const val MOVE_SIGN = 32f

        /**
         * Поля `OutlinedTextField` по горизонтали — 16 dp с каждой стороны
         * (`OutlinedTextFieldDefaults.contentPadding`). Текст живёт между ними.
         */
        const val FIELD_PAD = 16f

        /** Зазор, который пришлось бы отдать между двумя полями, поставленными в ряд. */
        const val FIELD_GAP = 8f
    }
}
