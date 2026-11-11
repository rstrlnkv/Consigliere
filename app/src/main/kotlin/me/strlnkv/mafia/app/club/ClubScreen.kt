package me.strlnkv.mafia.app.club

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.R
import me.strlnkv.mafia.app.common.BackArrow
import me.strlnkv.mafia.app.common.bottomInsets
import me.strlnkv.mafia.app.common.ChoicePill
import me.strlnkv.mafia.app.common.ListModeButton
import me.strlnkv.mafia.app.common.ListRow
import me.strlnkv.mafia.app.common.MafiaButton
import me.strlnkv.mafia.app.common.MafiaButtonSize
import me.strlnkv.mafia.app.common.MafiaFab
import me.strlnkv.mafia.app.common.MafiaFabSize
import me.strlnkv.mafia.app.common.MafiaOutlinedButton
import me.strlnkv.mafia.app.common.RowSign
import me.strlnkv.mafia.app.common.RowSignButton
import me.strlnkv.mafia.app.common.SectionTitle
import me.strlnkv.mafia.app.stats.PlayerStats
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.app.theme.PlexMono
import me.strlnkv.mafia.data.ClubPlayer
import me.strlnkv.mafia.data.Gender
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsPadding

/**
 * Штатный список M3: клуб — намеренно простой экран, используется до темноты,
 * раз за вечер. Отставка — без диалога подтверждения: она обратима по смыслу,
 * и лишний диалог на каждое маленькое действие только утомляет.
 *
 * **Два вида одного списка, и переключаются они в шапке.** Клуб читают чаще, чем правят:
 * спокойный вид показывает только данные, «Править» достаёт знак в каждую строку. Карточка
 * при этом открывается тапом по строке в обоих видах — прятать её за режим значило бы
 * потерять действие, которым клуб и правят по-настоящему.
 *
 * Заведение и правка — одна и та же карточка: имя, фамилия, короткое имя за столом, вторая
 * форма имени и род. Отдельного «переименовать» больше нет — короткое имя и падеж живут рядом с именем,
 * и открывать их по разным дверям значило бы прятать половину человека.
 *
 * Пустой клуб отвечает словами, а не пустотой: это первый экран нового ведущего,
 * и молчащая белая полоса на нём читается как поломка приложения.
 *
 * **Секция «Играли гостями сегодня» стоит первой и живёт один вечер.** Гость, пришедший
 * второй раз, — тот же человек, но приложение об этом не знает, и ведущий вбивает имя
 * заново; путь «завести в клуб» нужен, и в строке рассадки ему не место. Он здесь, потому
 * что список гостей вечера — один проход по событиям партии, а завести человека в клуб
 * можно только в клубе.
 */
