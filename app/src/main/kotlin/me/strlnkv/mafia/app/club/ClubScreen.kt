package me.strlnkv.mafia.app.club

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.common.ListRow
import me.strlnkv.mafia.app.common.RowSign
import me.strlnkv.mafia.app.common.RowSignButton
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.data.ClubPlayer
import me.strlnkv.mafia.data.Gender

/**
 * Штатный список M3 (§7: клуб — намеренно простой экран, используется до темноты,
 * раз за вечер). Отставка — без диалога подтверждения: она обратима по смыслу,
 * и лишний диалог на каждое маленькое действие только утомляет.
 *
 * **Два вида одного списка, и переключаются они в шапке.** Клуб читают чаще, чем правят:
 * спокойный вид показывает только данные, «Править» достаёт знак в каждую строку. Карточка
 * при этом открывается тапом по строке в обоих видах — прятать её за режим значило бы
 * потерять действие, которым клуб и правят по-настоящему.
 *
 * Заведение и правка — одна и та же карточка: имя, короткое имя за столом, вторая форма имени
 * и род. Отдельного «переименовать» больше нет — короткое имя и падеж живут рядом с именем,
 * и открывать их по разным дверям значило бы прятать половину человека.
 *
 * Пустой клуб отвечает словами, а не пустотой: это первый экран нового ведущего,
 * и молчащая белая полоса на нём читается как поломка приложения.
 */
@Composable
fun ClubScreen(
    state: ClubUiState,
    onAdd: (PlayerDraft) -> Unit,
    onEdit: (String, PlayerDraft) -> Unit,
    onRetire: (String) -> Unit,
    onUnretire: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var adding by remember { mutableStateOf(false) }
    var card by remember { mutableStateOf<ClubPlayer?>(null) }
    // Клуб читают чаще, чем правят: спокойный вид показывает только данные, а управление
    // приходит по зову. Вид не переживает уход с экрана — намеренно: правка кончается вместе
    // с делом, ради которого её открыли.
    var editing by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize().padding(24.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Игроки",
                style = MafiaType.cue,
                color = LocalMafiaColors.current.text,
                modifier = Modifier.weight(1f),
            )
            // Пустому клубу править нечего, и переключатель там был бы дверью в пустую комнату.
            if (state.players.isNotEmpty()) {
                TextButton(onClick = { editing = !editing }) {
                    Text(
                        text = ListRow.modeLabel(editing),
                        style = MafiaType.body,
                        color = LocalMafiaColors.current.text,
                    )
                }
            }
        }

        Button(
            onClick = { adding = true },
            modifier = Modifier.padding(top = 24.dp),
        ) { Text("Добавить игрока") }

        state.error?.let { message ->
            Text(
                text = message,
                style = MafiaType.body,
                color = LocalMafiaColors.current.warn,
                modifier = Modifier.padding(top = 8.dp),
            )
        }

        // Пустой клуб — первое, что видит новый ведущий, и молчащая пустота на этом месте
        // читается как поломка. Слов два, и вторые важнее первых: «Пока никого» само по себе
        // оставляет человека гадать, обязателен ли клуб вообще. Он не обязателен —
        // игрока можно завести прямо на рассадке, — но заполненный он окупается каждый вечер.
        //
        // Пока клуб не прочитан, здесь молчание: список, ещё не пришедший из базы,
        // ничем не отличается от пустого, а ответ на него нужен другой — никакого.
        when {
            !state.loaded -> Unit

            state.players.isEmpty() -> Column(
                modifier = Modifier.padding(top = 32.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(text = "Пока никого", style = MafiaType.question, color = LocalMafiaColors.current.text)
                Text(
                    text = "Заведи тех, кто играет у тебя за столом. Один раз. Дальше они " +
                        "будут в каждой партии: рассадка предложит их по именам, а статистика " +
                        "начнёт считать, кого давно не звали.",
                    style = MafiaType.body,
                    color = LocalMafiaColors.current.textDim,
                )
            }

            else -> LazyColumn(modifier = Modifier.padding(top = 16.dp)) {
                items(state.players, key = { it.id }) { player ->
                    ClubPlayerRow(
                        player = player,
                        sign = clubRowSign(player, editing),
                        onOpen = { card = player },
                        onRetire = { onRetire(player.id) },
                        onUnretire = { onUnretire(player.id) },
                    )
                    HorizontalDivider(color = LocalMafiaColors.current.hairline)
                }
            }
        }
    }

    if (adding) {
        PlayerCard(
            title = "Новый игрок",
            initial = PlayerDraft(),
            isReady = { it.readyToAdd },
            onConfirm = { draft ->
                onAdd(draft)
                adding = false
            },
            onDismiss = { adding = false },
        )
    }

    card?.let { player ->
        PlayerCard(
            title = "Карточка игрока",
            initial = PlayerDraft.of(player),
            isReady = { it.readyToEdit },
            onConfirm = { draft ->
                onEdit(player.id, draft)
                card = null
            },
            onDismiss = { card = null },
        )
    }
}

