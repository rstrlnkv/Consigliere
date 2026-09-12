package me.strlnkv.mafia.app.club

import me.strlnkv.mafia.data.ClubPlayer
import me.strlnkv.mafia.data.Gender
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlayerDraftTest {

    @Test
    fun `typing the name fills the table name and the second form`() {
        val draft = PlayerDraft().withName("Лена")

        assertEquals("Лена", draft.shortName)
        assertEquals("Лену", draft.accusative)
    }

    @Test
    fun `a table name written by hand survives further typing in the name`() {
        val draft = PlayerDraft().withName("Александра").withShortName("Саша").withName("Александра Т.")

        assertEquals("Саша", draft.shortName, "подстановка не должна затирать то, что ведущий написал руками")
        assertEquals("Александра Т.", draft.name)
    }

    @Test
    fun `a second form written by hand survives further typing in the name`() {
        val draft = PlayerDraft().withName("Пётр").withAccusative("Петра").withName("Пётр С.")

        assertEquals("Петра", draft.accusative, "правило грубое, и его правка — последнее слово")
    }

    @Test
    fun `the card of a player who is already in the club keeps what is stored`() {
        val stored = ClubPlayer(
            id = "p1",
            name = "Пётр",
            shortName = "Петя",
            accusative = "Петра",
            gender = Gender.MALE,
            active = true,
        )

        val draft = PlayerDraft.of(stored).withName("Пётр С.")

        assertEquals("Петя", draft.shortName, "открытая карточка — это правка руками, а не повод пересчитать")
        assertEquals("Петра", draft.accusative)
        assertEquals(Gender.MALE, draft.gender)
    }

    @Test
    fun `a new player is not saved until the gender has been asked`() {
        val draft = PlayerDraft().withName("Саша")

        assertNull(draft.gender, "«Саша» — ровно тот случай, на котором ломается любое правило")
        assertFalse(draft.readyToAdd, "род спрашивается, а не угадывается: один тап дешевле ошибки вслух")
        assertTrue(draft.withGender(Gender.FEMALE).readyToAdd)
    }

    @Test
    fun `a nameless card is not saved`() {
        assertFalse(PlayerDraft().withGender(Gender.MALE).readyToAdd)
        assertFalse(PlayerDraft().withName("   ").withGender(Gender.MALE).readyToAdd)
        // Task 19, Stage 5, part B: `readyToEdit` refuses the same blank name — the screen's
        // confirm button reads it (ClubScreen.kt), so this is not met at `PlayerRepository`'s
        // own refusal in ordinary use.
        assertFalse(PlayerDraft().withName("   ").withGender(Gender.MALE).readyToEdit)
    }

    /**
     * **Правило падежа к фамилии не подпускается.** Оно однажды уже испортило семь записей
     * из девяти («Annaа»), и фамилия — первое, что напрашивалось бы просклонять: «потерял
     * Александру Петрову» звучит правильнее, чем «потерял Александру». Но вторая форма
     * произносится вслух за столом, а фамилия за столом не звучит вовсе.
     */
    @Test
    fun `the surname does not touch the second form or the table name`() {
        val draft = PlayerDraft().withName("Александра").withSurname("Петрова")

        assertEquals("Петрова", draft.surname)
        assertEquals("Александру", draft.accusative, "фамилия проехала через правило падежа")
        assertEquals("Александра", draft.shortName, "фамилия уехала за стол")
    }

    /** Имя правят — фамилия остаётся: подставлять её не из чего, и стирать её незачем. */
    @Test
    fun `typing in the name leaves the surname alone`() {
        val draft = PlayerDraft().withName("Александра").withSurname("Петрова").withName("Саша")

        assertEquals("Петрова", draft.surname, "правка имени стёрла фамилию")
        assertEquals("Саша", draft.name)
    }

    /** Карточка заведённого игрока открывается с его фамилией, а не пустой. */
    @Test
    fun `the card of a player in the club opens with their surname`() {
        val stored = ClubPlayer(
            id = "p1",
            name = "Александра",
            shortName = "Саша",
            accusative = "Александру",
            surname = "Петрова",
            active = true,
        )

        assertEquals("Петрова", PlayerDraft.of(stored).surname)
    }

    /**
     * Фамилию не спрашивают, и требовать её нельзя ни при заведении, ни при правке: у клуба,
     * который её никогда не заполнял, иначе перестала бы сохраняться каждая карточка.
     */
    @Test
    fun `a card without a surname is still ready to be saved`() {
        val draft = PlayerDraft().withName("Лена").withGender(Gender.FEMALE)

        assertEquals("", draft.surname)
        assertTrue(draft.readyToAdd, "фамилия не спрошена — это обычное состояние, а не незаполненная форма")
        assertTrue(draft.readyToEdit)
    }

    @Test
    fun `an old player without a gender may be edited without inventing one`() {
        val stored = ClubPlayer(id = "p1", name = "Валя", shortName = "Валя", accusative = "Валю", active = true)

        val draft = PlayerDraft.of(stored)

        assertNull(draft.gender)
        assertTrue(draft.readyToEdit, "карточка игрока из старой базы должна сохраняться и с пустым родом")
    }
}
