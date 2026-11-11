package me.strlnkv.mafia.app.roles

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.R
import me.strlnkv.mafia.app.common.BackArrow
import me.strlnkv.mafia.app.common.bottomInsets
import me.strlnkv.mafia.app.common.ListModeButton
import me.strlnkv.mafia.app.common.ListRow
import me.strlnkv.mafia.app.common.MafiaButton
import me.strlnkv.mafia.app.common.MafiaButtonSize
import me.strlnkv.mafia.app.common.MafiaFab
import me.strlnkv.mafia.app.common.MafiaFabSize
import me.strlnkv.mafia.app.common.MafiaOutlinedButton
import me.strlnkv.mafia.app.common.ReasonLine
import me.strlnkv.mafia.app.common.RisingSheet
import me.strlnkv.mafia.app.common.RoleGlyph
import me.strlnkv.mafia.app.common.RowSign
import me.strlnkv.mafia.app.common.RowSignButton
import me.strlnkv.mafia.app.common.SectionTitle
import me.strlnkv.mafia.app.common.FactionWords
import me.strlnkv.mafia.app.common.factionLabel
import me.strlnkv.mafia.app.common.factionLabelMidSentence
import me.strlnkv.mafia.app.common.factionVerdict
import me.strlnkv.mafia.app.common.factionWords
import me.strlnkv.mafia.app.common.markColor
import me.strlnkv.mafia.app.common.abilityWords
import me.strlnkv.mafia.app.common.roleBriefing
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.engine.ActionKind
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.Passive
import me.strlnkv.mafia.engine.Role
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.RoleId
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.tappableElement

/**
 * Библиотека ролей: сначала заведённые ведущим, потом встроенные.
 *
 * Разделены не по алфавиту, а по тому, что с ними можно сделать: свою роль правят
 * и удаляют, встроенную правят и возвращают. Встроенную роль нельзя удалить
 * ([[what-computes-what#The role catalogue]]), и список говорит об этом раскладом, а не отказом после
 * нажатия: у встроенной нет знака «−», а у изменённой в виде правки рядом «Вернуть исходную».
 *
 * **Управление приходит по зову.** Спокойный вид показывает знак роли, название и то, что
 * роль умеет; «Править» в шапке достаёт знаки в строки. Библиотеку читают чаще, чем правят:
 * роль заводят раз в жизни стола, а смотрят сюда всякий раз, когда за столом спрашивают,
 * что делает крёстный.
 *
 * **Пустой блок своих ролей отвечает словами.** Свежее приложение открывает библиотеку
 * из одних встроенных, и раньше блок «Твои роли» на нём просто не печатался — то есть
 * на вопрос «а свои я вообще могу?» экран не отвечал ничего.
 *
 * **«Завести роль» стоит внизу, «Править» — в шапке, и это не разнобой.** Действие уходит
 * под палец: телефон держат одной рукой, и низ экрана достаётся большим пальцем, а верх нет.
 * Переключатель вида остаётся наверху по правилу, которое старше: контрол стоит там, где
 * кончается его власть, — «Править» правит весь список и стоит у его заголовка.
 */
