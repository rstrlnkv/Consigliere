package me.strlnkv.mafia.engine

enum class RoleProblem {
    BLANK_NAME,
    TOO_MANY_ABILITIES,
    CHECK_WITHOUT_REVEALS,
    REVEALS_ON_NON_CHECK,
    PRIORITY_OUT_OF_RANGE,
    COLLECTIVE_ONCE_PER_GAME,
    COLLECTIVE_REPEAT_RULE,
    SHARED_TARGET_BROKEN_LINK,
    SHARED_TARGET_MISMATCH,

    /**
     * Проверка «да или нет» не сказала, кого ищет. Такая роль дошла бы до первой же ночи
     * и уронила бы её: резолверу нечего сравнивать с ролью цели.
     */
    ROLE_MATCH_WITHOUT_SEEKS,

    /** Роль, которую ищут, названа у проверки, которая ищет не роль. */
    SEEKS_WITHOUT_ROLE_MATCH,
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
            if (ability.reveals == Reveals.ROLE_MATCH && ability.seeks == null) {
                faults += RoleFault(RoleProblem.ROLE_MATCH_WITHOUT_SEEKS, index)
            }
            if (ability.reveals != Reveals.ROLE_MATCH && ability.seeks != null) {
                faults += RoleFault(RoleProblem.SEEKS_WITHOUT_ROLE_MATCH, index)
            }
            if (ability.priority !in 1..99) {
                faults += RoleFault(RoleProblem.PRIORITY_OUT_OF_RANGE, index)
            }
            // Потраченные способности считаются по игроку, а не по фракции,
            // поэтому «один раз за партию на всю фракцию» движок выразить не может.
            if (ability.actor == Actor.FACTION && ability.cadence == Cadence.ONCE_PER_GAME) {
                faults += RoleFault(RoleProblem.COLLECTIVE_ONCE_PER_GAME, index)
            }
            // «Не в ту же цель, что вчера» тоже считается по игроку, а заявку от фракции
            // подаёт каждую ночь кто угодно из неё — правило просто не сработало бы.
            if (ability.actor == Actor.FACTION && ability.target == TargetRule.NOT_SAME_AS_LAST_NIGHT) {
                faults += RoleFault(RoleProblem.COLLECTIVE_REPEAT_RULE, index)
            }
            // Общая цель у пары способностей: ведомая не спрашивает цель, а берёт её.
            // Ведущей может быть только та, что цель выбирает сама, и только не эта же —
            // иначе брать не у кого, и половина роли молча не сработает. Цепочек нет
            // намеренно: их пришлось бы разворачивать и в плане ночи, и в резолвере,
            // а «одна заявка — два следствия» цепочки не требует.
            val lead = ability.sharesTargetWith
            if (lead != null) {
                val leader = role.abilities.getOrNull(lead)
                if (lead == index || leader == null || leader.sharesTargetWith != null) {
                    faults += RoleFault(RoleProblem.SHARED_TARGET_BROKEN_LINK, index)
                } else if (!sameClaim(leader, ability)) {
                    faults += RoleFault(RoleProblem.SHARED_TARGET_MISMATCH, index)
                }
            }
        }

        return faults
    }

    /**
     * Совпадают ли способности в том, о чём ведущего спрашивают **один раз**.
     *
     * Заявка описывается тремя полями: какие места предлагать (`target`), как часто
     * спрашивать (`cadence`) и кто подаёт (`actor`). Их у общей цели спрашивают на шаге
     * ведущей способности, и своё значение у ведомой просто некому прочитать: разойдясь,
     * они врут — «раз за партию», которое срабатывает каждую ночь, или правило выбора,
     * которое никого никуда не пускает.
     *
     * Чем способности обязаны отличаться, здесь нет намеренно: действие, `reveals`
     * и приоритет — это следствие, а следствий у одной заявки как раз два, и стадии
     * у них разные. Красотка блокирует на 10 и защищает на 30.
     */
    private fun sameClaim(leader: Ability, follower: Ability): Boolean =
        leader.target == follower.target &&
            leader.cadence == follower.cadence &&
            leader.actor == follower.actor
}
