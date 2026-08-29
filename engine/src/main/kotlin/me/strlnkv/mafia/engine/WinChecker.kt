package me.strlnkv.mafia.engine

sealed interface WinState {
    data object Continue : WinState
    data object Draw : WinState
    data class Won(val faction: Faction) : WinState
}

/**
 * Нейтрал — враг всем: для паритета мафии он считается наравне с мирными.
 *
 * Из четырёх правил порядок важен ровно у одной пары: ничья проверяется раньше победы
 * красных, иначе пустой стол отдаёт `Won(RED)` — при нуле живых чёрных и нейтралов тоже
 * ноль. Остальные пары взаимоисключающи: единственный живой нейтрал означает, что чёрных
 * нет, и охрана `black > 0` не пускает правило паритета.
 */
object WinChecker {

    fun check(state: GameState, catalog: RoleCatalog): WinState {
        val alive = state.alivePlayers
        if (alive.isEmpty()) return WinState.Draw

        // Место без роли ни за кого не играет, но в паритет входит как «прочие» —
        // так же терпимо, как это делают стадии ночного конвейера.
        val factions = alive.mapNotNull { player -> player.roleId?.let { catalog.role(it).faction } }
        val black = factions.count { it == Faction.BLACK }
        val neutral = factions.count { it == Faction.NEUTRAL }
        val others = alive.size - black

        if (alive.size == 1 && neutral == 1) return WinState.Won(Faction.NEUTRAL)
        if (black > 0 && black >= others) return WinState.Won(Faction.BLACK)
        if (black == 0 && neutral == 0) return WinState.Won(Faction.RED)
        return WinState.Continue
    }
}
