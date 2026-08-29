package me.strlnkv.mafia.engine

import kotlinx.serialization.Serializable

@Serializable
enum class Faction { RED, BLACK, NEUTRAL }

@Serializable
enum class ActionKind { BLOCK, CHECK, PROTECT_NIGHT, PROTECT_VOTE, ATTACK }

@Serializable
enum class Reveals { FACTION, EXACT_ROLE }

@Serializable
enum class TargetRule {
    ANY_ALIVE,
    NOT_SELF,

    /** Не та же цель, что вчера, и не сам актор. */
    NOT_SAME_AS_LAST_NIGHT,
}

@Serializable
enum class Cadence { EVERY_NIGHT, ONCE_PER_GAME }

@Serializable
enum class Actor { SOLO, FACTION }

@Serializable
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

@Serializable
data class Ability(
    val action: ActionKind,
    val reveals: Reveals? = null,
    val target: TargetRule,
    val cadence: Cadence,
    val actor: Actor,
    val priority: Int,
)

@Serializable
data class Role(
    val id: RoleId,
    val name: String,
    val faction: Faction,
    val abilities: List<Ability>,
    val passive: Passive,
    val wakeOrder: Int,
    val builtIn: Boolean,
)
