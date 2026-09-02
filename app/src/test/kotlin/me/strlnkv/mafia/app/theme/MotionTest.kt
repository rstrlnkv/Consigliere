package me.strlnkv.mafia.app.theme

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.common.PhaseRibbon
import me.strlnkv.mafia.app.common.SeatNameRule

/**
 * Движение. Проверять здесь нужно одно свойство, и оно проверяемо: **ни один игровой экран
 * не пользуется пружиной, которая умеет промахиваться мимо цели.**
 *
 * Это не вкусовое «прозрачность можно, позицию нельзя», а физика: три effects-пружины
 * критически задемпфированы и приходят к цели, три пространственные — недодемпфированы
 * и проезжают мимо. Правило, записанное свойством, переживает следующую правку чисел;
 * записанное комментарием — нет.
 */
class MotionTest {

    // ── Пружины считаются, а не выписываются ─────────────────────────────────────

    /**
     * Длительности из `motion.html` §01. Здесь они не задаются, а **проверяются**: время
     * успокоения до 0.2 % от цели считается интегрированием той же пружины, которую отдаёт
     * токен. Число, назначенное руками, разошлось бы с физикой молча.
     */
    @Test
    fun `успокоение каждой пружины — то, что записано в движении`() {
        val settled = mapOf(
            MafiaSpring.FAST_SPATIAL to 348,
            MafiaSpring.DEFAULT_SPATIAL to 412,
            MafiaSpring.SLOW_SPATIAL to 568,
            MafiaSpring.FAST_EFFECTS to 138,
            MafiaSpring.DEFAULT_EFFECTS to 212,
            MafiaSpring.SLOW_EFFECTS to 300,
            MafiaSpring.SLOW_SETTLE to 378,
            // Восьмая — переезд экрана целиком. Своя жёсткость под свой путь: у схемы
            // ступени на 427 dp нет, и самая мягкая её пространственная всё ещё проносит
            // экран мимо.
            MafiaSpring.SCREEN_TRAVEL to 693,
        )

        assertEquals(MafiaSpring.entries.size, settled.size, "пружин стало больше, чем посчитано")
        for ((spring, expected) in settled) {
            val measured = settleMillis(spring)
            assertTrue(
                abs(measured - expected) <= 2,
                "$spring успокаивается за $measured мс, а в документе $expected",
            )
        }
    }

    /**
     * Перелёт из `motion.html` §01, и он же — граница правила. Проверяется тем же счётом:
     * заявить «пружина не перелетает», не спросив у неё саму, значит поверить комментарию.
     */
    @Test
    fun `перелёт каждой пружины — то, что записано в движении`() {
        val overshoot = mapOf(
            MafiaSpring.FAST_SPATIAL to 9.5,
            MafiaSpring.DEFAULT_SPATIAL to 1.5,
            MafiaSpring.SLOW_SPATIAL to 1.5,
            MafiaSpring.FAST_EFFECTS to 0.0,
            MafiaSpring.DEFAULT_EFFECTS to 0.0,
            MafiaSpring.SLOW_EFFECTS to 0.0,
        )

        for ((spring, expected) in overshoot) {
            assertEquals(expected, overshootPercent(spring), 0.1, "перелёт $spring")
            assertEquals(expected > 0.0, spring.overshoots, "$spring врёт про свой перелёт")
        }
    }

    /**
     * **С отдачей — ровно те три, что и вправду перелетают.** Список выведен из затухания,
     * а не выписан: пружина, добавленная завтра, попадёт в свою половину сама.
     *
     * Список этот отвечает на один вопрос — кому нельзя доверить прозрачность. **Чем что
     * двигать, он не решает**: седьмая пружина двигает лист и отдачи не имеет, и это законно.
     */
    @Test
    fun `с отдачей — ровно те, что перелетают`() {
        assertEquals(
            listOf(
                MafiaSpring.FAST_SPATIAL,
                MafiaSpring.DEFAULT_SPATIAL,
                MafiaSpring.SLOW_SPATIAL,
                MafiaSpring.SCREEN_TRAVEL,
            ),
            BOUNCY_SPRINGS,
        )
        assertTrue(BOUNCY_SPRINGS.all { overshootPercent(it) > 0.0 })
        assertTrue((MafiaSpring.entries - BOUNCY_SPRINGS.toSet()).none { overshootPercent(it) > 0.0 })
    }

