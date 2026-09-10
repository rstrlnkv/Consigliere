package me.strlnkv.mafia.app

/**
 * How the app names itself.
 *
 * One place for the manifest, the main screen and "About". Before this, the name stood as
 * three literals, and a rename would have had to happen three times — and a miss would surface
 * on the store listing, where the name is seen first.
 *
 * The words themselves live in `res/values/strings.xml` (English, the shipped default) and
 * `res/values-ru/strings.xml` (today's Russian, verbatim) — the resource system picks the file
 * for the device's language, and this object only names which key to ask for.
 *
 * **The tagline answers a question the screen does not ask on its own.** "Consigliere" is the
 * program's name but not a description of it: the same word could belong to an online game, a
 * rulebook or a timer. The tagline stands on the main screen under the name and in "About".
 */
object AppIdentity {

    /** The app's name: in the launcher, atop the main screen, on the "About" screen. */
    val nameRes: Int = R.string.app_name

    /** What the program does. One line, no full stop: a tagline, not a sentence. */
    val taglineRes: Int = R.string.app_tagline
}
