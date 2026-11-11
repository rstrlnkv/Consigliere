package me.strlnkv.mafia.app.night

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.common.GameTypeScale
import me.strlnkv.mafia.app.common.SeatGridMetrics

/**
 * **Четыре уступки, и отказа среди них нет** ([[the-game-screens-on-any-phone#A short screen is paid for in a fixed order, and refusal is not in it]]).
 *
 * Прежняя редакция при нехватке места отказывалась вести стол и предлагала убрать игроков.
 * Довод против сильнее вкусового: ведущий не может убрать человека из-за стола, потому что
 * телефон низкий. Стол на шестнадцать обязан показываться **на любом устройстве, где
 * приложение запускается**, включая 320 × 480.
 *
 * Проверяется здесь ровно это: где хватает самой плитки, где нужна лестница шапки, где сетка
 * перестраивается в две строки, и что ниже пола касания раскладка не опускается никогда.
 */
class NightFitTest {

    private fun layout(
        available: Int,
        seats: Int,
        screen: Int = 360,
        scale: GameTypeScale = GameTypeScale.FULL,
    ) = NightRhythm.layout(
        available.dp,
        seats,
        screenWidth = screen.dp,
        rows = NightRhythm.SlotRows(scale),
    )

    private fun tile(available: Int, seats: Int, screen: Int = 360): Dp =
        layout(available, seats, screen).grid.tileHeight

    private fun assertDp(expected: Float, actual: Dp, hint: String = "") {
        assertTrue(abs(actual.value - expected) < 0.5f, "ожидалось $expected dp, получено ${actual.value} dp $hint")
    }

    // ── Первая уступка: платит плитка ────────────────────────────────────────────

    /**
     * **411 × 731 — то, ради чего второй член формулы и появился.** Плитка по ширине там
     * 84.75, четыре ряда просили бы 401 dp вместо нарисованных 344, и лестница из 72 dp
     * дефицит в 86 не закрывает. Платит плитка: 73 по высоте — и экран помещается **без
     * единого шага уплотнения**.
     */
    @Test
    fun `широкий и низкий экран ужимает плитку, а не шапку`() {
        val fit = layout(available = 683, seats = 16, screen = 411)

        assertEquals(28.dp, fit.fit.gapAroundGroup, "шапку трогать не пришлось")
        assertTrue(fit.fit.showWakeVerb)
        assertFalse(fit.fit.ribbonHeadsOnly)
        assertFalse(fit.grid.sideScroll)
        assertFalse(fit.strained)

        assertDp(84.75f, fit.grid.tileWidth, "ширину задаёт экран")
        assertDp(94.2f, SeatGridMetrics.proportionalHeight(fit.grid.tileWidth), "пропорция просила бы столько")
        assertDp(72f, fit.grid.tileHeight, "остаток даёт меньше — он и берётся")
    }

    /**
     * **Ответ проверки перестал стоить экрану уплотнения.** Отдельная карточка резервировала
     * 122 dp на всю ночь, и на 411 × 731 стол на шестнадцать платил за неё зазорами шапки.
     * Слитый слот стоит те же 26, что стоял вопрос: 96 сэкономленных dp — больше, чем даёт
     * вся лестница уплотнения.
     */
    @Test
    fun `ночь с проверками стоит ровно столько же, сколько ночь без них`() {
        assertEquals(26.dp, NightRhythm.QUESTION_SLOT)
        assertEquals(28.dp, layout(available = 683, seats = 16, screen = 411).fit.gapAroundGroup)
    }

    @Test
    fun `стол, который помещается, не ужимают ничем`() {
        val fit = layout(available = 728, seats = 10).fit

        assertEquals(28.dp, fit.gapAroundGroup)
        assertTrue(fit.showWakeVerb)
        assertFalse(fit.ribbonHeadsOnly)
    }

    // ── Вторая уступка: лестница шапки ───────────────────────────────────────────

    /** Первым платят зазором вокруг группы: 28 → 20, минус 16. Реплика и лента целы. */
    @Test
    fun `первыми платят зазоры вокруг группы`() {
        val fit = layout(available = 605, seats = 16).fit

        assertEquals(20.dp, fit.gapAroundGroup)
        assertTrue(fit.showWakeVerb, "верхняя строка реплики дороже зазоров")
        assertFalse(fit.ribbonHeadsOnly)
    }

