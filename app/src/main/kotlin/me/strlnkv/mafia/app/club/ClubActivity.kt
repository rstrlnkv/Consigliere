package me.strlnkv.mafia.app.club

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import me.strlnkv.mafia.app.common.MafiaWindowFrame
import me.strlnkv.mafia.app.common.applyMafiaWindow
import me.strlnkv.mafia.app.theme.MafiaTheme
import me.strlnkv.mafia.data.MafiaData

/**
 * «Игроки» — отдельная активность: переход и возврат рисует система
 * (разбор — у `settings/SettingsActivity`).
 *
 * Клуб самодостаточен: он читает и пишет своё хранилище, а партии про него знают только
 * то, что прочитали при сборке стола. Ничего не передаётся ни туда, ни обратно.
 *
 * Обработчика «назад» нет: любой включённый глушит системную анимацию возврата.
 */
class ClubActivity : ComponentActivity() {

    private val data by lazy { MafiaData.create(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyMafiaWindow()

        setContent {
            MafiaTheme {
                // Низ отдан экрану: список клуба уходит под жестовый индикатор (§7б).
                MafiaWindowFrame(bottomInset = false) {
                    val scope = rememberCoroutineScope()
                    val viewModel = remember { ClubViewModel(data.players, data.archive) }
                    val state by viewModel.state.collectAsStateWithLifecycle()
                    LaunchedEffect(Unit) { viewModel.refresh() }

                    ClubScreen(
                        onBack = ::finish,
                        state = state,
                        onAdd = { draft -> scope.launch { viewModel.add(draft) } },
                        onEdit = { id, draft -> scope.launch { viewModel.edit(id, draft) } },
                        onRetire = { id -> scope.launch { viewModel.retire(id) } },
                        onUnretire = { id -> scope.launch { viewModel.unretire(id) } },
                        onDelete = { id -> scope.launch { viewModel.delete(id) } },
                        onAdmit = { name -> scope.launch { viewModel.admit(name) } },
                    )
                }
            }
        }
    }
}
