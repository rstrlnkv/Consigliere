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
        if (!debug.isFile) return
        val text = debug.readText()
        assertTrue(
            "android.intent.category.LAUNCHER" !in text,
            "отладке вернули ярлык — на рабочем столе снова два значка одного приложения",
        )
        assertTrue(
            "android:exported=\"false\"" in text,
            "отладочная активность снова открыта наружу: её запускает само приложение, и снаружи её звать некому",
        )
    }
}
