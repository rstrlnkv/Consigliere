package me.strlnkv.mafia.app.common

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppState
import me.strlnkv.mafia.app.Screen

/**
 * §9б: переходов три, и различает их **свет**, а не экран.
 *
 * Проверки здесь ходят по настоящим переходам `AppState`, а не по парам экранов, выписанным
 * руками: направление выводится из глубины стека возврата, и список пар не показал бы, что
 * `startGame` его обнуляет.
 */
class ScreenMotionTest {

    private val main = AppState()

    /** Весь путь ведущего от главного экрана до первой ночи — теми же вызовами, что в коде. */
    private val setup = main.go(Screen.TableSetup)
    private val seating = setup.go(Screen.Seating)
    private val dealing = seating.go(Screen.Dealing)
    private val night = dealing.startGame()

    @Test
    fun `при свете экраны сменяются общей осью, и направление берётся из стека`() {
        assertEquals(ScreenMotion.FORWARD, screenMotion(main, setup))
        assertEquals(ScreenMotion.FORWARD, screenMotion(setup, seating))

        // `back()` укорачивает стек — этого достаточно, чтобы отличить возврат от захода.
        assertEquals(ScreenMotion.BACKWARD, screenMotion(seating, seating.back()))
        assertEquals(ScreenMotion.BACKWARD, screenMotion(setup, setup.back()))
    }

    /**
     * **Границу света держит раздача, а не `inGame`.** Партия начинается позже — на раздаче
     * `inGame` ещё false, — а лампы гасят раньше: карточки роли показывают уже в темноте.
     * Считать границу по `inGame` значило бы поставить кроссфейд на экран позже.
     */
    @Test
    fun `лампы гасят на входе в раздачу, а не когда началась партия`() {
        assertEquals(false, seating.inGame)
        assertEquals(false, dealing.inGame, "партия ещё не началась — а свет уже погашен")

        assertEquals(ScreenMotion.INTO_DARK, screenMotion(seating, dealing))
        assertEquals(
            ScreenMotion.PHASE,
            screenMotion(dealing, night),
            "раздача и ночь обе в темноте: между ними фаза, а не граница",
        )
    }

    @Test
    fun `между фазами партии время идёт вперёд`() {
        val summary = night.go(Screen.NightSummary)
        val vote = summary.go(Screen.Vote)
        val over = vote.finishGame()

        assertEquals(ScreenMotion.PHASE, screenMotion(night, summary))
        assertEquals(ScreenMotion.PHASE, screenMotion(summary, vote))
        assertEquals(ScreenMotion.PHASE, screenMotion(vote, over))
    }

    /**
     * Конец партии возвращает свет **тем же движением**, каким его убрали. Асимметрия здесь
     * читалась бы как «мы куда-то вышли», а ведущий возвращается туда же, откуда начал.
     */
    @Test
    fun `конец партии возвращает свет тем же движением`() {
        val over = night.go(Screen.NightSummary).finishGame()
        assertEquals(ScreenMotion.INTO_DARK, screenMotion(over, over.go(Screen.Main)))
        assertEquals(false, over.go(Screen.Main).inGame)
    }

    /**
     * Правило §9 про игровые экраны выводится из физики, а не назначается: **разрешено ровно
     * то, что не умеет промахиваться мимо цели.** Перелёт обещает, что вещь сейчас переедет,
     * и в темноте ведущий это движение пережидает.
     */
    @Test
    fun `движения тёмной половины не умеют промахиваться мимо цели`() {
        assertTrue(ScreenMotion.INTO_DARK.allowedInTheDark, "вход в темноту сам себе не разрешён")
        assertTrue(ScreenMotion.PHASE.allowedInTheDark)

        assertEquals(false, ScreenMotion.FORWARD.allowedInTheDark, "общая ось перелетает — ей в темноте нечего делать")
        assertEquals(false, ScreenMotion.BACKWARD.allowedInTheDark)
    }

    /** Ни один переход не остался без движения: пары экранов классифицируются все. */
    @Test
    fun `у каждой пары экранов есть своё движение`() {
        val screens = listOf(
            Screen.Main, Screen.Club, Screen.Roles, Screen.RoleEditor, Screen.Archive,
            Screen.Settings, Screen.About, Screen.Stats, Screen.GameCard, Screen.TableSetup,
            Screen.Seating, Screen.Dealing, Screen.Night, Screen.NightSummary, Screen.Vote,
            Screen.GameOver,
        )
        val seen = mutableSetOf<ScreenMotion>()
        for (a in screens) {
            for (b in screens) {
                if (a == b) continue
                seen += screenMotion(AppState(screen = a), AppState(screen = b))
            }
        }
        assertEquals(
            setOf(ScreenMotion.FORWARD, ScreenMotion.INTO_DARK, ScreenMotion.PHASE),
            seen,
            "на пустых стеках возврата не бывает — три движения из четырёх и должны встретиться",
        )
    }
}