    /** Вторым — верхняя строка реплики: остаётся имя группы, минус 38. */
    @Test
    fun `вторым уходит глагол, имя группы остаётся`() {
        val fit = layout(available = 570, seats = 16).fit

        assertEquals(20.dp, fit.gapAroundGroup)
        assertFalse(fit.showWakeVerb)
        assertFalse(fit.ribbonHeadsOnly, "лента дороже верхней строки реплики")
    }

    /**
     * Третьим — лента до заголовков: **колонки все, имена ролей уходят**, минус 36.
     * Прежний размен был обратным и худшим: лента лишалась ровно того, ради чего стоит.
     */
    @Test
    fun `лента ужимается последней и теряет имена, а не колонки`() {
        assertTrue(layout(available = 550, seats = 16).fit.ribbonHeadsOnly)
        assertEquals(NightRhythm.RIBBON_HEADS_ONLY, layout(available = 550, seats = 16).fit.ribbon)
        assertEquals(36.dp, NightRhythm.RIBBON - NightRhythm.RIBBON_HEADS_ONLY)
    }

    // ── Третья уступка: две строки с боковой прокруткой ──────────────────────────

    /**
     * **Две строки, а не вертикальная прокрутка.** При боковой **ряд места не меняется
     * никогда**, а вертикальная забирает и строку, и столбец: место уезжает за край целиком,
     * и ведущий теряет обе координаты разом.
     *
     * Форма при этом совпадает с настоящим столом: два ряда лицом к лицу — это раскладка
     * «только напротив» из настройки стола, места 1–8 сверху, 9–16 снизу.
     */
    @Test
    fun `когда лестница кончилась, сетка перестраивается в две строки`() {
        val fit = layout(available = 500, seats = 16)

        assertTrue(fit.grid.sideScroll)
        assertEquals(2, fit.grid.rows)
        assertEquals(8, fit.grid.columns, "восемь мест лицом к лицу с восемью")
        assertFalse(fit.strained)
        assertTrue(fit.grid.tileHeight >= SeatGridMetrics.TARGET)
    }

    /**
     * **Ширина плитки в этом режиме та же.** Ведущий видит ровно ту плитку, к которой привык,
     * и она не сообщает размером, что что-то пошло не так. Ряд при этом шире контента —
     * это и есть боковая прокрутка.
     */
    @Test
    fun `в двух строках плитка сохраняет ширину обычной сетки`() {
        val wide = layout(available = 700, seats = 16)
        val narrow = layout(available = 500, seats = 16)

        assertFalse(wide.grid.sideScroll)
        assertTrue(narrow.grid.sideScroll)
        assertEquals(wide.grid.tileWidth, narrow.grid.tileWidth)
        assertTrue(
            narrow.grid.width > SeatGridMetrics.contentWidth(360.dp),
            "ряд ${narrow.grid.width} обязан быть шире контента — иначе прокручивать нечего",
        )
    }

    /**
     * **Лестница отрабатывает заново.** Две строки — уступка дороже любой ступени шапки,
     * и платить сперва обеими значило бы отдавать шапку там, где хватило бы одной
     * перестройки сетки.
     */
    @Test
    fun `две строки начинают лестницу с самого верха`() {
        val fit = layout(available = 500, seats = 16).fit

        assertEquals(28.dp, fit.gapAroundGroup, "шапка вернулась к нетронутой")
        assertTrue(fit.showWakeVerb)
        assertFalse(fit.ribbonHeadsOnly)
    }

    /** И в двух строках лестница проходится так же, ступень за ступенью. */
    @Test
    fun `в двух строках лестница идёт тем же порядком`() {
        assertEquals(20.dp, layout(available = 480, seats = 16).fit.gapAroundGroup)
        assertFalse(layout(available = 440, seats = 16).fit.showWakeVerb)
        assertTrue(layout(available = 420, seats = 16).fit.ribbonHeadsOnly)
    }

    // ── Четвёртая уступка: пол касания ───────────────────────────────────────────

