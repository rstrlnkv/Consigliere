package me.strlnkv.mafia.app.main

import kotlin.test.Test
import kotlin.test.assertEquals
import me.strlnkv.mafia.engine.Phase

/**
 * Строки карточки продолжения.
 *
 * Клетка из двух слов не говорила ничего: ведущий, открывший приложение посреди партии,
 * видел «Продолжить партию» и не знал, где остановился. Фраза называет фазу и цену
 * ошибки — сколько человек ещё в игре.
 */
class MainStandingTest {

    /**
     * Архив называет фазу иначе («на четвёртой ночи»): там фраза стоит в конце
     * предложения про законченную партию. Здесь она заголовок карточки и стоит первой.
     */
    @Test
    fun `фаза называется по-человечески`() {
        assertEquals("Ночь 3", standingPhase(Phase.Night(3)))
        assertEquals("День 2", standingPhase(Phase.Day(2)))
        assertEquals("Голосование дня 2", standingPhase(Phase.Vote(2)))
        assertEquals("Раздача ролей", standingPhase(Phase.RoleAssignment))
    }

    /** Живые называются дробью: одно число не говорит, много это или мало. */
    @Test
    fun `живые называются дробью`() {
        assertEquals("живых 7 из 10", standingAlive(alive = 7, total = 10))
    }
}
