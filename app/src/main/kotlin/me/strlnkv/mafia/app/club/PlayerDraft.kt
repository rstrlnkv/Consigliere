package me.strlnkv.mafia.app.club

import me.strlnkv.mafia.app.common.accusativeOf
import me.strlnkv.mafia.data.ClubPlayer
import me.strlnkv.mafia.data.Gender

/**
 * Карточка игрока, пока её заполняют. Живёт отдельно от экрана, потому что правило
 * «подставлять, пока не поправили руками» — это поведение, а не вёрстка, и его надо проверять.
 *
 * Короткое имя и вторая форма подставляются от имени ровно до первой правки руками:
 * тронутое поле правилу больше не принадлежит. Карточка уже заведённого игрока
 * ([of]) считается тронутой целиком — то, что лежит в базе, ведущий однажды уже видел.
 */
data class PlayerDraft(
    val name: String = "",
    val shortName: String = "",
    val accusative: String = "",
    /**
     * Фамилия. Правилу она не принадлежит вовсе — ни падежному, ни какому ещё: её либо
     * знают, либо не спрашивали, и подставить на её место нечего. Поэтому пары `byHand`
     * у неё нет: подставлять было бы некому.
     */
    val surname: String = "",
    val gender: Gender? = null,
    val shortNameByHand: Boolean = false,
    val accusativeByHand: Boolean = false,
) {
    /** Род спрашивается при заведении: угадать его по имени нельзя, а ошибка звучит вслух за столом. */
    val readyToAdd: Boolean get() = name.isNotBlank() && gender != null

    /**
     * У игрока из старой базы рода нет, и требовать его при первой же правке — то же самое,
     * что попросить ведущего выдумать. Карточка сохраняется и с пустым родом.
     */
    val readyToEdit: Boolean get() = name.isNotBlank()

    fun withName(value: String): PlayerDraft = copy(
        name = value,
        shortName = if (shortNameByHand) shortName else value.trim(),
        accusative = if (accusativeByHand) accusative else accusativeOf(value),
    )

    fun withShortName(value: String): PlayerDraft = copy(shortName = value, shortNameByHand = true)

    fun withAccusative(value: String): PlayerDraft = copy(accusative = value, accusativeByHand = true)

    /**
     * Фамилия меняется одна. Ни короткого имени, ни второй формы она не трогает — и это
     * не забывчивость: за столом фамилию не произносят, а падежное правило однажды уже
     * испортило семь записей из девяти на имени.
     */
    fun withSurname(value: String): PlayerDraft = copy(surname = value)

    fun withGender(value: Gender?): PlayerDraft = copy(gender = value)

    companion object {
        fun of(player: ClubPlayer): PlayerDraft = PlayerDraft(
            name = player.name,
            shortName = player.shortName,
            accusative = player.accusative,
            surname = player.surname,
            gender = player.gender,
            shortNameByHand = true,
            accusativeByHand = true,
        )
    }
}
