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
        val state = AppState().go(Screen.Seating).back()
        assertEquals(Screen.Main, state.screen)
    }

    /**
     * **С корневого экрана «назад» приложение не берёт вовсе.**
     *
     * Пока оно закрывало себя само, система не видела жеста, и предиктивный «назад»
     * Android 16 показать было нечего: вместо кадра, где из-под уезжающего окна видно
     * домашний экран, телефон просто гасил окно. Теперь жест уходит системе, и закрывает
     * приложение она — своей анимацией и со своим возвратом, если палец отпустили
     * на полпути.
     */
    @Test
    fun `back from the main screen is the system's, not ours`() {
        assertTrue(AppState().exitsOnBack, "жест с главного экрана снова забирает приложение")
        assertEquals(AppState(), AppState().back(), "«назад» на главной не меняет состояние — его там не ловят")
    }

    /** Внутри приложения жест наш: под текущим экраном стоит предыдущий. */
    @Test
    fun `back inside the app stays ours`() {
        val inner = AppState().go(Screen.Seating)

        assertFalse(inner.exitsOnBack, "жест внутри приложения отдали системе — экран закроется вместе с партией")
        assertEquals(Screen.Main, inner.back().screen)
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
        assertFalse(state.exitsOnBack, "жест внутри партии отдали системе — она закроет приложение посреди ночи")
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
