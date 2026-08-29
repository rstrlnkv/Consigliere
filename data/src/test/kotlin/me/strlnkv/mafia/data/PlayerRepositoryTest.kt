package me.strlnkv.mafia.data

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class PlayerRepositoryTest {

    private fun repo() = testDatabase().let { RoomPlayerRepository(it.players()) }

    @Test
    fun `an added player comes back from the club`() = runTest {
        val repo = repo()
        val added = repo.add("Аня")

        assertEquals(listOf(added), repo.observeAll().first())
        assertTrue(added.active)
    }

    @Test
    fun `players come back in the order they were added`() = runTest {
        val repo = repo()
        repo.add("Аня"); repo.add("Боря"); repo.add("Вика")

        assertEquals(listOf("Аня", "Боря", "Вика"), repo.observeAll().first().map { it.name })
    }

    @Test
    fun `renaming keeps the identity`() = runTest {
        val repo = repo()
        val added = repo.add("Аня")
        repo.rename(added.id, "Анна")

        val all = repo.observeAll().first()
        assertEquals(1, all.size)
        assertEquals(added.id, all.single().id, "переименование не должно заводить нового человека")
        assertEquals("Анна", all.single().name)
    }

    @Test
    fun `a retired player leaves the club but keeps their id`() = runTest {
        val repo = repo()
        val added = repo.add("Аня")
        repo.retire(added.id)

        assertEquals(emptyList(), repo.observeActive().first())
        assertEquals(listOf(added.id), repo.observeAll().first().map { it.id })
    }

    @Test
    fun `unretiring brings a player back to the active club`() = runTest {
        val repo = repo()
        val added = repo.add("Аня")
        repo.retire(added.id)

        repo.unretire(added.id)

        assertEquals(listOf(added.id), repo.observeActive().first().map { it.id }, "промах пальцем не должен быть окончательным")
    }

    @Test
    fun `a blank name is refused`() = runTest {
        assertFailsWith<IllegalArgumentException> { repo().add("   ") }
    }

    @Test
    fun `two people may share a name`() = runTest {
        val repo = repo()
        val first = repo.add("Миша")
        val second = repo.add("Миша")

        assertTrue(first.id != second.id, "тёзки — разные люди, и статистика у них разная")
    }
}
