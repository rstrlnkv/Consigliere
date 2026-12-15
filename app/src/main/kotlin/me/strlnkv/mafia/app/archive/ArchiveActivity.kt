package me.strlnkv.mafia.app.archive

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import me.strlnkv.mafia.app.common.factionWords
import me.strlnkv.mafia.app.common.MafiaWindowFrame
import me.strlnkv.mafia.app.common.RisingSheet
import me.strlnkv.mafia.app.common.applyMafiaWindow
import me.strlnkv.mafia.app.night.nightWords
import me.strlnkv.mafia.app.over.seatFateWords
import me.strlnkv.mafia.app.theme.MafiaTheme
import me.strlnkv.mafia.data.MafiaData
import me.strlnkv.mafia.app.VoteDraftStore

/**
 * «Архив» — отдельная активность: переход и возврат рисует система
 * (разбор — у `settings/SettingsActivity`).
 *
 * **Продолжить партию отсюда нельзя, и это не урезание.** Партия живёт в `MainActivity`:
 * там сессия, там игровые экраны, там яркость и «не гасить экран». Архив только называет
 * ту, которую просят поднять, и возвращает её номер результатом — поднимает главная.
 * Иначе сессия оказалась бы в двух окнах разом, и второе пришлось бы закрывать вручную.
 *
 * **Единственный обработчик «назад» здесь законный** и стоит только пока открыта карточка
 * партии: карточка — лист над архивом, и «назад» обязано закрывать её, а не уводить
 * из архива. Пока лист закрыт, обработчик выключен, и жест играет системную анимацию.
 */
class ArchiveActivity : ComponentActivity() {

    private val data by lazy { MafiaData.create(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyMafiaWindow()

        setContent {
            MafiaTheme {
                // Низ отдан экрану: список архива уходит под жестовый индикатор.
                MafiaWindowFrame(bottomInset = false) {
                    val scope = rememberCoroutineScope()
                    // Resolved here, where there is a Context, and handed
                    // down to the plain view model and the plain functions it calls — the
                    // same shape `MainViewModel.unreadable` already draws in `MafiaApp.kt`.
                    val words = archiveWords()
                    val fateWords = seatFateWords()
                    val gameNightWords = nightWords()
                    val gameFactionWords = factionWords()
                    val viewModel = remember(words, fateWords, gameNightWords, gameFactionWords) {
                        ArchiveViewModel(
                            data.archive,
                            data.players,
                            words = words,
                            fateWords = fateWords,
                            nightWords = gameNightWords,
                            factionWords = gameFactionWords,
                        )
                    }
                    val state by viewModel.state.collectAsStateWithLifecycle()
                    val clubRoster by data.players.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
                    var card by remember { mutableStateOf<GameCard?>(null) }
                    LaunchedEffect(Unit) { viewModel.refresh() }

                    BackHandler(enabled = card != null) { card = null }

                    ArchiveScreen(
                        onBack = ::finish,
                        state = state,
                        // Продолжить можно любую незакрытую партию, а не только ту одну,
                        // которую видит главный экран. Поднимает её главная — здесь только
                        // имя партии и закрытие окна.
                        onResume = { id ->
                            setResult(Activity.RESULT_OK, Intent().putExtra(EXTRA_RESUME_GAME, id))
                            finish()
                        },
                        // Карточка открывается и у незакрытой партии: разобрать можно и то,
                        // что успело случиться.
                        onOpen = { entry ->
                            scope.launch {
                                // **Лист, а не экран**.
                                // Карточку
                                // смотрят подряд по нескольким партиям вечера, и экран стоил бы
                                // каждому взгляду ухода из архива и пересчёта списка.
                                viewModel.open(entry, clubRoster)?.let { card = it }
                            }
                        },
                        // Спросили на экране — здесь только исполнение. Удаляют из архива,
                        // а не из партии: удалённая незакрытая просто перестаёт быть той,
                        // которую предлагает «Продолжить».
                        onDelete = { entry ->
                            scope.launch {
                                viewModel.delete(entry) { VoteDraftStore(noBackupFilesDir).clear(entry.id) }
                            }
                        },
                    )

                    RisingSheet(visible = card != null, onDismiss = { card = null }) {
                        card?.let { GameCardScreen(card = it) }
                    }
                }
            }
        }
    }

    companion object {
        /** Номер партии, которую просят поднять. Читает `MainActivity` из результата. */
        const val EXTRA_RESUME_GAME = "me.strlnkv.mafia.archive.RESUME_GAME"
    }
}