/**
 * Что стоит справа в строке клуба.
 *
 * В спокойном виде — ничего: клуб читают чаще, чем правят, и «−» на каждой из четырнадцати
 * строк был бы той же текстурой, что «В отставку» словом. «Править» в шапке достаёт знак
 * в каждую строку, и он говорит про список: «−» убирает из него человека, «+» возвращает.
 *
 * Отставка при этом не удаление: партии игрока остаются в архиве, и вернуть его — то же
 * одно касание. Поэтому у знака нет ни диалога подтверждения, ни красного.
 */
internal fun clubRowSign(player: ClubPlayer, editing: Boolean): RowSign? = when {
    !editing -> null
    player.active -> RowSign.REMOVE
    else -> RowSign.ADD
}

/**
 * Строка клуба: имя, вторая строка мелким и знак справа.
 *
 * **Карточка открывается тапом по строке, а не кнопкой «Карточка».** Действие тут одно
 * на строку и повторяется во всех четырнадцати; слово, повторённое четырнадцать раз, перестаёт
 * называть (§5). Тап по строке человека — единственный жест, которому не надо учить.
 *
 * **Строка не переносится, и это не про красоту.** Оба текста в одну строку, поэтому высота
 * строки не зависит от того, сколько ширины у неё отобрал знак справа. Без этого «Править»
 * в шапке менял бы высоту каждой строки, и список прыгал бы под пальцем — тот же дефект,
 * который на игровых экранах закрыт закреплением слотов (`PinnedHeaderTest`).
 */
@Composable
private fun ClubPlayerRow(
    player: ClubPlayer,
    sign: RowSign?,
    onOpen: () -> Unit,
    onRetire: () -> Unit,
    onUnretire: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = ListRow.FLOOR)
            .clickable(onClick = onOpen, onClickLabel = "Карточка игрока"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = player.name,
                style = MafiaType.body,
                color = if (player.active) LocalMafiaColors.current.text else LocalMafiaColors.current.textInert,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            // Короткое имя показывается только когда оно и правда короче: строка «Глеб · Глеб»
            // сообщала бы ведущему ровно ничего.
            val second = listOfNotNull(
                player.shortName.takeIf { it != player.name },
                player.accusative.takeIf { it != player.name },
                "в отставке".takeIf { !player.active },
            )
            if (second.isNotEmpty()) {
                Text(
                    text = second.joinToString(" · "),
                    style = MafiaType.micro,
                    color = LocalMafiaColors.current.textDim,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        // Знака нет в спокойном виде, и высота строки от этого не меняется: пол строки
        // не ниже цели касания знака, а тексты стоят в одну строку каждый.
        sign?.let {
            RowSignButton(
                sign = it,
                label = if (player.active) "В отставку: ${player.name}" else "Вернуть в клуб: ${player.name}",
                onClick = if (player.active) onRetire else onUnretire,
            )
        }
    }
}

/**
 * Одна форма на заведение и на правку. Короткое имя и вторая форма подставляются от имени,
 * пока их не тронули руками, — за это отвечает [PlayerDraft], а не вёрстка.
 */
@Composable
private fun PlayerCard(
    title: String,
    initial: PlayerDraft,
    isReady: (PlayerDraft) -> Boolean,
    onConfirm: (PlayerDraft) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember(initial) { mutableStateOf(initial) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(
                    value = draft.name,
                    onValueChange = { draft = draft.withName(it) },
                    label = { Text("Имя") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = draft.shortName,
                    onValueChange = { draft = draft.withShortName(it) },
                    label = { Text("Как зовут за столом") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                )
                OutlinedTextField(
                    value = draft.accusative,
                    onValueChange = { draft = draft.withAccusative(it) },
                    label = { Text("Потерял кого") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                )
                GenderChoice(
                    gender = draft.gender,
                    onChange = { draft = draft.withGender(it) },
                    modifier = Modifier.padding(top = 16.dp),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(draft) }, enabled = isReady(draft)) { Text("Готово") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

/**
 * Род спрашивается, а не угадывается: «Саша», «Женя», «Валя», «Никита» ломают любое правило,
 * а ошибка вылезает вслух за столом. Пока ничего не выбрано, обе кнопки пустые — это видно,
 * и это честное «не спрошено», а не молчаливый мужской по умолчанию.
 */
@Composable
private fun GenderChoice(gender: Gender?, onChange: (Gender?) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(text = "Род", style = MafiaType.micro, color = LocalMafiaColors.current.textDim)
        Row(modifier = Modifier.padding(top = 8.dp)) {
            GenderButton("Мужской", Gender.MALE, gender, onChange)
            Spacer(Modifier.width(12.dp))
            GenderButton("Женский", Gender.FEMALE, gender, onChange)
        }
    }
}

@Composable
private fun GenderButton(label: String, value: Gender, chosen: Gender?, onChange: (Gender?) -> Unit) {
    // Повторный тап по выбранному снимает выбор: промах пальцем не должен оставлять
    // на человеке род, которого у него не спрашивали.
    val onClick = { onChange(if (chosen == value) null else value) }
    if (chosen == value) {
        Button(onClick = onClick) { Text(label) }
    } else {
        OutlinedButton(onClick = onClick) { Text(label) }
    }
}
