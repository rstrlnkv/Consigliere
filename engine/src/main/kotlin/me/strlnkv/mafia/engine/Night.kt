package me.strlnkv.mafia.engine

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class NightAction(
    val actorSeat: SeatNo,
    val roleId: RoleId,
    val abilityIndex: Int,
    val target: SeatNo,
)

@Serializable
sealed interface RevealedInfo {
    @Serializable
    @SerialName("OfFaction")
    data class OfFaction(val faction: Faction) : RevealedInfo
    @Serializable
    @SerialName("OfRole")
    data class OfRole(val roleId: RoleId) : RevealedInfo

    /**
     * **Ответ «да или нет» на вопрос об одной конкретной роли.**
     *
     * Так проверяет дон: он ищет шерифа и узнаёт только, шериф перед ним или нет.
     * Прежде дон получал точную роль ([OfRole]) и узнавал заодно доктора, красотку
     * и всех остальных — это сильнее, чем даёт любой свод правил, и ведущему такое
     * вслух не объявишь одним словом.
     *
     * [sought] хранится в ответе, а не выводится из роли проверяющего: партия читается
     * из архива тем каталогом, с которым её собрали, и вопрос обязан пережить правку роли.
     */
    @Serializable
    @SerialName("Match")
    data class Match(val sought: RoleId, val matched: Boolean) : RevealedInfo
}

@Serializable
data class CheckResult(val checkerSeat: SeatNo, val target: SeatNo, val revealed: RevealedInfo)

/**
 * Защита поглотила одну атаку. Не «спасение»: при двух атаках и одной защите
 * цель всё равно погибает, а поглощение всё равно было и должно быть видно ведущему.
 */
@Serializable
data class AttackAbsorbed(val target: SeatNo, val by: SeatNo)

@Serializable
data class NightOutcome(
    val deaths: List<Death>,
    val checks: List<CheckResult>,
    val blocked: Set<SeatNo>,
    val absorbed: List<AttackAbsorbed>,
    val immortalitySpent: Set<SeatNo>,
    val voteProtected: Set<SeatNo>,
)
