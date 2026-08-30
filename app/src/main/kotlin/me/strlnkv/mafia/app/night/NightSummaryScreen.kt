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
import me.strlnkv.mafia.app.common.SeatNames
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaMotionSteps
import me.strlnkv.mafia.app.theme.MafiaSpring
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.data.Gender
import me.strlnkv.mafia.engine.NightAction
import me.strlnkv.mafia.engine.NightOutcome
import me.strlnkv.mafia.engine.PlayerState
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.SeatNo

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
    names: SeatNames,
    catalog: RoleCatalog,
    /** Род по местам — им согласуются роли и глаголы разбора (`gendersBySeat`). */
    genders: Map<SeatNo, Gender>,
    onCancel: () -> Unit,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sections = remember(outcome, actions, players, names, genders) {
        buildSections(outcome, actions, players, catalog, names, genders)
    }

    Column(modifier = modifier.fillMaxSize()) {
        RolesOpenBand()

        Column(modifier = Modifier.fillMaxSize().padding(24.dp)) {
            Text(text = "Разбор ночи · Ночь $night", style = MafiaType.cue, color = LocalMafiaColors.current.text)

            LazyColumn(modifier = Modifier.weight(1f).padding(top = 16.dp)) {
                if (sections.isEmpty()) {
                    item { Text("Эта ночь прошла тихо", style = MafiaType.body, color = LocalMafiaColors.current.textDim) }
                }
                itemsIndexed(sections) { index, section ->
                    AnimatedSection(section = section, delayMillis = index * 40)
                }
            }

            Row(modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
                OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) {
                    Text("отменить сведение", style = MafiaType.label)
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
        enter = fadeIn(MafiaSpring.DEFAULT_EFFECTS.spec()) +
            slideInVertically(MafiaSpring.DEFAULT_EFFECTS.spec()) { it / MafiaMotionSteps.DEBRIEF_RISE },
    ) {
        Column(modifier = Modifier.padding(bottom = 20.dp)) {
            Text(text = section.title, style = MafiaType.label, color = LocalMafiaColors.current.textDim)
            section.lines.forEach { line ->
                Text(text = line, style = MafiaType.body, color = LocalMafiaColors.current.text, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}
