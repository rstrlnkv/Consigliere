package me.strlnkv.mafia.app.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import io.github.rstrlnkv.updater.Phase
import io.github.rstrlnkv.updater.buildDiagnostics
import me.strlnkv.mafia.app.updates.UpdateSettings
import me.strlnkv.mafia.app.updates.feed
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.net.toUri
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.strlnkv.mafia.app.AppIdentity
import me.strlnkv.mafia.app.BuildConfig
import me.strlnkv.mafia.app.R
import me.strlnkv.mafia.app.common.MafiaWindowFrame
import me.strlnkv.mafia.app.common.applyMafiaWindow
import me.strlnkv.mafia.app.common.roleNamePack
import me.strlnkv.mafia.app.theme.MafiaTheme
import me.strlnkv.mafia.app.updates.installedChannel
import me.strlnkv.mafia.data.MafiaData
import me.strlnkv.mafia.engine.RoleCatalog

/**
 * «О приложении» — отдельная активность по той же причине, что и «Настройки»
 * (см. [SettingsActivity]): переход рисует система, приложение не пишет анимации.
 *
 * Открывается только из настроек, и стек активностей повторяет прежний стек экранов:
 * главный → настройки → справка. Возврат ведёт система.
 */
class AboutActivity : ComponentActivity() {

    private val data by lazy { MafiaData.create(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyMafiaWindow()

        setContent {
            MafiaTheme {
                // Низ отдан экрану: справка уходит под жестовый индикатор.
                MafiaWindowFrame(bottomInset = false) {
                    val viewModel = remember { AboutViewModel(data.customRoles) }
                    val roles by viewModel.roles.collectAsStateWithLifecycle()
                    val builtIn = remember { RoleCatalog.builtIn(roleNamePack(resources)) }
                    // Снимок на открытие: каталог меняется в редакторе ролей, а сюда
                    // возвращаются заново — активность создаётся с нуля.
                    LaunchedEffect(Unit) { viewModel.refresh(builtIn) }

                    val appName = getString(AppIdentity.nameRes)
                    val buildDetails = getString(
                        R.string.settings_about_build_details,
                        BuildConfig.VERSION_NAME,
                        BuildConfig.VERSION_CODE,
                        installedChannel.name,
                    )
                    AboutScreen(
                        roles = roles,
                        onBack = ::finish,
                        onRules = { startActivity(Intent(this@AboutActivity, RulesActivity::class.java)) },
                        onCopyBuild = {
                            val details = buildDiagnostics(
                                appName, BuildConfig.VERSION_NAME,
                                BuildConfig.BUILD_IDENTIFIER.ifEmpty { BuildConfig.VERSION_CODE.toString() },
                                Phase.valueOf(installedChannel.name), UpdateSettings(this@AboutActivity).channel.feed(),
                                Build.VERSION.RELEASE, Build.SUPPORTED_ABIS.firstOrNull().orEmpty(),
                            )
                            getSystemService(ClipboardManager::class.java)?.let { clipboard ->
                                clipboard.setPrimaryClip(ClipData.newPlainText(appName, details))
                                if (Build.VERSION.SDK_INT < 33) {
                                    Toast.makeText(this@AboutActivity, R.string.settings_about_copied, Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        onFeedback = {
                            val letter = Intent(Intent.ACTION_SENDTO)
                                .setData("mailto:$FEEDBACK_ADDRESS".toUri())
                                .putExtra(Intent.EXTRA_SUBJECT, "$appName $buildDetails")
                            // Почтового клиента может не быть вовсе — тогда экран остаётся
                            // на месте: падать из-за отсутствия почты справка не должна.
                            runCatching { startActivity(letter) }
                        },
                    )
                }
            }
        }
    }
}

/** Куда идёт письмо из справки. Один адрес на приложение, и он же в подписи автора. */
internal const val FEEDBACK_ADDRESS = "r.strlnkv@proton.me"
