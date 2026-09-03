package me.strlnkv.mafia.app.stats

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.strlnkv.mafia.app.common.MafiaWindowFrame
import me.strlnkv.mafia.app.common.applyMafiaWindow
import me.strlnkv.mafia.app.theme.MafiaTheme
import me.strlnkv.mafia.data.MafiaData

/**
 * «Статистика» — отдельная активность: переход и возврат рисует система
 * (разбор — у `settings/SettingsActivity`).
 *
 * Снимок на открытие, а не подписка: свод по всем партиям — работа не на каждый кадр,
 * а живая партия пишет в архив после каждого хода. Активность создаётся заново на каждый
 * заход, и снимок вместе с ней.
 */
class StatsActivity : ComponentActivity() {

    private val data by lazy { MafiaData.create(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyMafiaWindow()

        setContent {
            MafiaTheme {
                // Низ отдан экрану: свод статистики уходит под жестовый индикатор (§7б).
                MafiaWindowFrame(bottomInset = false) {
                    val viewModel = remember { StatsViewModel(data.archive, data.players) }
                    val state by viewModel.state.collectAsStateWithLifecycle()
                    LaunchedEffect(Unit) { viewModel.refresh() }

                    StatsScreen(onBack = ::finish, state = state)
                }
            }
        }
    }
}
