package me.strlnkv.mafia.app.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaType

/**
 * Предел системного масштаба шрифта, выше которого мастер ночи не помещается (§7).
 *
 * Закреплённые слоты игровых экранов заданы в dp, а текст в них — в sp, и sp масштабируется
 * настройкой системы. Реплика 34 sp в двух строках требует 76 dp при масштабе 1.0
 * и **98 dp при 1.3**.
 */
const val MAX_GAME_FONT_SCALE = 1.3f

/**
 * Что сказать ведущему про масштаб — или `null`, когда говорить нечего.
 *
 * Приложение **объявляет предел вслух**. Растить слоты нельзя — тогда сетка ездит между
 * шагами, а весь §7 написан про то, что она не должна; отказать реплике в масштабировании
 * без спроса — враждебно ровно к тем, кому крупный шрифт нужен. Остаётся сказать.
 *
 * При включённом переключателе молчание — не умолчание, а правда: игровые экраны масштаб
 * не берут вовсе, резать нечего, и постоянная строка про настройку была бы шумом на каждом
 * шаге ночи.
 */
fun gameFontScaleRefusal(systemFontScale: Float, ignoringInGame: Boolean): String? = when {
    ignoringInGame -> null
    systemFontScale <= MAX_GAME_FONT_SCALE -> null
    else ->
        "Системный шрифт крупнее 130 %: реплика в две строки перестаёт помещаться в свой слот. " +
            "Резать её молча приложение не станет."
}

/**
 * Оболочка игрового экрана: мастера ночи, раздачи и голосования.
 *
 * Включённая настройка разрешает **только этим трём** экранам игнорировать системный масштаб;
 * всё остальное приложение масштабируется как обычно — настройки, клуб, архив и статистика
 * читают текст, а не ведут партию, и слотов у них нет.
 *
 * Подменяется `LocalDensity`, а не кегли: кеглей на игровых экранах два десятка, и вычесть
 * масштаб из каждого значит завести двадцать мест, где это можно забыть.
 */
@Composable
fun GameScreenScale(ignoreSystemFontScale: Boolean, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    if (!ignoreSystemFontScale || density.fontScale == 1f) {
        content()
        return
    }
    CompositionLocalProvider(
        LocalDensity provides Density(density = density.density, fontScale = 1f),
        content = content,
    )
}

/**
 * Причина обычным текстом с левой линейкой — так в этом приложении выглядит всё, что не
 * получилось (§4). Ни красного, ни значка: **мёртвый путь вперёд громче красной строки.**
 */
@Composable
fun ReasonNote(text: String, modifier: Modifier = Modifier) {
    val colors = LocalMafiaColors.current
    // `IntrinsicSize.Min` — иначе `fillMaxHeight` у линейки берёт всю высоту родителя,
    // и строка причины выталкивает с экрана то, что стоит под ней.
    Row(modifier = modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Spacer(
            Modifier
                .width(1.dp)
                .fillMaxHeight()
                .drawBehind { drawRect(colors.hairline) },
        )
        Text(
            text = text,
            style = MafiaType.note,
            color = colors.textDim,
            modifier = Modifier.padding(start = 12.dp),
        )
    }
}

/**
 * Экран вместо экрана: игровой шаг, который не помещается при этом системном масштабе.
 *
 * Отказ, а не срезанная строка, — и отказ с выходом: одна кнопка, снимающая масштабирование
 * с игровых экранов. Тупик, из которого ведущий уходит в системные настройки посреди партии,
 * был бы хуже обрезки.
 */
@Composable
fun GameFontScaleRefusal(
    title: String,
    reason: String,
    onIgnoreScale: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(text = title, style = MafiaType.cue, color = LocalMafiaColors.current.text)
        Spacer(Modifier.height(16.dp))
        ReasonNote(reason)
        Spacer(Modifier.height(24.dp))
        // Подпись — слово в слово та же, что у переключателя в настройках: ведущий должен
        // узнать её, когда дойдёт до настроек, а не гадать, ту ли он выключил.
        MafiaOutlinedButton(
            text = "Не масштабировать игровые экраны",
            onClick = onIgnoreScale,
            modifier = Modifier.fillMaxWidth(),
            maxLines = 2,
        )
    }
}
