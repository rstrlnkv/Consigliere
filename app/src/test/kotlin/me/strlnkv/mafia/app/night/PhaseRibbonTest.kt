package me.strlnkv.mafia.app.night

import me.strlnkv.mafia.engine.Faction
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Лента фаз читается из `wakeOrder` и больше ниоткуда. Проверяется ровно то, что нельзя
 * увидеть на экране: попал ли шаг в свою колонку и в каком порядке колонки стоят.
 */
class PhaseRibbonTest {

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
        assertEquals(listOf("Мафия", "Дон"), columns[1].items.map { it.label })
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
        assertEquals(listOf("Дон"), columns.first().items.map { it.label })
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

        assertEquals(listOf("Шериф", "Ясновидящий"), columns.single().items.map { it.label })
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
        assertEquals("Мафия", collective(Faction.BLACK, 20).label)
        assertEquals("Красные", collective(Faction.RED, 20).label)
    }

    @Test
    fun `an empty night has no columns at all`() {
        assertEquals(emptyList(), phaseColumns(emptyList()))
    }
}
