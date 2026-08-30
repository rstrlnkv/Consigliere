package me.strlnkv.mafia.app.common

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.theme.motionSpec
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaSpring

/**
 * Ширма — нейтральная заставка поверх экрана партии (§2, §5). Заливка `shield` (`#000000`,
 * единственное место, где чистый чёрный уместен), единственный светлый элемент — рамка 1 dp
 * с отступом 24 dp на 12% непрозрачности, чтобы ведущий отличал живое приложение от
 * погасшего телефона. Возвращается тапом в любом месте.
 *
 * Движение асимметрично (§9): опускается мгновенно (`EnterTransition.None`) — это аварийный
 * контрол, кто-то идёт за спиной, и любая длительность здесь это время, за которое чужой глаз
 * успевает прочесть экран. Поднимается за `fastEffects` — в раскрытии срочности нет. Прежние
 * 90 мс были выбраны на глаз; число заменено пружиной, потому что подобранную вручную
 * длительность некому пересчитать, когда меняется схема движения.
 */
@Composable
fun Shield(visible: Boolean, onTap: () -> Unit, modifier: Modifier = Modifier) {
    AnimatedVisibility(
        visible = visible,
        enter = EnterTransition.None,
        exit = fadeOut(animationSpec = motionSpec(MafiaSpring.FAST_EFFECTS)),
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(LocalMafiaColors.current.shield)
                .clickable(onClick = onTap),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp)
                    .border(width = 1.dp, color = LocalMafiaColors.current.text.copy(alpha = 0.12f)),
            )
        }
    }
}

/**
 * Кнопка в верхнем углу игровых экранов, опускающая ширму — единственная точка выхода,
 * которая не ждёт, пока кто-то дочитает шаг мастера. Текст, не значок: §7 оставляет
 * иконки трём фракционным знакам и не заводит четвёртый.
 */
@Composable
fun ShieldButton(onRaise: () -> Unit, modifier: Modifier = Modifier) {
    MafiaOutlinedButton(text = SHIELD_LABEL, onClick = onRaise, size = MafiaButtonSize.XS, modifier = modifier)
}

/**
 * Подпись кнопки ширмы — одна на рисование и на замер.
 *
 * Экран, считающий свою раскладку, обязан знать, сколько ширины кнопка забирает у строки
 * рядом: на 320 dp при системном масштабе 1.5 «День 1 · голосование» встаёт в два ряда,
 * и строка эта выше цели касания. Списанная копия «Скрыть» разошлась бы с настоящей
 * при первой же правке слова — и разошлась бы молча.
 */
const val SHIELD_LABEL = "Скрыть"
