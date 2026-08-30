package me.strlnkv.mafia.app.setup

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.common.FactionGlyph
import me.strlnkv.mafia.app.night.NightRhythm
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
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val byFaction = catalog.all.groupBy { it.faction }

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
    // Предел стола объявляется **здесь**, а не в момент раздачи: узнать, что стол не поведут,
    // надо до того, как за него сели. И он **вычисляется** — тем же ритмом, которым потом
    // будет строиться мастер ночи, а не сравнивается с числом: «ниже 560 dp не больше
    // десяти» было неверно в обе стороны (при 560 помещаются шестнадцать, а на 320 × 480
    // не помещается и шесть).
    //
    // Экран и высота меряются, а не берутся из модели устройства: режим навигации меняет
    // высоту на 24 dp (§7б), и это больше первого шага уплотнения.
    val fitting = NightRhythm.maxSeats(
        available = maxHeight,
        screenWidth = maxWidth,
        ceiling = TableSetupViewModel.MAX_PLAYER_COUNT,
    )
    // Ниже минимального стола счётчик не опускается: сколько бы ни насчитала раскладка,
    // партия на трёх человек — это не партия. Мастер ночи на таком экране честно скажет,
    // что стол не помещается, и прокрутит сетку.
    val maxSeats = fitting.coerceAtLeast(TableSetupViewModel.MIN_PLAYER_COUNT)

    LazyColumn(modifier = Modifier.fillMaxWidth().padding(24.dp)) {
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
                    max = maxSeats,
                )
            }

            if (maxSeats < TableSetupViewModel.MAX_PLAYER_COUNT) {
                ReasonLine(text = tooShortForBigTable(maxSeats))
            }

            TextButton(onClick = onResetToSuggestion, modifier = Modifier.padding(top = 4.dp)) {
                Text("Состав по умолчанию")
            }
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

            Button(
                onClick = onNext,
                // Запомненный стол мог быть собран на другом телефоне: строка выше объясняет,
                // а мёртвая кнопка не даёт сесть за стол, который приложение не поведёт (§4).
                enabled = state.canStart && state.playerCount <= maxSeats,
                modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
            ) { Text("Дальше") }
        }
    }
    }
}

/**
 * Причина, по которой стол ограничен. Названа числом мест, а не высотой экрана: ведущий
 * управляет числом мест, а не тем, сколько у него пикселей.
 */
internal fun tooShortForBigTable(maxSeats: Int): String =
    "Экран слишком низкий: приложение берётся вести стол не больше $maxSeats — " +
        "на большем сетка мест перестала бы помещаться целиком"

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
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { if (value > min) onChange(value - 1) }, enabled = value > min) { Text("−") }
        Text(
            text = value.toString(),
            style = MafiaType.count,
            color = LocalMafiaColors.current.text,
            modifier = Modifier.widthIn(min = 28.dp),
        )
        TextButton(onClick = { if (value < max) onChange(value + 1) }, enabled = value < max) { Text("+") }
    }
}

private fun factionLabel(faction: Faction): String = when (faction) {
    Faction.RED -> "Красные"
    Faction.BLACK -> "Чёрные"
    Faction.NEUTRAL -> "Нейтралы"
}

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