    /**
     * **Седьмая — вне шести схемы, и её число взято замером, а не из набора.**
     *
     * В `MotionScheme.expressive()` её нет: там шесть, и все три без перелёта быстрее
     * четырёхсот миллисекунд. Понадобилась она листу доски — поверхности почти в рост экрана,
     * которой нужно медленно и без отдачи.
     *
     * Жёсткость выбрана по чужому движению: боковая панель Google Календаря на телефоне
     * владельца открывается за 457 мс. Лист едет 537 — рядом и чуть медленнее. Числа
     * не совпадают потому, что таблица считает успокоение до 0.2 %, а лист рисуется
     * до порога в один пиксель (`RisingSheet.SUBPIXEL`).
     */
    @Test
    fun `седьмая пружина медленнее всех, что без отдачи, и сама без отдачи`() {
        assertTrue(!MafiaSpring.SLOW_SETTLE.overshoots, "у седьмой появилась отдача — она заводилась ради её отсутствия")
        assertTrue(
            MafiaSpring.entries.filterNot { it.overshoots }.none {
                it != MafiaSpring.SLOW_SETTLE && settleMillis(it) >= settleMillis(MafiaSpring.SLOW_SETTLE)
            },
            "в схеме нашлась пружина без отдачи не быстрее седьмой — тогда седьмая не нужна",
        )
    }

    // ── Экраны ───────────────────────────────────────────────────────────────────

    /**
     * **Прозрачность не ездит пространственной пружиной.**
     *
     * Правило, стоявшее здесь прежде, запрещало перелёт на игровых экранах: «в темноте
     * ведущий движение пережидает». Владелец его снял, и снял верно — ведущий не зритель,
     * а навигатор: движение показывает ему, откуда пришло и куда уйдёт. Осталось деление
     * самой схемы, и оно **уже, а не строже**: перелёт читается как масса, а у прозрачности
     * массы нет.
     *
     * Проверяется соседство в тексте: `fadeIn`/`fadeOut`/`alpha` рядом с пространственной
     * пружиной в одной строке — это и есть мигание.
     */
    @Test
    fun `прозрачность не ездит пружиной с отдачей`() {
        val bouncy = BOUNCY_SPRINGS.map { it.name }
        val blinking = sources.flatMap { file ->
            file.readText().lines()
                .filter { line -> Regex("fade(In|Out)\\(|\\.alpha\\(").containsMatchIn(line) }
                .filter { line -> bouncy.any { it in line } }
                .map { "${file.name}: ${it.trim()}" }
        }

        assertEquals(
            emptyList(),
            blinking,
            "прозрачность едет пружиной с перелётом — она мигнёт, а не проявится: $blinking",
        )
    }

    /**
     * И ни одного числа мимо токенов. Правило про перелёт защищает только те длительности,
     * которые взяты из схемы: `tween(120)` не перелетает, но и не пересчитывается, когда
     * схему правят, — а следующая правка чисел должна быть одной правкой.
     */
    @Test
    fun `длительности берутся из пружин, а не из головы`() {
        val handMade = sources
            .filter { it.name !in madeOfNumbersOnPurpose }
            .flatMap { file ->
                val text = file.readText()
                listOf("tween(", "keyframes(", "spring(").filter { it in text }.map { "${file.name}: $it" }
            }

        assertEquals(emptyList(), handMade, "длительность, выбранная на глаз: $handMade")
    }

    /**
     * Три числа из пружин не выводятся и остаются как есть: они про **расстояние и очередь**,
     * а не про время успокоения. Названы поимённо, чтобы следующая правка не «доделала»
     * и их тоже.
     */
    @Test
    fun `три числа остаются числами`() {
        assertEquals(40, MafiaMotionSteps.DEBRIEF_STEP_MS, "шаг между секциями разбора задаёт темп речи")
        assertEquals(40, MafiaMotionSteps.DEBRIEF_RISE, "подъём секции — доля высоты, а не длительность")
        assertEquals(7000, SeatNameRule.SWEEP_MS, "период маятника имени")
    }

    /**
     * **Задержки перед ответом проверки нет.** Прежняя редакция требовала показывать ответ
     * «после той же задержки», не называя числа; число названо — ноль. Пауза перед ответом
     * это ровно то движение, которое ведущий пережидает, а от подглядывания защищает ширма.
     */
    @Test
    fun `ответ проверки не ждёт`() {
        val text = source("night/NightScreen.kt").readText()
        assertTrue("delay(" !in text, "на мастере ночи завелась задержка — её пережидает ведущий")
    }

