package me.strlnkv.mafia.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AppStateTest {

    @Test
    fun `the app opens on the main screen`() {
        assertEquals(Screen.Main, AppState().screen)
    }

    @Test
    fun `going somewhere and back returns to where you were`() {
        val state = AppState().go(Screen.Club).back()
        assertEquals(Screen.Main, state.screen)
    }

    @Test
    fun `back from the main screen leaves the app`() {
        assertTrue(AppState().back().leaving, "нажатие «назад» на главной должно закрывать приложение")
    }

    @Test
    fun `starting a game clears the way back into setup`() {
        // Из ночи некуда «назад»: стол собран, роли розданы, и вернуться в настройку
        // значит потерять партию. Отмена хода — отдельная кнопка внутри ночи.
        val state = AppState()
            .go(Screen.TableSetup)
            .go(Screen.Seating)
            .go(Screen.Dealing)
            .startGame()

        assertEquals(Screen.Night, state.screen)
        assertTrue(state.back().screen == Screen.Night, "из партии назад не выходят")
        assertFalse(state.back().leaving)
    }

    @Test
    fun `the shield covers whatever screen you are on`() {
        val state = AppState().go(Screen.Night).shield(true)

        assertTrue(state.shielded)
        assertEquals(Screen.Night, state.screen, "ширма закрывает экран, а не меняет его")
    }

    @Test
    fun `back lowers the shield before doing anything else`() {
        val state = AppState().go(Screen.Club).shield(true).back()

        assertFalse(state.shielded)
        assertEquals(Screen.Club, state.screen, "первое «назад» убирает ширму, а не уводит с экрана")
    }

    @Test
    fun `finishing a game goes to the result and cannot be backed out of`() {
        val state = AppState().startGame().finishGame()

        assertEquals(Screen.GameOver, state.screen)
        assertEquals(Screen.GameOver, state.back().screen)
    }

    @Test
    fun `leaving the result returns to the main screen with no game`() {
        val state = AppState().startGame().finishGame().go(Screen.Main)

        assertEquals(Screen.Main, state.screen)
        assertFalse(state.inGame)
    }
}
