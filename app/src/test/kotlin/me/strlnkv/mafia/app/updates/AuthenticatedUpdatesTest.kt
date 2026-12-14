package me.strlnkv.mafia.app.updates

import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class AuthenticatedUpdatesTest {
    private val now = 1_800_000_000L
    private val commit = "a".repeat(40)
    private val digest = "b".repeat(64)
    private val pin = "c".repeat(64)
    private val keys = KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()
    private val verifier = ReleaseVerifier(keys.public, pin)
    private val seen = mutableMapOf<String, String>()
    private val previous = installedTag("0.3.0", Channel.DEV, 101)!!

    private fun release(
        name: String = "v0.3.0",
        code: Long = 103,
        revision: Int = 1,
        change: JSONObject.() -> Unit = {},
    ): JSONObject {
        val tag = parseTag(name)!!
        val file = "Consigliere-" + name.drop(1) + ".apk"
        val body = JSONObject()
            .put("schema", 1).put("platform", "android").put("repository", "rstrlnkv/Consigliere")
            .put("package", "me.strlnkv.mafia").put("signer", pin).put("tag", name)
            .put("commit", commit).put("version", "${tag.major}.${tag.minor}.${tag.patch}")
            .put("channel", tag.channel.name).put("versionCode", code)
            .put("asset", file).put("sha256", digest)
            .put("audience", JSONArray(Channel.entries.filter { it.sees(tag.channel) }.map { it.name }))
            .put("issued", now - 60).put("expires", now + 3600).put("revision", revision)
            .put("withdrawn", false).apply(change).toString().toByteArray()
        val signature = Signature.getInstance("SHA256withECDSA").run {
            initSign(keys.private)
            update(body)
            sign()
        }
        val encoder = Base64.getEncoder()
        val asset = JSONObject().put("name", file).put("state", "uploaded")
            .put("digest", "sha256:$digest")
            .put("browser_download_url", "https://github.com/rstrlnkv/Consigliere/releases/download/$name/$file")
        return JSONObject().put("tag_name", name).put("draft", false)
            .put("html_url", "https://github.com/rstrlnkv/Consigliere/releases/tag/$name")
            .put("prerelease", tag.channel != Channel.STABLE).put("assets", JSONArray().put(asset))
            .put("body", "Notes\n<!--\nandroid-update-v1 ${encoder.encodeToString(body)} ${encoder.encodeToString(signature)}\n-->")
    }

    private fun find(
        rows: List<JSONObject>,
        installed: ReleaseTag = previous,
        feed: Channel = Channel.DEV,
        source: String? = commit,
        check: ReleaseVerifier = verifier,
    ): Release? = discover(installed, feed, check, now, { FeedPage(JSONArray(rows).toString(), false) },
        { source }, { key -> seen[key] },
        { key, value -> seen[key] = value; true })

    @Test fun `status metadata never authorizes a package or a fourth subscription`() {
        val row = release()
        row.put("body", row.getString("body").replace("android-update-v1", "release-status-v1"))
        assertNull(parseTag("v0.3.0-rc.103"))
        for (choice in Channel.entries) {
            assertNull(find(listOf(row), feed = choice))
            assertEquals(104L, find(listOf(row, release("v0.3.1", 104)), feed = choice)?.versionCode)
        }
    }

    @Test fun `only the current authenticated release can authorize a local package`() {
        val row = release()
        val accepted = requireNotNull(find(listOf(row))?.apk)
        assertEquals("https://github.com/rstrlnkv/Consigliere/releases/download/v0.3.0/Consigliere-0.3.0.apk", accepted.url)
        assertEquals(digest, accepted.hash)
        assertEquals(103L, accepted.code)
        assertEquals(now + 3600, accepted.expires)
        val asset = row.getJSONArray("assets").getJSONObject(0)
        asset.put("digest", "sha256:" + "1".repeat(64))
        assertNull(find(listOf(row))?.apk)
        assertNull(find(listOf(release(revision = 2) { put("withdrawn", true) }))?.apk)
        asset.put("digest", "sha256:$digest")
        assertNull(find(listOf(row))?.apk)
    }

    @Test fun `every subscription gets only strictly forward signed releases`() {
        val dev = release("v0.3.0-alpha.102", 102)
        val beta = release("v0.3.0-beta.103", 103)
        val stable = release(code = 104)
        for (row in listOf(dev, beta, stable)) {
            val tag = parseTag(row.getString("tag_name"))!!
            for (choice in Channel.entries) {
                val offered = find(listOf(row), feed = choice)
                assertEquals(choice.sees(tag.channel), offered != null)
            }
        }
        assertEquals("v0.3.0", find(listOf(stable, dev, beta))?.name)
        val installedBeta = installedTag("0.3.0", Channel.BETA, 103)!!
        assertEquals(104L, find(listOf(stable), installedBeta, Channel.BETA)?.versionCode)
        assertNull(find(listOf(dev), installedBeta))
        assertNull(find(listOf(stable), installedTag("0.3.0", Channel.STABLE, 100)!!))
        assertNull(find(listOf(stable), installedTag("0.3.0", Channel.BETA, 104)!!))
        assertNull(find(listOf(stable), installedTag("0.4.0", Channel.DEV, 90)!!))
    }

    @Test fun `verified numbers include stable and both prerelease channels`() {
        for (name in listOf("v0.3.1-alpha.102", "v0.3.1-beta.102", "v0.3.1")) {
            seen.clear()
            assertNull(find(listOf(release(name, 101))))
            seen.clear()
            assertEquals(102L, find(listOf(release(name, 102)))?.versionCode)
        }
    }

    @Test fun `foreign or incomplete releases cannot offer an update`() {
        val valid = release()
        assertNotNull(find(listOf(valid)))
        for (row in listOf(
            release().put("draft", true), release().put("prerelease", true),
            release().put("html_url", "https://example.org/untrusted"),
            release().put("assets", JSONArray()), release().put("body", "Follow this link"),
            release().apply { put("body", getString("body") + "\n" + getString("body")) },
            release().apply { put("body", getString("body").replace("android-update-v1 ", "android-update-v1 A")) },
            release().apply { getJSONArray("assets").getJSONObject(0).put("digest", "sha256:" + "d".repeat(64)) },
            release().apply { getJSONArray("assets").getJSONObject(0).put("browser_download_url", "https://example.org/x.apk") },
            release().apply { getJSONArray("assets").getJSONObject(0).put("state", "open") },
            release().apply { getJSONArray("assets").put(getJSONArray("assets").getJSONObject(0)) },
            release { put("channel", "BETA") }, release { put("version", "0.4.0") },
            release { put("package", "other") }, release { put("repository", "other/app") },
            release { put("platform", "other") }, release { put("signer", "0".repeat(64)) },
            release { put("expires", now) }, release { put("issued", now + 1) },
            release { put("expires", now + 90L * 86400) }, release { put("audience", JSONArray()) },
            release { put("revision", 0) }, release { put("versionCode", "103") },
            release { put("versionCode", 2_100_000_001L) }, release { put("withdrawn", true) },
            release("v0.3.0-beta.104", 105),
        )) {
            seen.clear()
            assertNull(find(listOf(row)), "untrusted release was accepted")
        }
        seen.clear()
        assertNull(find(listOf(valid), source = "e".repeat(40)))
        val other = KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()
        assertNull(find(listOf(valid), check = ReleaseVerifier(other.public, pin)))
    }

    @Test fun `withdrawals and conflicting revisions survive another check`() {
        val original = release()
        assertNotNull(find(listOf(original)))
        assertNotNull(find(listOf(original)))
        assertNull(find(listOf(release { put("expires", now + 100) })))
        assertNull(find(listOf(release(revision = 2) { put("withdrawn", true) })))
        assertNull(find(listOf(original)))
        assertNotNull(find(listOf(release(revision = 3))))
        assertNull(find(listOf(release(code = 105, revision = 4))))
    }

    @Test fun `a signed withdrawal still prevents replay after its APK is removed`() {
        val original = release()
        assertNotNull(find(listOf(original)))
        val withdrawn = release(revision = 2) { put("withdrawn", true) }.put("assets", JSONArray())
        assertNull(find(listOf(withdrawn)))
        assertNull(find(listOf(original)))
    }

    @Test fun `a failed write or incomplete feed cannot be treated as a successful check`() {
        val page = FeedPage(JSONArray().put(release()).toString(), false)
        for (invalid in listOf(page, FeedPage("{}", false), FeedPage("[]", true))) {
            assertFailsWith<java.io.IOException> {
                discover(previous, Channel.DEV, verifier, now, { invalid },
                    { commit }, { null }, { _, _ -> false })
            }
        }
    }

    @Test fun `a conflicting signed decision is rejected without masking another tag`() {
        val a = release()
        val b = release { put("expires", now + 60) }
        assertNull(find(listOf(a, b)))
        val other = release("v0.3.0-beta.102", 102)
        assertEquals(102L, find(listOf(a, b, other))?.versionCode)
    }

    @Test fun `the second page and rejected candidates cannot hide an eligible build`() {
        val pages = listOf(release("v0.3.1-beta.202", 202), release("v0.3.1-beta.203", 203))
        val asked = mutableListOf<Int>()
        val offered = discover(previous, Channel.BETA, verifier, now, { page ->
            asked += page
            FeedPage(JSONArray().put(pages[page - 1]).toString(), page == 1)
        }, { if (it.endsWith("203")) "f".repeat(40) else commit },
            { key -> seen[key] }, { key, value -> seen[key] = value; true })
        assertEquals(listOf(1, 2), asked)
        assertEquals(202L, offered?.versionCode)
    }
}
