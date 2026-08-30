package me.strlnkv.mafia.app.roles

import androidx.compose.foundation.background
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.common.RoleGlyph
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
 * и удаляют, встроенную только копируют. §8 обещает, что подменить встроенную роль
 * нельзя, и список говорит об этом раскладом, а не отказом после нажатия.
 */
@Composable
fun RoleListScreen(
    state: RolesUiState,
    onCreate: () -> Unit,
    onEdit: (Role) -> Unit,
    onDuplicate: (Role) -> Unit,
    onDelete: (Role) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize().padding(24.dp)) {
        Text(text = "Роли", style = MafiaType.cue, color = LocalMafiaColors.current.text)

        Button(
            onClick = onCreate,
            modifier = Modifier.padding(top = 24.dp),
        ) { Text("Завести роль") }

        state.error?.let { message ->
            ReasonLine(message)
        }

        LazyColumn(modifier = Modifier.padding(top = 16.dp)) {
            if (state.custom.isNotEmpty()) {
                item { SectionTitle("Ваши роли") }
                items(state.custom, key = { it.id.value }) { role ->
                    RoleRow(
                        role = role,
                        idle = role.id in state.idle,
                        onEdit = { onEdit(role) },
                        onDuplicate = { onDuplicate(role) },
                        onDelete = { onDelete(role) },
                    )
                    HorizontalDivider(color = LocalMafiaColors.current.hairline)
                }
            }

            item { SectionTitle("Встроенные") }
            items(state.builtIn, key = { it.id.value }) { role ->
                RoleRow(
                    role = role,
                    idle = false,
                    onEdit = null,
                    onDuplicate = { onDuplicate(role) },
                    onDelete = null,
                )
                HorizontalDivider(color = LocalMafiaColors.current.hairline)
            }
        }
    }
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

@Composable
private fun RoleRow(
    role: Role,
    idle: Boolean,
    onEdit: (() -> Unit)?,
    onDuplicate: () -> Unit,
    onDelete: (() -> Unit)?,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Библиотека ролей — одна из трёх поверхностей, где знак роли вообще появляется
            // (§5). Здесь его и учат: шестнадцать знаков рядом, и правило «примитив плюс
            // модификатор» видно с одного взгляда, а не собирается по одной роли за партию.
            RoleGlyph(role = role, modifier = Modifier.padding(end = 12.dp))
            Column(modifier = Modifier.weight(1f).heightIn(min = 44.dp)) {
                Text(
                    text = role.name,
                    style = MafiaType.body,
                    color = if (idle) LocalMafiaColors.current.textInert else LocalMafiaColors.current.text,
                )
                Text(
                    text = describe(role),
                    style = MafiaType.micro,
                    color = LocalMafiaColors.current.textDim,
                )
            }
            onEdit?.let { TextButton(onClick = it) { Text("Править") } }
            TextButton(onClick = onDuplicate) { Text("Копия") }
            onDelete?.let { TextButton(onClick = it) { Text("Удалить") } }
        }

        // Роль, отброшенную каталогом, список обязан показать с причиной: она не потеряна,
        // она не играет, и починка — одно поле в форме.
        if (idle) {
            ReasonLine(
                "Служебное имя «${role.id.value}» занято встроенной ролью — за стол эта роль " +
                    "не попадёт. Откройте её и дайте другое.",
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

/** Вторая строка роли: фракция, вторая форма имени, что роль умеет. */
internal fun describe(role: Role): String = listOfNotNull(
    factionLabel(role.faction),
    role.nameFeminine,
    role.abilities.takeIf { it.isNotEmpty() }?.joinToString(" · ") { actionLabel(it.action) },
    passiveLabel(role.passive),
).joinToString(" · ")

internal fun factionLabel(faction: Faction): String = when (faction) {
    Faction.RED -> "красная"
    Faction.BLACK -> "чёрная"
    Faction.NEUTRAL -> "нейтрал"
}

internal fun actionLabel(action: ActionKind): String = when (action) {
    ActionKind.BLOCK -> "блокировка"
    ActionKind.CHECK -> "проверка"
    ActionKind.PROTECT_NIGHT -> "защита ночью"
    ActionKind.PROTECT_VOTE -> "защита от изгнания"
    ActionKind.ATTACK -> "выстрел"
}

internal fun passiveLabel(passive: Passive): String? = when (passive) {
    Passive.NONE -> null
    Passive.SURVIVES_FIRST_ATTACK -> "переживает первый выстрел"
    Passive.IMMUNE_TO_BLOCK -> "не блокируется"
    Passive.SHOWS_AS_RED -> "проверяется как красный"
    Passive.SHOWS_AS_BLACK -> "проверяется как чёрный"
    Passive.DOUBLE_VOTE -> "два голоса"
}
