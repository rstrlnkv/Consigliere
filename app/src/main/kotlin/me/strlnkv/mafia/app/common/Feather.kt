package me.strlnkv.mafia.app.common

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.theme.LocalMafiaColors

/**
 * Растушёвка нижнего края: фон гаснет не сразу, и обрыв перестаёт читаться концом списка.
 *
 * **Одна на всё приложение — и теперь это один код, а не одно разрешение.** Растушёвка
 * отвечает на единственный вопрос — «там дальше есть ещё?», — и второй ответ на тот же
 * вопрос в том же месте портит первый: два градиента в фон гасят фон вдвое быстрее, то есть
 * съедают ряд вместо того, чтобы намекнуть. Внутри сетки мест две такие копии однажды уже
 * разошлись в числе — сорок dp против двенадцати, каждая со своим объяснением в KDoc.
 * Пока функция жила там же, где её единственный вызов, второй экран мог только завести
 * себе третью копию (`FeatherTest`).
 *
 * Ставится только там, где содержимое и вправду выше отданного ему места. Ряд, срезанный
 * ровно по границе, ничем не отличается от последнего ряда стола, и оставшиеся места
 * пропадают молча — а это хуже, чем обрезаться.
 *
 * Высота — 12 dp, а **не** 40, как у правого края ленты фаз и у боковой прокрутки ([[the-game-screens-on-any-phone#An edge that hides more is feathered]]):
 * снизу её кладут на рамку, которой и так не хватило высоты, и сорок съели бы видимую
 * строку целиком.
 *
 * Во всю ширину, а не в ширину содержимого: при боковой прокрутке ряд шире экрана, и полоска
 * по ряду вылезла бы за него. За пределами списка градиент идёт по фону в фон и не виден.
 *
 * **Цвет — фон той поверхности, на которой полоска лежит**, и по умолчанию это фон экрана.
 * Гасить всегда в `ground` было бы неверно на поднятом листе: там фон `raised`, и полоска
 * уходила бы в цвет темнее собственного фона — то есть рисовала бы на пустом месте тёмную
 * ленту вместо того, чтобы растворить в фоне последнюю строку. Замер на листе фолов:
 * фон 22, хвост полоски 14.
 */
@Composable
fun BoxScope.BottomFeather(color: Color = LocalMafiaColors.current.ground) {
    Box(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .height(BOTTOM_FEATHER)
            .drawBehind {
                drawRect(Brush.verticalGradient(listOf(Color.Transparent, color)))
            },
    )
}

/** Растушёвка нижнего края. Правый край сетки растушёван шире — см. `SIDE_FEATHER`. */
private val BOTTOM_FEATHER = 12.dp
