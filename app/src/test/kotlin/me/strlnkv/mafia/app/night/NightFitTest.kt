package me.strlnkv.mafia.app.night

import androidx.compose.ui.unit.Dp
import java.io.File
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.common.SeatGridMetrics

/**
 * Стол на шестнадцать на шаге проверки не помещается ни на одном телефоне (§7а) — но
 * **лестница уплотнения недостаточна по построению**, и это главная находка проверки.
 *
 * Лестница ужимает шапку и даёт фиксированные 72 dp. Дефицит фиксированным не является:
 * плитка растёт с шириной, ряды растут с плиткой, бюджет высоты не растёт. Худший случай —
 * широкий и низкий экран, и это не экзотика, а целое поколение 16:9: на 411 × 731 четыре
 * ряда просят 401 dp вместо нарисованных 344, нужно 852 при доступных 683, и после всей
 * лестницы не хватает 86 dp, которых в ней нет и не будет.
 *
 * Поэтому ужимается **плитка**, а лестница добирает ей высоты. Проверяется здесь ровно это:
 * где плитка справляется сама, где ей нужна лестница и где отказ становится **посчитанным,
 * а не полученным обрезкой**.
 */
class NightFitTest {

    private fun fit(
        available: Int,
        seats: Int,
        answer: Boolean = false,
        screen: Int = 360,
    ) = NightRhythm.fit(available.dp, seats, answerSlot = answer, screenWidth = screen.dp)

    /** Плитка, которую в итоге получит сетка на этом экране: то, что нарисует `SeatGrid`. */
    private fun tile(
        available: Int,
        seats: Int,
        answer: Boolean = false,
        screen: Int = 360,
    ): Dp {
        val fit = fit(available, seats, answer, screen)
        val columns = SeatGridMetrics.columns(seats)
        return SeatGridMetrics.tileHeight(
            tileWidth = SeatGridMetrics.tileWidthOnScreen(screen.dp, columns),
            gridHeight = NightRhythm.gridSpace(available.dp, answer, fit),
            rows = SeatGridMetrics.rows(seats, columns),
        )
    }

    private fun assertDp(expected: Float, actual: Dp, hint: String = "") {
        assertTrue(abs(actual.value - expected) < 0.5f, "ожидалось $expected dp, получено ${actual.value} dp $hint")
    }

    // ── Худший случай: широкий и низкий ──────────────────────────────────────────

    /**
     * **411 × 731 — то, ради чего второй член формулы и появился.** Плитка по ширине там
     * 84.75, четыре ряда просят 401 dp вместо 344, и лестница из 72 dp не закрывает дефицит
     * в 86. Плитка по высоте даёт 68 — и экран помещается **без единого шага уплотнения**.
     */
    @Test
    fun `широкий и низкий экран ужимает плитку, а не шапку`() {
        val fit = fit(available = 683, seats = 16, screen = 411)

        assertEquals(28.dp, fit.gapAroundGroup, "шапку трогать не пришлось")
        assertTrue(fit.showWakeVerb)
        assertFalse(fit.ribbonSingleRow)
        assertTrue(fit.fits)

        assertDp(84.75f, SeatGridMetrics.tileWidthOnScreen(411.dp), "плитка по ширине")
        assertDp(94.2f, SeatGridMetrics.proportionalHeight(84.75.dp), "пропорция просила бы столько")
        assertDp(76f, tile(available = 683, seats = 16, screen = 411), "остаток даёт меньше — он и берётся")
    }

    /**
     * Тот же экран на шаге проверки: 46.8 — ниже пола 56. Отказ **посчитан**, а не получен
     * обрезкой, и лестница до него доходит честно, шаг за шагом.
     */
    @Test
    fun `на шаге проверки там же плитка уходит под пол, и лестница добирает ей высоту`() {
        // Без уплотнения бюджет ряда даёт 46.8 — ровно то число, которым §7а объявляет отказ.
        val untouched = NightRhythm.gridSpace(
            683.dp,
            answerSlot = true,
            fit = NightRhythm.fit(1000.dp, seats = 16, answerSlot = true, screenWidth = 411.dp),
        )
        assertDp(
            52f,
            SeatGridMetrics.tileHeight(SeatGridMetrics.tileWidthOnScreen(411.dp), untouched, rows = 4),
            "плитка до уплотнения",
        )

        val fit = fit(available = 683, seats = 16, answer = true, screen = 411)

        assertEquals(20.dp, fit.gapAroundGroup)
        assertTrue(fit.showWakeVerb, "одной ступени хватило")
        assertFalse(fit.ribbonSingleRow, "лента цела — платить ею не пришлось")
        assertTrue(fit.fits)
        assertTrue(tile(683, 16, answer = true, screen = 411) >= SeatGridMetrics.TARGET)
    }