    /**
     * **Ниже 48 dp раскладка не опускается** — это минимум цели касания M3. Ниже пола сетка
     * прокручивается, но не срезается: молча резать не разрешается нигде.
     */
    @Test
    fun `ниже пола касания раскладка не опускается`() {
        val squeezed = layout(available = 370, seats = 16)

        assertEquals(SeatGridMetrics.FLOOR, squeezed.grid.tileHeight)
        assertTrue(squeezed.strained, "зажатую полом плитку раскладка называет вслух")
        assertTrue(squeezed.grid.sideScroll)
    }

    /** И отказа среди уступок нет ни на одной высоте: раскладка всегда возвращает, что рисовать. */
    @Test
    fun `отказа нет ни на одной высоте`() {
        for (screen in listOf(320, 360, 393, 411, 480)) {
            for (available in 300..900 step 10) {
                val fit = layout(available, seats = 16, screen = screen)

                assertTrue(
                    fit.grid.tileHeight >= SeatGridMetrics.FLOOR,
                    "$screen × $available: плитка ${fit.grid.tileHeight} ниже пола касания",
                )
                assertTrue(
                    fit.grid.columns * fit.grid.rows >= 16,
                    "$screen × $available: в сетке ${fit.grid.columns} × ${fit.grid.rows} ячеек на 16 мест",
                )
            }
        }
    }

    // ── Главная проверка приёмки ─────────────────────────────────────────────────

    /**
     * **320 × 480 со столом на шестнадцать — помещается.** Один из экранов, что обходит проверка «отказа нет
     * ни на одной высоте», и на нём прошлая редакция отказывалась вести даже стол на шесть.
     *
     * Две строки по восемь мест, плитка 62 по ширине в обоих режимах, высота — по остатку.
     * [[design/sizes.html]] считает в этих двух клетках 64.5 и 61.5, и расходится он
     * дважды: вычитает за ступень «верхняя строка реплики» записанные 38 dp там, где
     * на компактной шкале строка стоит 32, и за ступень ленты — 18 там, где убранная полоса ролей стоит 36.
     * Ступень стоит ровно то, что стоит убранное ([[the-game-screens-on-any-phone#A short screen is paid for in a fixed order, and refusal is not in it]]).
     */
    @Test
    fun `на 320 на 480 стол на шестнадцать помещается в обоих режимах навигации`() {
        val gestures = layout(available = 480 - 24 - 24, seats = 16, screen = 320, scale = GameTypeScale.COMPACT)
        val threeButtons = layout(available = 480 - 24 - 48, seats = 16, screen = 320, scale = GameTypeScale.COMPACT)

        for (fit in listOf(gestures, threeButtons)) {
            assertFalse(fit.strained, "плитка зажата полом — стол показан не целиком")
            assertTrue(fit.grid.tileHeight >= SeatGridMetrics.TARGET)
            assertEquals(2, fit.grid.rows)
            assertEquals(8, fit.grid.columns)
            assertDp(62f, fit.grid.tileWidth)
        }

        assertDp(59.5f, gestures.grid.tileHeight, "жесты")
        assertDp(65.5f, threeButtons.grid.tileHeight, "три кнопки")
    }

    // ── Порядок уступок фиксирован ───────────────────────────────────────────────

    /**
     * **Один и тот же стол на одном и том же телефоне выглядит одинаково от партии
     * к партии.** Иначе выученная позиция места перестаёт быть выученной — а выучена она
     * ровно тем, что не меняется.
     *
     * Проверяется чистота: раскладка есть функция от стола, экрана и шкалы, и больше ни
     * от чего. Ни шага ночи, ни состава ролей, ни порядка вызовов среди её входов нет.
     */
    @Test
    fun `одна конфигурация даёт одну раскладку всегда`() {
        for (screen in listOf(320, 360, 411)) {
            for (available in 380..900 step 20) {
                for (seats in listOf(9, 10, 16)) {
                    val first = layout(available, seats, screen)
                    repeat(3) {
                        assertEquals(
                            first,
                            layout(available, seats, screen),
                            "$seats мест на $screen × $available: раскладка не повторилась",
                        )
                    }
                }
            }
        }
    }

