package me.strlnkv.mafia.app.night

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.common.MafiaButton
import me.strlnkv.mafia.app.common.MafiaButtonSize
import me.strlnkv.mafia.app.common.MafiaOutlinedButton
import me.strlnkv.mafia.app.common.RoleGlyph
import me.strlnkv.mafia.app.common.SeatColumn
import me.strlnkv.mafia.app.common.SeatNames
import me.strlnkv.mafia.app.common.SpineItem
import me.strlnkv.mafia.app.common.rememberSeatColumn
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.engine.NightStep
import me.strlnkv.mafia.engine.PlayerState
import me.strlnkv.mafia.engine.RoleCatalog

/**
 * Постоянная полоса «роли открыты» — единственное намеренное нарушение бюджета света §1
 * на этих двух экранах (спека §8б): доска и разбор ночи — единственные места приложения,
 * где видно всё сразу, и ведущий должен вспомнить об этом раньше, чем наклонит телефон.
 */
@Composable
fun RolesOpenBand(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxWidth().height(20.dp).background(LocalMafiaColors.current.warn),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = "роли открыты", style = MafiaType.micro, color = LocalMafiaColors.current.ground)
    }
}

/**
 * Доска. Название нарочно не «показать всех» (спека §8б) — это имя приглашает поднять
 * телефон над столом, а доска, как и разбор, только для ведущего.
 *
 * **Доска — конвейер, а не список мест** (спека §8). Заявки стоят в том порядке, в каком
 * их посчитает `NightResolver`: блокировки, проверки, защита, выстрелы. Порядок не выдуман
 * здесь и не взят из макета — он читается из движка, и за расхождение отвечает тест
 * (`NightPipelineTest`). Это единственное место, где порядок разрешения виден человеку,
 * и он же заранее объясняет исход, который ведущий через минуту объявит вслух.
 *
 * Список мест с доски не ушёл — он переехал под конвейер и потерял заявки: одна заявка
 * стоит в приложении один раз, там, где сработает. Место отвечает на «кто он», стадия —
 * на «что этой ночью произойдёт».
 *
 * «Закончить ночь» живёт здесь и только здесь (спека §6, момент 3), и стоит **внутри
 * прокрутки**, последней строкой: до неё нужно проскроллить мимо проверок и мимо всего
 * стола — подтверждение из содержания, а не из диалога, на который можно тыкнуть не читая.
 * Прижатая под списком, как она стояла раньше, кнопка была видна, не прокрутив ничего,
 * то есть подтверждения не было вовсе.
 *
 * Пока кнопка недоступна, под ней стоит причина словами ([waitingFor]) — ни красного,
 * ни значка. Серая кнопка без единого слова о том, чего не хватает, — тупик за живым
 * столом: ведущий заполнил все заявки, открыл доску и упёрся в молчание.
 */
