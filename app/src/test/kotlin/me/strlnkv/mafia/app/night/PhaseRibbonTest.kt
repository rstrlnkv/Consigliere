package me.strlnkv.mafia.app.night

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.common.PhaseWords
import me.strlnkv.mafia.app.common.WakeItem
import me.strlnkv.mafia.app.common.WakeStatus
import me.strlnkv.mafia.app.common.currentPhaseIndex
import me.strlnkv.mafia.app.common.phaseColumns
import me.strlnkv.mafia.app.common.ribbonRows
import me.strlnkv.mafia.app.common.testFactionWords
import me.strlnkv.mafia.app.common.wakeItemLabel
import me.strlnkv.mafia.engine.Faction

/**
 * Лента фаз читается из `wakeOrder` и больше ниоткуда. Проверяется ровно то, что нельзя
 * увидеть на экране: попал ли шаг в свою колонку и в каком порядке колонки стоят.
 */
class PhaseRibbonTest {

    // Task 19, Stage 3: words read from values-ru/strings.xml by key — the same shape
    // ClubRecordTest already draws, never a second, hand-typed copy of the words.
    private val words = PhaseWords(
        block = AppSourceTree.russianString("common_phase_block"),
        black = AppSourceTree.russianString("common_phase_black"),
        neutrals = AppSourceTree.russianString("common_phase_neutrals"),
        checks = AppSourceTree.russianString("common_phase_checks"),
        protection = AppSourceTree.russianString("common_phase_protection"),
        gunman = AppSourceTree.russianString("common_phase_gunman"),
        more = AppSourceTree.russianString("common_phase_more"),
    )

    private val factionWords = testFactionWords()

    private fun phaseColumns(stack: List<WakeItem>) = phaseColumns(stack, words)

    private fun solo(name: String, order: Int, status: WakeStatus = WakeStatus.FUTURE) =
        WakeItem(faction = null, roleName = name, wakeOrder = order, status = status)

    private fun collective(faction: Faction, order: Int, status: WakeStatus = WakeStatus.FUTURE) =
        WakeItem(faction = faction, roleName = null, wakeOrder = order, status = status)

    @Test
    fun `decades make the columns, units make the order inside`() {
        val columns = phaseColumns(
            listOf(
                solo("Путана", 10),
                collective(Faction.BLACK, 20),
                solo("Дон", 21),
                solo("Шериф", 40),
                solo("Доктор", 50),
            ),
        )

        assertEquals(
            listOf("Блок", "Чёрные", "Проверки", "Защита"),
            columns.map { it.title },
        )
        assertEquals(listOf("Мафия", "Дон"), columns[1].items.map { wakeItemLabel(it, factionWords) })
    }

    /**
     * Личная проверка дона стоит в «Чёрных», а не в «Проверках»: `wakeOrder = 21`, и ведущий
     * спрашивает его, не закрывая фракцию. Колонка выводится из числа, а не из действия, —
     * иначе понадобилось бы второе поле в редакторе ролей.
     */
    @Test
    fun `the don's own check stays with the blacks`() {
        val columns = phaseColumns(listOf(solo("Дон", 21), solo("Шериф", 40)))

        assertEquals("Чёрные", columns.first().title)
        assertEquals(listOf("Дон"), columns.first().items.map { wakeItemLabel(it, factionWords) })
    }

    @Test
    fun `columns come out in wake order even when the stack does not`() {
        val columns = phaseColumns(
            listOf(solo("Доктор", 50), solo("Путана", 10), solo("Шериф", 40)),
        )

        assertEquals(listOf("Блок", "Проверки", "Защита"), columns.map { it.title })
    }

    /** Внутри колонки — по единицам, чтобы дозаписанный потраченный шаг не встал в конец. */
    @Test
    fun `units order the roles inside one column`() {
        val columns = phaseColumns(
            listOf(solo("Ясновидящий", 41, WakeStatus.SPENT), solo("Шериф", 40)),
        )

        assertEquals(listOf("Шериф", "Ясновидящий"), columns.single().items.map { wakeItemLabel(it, factionWords) })
    }

