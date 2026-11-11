package me.strlnkv.mafia.engine

import kotlin.test.Test
import kotlin.test.assertFalse

class TableConfigTest {

    @Test
    fun `TableConfig does not carry a playerCount that could be confused with the seated count`() {
        // playerCount значило «сумма состава», а RosterValidator.validate ждёт «сколько
        // людей за столом» — подстановка одного вместо другого выключает CountMismatch,
        // и роли, которых больше или меньше, чем игроков, проходят проверку молча.
        // Свойство нигде не использовалось — источник правды один: сумма самого ростера.
        // Asked of the class itself (plain Java reflection), not of its text.
        val cls = TableConfig::class.java
        assertFalse(
            cls.declaredFields.any { it.name == "playerCount" } ||
                cls.methods.any { it.name == "getPlayerCount" },
            "TableConfig.playerCount должен остаться удалённым",
        )
    }
}
