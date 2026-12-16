package me.strlnkv.mafia.app.settings

import android.Manifest
import android.content.ActivityNotFoundException
import android.os.Build
import android.text.format.Formatter
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import java.text.DateFormat
import java.util.Date
import io.github.rstrlnkv.updater.AndroidApkCache
import io.github.rstrlnkv.updater.Stage
import kotlinx.coroutines.launch
import me.strlnkv.mafia.app.R
import me.strlnkv.mafia.app.common.MafiaOutlinedButton
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.app.updates.Channel
import me.strlnkv.mafia.app.updates.UpdateResult
import me.strlnkv.mafia.app.updates.UpdateSettings
import me.strlnkv.mafia.app.updates.canNotify
import me.strlnkv.mafia.app.updates.releaseIntent

@Composable
internal fun UpdatePanel() {
    val context = LocalContext.current
    val settings = remember(context) { UpdateSettings(context) }
    val scope = rememberCoroutineScope()
    val colors = LocalMafiaColors.current
    var selected by remember(settings) { mutableStateOf(settings.channel) }
    var daily by remember(settings) { mutableStateOf(settings.daily) }
    var notifications by remember(settings) { mutableStateOf(settings.notifications && canNotify(context)) }
    var checking by remember { mutableStateOf(false) }
    var last by remember(settings) { mutableLongStateOf(settings.checked) }
    var result by remember(selected) { mutableStateOf<UpdateResult?>(null) }
    var blocked by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        notifications = settings.notifications && canNotify(context)
        if (notifications) blocked = false
        last = settings.checked
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        settings.notifications = allowed
        notifications = allowed && canNotify(context)
        blocked = !notifications
    }

    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        GroupTitle(stringResource(R.string.settings_updates_heading))
        Text(stringResource(R.string.settings_updates_channel), style = MafiaType.body, color = colors.text)
        Column(Modifier.selectableGroup()) {
            for (option in Channel.entries.reversed()) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .selectable(selected == option, role = Role.RadioButton) {
                            if (selected != option) {
                                settings.channel = option
                                selected = option
                            }
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = selected == option, onClick = null)
                    Column(Modifier.padding(start = 12.dp)) {
                        Text(option.name, style = MafiaType.label, color = colors.text)
                        Text(
                            stringResource(when (option) {
                                Channel.STABLE -> R.string.settings_updates_stable
                                Channel.BETA -> R.string.settings_updates_beta
                                Channel.DEV -> R.string.settings_updates_dev
                            }),
                            style = MafiaType.micro, color = colors.textDim,
                        )
                    }
                }
            }
        }
        SwitchRow(stringResource(R.string.settings_updates_daily), stringResource(R.string.settings_updates_daily_note), daily) {
            settings.daily = it
            daily = it
        }
        if (daily) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                var automatic by remember { mutableStateOf(AndroidApkCache.automatic(context)) }
                SwitchRow(stringResource(R.string.settings_updates_apk_auto), stringResource(R.string.settings_updates_apk_note), automatic) {
                    AndroidApkCache.enable(context, it)
                    automatic = it
                }
            }
            SwitchRow(stringResource(R.string.settings_updates_notice),
                stringResource(if (blocked) R.string.settings_updates_blocked else R.string.settings_updates_notice_note), notifications) {
                blocked = false
                if (it && !canNotify(context)) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        blocked = true
                    }
                } else {
                    settings.notifications = it
                    notifications = it
                }
            }
        }
        Text(
            if (last == 0L) stringResource(R.string.settings_updates_never)
            else stringResource(R.string.settings_updates_last,
                DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(last))),
            style = MafiaType.micro, color = colors.textDim,
        )
        MafiaOutlinedButton(
            text = stringResource(if (checking) R.string.settings_updates_busy else R.string.settings_updates_check),
            modifier = Modifier.fillMaxWidth(),
            enabled = !checking,
            onClick = {
                checking = true
                result = null
                val feed = selected
                scope.launch {
                    try {
                        val response = settings.check()
                        if (selected == feed) result = response
                        last = settings.checked
                    } finally {
                        checking = false
                    }
                }
            },
        )
        val delivery by AndroidApkCache.state.collectAsStateWithLifecycle()
        val visible = result.takeUnless {
            (it is UpdateResult.Available && it.release.apk != delivery.apk) ||
                (it == UpdateResult.Current && delivery.apk != null)
        }
        when (val state = visible) {
            is UpdateResult.Available -> {
                Text(stringResource(R.string.settings_updates_available, state.release.tag.display), style = MafiaType.body, color = colors.text)
                MafiaOutlinedButton(
                    text = stringResource(R.string.settings_updates_open),
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        try {
                            context.startActivity(releaseIntent(state.release))
                        } catch (_: ActivityNotFoundException) {
                            result = UpdateResult.Failed
                        } catch (_: SecurityException) {
                            result = UpdateResult.Failed
                        }
                    },
                )
            }
            UpdateResult.Current -> Text(stringResource(R.string.settings_updates_current), style = MafiaType.body, color = colors.text)
            UpdateResult.Failed -> Text(stringResource(R.string.settings_updates_failed), style = MafiaType.body, color = colors.text)
            null -> Unit
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val progress = when (delivery.stage) {
                Stage.IDLE -> null
                Stage.COPYING -> stringResource(R.string.settings_updates_apk_copying, Formatter.formatFileSize(context, delivery.bytes))
                Stage.WAITING -> stringResource(R.string.settings_updates_apk_waiting)
                Stage.READY -> stringResource(R.string.settings_updates_apk_ready, delivery.apk?.filename.orEmpty())
                Stage.SAVED -> stringResource(R.string.settings_updates_apk_saved)
                Stage.FAILED -> stringResource(R.string.settings_updates_apk_failed)
                Stage.CHECK_DOWNLOADS -> stringResource(R.string.settings_updates_apk_check_downloads)
            }
            if (progress != null) Text(progress, style = MafiaType.body, color = colors.text)
            if (delivery.stage == Stage.COPYING || delivery.stage == Stage.WAITING) {
                MafiaOutlinedButton(
                    text = stringResource(android.R.string.cancel),
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { AndroidApkCache.invalidate(context, cancel = true) },
                )
            }
            val apk = delivery.apk?.takeIf {
                visible is UpdateResult.Available || delivery.stage == Stage.READY || delivery.stage == Stage.WAITING
            }
            if (apk != null && !checking && delivery.stage != Stage.COPYING && delivery.stage != Stage.SAVED) {
                Text(stringResource(R.string.settings_updates_apk_manual), style = MafiaType.micro, color = colors.textDim)
                MafiaOutlinedButton(
                    text = stringResource(R.string.settings_updates_apk_save),
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        scope.launch {
                            AndroidApkCache.save(context.applicationContext, apk) {
                                (settings.check() as? UpdateResult.Available)?.release?.apk
                            }
                            last = settings.checked
                        }
                    },
                )
            }
        }
    }
}
