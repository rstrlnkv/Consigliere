package me.strlnkv.mafia.app.debug

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import me.strlnkv.mafia.app.DebugRequest
import me.strlnkv.mafia.app.MainActivity
import me.strlnkv.mafia.app.R
import me.strlnkv.mafia.app.SCREEN_NAMES
import me.strlnkv.mafia.app.Screen
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaTheme
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.data.MafiaData
import me.strlnkv.mafia.app.settings.SettingsActivity
import me.strlnkv.mafia.app.settings.AboutActivity
import me.strlnkv.mafia.app.settings.RulesActivity
import me.strlnkv.mafia.app.club.ClubActivity
import me.strlnkv.mafia.app.stats.StatsActivity
import me.strlnkv.mafia.app.archive.ArchiveActivity
import me.strlnkv.mafia.app.roles.RolesActivity

/**
 * Экран «Отладка» — только в debug-сборке. Случайные игроки и партии в ту же базу, что
 * у приложения, и переход на любой экран: главная активность получает просьбу
 * (`DebugRequest`) и открывает экран теми же моделями, что и в живом проходе.
 */
class DebugActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )
        val data = MafiaData.create(applicationContext)
        setContent {
            MafiaTheme {
                DebugScreen(data)
            }
        }
    }
}

private data class ScreenDoor(val screen: Screen, val titleRes: Int, val until: RandomData.Until? = null)

private val DOORS = listOf(
    ScreenDoor(Screen.Main, R.string.debug_door_main),
    ScreenDoor(Screen.Seating, R.string.debug_door_seating),
    ScreenDoor(Screen.TableSetup, R.string.debug_door_table_setup),
    ScreenDoor(Screen.Dealing, R.string.debug_door_dealing),
    ScreenDoor(Screen.Night, R.string.debug_door_night, RandomData.Until.NIGHT),
    ScreenDoor(Screen.NightSummary, R.string.debug_door_night_summary, RandomData.Until.DEBRIEF),
    ScreenDoor(Screen.Vote, R.string.debug_door_vote, RandomData.Until.DAY),
    ScreenDoor(Screen.GameOver, R.string.debug_door_game_over, RandomData.Until.END),
)

@Composable
private fun DebugScreen(data: MafiaData) {
    val colors = LocalMafiaColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val club by data.players.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    val games by data.archive.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    var note by remember { mutableStateOf<String?>(null) }

    // Resolved here, once, and read through the closures below (`scope.launch { }` runs
    // outside composition, where `stringResource` cannot be called) — the same shape
    // `MafiaApp.kt`'s own root-level resolutions already take.
    val playersAddedNote = stringResource(R.string.debug_note_players_added)
    val gamesAddedNote = stringResource(R.string.debug_note_games_added)
    val unfinishedAddedNote = stringResource(R.string.debug_note_unfinished_added)
    val clearedNoteTemplate = stringResource(R.string.debug_note_cleared_template)

    fun launch(screen: Screen, gameId: String? = null) {
        context.startActivity(
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                .putExtra(DebugRequest.EXTRA_SCREEN, SCREEN_NAMES.getValue(screen))
                .putExtra(DebugRequest.EXTRA_GAME, gameId),
        )
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
        ) {
            Text(text = stringResource(R.string.debug_title), style = MafiaType.cue, color = colors.text)
            Text(
                text = stringResource(R.string.debug_summary_template).format(club.size, games.size),
                style = MafiaType.note,
                color = colors.textDim,
                modifier = Modifier.padding(top = 4.dp),
            )
            note?.let {
                Text(text = it, style = MafiaType.note, color = colors.factionNeutral, modifier = Modifier.padding(top = 8.dp))
            }

            Section(stringResource(R.string.debug_section_data))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DoorButton(stringResource(R.string.debug_button_add_players), onClick = {
                    scope.launch { RandomData.addPlayers(data, context, 10); note = playersAddedNote }
                })
                DoorButton(stringResource(R.string.debug_button_add_games), onClick = {
                    scope.launch {
                        repeat(5) { RandomData.addGame(data, context, RandomData.Until.END) }
                        note = gamesAddedNote
                    }
                })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                DoorButton(stringResource(R.string.debug_button_add_unfinished), onClick = {
                    scope.launch {
                        RandomData.addGame(data, context, RandomData.Until.NIGHT)
                        note = unfinishedAddedNote
                    }
                })
                DoorButton(stringResource(R.string.debug_button_clear_generated), onClick = {
                    scope.launch {
                        val made = RandomData.generated(context)
                        made.forEach { (kind, id) ->
                            when (kind) {
                                "game" -> data.archive.delete(id)
                                "player" -> data.players.delete(id)
                            }
                        }
                        RandomData.forget(context)
                        note = clearedNoteTemplate.format(made.size)
                    }
                })
            }

            // **Справочные экраны — отдельные активности**, и открываются они своим
            // `Intent`, а не через `DebugRequest`: у них нет `Screen`, потому что `Screen`
            // описывает экраны одной активности (`AppState`, `MOTION_SPEC.md` § What was handed to the system).
            Section(stringResource(R.string.debug_section_reference))
            DoorRow(stringResource(R.string.club_title), onClick = {
                context.startActivity(Intent(context, ClubActivity::class.java))
            })
            DoorRow(stringResource(R.string.stats_title), onClick = {
                context.startActivity(Intent(context, StatsActivity::class.java))
            })
            DoorRow(stringResource(R.string.roles_title), onClick = {
                context.startActivity(Intent(context, RolesActivity::class.java))
            })
            DoorRow(stringResource(R.string.archive_title), onClick = {
                context.startActivity(Intent(context, ArchiveActivity::class.java))
            })
            DoorRow(stringResource(R.string.settings_title), onClick = {
                context.startActivity(Intent(context, SettingsActivity::class.java))
            })
            DoorRow(stringResource(R.string.settings_about_title), onClick = {
                context.startActivity(Intent(context, AboutActivity::class.java))
            })
            DoorRow(stringResource(R.string.settings_rules_title), onClick = {
                context.startActivity(Intent(context, RulesActivity::class.java))
            })

            Section(stringResource(R.string.debug_section_screens))
            DOORS.forEach { door ->
                DoorRow(stringResource(door.titleRes), onClick = {
                    if (door.until == null) {
                        launch(door.screen)
                    } else {
                        scope.launch {
                            val id = RandomData.addGame(data, context, door.until)
                            launch(door.screen, id)
                        }
                    }
                })
            }

            Spacer(modifier = Modifier.height(48.dp))
        }
    }
}

@Composable
private fun Section(title: String) {
    Text(
        text = title,
        style = MafiaType.label,
        color = LocalMafiaColors.current.textDim,
        modifier = Modifier.padding(top = 24.dp, bottom = 8.dp),
    )
}

@Composable
private fun DoorButton(label: String, onClick: () -> Unit) {
    val colors = LocalMafiaColors.current
    Text(
        text = label,
        style = MafiaType.label,
        color = colors.text,
        modifier = Modifier
            .border(1.dp, colors.border, RoundedCornerShape(10.dp))
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    )
}

@Composable
private fun DoorRow(label: String, onClick: () -> Unit) {
    val colors = LocalMafiaColors.current
    Text(
        text = label,
        style = MafiaType.body,
        color = colors.text,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
    )
}
