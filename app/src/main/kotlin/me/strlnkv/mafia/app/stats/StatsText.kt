package me.strlnkv.mafia.app.stats

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt
import me.strlnkv.mafia.app.archive.eveningTitle
import me.strlnkv.mafia.app.archive.plural

/**
 * Русские слова к тому, что [StatsTally] знает числами. Тот же приём, что в `ArchiveText`
 * и `NightText`: считающий код про язык не знает и знать не должен.
 *
 * Склонение числительных и календарные подписи берутся из `ArchiveText` целиком, а не
 * переписываются здесь: правило одно на приложение, и вторая его копия разошлась бы
 * с первой молча.
 */

/**
 * Счётчик наверху: сколько партий пошло в счёт и куда делись остальные.
 *
 * Причины названы поимённо, а не свёрнуты в одно число. Тихо не считать незакрытые и
 * нечитаемые значит показать «в счёт: 4 из 14» без единого слова о том, что стало с
 * десятью, — и ведущий будет думать, что приложение потеряло его партии.
 */
fun statsScope(counted: Int, total: Int, unfinished: Int, unreadable: Int): String = buildList {
    add("в счёт: $counted ${plural(counted, "партия", "партии", "партий")} из $total")
    if (unfinished > 0) add(if (unfinished == 1) "одна не закрыта" else "$unfinished не закрыты")
    if (unreadable > 0) add(if (unreadable == 1) "одна не читается" else "$unreadable не читаются")
}.joinToString(" · ")

/**
 * Винрейт в процентах — или прочерк, если за эту сторону человек не играл.
 *
 * Прочерк, а не «0 %»: ноль — это результат, а здесь результата нет вовсе, и подставить
 * его на место отсутствующего значит обвинить человека в партиях, которых он не играл.
 */
fun percentText(rate: Double?): String =
    if (rate == null) "—" else "${(rate * 100).roundToInt()} %"

/**
 * Когда игрока звали в последний раз. Календарной подписью — той же, что в архиве:
 * «сегодня», «вчера», «2 августа».
 *
 * `null` сюда не приходит из секции «давно не звали» — туда игрок без партий не попадает.
 * Но таблица ниже показывает весь клуб, и там это обычная строка.
 */
fun lastCalledText(at: Long?, zone: ZoneId, today: LocalDate): String {
    val millis = at ?: return "ни разу"
    val date = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
    return eveningTitle(date, today).lowercase()
}

/**
 * Частота ролей одной строкой: «Мафия 3 · Мирный 2 · Шериф 1».
 *
 * Список подрезан: строка под именем отвечает на вопрос «кем его обычно ставят», а не
 * перечисляет всё, что человеку когда-либо выпадало.
 */
fun rolesText(roles: List<RoleTally>, limit: Int = ROLES_SHOWN): String = roles
    .take(limit)
    .joinToString(" · ") { "${it.name} ${it.games}" }

/** Сколько ролей помещается во вторую строку игрока, не превращая её в список. */
private const val ROLES_SHOWN = 3