    // ── Как считается пружина ────────────────────────────────────────────────────

    /**
     * Затухающий гармонический осциллятор единичной массы, отпущенный из нуля в единицу:
     * ровно то, что `spring(dampingRatio, stiffness)` и есть. Считать проще, чем спрашивать
     * у Compose: у него ответ пришёл бы из той же таблицы, которую проверяем.
     */
    private fun value(spring: MafiaSpring, seconds: Double): Double {
        val w0 = sqrt(spring.stiffness.toDouble())
        val z = spring.dampingRatio.toDouble()
        return if (z < 1.0) {
            val wd = w0 * sqrt(1.0 - z * z)
            1.0 - exp(-z * w0 * seconds) * (cos(wd * seconds) + z * w0 / wd * sin(wd * seconds))
        } else {
            1.0 - (1.0 + w0 * seconds) * exp(-w0 * seconds)
        }
    }

    /** Когда пружина последний раз была дальше 0.2 % от цели. */
    private fun settleMillis(spring: MafiaSpring): Int {
        var last = 0.0
        var t = 0.0
        while (t < 3.0) {
            if (abs(value(spring, t) - 1.0) > SETTLED) last = t
            t += STEP
        }
        return (last * 1000).toInt()
    }

    /** Насколько пружина проезжает мимо цели, в процентах. */
    private fun overshootPercent(spring: MafiaSpring): Double {
        var peak = 0.0
        var t = 0.0
        while (t < 3.0) {
            peak = maxOf(peak, value(spring, t) - 1.0)
            t += STEP
        }
        return peak * 100.0
    }

    // ── Исходники ────────────────────────────────────────────────────────────────

    private val sourceRoot: java.io.File = run {
        var dir: java.io.File? = java.io.File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null && !java.io.File(dir, SOURCE_PATH).isDirectory) {
            dir = dir.parentFile
        }
        java.io.File(dir ?: java.io.File("."), SOURCE_PATH)
    }

    private val sources: List<java.io.File> =
        sourceRoot.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()

    private fun source(path: String): java.io.File = java.io.File(sourceRoot, path).also {
        assertTrue(it.isFile, "не найден ${it.path} — проверка смотрит в пустоту")
    }

    /**
     * Экраны, которыми пользуются в темноте, и всё, что на них рисуется. `Buttons.kt`,
     * `SeatGrid.kt` и `ScrollingName.kt` в списке не потому, что они экраны, а потому,
     * что они на них стоят: пружина, приехавшая в общую кнопку, приезжает и в мастер ночи.
     */
    private val gameScreens: List<java.io.File> = listOf(
        "deal/DealScreen.kt",
        "night/NightScreen.kt",
        "night/NightBoard.kt",
        // Лист, которым доска приезжает. В списке по той же причине, что `Buttons.kt`:
        // он не экран, но живёт на игровом, и пружина с перелётом в нём — перелёт в темноте.
        "common/RisingSheet.kt",
        "night/NightSummaryScreen.kt",
        "common/PhaseRibbon.kt",
        "vote/VoteScreen.kt",
        "common/SeatGrid.kt",
        "common/ScrollingName.kt",
        "common/Buttons.kt",
    ).map { source(it) }

    /** Тест, не нашедший исходников, зелен по той же причине, по какой зелен тест без утверждений. */
    @Test
    fun `проверка правда видит исходники`() {
        assertTrue(sources.size >= 20, "в $SOURCE_PATH нашлось всего ${sources.size} файлов")
        // Восемь, а не девять: ширму владелец убрал из приложения, и файла больше нет.
        assertTrue(gameScreens.size >= 8, "игровых экранов нашлось ${gameScreens.size}")
    }

    private companion object {
        const val SOURCE_PATH = "app/src/main/kotlin/me/strlnkv/mafia/app"

        /** Успокоением считается 0.2 % от цели — так посчитаны все шесть чисел в `motion.html`. */
        const val SETTLED = 0.002

        /** Шаг интегрирования: десятая доля миллисекунды. */
        const val STEP = 0.0001

        /**
         * `Motion.kt` заводит пружины и обязан их называть. `ScrollingName.kt` держит единственную
         * петлевую анимацию приложения — маятник имени на голосовании: это не длительность
         * перехода, а период, и пружиной он не задаётся.
         */
        val madeOfNumbersOnPurpose = setOf("Motion.kt", "ScrollingName.kt")
    }
}
