package me.strlnkv.mafia.app.club

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.common.ListRow
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.app.theme.TypeMetrics
import me.strlnkv.mafia.data.ClubPlayer

/**
 * Первая строка строки клуба — теперь «Имя Фамилия», и она длиннее того, что там стояло.
 *
 * **Замер по образцу — это оценка.** Проверять фамилию на «Лене Петровой» значило бы
 * проверить, что в строку помещается двенадцать знаков; мерится самое длинное, что слот
 * обязан показать, и меряется тем же способом, что колонки статистики, — по файлу шрифта
 * (`TypeMetrics`), а не прикидкой по средней ширине знака.
 *
 * Утверждений здесь два, и второе важнее первого.
 *
 * 1. **Полное имя помещается** в строку клуба на телефоне в 320 dp с вынутым знаком правки —
 *    то есть в самую узкую строку, какая у клуба бывает.
 * 2. **Когда ширины не хватает, уходит уточнение, а не фамилия.** Держится это порядком слов
 *    в [playerLine]: строка не переносится и режется многоточием с конца, поэтому первым стоит
 *    то, что различает людей.
 */
class ClubNameFitTest {

    // Task 19, Stage 3: read from values-ru/strings.xml by key, never a second, hand-typed
    // copy of the word (AppSourceTree.russianString).
    private val RETIRED = AppSourceTree.russianString("club_retired_note")

    /**
     * Что остаётся тексту в строке клуба: экран минус поля 24 с каждой стороны, минус слот
     * знака — «Править» вынимает его в каждую строку, и это узкий случай, а не редкий.
     */
    private fun rowTextWidth(screen: Dp): Dp = screen - 24.dp * 2 - ListRow.SLOT

    // ── Замер ────────────────────────────────────────────────────────────────────

    /**
     * Числа сняты по `golos_text.ttf` при `body` 17 sp — той же гарнитурой и тем же кеглем,
     * которыми строка и набрана.
     */
    @Test
    fun `полное имя меряется, а не прикидывается`() {
        assertDp(41.99f, TypeMetrics.width("Лена", MafiaType.body), "«Лена»")
        assertDp(100.55f, TypeMetrics.width("Александра", MafiaType.body), "«Александра»")
        assertDp(117.04f, TypeMetrics.width("Лена Петрова", MafiaType.body), "«Лена Петрова»")
        assertDp(175.61f, TypeMetrics.width("Александра Петрова", MafiaType.body), "«Александра Петрова»")
    }

    /**
     * **Фамилия удлинила строку в полтора раза, и это всё равно помещается.** 224 dp —
     * самая узкая строка клуба: телефон 320 dp, поля 24, вынутый знак 48.
     *
     * Держится это до масштаба 1.27 включительно; дальше многоточие начинает есть фамилию,
     * и это худший случай из худших — самое длинное имя, самый узкий телефон, режим правки.
     */
    @Test
    fun `полное имя помещается в самую узкую строку клуба`() {
        val narrow = rowTextWidth(320.dp)
        assertEquals(224.dp, narrow)

        val full = "Александра Петрова"
        assertTrue(TypeMetrics.width(full, MafiaType.body) <= narrow, "«$full» не помещается уже при 1.0")
        assertTrue(TypeMetrics.width(full, MafiaType.body, fontScale = 1.15f) <= narrow, "не помещается при 1.15")
        assertTrue(TypeMetrics.width(full, MafiaType.body, fontScale = 1.3f) > narrow, "граница уехала — пересними число")
    }

    /**
     * **Канарейка на образец.** Мерить одно имя вместо «Имени Фамилии» — ровно тот промах,
     * ради которого этот тест написан: «Александра» помещается в узкую строку и при 1.5,
     * то есть проверка на нём была бы зелёной всегда и не сторожила бы ничего.
     */
    @Test
    fun `замер по одному имени ничего не сторожит`() {
        val narrow = rowTextWidth(320.dp)

        assertTrue(
            TypeMetrics.width("Александра", MafiaType.body, fontScale = 1.5f) <= narrow,
            "если и одно имя перестало помещаться, проверка выше меряет не то",
        )
    }

    // ── Порядок обрезки ──────────────────────────────────────────────────────────

    /**
     * Строка режется многоточием с конца, и потому порядок слов в ней — это порядок того,
     * что переживёт узкий экран. Фамилия различает людей, короткое имя уточняет одного:
     * уйти обязано уточнение.
     */
    @Test
    fun `полное имя стоит первым, и многоточие ест уточнение`() {
        val player = ClubPlayer(
            id = "1",
            name = "Александра",
            shortName = "Саша",
            surname = "Петрова",
            active = true,
        )

        val line = playerLine(player, Color.Unspecified, RETIRED).text

        assertTrue(line.startsWith("Александра Петрова"), "строка начинается не с полного имени: «$line»")
        assertEquals("Александра Петрова · Саша", line)
    }

    /**
     * Короткое имя сравнивается с **именем**, а не с полным именем. Иначе у каждого, кого
     * за столом зовут его же именем, в строке появилось бы «Александра Петрова · Александра» —
     * то же самое, сказанное дважды, ради фамилии, которая к столу отношения не имеет.
     */
    @Test
    fun `фамилия не заставляет короткое имя повторять имя`() {
        val player = ClubPlayer(
            id = "1",
            name = "Александра",
            shortName = "Александра",
            surname = "Петрова",
            active = true,
        )

        assertEquals("Александра Петрова", playerLine(player, Color.Unspecified, RETIRED).text)
    }

    /** Без фамилии строка ровно та, что была: лишнего пробела в ней не появилось. */
    @Test
    fun `без фамилии строка не изменилась`() {
        val player = ClubPlayer(id = "1", name = "Глеб", shortName = "Глеб", active = false)

        assertEquals("Глеб · в отставке", playerLine(player, Color.Unspecified, RETIRED).text)
    }

    private fun assertDp(expected: Float, actual: Dp, hint: String) {
        assertTrue(
            kotlin.math.abs(actual.value - expected) < 0.01f,
            "ожидалось $expected dp, получено $actual $hint",
        )
    }
}
