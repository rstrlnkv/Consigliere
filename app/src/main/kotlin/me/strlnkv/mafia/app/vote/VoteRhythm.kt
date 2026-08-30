package me.strlnkv.mafia.app.vote

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import me.strlnkv.mafia.app.common.pinnedHeaderSlot
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.VoteWarning

/**
 * Шапка дневного голосования: тексты её строк и высоты их слотов.
 *
 * Правило то же, что держит мастера ночи (`NightRhythm`) и ночь знакомства (`IntroRhythm`):
 * **сетка стоит на одном месте все круги**, иначе выученная позиция места перестаёт быть
 * выученной. На голосовании оно было не применено ни к одной из трёх строк: заголовок
 * («Голосуем» против «Перестрелка · …»), строка счёта и появляющаяся строка предупреждения
 * рисовались обычным `Text` над сеткой, и верх сетки ездил между кругами.
 *
 * Три вещи, которые здесь сделаны и которых не было:
 *
 * 1. **Резервируется максимум, а не фактическое.** Каждый слот считается по всему набору
 *    строк, какие он может показать за день, а не по той, что стоит в нём сейчас. Ровно это
 *    и делает [pinnedHeaderSlot].
 * 2. **Строка предупреждения занимает своё место всегда**, пустая, когда сказать нечего, —
 *    то же правило, по которому на ночи знакомства всегда занято место под строку отказа.
 * 3. **Набор ограничен в данных, а не в раскладке.** Заголовок перестрелки раньше перечислял
 *    выставленные места и рос вместе с их числом: пять мест — третий ряд, и слот пришлось бы
 *    считать по столу, которого ещё нет. Теперь заголовок называет фазу и число участников,
 *    а какие это места — видно на сетке под ним, где они и подсвечены (`eligible`). Это тот же
 *    ход, что короткое имя за столом на плитке: чинится содержимое, а не слот.
 *
 * Ни одного числа в dp здесь нет намеренно. Высота слота зависит и от ширины экрана, и от
 * системного масштаба шрифта, и обе кривые приложению не принадлежат (§7): слот снимается
 * замером, а константа была бы верна на одной ширине и одном масштабе и молча неверна
 * на остальных.
 */
object VoteRhythm {

    // ── Заголовок круга (11) ─────────────────────────────────────────────────────

    const val VOTING = "Голосуем"

    /**
     * Заголовок перестрелки. Называет фазу и **число** выставленных мест, а не сами места.
     *
     * Перечислять места нельзя не из-за длины строки, а из-за того, что длина эта заранее
     * неизвестна: набор мест перестрелки складывается по ходу дня, и слот, посчитанный
     * по нему, менялся бы вместе с ним. «Выставлено», а не «мест», — чтобы обойтись без
     * склонения числительного: «2 места» и «5 мест» это две формы, а форм у слота быть
     * не должно.
     */
    fun runoffTitle(standing: Int): String = "Перестрелка · выставлено $standing"

    fun title(runoff: Boolean, standing: Int): String =
        if (runoff) runoffTitle(standing) else VOTING

    /**
     * Все заголовки, какие стол из [seats] мест может показать за день голосования.
     *
     * Набор конечный и заморожен рассадкой — ровно то, чего у прошлого заголовка не было.
     * В перестрелке стоят как минимум двое: круг с одним выставленным местом не перестрелка,
     * а решённое голосование.
     */
    fun titles(seats: Int): List<String> =
        listOf(VOTING) + (2..seats).map(::runoffTitle)

    fun titleSlot(current: String, seats: Int, measure: (String) -> Dp): Dp =
        pinnedHeaderSlot(current, titles(seats), measure)

    // ── Строка счёта круга (11) ──────────────────────────────────────────────────

    fun scoreLine(cast: Any, alive: Any, notVoted: Any): String =
        "подано $cast · живых $alive · не голосовали $notVoted"

