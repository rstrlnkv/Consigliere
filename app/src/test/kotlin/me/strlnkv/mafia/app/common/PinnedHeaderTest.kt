package me.strlnkv.mafia.app.common

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.deal.IntroRhythm
import me.strlnkv.mafia.app.night.NightRhythm

/**
 * Проверка не на экран, а на **утверждение**: ни один закреплённый слот шапки игрового
 * экрана не меняет высоту между шагами.
 *
 * Так вышло, что чинить пришлось именно это. Правило было сформулировано — на ночи
 * знакомства рядом с местом под строку отказа написано «занято всегда, иначе появившаяся
 * строка сдвигает сетку под пальцем ведущего», — и применено к одному элементу из двух
 * соседних. Формулировка есть, охват не проверен: тот же класс, что «правило записано
 * и по набору не прогнано».
 *
 * Поэтому здесь заведён **реестр**: каждый закреплённый слот каждого игрового экрана вместе
 * с тем расчётом, которым экран считает его высоту. Тест подставляет в один и тот же слот
 * содержимое разных шагов и требует одинаковой высоты. Тест-канарейка ниже показывает, что
 * проверка не пуста: слот, посчитанный по тексту шага, отвергается — и на раздаче,
 * и на мастере ночи.
 */
class PinnedHeaderTest {

    /**
     * Один закреплённый слот одного экрана.
     *
     * @param steps содержимое слота по шагам. Набор известен заранее: состав стола заморожен
     *   на рассадке, и список шагов ночи вместе с ним.
     * @param height высота слота на шаге — **тем же расчётом, каким её считает экран**.
     *   Слот закреплён ровно тогда, когда этот расчёт даёт одно число на всех шагах.
     */
    private data class Slot(
        val screen: ScaledGameScreen,
        val name: String,
        val steps: List<String>,
        val height: (step: String, others: List<String>, measure: (String) -> Dp) -> Dp,
    )

    /**
     * Роли ночи. Длинное имя тут не выдумка: редактор ролей отдан ведущему, и слот обязан
     * держать то, что ведущий в нём напишет, — либо приложение скажет, что не держит.
     */
    private val roles = listOf("Мафия", "Дон", "Шериф", "Доктор", "Крёстный отец мафии")

    /**
     * Образец ряда, которым мастер ночи меряет свои слоты: буква с выносным элементом вверх
     * и вниз. Экран меряет **образец**, а не текст шага, — это и есть его закрепление.
     */
    private val sampleRow = "Ару"

    private val registry = listOf(
        Slot(ScaledGameScreen.DEALING, "реплика ночи знакомства", roles) { step, others, measure ->
            IntroRhythm.cueSlot(step, others, measure)
        },
        Slot(ScaledGameScreen.NIGHT_MASTER, "реплика", roles) { _, _, measure ->
            NightRhythm.SlotRows(cueRow = measure(sampleRow)).cueTwoRows
        },
        Slot(ScaledGameScreen.NIGHT_MASTER, "подпись действия", nightActions) { _, _, measure ->
            NightRhythm.SlotRows(action = measure(sampleRow)).actionSlot
        },
        Slot(ScaledGameScreen.NIGHT_MASTER, "вопрос", nightQuestions) { _, _, measure ->
            NightRhythm.SlotRows(question = measure(sampleRow)).questionSlot
        },
    )

    /**
     * Экраны голосования (11, 11b, 11c) шапку по высоте **ещё не закрепляют**: заголовок
     * круга и строка счёта под ним рисуются обычным `Text`, и «Голосуем» с «Перестрелка · 3
     * и 7» — разной высоты на узком экране. Это ровно тот же дефект, что чинится здесь
     * на ночи знакомства, но на другом экране и с другим набором строк: их содержимое
     * не заморожено составом, и закрепление требует своего решения, а не копии этого.
     *
     * Список стоит здесь, а не в чьей-то голове, и **проверяется по исходникам** тестом
     * ниже: как только голосование закрепят, тест упадёт и попросит внести его слоты
     * в реестр. Молчаливая дыра так не заводится.
     */
    private val notPinnedYet = mapOf(
        ScaledGameScreen.VOTE to "vote/VoteScreen.kt",
        ScaledGameScreen.VOTER_PICKER to "vote/VoteScreen.kt",
        ScaledGameScreen.CITY_SKIP to "vote/VoteScreen.kt",
    )

    // ── Само утверждение ─────────────────────────────────────────────────────────

    /**
     * Ширины — обе из приёмки: нарисованные 360 dp и узкие 320, где расхождение шагов больше.
     * Масштабы — те же четыре, на которых принимается §7.
     */
    private val widths = listOf(360.dp - 48.dp, 320.dp - 48.dp)
    private val scales = listOf(1f, 1.15f, 1.3f, 1.5f)

