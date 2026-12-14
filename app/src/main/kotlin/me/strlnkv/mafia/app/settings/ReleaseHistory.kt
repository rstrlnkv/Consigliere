package me.strlnkv.mafia.app.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.res.Resources
import android.widget.Toast
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import io.github.rstrlnkv.changelog.ChangelogRelease
import io.github.rstrlnkv.changelog.historyText
import io.github.rstrlnkv.changelog.initialVersion
import io.github.rstrlnkv.changelog.readChangelog
import java.io.IOException
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.strlnkv.mafia.app.BuildConfig
import me.strlnkv.mafia.app.R
import me.strlnkv.mafia.app.common.MafiaOutlinedButton
import me.strlnkv.mafia.app.common.resourceLocale
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.app.updates.REPOSITORY

/** The About page owns the scroll. Read the local history only when requested. */
@Composable
internal fun ReleaseHistory() {
    var visible by rememberSaveable { mutableStateOf(false) }
    var expanded by rememberSaveable { mutableStateOf<List<String>?>(null) }
    MafiaOutlinedButton(
        text = stringResource(if (visible) R.string.settings_history_hide else R.string.settings_history_title),
        onClick = { visible = !visible },
        maxLines = 2,
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
    )
    if (!visible) return

    val resources = LocalResources.current
    val locale = resourceLocale()
    val releases by produceState<List<ChangelogRelease>?>(null, resources, locale) {
        value = null
        value = withContext(Dispatchers.IO) {
            try {
                resources.openRawResource(R.raw.changelog).bufferedReader().use { readChangelog(it.readText()) }
            } catch (_: Resources.NotFoundException) {
                emptyList()
            } catch (_: IOException) {
                emptyList()
            }
        }
    }
    val history = releases ?: return
    val colors = LocalMafiaColors.current
    if (history.isEmpty()) {
        Text(
            text = stringResource(R.string.settings_history_empty),
            style = MafiaType.note,
            color = colors.textDim,
            modifier = Modifier.padding(top = 12.dp),
        )
        return
    }
    val dates = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    val open = expanded ?: listOfNotNull(history.initialVersion(BuildConfig.VERSION_NAME))
    for (release in history) {
        val shown = release.version in open
        val action = stringResource(if (shown) R.string.settings_history_collapse else R.string.settings_history_expand)
        Column(
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
                .border(1.dp, colors.hairline, RoundedCornerShape(AboutPlate.RADIUS)),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                    .clickable(role = Role.Button, onClickLabel = action) {
                        expanded = if (shown) open - release.version else open + release.version
                    }
                    .padding(horizontal = AboutPlate.PAD, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AboutPlate.GAP),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(text = release.version, style = MafiaType.body, color = colors.text)
                    release.date?.let { Text(text = dates.format(it), style = MafiaType.label, color = colors.textDim) }
                }
                Text(text = action, style = MafiaType.label, color = colors.textDim)
            }
            if (shown) {
                for (group in release.groups) {
                    Column(
                        modifier = Modifier.padding(start = AboutPlate.PAD, end = AboutPlate.PAD, bottom = AboutPlate.PAD),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (group.title.isNotBlank()) {
                            Text(
                                text = group.title,
                                style = MafiaType.label,
                                color = colors.textDim,
                                modifier = Modifier.semantics { heading() },
                            )
                        }
                        group.paragraphs.forEach { HistoryLine(it) }
                        group.items.forEach { HistoryLine("•  $it") }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryLine(line: String) {
    val context = LocalContext.current
    val colors = LocalMafiaColors.current
    val styles = TextLinkStyles(SpanStyle(textDecoration = TextDecoration.Underline))
    val content = buildAnnotatedString {
        for (part in historyText(line)) {
            val anchor = part.readmeAnchor
            if (anchor == null) append(part.text)
            else withLink(LinkAnnotation.Clickable(anchor, styles) {
                val url = "https://github.com/$REPOSITORY#$anchor"
                val intent = Intent(Intent.ACTION_VIEW, url.toUri()).addCategory(Intent.CATEGORY_BROWSABLE)
                try {
                    context.startActivity(intent)
                } catch (_: ActivityNotFoundException) {
                    Toast.makeText(context, R.string.settings_history_link_error, Toast.LENGTH_SHORT).show()
                } catch (_: SecurityException) {
                    Toast.makeText(context, R.string.settings_history_link_error, Toast.LENGTH_SHORT).show()
                }
            }) { append(part.text) }
        }
    }
    Text(text = content, style = MafiaType.note, color = colors.text)
}
