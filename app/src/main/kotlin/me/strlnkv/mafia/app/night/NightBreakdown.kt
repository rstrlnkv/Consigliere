package me.strlnkv.mafia.app.night

import me.strlnkv.mafia.engine.ActionKind
import me.strlnkv.mafia.engine.Actor
import me.strlnkv.mafia.engine.NightAction
import me.strlnkv.mafia.engine.NightOutcome
import me.strlnkv.mafia.engine.PlayerState
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.RoleId
import me.strlnkv.mafia.engine.SeatNo

/**
 * Ночь словами. Живёт отдельно от экрана, который её показывает, потому что читателей
 * у разбора два: `NightSummaryScreen` сразу после ночи и карточка партии в архиве.
 *
 * Вторая копия этих строк разошлась бы с первой на первой же правке — и разошлась бы молча,
 * в архиве, где сверять не с чем: ведущий видит разбор один раз за партию, а карточку
 * открывает месяц спустя.
 */

/** Заголовок и строки под ним. Пустых секций разбор не печатает вовсе. */
data class Section(val title: String, val lines: List<String>)

/**
 * Строка заявки: «Мафия стреляет в место 6», «Шериф проверяет место 3».
 *
 * Одна на доску, где заявку ещё правят, и на карточку партии, где её читают годы спустя.
 * `Actor.FACTION` называется фракцией, `SOLO` — своей ролью: у коллективного выстрела нет
 * одной руки, сколько бы мафиози ни подало заявку.
 */
internal fun claimText(roleId: RoleId, abilityIndex: Int, target: SeatNo, catalog: RoleCatalog): String {
    val role = catalog.role(roleId)
    val ability = role.abilities[abilityIndex]
    return if (ability.actor == Actor.FACTION) {
        factionClaim(role.faction, ability.action, target)
    } else {
        role.name + " " + actionPhraseWithTargetSingular(ability.action, target)
    }
}

/**
 * Разбор ночи — полный, а не только список погибших. Пустые разделы не возвращаются вовсе:
 * тихая ночь должна выглядеть тихой, а не строкой из шести «нет».
 */
internal fun buildSections(
    outcome: NightOutcome,
    actions: List<NightAction>,
    players: List<PlayerState>,
    catalog: RoleCatalog,
): List<Section> {
    fun name(seat: SeatNo): String = players.firstOrNull { it.seat == seat }?.name.orEmpty()
    fun roleNameOf(seat: SeatNo): String =
        players.firstOrNull { it.seat == seat }?.roleId?.let { catalog.role(it).name } ?: "?"

    /** Заявки данного действия на эту цель — блокировки и защита голосования несут
     * в `NightOutcome` только цель, а смерть не несёт и стрелявшего. Всё, чего в исходе
     * нет, ищется в самих заявках. */
    fun claimsOn(action: ActionKind, target: SeatNo): List<NightAction> =
        actions.filter { a ->
            a.target == target && catalog.role(a.roleId).abilities[a.abilityIndex].action == action
        }

    fun actorFor(action: ActionKind, target: SeatNo): SeatNo? =
        claimsOn(action, target).firstOrNull()?.actorSeat

    /**
     * Кто стрелял в эту цель — по способности, а не по `Death.by`: у коллективного
     * выстрела нет одной руки, и движок её больше не выдумывает. `FACTION` называется
     * фракцией, `SOLO` — своей ролью. Три заявки мафии — один стрелок «Мафия».
     */
    fun attackersOn(target: SeatNo): List<String> =
        claimsOn(ActionKind.ATTACK, target).map { a ->
            val role = catalog.role(a.roleId)
            if (role.abilities[a.abilityIndex].actor == Actor.FACTION) {
                factionActorNoun(role.faction)
            } else {
                role.name
            }
        }.distinct()

    val sections = mutableListOf<Section>()

    if (outcome.deaths.isNotEmpty()) {
        sections += Section(
            "Погибшие",
            outcome.deaths.map { death ->
                // Названы стрелявшие, а не место: номер здесь только у погибшего.
                // Атаки одновременны — если их было несколько, чья долетела, не знает
                // никто, поэтому перечисляются все, а не выбирается одна.
                val attackers = attackersOn(death.seat)
                val by = when (attackers.size) {
                    0 -> ""
                    1 -> " — выстрел: ${attackers.single()}"
                    else -> " — выстрелы: ${attackers.joinToString(", ")}"
                }
                "Погиб игрок ${death.seat.value} — ${name(death.seat)}$by"
            },
        )
    }

    if (outcome.checks.isNotEmpty()) {
        sections += Section(
            "Проверки",
            outcome.checks.map { check ->
                "${roleNameOf(check.checkerSeat)} проверял ${check.target.value} — ${revealedText(check.revealed, catalog)}"
            },
        )
    }

    if (outcome.absorbed.isNotEmpty()) {
        sections += Section(
            "Поглощённые атаки",
            outcome.absorbed.map { a -> "${roleNameOf(a.by)} закрыл ${a.target.value}" },
        )
    }

    if (outcome.blocked.isNotEmpty()) {
        sections += Section(
            "Блокировки",
            outcome.blocked.sortedBy { it.value }.map { target ->
                val actor = actorFor(ActionKind.BLOCK, target)
                val who = actor?.let { roleNameOf(it) } ?: "Кто-то"
                "$who ходила к ${target.value}"
            },
        )
    }

    if (outcome.immortalitySpent.isNotEmpty()) {
        sections += Section(
            "Потраченное бессмертие",
            outcome.immortalitySpent.sortedBy { it.value }.map { seat -> "У ${seat.value} сгорело бессмертие" },
        )
    }

    if (outcome.voteProtected.isNotEmpty()) {
        sections += Section(
            "Защита от изгнания",
            outcome.voteProtected.sortedBy { it.value }.map { target ->
                val actor = actorFor(ActionKind.PROTECT_VOTE, target)
                val who = actor?.let { roleNameOf(it) } ?: "Кто-то"
                "$who прикрыл ${target.value} на завтра"
            },
        )
    }

    return sections
}