    @Test
    fun `высота закреплённого слота не зависит от того, какой шаг открыт`() {
        val offenders = registry.flatMap { slot ->
            widths.flatMap { width ->
                scales.mapNotNull { scale ->
                    val spread = spread(slot, FakeTextLayout(width, scale))
                    if (spread.size == 1) null else "${slot.screen.name}/${slot.name} на $width × $scale: $spread"
                }
            }
        }

        assertEquals(
            emptyList(),
            offenders,
            "слот шапки поехал между шагами — сетка под ним уедет под пальцем ведущего: $offenders",
        )
    }

    /**
     * **Канарейка.** Проверка обязана ловить снятое закрепление на любом экране реестра,
     * а не только на том, ради которого писалась. Тот же расчёт, но по тексту шага, —
     * и каждый слот реестра обязан быть отвергнут.
     *
     * Без этого теста утверждение выше зелено и на пустом реестре, и на реестре из лямбд,
     * которые содержимого не видели вовсе.
     */
    @Test
    fun `снятое закрепление ловится на каждом экране реестра`() {
        val missed = registry.filter { slot ->
            val broken = slot.copy(height = { step, _, measure -> measure(step) })
            widths.all { width -> spread(broken, FakeTextLayout(width)).size == 1 }
        }

        assertEquals(
            emptyList(),
            missed.map { "${it.screen.name}/${it.name}" },
            "на этих слотах проверка ничего не проверяет: их содержимое одной высоты на всех " +
                "шагах, и снятое закрепление прошло бы незамеченным. Нужны шаги, которые правда " +
                "различаются по высоте",
        )
    }

    /** Сколько разных высот выходит у слота на шагах его набора. */
    private fun spread(slot: Slot, layout: FakeTextLayout): Set<Dp> =
        slot.steps.map { step -> slot.height(step, slot.steps - step, layout::height) }.toSet()

    // ── Охват: проверка про набор, а не про экран ────────────────────────────────

    /**
     * Каждый экран, объявивший закреплённые слоты, обязан быть либо в реестре, либо
     * в списке ещё не закреплённых. Третьего — «забыли» — быть не должно: именно так
     * из правила и выпал один элемент из двух соседних.
     */
    @Test
    fun `каждый экран с закреплённой шапкой либо проверен, либо назван`() {
        val claimed = ScaledGameScreen.entries.filter { it.pinnedSlots }.toSet()
        val accounted = registry.map { it.screen }.toSet() + notPinnedYet.keys

        assertEquals(
            claimed,
            accounted intersect claimed,
            "экран объявил закреплённые слоты, но в реестре его нет и в список исключений " +
                "он не внесён: ${claimed - accounted}",
        )
        assertEquals(
            emptySet(),
            accounted - claimed,
            "в реестре есть экран, который закреплённых слотов не объявлял: ${accounted - claimed}",
        )
    }

    /**
     * Список «ещё не закреплено» обязан оставаться списком того, что правда не закреплено.
     * Разрешение, которое ничего не разрешает, — это будущая дыра: так в соседнем тесте
     * уже однажды оказался файл, который правил не трогает вовсе.
     */
    @Test
    fun `список ещё не закреплённых сверяется с исходниками`() {
        val fixed = notPinnedYet.filterValues { path ->
            val file = File(sourceRoot, "me/strlnkv/mafia/app/$path")
            assertTrue(file.isFile, "не найден ${file.path} — тест смотрит в пустоту")
            "pinnedHeaderSlot(" in file.readText()
        }

        assertEquals(
            emptyMap(),
            fixed,
            "шапку этих экранов закрепили — внеси их слоты в реестр выше, иначе проверка про них " +
                "молчит: ${fixed.keys}",
        )
    }

    private val sourceRoot: File = run {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null && !File(dir, SOURCE_PATH).isDirectory) {
            dir = dir.parentFile
        }
        File(dir ?: File("."), SOURCE_PATH)
    }

    private companion object {
        const val SOURCE_PATH = "app/src/main/kotlin"

        /**
         * Подписи действий мастера ночи — по одной на шаг, вместе с хвостом «чьё место
         * сейчас спрашивают»: подпись рисуется одной строкой, и длина её от шага зависит.
         */
        val nightActions = listOf(
            "Стреляет",
            "Проверяет · 12 — Александра",
            "Лечит · 3 — Пётр",
            "Усыпляет",
        )

        /** Вопросы мастера ночи — по одному на шаг. */
        val nightQuestions = listOf("Кого стреляют?", "Кого проверяет?", "Кого лечит?", "К кому идёт?")
    }
}