@Composable
fun NightBoard(
    night: Int,
    players: List<PlayerState>,
    names: SeatNames,
    catalog: RoleCatalog,
    steps: List<NightStep>,
    draft: NightDraft,
    finished: Boolean,
    /** Чего ждёт «Закончить ночь», пока она серая, — или `null`, когда ждать нечего. */
    waitingFor: String?,
    onBack: () -> Unit,
    onFinishNight: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Доска — лист, и **её поверхность доходит до края экрана** (§7б): фон уходит под полосы,
    // отступ по инсетам берёт на себя контент. Наоборот — отступить вместе с фоном — значит
    // получить шов у верхнего края ровно того вида, который §7б и чинит: под полосой `ground`,
    // а сразу под ней поверхность листа.
    //
    // Полоса «роли открыты» встаёт **после** инсета, а не под ним. Иначе она либо уезжает
    // под часы (предупреждение, наполовину закрытое временем, — не предупреждение), либо,
    // если растянуть её фоном до края, становится самой яркой вещью рядом с часами: янтарь
    // на полосе состояния — это акцент на полосе, а его туда не пускают.
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .safeDrawingPadding(),
    ) {
        RolesOpenBand()

        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = "Доска · Ночь $night", style = MafiaType.cue, color = LocalMafiaColors.current.text, modifier = Modifier.weight(1f))
                // Тот же вид, что у «Назад» карточки партии: заголовочный возврат в приложении
                // один, и второй его вид разошёлся бы с первым на первой же правке.
                MafiaOutlinedButton(text = "Назад", onClick = onBack, size = MafiaButtonSize.XS)
            }

            // Столбец номера один на весь список и считается по самому широкому номеру
            // стола: иначе колонка имён переезжает между местами 9 и 10, и список
            // перестаёт читаться сверху вниз. Число вместо замера тут не годится —
            // при 28 sp двузначное место просит 33.6 dp, а системный масштаб растит и это.
            val numberColumn = rememberSeatColumn(players.map { it.seat.value })
            val stages = boardStages(players, steps, draft, catalog, names)

            LazyColumn(modifier = Modifier.weight(1f).padding(top = 16.dp)) {
                itemsIndexed(stages) { index, stage ->
                    BoardStageItem(
                        stage = stage,
                        first = index == 0,
                        // Спина кончается на последней стадии: ниже неё стол и кнопка,
                        // а нитка, уходящая под них, обещала бы стадию, которой нет.
                        last = index == stages.lastIndex,
                        numberColumn = numberColumn,
                    )
                }

                item(key = "все места") {
                    Text(
                        text = "Все места",
                        style = MafiaType.label,
                        color = LocalMafiaColors.current.textInert,
                        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                    )
                }

                items(players.sortedBy { it.seat.value }, key = { it.seat.value }) { player ->
                    BoardSeatRow(player, catalog, numberColumn)
                }

                item(key = "закончить ночь") {
                    Column(modifier = Modifier.padding(top = 24.dp, bottom = 24.dp)) {
                        // M — ступень §4 для «закончить ночь», названная там дословно, и те же
                        // 56 dp, что стояли здесь своим числом. Недоступная кнопка теперь несёт
                        // вид лесенки: волосяной контур без заливки, а не серую плиту.
                        MafiaButton(
                            text = "Закончить ночь",
                            onClick = onFinishNight,
                            enabled = finished,
                            size = MafiaButtonSize.M,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        if (waitingFor != null) {
                            Text(
                                text = waitingFor,
                                style = MafiaType.label,
                                color = LocalMafiaColors.current.textDim,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Стадия на спине. Залитая точка — на стадии что-то происходит, пустая — стадия пуста,
 * и в ней написано почему (§8).
 */
@Composable
private fun BoardStageItem(
    stage: BoardStage,
    first: Boolean,
    last: Boolean,
    numberColumn: Dp,
) {
    SpineItem(filled = stage.filled, first = first, last = last) {
        Text(text = stage.title, style = MafiaType.body, color = LocalMafiaColors.current.text)

        stage.claims.forEach { claim ->
            Row(modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Text(
                    // У коллективной заявки места нет: подаёт её фракция, и любое из её
                    // мест на этой строке было бы выдумкой. Прочерк держит колонку.
                    text = claim.actorSeat?.value?.toString() ?: "—",
                    style = MafiaType.label,
                    color = LocalMafiaColors.current.textDim,
                    modifier = Modifier.width(numberColumn),
                )
                Text(
                    text = claim.text,
                    style = MafiaType.body,
                    color = LocalMafiaColors.current.text,
                    modifier = Modifier.padding(start = 12.dp),
                )
            }
        }

        stage.emptyReason?.let { reason ->
            Text(
                text = reason,
                style = MafiaType.label,
                color = LocalMafiaColors.current.textDim,
                modifier = Modifier.padding(top = 4.dp),
            )
        }

        stage.emptyDetails.forEach { detail ->
            Text(
                text = detail,
                style = MafiaType.label,
                color = LocalMafiaColors.current.textInert,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

@Composable
private fun BoardSeatRow(
    player: PlayerState,
    catalog: RoleCatalog,
    numberColumn: Dp,
) {
    val role = player.roleId?.let(catalog::role)
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = player.seat.value.toString(),
            style = MafiaType.seatNumber,
            color = if (player.alive) LocalMafiaColors.current.text else LocalMafiaColors.current.textInert,
            modifier = Modifier.width(numberColumn),
        )
        // Третья и последняя поверхность со знаком роли (§5) — доска открыта только ведущему.
        // Слот занят всегда, даже когда роли нет: иначе строки без роли съезжают влево,
        // и колонка имён перестаёт быть колонкой.
        Box(modifier = Modifier.padding(start = SeatColumn.GAP).size(20.dp)) {
            role?.let { RoleGlyph(role = it) }
        }
        Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
            Text(
                text = player.name + (role?.let { " — ${it.name}" } ?: ""),
                style = MafiaType.body,
                color = if (player.alive) LocalMafiaColors.current.text else LocalMafiaColors.current.textInert,
            )
            if (!player.alive) {
                // **Не «мёртв».** Рода игрока доска не знает: он приходит из клуба, у гостя
                // его нет вовсе, а у старой записи он не спрошен (§8, `GenderedPhrase`).
                // Мужская форма «на всякий случай» соврала бы на первом же женском имени,
                // а «мёртв(а)» — это скобка вместо слова. Поэтому меняется не слово,
                // а конструкция: назывное «вне игры» рода не требует вовсе.
                Text(text = "вне игры", style = MafiaType.label, color = LocalMafiaColors.current.textInert)
            }
        }
    }
}
