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
import androidx.compose.material3.Button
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.common.ListRow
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
 */
@Composable
fun RoleListScreen(
    state: RolesUiState,
    onCreate: () -> Unit,
    onEdit: (Role) -> Unit,
    onDuplicate: (Role) -> Unit,
    onDelete: (Role) -> Unit,
    onRevert: (Role) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Роли правят реже, чем клуб, а читают их здесь всегда: библиотека — единственная
    // поверхность, где шестнадцать знаков стоят рядом и правило «примитив плюс модификатор»
    // видно целиком. Поэтому список этот из тех, что читают чаще, чем правят, и управление
    // в нём приходит по зову.
    var editing by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize().padding(24.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Роли",
                style = MafiaType.cue,
                color = LocalMafiaColors.current.text,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { editing = !editing }) {
                Text(
                    text = ListRow.modeLabel(editing),
                    style = MafiaType.body,
                    color = LocalMafiaColors.current.text,
                )
            }
        }

        Button(
            onClick = onCreate,
            modifier = Modifier.padding(top = 24.dp),
        ) { Text("Завести роль") }

        state.error?.let { message ->
            ReasonLine(message)
        }

        LazyColumn(modifier = Modifier.padding(top = 16.dp)) {
            if (state.custom.isNotEmpty()) {
                item { SectionTitle("Твои роли") }
                items(state.custom, key = { it.id.value }) { role ->
                    RoleRow(
                        role = role,
                        idle = role.id in state.idle,
                        changed = false,
                        editing = editing,
                        onEdit = { onEdit(role) },
                        onDuplicate = { onDuplicate(role) },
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
                    onDuplicate = { onDuplicate(role) },
                    onDelete = null,
                    // Возврат стоит только у изменённой: у нетронутой возвращать нечего,
                    // и кнопка, ничего не делающая, врёт о состоянии роли.
                    onRevert = if (changed) ({ onRevert(role) }) else null,
                )
                HorizontalDivider(color = LocalMafiaColors.current.hairline)
            }
        }
    }
}

/**
 * Какие знаки стоят справа в строке роли.
 *
 * В спокойном виде — никаких: строка показывает знак роли, название и то, что роль умеет.
 * «Править» в шапке достаёт «+» (копия) и «−» (удалить). Оба знака говорят про библиотеку:
 * один прибавляет в неё строку, другой убирает. У встроенной роли «−» нет вовсе — §8 обещает,
 * что удалить её нельзя, и список говорит об этом раскладом, а не отказом после нажатия.
 */
internal fun roleRowSigns(editing: Boolean, deletable: Boolean): List<RowSign> = when {
    !editing -> emptyList()
    deletable -> listOf(RowSign.ADD, RowSign.REMOVE)
    else -> listOf(RowSign.ADD)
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
 * **«Копия» и «Удалить» стали знаками, «Вернуть исходную» осталась словом.** Первые два
 * действия есть у каждой строки, третье — только у изменённой встроенной роли, то есть
 * у одной-двух за всю библиотеку. Слово там, где действие называют; знак там, где оно
 * повторяется в каждой строке. Все три приходят в строку только в виде правки: в спокойном
 * виде строка носит одни данные.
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
    onDuplicate: () -> Unit,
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
                Text(
                    text = role.name,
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
            onRevert?.takeIf { editing }?.let { TextButton(onClick = it) { Text("Вернуть исходную") } }
            if (RowSign.ADD in signs) {
                RowSignButton(sign = RowSign.ADD, label = "Копия роли: ${role.name}", onClick = onDuplicate)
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
 * Вторая строка роли: изменена ли она, фракция, вторая форма имени, что роль умеет.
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
    role.nameFeminine,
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
