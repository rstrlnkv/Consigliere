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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import me.strlnkv.mafia.app.DebugRequest
import me.strlnkv.mafia.app.MainActivity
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

private data class ScreenDoor(val screen: Screen, val title: String, val until: RandomData.Until? = null)

private val DOORS = listOf(
    ScreenDoor(Screen.Main, "Главный"),
    ScreenDoor(Screen.Seating, "Рассадка (из клуба)"),
    ScreenDoor(Screen.TableSetup, "Состав стола"),
    ScreenDoor(Screen.Dealing, "Раздача"),
    ScreenDoor(Screen.Night, "Ночь (случайная партия, ночь 2)", RandomData.Until.NIGHT),
    ScreenDoor(Screen.NightSummary, "Разбор ночи", RandomData.Until.DEBRIEF),
    ScreenDoor(Screen.Vote, "Голосование", RandomData.Until.DAY),
    ScreenDoor(Screen.GameOver, "Итог партии", RandomData.Until.END),
)

@Composable
private fun DebugScreen(data: MafiaData) {
    val colors = LocalMafiaColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val club by data.players.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    val games by data.archive.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    var note by remember { mutableStateOf<String?>(null) }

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
            Text(text = "Отладка", style = MafiaType.cue, color = colors.text)
            Text(
                text = "В клубе ${club.size}, в архиве ${games.size}. Пишет в тот же архив, что и приложение — «Убрать созданное» удаляет ровно то, что создано здесь.",
                style = MafiaType.note,
                color = colors.textDim,
                modifier = Modifier.padding(top = 4.dp),
            )
            note?.let {
                Text(text = it, style = MafiaType.note, color = colors.factionNeutral, modifier = Modifier.padding(top = 8.dp))
            }

            Section("Данные")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DoorButton("+10 игроков", onClick = {
                    scope.launch { RandomData.addPlayers(data, context, 10); note = "Добавлено десять игроков" }
                })
                DoorButton("+5 партий", onClick = {
                    scope.launch {
                        repeat(5) { RandomData.addGame(data, context, RandomData.Until.END) }
                        note = "Пять сыгранных партий в архиве"
                    }
                })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                DoorButton("+1 незакрытая", onClick = {
                    scope.launch {
                        RandomData.addGame(data, context, RandomData.Until.NIGHT)
                        note = "Незакрытая партия в архиве"
                    }
                })
                DoorButton("Убрать созданное", onClick = {
                    scope.launch {
                        val made = RandomData.generated(context)
                        made.forEach { (kind, id) ->
                            when (kind) {
                                "game" -> data.archive.delete(id)
                                "player" -> data.players.delete(id)
                            }
                        }
                        RandomData.forget(context)
                        note = "Убрано созданного: ${made.size}"
                    }
                })
            }

            // **Справочные экраны — отдельные активности**, и открываются они своим
            // `Intent`, а не через `DebugRequest`: у них нет `Screen`, потому что `Screen`
            // описывает экраны одной активности (`MOTION_SPEC.md` §10, `AppState`).
            Section("Справка")
            DoorRow("Игроки", onClick = {
                context.startActivity(Intent(context, ClubActivity::class.java))
            })
            DoorRow("Статистика", onClick = {
                context.startActivity(Intent(context, StatsActivity::class.java))
            })
            DoorRow("Роли", onClick = {
                context.startActivity(Intent(context, RolesActivity::class.java))
            })
            DoorRow("Архив", onClick = {
                context.startActivity(Intent(context, ArchiveActivity::class.java))
            })
            DoorRow("Настройки", onClick = {
                context.startActivity(Intent(context, SettingsActivity::class.java))
            })
            DoorRow("О приложении", onClick = {
                context.startActivity(Intent(context, AboutActivity::class.java))
            })
            DoorRow("Правила игры", onClick = {
                context.startActivity(Intent(context, RulesActivity::class.java))
            })

            Section("Экраны")
            DOORS.forEach { door ->
                DoorRow(door.title, onClick = {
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
