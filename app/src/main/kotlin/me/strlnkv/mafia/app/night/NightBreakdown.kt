package me.strlnkv.mafia.app.night

import me.strlnkv.mafia.app.common.SeatNames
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
 * Строка заявки: «Мафия стреляет в Лену», «Шериф проверяет Глеба».
 *
 * Одна на доску, где заявку ещё правят, и на карточку партии, где её читают годы спустя.
 * `Actor.FACTION` называется фракцией, `SOLO` — своей ролью: у коллективного выстрела нет
 * одной руки, сколько бы мафиози ни подало заявку.
 *
 * **Одна заявка — одна строка, даже когда следствий два.** Ведомые способности
 * (`Ability.sharesTargetWith`) цель не выбирают, а берут эту же, и в строке они стоят
 * рядом: «Красотка блокирует и защищает Глеба». Две строки на одно и то же место
 * ведущий читал бы как два хода, а ход у него был один.
 *
 * Список собирается из данных роли, а не из имени «Красотка»: самодельная роль,
 * собранная так же, назовётся так же.
 */
internal fun claimText(
    roleId: RoleId,
    abilityIndex: Int,
    target: SeatNo,
    catalog: RoleCatalog,
    names: SeatNames,
): String {
    val role = catalog.role(roleId)
    val ability = role.abilities[abilityIndex]
    val actions = listOf(ability.action) +
        role.abilities.filter { it.sharesTargetWith == abilityIndex }.map { it.action }
    return if (ability.actor == Actor.FACTION) {
        factionClaim(role.faction, actions, target, names)
    } else {
        role.name + " " + actionPhraseWithTargetSingular(actions, target, names)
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
    names: SeatNames,
): List<Section> {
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
                // Названы стрелявшие, а не место. Атаки одновременны — если их было
                // несколько, чья долетела, не знает никто, поэтому перечисляются все,
                // а не выбирается одна.
                //
                // Строка начинается с имени и на этом кончает про погибшего: «Погиб игрок 6
                // — Лена» называло человека дважды, номером и именем, а заголовок раздела
                // и так говорит «Погибшие». Глагола тут нет и по второй причине: «погиб»
                // и «погибла» разошлись бы с родом, которого строка не знает.
                val attackers = attackersOn(death.seat)
                val by = when (attackers.size) {
                    0 -> ""
                    1 -> " · выстрел: ${attackers.single()}"
                    else -> " · выстрелы: ${attackers.joinToString(", ")}"
                }
                names.nominative(death.seat) + by
            },
        )
    }

    if (outcome.checks.isNotEmpty()) {
        sections += Section(
            "Проверки",
            outcome.checks.map { check ->
                // Двоеточие вместо тире: ответ проверки — это её результат, а не второе имя цели.
                // Словарь тот же, что у мастера ночи, и это не экономия строки: у одного факта
                // одно имя, иначе ведущий сверяет «Мафии нет» из мастера с «Красным» отсюда (§8).
                "${roleNameOf(check.checkerSeat)} проверял ${names.accusative(check.target)}: " +
                    checkVerdict(check.revealed, catalog)
            },
        )
    }

    if (outcome.absorbed.isNotEmpty()) {
        sections += Section(
            "Поглощённые атаки",
            outcome.absorbed.map { a -> "${roleNameOf(a.by)} закрыл ${names.accusative(a.target)}" },
        )
    }

    if (outcome.blocked.isNotEmpty()) {
        sections += Section(
            "Блокировки",
            outcome.blocked.sortedBy { it.value }.map { target ->
                val actor = actorFor(ActionKind.BLOCK, target)
                val who = actor?.let { roleNameOf(it) } ?: "Кто-то"
                // «Блокировал», а не «ходил к»: с именем это был бы дательный падеж, а второй
                // формы имени, кроме винительного, у игрока нет (см. `SeatNames`). Заодно ушло
                // женское «ходила», которое стояло тут при любой роли, включая «Вор».
                "$who блокировал ${names.accusative(target)}"
            },
        )
    }

    if (outcome.immortalitySpent.isNotEmpty()) {
        sections += Section(
            "Потраченное бессмертие",
            // Одно имя в строке: «у Глеба» — родительный падеж, которого у имени нет,
            // а заголовок раздела и так сказал, что именно сгорело.
            outcome.immortalitySpent.sortedBy { it.value }.map { seat -> names.nominative(seat) },
        )
    }

    if (outcome.voteProtected.isNotEmpty()) {
        sections += Section(
            "Защита от изгнания",
            outcome.voteProtected.sortedBy { it.value }.map { target ->
                val actor = actorFor(ActionKind.PROTECT_VOTE, target)
                val who = actor?.let { roleNameOf(it) } ?: "Кто-то"
                "$who прикрыл ${names.accusative(target)} на завтра"
            },
        )
    }

    return sections
}
