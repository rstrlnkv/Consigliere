package me.strlnkv.mafia.engine

enum class RoleProblem {
    BLANK_NAME,
    TOO_MANY_ABILITIES,
    CHECK_WITHOUT_REVEALS,
    REVEALS_ON_NON_CHECK,
    PRIORITY_OUT_OF_RANGE,
    COLLECTIVE_ONCE_PER_GAME,
}

/** Одна претензия к роли. abilityIndex = null — претензия к самой роли, а не к способности. */
data class RoleFault(val problem: RoleProblem, val abilityIndex: Int? = null)

object RoleValidator {

    private const val MAX_ABILITIES = 2

    fun validate(role: Role): List<RoleFault> {
        val faults = mutableListOf<RoleFault>()

        if (role.name.isBlank()) faults += RoleFault(RoleProblem.BLANK_NAME)
        if (role.abilities.size > MAX_ABILITIES) faults += RoleFault(RoleProblem.TOO_MANY_ABILITIES)

        role.abilities.forEachIndexed { index, ability ->
            if (ability.action == ActionKind.CHECK && ability.reveals == null) {
                faults += RoleFault(RoleProblem.CHECK_WITHOUT_REVEALS, index)
            }
            if (ability.action != ActionKind.CHECK && ability.reveals != null) {
                faults += RoleFault(RoleProblem.REVEALS_ON_NON_CHECK, index)
            }
            if (ability.priority !in 1..99) {
                faults += RoleFault(RoleProblem.PRIORITY_OUT_OF_RANGE, index)
            }
            // Потраченные способности считаются по игроку, а не по фракции,
            // поэтому «один раз за партию на всю фракцию» движок выразить не может.
            if (ability.actor == Actor.FACTION && ability.cadence == Cadence.ONCE_PER_GAME) {
                faults += RoleFault(RoleProblem.COLLECTIVE_ONCE_PER_GAME, index)
            }
        }

        return faults
    }
}
