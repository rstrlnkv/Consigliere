package me.strlnkv.mafia.app.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.R
import me.strlnkv.mafia.app.common.BackArrow
import me.strlnkv.mafia.app.common.bottomInsets
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaType

/**
 * Правила игры — **внутри приложения и без сети**.
 *
 * Играют в мафию там, где интернета может не быть вовсе, а вопрос «сколько минут даётся
 * на речь» возникает ровно за столом и требует ответа за десять секунд. Ссылка наружу
 * этот вопрос не закрывает — она его откладывает.
 *
 * **Свод, а не учебник.** Здесь то, что ведущий сверяет, а не то, чему учат новичка:
 * порядок фаз, что делает каждая роль ночью, чем кончается день и как считаются фолы.
 * Правила клуба поверх этого свои, и приложение на них не покушается — оно называет
 * ту классику, от которой клубы отступают.
 *
 * **Ролей здесь ровно столько, сколько знает движок.** Своя роль ведущего в свод
 * не попадает и попасть не может: её правила знает он сам, а приложение — только
 * способность, которую он ей задал. За этим стоит карточка роли в библиотеке,
 * где та же тройка написана словами игрока.
 */
@Composable
fun RulesScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalMafiaColors.current

    val bottom = bottomInsets()

    Column(
        modifier = modifier
            .fillMaxSize()
            // Снаружи прокрутки: полоса кнопок. Внутри — поле экрана и жестовый индикатор,
            // под который содержимому ходить можно ([[the-system-bars#A list runs under the gesture indicator and stops above three buttons]], `bottomInsets`).
            .padding(bottom = bottom.outer)
            .verticalScroll(rememberScrollState())
            .padding(start = 24.dp, end = 24.dp, top = 24.dp)
            .padding(bottom = 24.dp + bottom.underBar),
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            BackArrow(onClick = onBack, modifier = Modifier.padding(end = 8.dp))
            Text(text = stringResource(R.string.settings_rules_title), style = MafiaType.cue, color = colors.text)
        }

        ruleSections().forEach { section ->
            Text(
                text = section.title.uppercase(),
                style = MafiaType.micro,
                color = colors.textDim,
                modifier = Modifier.padding(top = 24.dp),
            )
            section.paragraphs.forEach { line ->
                Text(
                    text = line,
                    style = MafiaType.body,
                    color = colors.text,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }

        Text(
            text = stringResource(R.string.settings_rules_footer),
            style = MafiaType.micro,
            color = colors.textDim,
            modifier = Modifier.padding(top = 32.dp, bottom = 24.dp),
        )
    }
}

/** One heading of the rulebook and the paragraphs under it. */
private data class RuleSection(val title: String, val paragraphs: List<String>)

/**
 * Свод правил. Списком, а не вёрсткой: разделов немного, все одного устройства, и
 * разводить их по функциям значило бы завести шесть мест, где сегодня одно.
 *
 * Task 19, Stage 3: each paragraph was assembled from literal pieces with `+` across lines;
 * each is one resource now, holding the exact concatenation. Resolved by a composable rather
 * than a top-level `val`, since `stringResource` needs the composition it stood outside of.
 */
@Composable
private fun ruleSections(): List<RuleSection> = listOf(
    RuleSection(
        stringResource(R.string.settings_rules_who_title),
        listOf(
            stringResource(R.string.settings_rules_who_p1),
            stringResource(R.string.settings_rules_who_p2),
        ),
    ),
    RuleSection(
        stringResource(R.string.settings_rules_night_title),
        listOf(
            stringResource(R.string.settings_rules_night_p1),
            stringResource(R.string.settings_rules_night_p2),
            stringResource(R.string.settings_rules_night_p3),
        ),
    ),
    RuleSection(
        stringResource(R.string.settings_rules_day_title),
        listOf(
            stringResource(R.string.settings_rules_day_p1),
            stringResource(R.string.settings_rules_day_p2),
        ),
    ),
    RuleSection(
        stringResource(R.string.settings_rules_voting_title),
        listOf(
            stringResource(R.string.settings_rules_voting_p1),
            stringResource(R.string.settings_rules_voting_p2),
        ),
    ),
    RuleSection(
        stringResource(R.string.settings_rules_fouls_title),
        listOf(
            stringResource(R.string.settings_rules_fouls_p1),
            stringResource(R.string.settings_rules_fouls_p2),
        ),
    ),
    RuleSection(
        stringResource(R.string.settings_rules_outcome_title),
        listOf(
            stringResource(R.string.settings_rules_outcome_p1),
            stringResource(R.string.settings_rules_outcome_p2),
        ),
    ),
)
