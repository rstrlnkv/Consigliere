package me.strlnkv.mafia.app.roles

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import me.strlnkv.mafia.app.common.MafiaWindowFrame
import me.strlnkv.mafia.app.common.applyMafiaWindow
import me.strlnkv.mafia.app.common.roleNamePack
import me.strlnkv.mafia.app.settings.SettingsViewModel
import me.strlnkv.mafia.app.theme.MafiaTheme
import me.strlnkv.mafia.data.MafiaData
import me.strlnkv.mafia.engine.RoleCatalog

/**
 * «Роли» — отдельная активность: переход и возврат рисует система
 * (разбор — у `settings/SettingsActivity`).
 *
 * **Список перечитывается на каждом возвращении, а не на первой сборке.** Форма роли —
 * своё окно, и после сохранения сюда возвращаются, не создавая активность заново:
 * `LaunchedEffect(Unit)` сработал бы один раз и показал бы список без только что
 * сохранённой роли. `LifecycleResumeEffect` читает его каждый раз.
 */
class RolesActivity : ComponentActivity() {

    private val data by lazy { MafiaData.create(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyMafiaWindow()

        setContent {
            MafiaTheme {
                // Низ отдан экрану: список уходит под полосу навигации ([[the-system-bars#A list runs under the gesture indicator and stops above three buttons]]).
                MafiaWindowFrame(bottomInset = false) {
                    val scope = rememberCoroutineScope()
                    // Task 19, Stage 3: resolved here, where there is a Context, and handed
                    // down to the plain view model — the same shape `ArchiveActivity`'s
                    // `words` already draws.
                    val words = roleWords()
                    val viewModel = remember(words) { RoleEditorViewModel(data.customRoles, words) }
                    val settingsViewModel = remember { SettingsViewModel(data.settings) }
                    val settings by settingsViewModel.state.collectAsStateWithLifecycle(initialValue = null)
                    val builtIn = remember { RoleCatalog.builtIn(roleNamePack(resources)) }

                    LifecycleResumeEffect(Unit) {
                        scope.launch { viewModel.refresh(builtIn) }
                        onPauseOrDispose {}
                    }

                    RoleListScreen(
                        onBack = ::finish,
                        state = viewModel.state,
                        catalog = builtIn,
                        onCreate = { open(null) },
                        onEdit = { role -> open(role.id.value) },
                        onDelete = { role -> scope.launch { viewModel.delete(role) } },
                        onRevert = { role -> scope.launch { viewModel.revert(role) } },
                        hidden = settings?.hiddenRoles.orEmpty(),
                        onHiddenChange = { role, hide ->
                            scope.launch { settingsViewModel.setRoleHidden(role.id, hide) }
                        },
                    )
                }
            }
        }
    }

    /** Открыть форму: с ролью — правка, без роли — новая. */
    private fun open(roleId: String?) {
        startActivity(
            Intent(this, RoleEditorActivity::class.java)
                .putExtra(RoleEditorActivity.EXTRA_ROLE_ID, roleId),
        )
    }
}
