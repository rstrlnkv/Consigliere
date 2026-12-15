package me.strlnkv.mafia.app.roles

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import me.strlnkv.mafia.app.Drafts
import me.strlnkv.mafia.app.common.MafiaWindowFrame
import me.strlnkv.mafia.app.common.applyMafiaWindow
import me.strlnkv.mafia.app.common.roleNamePack
import me.strlnkv.mafia.app.theme.MafiaTheme
import me.strlnkv.mafia.data.MafiaData
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.RoleId

/**
 * «Форма роли» — отдельная активность: переход и возврат рисует система
 * (разбор — у `settings/SettingsActivity`).
 *
 * **Черновик живёт здесь, а не в списке.** Пока форма была экраном внутри `MainActivity`,
 * её черновик держала общая модель и сохраняло общее состояние приложения. Своё окно
 * хранит его само (`rememberSaveable`): форму заполняют руками, и пересоздание активности
 * — поворот, нехватка памяти, возврат из чужого приложения — не имеет права её стереть.
 *
 * Обработчика «назад» нет: жест закрывает окно, и систему на этом не перебивают.
 * Незаписанный черновик при этом не теряется молча — он остаётся сохранённым до конца
 * жизни задачи, как и был.
 */
class RoleEditorActivity : ComponentActivity() {

    private val data by lazy { MafiaData.create(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyMafiaWindow()

        val requested = intent.getStringExtra(EXTRA_ROLE_ID)
        val custom = intent.getBooleanExtra(EXTRA_CUSTOM, false)

        setContent {
            MafiaTheme {
                MafiaWindowFrame {
                    val scope = rememberCoroutineScope()
                    // Resolved here, where there is a Context, and handed
                    // down to the plain view model — the same shape `ArchiveActivity`'s
                    // `words` already draws.
                    val words = roleWords()
                    val viewModel = remember(words) { RoleEditorViewModel(data.customRoles, words) }
                    // Язык встроенного каталога решается здесь, не в модели: `roleNamePack`
                    // читает ресурсы, которых нет ни у ViewModel, ни у `:data`.
                    val builtIn = remember { RoleCatalog.builtIn(roleNamePack(resources)) }
                    // Черновик хранится тем же представлением, каким его хранило
                    // приложение целиком (`Drafts`), — список строк.
                    var saved: List<String>? by rememberSaveable { mutableStateOf(null) }
                    var version: String? by rememberSaveable { mutableStateOf(null) }

                    // Каталог нужен и форме: соседи по пробуждению считаются по всему,
                    // что уже есть, а правка ищется в нём по номеру.
                    LaunchedEffect(Unit) {
                        viewModel.refresh(builtIn)
                        val draft = saved?.let(Drafts::decodeRoleDraft)
                        when {
                            // Пересоздание активности: черновик поднимается таким, каким был.
                            draft != null -> viewModel.restoreDraft(draft, version, requested, custom)
                            requested == null -> viewModel.create()
                            else -> {
                                val role = viewModel.state.requestedRole(RoleId(requested), custom)
                                // Роль удалили из другого окна, пока форма открывалась:
                                // тогда правки нет, и окно закрывается, а не показывает пустоту.
                                if (role == null) finish() else viewModel.edit(role)
                            }
                        }
                    }

                    val editing = viewModel.draft ?: return@MafiaWindowFrame
                    LaunchedEffect(editing) {
                        saved = Drafts.encodeRoleDraft(editing)
                        version = viewModel.sourceVersion
                    }

                    RoleEditorScreen(
                        onBack = ::finish,
                        draft = editing,
                        error = viewModel.state.error,
                        roles = viewModel.state.builtIn + viewModel.state.custom,
                        onChange = viewModel::change,
                        // Отказ оставляет форму открытой: ведущий заполнял её руками,
                        // и терять эту работу ради сообщения об ошибке нельзя.
                        onSave = {
                            scope.launch {
                                if (viewModel.save()) {
                                    saved = null
                                    finish()
                                }
                            }
                        },
                        onCancel = {
                            viewModel.dismiss()
                            saved = null
                            finish()
                        },
                        onDuplicate = if (roleCardCopyable(editing)) {
                            { viewModel.duplicate(editing.toRole()) }
                        } else {
                            null
                        },
                    )
                }
            }
        }
    }

    companion object {
        /** Номер правимой роли; `null` — заводят новую. */
        const val EXTRA_ROLE_ID = "me.strlnkv.mafia.roles.ROLE_ID"
        const val EXTRA_CUSTOM = "me.strlnkv.mafia.roles.CUSTOM"
    }
}