@Composable
fun RoleListScreen(
    onBack: () -> Unit,
    state: RolesUiState,
    /**
     * Каталог, которым говорит стол — тот же снимок, что `RolesActivity` уже строит для
     * `viewModel.refresh` (Task 19, Stage 2 repair). Справке он нужен отдельно от `state`:
     * `roleBriefing` называет искомую роль проверки (у дона — шерифа) словом каталога,
     * а не текстом, зашитым в `Role`.
     */
    catalog: RoleCatalog,
    onCreate: () -> Unit,
    onEdit: (Role) -> Unit,
    onDelete: (Role) -> Unit,
    onRevert: (Role) -> Unit,
    /** Роли, которыми клуб не играет. Живут в настройках: это свойство клуба, а не роли. */
    hidden: Set<RoleId>,
    onHiddenChange: (Role, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Task 19, Stage 3: resolved here, where there is a Context, and handed down to the
    // private composables below — the same shape `ArchiveScreen`'s `words` already draws.
    val words = roleWords()

    // Что рассказывает справка — та же тройка, что печатается на карточке показа роли.
    // Второй текст про ту же роль разошёлся бы с первым молча, а разойтись ему нельзя:
    // именно эту тройку игрок и прочтёт, когда карточку ему передадут.
    var explaining: Role? by remember { mutableStateOf(null) }

    // Какую свою роль собираются удалить. Удаление своей роли — единственное необратимое
    // действие этого экрана, и спрашивают о нём диалогом того же рода, что в клубе и архиве ([[what-computes-what#The role catalogue]]).
    var deleting: Role? by remember { mutableStateOf(null) }
    // Роли правят реже, чем клуб, а читают их здесь всегда: библиотека — единственная
    // поверхность, где знаки ролей стоят рядом и правило «примитив плюс модификатор»
    // видно целиком. Поэтому список этот из тех, что читают чаще, чем правят, и управление
    // в нём приходит по зову.
    var editRequested by remember { mutableStateOf(false) }

    // Вид правки существует, только пока в нём есть содержание. Удалили последнюю свою роль
    // прямо в этом виде — переключатель уходит вместе со знаками, и флаг не может застрять
    // включённым в списке, где он ничего не показывает.
    val editable = roleListEditable(state)
    val editing = editRequested && editable

    // **Плавающая кнопка стоит там, где справочный список заводит новое** (решение владельца).
    //
    // Заводит запись плавающая кнопка, как в клубе ([[buttons-and-shapes#The floating button starts a new record]]).
    // Выбор не по вкусу, а по арифметике света:
    // полноширинная занимает 20 190 dp² сплошного костяного против 3 136 у FAB — в семь
    // раз больше, и библиотека ролей от этого была самым светлым экраном приложения.
    // Одинаковые экраны получают одинаковый низ; список забирает освободившуюся высоту.
    Box(modifier = modifier.fillMaxSize()) {
        // **Поле экрана не кладётся снизу.** 24 dp со всех сторон обрезали бы прокрутку
        // так же, как отступ окна: список кончался бы выше нижнего края, и под ним стояла
        // бы сплошная полоса фона. Низ отдан списку внутрь — вместе с полосой навигации.
        // **Низ экрана зависит от режима навигации, и приложение узнаёт его не догадкой.**
        //
        // `WindowInsets.tappableElement` — вставка, которую нельзя занимать нажимаемым:
        // в жестовом режиме снизу она нулевая (индикатор тонкий и жест сквозь него проходит),
        // в режиме трёх кнопок равна высоте полосы. По ней и разводятся два поведения:
        //
        // - жесты: список уходит под индикатор, под ним видно строки — полоса прозрачна;
        // - кнопки: список останавливается над ними, полоса остаётся ровной заливкой `ground`.
        //   Пускать строки под кнопки нельзя — значки лягут поверх текста, а системный скрим,
        //   который для этого существует, рисует шов ([[the-system-bars#A list runs under the gesture indicator and stops above three buttons]]).
        val bottom = bottomInsets()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 24.dp, end = 24.dp, top = 24.dp)
                .padding(bottom = bottom.outer),
        ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BackArrow(onClick = onBack, modifier = Modifier.padding(end = 8.dp))
            Text(
                text = words.title,
                style = MafiaType.cue,
                color = LocalMafiaColors.current.text,
                modifier = Modifier.weight(1f),
            )
            if (editable) {
                ListModeButton(editing = editing, onClick = { editRequested = !editing })
            }
        }

        state.error?.let { message ->
            ReasonLine(message)
        }

        // Пока библиотека не прочитана, здесь молчание. Встроенных ролей два десятка,
        // и пустой их список значит ровно одно — список ещё не пришёл; отвечать на него
        // словами «своих ролей пока нет» значило бы сказать неправду на первом кадре.
        val read = state.builtIn.isNotEmpty()

        // **Список уходит под полосу навигации, а не упирается в неё** ([[the-system-bars#A list runs under the gesture indicator and stops above three buttons]]). Полоса
        // прозрачна, и содержимое под ней — то, чем она отличается от сплошного фона
        // поперёк экрана. Высота полосы отдаётся списку внутрь (`contentPadding`), а не
        // снаружи: снаружи она обрезала бы прокрутку ровно так же, как отступ окна.
        LazyColumn(
            modifier = Modifier.weight(1f).padding(top = 16.dp),
            // Внутрь списка: поле экрана снизу и полоса навигации. Строки проходят под
            // полосой, а конец списка не залезает под неё — и не прячется за жестом.
            // Внутрь списка: поле экрана снизу и та часть полосы, под которую содержимому
            // ходить можно. В режиме кнопок эта часть нулевая — полосу уже занял отступ выше.
            contentPadding = PaddingValues(bottom = 24.dp + bottom.underBar),
        ) {
            if (!read) return@LazyColumn

            item { SectionTitle(words.customSection) }

            if (roleListCustomEmpty(state)) {
                item { EmptyCustomNote(words) }
            } else {
                itemsIndexed(state.custom, key = { _, it -> it.id.value }) { index, role ->
                    RoleRow(
                        role = role,
                        idle = role.id in state.idle,
                        changed = false,
                        editing = editing,
                        words = words,
                        onEdit = { onEdit(role) },
                        onDelete = { deleting = role },
                        onRevert = null,
                        onExplain = { explaining = role },
                    )
                    if (index < state.custom.lastIndex) {
                        HorizontalDivider(color = LocalMafiaColors.current.hairline)
                    }
                
                }
            }

            // **Скрытые роли уходят из «Встроенных» и появляются своим разделом — только
            // в правке.**
            //
            // Скрытие отвечает на «мы такими не играем»: клуб без ясновидящего листает его
            // мимо на каждом столе. Спрятанная роль поэтому и из библиотеки уходит с глаз —
            // иначе список не стал короче, а обзавёлся ещё одной пометкой.
            //
            // Раздел возвращается вместе с правкой, потому что вернуть роль иначе было бы
            // нечем: спрятать её ведущий может, а найти обратно — нет. Число в заголовке
            // отвечает на «а сколько я вообще спрятал» до того, как раздел развернётся.
            // **Порядок — по фракциям, а не по пробуждению.** Каталог отдаёт роли в порядке
            // ночи, и библиотека шла вперемешку: чёрная, красная, две чёрных. Читают её,
            // чтобы найти роль, а ищут по стороне — так же, как собирают стол, где роли
            // и стоят группами. Внутри фракции порядок остаётся ночным: он и есть очередь.
            val byFaction = compareBy<Role> { Faction.entries.indexOf(it.faction) }.thenBy { it.wakeOrder }
            val shown = state.builtIn.filter { it.id !in hidden }.sortedWith(byFaction)
            val tucked = state.builtIn.filter { it.id in hidden }.sortedWith(byFaction)

            item { SectionTitle(words.builtinSection) }
            itemsIndexed(shown, key = { _, it -> it.id.value }) { index, role ->
                val changed = role.id in state.overridden
                RoleRow(
                    role = role,
                    idle = false,
                    changed = changed,
                    editing = editing,
                    words = words,
                    onEdit = { onEdit(role) },
                    onDelete = null,
                    // Возврат стоит только у изменённой: у нетронутой возвращать нечего,
                    // и кнопка, ничего не делающая, врёт о состоянии роли.
                    onRevert = if (changed) ({ onRevert(role) }) else null,
                    onExplain = { explaining = role },
                    onHide = { onHiddenChange(role, true) },
                )
                if (index < shown.lastIndex) {
                    HorizontalDivider(color = LocalMafiaColors.current.hairline)
                }

            }

            if (editing && tucked.isNotEmpty()) {
                item { SectionTitle(String.format(words.hiddenSectionTemplate, tucked.size)) }
                item { HiddenNote(words) }
                itemsIndexed(tucked, key = { _, it -> "hidden-" + it.id.value }) { index, role ->
                    RoleRow(
                        role = role,
                        // Скрытая роль набрана инертным — тем же, чем набрана роль,
                        // отброшенная каталогом. Смысл один: за стол она не попадёт.
                        idle = true,
                        changed = role.id in state.overridden,
                        editing = editing,
                        words = words,
                        onEdit = { onEdit(role) },
                        onDelete = null,
                        onRevert = null,
                        onExplain = { explaining = role },
                        onShow = { onHiddenChange(role, false) },
                    )
                    if (index < tucked.lastIndex) {
                        HorizontalDivider(color = LocalMafiaColors.current.hairline)
                    }
                
                }
            }

            // Место под кнопкой: без него последняя строка списка уезжает под неё,
            // а прокрутить дальше нечего.
            item { Spacer(Modifier.height(MafiaFabSize.SIDE + MafiaFabSize.INSET)) }
        }
    }

        MafiaFab(
            label = words.createAction,
            onClick = onCreate,
            // Кнопка закреплена и под полосу не уходит: нажимать её пришлось бы сквозь
            // системный жест.
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(MafiaFabSize.INSET),
        )

        // **Справка — лист, а не экран.** Её открывают и закрывают подряд по нескольким
        // ролям («а этот что умеет? а этот?»), и экран на каждый такой вопрос стоил бы
        // ухода из списка и возврата в него. Тот же довод, которым доска ночи стала листом.
        deleting?.let { role ->
            DeleteRoleDialog(
                role = role,
                words = words,
                onConfirm = {
                    onDelete(role)
                    deleting = null
                },
                onDismiss = { deleting = null },
            )
        }

        explaining?.let { role ->
            RisingSheet(visible = true, onDismiss = { explaining = null }, hugContent = true) {
                RoleBrief(role, catalog, words)
            }
        }

    }
}

