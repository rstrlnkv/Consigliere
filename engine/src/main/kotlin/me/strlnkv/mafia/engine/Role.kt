package me.strlnkv.mafia.engine

enum class Faction { RED, BLACK, NEUTRAL }

enum class ActionKind { BLOCK, CHECK, PROTECT_NIGHT, PROTECT_VOTE, ATTACK }

enum class Reveals { FACTION, EXACT_ROLE }

enum class TargetRule { ANY_ALIVE, NOT_SELF, NOT_SAME_AS_LAST_NIGHT }

enum class Cadence { EVERY_NIGHT, ONCE_PER_GAME }

enum class Actor { SOLO, FACTION }

enum class Passive {
    NONE,
    SURVIVES_FIRST_ATTACK,
    IMMUNE_TO_BLOCK,
    SHOWS_AS_RED,
    SHOWS_AS_BLACK,
    DOUBLE_VOTE,
}

/**
 * Приоритеты стадий ночного конвейера.
 *
 * PROTECT_VOTE в конвейере не участвует: заявка подаётся ночью, а читает её
 * голосование следующего дня. Приоритет такой способности не используется.
 */
object Priority {
    const val BLOCK = 10
    const val CHECK = 20
    const val PROTECT = 30
    const val ATTACK = 40
}

data class Ability(
    val action: ActionKind,
    val reveals: Reveals? = null,
    val target: TargetRule,
    val cadence: Cadence,
    val actor: Actor,
    val priority: Int,
)

data class Role(
    val id: RoleId,
    val name: String,
    val faction: Faction,
    val abilities: List<Ability>,
    val passive: Passive,
    val wakeOrder: Int,
    val builtIn: Boolean,
)
