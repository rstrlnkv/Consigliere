package me.strlnkv.mafia.app.setup

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.R
import me.strlnkv.mafia.app.common.BottomRow
import me.strlnkv.mafia.app.common.FactionGlyph
import me.strlnkv.mafia.app.common.FactionHeadline
import me.strlnkv.mafia.app.common.MafiaButton
import me.strlnkv.mafia.app.common.MafiaButtonSize
import me.strlnkv.mafia.app.common.MafiaOutlinedButton
import me.strlnkv.mafia.app.common.ReasonLine
import me.strlnkv.mafia.app.common.Stepper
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
 * Единственный экран, где живут оба словаря палитры ([[light-colour-and-type#Red means a faction and never an error]]): счётчики ролей сгруппированы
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
    /**
     * Роли, которыми этот клуб не играет. Из состава стола они убраны совсем, а не
     * погашены: гасят то, что нельзя выбрать **сейчас**, а скрытая роль не выбирается
     * никогда, пока её не вернут в библиотеке. Погашенная строка на каждом столе была бы
     * ровно тем шумом, ради снятия которого скрытие и заведено.
     */
    hiddenRoles: Set<RoleId> = emptySet(),
    modifier: Modifier = Modifier,
) {
    // Стоящая в составе роль остаётся видна, даже если её только что спрятали: убрать
    // из-под ведущего строку со счётчиком «2» значило бы молча поменять стол, который
    // он собрал. Спрятанное показывается ровно до тех пор, пока стоит в наборе.
    val byFaction = catalog.all
        .filter { it.id !in hiddenRoles || state.roster.containsKey(it.id) }
        .groupBy { it.faction }

    // **Предела стола по высоте экрана больше нет** ([[the-game-screens-on-any-phone#A short screen is paid for in a fixed order, and refusal is not in it]]). Он тут стоял, потому что мастер
    // ночи отказывался вести стол, который не помещается, — и объявить об этом надо было
    // до того, как за стол сели. Отказа нет: уступки кончаются полом касания
    // и боковой прокруткой, и стол любого допустимого размера показывается на любом устройстве,
    // где приложение запускается. Ведущий не может убрать человека из-за стола, потому
    // что телефон низкий, — и счётчик больше не делает вид, что может.
    LazyColumn(modifier = modifier.fillMaxWidth().padding(24.dp)) {
        item {
            // Borrowed, not declared again: `SeatingScreen.kt`'s "next" button already names
            // this word `R.string.deal_table_setup`, itself borrowed from `deal/DealScreen.kt` —
            // this heading is the screen that button leads to.
            Text(text = stringResource(R.string.deal_table_setup), style = MafiaType.cue, color = LocalMafiaColors.current.text)

            // **Число игроков здесь читается, а не задаётся, и степпера у него нет.**
            // Его назвала рассадка — тем, что ведущий рассадил столько людей, сколько
            // пришло (`SeatViewModel`). Контрол стоит там, где кончается его власть,
            // и власть над числом мест кончилась на предыдущем экране; здесь оно —
            // условие задачи, ровно как в макете 03.
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.setup_players_label),
                    style = MafiaType.question,
                    color = LocalMafiaColors.current.text,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = state.playerCount.toString(),
                    style = MafiaType.count,
                    color = LocalMafiaColors.current.text,
                )
            }

            // Возврат к предложенному составу — действие в строке, а не главное на экране:
            // главное здесь одно, и это «Дальше» ([[buttons-and-shapes#At most one filled button on a screen]]).
            MafiaOutlinedButton(
                text = stringResource(R.string.setup_reset_to_suggestion),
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
                        count = factionCount(roles, state.roster).toString(),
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
                title = stringResource(R.string.setup_toggle_app_deals),
                checked = state.dealMode == DealMode.APP_DEALS,
                onChange = { checked -> onDealModeChange(if (checked) DealMode.APP_DEALS else DealMode.MANUAL) },
            )
            ToggleRow(
                title = stringResource(R.string.setup_toggle_first_night_intro),
                checked = state.firstNightIsIntro,
                onChange = onFirstNightIsIntroChange,
            )
            ToggleRow(
                title = stringResource(R.string.setup_toggle_first_day_no_vote),
                checked = state.firstDayNoVote,
                onChange = onFirstDayNoVoteChange,
            )
            ToggleRow(
                title = stringResource(R.string.setup_toggle_raise_on_tie),
                checked = state.raiseAllOnTie,
                onChange = onRaiseAllOnTieChange,
            )
            ToggleRow(
                title = stringResource(R.string.setup_toggle_skip_vote_on_majority),
                checked = state.skipVoteOnMajority,
                onChange = onSkipVoteOnMajorityChange,
            )
            ToggleRow(
                title = stringResource(R.string.setup_toggle_faction_may_shoot_own),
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
                    Text(text = stringResource(R.string.setup_foul_limit_label), style = MafiaType.body, color = LocalMafiaColors.current.text)
                    Text(
                        text = foulLimitHint(state.foulLimit, foulLimitWords()),
                        style = MafiaType.micro,
                        color = LocalMafiaColors.current.textDim,
                    )
                }
                Stepper(value = state.foulLimit, onChange = onFoulLimitChange, min = 0, max = MAX_FOUL_LIMIT)
            }

            if (state.errors.isNotEmpty()) {
                val errorWords = rosterErrorWords()
                Column(modifier = Modifier.padding(top = 20.dp)) {
                    state.errors.forEach { error ->
                        ReasonLine(text = describeError(error, state, errorWords))
                    }
                }
            }

            if (state.warnings.isNotEmpty()) {
                val warningWords = rosterWarningWords()
                WarningBox(state.warnings.map { describeWarning(it, warningWords) }, Modifier.padding(top = 12.dp))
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
                    text = stringResource(R.string.setup_deal_roles),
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

/** Сколько мест за столом занимает фракция: её роли, сложенные по составу. */
internal fun factionCount(roles: List<Role>, roster: Map<RoleId, Int>): Int =
    roles.sumOf { roster[it.id] ?: 0 }

/**
 * Слова [foulLimitHint] нужны, а `Context` у неё нет — Task 19, Stage 3, тот же приём,
 * что и `ClubWords`: снимаются один раз вызывающим composable ([foulLimitWords]).
 */
data class FoulLimitWords(val zero: String, val standard: String, val custom: String)

@Composable
fun foulLimitWords(): FoulLimitWords = FoulLimitWords(
    zero = stringResource(R.string.setup_foul_limit_zero),
    standard = stringResource(R.string.setup_foul_limit_standard),
    custom = stringResource(R.string.setup_foul_limit_custom),
)

/**
 * Что значит выбранный порог — словами под счётчиком.
 *
 * Ноль без подписи читался бы как «сломано» или «не задано». Он не «выключено», а решение
 * клуба: фолы не копят, но за подглядывание и оскорбления место всё равно уходит немедленно.
 */
internal fun foulLimitHint(limit: Int, words: FoulLimitWords): String = when (limit) {
    0 -> words.zero
    4 -> words.standard
    else -> words.custom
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

/**
 * Слова [describeError] нужны, а `Context` у неё нет — тот же приём, что и `FoulLimitWords`,
 * снимаются один раз вызывающим composable ([rosterErrorWords]).
 */
data class RosterErrorWords(
    val countMismatch: String,
    val noBlack: String,
    val noRed: String,
    val unknownRole: String,
    val unusableRole: String,
    val emptyRole: String,
)

@Composable
private fun rosterErrorWords(): RosterErrorWords = RosterErrorWords(
    countMismatch = stringResource(R.string.setup_error_count_mismatch),
    noBlack = stringResource(R.string.setup_error_no_black),
    noRed = stringResource(R.string.setup_error_no_red),
    unknownRole = stringResource(R.string.setup_error_unknown_role),
    unusableRole = stringResource(R.string.setup_error_unusable_role),
    emptyRole = stringResource(R.string.setup_error_empty_role),
)

/** Тексты пишутся здесь, а не в движке: у `RosterError` намеренно нет строк — локализация не его забота. */
private fun describeError(error: RosterError, state: TableSetupUiState, words: RosterErrorWords): String = when (error) {
    RosterError.CountMismatch -> String.format(words.countMismatch, state.roster.values.sum(), state.playerCount)
    RosterError.NoBlack -> words.noBlack
    RosterError.NoRed -> words.noRed
    RosterError.UnknownRole -> words.unknownRole
    RosterError.UnusableRole -> words.unusableRole
    RosterError.EmptyRole -> words.emptyRole
}

/**
 * Слова [describeWarning] нужны, а `Context` у неё нет — тот же приём ([rosterWarningWords]).
 */
data class RosterWarningWords(
    val blackTooStrong: String,
    val blackTooWeak: String,
    val tooManyNeutrals: String,
)

@Composable
private fun rosterWarningWords(): RosterWarningWords = RosterWarningWords(
    blackTooStrong = stringResource(R.string.setup_warning_black_too_strong),
    blackTooWeak = stringResource(R.string.setup_warning_black_too_weak),
    tooManyNeutrals = stringResource(R.string.setup_warning_too_many_neutrals),
)

/**
 * Предупреждение **разворачивается до причины**.
 *
 * «Чёрных многовато» отвечало на «что не так» и молчало о том, чем это плохо, — а решать
 * ведущему: предупреждение ничего не блокирует. Вторая фраза и есть то, ради чего строка
 * стоит на экране: она называет последствие, по которому решают, менять состав или нет.
 */
private fun describeWarning(warning: RosterWarning, words: RosterWarningWords): String = when (warning) {
    RosterWarning.BlackTooStrong -> words.blackTooStrong
    RosterWarning.BlackTooWeak -> words.blackTooWeak
    RosterWarning.TooManyNeutrals -> words.tooManyNeutrals
}

/**
 * Рамка предупреждения: знак «△», текст рядом, волосяной контур цветом внимания.
 *
 * **Рамка, а не голая строка.** Предупреждение стояло тем же кеглем, что и всё вокруг,
 * отличаясь одним цветом, — то есть единственным каналом. Каналы различия ранжируются
 * по тому, как их читает край глаза ([[the-seat-tile#A seat tile's states are dealt by peripheral legibility]]).
 * На экране, где ниже стоят счётчики ролей, оно читалось ещё одной подписью к ним.
 *
 * **Знак «△», а не «!».** Треугольник — знак предостережения, восклицательный — знак
 * ошибки, а ошибки на этом экране блокируют кнопку и живут в `ReasonLine`. Два разных
 * сорта сообщений обязаны выглядеть по-разному, иначе блокировка перестаёт читаться
 * как блокировка.
 *
 * Заливки нет: единственную заливку экрана получает главное действие ([[buttons-and-shapes#At most one filled button on a screen]]), а цвет внимания
 * залитой площадью в бюджет света ([[light-colour-and-type#Light is the budget]]) не помещается вовсе.
 */
@Composable
private fun WarningBox(lines: List<String>, modifier: Modifier = Modifier) {
    val colors = LocalMafiaColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(WARNING_RADIUS))
            .border(1.dp, colors.warn.copy(alpha = WARNING_BORDER), RoundedCornerShape(WARNING_RADIUS))
            .padding(14.dp),
    ) {
        Text(
            text = "△",
            style = MafiaType.body,
            color = colors.warn,
            modifier = Modifier.padding(end = 10.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            lines.forEachIndexed { index, line ->
                Text(
                    text = line,
                    style = MafiaType.body,
                    color = colors.warn,
                    modifier = Modifier.padding(top = if (index == 0) 0.dp else 8.dp),
                )
            }
        }
    }
}

/** Скругление рамки предупреждения — то же 14, что у малых кнопок главного экрана. */
private val WARNING_RADIUS = 14.dp

/**
 * Насколько контур рамки тише текста в ней. Полным цветом внимания контур спорил бы
 * с текстом за взгляд, а прочитать надо текст: контур только очерчивает, где он кончается.
 */
private const val WARNING_BORDER = 0.5f