    /**
     * И **уступки не откатываются назад**: чем больше высоты, тем дешевле уступка. Свойство
     * не декоративное — без него «порядок фиксирован» означало бы только «порядок не случаен»,
     * а ведущий на более высоком телефоне мог бы получить более бедную раскладку.
     */
    @Test
    fun `больше высоты — не дороже уступка`() {
        for (screen in listOf(320, 360, 393, 411)) {
            for (seats in listOf(9, 10, 12, 16)) {
                var previous = Int.MAX_VALUE
                for (available in 380..900 step 4) {
                    val cost = layout(available, seats, screen).cost
                    assertTrue(
                        cost <= previous,
                        "$seats на $screen × $available: раскладка подорожала с $previous до $cost " +
                            "от лишней высоты",
                    )
                    previous = cost
                }
            }
        }
    }

    /**
     * **Строки «стол не помещается» больше нет ни в ритме, ни в вёрстке.**
     *
     * Task 19, Stage 3, part C, tester's finding 7: once the refusal moved to a resource, the
     * literal this check searched `NightScreen.kt` for was gone along with the word — and
     * `night_scale_refusal_title`'s own Russian value was reworded in the same move, so the
     * old text would not have been found there even before the migration. The check now
     * holds the call ([nightWords]) and the absence of a second, hardcoded string beside it: a
     * returning refusal could still arrive as a literal, bypassing the resource entirely.
     */
    @Test
    fun `отказ не вернулся в исходники`() {
        val night = File(sourceRoot, "me/strlnkv/mafia/app/night/NightScreen.kt")
        val setup = File(sourceRoot, "me/strlnkv/mafia/app/setup/TableSetupScreen.kt")
        assertTrue(night.isFile && setup.isFile, "тест смотрит в пустоту")

        val nightText = night.readText()
        assertTrue(
            "title = nightScreenWords.scaleRefusalTitle" in nightText,
            "the refusal no longer reads its title from values-ru/",
        )
        assertFalse(
            AppSourceTree.russianString("night_scale_refusal_title") in nightText,
            "the refusal came back as a second, hardcoded literal next to the call",
        )
        assertFalse(Regex("""\bmaxSeats\b""").containsMatchIn(AppSourceTree.stripComments(setup.readText(), blankLiterals = true)), "предел стола по высоте экрана вернулся на настройку")
    }

    // ── Замер входит в ритм ──────────────────────────────────────────────────────

    /**
     * **Слот вмещает столько, сколько намерено.** Одна строка реплики в Golos Text при 34 sp
     * занимает 40 dp, а не заданные интерлиньяжем 38: шрифту нужно больше под выносные
     * элементы. Раньше разницу молча срезал `clipToBounds`.
     */
    @Test
    fun `померенная строка растит слот, а не режется об него`() {
        val drawn = NightRhythm.SlotRows()
        val real = NightRhythm.SlotRows(cueRow = 40.dp)

        assertEquals(76.dp, drawn.cueTwoRows)
        assertEquals(80.dp, real.cueTwoRows, "две строки по 40 — это 80, и они не срезаются до 76")
        assertEquals(371.dp, NightRhythm.headerAndControls())
        assertEquals(
            375.dp,
            NightRhythm.headerAndControls(cueSlot = real.cueTwoRows),
            "шапка выросла на замер, а не осталась при своём числе",
        )
    }

    /** Слот никогда не меньше нарисованного: ритм задаёт пол, замер — рост. */
    @Test
    fun `замер меньше нарисованного слот не ужимает`() {
        val tiny = NightRhythm.SlotRows(cueRow = 10.dp, action = 4.dp, question = 6.dp)

        assertEquals(NightRhythm.CUE_SLOT, tiny.cueTwoRows)
        assertEquals(NightRhythm.CUE_ROW, tiny.cueOneRow)
        assertEquals(NightRhythm.ACTION_SLOT, tiny.actionSlot)
        assertEquals(NightRhythm.QUESTION_SLOT, tiny.questionSlot)
    }

    /**
     * Отказ с кнопкой «не масштабировать игровые экраны» остался ровно на своём случае:
     * при системном масштабе плитка зажата полом, **а без него нет**. Тогда кнопка правда
     * чинит экран, и предлагать её — не враньё.
     */
    @Test
    fun `виноват масштаб — тогда, когда без него плитка не зажата полом`() {
        val drawn = NightRhythm.SlotRows(cueRow = 40.dp, action = 16.dp, question = 24.dp)
        val scaled = NightRhythm.SlotRows(cueRow = 90.dp, action = 40.dp, question = 60.dp)

        val at1 = NightRhythm.layout(450.dp, seats = 16, screenWidth = 411.dp, rows = drawn)
        val scaledFit = NightRhythm.layout(450.dp, seats = 16, screenWidth = 411.dp, rows = scaled)

        assertFalse(at1.strained, "на масштабе 1.0 этот стол показан целиком")
        assertTrue(scaledFit.strained, "крупный системный шрифт загоняет плитку под пол")
    }

