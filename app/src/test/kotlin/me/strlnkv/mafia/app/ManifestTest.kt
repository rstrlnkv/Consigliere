package me.strlnkv.mafia.app

import java.io.File
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ManifestTest {

    private val manifest = File("src/main/AndroidManifest.xml").readText()

    @Test
    fun `the app asks for no permissions at all`() {
        // Приложение ничего не читает и никуда не ходит. Любое разрешение здесь —
        // повод объясниться, а не строчка, которую дописали заодно.
        assertFalse(manifest.contains("uses-permission"), "приложению не нужно ни одно разрешение")
    }

    @Test
    fun `the app is portrait only`() {
        assertTrue(manifest.contains("android:screenOrientation=\"portrait\""))
    }
}
