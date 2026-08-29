package me.strlnkv.mafia.data

/**
 * Игрок клуба. `id` — то, чем партия в архиве привязана к человеку, а не к его имени.
 *
 * Имён у человека три, и это не дублирование:
 * - [name] — как он записан в клубе;
 * - [shortName] — как его зовут за столом: в плитку места помещается 66 dp, «Александра» — 78,
 *   а обрезок читается хуже пустого места и врёт про длину;
 * - [accusative] — вторая форма для разбора ночи: «Ночью город потерял Лену».
 *
 * Умолчания [shortName] и [accusative] — не догадка, а запасной вариант: имя как есть.
 * Догадку (правило падежа) подставляет тот, кто заводит игрока, и ведущий её правит.
 */
data class ClubPlayer(
    val id: String,
    val name: String,
    val shortName: String = name,
    val accusative: String = name,
    val gender: Gender? = null,
    val active: Boolean,
)
