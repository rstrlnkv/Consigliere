package me.strlnkv.mafia.app.common

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import me.strlnkv.mafia.data.ClubPlayer
import me.strlnkv.mafia.data.Gender
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.Game
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.RoleId
import me.strlnkv.mafia.engine.Seat
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.TableConfig

/**
 * Согласование с родом — и, главное, поведение там, где рода нет.
 *
 * Состояний ровно четыре, и все четыре встречаются за одним столом: мужчина из клуба,
 * женщина из клуба, старая запись клуба без ответа про род и гость, которого в клубе нет
 * вовсе. Первые два — то, ради чего поле заводилось; вторые два — то, из-за чего его нельзя
 * читать как «мужской по умолчанию».
 */
class GenderedTest {

    private val catalog = RoleCatalog.builtIn()

    private val phrase = GenderedPhrase(
        masculine = "изгнан в день 1",
        feminine = "изгнана в день 1",
        genderless = "голосование, день 1",
    )

    // ── Три формы ────────────────────────────────────────────────────────────────

    @Test
    fun `мужской и женский род дают свои формы`() {
        assertEquals("изгнан в день 1", phrase.forGender(Gender.MALE))
        assertEquals("изгнана в день 1", phrase.forGender(Gender.FEMALE))
    }

    /**
     * Главная строка этого файла. «Не спрошено» — не «мужской»: иначе первое же женское имя
     * даёт «Лена изгнан», и услышит это стол, а не лог.
     */
    @Test
    fun `род не спрошен — конструкция без рода, а не мужская форма`() {
        assertEquals("голосование, день 1", phrase.forGender(null))
    }

    /** Форма без рода обязана быть **другой** конструкцией, а не копией мужской. */
    @Test
    fun `форма без рода не повторяет мужскую`() {
        assertFalse(phrase.genderless == phrase.masculine, "это мужская форма под другим именем")
        assertFalse(phrase.genderless == phrase.feminine)
    }

    // ── Роль ─────────────────────────────────────────────────────────────────────

    /**
     * Пример на literal-именах, а не на `catalog.role(CIVILIAN)`: в английском каталоге
     * второй формы нет ни у одной встроенной роли (`RoleCatalogTest`), и это законно —
     * форму приносит языковой пакет, а не сам движок. Функции всё равно, откуда пара пришла.
     */
    @Test
    fun `роль согласуется с женщиной, когда вторая форма есть`() {
        assertEquals("Мирная", roleNameFor("Мирный", "Мирная", Gender.FEMALE))
        assertEquals("Мирный", roleNameFor("Мирный", "Мирная", Gender.MALE))
        assertEquals("Мирный", roleNameFor("Мирный", "Мирная", null))
    }

    /**
     * Пустая `nameFeminine` — это «заполнять нечего», а не «забыли»: женского рода
     * у «шерифа» в русском нет, и выдуманная «шерифка» была бы хуже несогласованного
     * «шерифа».
     */
    @Test
    fun `у роли без второй формы остаётся одна — и для женщины тоже`() {
        val sheriff = catalog.role(BuiltInRoles.SHERIFF)
        assertNull(sheriff.nameFeminine, "предпосылка теста: у «шерифа» второй формы нет")

        assertEquals("Sheriff", roleNameFor(sheriff.name, sheriff.nameFeminine, Gender.FEMALE))
    }

    /** Пустая строка — то же самое, что её отсутствие: самодельная роль хранит её так. */
    @Test
    fun `пустая вторая форма роли равна её отсутствию`() {
        assertEquals("Мирный", roleNameFor("Мирный", "", Gender.FEMALE))
        assertEquals("Мирный", roleNameFor("Мирный", "   ", Gender.FEMALE))
    }

    // ── Род по местам стола ──────────────────────────────────────────────────────

    @Test
    fun `род берётся из клуба по playerId, а гость остаётся без рода`() {
        val lena = club("лена", Gender.FEMALE)
        val gleb = club("глеб", Gender.MALE)
        val sasha = club("саша", gender = null)
        val game = game(
            Seat(SeatNo(1), "Лена", lena.id),
            Seat(SeatNo(2), "Глеб", gleb.id),
            Seat(SeatNo(3), "Саша", sasha.id),
            Seat(SeatNo(4), "Гость"),
        )

        val genders = gendersBySeat(game.events, listOf(lena, gleb, sasha))

        assertEquals(Gender.FEMALE, genders[SeatNo(1)])
        assertEquals(Gender.MALE, genders[SeatNo(2)])
        assertNull(genders[SeatNo(3)], "старая запись клуба без рода — это «не спрошено»")
        assertNull(genders[SeatNo(4)], "у гостя записи в клубе нет вовсе")
    }

    /**
     * Игрок, которого в переданном клубе нет, — тоже «не спрошено», а не сбой: клуб
     * читается сегодняшний, а партия могла быть сыграна кем угодно.
     */
    @Test
    fun `место с чужим playerId остаётся без рода`() {
        val game = game(Seat(SeatNo(1), "Кто-то", "нет-такого"))

        assertTrue(gendersBySeat(game.events, listOf(club("лена", Gender.FEMALE))).isEmpty())
    }

    @Test
    fun `без события стола род взять неоткуда, и это не падение`() {
        assertTrue(gendersBySeat(emptyList(), listOf(club("лена", Gender.FEMALE))).isEmpty())
    }

    private fun club(id: String, gender: Gender?) =
        ClubPlayer(id = id, name = id, gender = gender, active = true)

    private fun game(vararg seats: Seat): Game {
        val roles: List<RoleId> = List(seats.size) { BuiltInRoles.CIVILIAN }
        val roster = roles.groupingBy { it }.eachCount()
        val game = Game(catalog)
        game.start(TableConfig(roster), seats.toList(), roster.keys.map(catalog::role))
        return game
    }
}
