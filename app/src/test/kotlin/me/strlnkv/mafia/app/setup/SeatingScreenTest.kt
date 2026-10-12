package me.strlnkv.mafia.app.setup

import androidx.compose.ui.unit.sp
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.common.MafiaButtonSize
import me.strlnkv.mafia.app.common.SeatColumn
import me.strlnkv.mafia.app.common.SeatView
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
        AppSourceTree.repoRoot()
    }

    private val mockups: String by lazy { File(root, SCREENS).readText() }

    private val source: String by lazy {
        File(root, "app/src/main/kotlin/me/strlnkv/mafia/app/setup/SeatingScreen.kt").readText()
    }

    // Task 19, Stage 3: the words a font-metric test measures come from values-ru/
    // by key — a pen-width measurement fed today's English default would stay green while
    // proving the wrong language's layout, since English is shorter than Russian throughout.
    private val words = ShapeWords(
        circle = AppSourceTree.russianString("setup_form_circle"),
        square = AppSourceTree.russianString("setup_form_square"),
        oblong = AppSourceTree.russianString("setup_form_oblong"),
        whole = AppSourceTree.russianString("setup_seating_whole"),
        facing = AppSourceTree.russianString("setup_seating_facing"),
        withHeads = AppSourceTree.russianString("setup_shape_with_heads"),
        facingOnly = AppSourceTree.russianString("setup_shape_facing_only"),
    )
    private val seatCountLabel = AppSourceTree.russianString("setup_seat_count_label")
    private val removeSeatLabel = AppSourceTree.russianString("setup_remove_seat_action")
    private val addSeatLabel = AppSourceTree.russianString("setup_add_seat_action")
    private val nameOrGuestPlaceholder = AppSourceTree.russianString("setup_name_or_guest_placeholder")
    private val nicknamePlaceholder = AppSourceTree.russianString("setup_nickname_placeholder")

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
        // Строка стала условной: на её месте появляется заметка про тёзок, когда имён
        // за столом не хватает так же, как раньше не хватало мест. Task 19, Stage 3: слово
        // само переехало в values-ru/, и здесь проверяются оба конца переезда —
        // вызов правильного ключа в экране и текст ключа в русском ресурсе.
        assertTrue(
            "twins ?: stringResource(R.string.setup_seated_of_required, state.seatedCount, state.requiredCount)" in source,
            "экран называет счётчик не так, как макет 04",
        )
        assertEquals(
            "занято %1\$d из %2\$d",
            AppSourceTree.russianString("setup_seated_of_required"),
            "русский текст счётчика разошёлся с макетом 04",
        )
    }

    /**
     * **Кнопка называет, куда ведёт, а не то, что она следующая.** «Дальше» верно на любом
     * экране и потому не говорит ничего.
     *
     * Правило то же, что и раньше, а ответ у него теперь другой: партия начинается с людей,
     * рассадка стоит **перед** составом стола, и за ней идёт он, а не раздача ролей. Подпись
     * «Раздать роли» уехала вместе с ним на следующий экран (`TableSetupScreenTest`).
     *
     * **Макеты 04–04d этого хода ещё не знают** и подписывают кнопку рассадки «Раздать роли»
     * — как и плита 03, где под составом стола стоит «Дальше». Сверять подпись с ними здесь
     * поэтому нечем: они описывают прежний порядок экранов целиком, вплоть до подписи под
     * счётчиком («место существует с момента, когда задано число игроков»), и правит их
     * владелец, а не эта проверка.
     */
    @Test
    fun `кнопка внизу рассадки называет, куда ведёт`() {
        // Task 19, Stage 3: слово переехало в ресурс, заимствованный `R.string.deal_table_setup`
        // (`deal/DealScreen.kt` назвало его первым), а не набрано здесь заново.
        assertTrue(
            "text = stringResource(R.string.deal_table_setup)," in source,
            "кнопка рассадки перестала называть, куда ведёт",
        )
        assertTrue(""""Дальше"""" !in source, "«Дальше» вернулось на рассадку")
        assertTrue(
            """text = "Раздать роли",""" !in source,
            "рассадка снова обещает раздачу ролей, хотя за ней стоит состав стола",
        )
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
        val list = screen.indexOf("SeatView.LIST -> LazyColumn(")
        val counter = screen.indexOf("SeatCounter(")
        val next = screen.indexOf("text = stringResource(R.string.deal_table_setup),")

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
        for (variable in listOf("removeSeatDescription", "addSeatDescription")) {
            assertTrue(
                "contentDescription = $variable" in source,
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
        assertDp(126.9f, sButton(removeSeatLabel))
        assertDp(144.3f, sButton(addSeatLabel))

        val row = sButton(removeSeatLabel) + sButton(addSeatLabel) + GAP
        assertDp(279.2f, row, "две подписанные кнопки и зазор")
        assertTrue(row < inner(360f), "при масштабе 1.0 они бы ещё поместились")

        val bigger = sButton(removeSeatLabel, fontScale = 1.3f) + sButton(addSeatLabel, fontScale = 1.3f) + GAP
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
        val row = text(seatCountLabel, MafiaType.question, fontScale = 2f) +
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
     *
     * Правило пережило разделение на две оси и относится теперь к первой из них: формы
     * стола стоят все три всегда.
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
            "options = TableForm.entries.map" in source,
            "переключатель форм показывает не все формы, а подмножество",
        )
        assertTrue("enabled = { it in forms }" in source, "непроходящие формы перестали гаснуть")
    }

    /**
     * **Две оси, а не плоский ряд из четырёх.**
     *
     * «С торцами» и «Только напротив» — один и тот же длинный стол, за которым сели двумя
     * способами. Стоя в одном ряду с кругом и квадратом, они читались как две разные мебели,
     * и ведущему приходилось держать в голове произведение двух вопросов вместо каждого
     * по отдельности.
     *
     * Вторая ось у круга и квадрата **отсутствует, а не спрятана**: за круглым столом
     * торцов нет, и `seating` там `null` — вопрос не задаётся. Это не то же самое, что
     * выключенный сегмент из правила выше: выключают вариант, которого этот стол не несёт,
     * а здесь нет самого вопроса.
     */
    @Test
    fun `форма и рассадка разведены по осям`() {
        assertEquals(TableForm.OBLONG, TableShape.WITH_HEADS.form)
        assertEquals(TableForm.OBLONG, TableShape.FACING_ONLY.form)
        assertEquals(TableSeating.WHOLE, TableShape.WITH_HEADS.seating)
        assertEquals(TableSeating.FACING, TableShape.FACING_ONLY.seating)
        assertEquals(null, TableShape.CIRCLE.seating, "у круга торцов нет — вопрос не задаётся")
        assertEquals(null, TableShape.SQUARE.seating, "у квадрата тоже")

        // Разложение и сборка обязаны сходиться на всех четырёх фигурах: разойдясь,
        // они молча меняли бы форму стола при переключении соседней оси.
        for (shape in TableShape.entries) {
            assertEquals(shape, tableShapeOf(shape.form, shape.seating), "$shape не собирается обратно")
        }
    }

    /**
     * **Плоский ряд из четырёх не встал бы ни на одном телефоне** — и это замер, а не
     * опасение. Самая длинная подпись «Только напротив» просит 139 dp вместе с полями
     * пилюли, все четыре с зазорами — 394, а внутри полей 24 dp на телефоне 360 остаётся
     * 312. Замер сохранён: он и есть вторая причина развести оси, помимо смысла.
     *
     * Разведённые оси меряются тем же способом. Ряд форм помещается, ряд рассадки —
     * почти: «Друг напротив друга» длиннее всего, что было в плоском ряду, и перенос
     * пилюль остаётся нужен ему одному.
     */
    @Test
    fun `оси меряются, и перенос пилюль всё ещё нужен`() {
        val плоский = TableShape.OFFERED.sumOf { pill(shapeTitle(it, words)).toDouble() } + 3 * GAP
        assertDp(394.3f, плоский.toFloat(), "четыре пилюли и три зазора")
        assertTrue(плоский > inner(360f), "замер обязан показать, что в 312 dp это не влезало")

        val формы = TableForm.entries.sumOf { pill(formTitle(it, words)).toDouble() } + 2 * GAP
        assertTrue(формы < inner(360f), "ряд форм не помещается в 312 dp: $формы")

        val рассадка = TableSeating.entries.sumOf { pill(seatingTitle(it, words)).toDouble() } + GAP
        assertTrue(
            рассадка > inner(320f),
            "ряд рассадки стал помещаться на 320 dp — перенос пилюль можно пересматривать",
        )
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
     * **Пилюля набрана 13 sp, а не 14 ступени XS, — и это плата, а не оплошность.**
     *
     * Рост у пилюли тот же 32, что у ступени XS, и кегль 14 у этой ступени объявлен в `MafiaButtonSize.XS` (`common/Buttons.kt`; лесенка — `ARCHITECTURE.md § The button ladder`).
     * Соблазн выровнять велик, и внешний разбор дизайна его уже предлагал. Проверка стоит
     * здесь затем, что довод против — арифметический, а в коде он не виден: 14 sp уводят
     * самую длинную подпись за край **самого узкого телефона проекта при системном шрифте
     * вдвое**, то есть ровно в том случае, ради которого пилюли и научили переноситься.
     *
     * Считается тем же замерщиком, что и всё остальное: если однажды 14 sp начнут
     * помещаться (укоротится подпись, вырастет минимальная ширина), тест покраснеет
     * и разрешит выравнивание — а до тех пор объясняет отказ числом.
     */
    @Test
    fun `кегль пилюли меньше кнопочного, потому что кнопочный не помещается`() {
        val fourteen = TypeMetrics.width(words.facingOnly, MafiaType.label.copy(fontSize = 14.sp), 2f).value +
            2 * PILL_PAD

        assertTrue(
            pill(words.facingOnly, fontScale = 2f) < inner(320f),
            "13 sp перестал помещаться — тогда экран сломан, а не кегль",
        )
        assertTrue(
            fourteen > inner(320f),
            "14 sp теперь помещается ($fourteen против ${inner(320f)}) — кегль пилюли можно " +
                "поднять до ступени XS, и этот тест пора убрать",
        )
    }

    /**
     * **Перенос лечит до конца.** Одной пилюли на строке хватает на самом узком телефоне
     * проекта (320 dp) даже при системном шрифте вдвое: 255 dp против 272. Иначе перенос был
     * бы отсрочкой, а не решением, и подпись всё равно уехала бы за край.
     */
    @Test
    fun `самая длинная подпись помещается в строку одна — даже при шрифте вдвое`() {
        assertDp(254.8f, pill(words.facingOnly, fontScale = 2f), "«Только напротив» при масштабе 2")
        assertTrue(
            pill(words.facingOnly, fontScale = 2f) < inner(320f),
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

        assertDp(118.6f, text(nameOrGuestPlaceholder), "подсказка поля имени")
        assertTrue(
            text(nameOrGuestPlaceholder) > sideBySide(),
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

        assertTrue(text(nameOrGuestPlaceholder) < oneField(), "подсказка имени осталась на месте")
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

        assertDp(172.9f, text(nicknamePlaceholder, fontScale = 2f))
        assertTrue(text(nicknamePlaceholder, fontScale = 2f) < oneField(), "короткая держится и при шрифте вдвое")
        assertTrue(
            "placeholder = { Text(stringResource(R.string.setup_nickname_placeholder)) }" in source,
            "экран подписывает поле прозвища не тем словом, которое померено",
        )
    }

    /**
     * **Под фишкой стола стоит то же имя, каким место назовут ночью.** Схема рисует людей
     * до того, как партия началась, и `SeatNames` там ещё нет — но правило «прозвище, если
     * его взяли» обязано быть одно на оба места, иначе рассадка покажет «Лена», а первая же
     * ночь скажет «Шум».
     *
     * С тёзками правило переехало в `Twins.tableNames`: приписка фамилии зависит от соседей
     * по столу, а `Seat.spokenName` знает только своё место. Схема зовёт ту же функцию,
     * что и `SeatingViewModel.seats`, и считает её один раз на весь стол.
     */
    @Test
    fun `имя под фишкой стола берётся тем же правилом, что и в партии`() {
        assertTrue(
            "val names = tableNames(slots)" in source,
            "схема рассадки снова решает сама, каким именем звать место",
        )
        assertTrue(
            "val name = names.getOrNull(index)?.takeIf { it.isNotBlank() }" in source,
            "под фишкой имя берётся мимо общего правила стола",
        )
        assertTrue(
            "it.shortName" !in source,
            "под фишкой вернулось имя мимо прозвища",
        )
    }

    /**
     * **Длинное имя под фишкой обрезается растушёвкой, а не пропадает.**
     *
     * Прежнее правило звалось «целиком или никак», и «никак» означало место с одним номером:
     * «Александрина» просит 74 dp при 11 sp, а колонка имени на схеме — 52. Довод «обрезок
     * врёт про длину» верен, но пустое место врёт сильнее — оно молчит ровно тогда, когда
     * ведущий ищет человека за столом глазами. Замер на телефоне владельца: из десяти
     * подписей на схеме не было видно трёх.
     *
     * Проверяется и то, что окно берётся **колонкой имени**, а не шириной плитки места:
     * у схемы стола своё окно, и шире 52 dp ячейки начнут наезжать друг на друга —
     * это стережёт `TableSchemaTest`.
     *
     * Мутация: вернуть `TableSchema.nameUnderChip` — тест краснеет.
     */
    @Test
    fun `длинное имя под фишкой едет, а не исчезает`() {
        assertTrue(
            "ScrollingName(" in source,
            "подпись под фишкой снова рисуется сама — длинное имя опять пропадёт",
        )
        assertTrue(
            "window = (TableSchema.NAME_COLUMN_DP * scale).dp" in source,
            "окно имени под фишкой считается не колонкой имени",
        )
        assertTrue(
            "nameUnderChip" !in source,
            "вернулось правило «целиком или никак» — место снова останется с одним номером",
        )
    }

    /** Ширина текста стилем поля ввода: `bodyLarge` темы — это `MafiaType.body` (`ARCHITECTURE.md § The type scale`). */
    private fun text(value: String, fontScale: Float = 1f): Float =
        TypeMetrics.width(value, MafiaType.body, fontScale).value

    /** Ширина текста заданным стилем шкалы (`ARCHITECTURE.md § The type scale`). */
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

    /**
     * Пока клавиатура поднята, набор мест уходит с экрана.
     *
     * Приложение стоит под `safeDrawingPadding`: клавиатура забирает высоту у всего окна,
     * а низ рассадки ростом 178 dp оставался на месте — и списку на 411 × 891 доставалось
     * 196 dp, полторы строки места из восьми, которые ведущий как раз и вводит. Ни один
     * из трёх контролов низа с поднятой клавиатурой не трогают: мест не прибавляют посреди
     * набора имени, а «Заполнить из клуба» заполняет список разом и клавиатуре предшествует.
     *
     * Кнопки внизу под условие не попадают: ими из набора выходят, и спрятать их значило бы
     * запереть ведущего в списке.
     */
    @Test
    fun `набор мест уходит, пока поднята клавиатура`() {
        assertTrue("val keyboardUp = WindowInsets.ime.getBottom" in source, "экран перестал знать про клавиатуру")
        assertTrue("if (!keyboardUp) Row(" in source, "счётчик мест остаётся под клавиатурой")
        assertTrue(
            "if (!keyboardUp && state.shownView == SeatView.LIST" in source,
            "«Заполнить из клуба» остаётся под клавиатурой",
        )
        assertTrue("if (!keyboardUp) {" in source, "отчёт о наборе остаётся под клавиатурой")

        val bottom = source.substringAfter("BottomRow(")
        assertTrue("keyboardUp" !in bottom, "кнопки внизу спрятали вместе с набором — выйти из списка стало нечем")
    }

    /**
     * **Поля стола связаны клавишей «Далее».**
     *
     * Без неё ведущий шёл по столу тапом: набрал имя, ткнул в поле ниже. Тыкать приходится
     * по строке, до которой ещё надо докрутить, — а прокрутка уносит строку с фокусом
     * за край, `LazyColumn` разбирает её композицию, фокус пропадает вместе с ней,
     * и клавиатура закрывается. Следующий тап открывает её заново: замер серией кадров
     * дал один кадр без клавиатуры сразу после тапа и с клавиатурой дальше.
     *
     * «Далее» ведёт фокус вниз сама и подкручивает список к следующему полю, так что
     * строка с фокусом за край не уезжает вовсе. На последнем поле двигаться некуда —
     * тогда клавиатура убирается, а не висит над готовым столом.
     */
    @Test
    fun `поля стола связаны клавишей «Далее»`() {
        assertTrue("ImeAction.Next" in source, "поля рассадки снова заканчиваются кнопкой «Готово»")
        assertEquals(
            2,
            Regex("keyboardOptions = SEAT_FIELD").findAll(source).count(),
            "клавишу «Далее» получили не оба поля строки — обход стола прервётся на первом же",
        )
        assertTrue(
            "if (!focus.moveFocus(FocusDirection.Down)) keyboard?.hide()" in source,
            "на последнем поле клавиатура снова остаётся висеть",
        )
    }
}
