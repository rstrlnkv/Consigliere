package me.strlnkv.mafia.app

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ManifestTest {

    private val manifest = File("src/main/AndroidManifest.xml").readText()

    @Test
    fun `the app is portrait only`() {
        assertTrue(manifest.contains("android:screenOrientation=\"portrait\""))
    }

    @Test
    fun `the shipped manifest asks for nothing we did not choose`() {
        // Исходный манифест проверять бессмысленно: разрешения появляются при слиянии.
        // Вместе с Compose приезжает androidx.profileinstaller и объявляет собственное
        // разрешение уровня подписи для своего приёмника на устройствах до API 33 —
        // пользователю оно не видно и прав наружу не даёт. Всё остальное должно быть
        // решением, а не побочным эффектом зависимости.
        val permissions = Regex("""uses-permission android:name="([^"]+)"""")
            .findAll(mergedManifest())
            .map { it.groupValues[1] }
            .toSet()

        assertEquals(
            setOf(
                // Гонг конца минуты речи вибрирует, когда комната шумная. Ставится вместе
                // с приложением, ничего не спрашивает у ведущего и не даёт доступа ни к чему,
                // кроме моторчика. Единственное разрешение, взятое решением.
                "android.permission.VIBRATE",
                "me.strlnkv.mafia.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
            ),
            permissions,
        )
    }

    /**
     * Cloud backup is excluded, device transfer is not.
     *
     * The attribute was absent from every manifest of the tree, and that is not "off" —
     * it is "the platform decides", and by default the platform decides "yes": Auto Backup
     * runs, and `mafia.db`, holding the club's evenings, leaves for the account's cloud. The
     * app makes no request of its own, so none of this is visible in the code.
     */
    @Test
    fun `cloud backup is excluded, but a transfer to a new phone is allowed`() {
        val merged = mergedManifest()
        assertTrue(
            """android:allowBackup="true"""" in merged,
            "allowBackup is not declared: the platform decides for us, and by default it decides yes",
        )
        assertTrue(
            """android:dataExtractionRules="@xml/data_extraction_rules"""" in merged,
            "extraction rules are not declared: cloud backup and device transfer are indistinguishable",
        )
        val rules = File("src/main/res/xml/data_extraction_rules.xml").readText()
        assertTrue(
            "<cloud-backup>" in rules && "<exclude" in rules,
            "cloud backup is not excluded — the club's archive will leave for the account",
        )
        assertTrue(
            "<device-transfer>" in rules,
            "transfer to a new phone is not declared: the one case the copy exists for",
        )
    }

    /**
     * Слитый манифест debug-варианта. Путь ищем, а не зашиваем: AGP уже переносил его между
     * версиями (`merged_manifest` появился отдельно от старого `merged_manifests`), и он ещё раз
     * переедет. Пусто или несколько находок — повод упасть громко: тест, который в этом случае
     * тихо читает пустую строку, проверяет уже не тот манифест, что едет в APK, а ничего.
     */
    private fun mergedManifest(): String {
        val root = File("build/intermediates/merged_manifest")
        val candidates = root.walkTopDown()
            .filter { it.isFile && it.name == "AndroidManifest.xml" && "debug" in it.path }
            .toList()

        check(candidates.isNotEmpty()) {
            "не нашёл слитый манифест debug-варианта под ${root.path} — " +
                "перед тестом должен отработать processDebugMainManifest"
        }
        check(candidates.size == 1) {
            "нашёл несколько слитых манифестов debug-варианта: ${candidates.map { it.path }} — " +
                "непонятно, какой из них реально едет в APK"
        }

        return candidates.single().readText()
    }

    /**
     * **У отладки нет своего ярлыка** — решение владельца.
     *
     * Второй значок рядом с «Мафией» читался вторым приложением: отладка — часть этого,
     * а не соседнее. Дверь одна и живёт в настройках (`DebugDoor`), а активность заводится
     * только в debug-манифесте, которого в release нет вовсе.
     *
     * Проверка смотрит **отладочный** манифест: в основном её активности и не бывало,
     * и запрет там ничего не держал бы.
     */
    @Test
    fun `у отладочной активности нет ярлыка на рабочем столе`() {
        val debug = File("src/debug/AndroidManifest.xml")
        check(debug.isFile) { "${debug.path} не найден — проверять нечего" }
        val text = debug.readText()
        assertTrue(
            "android.intent.category.LAUNCHER" !in text,
            "отладке вернули ярлык — на рабочем столе снова два значка одного приложения",
        )
    }

    /**
     * Only what was decided to be open is open.
     *
     * The check reads the **merged** manifest, not the source one: an exported component
     * can arrive from a dependency, and by how merging works `src/debug` never holds it.
     * A substring check does not catch that — one occurrence of `exported="false"` in the
     * file used to make any addition green forever.
     */
    @Test
    fun `only the main activity is exported`() {
        val exported = Regex(
            """<(activity|service|receiver|provider)[^>]*?android:name="([^"]+)"[^>]*?android:exported="true"""",
            RegexOption.DOT_MATCHES_ALL,
        )
            .findAll(mergedManifest())
            .map { it.groupValues[2] }
            .toSet()

        assertEquals(
            setOf(
                // The one door open from outside: the launcher opens it.
                "me.strlnkv.mafia.app.MainActivity",
                // Arrives with Compose, guarded by a signature-level permission: reachable
                // only from shell and system, invisible to a user-installed app.
                "androidx.profileinstaller.ProfileInstallReceiver",
            ),
            exported,
            "a component nobody chose to open is open from outside: " +
                "exported arrives from a dependency",
        )
    }
}