/**
 * Стоит ли на месте своих ролей заметка вместо списка.
 *
 * Два условия, и второе важнее: библиотека **прочитана** (встроенных два десятка, и пустой
 * их список значит «список ещё не пришёл»), а своих ролей в ней нет. Без первого условия
 * заметка мигала бы на первом кадре каждого открытия экрана — тот же дефект, от которого
 * клуб закрыт полем `loaded`.
 */
internal fun roleListCustomEmpty(state: RolesUiState): Boolean =
    state.builtIn.isNotEmpty() && state.custom.isEmpty()

/**
 * Есть ли в библиотеке хоть что-нибудь, что вид правки достанет.
 *
 * Своя роль получает «−», изменённая встроенная — «Вернуть исходную», **любая встроенная —
 * скрытие**. Последнее и сделало правку доступной в свежем приложении: до скрытия нетронутая
 * встроенная роль не получала в правке ничего, и «Править» на списке из одних встроенных
 * меняло бы только собственную подпись — врало бы о состоянии всего списка ровно так же,
 * как «Вернуть исходную» у нетронутой роли врёт о состоянии одной.
 *
 * Теперь достаёт: клуб, играющий без ясновидящего, прячет его первым же движением, и
 * своих ролей для этого заводить не нужно. Найдено приёмкой на телефоне — скрытие было
 * заведено и оказалось недостижимым.
 *
 * Пустой список встроенных значит «библиотека ещё не прочитана», и в нём правке снова
 * нечего делать: список, которого нет, не правят.
 */
