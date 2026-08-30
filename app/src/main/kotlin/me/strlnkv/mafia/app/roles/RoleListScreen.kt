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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.common.ListModeButton
import me.strlnkv.mafia.app.common.ListRow
import me.strlnkv.mafia.app.common.MafiaButton
import me.strlnkv.mafia.app.common.MafiaButtonSize
import me.strlnkv.mafia.app.common.MafiaOutlinedButton
import me.strlnkv.mafia.app.common.RoleGlyph
import me.strlnkv.mafia.app.common.RowSign
import me.strlnkv.mafia.app.common.RowSignButton
import me.strlnkv.mafia.app.common.factionLabel
import me.strlnkv.mafia.app.night.factionVerdict
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.engine.ActionKind
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.Passive
import me.strlnkv.mafia.engine.Role

/**
 * Библиотека ролей: сначала заведённые ведущим, потом встроенные.
 *
 * Разделены не по алфавиту, а по тому, что с ними можно сделать: свою роль правят
 * и удаляют, встроенную правят и возвращают. §8 обещает, что встроенную роль нельзя
 * удалить, и список говорит об этом раскладом, а не отказом после нажатия: у встроенной
 * нет знака «−», а у изменённой рядом стоит «Вернуть исходную».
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
    state: RolesUiState,
    onCreate: () -> Unit,
    onEdit: (Role) -> Unit,
    onDelete: (Role) -> Unit,
    onRevert: (Role) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Роли правят реже, чем клуб, а читают их здесь всегда: библиотека — единственная
    // поверхность, где шестнадцать знаков стоят рядом и правило «примитив плюс модификатор»
    // видно целиком. Поэтому список этот из тех, что читают чаще, чем правят, и управление
    // в нём приходит по зову.
    var editRequested by remember { mutableStateOf(false) }

    // Вид правки существует, только пока в нём есть содержание. Удалили последнюю свою роль
    // прямо в этом виде — переключатель уходит вместе со знаками, и флаг не может застрять
    // включённым в списке, где он ничего не показывает.
    val editable = roleListEditable(state)
    val editing = editRequested && editable

    Column(modifier = modifier.fillMaxSize().padding(24.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Роли",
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

        LazyColumn(modifier = Modifier.weight(1f).padding(top = 16.dp)) {
            if (!read) return@LazyColumn

            item { SectionTitle("Твои роли") }

            if (roleListCustomEmpty(state)) {
                item { EmptyCustomNote() }
            } else {
                items(state.custom, key = { it.id.value }) { role ->
                    RoleRow(
                        role = role,
                        idle = role.id in state.idle,
                        changed = false,
                        editing = editing,
                        onEdit = { onEdit(role) },
                        onDelete = { onDelete(role) },
                        onRevert = null,
                    )
                    HorizontalDivider(color = LocalMafiaColors.current.hairline)
                }
            }

            item { SectionTitle("Встроенные") }
            items(state.builtIn, key = { it.id.value }) { role ->
                val changed = role.id in state.overridden
                RoleRow(
                    role = role,
                    idle = false,
                    changed = changed,
                    editing = editing,
                    onEdit = { onEdit(role) },
                    onDelete = null,
                    // Возврат стоит только у изменённой: у нетронутой возвращать нечего,
                    // и кнопка, ничего не делающая, врёт о состоянии роли.
                    onRevert = if (changed) ({ onRevert(role) }) else null,
                )
                HorizontalDivider(color = LocalMafiaColors.current.hairline)
            }
        }

        // **Действие стоит внизу, под списком, а не под заголовком.** Телефон держат одной
        // рукой, и низ экрана — это то, докуда достаёт большой палец; верх приходится
        // доставать второй рукой или перехватом. Заведение роли случается раз в жизни стола,
        // но раз в жизни стола случается и «Добавить игрока» в клубе, а он внизу.
        //
        // Плавающей кнопкой это не сделано намеренно: §4 отпускает FAB **один на всё
        // приложение**, и он в клубе (`ButtonRegistryTest`). Правило про количество,
        // а не про стиль, и менять его ради второго экрана — решение владельца, а не правки
        // про досягаемость. Обычная залитая во всю ширину достаёт большим пальцем ровно
        // так же и вдобавок называет действие словом.
        //
        // Список выше держит `weight(1f)`: без него кнопка ушла бы за нижний край на
        // библиотеке, доросшей до прокрутки, — то есть ровно там, где она нужнее всего.
        // **Контурная, а не залитая, и это замер света, а не вкус.** Залитая она занимала
        // 379.8 × 56.1 dp сплошного костяного — 21 307 dp², то есть 5.35 п.п. светимости
        // экрана из 7.29. Библиотека ролей от этого становилась **самым светлым экраном
        // приложения**, ярче любого ночного, — ради действия, которое, как сказано выше,
        // случается раз в жизни стола. Тот же довод §4 уже применила к архиву: у экрана-списка
        // главного действия может не быть вовсе, и ноль честнее выдуманного главного.
        //
        // Досягаемость при этом не меняется ни на dp: та же ширина, то же место, тот же кегль.
        MafiaOutlinedButton(
            text = "Завести роль",
            onClick = onCreate,
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
        )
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
 * Заметка на месте пустого блока своих ролей.
 *
 * **Одно предложение, и в нём обе половины:** почему пусто и когда это чинят. Вторая важнее
 * первой — «пока ни одной» само по себе оставляет человека гадать, нужны ли свои роли вообще
 * (не нужны: за большинством столов хватает встроенных, и их тоже можно править).
 *
 * Ни восклицания, ни зова: кнопка «Завести роль» стоит внизу экрана, под пальцем, и
 * стрелка к ней была бы онбордингом, который раздражает со второго запуска.
 */
