package me.strlnkv.mafia.app.common

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.R
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.engine.FoulReason
import me.strlnkv.mafia.engine.SeatNo

/**
 * За что ведущий даёт фол этому месту.
 *
 * **Список, а не форма.** Причина выбирается одним касанием и закрывает лист: фол дают,
 * пока игрок ещё говорит, и второе подтверждение стоило бы дороже самого фола. Ошибку
 * снимает отмена — она есть и стоит одно нажатие, как и сам фол.
 *
 * **Дисквалифицирующие отделены полосой и словом**, а не порядком: они не прибавляют счёт,
 * а заканчивают партию для этого места немедленно. Ведущий, промахнувшийся мимо строки
 * в полумраке, обязан промахнуться внутри своей половины, а не через границу.
 *
 * Счёт места стоит в шапке рядом с порогом: «фолов 2 из 4» отвечает на вопрос, который
 * ведущий задаёт до нажатия, а не после. При пороге ноль сказано словами, что счёт
 * не ведут, — и счётные причины тогда не показываются вовсе: показать и отказать
 * было бы хуже, чем не показать.
 */
@Composable
fun FoulSheet(
    seat: SeatNo,
    name: String,
    fouls: Int,
    limit: Int,
    onPick: (FoulReason) -> Unit,
    onCancel: () -> Unit,
) {
    val colors = LocalMafiaColors.current
    BackHandler { onCancel() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.raised)
            .padding(SHEET_PAD),
    ) {
        Text(
            text = "${seat.value} · $name",
            style = MafiaType.cue,
            color = colors.text,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = foulScoreLine(
                fouls,
                limit,
                stringResource(R.string.common_foul_score_not_counted),
                stringResource(R.string.common_foul_score_template),
            ),
            style = MafiaType.micro,
            color = colors.textDim,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 16.dp),
        )

        // **Обрыв помечен растушёвкой** — той же, что у нижнего края сетки мест ([[the-game-screens-on-any-phone#An edge that hides more is feathered]]).
        // Причин четырнадцать, и на 411 × 891 список кончается ровно на подписи
        // «удаление сразу»: ведущий видит заголовок группы и ни одной причины из неё,
        // а обрыв без растушёвки читается концом списка. Ищущий «Оскорбления» решал бы,
        // что их тут нет.
        val reasons = rememberLazyListState()
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(state = reasons, modifier = Modifier.fillMaxSize()) {
                if (limit > 0) {
                    items(FoulReason.counted, key = { it.name }) { reason ->
                        ReasonRow(label = stringResource(foulReasonLabel(reason)), onClick = { onPick(reason) })
                    }
                }
                item {
                    Text(
                        text = stringResource(R.string.common_foul_disqualifying_header),
                        style = MafiaType.label,
                        color = colors.textDim,
                        modifier = Modifier.padding(top = 20.dp, bottom = 4.dp),
                    )
                }
                items(FoulReason.disqualifying, key = { it.name }) { reason ->
                    ReasonRow(label = stringResource(foulReasonLabel(reason)), onClick = { onPick(reason) })
                }
            }

            if (reasons.canScrollForward) BottomFeather(colors.raised)
        }

        // Ряд из одного знака: действие листа — сам выбор строки, и вторая кнопка
        // «Готово» подтверждала бы то, что уже случилось.
        BottomRow(
            onBack = onCancel,
            backLabel = stringResource(R.string.common_foul_sheet_close),
            modifier = Modifier.padding(top = 12.dp),
        ) {}
    }
}

/**
 * Счёт места словами: «фолов 2 из 4».
 *
 * Порог ноль назван прямо, а не пропуском: пустая строка на его месте читалась бы
 * как «фолов нет», а это другое утверждение — их не считают вовсе.
 */
internal fun foulScoreLine(fouls: Int, limit: Int, notCounted: String, template: String): String = when {
    limit <= 0 -> notCounted
    else -> String.format(template, fouls, limit)
}

/** The resource naming [reason] — one branch per reason, so a reason added to the engine does not compile here. */
internal fun foulReasonLabel(reason: FoulReason): Int = when (reason) {
    FoulReason.SPOKE_OUT_OF_TURN -> R.string.common_foul_reason_spoke_out_of_turn
    FoulReason.GESTURES -> R.string.common_foul_reason_gestures
    FoulReason.DAYTIME_TOUCH -> R.string.common_foul_reason_daytime_touch
    FoulReason.TABLE_KNOCK -> R.string.common_foul_reason_table_knock
    FoulReason.UNETHICAL -> R.string.common_foul_reason_unethical
    FoulReason.ARGUED_WITH_HOST -> R.string.common_foul_reason_argued_with_host
    FoulReason.PULLED_HAND -> R.string.common_foul_reason_pulled_hand
    FoulReason.VOTE_SIGNALS -> R.string.common_foul_reason_vote_signals
    FoulReason.VOTE_ORDER -> R.string.common_foul_reason_vote_order
    FoulReason.PEEKED -> R.string.common_foul_reason_peeked
    FoulReason.NIGHT_CONTACT -> R.string.common_foul_reason_night_contact
    FoulReason.ABUSE -> R.string.common_foul_reason_abuse
    FoulReason.LEFT_TABLE -> R.string.common_foul_reason_left_table
    FoulReason.OUTSIDE_GAME -> R.string.common_foul_reason_outside_game
}

/** Every reason's label resolved once, for code with no composition of its own (`archive/GameCard.kt`). */
@Composable
fun foulReasonLabels(): Map<FoulReason, String> =
    FoulReason.entries.associateWith { stringResource(foulReasonLabel(it)) }

@Composable
private fun ReasonRow(label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = ListRow.FLOOR)
            .clickable(onClick = onClick, onClickLabel = label),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, style = MafiaType.body, color = LocalMafiaColors.current.text)
    }
}

private val SHEET_PAD = 24.dp
