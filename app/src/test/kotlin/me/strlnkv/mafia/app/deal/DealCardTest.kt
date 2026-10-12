package me.strlnkv.mafia.app.deal

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree

/**
 * Карточка показа роли — единственный экран, который видит игрок, и **четыре её свойства
 * защищают тайну, а не стиль**. Ни одно из четырёх не видно ни на скриншоте, ни в дереве
 * композиции: `FLAG_SECURE` проявляется только в миниатюре недавних приложений, ноль
 * миллисекунд — только на записи 60 fps, сброс по `ON_PAUSE` — только после звонка,
 * а заливка при удержании выглядит улучшением ровно до того момента, когда игрок решает,
 * что не нажалось, и давит второй раз при десяти свидетелях.
 *
 * Поэтому проверяется исходный текст: каждое из четырёх — это одна строка, которую можно
 * снять правкой, выглядящей в диффе уборкой.
 *
 * Второе, что тут держится, — **набор узлов карточки**. Строка, пропавшая узлом, неотличима
 * от «здесь ничего и не было»; из трёх меток условна ровно одна.
 */
class DealCardTest {

    private val source: String = run {
        AppSourceTree.file(SCREEN).let { if (it.isFile) it.readText() else "" }
    }

    /** Тело `RoleCard`: от объявления до закрывающей скобки в первой позиции строки. */
    private val card: String = run {
        val lines = source.lines()
        val start = lines.indexOfFirst { it.startsWith("private fun RoleCard(") }
        val end = (start until lines.size).firstOrNull { lines[it] == "}" } ?: lines.lastIndex
        lines.subList(maxOf(start, 0), end + 1).joinToString("\n")
    }

    @Test
    fun `тест смотрит в настоящий экран`() {
        assertTrue(source.length > 4000, "исходник экрана не найден или пуст: ${source.length} знаков")
        assertTrue(card.contains("RoleGlyph("), "тело карточки не выделилось: «${card.take(80)}»")
    }

    // ── Четыре свойства защиты тайны ─────────────────────────────────────────────

    /**
     * Первое: **флаг ставится на весь экран и снимается при уходе с него.** Без него снимок
     * задачи Android сохранит кадр с ролью в миниатюре недавних приложений, и роль утечёт
     * после сворачивания.
     */
    @Test
    fun `FLAG_SECURE ставится и снимается`() {
        assertTrue("addFlags(WindowManager.LayoutParams.FLAG_SECURE)" in source, "флаг не ставится")
        assertTrue("clearFlags(WindowManager.LayoutParams.FLAG_SECURE)" in source, "флаг не снимается")
        assertTrue(
            source.substringAfter("onDispose {").contains("clearFlags"),
            "флаг снимается не в `onDispose` — значит, останется висеть после ухода с экрана",
        )
    }

    /**
     * Второе: **ноль миллисекунд в обе стороны.** Любая анимация тут читается игроком как
     * «не нажалось». Проверяется отсутствие самих средств: анимация в Compose появляется
     * одним вызовом, и назвать их по именам дешевле, чем потом ловить кадры.
     */
    @Test
    fun `на карточке нет движения ни в одну сторону`() {
        val motion = listOf(
            "animate", "Animatable", "AnimatedVisibility", "AnimatedContent", "Crossfade",
            "tween(", "spring(", "MafiaSpring", "updateTransition", "alpha(", "graphicsLayer",
        )
        val found = motion.filter { it in source }
        assertEquals(emptyList(), found, "на экране показа роли завелось движение: $found")
    }

    /**
     * Третье: **роль исчезает, когда приложение свернули.** Звонок среди раздачи не должен
     * вернуть телефон с открытой ролью на экране.
     */
    @Test
    fun `роль гаснет по ON_PAUSE`() {
        assertTrue("Lifecycle.Event.ON_PAUSE" in source, "сброс по сворачиванию пропал")
        assertTrue(
            Regex("""ON_PAUSE\)\s*revealedSeat = null""").containsMatchIn(source),
            "по `ON_PAUSE` гасится что-то другое",
        )
    }

