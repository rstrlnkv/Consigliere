package me.strlnkv.mafia.app.common

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.deal.IntroRhythm
import me.strlnkv.mafia.app.night.NightRhythm
import me.strlnkv.mafia.app.vote.VoteRhythm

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
        // Мастер ночи меряет свои слоты **настоящим текстом на настоящей ширине**, а не
        // образцом ряда: образец отвечает «во сколько dp встанет одна строка», а сколько их
        // будет — вопрос про ширину, и без него подпись резалась по правому краю молча.
        // Закрепление от этого не пропало, а стало проверяемым: максимум по всем шагам —
        // одно число на все шаги.
        Slot(ScaledGameScreen.NIGHT_MASTER, "реплика", roles) { step, others, measure ->
            val who = pinnedHeaderSlot(step, others, measure)
            NightRhythm.SlotRows(cueRow = measure(sampleRow), cue = measure(sampleRow) + who).cueTwoRows
        },
        Slot(ScaledGameScreen.NIGHT_MASTER, "подпись действия", nightActions) { step, others, measure ->
            NightRhythm.SlotRows(action = pinnedHeaderSlot(step, others, measure)).actionSlot
        },
        Slot(ScaledGameScreen.NIGHT_MASTER, "вопрос", nightQuestions) { step, others, measure ->
            NightRhythm.SlotRows(question = pinnedHeaderSlot(step, others, measure)).questionSlot
        },
        // Заголовок круга: «Голосуем» и «Перестрелка · выставлено N». Пол в два ряда —
        // из макета, рост сверх пола даёт замер; и то и другое от шага не зависит.
        Slot(ScaledGameScreen.VOTE, "заголовок круга", VoteRhythm.titles(SEATS)) { step, _, measure ->
            maxOf(measure(sampleRow) * 2, VoteRhythm.titleSlot(step, SEATS, measure))
        },
        // Строка предупреждения — та самая **появляющаяся** строка: её место занято всегда,
        // и пустое состояние входит в набор наравне с текстом.
        Slot(ScaledGameScreen.VOTE, "строка предупреждения", VoteRhythm.warningTexts) { step, _, measure ->
            VoteRhythm.warningSlot(step, measure)
        },
        // Лист выбора голосующих открывают по нескольким кандидатам за круг: набор
        // заголовков — это выставленные места, и он заморожен вместе с кругом.
        Slot(ScaledGameScreen.VOTER_PICKER, "заголовок листа", voterPickerTitles) { step, others, measure ->
            VoteRhythm.voterPickerTitleSlot(step, others, measure)
        },
    )

    /**
     * Экраны, шапка которых закреплена в коде, но чьё содержимое **не различается
     * по высоте** ни на одной ширине приёмки. Реестровая запись про них ничего бы
     * не проверяла — канарейка ниже её же и отвергла бы, и правильно сделала.
     *
     * Отказ города (11c) — ровно такой: заголовок у него один на все состояния, а строка
     * счёта меняется только цифрами, «за пропуск 0» против «за пропуск 10». Закреплена она
     * всё равно, по общему правилу «резервируется максимум»: цифры в пропорциональном
     * шрифте разной ширины, и строка, стоящая у края ряда, от лишнего знака переезжает
     * на следующий. Подделка замерщика этого не показывает — у неё все знаки одной
     * ширины, — поэтому здесь написано не «ещё не закреплено», а «закреплено, показать
     * нечего», и сверяется это с исходниками: назван файл и то самое место в нём.
     *
     * Прошлая редакция держала тут все три экрана голосования с причиной «набор строк
     * не заморожен составом». Причина была верной ровно наполовину: незамороженность
     * мешает только тогда, когда неизвестен максимум, — а максимум тут известен и мал.
     */
    private val pinnedWithoutSpread = mapOf(
        ScaledGameScreen.CITY_SKIP to Pinning("vote/VoteRhythm.kt", "fun skipScoreSlot("),
    )

    /** Где закреплён слот экрана: файл и то место в нём, по которому это видно. */
    private data class Pinning(val path: String, val marker: String)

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
     * **Закреплено всё.** Каждый игровой экран, снимающий системный масштаб, обязан быть
     * либо в реестре, либо в списке закреплённых без разброса. Третьего — «забыли» —
     * быть не должно: именно так из правила и выпал один элемент из двух соседних.
     *
     * Раньше это утверждение стояло признаком `pinnedSlots` у каждой строки
     * `ScaledGameScreen`. Признак был снят: у всех пяти строк он стал `true`, а столбец,
     * в котором у всех строк одно значение, — это константа, притворяющаяся данными.
     * Утверждение от этого не пропало, а переехало сюда, где рядом лежит то, чем оно
     * проверяется.
     */
    @Test
    fun `у каждого игрового экрана шапка закреплена`() {
        val accounted = registry.map { it.screen }.toSet() + pinnedWithoutSpread.keys

        assertEquals(
            ScaledGameScreen.entries.toSet(),
            accounted,
            "экран снимает системный масштаб, но в реестре закреплённых слотов его нет " +
                "и в список «закреплено, показать нечего» он не внесён: " +
                "${ScaledGameScreen.entries.toSet() - accounted}",
        )
    }

    /**
     * Список «закреплено, показать нечего» обязан оставаться списком того, что правда
     * закреплено. Разрешение, которое ничего не разрешает, — это будущая дыра: так
     * в соседнем тесте уже однажды оказался файл, который правил не трогает вовсе.
     */
    @Test
    fun `список закреплённых без разброса сверяется с исходниками`() {
        val unpinned = pinnedWithoutSpread.filterValues { pinning ->
            val file = File(sourceRoot, "me/strlnkv/mafia/app/${pinning.path}")
            assertTrue(file.isFile, "не найден ${file.path} — тест смотрит в пустоту")
            pinning.marker !in file.readText()
        }

        assertEquals(
            emptyMap(),
            unpinned,
            "экран назван закреплённым, а закрепления в исходниках нет — либо закрепи, " +
                "либо скажи в списке правду: ${unpinned.keys}",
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

        /** Стол, на котором меряется голосование: десять мест — стол этого приложения по умолчанию. */
        const val SEATS = 10

        /**
         * Заголовки листа выбора голосующих. Имена разной длины — не украшение: за столом
         * сидят и «Александра», и «Ян», и гость, у которого имени нет вовсе и остаётся
         * один номер.
         */
        val voterPickerTitles = listOf("3 — Александра", "7 — Ян", "12")
            .map(VoteRhythm::voterPickerTitle)

        /**
         * Подписи действий мастера ночи — по одной на шаг, вместе с хвостом: как часто
         * способность применяют и который из носителей отвечает сейчас. Подпись рисуется
         * одной строкой, и длина её от шага зависит.
         *
         * Последняя — от самодельной роли, и она же самая длинная: редактор ролей отдан
         * ведущему, и слот обязан держать то, что ведущий в нём соберёт.
         */
        val nightActions = listOf(
            "Стреляет",
            "Проверяет · каждую ночь",
            "Лечит · каждую ночь · 2 из 2",
            "Прикрывает · один раз за партию",
        )

        /**
         * Вопросы мастера ночи — по одному на шаг, вместе с двумя, что стоят в том же слоте
         * на шагах без действия: до первой заявки и после последней.
         */
        val nightQuestions = listOf(
            "Кого стреляют?",
            "Кого проверяешь?",
            "Кого прикрываешь на голосовании?",
            "Открой доску, чтобы закончить ночь",
        )
    }
}
