package me.strlnkv.mafia.app.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import me.strlnkv.mafia.app.R

/**
 * What every `…Template.format(x.message ?: …)` site falls back to when the caught exception
 * carries no message of its own (Task 19, Stage 5, part B, tester's second round).
 *
 * `Throwable.message` is nullable by type, and a `:data` refusal (`GameArchive`,
 * `EventCodec.decode`'s raw `kotlinx.serialization` exceptions) is a legal instance with no
 * message — unlike the engine's own `require()`, which never leaves one null. `x::class.
 * simpleName` looked like a fallback but is nullable too (an anonymous subclass has none), so
 * it closed the hole by value and not by type; this string is total.
 *
 * Lives here and not beside one screen ([[how-the-words-are-chosen#A word two screens say is written once]]: a shared word belongs in a common place,
 * not borrowed back from one screen's own): `ArchiveViewModel`, `MafiaApp`, `MainViewModel`,
 * `ClubViewModel`, `RoleEditorViewModel` and `StatsViewModel` all read it, while
 * `settings_*_generic_failure` stays `SettingsActivity`'s own word for its own two actions.
 */
@Composable
fun refusalReasonUnknown(): String = stringResource(R.string.common_refusal_reason_unknown)

/**
 * How much of a value the file's own author chose a screen ever shows (Task 19, Stage 5, part B,
 * repair round, security's finding).
 *
 * A `kotlinx.serialization` failure's `message` is attacker-influenced text: version 1.9.0
 * inlines the input it failed on — the whole document, verbatim, when it is under 200
 * characters, or a window of roughly 30 characters either side of the failing offset otherwise.
 * An imported file's author chose that text, not the host and not this app, so nothing here may
 * let it run the length of a file on the host's own screen. The number is the door's, not the
 * library's: it does not track kotlinx.serialization's own inlining width, because the point is
 * a ceiling on what any caught message may show, whatever a future library version inlines.
 *
 * `internal`, not `private`: a caught [Throwable]'s message is not the only value an imported
 * file's author chooses freely and without limit — a player's name, a game or role id, and the
 * ids [me.strlnkv.mafia.data.DataImport.ImportProblem.DuplicateId] lists are plain fields of the
 * same file, read by `:app`'s `settings.importProblemText` through its own capping helper next
 * to it, and the second round found them still unbounded after this door alone was closed. One
 * number, read from its declaration by both, rather than the same `200` written twice.
 */
internal const val REASON_LENGTH_CAP = 200

/**
 * The reason text a caught [failure] gives the host, or [unknown] when it gives none worth
 * reading.
 *
 * `Throwable.message` being non-null does not make it non-blank: a `:data` refusal can carry
 * `""` or `" "` as legally as it can carry `null`, and a template built from either reads to the
 * host as a sentence that stops at its own colon. Checked by type — `String::isNotBlank` — and
 * not by comparing against a known-bad value, because the set of blank strings is a type fact
 * and not a value one; a check written against a particular blank string would miss the next
 * shape of it.
 *
 * Not composable and not resolved by name here: view models have no `Context` to resolve a
 * string from, so the caller already holds [unknown] resolved, and [failure] is taken as
 * `Throwable` rather than `String?` so this stays the one place that could later name the door
 * without touching every call site.
 *
 * The result is newline-collapsed and capped at [REASON_LENGTH_CAP] before it reaches [unknown]'s
 * caller — a corrupted or hostile import file is read by [me.strlnkv.mafia.data.DataImport], and
 * its author's own words, surfaced through [message], must not turn a one-line refusal into a
 * multi-line block or run to the length of the file that produced them.
 */
fun reasonOf(failure: Throwable, unknown: String): String {
    val message = failure.message?.takeIf(String::isNotBlank) ?: return unknown
    val oneLine = message.replace(Regex("\\s*\\n+\\s*"), " ")
    return oneLine.take(REASON_LENGTH_CAP)
}