    /**
     * Самые широкие строки счёта, какие стол из [seats] мест может показать.
     *
     * Перебирать все тройки чисел незачем и нечестно дорого: ширина строки зависит
     * от **числа знаков** и от того, какие это знаки. Поэтому берётся по строке на цифру,
     * все числа — из этой цифры и максимальной для стола длины; максимум по десяти строкам
     * и есть самая широкая строка счёта, какая на этом столе бывает. Гадать, какая цифра
     * в Golos Text шире, не приходится: меряются все десять.
     *
     * Потолки: живых и не голосовавших не больше, чем мест за столом; поданных голосов —
     * вдвое больше, потому что голос мэра весит два.
     */
    fun widestScoreLines(seats: Int): List<String> = (0..9).map { digit ->
        scoreLine(widest(seats * 2, digit), widest(seats, digit), widest(seats, digit))
    }

    fun scoreSlot(current: String, seats: Int, measure: (String) -> Dp): Dp =
        pinnedHeaderSlot(current, widestScoreLines(seats), measure)

    /**
     * Стиль строки счёта: цифры **табличные**.
     *
     * Без `tnum` пропорциональные цифры Golos Text разной ширины, и строка счёта дёргается
     * при каждом поданном голосе — не по высоте (её держит слот), а по горизонтали, прямо
     * под глазами ведущего. Начертание в файле шрифта есть, поэтому это включение
     * существующей возможности, а не просьба к системе подобрать замену.
     *
     * Стиль живёт здесь, а не в `MafiaType`: ступень шкалы §3 не меняется, меняется способ
     * набирать в ней числа — и только на этих двух строках.
     */
    val scoreStyle: TextStyle = MafiaType.question.copy(fontFeatureSettings = "tnum")

    // ── Строка предупреждения круга (11) ─────────────────────────────────────────

    /**
     * Что сказать про круг — или пустая строка, когда сказать нечего.
     *
     * Пустая строка, а не `null`: слот стоит в обоих случаях, и разница между «нечего
     * сказать» и «нечего показать» кончается на этой функции.
     */
    fun warningText(warnings: List<VoteWarning>): String =
        warnings.firstOrNull()?.let(::warningText).orEmpty()

    fun warningText(warning: VoteWarning): String = when (warning) {
        VoteWarning.MoreVotesThanPlayers -> "Голосов больше, чем игроков за столом"
    }

    /** Всё, что строка предупреждения показывает за день, — включая пустоту. */
    val warningTexts: List<String> = listOf("") + VoteWarning.entries.map(::warningText)

    fun warningSlot(current: String, measure: (String) -> Dp): Dp =
        pinnedHeaderSlot(current, warningTexts, measure)

    // ── Лист выбора голосующих (11b) ─────────────────────────────────────────────

    fun voterPickerTitle(candidate: String): String = "Кто голосует за $candidate"

    /**
     * Заголовки листа по всем выставленным местам круга: лист открывают по одному кандидату
     * за раз, но за круг — по нескольким, и набор известен заранее.
     */
    fun voterPickerTitles(standing: List<SeatNo>, name: (SeatNo) -> String): List<String> =
        standing.map { seat -> voterPickerTitle(name(seat)) }

    /**
     * Слот заголовка листа: сетка внутри листа обязана стоять на месте между открытиями.
     * «Кто голосует за 3 — Александра» и «Кто голосует за 7 — Ян» — разной высоты на узком
     * экране, и без слота сетка ездила бы ровно на этот ряд.
     */
    fun voterPickerTitleSlot(current: String, others: List<String>, measure: (String) -> Dp): Dp =
        pinnedHeaderSlot(current, others, measure)

    // ── Отказ города голосовать (11c) ────────────────────────────────────────────

    fun skipScoreLine(raised: Any, alive: Any, needed: Any): String =
        "за пропуск $raised · живых $alive · нужно $needed"

    /** Та же мера, что у [widestScoreLines]: поднятых рук и нужных голов не больше, чем мест. */
    fun widestSkipScoreLines(seats: Int): List<String> = (0..9).map { digit ->
        val widest = widest(seats, digit)
        skipScoreLine(widest, widest, widest)
    }

    fun skipScoreSlot(current: String, seats: Int, measure: (String) -> Dp): Dp =
        pinnedHeaderSlot(current, widestSkipScoreLines(seats), measure)

    /** Число из одной [digit], длиной с самое длинное число, какое здесь бывает. */
    private fun widest(max: Int, digit: Int): String =
        digit.toString().repeat(max.coerceAtLeast(1).toString().length)
}