internal fun roleListEditable(state: RolesUiState): Boolean =
    state.custom.isNotEmpty() || state.overridden.isNotEmpty() || state.builtIn.isNotEmpty()

/**
 * Какие знаки стоят справа в строке роли.
 *
 * В спокойном виде — никаких: строка показывает знак роли, название и то, что роль умеет.
 * «Править» в шапке достаёт «−» (удалить), и только его. У встроенной роли нет и его: удалить её нельзя ([[what-computes-what#The role catalogue]]),
 * и список говорит об этом раскладом,
 * а не отказом после нажатия.
 *
 * **Копии здесь нет.** «+» на строке значит «прибавить строку в этот список», но в библиотеке
 * ролей его читают и как «добавить роль за стол», а в правке он вырастает в колонку
 * одинаковых знаков. Копия ушла в карточку роли, где действие называют один раз
 * и словом.
 */
internal fun roleRowSigns(editing: Boolean, deletable: Boolean): List<RowSign> =
    if (editing && deletable) listOf(RowSign.REMOVE) else emptyList()

/**
 * Пустой блок своих ролей отвечает словами, а не пропадает.
 *
 * До сих пор его просто не было: заголовок «Твои роли» не печатался, и библиотека начиналась
 * со «Встроенных» — то есть на вопрос «а свои я вообще могу?» экран не отвечал ничего.
 * У клуба, статистики и архива пустые состояния нарисованы, и это то же самое место.
 *
 * Одно предложение, и в нём обе половины: **почему пусто** и **когда это чинят**. Второе
 * важнее первого — «пока ни одной» само по себе оставляет человека гадать, нужны ли свои
 * роли вообще (не нужны: за большинством столов хватает встроенных, и их можно править).
 * Восклицания нет и звать никуда не надо: кнопка стоит внизу экрана, под пальцем,
 * и указывать на неё стрелкой значило бы завести онбординг, который раздражает
 * со второго запуска.
 */
