package me.strlnkv.mafia.engine

enum class RosterError { CountMismatch, NoBlack, NoRed, UnknownRole, UnusableRole, EmptyRole }

enum class RosterWarning { BlackTooStrong, BlackTooWeak, TooManyNeutrals }

data class RosterReport(val errors: List<RosterError>, val warnings: List<RosterWarning>)

object RosterValidator {

    fun validate(roster: Map<RoleId, Int>, playerCount: Int, catalog: RoleCatalog): RosterReport {
        val errors = mutableListOf<RosterError>()
        val warnings = mutableListOf<RosterWarning>()

        val unknown = roster.keys.filterNot { catalog.contains(it) }
        if (unknown.isNotEmpty()) errors += RosterError.UnknownRole

        // Роль с CHECK без reveals, или с любой другой самодельной поломкой, настройку
        // стола проходит молча и роняет движок посреди первой же ночи, если состав сам
        // не позвал RoleValidator: поэтому он зовёт его на каждую известную роль.
        val known = roster.filterKeys { catalog.contains(it) }
        val unusable = known.keys.filter { RoleValidator.validate(catalog.role(it)).isNotEmpty() }
        if (unusable.isNotEmpty()) errors += RosterError.UnusableRole

        // Роль с нулём или минусом мест — не «нет роли», а состав, который нельзя раздать:
        // `Game.assignRoles` сверяет раздачу с составом по счёту, а счёт нулей не производит.
        if (roster.values.any { it <= 0 }) errors += RosterError.EmptyRole
        if (roster.values.sum() != playerCount) errors += RosterError.CountMismatch

        fun countOf(faction: Faction) =
            known.entries.filter { catalog.role(it.key).faction == faction }.sumOf { it.value }

        val black = countOf(Faction.BLACK)
        val red = countOf(Faction.RED)
        val neutral = countOf(Faction.NEUTRAL)

        if (black == 0) errors += RosterError.NoBlack
        if (red == 0) errors += RosterError.NoRed

        if (errors.isEmpty() && playerCount > 0) {
            val share = black.toDouble() / playerCount
            if (share > 0.40) warnings += RosterWarning.BlackTooStrong
            if (share < 0.20) warnings += RosterWarning.BlackTooWeak
            if (neutral >= 2 && playerCount < 15) warnings += RosterWarning.TooManyNeutrals
        }

        return RosterReport(errors.distinct(), warnings.distinct())
    }
}
