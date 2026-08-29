package me.strlnkv.mafia.app.night

import me.strlnkv.mafia.engine.Actor
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.NightStep
import me.strlnkv.mafia.engine.SeatNo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NightDraftTest {

    private val shot = NightStep(BuiltInRoles.MAFIA, 0, Actor.FACTION, listOf(SeatNo(1), SeatNo(2)))
    private val check = NightStep(BuiltInRoles.SHERIFF, 0, Actor.SOLO, listOf(SeatNo(3)))

    @Test
    fun `a fresh draft starts on the first step with nothing chosen`() {
        val draft = NightDraft(listOf(shot, check))

        assertEquals(shot, draft.current)
        assertNull(draft.choiceFor(shot, SeatNo(1)))
        assertTrue(draft.actions().isEmpty())
    }

    @Test
    fun `going back and forth keeps the choices`() {
        val draft = NightDraft(listOf(shot, check))
            .choose(shot, SeatNo(1), target = SeatNo(4))
            .next()
            .choose(check, SeatNo(3), target = SeatNo(1))
            .previous()

        assertEquals(shot, draft.current)
        assertEquals(SeatNo(4), draft.choiceFor(shot, SeatNo(1)), "шаг назад не должен стирать выбор")
    }

    @Test
    fun `choosing again on the same step replaces the choice`() {
        val draft = NightDraft(listOf(shot))
            .choose(shot, SeatNo(1), SeatNo(4))
            .choose(shot, SeatNo(1), SeatNo(5))

        assertEquals(1, draft.actions().size, "мафия стреляет один раз, а не два")
        assertEquals(SeatNo(5), draft.actions().single().target)
    }

    @Test
    fun `a collective step records one claim whoever submits it`() {
        val draft = NightDraft(listOf(shot))
            .choose(shot, SeatNo(1), SeatNo(4))
            .choose(shot, SeatNo(2), SeatNo(5))

        assertEquals(1, draft.actions().size, "коллективный шаг — одна заявка на фракцию")
        assertEquals(SeatNo(5), draft.actions().single().target)
    }

    @Test
    fun `a solo step records one claim per holder`() {
        val twoDoctors = NightStep(BuiltInRoles.DOCTOR, 0, Actor.SOLO, listOf(SeatNo(1), SeatNo(2)))
        val draft = NightDraft(listOf(twoDoctors))
            .choose(twoDoctors, SeatNo(1), SeatNo(3))
            .choose(twoDoctors, SeatNo(2), SeatNo(4))

        assertEquals(2, draft.actions().size, "двух докторов спрашивают по очереди")
    }

    @Test
    fun `a skipped step contributes nothing`() {
        val draft = NightDraft(listOf(shot, check)).next().next()

        assertTrue(draft.finished)
        assertTrue(draft.actions().isEmpty(), "отказ от хода — это отсутствие заявки")
    }

    @Test
    fun `clearing a choice removes the claim`() {
        val draft = NightDraft(listOf(shot))
            .choose(shot, SeatNo(1), SeatNo(4))
            .clear(shot, SeatNo(1))

        assertTrue(draft.actions().isEmpty())
    }

    @Test
    fun `an empty plan is finished from the start`() {
        // Ночь знакомства: шагов нет, сводить можно сразу.
        assertTrue(NightDraft(emptyList()).finished)
    }
}
