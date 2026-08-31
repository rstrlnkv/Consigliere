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
     * **Что едет — едет пространственной; что гаснет — эффектной.**
     *
     * Прежде здесь стояло правило «в тёмной половине без перелёта», и по нему фаза приходила,
     * встав как вкопанная: ведущий видел смену картинки, а не переход. Владелец правило снял —
     * ведущий не зритель, а навигатор, и движение помогает ему вести.
     *
     * Осталось деление схемы. Оно проверяется здесь, а не на списке пружин: движение,
     * добавленное завтра, попадёт под него само.
     */
    @Test
    fun `сдвиг едет пространственной пружиной, а гашение — эффектной`() {
        val moving = listOf(ScreenMotion.FORWARD, ScreenMotion.BACKWARD, ScreenMotion.PHASE)
        for (motion in moving) {
            assertTrue(
                motion.spring.overshoots,
                "$motion сдвигает экран пружиной ${motion.spring} — сдвиг без массы встанет как вкопанный",
            )
        }
        assertEquals(
            false,
            ScreenMotion.INTO_DARK.spring.overshoots,
            "вход в темноту — кроссфейд: перелёт по прозрачности читается миганием",
        )
    }

    /** Ни один переход не остался без движения: пары экранов классифицируются все. */
    @Test
    fun `у каждой пары экранов есть своё движение`() {
        val screens = listOf(
            Screen.Main, Screen.Club, Screen.Roles, Screen.RoleEditor, Screen.Archive,
            Screen.Settings, Screen.About, Screen.Rules, Screen.Stats, Screen.GameCard, Screen.TableSetup,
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
