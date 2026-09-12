package me.strlnkv.mafia.app.common

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.LocaleList
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import java.util.Locale
import me.strlnkv.mafia.app.R

/**
 * **The language the resources actually resolved to — which is not the language the phone is
 * set to, and not a language the code picks either.**
 *
 * The app ships two packs, `values/` (English) and `values-ru/`. A phone set to anything else —
 * Japanese, French, Portuguese — matches neither and reads every word from `values/`. Its
 * configuration still says `ja`, and two mechanisms take the language from there rather than
 * from the text they are decorating:
 *
 * - `ResourcesImpl.getQuantityText` picks an `<item quantity="…">` by
 *   `PluralRules.forLocale(mConfiguration.getLocales().get(0))` and only then reads the item out
 *   of whichever pack resolution found. Measured once, outside this tree, on a hand-built model
 *   of that method over icu4j's own `PluralRules` — the rules the platform's implementation
 *   reads: a `ja` phone selected `other` for every count and read "1 games"; a `fr` phone
 *   selected `one` for zero and read "0 game". Both from `values/`, both English, neither
 *   English's plural rule. It is a measurement of the platform and not something the tree
 *   checks: no test here drives a third language, and `ResourceLanguageTest` says what is
 *   guarded instead.
 * - A `DateTimeFormatter` built with a locale of its own answers in that locale whatever the
 *   screen around it says. `archive/ArchiveText.kt` built three with a hard-coded Russian one,
 *   so an English phone read its evening headings with Russian month names.
 *
 * This is the answer to both, and it asks the resources themselves:
 * `R.string.resources_language` is the one key each pack fills with its own BCP 47 tag, so it
 * resolves exactly as every visible word beside it does. Read through [stringResource]
 * deliberately — whatever resolution did, a device locale list several long, a per-app language,
 * a `values-ru-rRU` folder someone adds later, this key came out of the pack that won, so it
 * names the language the person is actually reading.
 *
 * One place, not twelve: nine files resolve counts and three format a date, and the language
 * they must all agree on is one decision.
 */
@Composable
fun resourceLocale(): Locale = Locale.forLanguageTag(stringResource(R.string.resources_language))

/**
 * [Resources] whose configuration is in the language of the text they return — what every
 * `getQuantityString(R.plurals.…)` call in the app reads from, and the only way to tell the
 * quantity rule what language the words are in: `getQuantityText` reads no argument but the
 * configuration.
 *
 * The configuration is a copy of the current one with the locale list replaced, not a bare new
 * one: density, screen size and night mode belong to the device and must survive the detour.
 * Replacing the list rather than prepending to it is the point — a second locale left behind it
 * would resolve a pack this one is not, which is the defect, one step further down.
 */
@Composable
fun countingResources(): Resources {
    val context = LocalContext.current
    val locale = resourceLocale()
    return remember(context, locale) { countingResources(context, locale) }
}

/**
 * [countingResources]'s platform half, apart from the composition that supplies its two values.
 *
 * No test calls it: `:app` runs on the JVM with no Robolectric, where `Configuration`,
 * `LocaleList` and `createConfigurationContext` are stubs. What the checks hold instead is the
 * wiring around it — that every count is resolved on what this returns, and that no file picks
 * a language of its own beside it (`ResourceLanguageTest`).
 */
fun countingResources(context: Context, locale: Locale): Resources {
    val configuration = Configuration(context.resources.configuration)
    configuration.setLocales(LocaleList(locale))
    return context.createConfigurationContext(configuration).resources
}