    /**
     * И обратный случай: низкий экран зажимает плитку **и без всякого масштаба**. Кнопка
     * «не масштабировать» там ничего не чинит, и показывать её было бы враньём.
     */
    @Test
    fun `виноват телефон — тогда, когда и без масштаба плитка зажата`() {
        val drawn = NightRhythm.SlotRows(cueRow = 40.dp, action = 16.dp, question = 24.dp)

        assertTrue(NightRhythm.layout(360.dp, seats = 16, rows = drawn).strained)
    }

    /**
     * **Режим навигации — не мелочь, а другой экран.** Нижний инсет около 24 dp при жестах
     * и около 48 dp при трёх кнопках (цифры теста; [[the-system-bars#The navigation mode is measured, not assumed]]), и разницу первым делом впитывает плитка.
     */
    @Test
    fun `режим навигации меняет плитку, значит доступное меряется, а не угадывается`() {
        val device = 700
        val gestures = device - 24 - 24
        val threeButton = device - 24 - 48

        assertEquals(24, gestures - threeButton, "цена трёх кнопок — 24 dp")
        assertTrue(tile(gestures, seats = 16) > tile(threeButton, seats = 16))
        assertTrue(tile(threeButton, seats = 16) >= SeatGridMetrics.TARGET)
    }

    /**
     * **Лента закреплена на двух строках, и «помещается ли стол» больше не зависит
     * от редактора ролей.** Пока лента росла за самой длинной колонкой, ведущий заводил
     * шестую чёрную роль — и стол, помещавшийся вчера, сегодня нет, без единой видимой
     * причины. Отладить это по жалобе нельзя: причина не на том экране, где симптом.
     */
    @Test
    fun `состав ролей не решает, помещается ли стол`() {
        assertEquals(65.dp, NightRhythm.RIBBON)
        assertEquals(36.dp, NightRhythm.RIBBON_ROLES_HEIGHT, "две строки по 18 — и ни строкой больше")
        assertEquals(29.dp, NightRhythm.RIBBON_HEADS_ONLY, "сжатая лента — заголовки с линейкой")
    }

    /** Лестница даёт 90 dp — 16 + 38 + 36: лента до заголовков вдвое выгоднее прежней. */
    @Test
    fun `лестница целиком стоит 90 dp`() {
        val full = NightRhythm.headerAndControls()
        val tightest = NightRhythm.headerAndControls(
            gapAroundGroup = 20.dp,
            cueSlot = NightRhythm.CUE_ROW,
            ribbon = NightRhythm.RIBBON_HEADS_ONLY,
        )

        assertEquals(90.dp, full - tightest)
    }

    // ── Шапка не платит за пол касания ───────────────────────────────────────────

    /**
     * **Слот вопроса пропадал не из-за замера, а из-за арифметики родителя.**
     *
     * Четвёртая уступка поднимает плитку до пола касания, и рост сетки становится больше
     * остатка, который ей оставила шапка. Разницу забирал не тот, кто её потратил: сетка
     * стояла в `height(grid.height)`, шапка — в `weight(1f)`, и `Column` отрезал лишнее
     * у шапки **с конца**, то есть у вопроса, последнего её слота. `heightIn(min =)` тут
     * бессилен по построению: минимум родительский максимум не переспорит.
     *
     * Числа — снятые на устройстве, 320 × 480 dp, API 37, системный масштаб 1.5, стол
     * на десять: доступного 404, слот вопроса просит 58.5, реплика без глагола 69, лента
     * 73.5. Лестница доходит до последней ступени, остаток сетке — 54.5 dp, а пол касания
     * просит 104. Разница 49.5 и уходила у вопроса: на экране он занимал 9.0 dp из 58.5.
     *
     * Проверяется мутацией: вернуть `gridBox = grid.height` — и шапке снова не хватит
     * ровно этих 49.5.
     */
    @Test
    fun `рамка сетки не залезает в шапку, когда плитку держит пол касания`() {
        val measured = NightRhythm.SlotRows(
            scale = GameTypeScale.COMPACT,
            cueRow = 35.dp,
            action = 21.5f.dp,
            question = 58.5f.dp,
            ribbonHeadRow = 19.5f.dp,
            ribbonRow = 19.5f.dp,
            cue = 70.dp,
            cueNoVerb = 69.dp,
        )
        val fit = NightRhythm.layout(404.dp, seats = 10, screenWidth = 320.dp, rows = measured)

        assertTrue(fit.strained, "на этом экране плитку держит пол касания")
        assertDp(50.5f, NightRhythm.gridSpace(404.dp, fit.fit), "остаток, оставленный шапкой")
        assertDp(104f, fit.grid.height, "рост сетки по полу касания — больше остатка")
        assertDp(50.5f, fit.gridBox, "рамка сетки равна остатку, а не росту")
        assertFalse(fit.headerCramped, "сама шапка на этом экране помещается")

        assertHeaderWhole(available = 404.dp, layout = fit)
    }

