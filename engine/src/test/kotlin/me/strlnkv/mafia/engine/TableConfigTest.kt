package me.strlnkv.mafia.engine

import java.io.File
import kotlin.test.Test
import kotlin.test.assertFalse

class TableConfigTest {

    @Test
    fun `TableConfig does not carry a playerCount that could be confused with the seated count`() {
        // playerCount значило «сумма состава», а RosterValidator.validate ждёт «сколько
        // людей за столом» — подстановка одного вместо другого выключает CountMismatch,
        // и роли, которых больше или меньше, чем игроков, проходят проверку молча.
        // Свойство нигде не использовалось — источник правды один: сумма самого ростера.
        val source = File("src/main/kotlin/me/strlnkv/mafia/engine/TableConfig.kt").readText()
        assertFalse(source.contains("playerCount"), "TableConfig.playerCount должен остаться удалённым")
    }
}
