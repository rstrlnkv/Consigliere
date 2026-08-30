package me.strlnkv.mafia.data

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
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
    fun `the table name and the second form are saved as they were given`() = runTest {
        val repo = repo()
        val added = repo.add("Александра", shortName = "Саша", accusative = "Александру", gender = Gender.FEMALE)

        val stored = repo.observeAll().first().single()
        assertEquals(added, stored)
        assertEquals("Саша", stored.shortName, "за столом её зовут не паспортным именем")
        assertEquals("Александру", stored.accusative)
        assertEquals(Gender.FEMALE, stored.gender)
    }

    @Test
    fun `a player added without a gender has none, not a guessed one`() = runTest {
        val repo = repo()
        repo.add("Женя")

        assertNull(repo.observeAll().first().single().gender, "род спрашивается, а не угадывается по имени")
    }

    @Test
    fun `editing the card saves every field and keeps the identity`() = runTest {
        val repo = repo()
        val added = repo.add("Пётр", shortName = "Пётр", accusative = "Пётра", gender = null)

        repo.edit(added.id, name = "Пётр", shortName = "Петя", accusative = "Петра", surname = "", gender = Gender.MALE)

        val stored = repo.observeAll().first().single()
        assertEquals(added.id, stored.id, "правка карточки не должна заводить нового человека")
        assertEquals("Петя", stored.shortName)
        assertEquals("Петра", stored.accusative, "правило даёт «Пётра», и рука ведущего это чинит")
        assertEquals(Gender.MALE, stored.gender)
    }

    /**
     * **Сторож на пропущенную колонку.** Поле, добавленное в модель и на экран, но забытое
     * в хранилище, не роняет ни одной проверки: фальшивый репозиторий гоняет всё в памяти
     * и возвращает то, что ему дали. Этот проект такое уже оплатил на настройках, и с тех пор
     * в `SettingsRepositoryTest` стоит такой же обход полей отражением.
     *
     * Обход, а не список: список полей, написанный руками, стареет в тот день, когда
     * добавляют следующее, — и стареет молча.
     *
     * Проверяется два утверждения на каждое поле:
     *
     * 1. записанное значение **отличается от умолчания** — иначе поле, которое не доехало
     *    до базы, совпало бы по случайности и проверка прошла бы на пустом месте;
     * 2. записанное значение **пережило чтение из базы** — то есть у поля есть своя колонка,
     *    и `INSERT` её заполняет.
     *
     * Отражение Java, а не Kotlin: `kotlin-reflect` на пути классов тестов нет, и тащить его
     * ради одного обхода дороже, чем прочитать поля дата-класса напрямую.
     */
    @Test
    fun `every field of the card reaches the database and comes back`() = runTest {
        val repo = repo()
        val added = repo.add(
            name = "Александра",
            shortName = "Саша",
            accusative = "Александру",
            surname = "Петрова",
            gender = Gender.FEMALE,
        )
        // Отставка — единственный способ развести `active` с умолчанием `true`.
        repo.retire(added.id)
        val written = added.copy(active = false)

        val stored = repo.observeAll().first().single()

        // «Не спрашивали» по всем полям сразу: имя пустое, короткое имя и вторая форма
        // равны ему, фамилии нет, род не спрошен, игрок действующий.
        val untouched = ClubPlayer(id = "", name = "", active = true)
        val fields = ClubPlayer::class.java.declaredFields.filterNot { it.isSynthetic }
        assertTrue(fields.size >= 7, "полей карточки стало меньше семи — сторож смотрит не туда")

        for (field in fields) {
            field.isAccessible = true
            assertNotEquals(
                field.get(untouched),
                field.get(written),
                "поле `${field.name}` записано умолчанием: без колонки оно совпало бы по случайности",
            )
            assertEquals(
                field.get(written),
                field.get(stored),
                "поле `${field.name}` не вернулось из базы: скорее всего у него нет своей колонки",
            )
        }
    }

    /**
     * То же самое по второй двери. `add` и `edit` пишут карточку разными запросами, и колонку
     * забывают в них по отдельности: `INSERT` перечисляет поля сам, `UPDATE` — руками.
     */
    @Test
    fun `every field of the card survives an edit`() = runTest {
        val repo = repo()
        val added = repo.add("Аня")

        repo.edit(
            id = added.id,
            name = "Александра",
            shortName = "Саша",
            accusative = "Александру",
            surname = "Петрова",
            gender = Gender.FEMALE,
        )
        val written = added.copy(
            name = "Александра",
            shortName = "Саша",
            accusative = "Александру",
            surname = "Петрова",
            gender = Gender.FEMALE,
        )

        val stored = repo.observeAll().first().single()

        val fields = ClubPlayer::class.java.declaredFields.filterNot { it.isSynthetic }
        assertTrue(fields.size >= 7, "полей карточки стало меньше семи — сторож смотрит не туда")

        for (field in fields) {
            field.isAccessible = true
            assertEquals(
                field.get(written),
                field.get(stored),
                "поле `${field.name}` не пережило правку карточки: скорее всего его забыли в `UPDATE`",
            )
        }
    }

    /**
     * Удаление — не сильная отставка, а другое действие: карточки не остаётся вовсе,
     * и `unretire` вернуть её не может.
     */
    @Test
    fun `a deleted player leaves the club entirely`() = runTest {
        val repo = repo()
        val gone = repo.add("Аня")
        val stays = repo.add("Боря")

        repo.delete(gone.id)

        assertEquals(listOf(stays.id), repo.observeAll().first().map { it.id }, "удалённый остался в клубе")
        assertEquals(listOf(stays.id), repo.observeActive().first().map { it.id })
    }

    /** Уходит один. Соседи по таблице удаления не замечают. */
    @Test
    fun `deleting one player does not touch the others`() = runTest {
        val repo = repo()
        val first = repo.add("Аня", shortName = "Анька", accusative = "Аню", surname = "Орлова")
        val gone = repo.add("Боря")
        val third = repo.add("Вика")

        repo.delete(gone.id)

        assertEquals(listOf(first, third), repo.observeAll().first(), "у соседей поменялись карточки")
    }

    /**
     * Удаление того, кого уже нет, — не отказ. Два касания подряд по одной строке случаются
     * чаще, чем кажется, и падать на втором приложению незачем.
     */
    @Test
    fun `deleting someone who is already gone is not an error`() = runTest {
        val repo = repo()
        val gone = repo.add("Аня")

        repo.delete(gone.id)
        repo.delete(gone.id)

        assertEquals(emptyList(), repo.observeAll().first())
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

    /**
     * Фамилию не спрашивали — и подставлять на её место имя нечем. У короткого имени и второй
     * формы запасной вариант есть (имя как есть), у фамилии его нет: «Лена Лена» в списке клуба
     * было бы не умолчанием, а выдумкой.
     */
    @Test
    fun `a player added without a surname has none, not their name twice`() = runTest {
        val repo = repo()
        repo.add("Лена")

        val stored = repo.observeAll().first().single()
        assertEquals("", stored.surname, "фамилия не спрошена, и подставить на её место нечего")
        assertEquals("Лена", stored.fullName)
    }

    /** Пробелы вокруг фамилии обрезаются так же, как вокруг имени: «Лена  » — это «Лена». */
    @Test
    fun `a surname is trimmed like every other name`() = runTest {
        val repo = repo()
        val added = repo.add("Лена", surname = "  Петрова  ")

        assertEquals("Петрова", repo.observeAll().first().single().surname)
        assertEquals("Лена Петрова", added.fullName)
    }

    /** Тёзок различает фамилия — ради этого поле и заведено. */
    @Test
    fun `namesakes differ by their surname`() = runTest {
        val repo = repo()
        repo.add("Миша", surname = "Орлов")
        repo.add("Миша", surname = "Соколов")

        assertEquals(
            listOf("Миша Орлов", "Миша Соколов"),
            repo.observeAll().first().map { it.fullName },
        )
    }
}