    /**
     * И то же правило на всей матрице приёмки: **рамка сетки никогда не больше остатка,
     * а значит шапке всегда достаётся вся сумма её слотов.**
     *
     * Замеры перебираются вместе с экранами: слот, выросший вдвое от системного шрифта, —
     * не крайний случай, а тот самый, на котором дефект и жил.
     */
    @Test
    fun `шапке всегда достаётся вся сумма её слотов`() {
        val measures = listOf(
            NightRhythm.SlotRows(GameTypeScale.FULL),
            NightRhythm.SlotRows(GameTypeScale.COMPACT),
            NightRhythm.SlotRows(
                scale = GameTypeScale.COMPACT,
                cueRow = 35.dp, action = 21.5f.dp, question = 58.5f.dp,
                ribbonHeadRow = 19.5f.dp, ribbonRow = 19.5f.dp, cue = 70.dp, cueNoVerb = 69.dp,
            ),
            NightRhythm.SlotRows(
                scale = GameTypeScale.FULL,
                cueRow = 41.dp, action = 45.5f.dp, question = 81.dp,
                ribbonHeadRow = 24.dp, ribbonRow = 27.dp, cue = 82.dp, cueNoVerb = 82.dp,
            ),
        )

        for (rows in measures) {
            for (screen in listOf(320, 360, 393, 411, 480)) {
                for (seats in listOf(6, 10, 16)) {
                    for (available in 300..900 step 10) {
                        val fit = NightRhythm.layout(available.dp, seats, screen.dp, rows)
                        assertTrue(
                            fit.gridBox <= fit.grid.height,
                            "$screen × $available, мест $seats: рамка ${fit.gridBox} больше самой сетки",
                        )
                        assertHeaderWhole(available.dp, fit)
                    }
                }
            }
        }
    }

    /**
     * Шапке достаётся всё, что осталось от экрана после сетки и нижнего ряда, — и этого
     * обязано хватать на сумму её слотов. Считается ровно так, как считает `Column`:
     * сетка и низ берут своё, остальное отдаётся `weight(1f)`.
     */
    private fun assertHeaderWhole(available: Dp, layout: NightRhythm.NightLayout) {
        val below = NightRhythm.GAP_UNDER_GRID + NightRhythm.CONTROLS + NightRhythm.BOTTOM_PAD
        val header = available - layout.gridBox - below
        val slots = NightRhythm.headerAndControls(
            layout.fit.gapAroundGroup,
            layout.fit.cueSlot,
            layout.fit.ribbon,
            layout.fit.actionSlot,
            layout.fit.questionSlot,
        ) - below
        if (layout.headerCramped) {
            // Шапка не помещается сама по себе — тогда она прокручивается, и сетке
            // не достаётся ничего. Обрезки нет и здесь, но проверять надо другое.
            assertEquals(0.dp, layout.gridBox, "шапке не хватило экрана — сетке достаётся ноль")
            return
        }
        assertTrue(
            header >= slots - 0.01f.dp,
            "шапке достаётся $header при сумме слотов $slots — разницу отрежут у вопроса",
        )
    }

    private val sourceRoot: File = run {
        AppSourceTree.root("app/src/main/kotlin")
    }
}
