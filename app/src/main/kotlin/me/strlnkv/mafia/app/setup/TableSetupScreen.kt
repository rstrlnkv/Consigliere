package me.strlnkv.mafia.app.setup

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.common.FactionGlyph
import me.strlnkv.mafia.app.common.MafiaButton
import me.strlnkv.mafia.app.common.MafiaButtonSize
import me.strlnkv.mafia.app.common.MafiaOutlinedButton
import me.strlnkv.mafia.app.common.factionLabel
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.engine.DealMode
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.Role
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.RoleId
import me.strlnkv.mafia.engine.RosterError
import me.strlnkv.mafia.engine.RosterWarning

/**
 * Единственный экран, где живут оба словаря палитры (§2): счётчики ролей сгруппированы
 * под тремя фракционными заголовками, а фракцию несут значок и группировка — не цвет.
 * Цвет здесь остаётся за предупреждениями (`warn`) и не тратится на роли, чтобы не
 * спорить с ним же в блоке ошибок.
 *
 * Ошибки блокируют «дальше», предупреждения — нет: мёртвая кнопка говорит громче
 * любого цвета текста, и текста для ошибок цвет поэтому не получает вовсе.
 */
@Composable
fun TableSetupScreen(
    state: TableSetupUiState,
    catalog: RoleCatalog,
    onPlayerCountChange: (Int) -> Unit,
    onCountChange: (RoleId, Int) -> Unit,
    onResetToSuggestion: () -> Unit,
    onDealModeChange: (DealMode) -> Unit,
    onFirstNightIsIntroChange: (Boolean) -> Unit,
    onFirstDayNoVoteChange: (Boolean) -> Unit,
    onRaiseAllOnTieChange: (Boolean) -> Unit,
    onSkipVoteOnMajorityChange: (Boolean) -> Unit,
    onFactionMayShootItsOwnChange: (Boolean) -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val byFaction = catalog.all.groupBy { it.faction }

    // **Предела стола по высоте экрана больше нет** (§7а). Он тут стоял, потому что мастер
    // ночи отказывался вести стол, который не помещается, — и объявить об этом надо было
    // до того, как за стол сели. Отказа больше нет: уступки кончаются полом касания
    // и боковой прокруткой, и стол на шестнадцать показывается на любом устройстве,
    // где приложение запускается. Ведущий не может убрать человека из-за стола, потому
    // что телефон низкий, — и счётчик больше не делает вид, что может.
    LazyColumn(modifier = modifier.fillMaxWidth().padding(24.dp)) {
        item {
            Text(text = "Состав стола", style = MafiaType.cue, color = LocalMafiaColors.current.text)

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = "Игроков", style = MafiaType.question, color = LocalMafiaColors.current.text, modifier = Modifier.weight(1f))
                Stepper(
                    value = state.playerCount,
                    onChange = onPlayerCountChange,
                    min = TableSetupViewModel.MIN_PLAYER_COUNT,
                    max = TableSetupViewModel.MAX_PLAYER_COUNT,
                )
            }

            // Возврат к предложенному составу — действие в строке, а не главное на экране:
            // главное здесь одно, и это «Дальше» (§4).
            MafiaOutlinedButton(
                text = "По умолчанию",
                onClick = onResetToSuggestion,
                size = MafiaButtonSize.XS,
                modifier = Modifier.padding(top = 8.dp),
            )
        }

        listOf(Faction.RED, Faction.BLACK, Faction.NEUTRAL).forEach { faction ->
            val roles = byFaction[faction].orEmpty()
            if (roles.isNotEmpty()) {
                item {
                    Text(
                        text = factionLabel(faction),
                        style = MafiaType.label,
                        color = LocalMafiaColors.current.textDim,
                        modifier = Modifier.padding(top = 20.dp, bottom = 4.dp),
                    )
                }
                items(roles, key = { it.id.value }) { role ->
                    RoleCounterRow(
                        role = role,
                        count = state.roster[role.id] ?: 0,
                        onChange = { count -> onCountChange(role.id, count) },
                    )
                }
            }
        }

        item {
            HorizontalDivider(color = LocalMafiaColors.current.hairline, modifier = Modifier.padding(vertical = 16.dp))

            ToggleRow(
                title = "Раздаёт приложение",
                checked = state.dealMode == DealMode.APP_DEALS,
                onChange = { checked -> onDealModeChange(if (checked) DealMode.APP_DEALS else DealMode.MANUAL) },
            )
            ToggleRow(
                title = "Первая ночь — знакомство",
                checked = state.firstNightIsIntro,
                onChange = onFirstNightIsIntroChange,
            )
            ToggleRow(
                title = "Первый день без голосования",
                checked = state.firstDayNoVote,
                onChange = onFirstDayNoVoteChange,
            )
            ToggleRow(
                title = "Поднимать город при новом равенстве",
                checked = state.raiseAllOnTie,
                onChange = onRaiseAllOnTieChange,
            )
            ToggleRow(
                title = "Город может отказаться голосовать",
                checked = state.skipVoteOnMajority,
                onChange = onSkipVoteOnMajorityChange,
            )
            ToggleRow(
                title = "Команда может стрелять в своих",
                checked = state.factionMayShootItsOwn,
                onChange = onFactionMayShootItsOwnChange,
            )

            if (state.errors.isNotEmpty()) {
                Column(modifier = Modifier.padding(top = 20.dp)) {
                    state.errors.forEach { error ->
                        ReasonLine(text = describeError(error, state))
                    }
                }
            }

            if (state.warnings.isNotEmpty()) {
                Column(modifier = Modifier.padding(top = 12.dp)) {
                    state.warnings.forEach { warning ->
                        Text(
                            text = describeWarning(warning),
                            style = MafiaType.body,
                            color = LocalMafiaColors.current.warn,
                            modifier = Modifier.padding(vertical = 2.dp),
                        )
                    }
                }
            }

            MafiaButton(
                text = "Дальше",
                onClick = onNext,
                enabled = state.canStart,
                modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
            )
        }
    }
}

