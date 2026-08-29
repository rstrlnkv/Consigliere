package me.strlnkv.mafia.app.night

import me.strlnkv.mafia.engine.ActionKind
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.RevealedInfo
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.SeatNo

/**
 * Русские подписи для ночи в одном месте — доска, мастер и разбор берут отсюда,
 * чтобы «Чёрные стреляют» на шаге и «Чёрные стреляют → 6» на доске не разъехались
 * в двух независимо написанных строках.
 */

fun factionNounPlural(faction: Faction): String = when (faction) {
    Faction.RED -> "Красные"
    Faction.BLACK -> "Чёрные"
    Faction.NEUTRAL -> "Нейтралы"
}

fun factionNounSingular(faction: Faction): String = when (faction) {
    Faction.RED -> "Красный"
    Faction.BLACK -> "Чёрный"
    Faction.NEUTRAL -> "Нейтрал"
}

/** Вопрос ведущему на шаге — единственное число, обращение к носителю. */
fun questionFor(action: ActionKind): String = when (action) {
    ActionKind.ATTACK -> "Кого стреляют?"
    ActionKind.CHECK -> "Кого проверяешь?"
    ActionKind.BLOCK -> "К кому идёшь?"
    ActionKind.PROTECT_NIGHT -> "Кого лечишь?"
    ActionKind.PROTECT_VOTE -> "Кого прикрываешь на голосовании?"
}

/** Реплика коллективного шага — множественное число, фракция плюс действие. */
fun actionVerbPlural(action: ActionKind): String = when (action) {
    ActionKind.ATTACK -> "стреляют"
    ActionKind.CHECK -> "проверяют"
    ActionKind.BLOCK -> "идут"
    ActionKind.PROTECT_NIGHT -> "защищают"
    ActionKind.PROTECT_VOTE -> "прикрывают"
}

/** Строка заявки на доске — третье лицо единственного числа, с именем роли. */
fun actionVerbSingular(action: ActionKind): String = when (action) {
    ActionKind.ATTACK -> "стреляет в"
    ActionKind.CHECK -> "проверяет"
    ActionKind.BLOCK -> "идёт к"
    ActionKind.PROTECT_NIGHT -> "защищает"
    ActionKind.PROTECT_VOTE -> "прикрывает"
}

/** Строка заявки на доске, множественное число — коллективный шаг с целью. */
fun actionPhraseWithTargetPlural(action: ActionKind, target: SeatNo): String = when (action) {
    ActionKind.ATTACK -> "стреляют в место ${target.value}"
    ActionKind.CHECK -> "проверяют место ${target.value}"
    ActionKind.BLOCK -> "идут к месту ${target.value}"
    ActionKind.PROTECT_NIGHT -> "защищают место ${target.value}"
    ActionKind.PROTECT_VOTE -> "прикрывают место ${target.value}"
}

/** То же самое, единственное число — шаг `SOLO` с целью. */
fun actionPhraseWithTargetSingular(action: ActionKind, target: SeatNo): String = when (action) {
    ActionKind.ATTACK -> "стреляет в место ${target.value}"
    ActionKind.CHECK -> "проверяет место ${target.value}"
    ActionKind.BLOCK -> "идёт к месту ${target.value}"
    ActionKind.PROTECT_NIGHT -> "защищает место ${target.value}"
    ActionKind.PROTECT_VOTE -> "прикрывает место ${target.value}"
}

/**
 * То же самое, что видит шериф или дон на шаге проверки (спека §6, момент 2): для
 * крёстного `revealed` уже `RevealedInfo.OfFaction(RED)` — движок посчитал маскировку
 * заранее, тут её не перепроверяют и не дописывают правду рядом.
 */
fun revealedText(revealed: RevealedInfo, catalog: RoleCatalog): String = when (revealed) {
    is RevealedInfo.OfFaction -> factionNounSingular(revealed.faction)
    is RevealedInfo.OfRole -> catalog.role(revealed.roleId).name
}
