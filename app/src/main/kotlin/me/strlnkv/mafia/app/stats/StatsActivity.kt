package me.strlnkv.mafia.app.stats

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.strlnkv.mafia.app.R
import me.strlnkv.mafia.app.common.MafiaWindowFrame
import me.strlnkv.mafia.app.common.applyMafiaWindow
import me.strlnkv.mafia.app.common.refusalReasonUnknown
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
                // Низ отдан экрану: свод статистики уходит под жестовый индикатор (`ARCHITECTURE.md § A list runs under the gesture indicator and stops above three buttons`).
                MafiaWindowFrame(bottomInset = false) {
                    // The two strings StatsViewModel needs from resources, read here where a
                    // composable scope exists — the same shape ClubViewModel's own templates
                    // already draw (Task 19, Stage 5, part B, tester's third round).
                    val clubReadFailedTemplate = stringResource(R.string.stats_club_read_failed_template)
                    val archiveReadFailedTemplate = stringResource(R.string.stats_archive_read_failed_template)
                    val refusalReasonUnknown = refusalReasonUnknown()
                    val viewModel = remember(clubReadFailedTemplate, archiveReadFailedTemplate, refusalReasonUnknown) {
                        StatsViewModel(
                            data.archive,
                            data.players,
                            clubReadFailedTemplate,
                            archiveReadFailedTemplate,
                            refusalReasonUnknown,
                        )
                    }
                    val state by viewModel.state.collectAsStateWithLifecycle()
                    LaunchedEffect(Unit) { viewModel.refresh() }

                    StatsScreen(onBack = ::finish, state = state)
                }
            }
        }
    }
}
