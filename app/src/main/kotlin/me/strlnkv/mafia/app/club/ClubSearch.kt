package me.strlnkv.mafia.app.club

import me.strlnkv.mafia.data.ClubPlayer

/**
 * Поиск по клубу.
 *
 * **Порог, а не постоянное поле.** На четырнадцати именах прокрутки хватает, и строка
 * поиска отняла бы у списка 56 dp ради случая, которого нет. На шестидесяти это
 * единственный способ найти человека: клуб растёт годами, а список плоский.
 *
 * Двадцать — примерно экран с половиной на 360 dp при поле 64 dp. Ниже порога поле
 * **не рисуется вовсе**, а не гаснет: спрятанный контрол молчит, выключенный обещал бы.
 */
const val CLUB_SEARCH_FROM = 20

/** Показывать ли поле поиска при таком числе людей в клубе. */
fun clubSearchShown(clubSize: Int): Boolean = clubSize >= CLUB_SEARCH_FROM

/**
 * Отбор по запросу.
 *
 * Ищется по всем именам сразу — по имени, короткому имени и фамилии: ведущий
 * помнит человека то так, то этак, и заставлять его вспоминать, какое из имён он завёл,
 * значило бы сделать поиск второй задачей вместо первой.
 *
 * Регистр не важен, пробелы по краям снимаются. Пустой запрос — весь список: поиск,
 * который при пустой строке показывает пустоту, ведущий примет за поломку клуба.
 */
fun clubSearch(players: List<ClubPlayer>, query: String): List<ClubPlayer> {
    val needle = query.trim().lowercase()
    if (needle.isEmpty()) return players
    return players.filter { player ->
        listOf(player.name, player.shortName, player.surname)
            .any { it.lowercase().contains(needle) }
    }
}
