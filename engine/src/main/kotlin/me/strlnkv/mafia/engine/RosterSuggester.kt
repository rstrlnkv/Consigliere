package me.strlnkv.mafia.engine

/**
 * Правила из спеки, раздел 9:
 * чёрных floor(N/3), дон с трёх чёрных, шериф всегда, доктор с 7,
 * нейтрал с 11, путана с 13, телохранитель с 14, остаток — мирные.
 */
object RosterSuggester {

    fun suggest(playerCount: Int): Map<RoleId, Int> {
        require(playerCount >= 4) { "At least four players, asked for $playerCount" }

        val black = playerCount / 3
        val roster = mutableMapOf<RoleId, Int>()

        var blackLeft = black
        if (black >= 3) {
            roster[BuiltInRoles.DON] = 1
            blackLeft--
        }
        if (playerCount >= 13) {
            roster[BuiltInRoles.COURTESAN] = 1
            blackLeft--
        }
        if (blackLeft > 0) roster[BuiltInRoles.MAFIA] = blackLeft

        roster[BuiltInRoles.SHERIFF] = 1
        // Десятка выпадает из правила намеренно: это классический спортивный стол
        // (дон, две мафии, шериф, шесть мирных), и доктора в нём нет.
        if (playerCount >= 7 && playerCount != 10) roster[BuiltInRoles.DOCTOR] = 1
        if (playerCount >= 14) roster[BuiltInRoles.BODYGUARD] = 1
        if (playerCount >= 11) roster[BuiltInRoles.MANIAC] = 1

        val assigned = roster.values.sum()
        roster[BuiltInRoles.CIVILIAN] = playerCount - assigned

        return roster.filterValues { it > 0 }
    }
}
