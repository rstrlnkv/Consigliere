package me.strlnkv.mafia.engine

enum class RoleProblem {
    BlankName,
    TooManyAbilities,
    CheckWithoutReveals,
    RevealsOnNonCheck,
    PriorityOutOfRange,
}

object RoleValidator {

    private const val MAX_ABILITIES = 2

    fun validate(role: Role): List<RoleProblem> {
        val problems = mutableListOf<RoleProblem>()

        if (role.name.isBlank()) problems += RoleProblem.BlankName
        if (role.abilities.size > MAX_ABILITIES) problems += RoleProblem.TooManyAbilities

        for (ability in role.abilities) {
            if (ability.action == ActionKind.CHECK && ability.reveals == null) {
                problems += RoleProblem.CheckWithoutReveals
            }
            if (ability.action != ActionKind.CHECK && ability.reveals != null) {
                problems += RoleProblem.RevealsOnNonCheck
            }
            if (ability.priority !in 1..99) {
                problems += RoleProblem.PriorityOutOfRange
            }
        }

        return problems.distinct()
    }
}