/** Мёртвый путь вперёд говорит громче цвета — причина ошибки идёт обычным текстом с левой линейкой. */
@Composable
private fun ReasonLine(text: String) {
    Row(modifier = Modifier.padding(vertical = 4.dp)) {
        Box(modifier = Modifier.width(3.dp).height(20.dp).background(LocalMafiaColors.current.border))
        Spacer(Modifier.width(8.dp))
        Text(text = text, style = MafiaType.body, color = LocalMafiaColors.current.text)
    }
}

@Composable
private fun ToggleRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = title, style = MafiaType.body, color = LocalMafiaColors.current.text, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun RoleCounterRow(role: Role, count: Int, onChange: (Int) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Цвет нейтральный: на этом экране фракции держатся глифом и группировкой, не оттенком.
        FactionGlyph(role.faction, modifier = Modifier.padding(end = 10.dp), color = LocalMafiaColors.current.textDim)
        Text(text = role.name, style = MafiaType.body, color = LocalMafiaColors.current.text, modifier = Modifier.weight(1f))
        Stepper(value = count, onChange = onChange, min = 0, max = 20)
    }
}

@Composable
private fun Stepper(value: Int, onChange: (Int) -> Unit, min: Int, max: Int) {
    // Промежуток не украшение: у контурных кнопок счёт стоял вплотную к их линиям
    // и двузначное число упиралось в «+» (§4 разносит соседние ± и по этой причине тоже).
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(STEP_GAP),
    ) {
        MafiaOutlinedButton(
            text = "−",
            onClick = { if (value > min) onChange(value - 1) },
            enabled = value > min,
            size = MafiaButtonSize.XS,
        )
        Text(
            text = value.toString(),
            style = MafiaType.count,
            color = LocalMafiaColors.current.text,
            modifier = Modifier.widthIn(min = 28.dp),
        )
        MafiaOutlinedButton(
            text = "+",
            onClick = { if (value < max) onChange(value + 1) },
            enabled = value < max,
            size = MafiaButtonSize.XS,
        )
    }
}

/** Промежуток между счётом и знаками счётчика. */
private val STEP_GAP = 8.dp

/** Тексты пишутся здесь, а не в движке: у `RosterError` намеренно нет строк — локализация не его забота. */
private fun describeError(error: RosterError, state: TableSetupUiState): String = when (error) {
    RosterError.CountMismatch -> "Ролей ${state.roster.values.sum()}, а игроков ${state.playerCount}"
    RosterError.NoBlack -> "В составе нет ни одной чёрной роли"
    RosterError.NoRed -> "В составе нет ни одной красной роли"
    RosterError.UnknownRole -> "В составе есть роль не из каталога"
    RosterError.UnusableRole -> "В составе есть роль, которую нельзя разыграть"
}

private fun describeWarning(warning: RosterWarning): String = when (warning) {
    RosterWarning.BlackTooStrong -> "Чёрных многовато для такого числа игроков"
    RosterWarning.BlackTooWeak -> "Чёрных маловато для такого числа игроков"
    RosterWarning.TooManyNeutrals -> "Нейтралов много для стола такого размера"
}