internal const val EMPTY_CUSTOM_NOTE =
    "Пока ни одной: заведи свою, если за твоим столом играют роль, которой нет среди встроенных."

/**
 * Есть ли в библиотеке хоть что-нибудь, что вид правки достанет.
 *
 * Своя роль получает «−», изменённая встроенная — «Вернуть исходную». Нетронутая встроенная
 * не получает ничего: удалить её нельзя (§8), а возвращать нечего. Значит в свежем приложении,
 * где своих ролей ещё нет, «Править» меняло бы **только собственную подпись** — и врало бы
 * о состоянии всего списка ровно так же, как «Вернуть исходную» у нетронутой роли врёт
 * о состоянии одной.
 *
 * Правило то же, этажом выше. Нашла его приёмка: копия ушла в карточку, и режим правки
 * остался без содержания.
 */
internal fun roleListEditable(state: RolesUiState): Boolean =
    state.custom.isNotEmpty() || state.overridden.isNotEmpty()

/**
 * Какие знаки стоят справа в строке роли.
 *
 * В спокойном виде — никаких: строка показывает знак роли, название и то, что роль умеет.
 * «Править» в шапке достаёт «−» (удалить), и только его. У встроенной роли нет и его — §8
 * обещает, что удалить её нельзя, и список говорит об этом раскладом, а не отказом после
 * нажатия.
 *
 * **Копии здесь нет.** «+» на строке значит «прибавить строку в этот список», но в библиотеке
 * ролей его читают и как «добавить роль за стол», а в правке он вырастает в колонку из
 * двадцати одинаковых знаков. Копия ушла в карточку роли, где действие называют один раз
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
private fun EmptyCustomNote() {
    Text(
        text = EMPTY_CUSTOM_NOTE,
        style = MafiaType.body,
        color = LocalMafiaColors.current.textDim,
        modifier = Modifier.padding(bottom = 8.dp),
    )
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MafiaType.label,
        color = LocalMafiaColors.current.textDim,
        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
    )
}

/**
 * Строка роли: знак, название, вторая строка мелким и управление справа.
 *
 * **Роль открывается тапом по строке, а не кнопкой «Править».** Встроенные роли теперь
 * правятся тоже, то есть «Править» стояло бы на всех двадцати строках сразу — слово,
 * повторённое двадцать раз, перестаёт называть и начинает шуметь (§5).
 *
 * **«Удалить» стало знаком, «Вернуть исходную» осталась словом.** Удаление есть почти
 * у каждой строки, возврат — только у изменённой встроенной роли, то есть у одной-двух за
 * всю библиотеку. Слово там, где действие называют; знак там, где оно повторяется в каждой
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
    onEdit: () -> Unit,
    onDelete: (() -> Unit)?,
    onRevert: (() -> Unit)?,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.heightIn(min = ListRow.FLOOR).clickable(onClick = onEdit, onClickLabel = "Править роль"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Библиотека ролей — одна из трёх поверхностей, где знак роли вообще появляется
            // (§5). Здесь его и учат: шестнадцать знаков рядом, и правило «примитив плюс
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
                    text = describe(role, changed),
                    style = MafiaType.micro,
                    color = LocalMafiaColors.current.textDim,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val signs = roleRowSigns(editing, deletable = onDelete != null)
            onRevert?.takeIf { editing }?.let {
                MafiaOutlinedButton(text = "Вернуть исходную", onClick = it, size = MafiaButtonSize.S)
            }
            if (RowSign.REMOVE in signs) {
                onDelete?.let {
                    RowSignButton(sign = RowSign.REMOVE, label = "Удалить роль: ${role.name}", onClick = it)
                }
            }
        }

        // Роль, отброшенную каталогом, список обязан показать с причиной: она не потеряна,
        // она не играет, и починка — одно поле в форме.
        if (idle) {
            ReasonLine(
                "Служебное имя «${role.id.value}» занято встроенной ролью: за стол эта роль " +
                    "не попадёт. Открой её и дай другое.",
            )
        }
    }
}

/** Причина идёт обычным текстом с левой линейкой — так же, как на настройке стола. */
@Composable
private fun ReasonLine(text: String) {
    Row(modifier = Modifier.padding(vertical = 4.dp)) {
        Box(modifier = Modifier.width(3.dp).height(20.dp).background(LocalMafiaColors.current.border))
        Spacer(Modifier.width(8.dp))
        Text(text = text, style = MafiaType.body, color = LocalMafiaColors.current.text)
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
internal fun describe(role: Role, changed: Boolean = false): String = listOfNotNull(
    "изменена".takeIf { changed },
    // Тот же словарь, что у состава стола и у редактора роли, только строчными: строка идёт
    // перечислением, и заглавная в её середине читалась бы именем собственным. Третья копия
    // стояла здесь и была больна тем же: «красная / чёрная / нейтрал».
    factionLabel(role.faction).lowercase(),
    role.abilities.takeIf { it.isNotEmpty() }?.joinToString(" · ") { actionLabel(it.action) },
    passiveLabel(role.passive),
).joinToString(" · ")

internal fun actionLabel(action: ActionKind): String = when (action) {
    ActionKind.BLOCK -> "блокировка"
    ActionKind.CHECK -> "проверка"
    ActionKind.PROTECT_NIGHT -> "защита ночью"
    ActionKind.PROTECT_VOTE -> "защита от изгнания"
    ActionKind.ATTACK -> "выстрел"
}

/**
 * Особенность роли словами.
 *
 * **Маскировка названа тем самым словом, которое ведущий увидит на проверке**, а не цветом:
 * `factionVerdict` — один словарь на всё приложение (§8). Пока здесь стояло «проверяется как
 * красный», список ролей учил ведущего одному имени факта, а мастер ночи показывал другое —
 * и сверять их приходилось в час ночи.
 */
internal fun passiveLabel(passive: Passive): String? = when (passive) {
    Passive.NONE -> null
    Passive.SURVIVES_FIRST_ATTACK -> "переживает первый выстрел"
    Passive.IMMUNE_TO_BLOCK -> "не блокируется"
    Passive.SHOWS_AS_RED -> "проверка покажет «${factionVerdict(Faction.RED)}»"
    Passive.SHOWS_AS_BLACK -> "проверка покажет «${factionVerdict(Faction.BLACK)}»"
    Passive.DOUBLE_VOTE -> "два голоса"
}
