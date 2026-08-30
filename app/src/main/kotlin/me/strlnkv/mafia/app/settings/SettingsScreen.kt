package me.strlnkv.mafia.app.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.data.HostSettings
import me.strlnkv.mafia.engine.DealMode

/**
 * Экран настроек: кнопка на главном была обещана с самого начала, экрана за ней не было,
 * и `keepScreenOn` применялся, но поменять его было нельзя.
 *
 * **У каждой строки есть подпись, и подпись — это причина**, а не пересказ заголовка.
 * Настройка, про которую ведущий не понимает, зачем она, — это настройка, которую он
 * не тронет; «Не масштабировать игровые экраны» без слов про закреплённые слоты не сообщает
 * ничего вовсе. Процента в подписи нет намеренно: порога больше нет — вместимость слота
 * меряется, и на разных версиях Android один и тот же процент означает разное (§7).
 *
 * Пока настройки не прочитаны с диска, строк нет. Нарисовать их значениями по умолчанию
 * и переставить через кадр — значит показать ведущему чужие ответы на его вопросы.
 *
 * Краска, шрифты и формы Material 3 сюда ещё не натянуты — это отдельный проход.
 */
@Composable
fun SettingsScreen(
    settings: HostSettings?,
    onKeepScreenOnChange: (Boolean) -> Unit,
    onIgnoreSystemFontScaleChange: (Boolean) -> Unit,
    onDealModeChange: (DealMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
    ) {
        Text(text = "Настройки", style = MafiaType.cue, color = LocalMafiaColors.current.text)

        if (settings == null) return@Column

        GroupTitle("Экран в партии")

        SwitchRow(
            title = "Не гасить экран",
            reason = "Партия идёт полчаса, и ведущий не трогает телефон между ходами",
            checked = settings.keepScreenOn,
            onChange = onKeepScreenOnChange,
        )

        // Заголовок называет действие переключателя, а не то, чем он управляет. «Крупный
        // шрифт системы» включённым **отключал** масштабирование — ведущий щёлкал его
        // ровно наоборот, и узнавал об этом за столом.
        SwitchRow(
            title = "Не масштабировать игровые экраны",
            reason = "Слоты игровых экранов закреплены, и крупный системный шрифт в них " +
                "не влезает — приложение тогда отказывается вести шаг, а не режет строку. " +
                "Включите, чтобы игровые экраны не масштабировались вовсе.",
            checked = settings.ignoreSystemFontScaleInGame,
            onChange = onIgnoreSystemFontScaleChange,
        )

        GroupTitle("Умолчания стола")

        SwitchRow(
            title = "Раздаёт приложение",
            reason = "С чем открывается новая партия. Собранный стол дальше запоминается сам.",
            checked = settings.dealMode == DealMode.APP_DEALS,
            onChange = { on -> onDealModeChange(if (on) DealMode.APP_DEALS else DealMode.MANUAL) },
        )
    }
}

@Composable
private fun GroupTitle(text: String) {
    Text(
        text = text,
        style = MafiaType.label,
        color = LocalMafiaColors.current.textDim,
        modifier = Modifier.padding(top = 24.dp, bottom = 4.dp),
    )
}

/** Тап-цель не меньше 56 dp — экран держат в руках, как и главный. */
@Composable
private fun SwitchRow(title: String, reason: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
            Text(text = title, style = MafiaType.body, color = LocalMafiaColors.current.text)
            Text(text = reason, style = MafiaType.micro, color = LocalMafiaColors.current.textDim)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
    HorizontalDivider(color = LocalMafiaColors.current.hairline)
}