    // ── Лестница: порядок фиксирован ─────────────────────────────────────────────

    @Test
    fun `стол, который помещается, не ужимают ничем`() {
        val fit = fit(available = 728, seats = 10)

        assertEquals(28.dp, fit.gapAroundGroup)
        assertTrue(fit.showWakeVerb)
        assertFalse(fit.ribbonSingleRow)
        assertTrue(fit.fits)
    }

    /** Первым платят зазором вокруг группы: 28 → 20, минус 16. Реплика и лента целы. */
    @Test
    fun `первыми платят зазоры вокруг группы`() {
        val fit = fit(available = 690, seats = 16, answer = true)

        assertEquals(20.dp, fit.gapAroundGroup)
        assertTrue(fit.showWakeVerb, "верхняя строка реплики дороже зазоров")
        assertFalse(fit.ribbonSingleRow)
        assertTrue(fit.fits)
    }

    /** Вторым — верхняя строка реплики: остаётся имя группы, минус 38. */
    @Test
    fun `вторым уходит глагол, имя группы остаётся`() {
        val fit = fit(available = 660, seats = 16, answer = true)

        assertEquals(20.dp, fit.gapAroundGroup)
        assertFalse(fit.showWakeVerb)
        assertFalse(fit.ribbonSingleRow, "лента дороже верхней строки реплики")
        assertTrue(fit.fits)
    }

    /** Третьим — лента в одну строку, только текущая фаза: минус 18, а не 29. */
    @Test
    fun `лента ужимается последней`() {
        val fit = fit(available = 635, seats = 16, answer = true)

        assertTrue(fit.ribbonSingleRow)
        assertTrue(fit.fits)
    }

    /**
     * Ниже лестницы — отказ. Молча резать не разрешается нигде: раскладка говорит
     * `fits = false`, и экран обязан сказать об этом словами.
     */
    @Test
    fun `короткий экран доходит до конца лестницы и говорит об этом`() {
        val fit = fit(available = 600, seats = 16, answer = true)

        assertFalse(fit.fits)
        assertEquals(20.dp, fit.gapAroundGroup, "ужато всё, что можно ужать")
        assertFalse(fit.showWakeVerb)
        assertTrue(fit.ribbonSingleRow)
    }

    /** На большом экране тот же стол не ужимается ничем. */
    @Test
    fun `на высоком телефоне тот же стол сохраняет всё`() {
        val fit = fit(available = 820, seats = 16, answer = true, screen = 393)

        assertEquals(28.dp, fit.gapAroundGroup)
        assertTrue(fit.showWakeVerb)
        assertFalse(fit.ribbonSingleRow)
        assertTrue(fit.fits)
    }

    /**
     * Порядок фиксирован намеренно: раскладка обязана зависеть только от стола и экрана,
     * а не от того, какой шаг сейчас открыт. Иначе шапка перестраивалась бы посреди ночи.
     */
    @Test
    fun `лестница решается столом и экраном, а не удачей`() {
        repeat(3) {
            assertEquals(fit(available = 660, seats = 16, answer = true), fit(available = 660, seats = 16, answer = true))
        }
    }

    /**
     * **Режим навигации — не мелочь, а другой экран.** Нижний инсет около 24 dp при жестах
     * и около 48 dp при трёх кнопках (§7б). Раньше разница читалась по ступеням лестницы;
     * теперь её первым делом впитывает плитка — и именно поэтому замер стал важнее, а не
     * менее важен: подставь сюда высоту устройства, и оба ведущих получат чужую плитку.
     */
    @Test
    fun `режим навигации меняет плитку, значит доступное меряется, а не угадывается`() {
        val device = 800
        val gestures = device - 24 - 24
        val threeButton = device - 24 - 48

        assertEquals(24, gestures - threeButton, "цена трёх кнопок — 24 dp")

        val withGestures = tile(gestures, seats = 16, answer = true)
        val withButtons = tile(threeButton, seats = 16, answer = true)

        assertTrue(withGestures > withButtons, "три кнопки обязаны стоить плитке высоты")
        assertTrue(withButtons >= SeatGridMetrics.TARGET, "и всё же стол ведут в обоих режимах")
    }

    /**
     * Ровно та высота, где режимы расходятся уже раскладкой: жестам хватает плитки,
     * трём кнопкам приходится звать лестницу.
     */
    @Test
    fun `на границе режим навигации расходится и лестницей`() {
        val withGestures = fit(available = 690, seats = 16, answer = true)
        val withButtons = fit(available = 666, seats = 16, answer = true)

        assertTrue(withGestures.showWakeVerb)
        assertFalse(withButtons.showWakeVerb)
        assertTrue(withGestures.fits && withButtons.fits)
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
        assertEquals(47.dp, NightRhythm.RIBBON_SINGLE_ROW, "третий шаг лестницы — минус 18, а не 29")
    }

