package me.strlnkv.mafia.app.stats

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt
import me.strlnkv.mafia.app.archive.eveningTitle
import me.strlnkv.mafia.app.common.plural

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
 *
 * Сказуемое согласуется с числом через тот же [plural], что и всё остальное, а не через
 * «одна или все прочие»: двадцать первая незакрытая партия — одна партия, и «21 не закрыты»
 * сломалось бы ровно тогда, когда архив дорастает до обычного своего размера. У владельца
 * архива незакрытые партии составляют большинство, так что это не край, а рабочее число.
 */
fun statsScope(counted: Int, total: Int, unfinished: Int, unreadable: Int): String = buildList {
    add("в счёт: $counted ${plural(counted, "партия", "партии", "партий")} из $total")
    if (unfinished > 0) add(count(unfinished, "не закрыта", "не закрыты"))
    if (unreadable > 0) add(count(unreadable, "не читается", "не читаются"))
}.joinToString(" · ")

/**
 * «Одна не закрыта», «2 не закрыты», «21 не закрыта». Единица названа словом, а не цифрой:
 * «1 не закрыта» рядом с «в счёт: 3 партии» читается как обрывок таблицы, а не как фраза.
 * Дальше первой единицы число уже несёт смысл само, и цифра честнее слова.
 */
private fun count(n: Int, one: String, many: String): String {
    val verb = plural(n, one, many, many)
    return if (n == 1) "одна $verb" else "$n $verb"
}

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
