package me.strlnkv.mafia.app.settings

import io.github.rstrlnkv.changelog.historyText
import io.github.rstrlnkv.changelog.initialVersion
import io.github.rstrlnkv.changelog.readChangelog
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ReleaseHistoryTest {
    @Test
    fun `both histories retain dated groups and the migration guide`() {
        val histories = listOf("../CHANGELOG.md", "../CHANGELOG.ru.md").map { readChangelog(File(it).readText()) }
        assertEquals(
            histories.first().map { it.version to it.date },
            histories.last().map { it.version to it.date },
        )
        for (history in histories) {
            assertTrue(history.none { it.version.equals("Unreleased", ignoreCase = true) })
            val first = history.single { it.version == "0.2.1" }
            assertTrue(first.groups.single().paragraphs.single().isNotBlank())
            val migration = history.single { it.version == "0.3.0" }
            assertTrue(migration.groups.all { it.title.isNotBlank() && it.items.isNotEmpty() })
            val links = migration.items.flatMap(::historyText).mapNotNull { it.readmeAnchor }
            assertEquals(listOf("moving-from-021-or-a-debug-build"), links)
            assertEquals(first.version, history.initialVersion(first.version))
        }
    }
}
