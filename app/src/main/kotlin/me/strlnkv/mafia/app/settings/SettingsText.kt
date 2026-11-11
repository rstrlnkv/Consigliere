package me.strlnkv.mafia.app.settings

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import me.strlnkv.mafia.app.theme.Golos

/**
 * Число процентов и знак при нём.
 *
 * Русская типографика ставит перед знаком процента **неразрывный** пробел, и убрать его
 * нельзя. Но в моноширинной гарнитуре неразрывный пробел занимает целую ячейку — ровно
 * столько же, сколько цифра: у IBM Plex Mono на 22 sp это 13.2 dp и там, и там. На экране
 * между «40» и «%» получался провал шириной с цифру.
 *
 * Решено это не подгонкой ширины, а выбором гарнитуры ([[light-colour-and-type#One typeface for language and one for figures]]): **Plex Mono заведён под цифры, которые стоят
 * в колонках**. Табличная ширина нужна цифрам — иначе число дёргается, пока ведущий тянет
 * ползунок, — и больше никому. Пробел и знак процента цифрами не являются и уезжают в Golos,
 * где пробел занимает 5.5 dp вместо 13.2.
 *
 * Одной строкой, а не двумя `Text` в ряду: неразрывный пробел разделяет знаки внутри строки,
 * а два соседних узла разнести нечему — между ними встал бы отступ, то есть та же дыра,
 * только заданная руками.
 */
fun percentFigure(percent: Int): AnnotatedString = buildAnnotatedString {
    append(percent.toString())
    withStyle(SpanStyle(fontFamily = Golos)) { append(PERCENT_SIGN) }
}

/** Неразрывный пробел и знак: вместе, потому что порознь их разнесёт перенос строки. */
internal const val PERCENT_SIGN = "\u00A0%"