@Composable
private fun EmptyCustomNote(words: RoleWords) {
    Text(
        text = words.emptyCustomNote,
        style = MafiaType.body,
        color = LocalMafiaColors.current.textDim,
        modifier = Modifier.padding(bottom = 8.dp),
    )
}

/**
 * Строка роли: знак, название, вторая строка мелким и управление справа.
 *
 * **Роль открывается тапом по строке, а не кнопкой «Править».** Встроенные роли
 * правятся тоже, то есть «Править» стояло бы на каждой строке сразу — слово,
 * повторённое на каждой, перестаёт называть и начинает шуметь ([[signs-and-glyphs#Words name an action and a sign repeats it]]).
 *
 * **«Удалить» стало знаком, «Вернуть исходную» осталась словом.** Удаление есть почти
 * у каждой строки, возврат — только у изменённой встроенной роли, то есть у немногих строк
 * библиотеки. Слово там, где действие называют; знак там, где оно повторяется в каждой
 * строке. Оба приходят в строку только в виде правки: в спокойном виде строка носит одни
 * данные. Копия не приходит вовсе — она живёт в карточке роли.
 *
 * **Обе строки текста — в одну строку каждая.** Высота строки списка не должна зависеть от
 * того, сколько ширины у неё отобрало управление, иначе «Править» в шапке двигает весь список
 * под пальцем. Полное описание роли живёт в её форме, в одном тапе отсюда.
 */
@Composable
private fun RoleRow(
    role: Role,
    idle: Boolean,
    changed: Boolean,
    editing: Boolean,
    words: RoleWords,
    onEdit: () -> Unit,
    onDelete: (() -> Unit)?,
    onRevert: (() -> Unit)?,
    /** Рассказать, в чём суть роли для игрока. Есть у каждой строки и в любом виде. */
    onExplain: () -> Unit,
    /** Спрятать из состава стола. Только у встроенной и только в правке. */
    onHide: (() -> Unit)? = null,
    /** Вернуть в состав стола. Только у уже спрятанной. */
    onShow: (() -> Unit)? = null,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.heightIn(min = ListRow.FLOOR).clickable(onClick = onEdit, onClickLabel = words.editLabel),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Библиотека ролей — одна из трёх поверхностей, где знак роли вообще появляется
            // ([[signs-and-glyphs#Where a role sign may stand]]). Здесь его и учат: знаки всех ролей рядом, и правило «примитив плюс
            // модификатор» видно с одного взгляда, а не собирается по одной роли за партию.
            RoleGlyph(role = role, modifier = Modifier.padding(end = 12.dp))
            Column(modifier = Modifier.weight(1f)) {
                // **Женская форма стоит при имени, а не в перечислении способностей.**
                // В цепочке «чёрные · Воровка · блокировка» она читалась ещё одним умением
                // или вторым именем роли — заглавная в середине списка строчных как раз
                // и означает имя собственное. Здесь же она очевидно второе имя того же:
                // «Вор · Воровка», как «Александра · Саша» в клубе.
                Text(
                    text = roleTitle(role),
                    style = MafiaType.body,
                    color = if (idle) LocalMafiaColors.current.textInert else LocalMafiaColors.current.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = describe(role, words, factionWords(), changed),
                    style = MafiaType.micro,
                    color = LocalMafiaColors.current.textDim,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val signs = roleRowSigns(editing, deletable = onDelete != null)

            // **Справка стоит в спокойном виде, и это не отмена правила ([[signs-and-glyphs#Words name an action and a sign repeats it]]), а его граница.**
            // Из спокойной строки правило гонит управление — то, что меняет список.
            // «i» не меняет ничего, и убрать его в правку значило бы спрятать ответ
            // на «кто это вообще» за кнопкой «Править», то есть за словом про другое.
            if (!editing) {
                RowSignButton(
                    sign = RowSign.INFO,
                    label = String.format(words.explainLabelTemplate, role.name),
                    onClick = onExplain,
                )
            }

            onRevert?.takeIf { editing }?.let {
                MafiaOutlinedButton(text = words.revertAction, onClick = it, size = MafiaButtonSize.S)
            }
            if (editing) {
                // Знак один и тот же на два действия, и это верно: для ведущего оба —
                // «убрать отсюда». Различает их не рисунок, а раздел, в котором строка
                // стоит, и подпись для TalkBack, где действие названо словом.
                onDelete?.takeIf { RowSign.REMOVE in signs }?.let {
                    RowSignButton(sign = RowSign.REMOVE, label = String.format(words.deleteLabelTemplate, role.name), onClick = it)
                }
                onHide?.let {
                    RowSignButton(sign = RowSign.REMOVE, label = String.format(words.hideLabelTemplate, role.name), onClick = it)
                }
                onShow?.let {
                    RowSignButton(sign = RowSign.ADD, label = String.format(words.showLabelTemplate, role.name), onClick = it)
                }
            }
        }

        // Роль, отброшенную каталогом, список обязан показать с причиной: она не потеряна,
        // она не играет, и починка — одно поле в форме. У спрятанной причина написана
        // над разделом целиком, поэтому строке она не нужна.
        if (idle && onShow == null) {
            ReasonLine(String.format(words.idleReasonTemplate, role.id.value))
        }
    }
}

