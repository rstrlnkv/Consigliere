package me.strlnkv.mafia.app.night

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import me.strlnkv.mafia.app.theme.MafiaColors
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.engine.ActionKind
import me.strlnkv.mafia.engine.NightAction
import me.strlnkv.mafia.engine.NightOutcome
import me.strlnkv.mafia.engine.PlayerState
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.SeatNo

private data class Section(val title: String, val lines: List<String>)

/**
 * Разбор ночи — полный, а не только список погибших (вопрос 7 брейнсторма). Пустые
 * разделы не печатаются вовсе: тихая ночь должна выглядеть тихой, а не строкой из
 * шести «нет» (Task 11). Постоянная полоса «роли открыты» — как у доски, той же причине
 * (спека §8б): это тоже экран, где видно всё, и тоже только для ведущего.
 *
 * Единственный экран, заслуживший настоящее движение (спека §5): секции въезжают
 * с шагом 40 мс по 160 мс каждая, в порядке чтения — ведущий читает смерти,
 * пока остальное ещё прибывает.
 */
@Composable
fun NightSummaryScreen(
    night: Int,
    outcome: NightOutcome,
    actions: List<NightAction>,
    players: List<PlayerState>,
    catalog: RoleCatalog,
    onCancel: () -> Unit,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sections = remember(outcome, actions, players) { buildSections(outcome, actions, players, catalog) }

    Column(modifier = modifier.fillMaxSize()) {
        RolesOpenBand()

        Column(modifier = Modifier.fillMaxSize().padding(24.dp)) {
            Text(text = "Разбор ночи · Ночь $night", style = MafiaType.cue, color = MafiaColors.text)

            LazyColumn(modifier = Modifier.weight(1f).padding(top = 16.dp)) {
                if (sections.isEmpty()) {
                    item { Text("Эта ночь прошла тихо", style = MafiaType.body, color = MafiaColors.textDim) }
                }
                itemsIndexed(sections) { index, section ->
                    AnimatedSection(section = section, delayMillis = index * 40)
                }
            }

            Row(modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
                OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) {
                    Text("отменить сведение ночи $night", style = MafiaType.label)
                }
                Spacer(Modifier.width(12.dp))
                Button(onClick = onContinue, modifier = Modifier.weight(1f).height(56.dp)) { Text("Дальше") }
            }
        }
    }
}

@Composable
private fun AnimatedSection(section: Section, delayMillis: Int) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(delayMillis.toLong())
        visible = true
    }
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(160)) + slideInVertically(tween(160)) { fullHeight -> fullHeight / 40 },
    ) {
        Column(modifier = Modifier.padding(bottom = 20.dp)) {
            Text(text = section.title, style = MafiaType.label, color = MafiaColors.textDim)
            section.lines.forEach { line ->
                Text(text = line, style = MafiaType.body, color = MafiaColors.text, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

private fun buildSections(
    outcome: NightOutcome,
    actions: List<NightAction>,
    players: List<PlayerState>,
    catalog: RoleCatalog,
): List<Section> {
    fun name(seat: SeatNo): String = players.firstOrNull { it.seat == seat }?.name.orEmpty()
    fun roleNameOf(seat: SeatNo): String =
        players.firstOrNull { it.seat == seat }?.roleId?.let { catalog.role(it).name } ?: "?"

    /** Кто подал заявку данного действия на эту цель — блокировки и защита голосования
     * несут только цель в `NightOutcome`, актора для них приходится искать в самих заявках. */
    fun actorFor(action: ActionKind, target: SeatNo): SeatNo? =
        actions.firstOrNull { a ->
            a.target == target && catalog.role(a.roleId).abilities[a.abilityIndex].action == action
        }?.actorSeat

    val sections = mutableListOf<Section>()

    if (outcome.deaths.isNotEmpty()) {
        sections += Section(
            "Погибшие",
            outcome.deaths.map { death ->
                val by = death.by?.let { " — от руки места ${it.value}" } ?: ""
                "Погиб игрок ${death.seat.value} — ${name(death.seat)}$by"
            },
        )
    }

    if (outcome.checks.isNotEmpty()) {
        sections += Section(
            "Проверки",
            outcome.checks.map { check ->
                "${roleNameOf(check.checkerSeat)} проверял ${check.target.value} — ${revealedText(check.revealed, catalog)}"
            },
        )
    }

    if (outcome.absorbed.isNotEmpty()) {
        sections += Section(
            "Поглощённые атаки",
            outcome.absorbed.map { a -> "${roleNameOf(a.by)} закрыл ${a.target.value}" },
        )
    }

    if (outcome.blocked.isNotEmpty()) {
        sections += Section(
            "Блокировки",
            outcome.blocked.sortedBy { it.value }.map { target ->
                val actor = actorFor(ActionKind.BLOCK, target)
                val who = actor?.let { roleNameOf(it) } ?: "Кто-то"
                "$who ходила к ${target.value}"
            },
        )
    }

    if (outcome.immortalitySpent.isNotEmpty()) {
        sections += Section(
            "Потраченное бессмертие",
            outcome.immortalitySpent.sortedBy { it.value }.map { seat -> "У ${seat.value} сгорело бессмертие" },
        )
    }

    if (outcome.voteProtected.isNotEmpty()) {
        sections += Section(
            "Защита от изгнания",
            outcome.voteProtected.sortedBy { it.value }.map { target ->
                val actor = actorFor(ActionKind.PROTECT_VOTE, target)
                val who = actor?.let { roleNameOf(it) } ?: "Кто-то"
                "$who прикрыл ${target.value} на завтра"
            },
        )
    }

    return sections
}
