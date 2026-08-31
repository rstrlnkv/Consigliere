package me.strlnkv.mafia.engine.play

import me.strlnkv.mafia.engine.BuiltInRoles

/**
 * **Партия, сыгранная и напечатанная, — вторая половина стенда.**
 *
 * Тест отвечает на вопрос, который уже задан: «так ли работает правило». Здесь отвечают
 * на вопрос, который ещё не задан. Запуск: `./gradlew :engine:play`.
 *
 * Сейчас здесь лежат три партии, сыгранные вживую: решения за чёрных, шерифа, доктора,
 * маньяка и стол принимали отдельные игроки, каждый видел только своё, а ведущий сводил
 * ходы движком. Третья партия дописана ведущим нарочно: ровное деление голосов пополам
 * случается редко, а перестрелку и «поднимать всех» проверить надо.
 */
fun main() {
    partiyaOdin()
    partiyaDva()
    partiyaTri()
}

/** Классическая десятка. Чёрные выигрывают паритетом на третий день. */
private fun partiyaOdin() {
    println("################ ПАРТИЯ 1: КЛАССИЧЕСКАЯ ДЕСЯТКА ################")
    val t = Table.classicTen()
    println("СТОЛ: 1 Дон, 2 Мафия, 3 Мафия, 4 Шериф, 5 Доктор, 6–10 мирные")

    // Ночь 1: чёрные стреляют в 6 и проверяют 8; шериф проверяет 7; доктор лечит 7.
    t.night(
        t.shoots(by = 1, at = 6),
        t.checks(by = 1, at = 8),
        t.checks(by = 4, at = 7),
        t.heals(by = 5, at = 7),
    )
    println("=== УТРО 1 ===")
    println(t.transcript())

    // День 1: стол выставил 7, четыре руки из девяти. 7 оказался мирным.
    t.vote(7 to 4)

    // Ночь 2: чёрные стреляют в доктора и проверяют 9; шериф проверяет 1; доктор лечит 9.
    t.night(
        t.shoots(by = 1, at = 5),
        t.checks(by = 1, at = 9),
        t.checks(by = 4, at = 1),
        t.heals(by = 5, at = 9),
    )
    println("=== УТРО 2: шериф нашёл дона ===")
    println(t.transcript())

    // День 2: шериф раскрылся, стол вешает дона шестью руками из семи.
    t.vote(1 to 6)

    // Ночь 3: дона нет, проверки у чёрных больше нет. Стреляют в раскрытого шерифа.
    t.night(t.shoots(by = 2, at = 4), t.checks(by = 4, at = 8))

    // День 3: город вешает мирного и приходит к паритету.
    t.vote(8 to 4)
    println("=== ИТОГ ПАРТИИ 1 ===")
    println(t.transcript())
    println("исход: ${t.ending()}")
}

/** Мафия и маньяк убивают друг друга в первую же ночь. Красные выигрывают на первом дне. */
private fun partiyaDva() {
    println()
    println("################ ПАРТИЯ 2: МАНЬЯК ################")
    val t = Table.of(
        1 to BuiltInRoles.MAFIA,
        2 to BuiltInRoles.MAFIA,
        3 to BuiltInRoles.SHERIFF,
        4 to BuiltInRoles.MANIAC,
        5 to BuiltInRoles.CIVILIAN,
        6 to BuiltInRoles.CIVILIAN,
        7 to BuiltInRoles.CIVILIAN,
    )
    println("СТОЛ: 1–2 мафия, 3 шериф, 4 маньяк, 5–7 мирные")

    // Ночь 1: мафия стреляет в маньяка, маньяк — в мафию, шериф проверяет 1.
    t.night(t.shoots(by = 1, at = 4), t.shoots(by = 4, at = 2), t.checks(by = 3, at = 1))
    println("=== УТРО 1: два трупа за ночь ===")
    println(t.transcript())

    // День 1: шериф раскрылся, стол вешает единственного оставшегося чёрного.
    t.vote(1 to 3)
    println("=== ИТОГ ПАРТИИ 2 ===")
    println(t.transcript())
    println("исход: ${t.ending()}")
}

/**
 * Перестрелка и «поднимать всех» — путь голосования, которого не задели первые две партии.
 */
private fun partiyaTri() {
    println()
    println("################ ПАРТИЯ 3: ПЕРЕСТРЕЛКА ################")
    val t = Table.of(
        1 to BuiltInRoles.MAFIA,
        2 to BuiltInRoles.MAFIA,
        3 to BuiltInRoles.SHERIFF,
        4 to BuiltInRoles.CIVILIAN,
        5 to BuiltInRoles.CIVILIAN,
        6 to BuiltInRoles.CIVILIAN,
    )
    t.night(t.shoots(by = 1, at = 6), t.checks(by = 3, at = 1))
    println("=== УТРО 1: убит 6, живы пятеро ===")

    // Голоса делятся поровну между 1 и 4 — по два.
    val first = listOf(1 to 2, 4 to 2)
    println("первый круг: ${t.dayStep(first)}")

    // Перестрелка: те же двое, и город снова делится поровну.
    val second = listOf(1 to 2, 4 to 2)
    println("после перестрелки: ${t.dayStep(first, second)}")

    // Город поднял руки: уходят оба.
    println("город поднял всех: ${t.commitDay(first, second, raiseAll = true)}")
    println(t.transcript())
    println("исход: ${t.ending()}")
}
