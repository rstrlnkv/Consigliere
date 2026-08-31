package me.strlnkv.mafia.app.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaType

/**
 * Подпись секции списка: кегль подписи, приглушённый цвет, воздух сверху.
 *
 * Одна на приложение, и это не экономия строк. Подпись секции — обещание одинакового
 * ритма: клуб, статистика и список ролей читаются подряд, и разъехавшийся отступ между
 * ними виден не как «другой экран», а как «сломанный экран». Пока копий было три, две
 * из них уже разошлись — одна брала верх параметром, третья зашивала шестнадцать внутрь,
 * и заметить это можно было только сравнив три файла построчно.
 *
 * @param top воздух над подписью. Ноль — там, где выше неё уже стоит своя шапка секции,
 *   и второй отступ развёл бы заголовок с тем, что он называет.
 * @param bottom воздух под подписью. Ноль — там, где названное идёт вплотную: в карточке
 *   партии под «все роли» сразу сетка, и четыре dp читались бы как отрыв подписи от сетки.
 */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, top: Dp = 16.dp, bottom: Dp = 4.dp) {
    Text(
        text = text,
        style = MafiaType.label,
        color = LocalMafiaColors.current.textDim,
        modifier = modifier.padding(top = top, bottom = bottom),
    )
}

/**
 * Причина, по которой путь вперёд закрыт: обычный текст с левой линейкой.
 *
 * **Мёртвая кнопка говорит громче цвета, а линейка — громче красного.** Красная строка
 * в тёмной комнате читается как тревога, а тут не тревога, тут ответ на «почему не идёт
 * дальше»: не хватает ролей, имя занято, стол не сходится. Поэтому цвет обычный,
 * а отличает строку вертикальная линейка слева — тот же приём, что у цитаты.
 *
 * Стояла тремя копиями на трёх экранах — настройке стола, списке ролей и редакторе, —
 * и третья уже разошлась: у неё воздух был только сверху и вчетверо больше. Разница
 * никогда не видна рядом, потому что два таких экрана не показывают одновременно.
 *
 * @param top воздух над строкой. По умолчанию строка стоит в потоке и дышит с обеих сторон;
 *   редактор роли ставит её под последним полем формы, где снизу воздух уже есть.
 */
@Composable
fun ReasonLine(text: String, modifier: Modifier = Modifier, top: Dp = 4.dp, bottom: Dp = 4.dp) {
    Row(modifier = modifier.padding(top = top, bottom = bottom)) {
        Box(modifier = Modifier.width(RULE_WIDTH).height(RULE_HEIGHT).background(LocalMafiaColors.current.border))
        Spacer(Modifier.width(8.dp))
        Text(text = text, style = MafiaType.body, color = LocalMafiaColors.current.text)
    }
}

/** Линейка слева: ровно столько, чтобы её увидели, и ровно настолько, чтобы не приняли за поле. */
private val RULE_WIDTH = 3.dp

/** Высота линейки — в строку текста. Причина в две строки её не растягивает: линейка отмечает начало. */
private val RULE_HEIGHT = 20.dp
