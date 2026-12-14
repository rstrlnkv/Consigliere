package me.strlnkv.mafia.app.updates

import io.github.rstrlnkv.updater.VerifiedApk
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** The stable tag has no number. Use the Android code from the authenticated record. */
data class Release(
    val tag: ReleaseTag,
    val name: String,
    val url: String,
    val versionCode: Long? = tag.build,
    val apk: VerifiedApk? = null,
) {
    internal fun upgrades(installed: ReleaseTag, channel: Channel): Boolean =
        versionCode != null && tag.version().replaces(installed.version(), channel.feed(), versionCode)
}

internal fun rankedUpdates(rows: List<Release>, installed: ReleaseTag, channel: Channel): List<Release> =
    rows.filter { it.upgrades(installed, channel) }.sortedByDescending { it.tag }

/** Parse the page and pass the original GitHub row to the caller for verification. */
internal fun <T : Any> releaseRows(json: String, inspect: (Release, JSONObject) -> T?): List<T>? = try {
    val array = JSONArray(json)
    (0 until array.length()).mapNotNull { i ->
        val item = array.optJSONObject(i) ?: return@mapNotNull null
        if (item.opt("draft") != false) return@mapNotNull null
        val name = item.opt("tag_name") as? String ?: return@mapNotNull null
        val tag = parseTag(name) ?: return@mapNotNull null
        if (item.has("prerelease") && item.opt("prerelease") != (tag.channel != Channel.STABLE)) return@mapNotNull null
        val url = item.opt("html_url") as? String ?: return@mapNotNull null
        if (!url.startsWith(RELEASE_PAGE, ignoreCase = true) || url.substring(RELEASE_PAGE.length) != name) return@mapNotNull null
        inspect(Release(tag, name, url), item)
    }
} catch (_: JSONException) {
    null
} catch (_: StackOverflowError) {
    null
}