/**
 * Имя роли в строке списка: обе формы, если вторая заведена.
 *
 * Разделитель тот же « · », что во второй строке, и это не совпадение: строка списка целиком
 * читается перечислением, и второе имя — часть **первого** перечисления, а не второго.
 */
internal fun roleTitle(role: Role): String =
    listOfNotNull(role.name, role.nameFeminine).joinToString(" · ")

/**
 * Вторая строка роли: изменена ли она, фракция, что роль умеет.
 *
 * «Изменена» идёт первым словом, а не последним: у правленой встроенной роли всё
 * остальное в строке — уже поля ведущего, и читать их, не зная этого, значит читать
 * не ту роль.
 */
internal fun describe(role: Role, words: RoleWords, factionWords: FactionWords, changed: Boolean = false): String = listOfNotNull(
    words.changedMarker.takeIf { changed },
    // Тот же словарь, что у состава стола и у редактора роли, только строчными: строка идёт
    // перечислением, и заглавная в её середине читалась бы именем собственным. Третья копия
    // стояла здесь и была больна тем же: «красная / чёрная / нейтрал».
    //
    // The mid-sentence form, not `factionLabel(...).lowercase()` (Task 19, Stage 3):
    // lowering a word is a Russian assumption, and English keeps a faction's name capitalised
    // mid-sentence.
    factionLabelMidSentence(role.faction, factionWords),
    role.abilities.takeIf { it.isNotEmpty() }?.joinToString(" · ") { actionLabel(it.action, words) },
    passiveLabel(role.passive, words, factionWords),
).joinToString(" · ")

internal fun actionLabel(action: ActionKind, words: RoleWords): String = when (action) {
    ActionKind.BLOCK -> words.actionBlock
    ActionKind.CHECK -> words.actionCheck
    ActionKind.PROTECT_NIGHT -> words.actionProtectNight
    ActionKind.PROTECT_VOTE -> words.actionProtectVote
    ActionKind.ATTACK -> words.actionAttack
}

/**
 * Особенность роли словами.
 *
 * **Маскировка названа тем самым словом, которое ведущий увидит на проверке**, а не цветом:
 * `factionVerdict` — один словарь на всё приложение ([[how-the-words-are-chosen#One fact has one name, and a verdict is not a colour]]). Пока здесь стояло «проверяется как
 * красный», список ролей учил ведущего одному имени факта, а мастер ночи показывал другое —
 * и сверять их приходилось в час ночи.
 */
internal fun passiveLabel(passive: Passive, words: RoleWords, factionWords: FactionWords): String? = when (passive) {
    Passive.NONE -> null
    Passive.SURVIVES_FIRST_ATTACK -> words.passiveSurvives
    Passive.IMMUNE_TO_BLOCK -> words.passiveImmuneBlock
    Passive.SHOWS_AS_RED -> String.format(words.passiveShowsTemplate, factionVerdict(Faction.RED, factionWords))
    Passive.SHOWS_AS_BLACK -> String.format(words.passiveShowsTemplate, factionVerdict(Faction.BLACK, factionWords))
    Passive.DOUBLE_VOTE -> words.passiveDoubleVote
}

/**
 * Что значит «скрытая» — одной строкой над разделом, а не у каждой строки.
 *
 * Слово само по себе двусмысленно: спрятана она от кого — от ведущего или от стола? Ответ
 * нужен один раз, и стоять он должен там, где раздел начинается, а не повторяться пятнадцать
 * раз мелким под каждой ролью.
 */