    /**
     * Он же, но с другой стороны: **состояние показа не пересоздаётся между игроками.**
     * `remember(seat.no)` рядом с `DisposableEffect(lifecycleOwner)` — та самая конструкция,
     * что дала зависание голосования и утечку роли после сворачивания: наблюдатель остался бы
     * с объектом первого места и со второго игрока гасил бы роль в пустоту.
     */
    @Test
    fun `состояние показа помнится без ключа`() {
        assertTrue(
            "remember { mutableStateOf(null) }" in source,
            "у `remember` состояния показа появился ключ — наблюдатель `ON_PAUSE` будет гасить чужой объект",
        )
        assertTrue("DisposableEffect(lifecycleOwner)" in source, "наблюдатель жизненного цикла ключуется иначе")
    }

    /**
     * Четвёртое: **карточка не морфит и заливки не получает.** Форма и фон объявлены один раз
     * и снаружи `when`, то есть не могут отличаться между «ожиданием» и «пальцем на экране».
     */
    @Test
    fun `карточка не морфит и заливки при удержании не получает`() {
        assertEquals(1, count("background("), "фон карточки объявлен не один раз")
        assertEquals(1, count("RoundedCornerShape("), "форма карточки объявлена не один раз")

        val states = source.substringAfter("            when {").substringBefore("\n        }")
        for (mutation in listOf("background(", "RoundedCornerShape(", "clickable")) {
            assertTrue(
                mutation !in states,
                "«$mutation» появилось внутри `when` — карточка меняет вид от того, лежит ли на ней палец",
            )
        }
    }

    /**
     * И оно же с другой стороны: **зона удержания одна на оба состояния и гибкая.**
     *
     * Источники не сходятся между собой — макет 05 рисует 220 dp и зовёт это XL, а рабочая спека
     * `docs/specs/2026-08-30-visual-system.md` задаёт XL = 136, но и сама пишет, что кнопкой он не
     * бывает, его размер занят зоной удержания; оба числа фиксированные, а карточка гибкая. Любая
     * константа вернула бы два размера на два состояния (морф) либо пустой низ под карточкой мирного.
     */
    @Test
    fun `зона удержания гибкая и одна на оба состояния`() {
        assertTrue(".weight(1f)" in source, "зона удержания перестала быть гибкой")
        assertTrue(
            Regex("""\.height\(\s*(136|220)\.dp""").containsMatchIn(source).not(),
            "зоне удержания назначили высоту числом — числа в источниках противоречат друг другу",
        )
        assertEquals(1, count(".pointerInput("), "жест удержания объявлен не один раз")
    }

    // ── Набор узлов карточки ─────────────────────────────────────────────────────

    /**
     * **Три метки, и условна ровно одна.** «Ночью» и «Знай» есть у любой роли, включая
     * мирного; «И ещё» отсутствует у роли с одной заявкой, и это отсутствие настоящее.
     *
     * Проверяется набор, а не размеры: только что нашли дефект, где строка не обрезалась,
     * а пропадала узлом, — и это неотличимо от «здесь ничего и не было».
     */
    @Test
    fun `на карточке три метки, и условна ровно одна`() {
        assertEquals(3, count("BriefingRow(", card), "рядов инструкции стало не три")
        for (field in BRIEFING_FIELDS) {
            assertTrue(field in card, "метка «$field» на карточку не выведена")
        }

        val conditional = card.lines().filter { "BriefingRow(" in it && "?.let" in it }
        assertEquals(
            listOf(BRIEFING_EXTRA_FIELD),
            conditional.map { line -> BRIEFING_FIELDS.first { it in line } },
            "условной оказалась не та метка: условна ровно «$BRIEFING_EXTRA_FIELD»",
        )
    }