    /** Лестница даёт 72 dp — 16 + 38 + 18, — а не 83: третий шаг был описан неверно. */
    @Test
    fun `лестница целиком стоит 72 dp`() {
        val full = NightRhythm.headerAndControls()
        val tightest = NightRhythm.headerAndControls(
            gapAroundGroup = 20.dp,
            cueSlot = NightRhythm.CUE_ROW,
            ribbon = NightRhythm.RIBBON_SINGLE_ROW,
        )

        assertEquals(72.dp, full - tightest)
    }

    // ── Замер входит в ритм ──────────────────────────────────────────────────────

    /**
     * **Слот вмещает столько, сколько намерено.** Одна строка реплики в Golos Text при 34 sp
     * занимает 40 dp, а не заданные интерлиньяжем 38: шрифту нужно больше под выносные
     * элементы. Раньше разницу молча срезал `clipToBounds`.
     *
     * Замер не отменяет ритм, а входит в него: слот растёт, шапка выше, сетке меньше.
     */
    @Test
    fun `померенная строка растит слот, а не режется об него`() {
        val drawn = NightRhythm.SlotRows()
        val real = NightRhythm.SlotRows(cueRow = 40.dp)

        assertEquals(76.dp, drawn.cueTwoRows)
        assertEquals(80.dp, real.cueTwoRows, "две строки по 40 — это 80, и они не срезаются до 76")
        assertEquals(355.dp, NightRhythm.headerAndControls())
        assertEquals(
            359.dp,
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
     * Ровно тот случай, ради которого отказ показывается с кнопкой: при системном масштабе
     * стол не помещается, **а без него помещается**. Тогда «не масштабировать игровые экраны»
     * действительно чинит экран, и предлагать её — не враньё.
     *
     * Числа замера линейны только на API 33 и ниже; здесь они подставлены прямо, потому что
     * проверяется правило, а не кривая масштабирования конкретной версии Android.
     */
    @Test
    fun `виноват масштаб — тогда, когда без него стол помещается`() {
        val drawn = NightRhythm.SlotRows(cueRow = 40.dp, action = 16.dp, question = 24.dp)
        val scaled = NightRhythm.SlotRows(cueRow = 60.dp, action = 24.dp, question = 36.dp)

        val at1 = NightRhythm.fit(650.dp, seats = 16, answerSlot = true, screenWidth = 411.dp, rows = drawn)
        val scaledFit = NightRhythm.fit(650.dp, seats = 16, answerSlot = true, screenWidth = 411.dp, rows = scaled)

        assertTrue(at1.fits, "на масштабе 1.0 этот стол ведут")
        assertFalse(scaledFit.fits, "крупный системный шрифт его отбирает")
    }

    /**
     * И обратный случай: короткий экран не помещает стол **и без всякого масштаба**. Кнопка
     * «не масштабировать» там ничего не чинит, и показывать её было бы враньём — экран
     * говорит «стол не помещается» и прокручивает сетку.
     */
    @Test
    fun `виноват телефон — тогда, когда и без масштаба не помещается`() {
        val drawn = NightRhythm.SlotRows(cueRow = 40.dp, action = 16.dp, question = 24.dp)

        assertFalse(NightRhythm.fit(568.dp, seats = 16, answerSlot = true, rows = drawn).fits)
    }

    /**
     * **Слот ответа резервируется ночью, а не шагом.**
     *
     * `fit` всегда считал бюджет по `hasCheckStep` — «бывают ли в этой ночи проверки», —
     * а рисовал экран слот только на самом шаге проверки. Пока плитка была фиксированной,
     * расхождение пряталось в прокрутке; со второй половиной формулы §7а оно вылезло наружу:
     * на 411 × 731 на шагах дона и шерифа плитка ужималась с 78 до 57, и первый ряд уезжал
     * на 84 dp вниз — та самая **сетка, съехавшая между шагами**, которой §7 не разрешает.
     *
     * Проверяется исходный текст: на скриншоте одного шага съехавшая сетка выглядит просто
     * как сетка.
     */
    @Test
    fun `слот ответа резервирует ночь, а не шаг`() {
        val night = File(sourceRoot, "me/strlnkv/mafia/app/night/NightScreen.kt")
        assertTrue(night.isFile, "не найден ${night.path} — тест смотрит в пустоту")

        val line = night.readLines().firstOrNull { it.trimStart().startsWith("val reserveAnswer") }

        assertEquals(
            "val reserveAnswer = hasCheckStep",
            line?.trim(),
            "резерв слота ответа снова зависит от текущего шага — сетка поедет между шагами",
        )

        assertEquals(
            96.dp,
            NightRhythm.gridSpace(700.dp, answerSlot = false, fit = fit(700, 16, answer = true)) -
                NightRhythm.gridSpace(700.dp, answerSlot = true, fit = fit(700, 16, answer = true)),
            "и цена этого резерва — те самые 96 dp, которые считает ритм",
        )
    }

    private val sourceRoot: File = run {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null && !File(dir, "app/src/main/kotlin").isDirectory) {
            dir = dir.parentFile
        }
        File(dir ?: File("."), "app/src/main/kotlin")
    }

    // ── Предельный стол ──────────────────────────────────────────────────────────

    /**
     * **560 dp не были порогом.** Прошлая редакция объявила «ниже 560 доступной высоты стол
     * больше десяти не ведём» — очередная невычисленная константа того же рода, что «до 130 %
     * всё целое» и «диагональ 1.5 dp». Счёт показывает обратное: при ровно 560 доступных стол
     * на шестнадцать в обычном шаге помещается, плитка встаёт на 56.9 после всей лестницы.
     *
     * То есть старая константа врала в обе стороны: и запрещала помещающееся, и разрешала
     * непомещающееся.
     */
    @Test
    fun `при 560 доступных стол на шестнадцать помещается`() {
        assertTrue(fit(560, seats = 16).fits, "прошлая редакция резала этот стол до десяти")
        assertDp(58.75f, tile(560, seats = 16), "плитка после лестницы — на волосок над целью")

        assertTrue(NightRhythm.maxSeats(560.dp, 360.dp, ceiling = 24) >= 16)
    }

    /**
     * **Предельный стол — исход счёта, а не строка таблицы.** Проверяется главное свойство:
     * то, что обещано на настройке стола, и то, что потом помещается в мастере ночи, —
     * одно и то же число, посчитанное одним кодом.
     *
     * Ширины 320…480 — вся полоса выпускаемых телефонов; высоты берутся с шагом, потому что
     * порог свой у каждой пары «экран — стол», и одна ширина проверила бы одну строку.
     */
    @Test
    fun `предельный стол совпадает с тем, что реально помещается`() {
        for (screen in listOf(320, 360, 393, 411, 448, 480)) {
            for (available in 400..900 step 20) {
                val max = NightRhythm.maxSeats(available.dp, screen.dp, ceiling = 24)

                if (max > 0) {
                    assertTrue(
                        fit(available, seats = max, screen = screen).fits,
                        "обещали $max мест на $screen × $available, а они не помещаются",
                    )
                }
                if (max < 24) {
                    assertFalse(
                        fit(available, seats = max + 1, screen = screen).fits,
                        "на $screen × $available помещается больше $max — обещание занижено",
                    )
                }
            }
        }
    }

    /**
     * Предел не перескакивает: экран растёт — стол не уменьшается. Свойство не декоративное,
     * а то самое, из-за которого перебор сверху вниз вообще имеет право быть ответом:
     * если бы больший стол мог помещаться там, где меньший нет, «самый большой помещающийся»
     * не значило бы «все до него тоже помещаются».
     */
    @Test
    fun `предельный стол растёт вместе с экраном`() {
        for (screen in listOf(320, 360, 393, 411, 448, 480)) {
            var previous = 0
            for (available in 400..900 step 20) {
                val max = NightRhythm.maxSeats(available.dp, screen.dp, ceiling = 24)
                assertTrue(
                    max >= previous,
                    "на $screen предел упал с $previous до $max при доступных $available",
                )
                previous = max
            }
        }
    }

    /**
     * Числа для нескольких настоящих телефонов — чтобы правка формулы, оставившая свойства
     * выше зелёными, всё равно была видна в диффе.
     *
     * `360 × 640` с тремя кнопками — тот самый «низкий» экран, ради которого писалась
     * константа 560: доступных там 568, и шестнадцать мест помещаются.
     */
    @Test
    fun `предельный стол на выпускаемых телефонах`() {
        assertEquals(16, NightRhythm.maxSeats(568.dp, 360.dp, ceiling = 16), "360 × 640, три кнопки")
        assertEquals(16, NightRhythm.maxSeats(592.dp, 360.dp, ceiling = 16), "360 × 640, жесты")
        assertEquals(16, NightRhythm.maxSeats(683.dp, 411.dp, ceiling = 16), "411 × 731, жесты")
        assertEquals(16, NightRhythm.maxSeats(752.dp, 360.dp, ceiling = 16), "360 × 800, жесты")

        // 320 × 480 с тремя кнопками: 408 доступных, и целиком помещается только стол
        // на три — то есть меньше минимальной партии. Настройка стола поднимает счётчик
        // до минимума и оставляет отказ мастеру ночи, который скажет о нём словами.
        assertEquals(6, NightRhythm.maxSeats(408.dp, 320.dp, ceiling = 24), "самый малый экран таблицы §7а")
        assertEquals(6, NightRhythm.maxSeats(432.dp, 320.dp, ceiling = 24), "он же с жестовой навигацией")
    }
}