@Composable
private fun HiddenNote(words: RoleWords) {
    Text(
        text = words.hiddenNote,
        style = MafiaType.micro,
        color = LocalMafiaColors.current.textInert,
        modifier = Modifier.padding(bottom = 8.dp),
    )
}

/**
 * Суть роли для игрока — та же тройка, что печатается на карточке показа.
 *
 * **Своих слов у листа нет ни одного.** Текст берётся у `roleBriefing`, то есть у того же
 * словаря, который игрок прочтёт, когда карточку ему передадут. Второй текст про ту же роль
 * разошёлся бы с первым молча — и разошёлся бы именно там, где ведущий пересказывает роль
 * игроку по памяти о прочитанном здесь.
 *
 * Обращение поэтому на «ты» и во втором лице: это текст **для игрока**, и ведущий читает
 * его тем же, кем прочтёт игрок. Строка «Знай» набрана приглушённо — она про то, что о тебе
 * узнают другие, а не про то, что делаешь ты.
 *
 * `catalog` называет и того, кого ищет чужая проверка (у дона — шерифа): без него дон читался
 * бы «Узнаёшь, sheriff ли он.» на русском телефоне (Task 19, Stage 2 repair).
 */
@Composable
private fun RoleBrief(role: Role, catalog: RoleCatalog, words: RoleWords) {
    val colors = LocalMafiaColors.current
    val factionWords = factionWords()
    val briefing = roleBriefing(role, catalog, abilityWords(), factionWords)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .padding(bottom = 32.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoleGlyph(role = role, size = 32.dp, modifier = Modifier.padding(end = 12.dp))
            Column {
                Text(text = roleTitle(role), style = MafiaType.question, color = colors.text)
                Text(
                    text = factionLabel(role.faction, factionWords),
                    style = MafiaType.micro,
                    color = markColor(role.faction, colors),
                )
            }
        }

        BriefSection(words.briefTonightLabel, briefing.tonight, colors.text)
        briefing.extra?.let { BriefSection(words.briefExtraLabel, it, colors.text) }
        BriefSection(words.briefKnowLabel, briefing.know, colors.textDim)
    }
}

/** Раздел справки: заголовок строкой, текст под ним — как на карточке показа. */
@Composable
private fun BriefSection(label: String, text: String, color: Color) {
    Column(modifier = Modifier.fillMaxWidth().padding(top = 20.dp)) {
        Text(text = label.uppercase(), style = MafiaType.micro, color = LocalMafiaColors.current.textDim)
        Text(text = text, style = MafiaType.body, color = color, modifier = Modifier.padding(top = 4.dp))
    }
}

/**
 * Спросить перед удалением своей роли.
 *
 * **Единственное необратимое действие экрана.** Клуб и архив за то же спрашивают диалогом:
 * три списка, одно действие, один ответ приложения —
 * все три спрашивают диалогом одного рода ([[what-computes-what#The role catalogue]]).
 *
 * **Про состав стола диалог молчит, и это не забывчивость.** Макет просил назвать, стоит ли
 * роль в собранном сегодня столе, — но стол собирается на другом экране и живёт своей моделью,
 * которой у библиотеки нет. Сказать «она в составе» приложение отсюда не может, а сказать
 * наугад — хуже, чем не сказать: ведущий поверит.
 *
 * Зато сказано то, что известно точно: сыгранные партии роль сохранят. Это снимает главный
 * страх — что удаление перепишет историю, — и это правда: партии хранят собственную копию роли.
 */
@Composable
private fun DeleteRoleDialog(role: Role, words: RoleWords, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(words.deleteDialogTitle) },
        text = {
            Column {
                Text(
                    text = roleTitle(role),
                    style = MafiaType.body,
                    color = LocalMafiaColors.current.text,
                )
                Text(
                    text = words.deleteDialogWarning,
                    style = MafiaType.micro,
                    color = LocalMafiaColors.current.warn,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        },
        confirmButton = { MafiaButton(text = words.deleteConfirmAction, onClick = onConfirm, size = MafiaButtonSize.S) },
        // `settings_cancel` — borrowed from `settings/`, where it was first written
        // (Task 19, Stage 3): the same word, the same dialog-cancel role.
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.settings_cancel)) } },
    )
}
