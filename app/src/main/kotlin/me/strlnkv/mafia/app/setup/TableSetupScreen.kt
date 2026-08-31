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
import me.strlnkv.mafia.app.common.BottomRow
import me.strlnkv.mafia.app.common.FactionGlyph
import me.strlnkv.mafia.app.common.MafiaButton
import me.strlnkv.mafia.app.common.MafiaButtonSize
import me.strlnkv.mafia.app.common.MafiaOutlinedButton
import me.strlnkv.mafia.app.common.ReasonLine
import me.strlnkv.mafia.app.common.factionLabel
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.data.MAX_FOUL_LIMIT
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
    onBack: () -> Unit,
    state: TableSetupUiState,
    catalog: RoleCatalog,
    onCountChange: (RoleId, Int) -> Unit,
    onResetToSuggestion: () -> Unit,
    onDealModeChange: (DealMode) -> Unit,
    onFirstNightIsIntroChange: (Boolean) -> Unit,
    onFirstDayNoVoteChange: (Boolean) -> Unit,
    onRaiseAllOnTieChange: (Boolean) -> Unit,
    onSkipVoteOnMajorityChange: (Boolean) -> Unit,
    onFactionMayShootItsOwnChange: (Boolean) -> Unit,
    onFoulLimitChange: (Int) -> Unit,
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

            // **Число игроков здесь читается, а не задаётся, и степпера у него нет.**
            // Его назвала рассадка — тем, что ведущий рассадил столько людей, сколько
            // пришло (`SeatingViewModel`). Контрол стоит там, где кончается его власть,
            // и власть над числом мест кончилась на предыдущем экране; здесь оно —
            // условие задачи, ровно как в макете 03.
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = "Игроков", style = MafiaType.question, color = LocalMafiaColors.current.text, modifier = Modifier.weight(1f))
                Text(
                    text = state.playerCount.toString(),
                    style = MafiaType.count,
                    color = LocalMafiaColors.current.text,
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
                    FactionHeadline(
                        faction = faction,
                        count = factionCount(roles, state.roster),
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

            // **Число, а не переключатель.** Регламент говорит четыре, клубы играют и по три;
            // ноль — «фолы не считаем», и это тоже правило клуба, а не выключенная функция.
            // Счётчик тот же, что у ролей выше: ведущий уже знает, как он работает.
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "Фолов до удаления", style = MafiaType.body, color = LocalMafiaColors.current.text)
                    Text(
                        text = foulLimitHint(state.foulLimit),
                        style = MafiaType.micro,
                        color = LocalMafiaColors.current.textDim,
                    )
                }
                Stepper(value = state.foulLimit, onChange = onFoulLimitChange, min = 0, max = MAX_FOUL_LIMIT)
            }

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

            // Подпись называет, куда ведёт: за составом стола стоит раздача ролей.
            // «Дальше» верно на любом экране и потому не говорит ничего.
            //
            // Возврат — на рассадку, знаком слева в том же ряду (`BottomRow`): состав
            // и рассадку ведущий правит по очереди, и ходить между ними системным жестом
            // значит не знать, что это можно.
            BottomRow(
                onBack = onBack,
                modifier = Modifier.padding(top = 24.dp),
            ) {
                MafiaButton(
                    text = "Раздать роли",
                    onClick = onNext,
                    enabled = state.canStart,
                    modifier = Modifier.weight(1f),
                )
            }
        }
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

/**
 * Заголовок фракции — **знак, слово и счёт**: «Чёрные · 3» (макет 03).
 *
 * Знак стоял на каждой строке роли и там ничего не называл: у шестнадцати строк подряд
 * он повторяется вдоль экрана и превращается в колонку одинаковых фигур, а группировка
 * уже сказала то же самое. В заголовке он называет группу **один раз** — то самое правило,
 * по которому знак живёт там, где повторяется, а слово там, где действие называют.
 *
 * Счёт здесь не украшение и не сумма ради суммы. Стол собирают **по фракциям**: вопрос
 * ведущего — «сколько чёрных на десятерых», а не «сколько донов». Считать это глазами
 * по столбцу счётчиков он был вынужден на каждой правке.
 *
 * **Цвет знака остаётся нейтральным**, хотя макет красит его фракцией. Причина в соседе:
 * `factionNeutral` — бледный янтарь, и стоит он на одном экране с блоком предупреждений,
 * который янтарём и владеет (§2). Фракцию здесь несут фигура и группировка.
 */
@Composable
private fun FactionHeadline(faction: Faction, count: Int, modifier: Modifier = Modifier) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        FactionGlyph(
            faction = faction,
            modifier = Modifier.padding(end = HEADLINE_GAP),
            color = LocalMafiaColors.current.textDim,
        )
        Text(
            text = "${factionLabel(faction)} · $count",
            style = MafiaType.label,
            color = LocalMafiaColors.current.textDim,
        )
    }
}

/** Сколько мест за столом занимает фракция: её роли, сложенные по составу. */
internal fun factionCount(roles: List<Role>, roster: Map<RoleId, Int>): Int =
    roles.sumOf { roster[it.id] ?: 0 }

/** Промежуток между знаком фракции и её именем — 8 dp по `sechead` макетов. */
private val HEADLINE_GAP = 8.dp

/**
 * Что значит выбранный порог — словами под счётчиком.
 *
 * Ноль без подписи читался бы как «сломано» или «не задано». Он не «выключено», а решение
 * клуба: фолы не копят, но за подглядывание и оскорбления место всё равно уходит немедленно.
 */
internal fun foulLimitHint(limit: Int): String = when (limit) {
    0 -> "фолы не считают, но за грубое удаляют сразу"
    4 -> "как в регламенте"
    else -> "клубное правило; в регламенте четыре"
}

@Composable
private fun RoleCounterRow(role: Role, count: Int, onChange: (Int) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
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
            modifier = Modifier.width(STEP_SIGN),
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
            modifier = Modifier.width(STEP_SIGN),
        )
    }
}

/** Промежуток между счётом и знаками счётчика. */
private val STEP_GAP = 8.dp

/**
 * Ширина знака счётчика — **задана явно, и это не косметика**.
 *
 * `«−»` в ступени XS просит 31.9 dp вместе с полями, а `ButtonDefaults.MinWidth` у Material
 * равен 58: без явной ширины круглый знак выезжал бы в овал почти вдвое шире рисунка, и оба
 * знака вместе с числом отбирали бы у названия роли 60 dp. Рассадка лечит это тем же способом
 * (`SeatingScreen`, ▲▼ шириной 32).
 *
 * Число — высота самой ступени: знак счётчика квадратный, и радиус покоя XS (16) делает
 * из него круг макета. Второй величины здесь нет намеренно — она разошлась бы с высотой молча.
 */
private val STEP_SIGN = MafiaButtonSize.XS.height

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
