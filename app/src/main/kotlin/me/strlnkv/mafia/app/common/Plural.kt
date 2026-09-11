package me.strlnkv.mafia.app.common

/**
 * 1 партия, 2 партии, 5 партий — включая одиннадцать-четырнадцать, которые всегда «партий».
 *
 * **A rule of the language, not of one screen.** Several screens choose a Russian word by
 * count through this one function, so the rule that declines a Russian number lives in
 * exactly one place rather than beside each screen that needs it.
 *
 * Второй экземпляр этих восьми строк разошёлся бы с первым на первом же исправлении
 * и разошёлся бы молча — правило русских числительных не то, что стоит держать
 * в двух местах. Но и одно место обязано быть общим, а не чужим.
 */
internal fun plural(n: Int, one: String, few: String, many: String): String {
    if (n % 100 in 11..14) return many
    return when (n % 10) {
        1 -> one
        2, 3, 4 -> few
        else -> many
    }
}