@Composable
fun ClubScreen(
    onBack: () -> Unit,
    state: ClubUiState,
    onAdd: (PlayerDraft) -> Unit,
    onEdit: (String, PlayerDraft) -> Unit,
    onRetire: (String) -> Unit,
    onUnretire: (String) -> Unit,
    /** Удалить карточку насовсем. Не отставка: возвращать будет нечего. */
    onDelete: (String) -> Unit,
    /** Гость становится игроком клуба — с сегодняшнего дня, а не задним числом. */
    onAdmit: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Открытые карточки и вопрос об удалении переживают пересоздание активности: хранится
    // идентификатор, а сама запись берётся из списка (AUDIT 2.10).
    var adding by rememberSaveable { mutableStateOf(false) }
    var cardId by rememberSaveable { mutableStateOf<String?>(null) }
    val card = state.players.firstOrNull { it.id == cardId }
    // Кого спрашивают об удалении. Отдельно от `card`: карточка закрывается, как только
    // ведущий нажал «Удалить», и вопрос обязан пережить её закрытие.
    var deletingId by rememberSaveable { mutableStateOf<String?>(null) }
    val deleting = state.players.firstOrNull { it.id == deletingId }
    // Клуб читают чаще, чем правят: спокойный вид показывает только данные, а управление
    // приходит по зову. Вид не переживает уход с экрана — намеренно: правка кончается вместе
    // с делом, ради которого её открыли.
    var editing by remember { mutableStateOf(false) }

    // Task 19, Stage 3: resolved once here — the composable scope `ClubText.kt`'s plain
    // functions do not have — and passed down to them and to the rows below.
    val words = clubWords()

    val bottom = bottomInsets()
    Box(modifier = modifier.fillMaxSize()) {
        var query by remember { mutableStateOf("") }
    // Отбор считается один раз на кадр, а не в теле цикла.
    val shown = remember(state.players, query) { clubSearch(state.players, query) }

    // Поле снизу не кладётся на колонку: оно обрезало бы список так же, как отступ окна.
    // Снаружи — только полоса кнопок, если режим кнопочный ([[the-system-bars#A list runs under the gesture indicator and stops above three buttons]]).
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 24.dp, end = 24.dp, top = 24.dp)
            .padding(bottom = bottom.outer),
    ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BackArrow(onClick = onBack, modifier = Modifier.padding(end = 8.dp))
                Text(
                    text = stringResource(R.string.club_title),
                    style = MafiaType.cue,
                    color = LocalMafiaColors.current.text,
                    modifier = Modifier.weight(1f),
                )
                // Пустому клубу править нечего, и переключатель там был бы дверью в пустую комнату.
                if (state.players.isNotEmpty()) {
                    ListModeButton(editing = editing, onClick = { editing = !editing })
                }
            }

            // Поиск появляется с порога и не раньше: на четырнадцати именах прокрутки
            // хватает, а строка отняла бы у списка 56 dp ради случая, которого нет.
            if (clubSearchShown(state.players.size)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.club_search_placeholder),
                            style = MafiaType.body,
                            color = LocalMafiaColors.current.textInert,
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(22.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = LocalMafiaColors.current.border,
                        unfocusedBorderColor = LocalMafiaColors.current.hairline,
                        focusedTextColor = LocalMafiaColors.current.text,
                        unfocusedTextColor = LocalMafiaColors.current.text,
                        cursorColor = LocalMafiaColors.current.text,
                    ),
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                )
            }

            // Сколько людей в клубе — один раз на экран. Когда над списком стоит секция
            // гостей, число уезжает в её подпись («В клубе · 14 человек»): сказанное дважды
            // на одном экране заставляет сверять два числа вместо того, чтобы прочитать одно.
            val counted = state.loaded && state.players.isNotEmpty() && state.guests.isEmpty()
            if (counted) {
                SectionTitle(text = clubCount(state.players.size, words), top = 16.dp)
            }

            state.error?.let { message ->
                Text(
                    text = message,
                    style = MafiaType.body,
                    color = LocalMafiaColors.current.warn,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }

            // Пока клуб не прочитан, здесь молчание: список, ещё не пришедший из базы,
            // ничем не отличается от пустого, а ответ на него нужен другой — никакого.
            if (state.loaded) {
                // Отступ от шапки один и тот же, кто бы ни стоял первым: подпись со счётом
                // уже отбила своё сверху, и второй отступ под ней оторвал бы число от списка,
                // который оно считает.
                LazyColumn(
                    modifier = Modifier.padding(top = if (counted) 0.dp else 16.dp),
                    // Запас под плавающую кнопку: она стоит поверх списка, и без него
                    // последняя строка клуба остаётся закрытой ею навсегда.
                    // Запас под плавающую кнопку плюс поле экрана и жестовый индикатор,
                    // под который строки уходят.
                    contentPadding = PaddingValues(
                        bottom = MafiaFabSize.RESERVE + 24.dp + bottom.underBar,
                    ),
                ) {
                    // Гости идут первыми: секция живёт один вечер и исчезает сама, а клуб
                    // на этом экране никуда не денется.
                    // The keys below ("guests", "guest-N", "empty", "in-club") are internal
                    // Compose item identity, never shown — Task 19, Stage 3 moves visible
                    // text, and these were never that.
                    if (state.guests.isNotEmpty()) {
                        item(key = "guests") { GuestsHeader() }

                        itemsIndexed(state.guests, key = { _, it -> "guest-$it" }) { index, name ->
                            Column {
                                GuestRow(
                                    name = name,
                                    sign = guestRowSign(clubEditing = editing),
                                    onAdmit = { onAdmit(name) },
                                )
                                if (index < state.guests.lastIndex) {
                                    HorizontalDivider(color = LocalMafiaColors.current.hairline)
                                }
                            }
                        }
                    }

                    if (state.players.isEmpty()) {
                        item(key = "empty") { EmptyClubNote() }
                    } else {
                        // Заголовок у клубной части появляется только тогда, когда над ней
                        // стоит чужая секция: подпись существует, чтобы отделять, и над
                        // единственным списком экрана она называла бы то, что уже названо
                        // в шапке.
                        if (state.guests.isNotEmpty()) {
                            item(key = "in-club") {
                                SectionTitle(
                                    text = stringResource(R.string.club_in_club_count, clubCount(state.players.size, words)),
                                    top = 24.dp,
                                )
                            }
                        }

                        itemsIndexed(shown, key = { _, it -> it.id }) { index, player ->
                            Column {
                                ClubPlayerRow(
                                    player = player,
                                    record = state.records[player.id],
                                    sign = clubRowSign(player, editing),
                                    onOpen = { cardId = player.id },
                                    onRetire = { onRetire(player.id) },
                                    onUnretire = { onUnretire(player.id) },
                                    words = words,
                                )
                                if (index < shown.lastIndex) {
                                    HorizontalDivider(color = LocalMafiaColors.current.hairline)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Плавающая кнопка клуба ([[buttons-and-shapes#The floating button starts a new record]]) — и единственная
        // залитая на этом экране. Стоит она поверх списка, а не в потоке над ним: поле ввода наверху
        // занимало место постоянно ради действия, которое случается раз в вечер.
        //
        // На пустом клубе она не подсвечивается и не подпрыгивает: пустой экран и так
        // указывает на неё тем, что больше указывать не на что.
        MafiaFab(
            label = stringResource(R.string.club_fab_add),
            onClick = { adding = true },
            // Кнопка под полосу не уходит ни в одном режиме: нажимать её пришлось бы
            // сквозь жест или мимо кнопки навигации.
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(MafiaFabSize.INSET),
        )
    }

    if (adding) {
        PlayerCard(
            title = stringResource(R.string.club_new_player_title),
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
            title = stringResource(R.string.club_player_card_title),
            initial = PlayerDraft.of(player),
            isReady = { it.readyToEdit },
            onConfirm = { draft ->
                onEdit(player.id, draft)
                cardId = null
            },
            onDismiss = { cardId = null },
            onDelete = if (clubCardDeletable(editing)) {
                { deletingId = player.id }
            } else {
                null
            },
        )
    }

    // Вопрос встаёт **поверх** карточки, а не вместо неё: «Отмена» обязана вернуть ведущего
    // ровно туда, откуда он пришёл, — в открытую карточку, а не в список.
    deleting?.let { player ->
        DeleteConfirm(
            player = player,
            // Число партий берётся из свода — того же, что стоит второй строкой в списке.
            games = state.records[player.id]?.games,
            onConfirm = {
                onDelete(player.id)
                deletingId = null
                cardId = null
            },
            onDismiss = { deletingId = null },
            words = words,
        )
    }
}

/**
 * Вопрос перед удалением, и **отвечает он числом**.
 *
 * «Точно удалить?» не сообщает ничего: ведущий и так знает, что нажал. Знать ему надо
 * другое — сколько он теряет, — и это [clubDeleteWarning], разное у человека с восемнадцатью
 * партиями и у человека без единой.
 *
 * Заголовок называет действие, а не человека: «Удалить Александру Петрову?» потребовало бы
 * винительного падежа от фамилии, а склонять фамилии в этом приложении не будет ничто —
 * правило падежа уже испортило семь записей из девяти на именах. Имя стоит первой строкой
 * тела, в именительном, ровно как в списке.
 *
 * Красным набрана только строка про потерю, и только когда потеря есть: у игрока без партий
 * терять нечего, и тревожный цвет там учил бы ведущего не читать диалоги.
 */
@Composable
private fun DeleteConfirm(
    player: ClubPlayer,
    /** Сколько партий за ним по своду. `null` — свода ещё нет, и числа диалог не назовёт. */
    games: Int?,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    words: ClubWords,
) {
    val warning = clubDeleteWarning(games, player.gender, words)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.club_delete_dialog_title)) },
        text = {
            Column {
                Text(
                    text = player.fullName,
                    style = MafiaType.body,
                    color = LocalMafiaColors.current.text,
                )
                warning?.let { line ->
                    Text(
                        text = line,
                        style = MafiaType.micro,
                        color = if (games == 0) {
                            LocalMafiaColors.current.textDim
                        } else {
                            LocalMafiaColors.current.warn
                        },
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        },
        // Главное действие этого диалога — то, ради чего его открыли, и залитая на нём одна.
        // «Отмена» осталась текстовой ([[buttons-and-shapes#At most one filled button on a screen]]).
        confirmButton = {
            MafiaButton(text = stringResource(R.string.club_delete_action), onClick = onConfirm, size = MafiaButtonSize.S)
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.club_cancel)) } },
    )
}

/**
 * Пустой клуб — первое, что видит новый ведущий, и молчащая пустота на этом месте читается
 * как поломка. Слов два, и вторые важнее первых: «Пока никого» само по себе оставляет
 * человека гадать, обязателен ли клуб вообще. Он не обязателен — игрока можно завести прямо
 * на рассадке, — но заполненный он окупается каждый вечер.
 *
 * Стоит эта заметка **под** секцией гостей, а не вместо неё: клуб пуст, а люди за столом
 * сегодня были, и «+» над этими словами — самый короткий способ им ответить.
 */
@Composable
private fun EmptyClubNote() {
    Column(
        modifier = Modifier.padding(top = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // **«В клубе», а не просто «Пока никого».** Заметка стоит под секцией гостей,
        // и над ней в этот момент шесть имён: «Пока никого» рядом с ними читалось
        // противоречием, а не ответом. Два слова снимают его целиком — гости за столом
        // были, в клубе их пока нет.
        Text(text = stringResource(R.string.club_empty_title), style = MafiaType.question, color = LocalMafiaColors.current.text)
        Text(
            text = stringResource(R.string.club_empty_hint),
            style = MafiaType.body,
            color = LocalMafiaColors.current.textDim,
        )
    }
}

/**
 * Шапка секции гостей, и вторая её строка важнее первой.
 *
 * **Подпись обязана быть честной.** «В клуб» означает «с сегодняшнего дня он в клубе»,
 * а не «он всегда был в клубе»: у мест в сыгранных партиях `playerId` остался пустым,
 * и переписывать историю ради статистики нельзя. Поэтому сказано прямо — считать начнём
 * с новых партий — и сказано почему. Формулировка вроде «привяжем прошлые партии» была бы
 * обещанием, которого приложение не выполнит.
 */
@Composable
private fun GuestsHeader() {
    Column {
        SectionTitle(text = stringResource(R.string.club_guests_header_title), top = 0.dp)
        Text(
            // «Кто это», а не «что это он»: местоимение в конце фразы повисало обрывком —
            // строка обрывалась там, где читатель ждёт продолжения.
            text = stringResource(R.string.club_guests_header_hint),
            style = MafiaType.micro,
            color = LocalMafiaColors.current.textDim,
            modifier = Modifier.padding(bottom = 4.dp),
        )
    }
}

/**
 * Знак в строке гостя — всегда, без «Править» в шапке.
 *
 * Правило «строка списка не носит управления, пока его не позвали»
 * ([[signs-and-glyphs#Words name an action and a sign repeats it]]) выведено на списках,
 * **которые читают чаще, чем правят**: клуб на сорок человек открывают, чтобы посмотреть,
 * и знак в каждой строке там — текстура. Секция гостей — другой случай во всём, чем это
 * правило меряется: строк две-три, живёт она один вечер, и **показывают её ровно затем,
 * чтобы по ней нажать**. Спрятать её единственное действие за режим значило бы завести
 * секцию, чьё назначение по умолчанию невидимо, — и ведущий, ради которого она появилась,
 * увидел бы два имени без единого способа что-то с ними сделать.
 *
 * Высоту строки это не двигает: знак у гостя стоит в обоих видах списка, и «Править»
 * над клубом ничего в этой секции не меняет.
 */
internal fun guestRowSign(clubEditing: Boolean): RowSign = RowSign.ADD

/**
 * Строка гостя: имя и «+».
 *
 * Тапом по строке не открывается ничего, и это не пропуск: у гостя нет карточки, которую
 * можно было бы открыть, — в приложении о нём известно ровно одно имя. Действие в строке
 * одно, оно повторяется в каждой, и потому это знак, а не слово
 * ([[signs-and-glyphs#Words name an action and a sign repeats it]]): «+ в клуб» текстом —
 * восемьдесят dp, «+» говорит не меньше на тридцати двух. Словами действие называет подпись
 * для TalkBack: знак экономит место на экране, а не смысл.
 */
@Composable
private fun GuestRow(name: String, sign: RowSign, onAdmit: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = ListRow.FLOOR),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = name,
            style = MafiaType.body,
            color = LocalMafiaColors.current.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        RowSignButton(sign = sign, label = stringResource(R.string.club_admit_label, name), onClick = onAdmit)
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
 * Предлагают ли в карточке удалить игрока.
 *
 * **Удаление не стало третьим знаком в строке.** Строка клуба несёт только «+» или «−»
 * (`clubRowSign`): «+» прибавляет строку в список, «−» убирает; оба говорят про список,
 * и ни один не значит «навсегда» (`RowSign`,
 * [[signs-and-glyphs#Words name an action and a sign repeats it]]). Лишний знак в строке пришлось бы заучивать, а промах пальцем
 * по нему стоил бы человека целиком.
 *
 * Живёт оно в карточке — там, где человек уже открыт и назван, — и **только в режиме правки**.
 * То же правило ([[signs-and-glyphs#Words name an action and a sign repeats it]]) проведено по тому, зачем список открыли: клуб читают чаще, чем правят, и строку
 * в спокойном виде трогают, чтобы **посмотреть**. Кнопка, стирающая человека вместе с его
 * статистикой, в карточке, открытой посмотреть, — то же нарушение, что знак в спокойной
 * строке, только этажом ниже. «Править» в шапке — то самое место, где ведущий говорит,
 * что пришёл менять.
 *
 * Отставка при этом никуда не делась: это разные действия. Отставка — «больше не играет»,
 * она обратима и потому знак; удаление — «его не должно было быть», оно необратимо и потому
 * слово, кнопка и вопрос.
 */
internal fun clubCardDeletable(editing: Boolean): Boolean = editing

/**
 * Строка клуба: кто это, сколько сыграл и знак справа.
 *
 * **Строки две, и делят они не размер, а вопрос.** Верхняя — про человека: имя, как его
 * зовут за столом, ушёл ли он в отставку. Нижняя — про его счёт, и в ней **только числа**,
 * потому что она моноширинная: партии выстраиваются в колонку вдоль списка, и клуб виден
 * таблицей, не читаясь словами (макет §02). Слово, попавшее в эту колонку, ломает ровно то,
 * ради чего она заведена.
 *
 * Вторая форма имени («потерял кого») из строки ушла вместе со старой второй строкой:
 * её правят в карточке и там же видят, а в списке она занимала место счёта, ради которого
 * клуб и открывают перед вечером.
 *
 * **Карточка открывается тапом по строке, а не кнопкой «Карточка».** Действие тут одно
 * на строку и повторяется во всех четырнадцати; слово, повторённое четырнадцать раз, перестаёт
 * называть ([[signs-and-glyphs#Words name an action and a sign repeats it]]). Тап по строке человека — единственный жест, которому не надо учить.
 *
 * **Строка не переносится, и это не про красоту.** Оба текста в одну строку, поэтому высота
 * строки не зависит от того, сколько ширины у неё отобрал знак справа. Без этого «Править»
 * в шапке менял бы высоту каждой строки, и список прыгал бы под пальцем — тот же дефект,
 * который на игровых экранах закрыт закреплением слотов (`PinnedHeaderTest`).
 */
@Composable
private fun ClubPlayerRow(
    player: ClubPlayer,
    /** Свод по игроку. `null` — клуб прочитан, а архив ещё не свёрнут: строки счёта нет. */
    record: PlayerStats?,
    sign: RowSign?,
    onOpen: () -> Unit,
    onRetire: () -> Unit,
    onUnretire: () -> Unit,
    words: ClubWords,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = ListRow.FLOOR)
            .clickable(onClick = onOpen, onClickLabel = stringResource(R.string.club_player_card_title)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = playerLine(player, LocalMafiaColors.current.textDim, stringResource(R.string.club_retired_note)),
                style = MafiaType.body,
                color = if (player.active) LocalMafiaColors.current.text else LocalMafiaColors.current.textInert,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            clubRecord(record, words)?.let { line ->
                Text(
                    text = line,
                    style = RECORD,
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
                label = if (player.active) {
                    stringResource(R.string.club_retire_label, player.name)
                } else {
                    stringResource(R.string.club_unretire_label, player.name)
                },
                onClick = if (player.active) onRetire else onUnretire,
            )
        }
    }
}

/**
 * Первая строка: имя с фамилией, а за ним приглушённым — то, что уточняет, кто это.
 *
 * **Фамилия стоит здесь, а не за столом.** Клуб — список, который читают и сравнивают,
 * и тёзок различает она; на игровых экранах человека зовут коротким именем, и фамилии
 * там взяться неоткуда (`SeatViewModel` кладёт в место `shortName`).
 *
 * **Полное имя идёт первым, и это не порядок слов, а порядок обрезки.** Строка не переносится
 * и подрезается многоточием с конца: то, что стоит раньше, переживает узкую строку. Фамилия
 * различает людей, короткое имя — уточняет одного; когда ширины не хватит на всё, уйти обязано
 * уточнение.
 *
 * Короткое имя показывается только когда оно и правда другое: строка «Глеб · Глеб» сообщала
 * бы ведущему ровно ничего. Сравнивается оно с **именем**, а не с полным именем: «Александра
 * Петрова · Александра» — это то же самое, сказанное дважды, а фамилия к столу отношения
 * не имеет. Отставка стоит здесь же, а не в строке счёта: партии отставленного
 * никуда не делись, и приписывать их к слову «в отставке» значило бы сказать, что счёт
 * закрыт.
 *
 * Приглушённая часть — [SpanStyle] в одной строке, а не второй `Text`: обе половины обязаны
 * подрезаться одним многоточием, иначе длинное имя вытолкнуло бы уточнение за край экрана
 * целиком.
 */
internal fun playerLine(player: ClubPlayer, dim: Color, retiredNote: String) = buildAnnotatedString {
    append(player.fullName)
    val aside = listOfNotNull(
        player.shortName.takeIf { it != player.name },
        retiredNote.takeIf { !player.active },
    )
    if (aside.isNotEmpty()) {
        withStyle(SpanStyle(color = dim)) { append(" · " + aside.joinToString(" · ")) }
    }
}

/**
 * Кегль строки счёта — тот же, что у подписей секций (ступень `label`), гарнитура —
 * Plex Mono. Цифры у него табличные по природе, и колонка партий не едет от строки к строке;
 * ради этого строка и заведена.
 *
 * Своя ступень в шкале ([[light-colour-and-type#The type scale]]) под это не нужна: шкала задаёт кегли, а не пары «кегль плюс
 * гарнитура», и мономер уже стоит на её ступенях.
 */
private val RECORD = MafiaType.label.copy(fontFamily = PlexMono)

/**
 * Одна форма на заведение и на правку. Короткое имя и вторая форма подставляются от имени,
 * пока их не тронули руками, — за это отвечает [PlayerDraft], а не вёрстка.
 *
 * Фамилия стоит второй, сразу за именем: вместе они — то, как человека зовут в списке,
 * и разводить их полями про стол значило бы прятать половину подписи. Правила под неё нет
 * и быть не может: фамилию либо знают, либо не спрашивали, и пустая — обычное состояние
 * карточки, а не незаполненная форма.
 */
@Composable
private fun PlayerCard(
    title: String,
    initial: PlayerDraft,
    isReady: (PlayerDraft) -> Boolean,
    onConfirm: (PlayerDraft) -> Unit,
    onDismiss: () -> Unit,
    /**
     * Удалить этого игрока — или `null`, если удаление сейчас не предлагают: у новой
     * карточки удалять нечего, а из спокойного вида списка управление не достают.
     */
    onDelete: (() -> Unit)? = null,
) {
    var draft by rememberSaveable(initial, stateSaver = PlayerDraftSaver) { mutableStateOf(initial) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            // Четыре поля карточки заполняют подряд, и «Далее» ведёт по ним сама — той же
            // клавишей, что и на рассадке. Без неё каждое поле берут тапом, а тап между
            // полями закрывает и снова открывает клавиатуру.
            val focus = LocalFocusManager.current
            val keyboard = LocalSoftwareKeyboardController.current
            val next = KeyboardOptions(imeAction = ImeAction.Next)
            val onNext = KeyboardActions(
                onNext = { if (!focus.moveFocus(FocusDirection.Down)) keyboard?.hide() },
            )

            Column {
                OutlinedTextField(
                    value = draft.name,
                    onValueChange = { draft = draft.withName(it) },
                    label = { Text(stringResource(R.string.club_field_name)) },
                    singleLine = true,
                    keyboardOptions = next,
                    keyboardActions = onNext,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = draft.surname,
                    onValueChange = { draft = draft.withSurname(it) },
                    label = { Text(stringResource(R.string.club_field_surname)) },
                    singleLine = true,
                    keyboardOptions = next,
                    keyboardActions = onNext,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                )
                OutlinedTextField(
                    value = draft.shortName,
                    onValueChange = { draft = draft.withShortName(it) },
                    label = { Text(stringResource(R.string.club_field_short_name)) },
                    singleLine = true,
                    keyboardOptions = next,
                    keyboardActions = onNext,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                )
                // Последнее поле карточки: дальше идёт выбор рода, и вести туда фокус
                // клавишей нечем — «Готово» убирает клавиатуру и открывает пилюли.
                OutlinedTextField(
                    value = draft.accusative,
                    onValueChange = { draft = draft.withAccusative(it) },
                    label = { Text(stringResource(R.string.club_field_accusative)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { keyboard?.hide() }),
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                )
                GenderChoice(
                    gender = draft.gender,
                    onChange = { draft = draft.withGender(it) },
                    modifier = Modifier.padding(top = 16.dp),
                )
                onDelete?.let { delete ->
                    MafiaOutlinedButton(
                        text = stringResource(R.string.club_delete_action),
                        onClick = delete,
                        size = MafiaButtonSize.S,
                        modifier = Modifier.padding(top = 24.dp),
                    )
                }
            }
        },
        // «Готово» — главное действие карточки, и залитая на ней ровно одна. «Отмена»
        // осталась текстовой: отмена в диалоге — единственное место, где текстовый стиль
        // законен ([[buttons-and-shapes#At most one filled button on a screen]]), и это оно.
        confirmButton = {
            MafiaButton(
                text = stringResource(R.string.club_done),
                onClick = { onConfirm(draft) },
                enabled = isReady(draft),
                size = MafiaButtonSize.S,
            )
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.club_cancel)) } },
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
        Text(text = stringResource(R.string.club_gender_label), style = MafiaType.micro, color = LocalMafiaColors.current.textDim)
        Row(modifier = Modifier.padding(top = 8.dp)) {
            GenderButton(stringResource(R.string.club_gender_male), Gender.MALE, gender, onChange)
            Spacer(Modifier.width(12.dp))
            GenderButton(stringResource(R.string.club_gender_female), Gender.FEMALE, gender, onChange)
        }
    }
}

/**
 * Род — выбор, а не действие, и заливки он не получает: залитой в карточке одна, «Готово».
 * Пока выбранный род был залитой кнопкой, на одной поверхности стояло две
 * ([[buttons-and-shapes#At most one filled button on a screen]]).
 */
@Composable
private fun GenderButton(label: String, value: Gender, chosen: Gender?, onChange: (Gender?) -> Unit) {
    // Повторный тап по выбранному снимает выбор: промах пальцем не должен оставлять
    // на человеке род, которого у него не спрашивали.
    ChoicePill(
        text = label,
        selected = chosen == value,
        onClick = { onChange(if (chosen == value) null else value) },
    )
}

/** Форма игрока в `Bundle`: семь полей строками, род — именем перечисления. */
private val PlayerDraftSaver: Saver<PlayerDraft, Any> = listSaver(
    save = {
        listOf(
            it.name, it.shortName, it.accusative, it.surname, it.gender?.name.orEmpty(),
            it.shortNameByHand.toString(), it.accusativeByHand.toString(),
        )
    },
    restore = { f ->
        PlayerDraft(
            name = f[0],
            shortName = f[1],
            accusative = f[2],
            surname = f[3],
            gender = f[4].ifEmpty { null }?.let { Gender.valueOf(it) },
            shortNameByHand = f[5].toBooleanStrict(),
            accusativeByHand = f[6].toBooleanStrict(),
        )
    },
)
