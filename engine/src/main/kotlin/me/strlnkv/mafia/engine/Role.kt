package me.strlnkv.mafia.engine

import kotlinx.serialization.Serializable

@Serializable
enum class Faction { RED, BLACK, NEUTRAL }

@Serializable
enum class ActionKind { BLOCK, CHECK, PROTECT_NIGHT, PROTECT_VOTE, ATTACK }

@Serializable
enum class Reveals {
    /** Красный или чёрный. Так проверяет шериф — и так же его обманывают пассивы. */
    FACTION,

    /** Точная роль. Остаётся для самодельных ролей: ведущий вправе завести провидца. */
    EXACT_ROLE,

    /** Одна роль, «да или нет». Так дон ищет шерифа; какую именно роль — в `Ability.seeks`. */
    ROLE_MATCH,
}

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

/**
 * `sharesTargetWith` — **одна заявка, два следствия.** Способность с этим полем цель не
 * выбирает: она берёт ту, которую назвали способности с этим номером у той же роли.
 * Мастер ночи её не спрашивает, а резолвер применяет — на своей стадии, со своим
 * приоритетом.
 *
 * Так устроена красотка: выбранный ею не пользуется способностями и не может быть убит.
 * Одно указание пальцем за столом — блокировка на стадии 10 и защита на стадии 30.
 * Двумя независимыми способностями это не выразить: движку было бы нечем запретить
 * ведущему назвать разные места, а за столом такого не бывает.
 *
 * Стадии при этом не сливаются — они и остаются двумя, с разными приоритетами. Общая
 * у способностей цель, а не очередь.
 *
 * `null` — обычный случай: способность выбирает цель сама и получает собственный шаг.
 * Ссылаться можно только на ведущую способность (у которой поле пустое) и не на себя;
 * цепочек не бывает, за этим следит [RoleValidator].
 */
@Serializable
data class Ability(
    val action: ActionKind,
    val reveals: Reveals? = null,
    val target: TargetRule,
    val cadence: Cadence,
    val actor: Actor,
    val priority: Int,
    val sharesTargetWith: Int? = null,
    /**
     * Кого ищет проверка вида [Reveals.ROLE_MATCH]. У прочих проверок пусто.
     *
     * Поле, а не зашитый в движок «дон ищет шерифа»: ведущий вправе завести роль,
     * которая ищет маньяка или доктора, и правило от этого не меняется.
     */
    val seeks: RoleId? = null,
)

/**
 * `nameFeminine` — the same role, agreeing with a woman: "Lena was a civilian", spelled the
 * way the table's language spells that agreement. The form lives on the role, not on the
 * screen: a table of declensions kept somewhere in parsing would become a second place of
 * truth and would still know nothing about a custom role — the host types "Seeress" and
 * gets it back as typed.
 *
 * `null` is not "forgot to fill in" but "nothing to fill": the shipped English catalogue
 * ([RoleCatalog.builtIn] with no name pack) leaves it `null` on every built-in role, because
 * English marks no such agreement. A name pack for a language that does — Russian's, built in
 * `:app` from resources — fills it in role by role; whoever writes a sentence falls back to
 * `name` when the second form is absent.
 */
@Serializable
data class Role(
    val id: RoleId,
    val name: String,
    val nameFeminine: String? = null,
    val faction: Faction,
    val abilities: List<Ability>,
    val passive: Passive,
    val wakeOrder: Int,
    val builtIn: Boolean,
)