    /**
     * Самодельная роль может встать в десяток, которому имени не придумано. Колонка без имени
     * лучше роли, потерянной из ленты: ведущий увидит, что кого-то ещё будят.
     */
    @Test
    fun `a decade nobody named still gets a column`() {
        val columns = phaseColumns(listOf(solo("Провидица", 70)))

        assertEquals(listOf("Ещё"), columns.map { it.title })
    }

    @Test
    fun `a collective step is signed by the faction, not by its lead role`() {
        assertEquals("Мафия", wakeItemLabel(collective(Faction.BLACK, 20), factionWords))
        assertEquals("Красные", wakeItemLabel(collective(Faction.RED, 20), factionWords))
    }

    @Test
    fun `an empty night has no columns at all`() {
        assertEquals(emptyList(), phaseColumns(emptyList()))
    }

    // ── Сжатая лента: колонки все, имена ролей уходят ────────────────────────────

    private val night = listOf(
        solo("Путана", 10),
        collective(Faction.BLACK, 20),
        solo("Дон", 21),
        solo("Шериф", 40, WakeStatus.CURRENT),
        solo("Ясновидящий", 41),
        solo("Доктор", 50),
    )

    /**
     * **Правильный размен обратный прежнему.** Третьей ступенью лестницы стояло «лента
     * в одну строку, только текущая фаза», и это был худший из возможных разменов: лента
     * существует, чтобы ведущий видел форму ночи и своё место в ней, и первым же уплотнением
     * она этой способности лишалась. Терялся контекст, оставалась деталь — при том что
     * деталь дублируется репликой в 34 sp рядом.
     */
    @Test
    fun `сжатая лента показывает все фазы, а не одну`() {
        val columns = phaseColumns(night)

        assertEquals(listOf("Блок", "Чёрные", "Проверки", "Защита"), columns.map { it.title })
        assertTrue(columns.all { ribbonRows(it, headsOnly = true).isEmpty() }, "имена ролей обязаны уйти")
        assertTrue(columns.all { ribbonRows(it, headsOnly = false).isNotEmpty() }, "и вернуться в полной ленте")
    }

    /** Экономия — 36 dp вместо 18: вдвое больше, и при этом форма ночи цела. */
    @Test
    fun `сжатие ленты стоит вдвое больше прежнего`() {
        assertEquals(36.dp, NightRhythm.RIBBON - NightRhythm.RIBBON_HEADS_ONLY)
        assertEquals(NightRhythm.RIBBON_ROLES_HEIGHT, NightRhythm.RIBBON - NightRhythm.RIBBON_HEADS_ONLY)
        assertEquals(29.dp, NightRhythm.RIBBON_HEADS_ONLY, "заголовок с линейкой под ним")
    }

    /**
     * **Текущая фаза держится в видимой области сама.** На узком экране четыре заголовка
     * не помещаются, и уезжать должна пройденная часть, а не предстоящая: лента встаёт
     * текущей колонкой к левому краю.
     */
    @Test
    fun `текущая фаза находится при любом числе фаз`() {
        val columns = phaseColumns(night)

        assertEquals(2, currentPhaseIndex(columns), "проверки — третья колонка из четырёх")

        for (order in listOf(10, 20, 40, 50, 60)) {
            val stack = night.map { item ->
                if (item.wakeOrder == order) item.copy(status = WakeStatus.CURRENT)
                else item.copy(status = WakeStatus.FUTURE)
            }
            val shown = phaseColumns(stack)
            val index = currentPhaseIndex(shown)

            assertTrue(index in shown.indices || shown.isEmpty(), "фаза $order выпала из ленты")
            if (shown.any { c -> c.items.any { it.status == WakeStatus.CURRENT } }) {
                assertTrue(
                    shown[index].items.any { it.status == WakeStatus.CURRENT },
                    "лента встала не на ту колонку для фазы $order",
                )
            }
        }
    }

    /** Текущей нет вовсе — лента стоит с начала, а не прячет начало ночи. */
    @Test
    fun `без текущей фазы лента стоит с начала`() {
        assertEquals(0, currentPhaseIndex(phaseColumns(listOf(solo("Доктор", 50)))))
        assertEquals(0, currentPhaseIndex(emptyList()))
    }
}