    /**
     * Метки — то самое поле `AbilityWords`, а не их копии, набранные на экране заново.
     * Task 19, Stage 3: словарь читается из значений values-ru/, а не из
     * бывших констант `BRIEFING_TONIGHT`/`BRIEFING_EXTRA`/`BRIEFING_KNOW`.
     */
    @Test
    fun `метки берутся из словаря, а не написаны на экране`() {
        val literals = listOf(
            AppSourceTree.russianString("ability_briefing_tonight"),
            AppSourceTree.russianString("ability_briefing_extra"),
            AppSourceTree.russianString("ability_briefing_know"),
        ).filter { "\"$it\"" in source }
        assertEquals(emptyList(), literals, "метка написана на экране строкой мимо словаря")
    }

    /**
     * Знак роли на этой поверхности — **64 dp**, и число названо прямо в разделе «Знаки»
     * `docs/specs/2026-08-30-visual-system.md`. На доске и в редакторе тот же знак живёт в 24:
     * размер тут не украшение, а то, чем карточка в руках отличается от справочника через стол.
     */
    @Test
    fun `знак роли на карточке — 64 dp`() {
        assertTrue(
            Regex("""RoleGlyph\(role = role, size = 64\.dp\)""").containsMatchIn(card),
            "знак роли на карточке уже не 64 dp",
        )
    }

    /**
     * **Столбца меток больше нет: заголовок стоит над текстом.**
     *
     * Прежде метка была колонкой слева, и ширину этой колонки приходилось мерить по самой
     * широкой из трёх меток — иначе она ездила бы от роли к роли. Замер исчез вместе
     * с колонкой, и проверка стережёт именно это: вернувшийся `Row` вернёт и замер, и
     * съеденную у текста ширину.
     *
     * У игрока две секунды и один взгляд. Читать он должен сверху вниз, а не змейкой
     * через две колонки.
     */
    @Test
    fun `метка стоит над текстом, а не колонкой слева`() {
        val ряд = source.substringAfter("private fun BriefingRow(").substringBefore("\n}")

        assertTrue("Column(" in ряд, "не нашёлся раздел инструкции — проверка смотрит в пустоту")
        assertTrue("Row(" !in ряд, "раздел снова собран в строку")
        assertTrue("labelWidth" !in source, "вернулся столбец меток, а с ним и его замер")
    }

    private fun count(needle: String, where: String = source): Int =
        Regex(Regex.escape(needle)).findAll(where).count()

    private companion object {
        const val SCREEN = "app/src/main/kotlin/me/strlnkv/mafia/app/deal/DealScreen.kt"

        /** Поля `AbilityWords`, в порядке, в каком DealScreen.kt читает их для трёх меток. */
        const val BRIEFING_EXTRA_FIELD = "words.briefingExtra"
        val BRIEFING_FIELDS = listOf("words.briefingTonight", BRIEFING_EXTRA_FIELD, "words.briefingKnow")
    }

    /**
     * Радиус карточки читается **из `docs/specs/2026-08-30-visual-system.md`**, а не повторяется здесь
     * числом: она стоит там в одной строке с листом и диалогом, и разойтись с ними ей нечем.
     *
     * До этого стояло 12 — радиус поля ввода. Разница не в аккуратности: карточка это
     * поверхность, на которую смотрят, а не элемент, в который вводят.
     */
    @Test
    fun `радиус карточки равен тому, что спека даёт листу и диалогу`() {
        val row = Regex("""\|\s*Лист, диалог, карточка показа роли\s*\|\s*(\d+)\s*\|""")
            .find(spec())
        assertTrue(row != null, "`docs/specs/2026-08-30-visual-system.md` больше не называет радиус карточки показа роли")

        val drawn = Regex("""CARD_RADIUS = (\d+)\.dp""").find(source)
        assertTrue(drawn != null, "радиус карточки перестал быть названной величиной")

        assertEquals(
            row!!.groupValues[1].toInt(),
            drawn!!.groupValues[1].toInt(),
            "`docs/specs/2026-08-30-visual-system.md` обещает радиус ${row.groupValues[1]}, карточка рисует ${drawn.groupValues[1]}",
        )
    }

    private fun spec(): String {
        val file = AppSourceTree.file("docs/specs/2026-08-30-visual-system.md")
        assertTrue(file.isFile, "не найдена спека — тест смотрит в пустоту")
        return file.readText()
    }
}
