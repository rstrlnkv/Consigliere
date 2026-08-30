package me.strlnkv.mafia.app.setup

import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.Screen
import me.strlnkv.mafia.app.common.dimmed
import me.strlnkv.mafia.app.theme.MafiaSpring

/**
 * Возврат фишки — движение, а движение не видно ни в диффе, ни в стоп-кадре. Поэтому оно
 * прогоняется по кадрам здесь, а не проверяется глазами: до этой правки фишка при отпускании
 * пальца просто исчезала из-под него, и «исчезла» от «мгновенно вернулась» на снимке
 * не отличается никак.
 */
class SeatingMotionTest {

    private val from = Offset(100f, 100f)
    private val home = Offset(300f, 400f)

    /** Прогон полёта: кадры по 16 мс, пока фишка не села или пока не кончилось терпение. */
    private suspend fun fly(chip: TakenChip, frames: Int = 120): List<Offset> {
        val clock = BroadcastFrameClock()
        val track = mutableListOf<Offset>()
        chip.release(CoroutineScope(kotlin.coroutines.coroutineContext + clock), home, MafiaSpring.FAST_SPATIAL.spec())
        var nanos = 0L
        repeat(frames) {
            nanos += 16_000_000L
            clock.sendFrame(nanos)
            kotlinx.coroutines.yield()
            track += chip.at
            if (chip.index == null) return track
        }
        return track
    }

    @Test
    fun `отпущенная фишка возвращается на место, а не исчезает из-под пальца`() = runTest {
        val chip = TakenChip()
        chip.take(8, from)
        assertEquals(from, chip.at)

        val track = fly(chip)

        assertTrue(track.size > 1, "фишка села в первом же кадре — это исчезновение, а не возврат")
        assertNull(chip.index, "фишка так и не долетела: полёт не кончается")
        assertEquals(home.x, chip.at.x, 0.5f, "прилетела не туда по X")
        assertEquals(home.y, chip.at.y, 0.5f, "прилетела не туда по Y")
    }

    /**
     * **Возврат идёт `fastSpatial`, и это видно по перелёту.** Пружина недодемпфирована
     * (ζ = 0.6): она проезжает цель на 9.5 % и возвращается. Утверждение здесь не про имя
     * константы, а про след: подмени пружину на любую из трёх effects-пружин — и перелёта
     * в следе не станет.
     */
    @Test
    fun `возврат перелетает цель — то есть идёт пространственной пружиной`() = runTest {
        val chip = TakenChip()
        chip.take(8, from)

        val track = fly(chip)

        assertTrue(
            track.any { it.x > home.x + 1f },
            "фишка ни разу не проехала цель — возврат идёт не той пружиной",
        )
    }

    /** Взятие на лету отменяет возврат: фишку перехватили, а не отпустили дважды. */
    @Test
    fun `новое взятие отменяет начатый возврат`() = runTest {
        val chip = TakenChip()
        chip.take(8, from)
        val clock = BroadcastFrameClock()
        chip.release(CoroutineScope(kotlin.coroutines.coroutineContext + clock), home, MafiaSpring.FAST_SPATIAL.spec())
        clock.sendFrame(16_000_000L)
        kotlinx.coroutines.yield()

        chip.take(2, Offset(50f, 50f))
        repeat(120) {
            clock.sendFrame((it + 2) * 16_000_000L)
            kotlinx.coroutines.yield()
        }

        assertEquals(2, chip.index, "перехваченная фишка обязана остаться под пальцем")
        assertEquals(Offset(50f, 50f), chip.at, "отменённый полёт продолжил двигать фишку")
    }

    /** Палец не двигает летящую фишку: жест по ней уже кончился. */
    @Test
    fun `летящую фишку палец не двигает`() = runTest {
        val chip = TakenChip()
        chip.take(8, from)
        val clock = BroadcastFrameClock()
        chip.release(CoroutineScope(kotlin.coroutines.coroutineContext + clock), home, MafiaSpring.FAST_SPATIAL.spec())
        clock.sendFrame(16_000_000L)
        kotlinx.coroutines.yield()
        val inFlight = chip.at

        chip.drag(Offset(0f, 0f))

        assertEquals(inFlight, chip.at, "чужое перетаскивание вмешалось в полёт")
        chip.take(null, Offset.Zero) // недолетевшую фишку снимаем, иначе задача переживёт тест
    }

    /**
     * Фишка прилетает туда, где стоит лежащая, а не в центр ячейки: под фишкой строка имени,
     * и ячейка от этого ниже её. Ошибись здесь — и последний кадр возврата дёрнется вверх.
     */
    @Test
    fun `возврат целится в центр лежащей фишки, а не ячейки`() {
        val spots = TableSchema.spots(TableShape.WITH_HEADS, 10)
        val spot = spots.first { it.seatNo == 7 }

        assertEquals(8f, TableSchema.CHIP_RISE_DP, "фишка 44 в ячейке 60 стоит на 8 dp выше её центра")
        assertEquals(Offset(spot.x, spot.y - 8f), home(spots, 6))
    }

    // ── Против спеки ─────────────────────────────────────────────────────────────
    //
    // Пружины читаются из §9, а не пересказываются: документ и код правят разные руки,
    // а движение не видно ни в диффе, ни в стоп-кадре. Проверка не решает, кто прав, —
    // она не даёт им разойтись молча.

    @Test
    fun `движения экрана идут пружинами, которые называет §9`() {
        assertTrue(
            "| Смена формы стола | `defaultSpatial` |" in section,
            "§9 перестала называть пружину смены формы стола",
        )
        assertTrue(
            "| Возврат фишки при перетаскивании | `fastSpatial` |" in section,
            "§9 перестала называть пружину возврата фишки",
        )
        assertEquals(
            setOf(MafiaSpring.DEFAULT_SPATIAL.name, MafiaSpring.FAST_SPATIAL.name),
            MafiaSpring.entries.map { it.name }.filter { it in screen }.toSet(),
            "на рассадке стоят не те две пружины, что называет §9",
        )
    }

    /**
     * **Смена формы едет `defaultSpatial` целиком** — и места, и столешница. Проверяется
     * каждое обращение к `animateFloatAsState`: разъехаться им значит показать стол, который
     * приезжает отдельно от людей за ним.
     */
    @Test
    fun `всё, что едет при смене формы, едет одной пружиной`() {
        val calls = Regex("""animateFloatAsState\(""").findAll(screen).toList()
        assertTrue(calls.size >= 7, "нашлось всего ${calls.size} движений смены формы — было семь")
        val strays = calls
            .map { screen.substring(it.range.first, minOf(screen.length, it.range.first + 220)) }
            .filterNot { "MafiaSpring.DEFAULT_SPATIAL" in it }
        assertEquals(emptyList(), strays, "смена формы поехала чем-то ещё: $strays")
    }

    /**
     * **Перелёт здесь законен, и это выводится, а не назначается.** Обе пружины недодемпфированы;
     * разрешает их не вкус, а то, что рассадка идёт при свете: `ScreenMotion.dimmed` о ней
     * не знает, и `MotionTest` не держит её в списке игровых экранов.
     */
    @Test
    fun `перелёт на рассадке законен, потому что лампы горят`() {
        assertTrue(MafiaSpring.DEFAULT_SPATIAL.overshoots)
        assertTrue(MafiaSpring.FAST_SPATIAL.overshoots)
        assertFalse(Screen.Seating.dimmed, "рассадка ушла в темноту — перелёт с ней уйти не может")
    }

    /**
     * **Ключей у `remember` на этом экране нет ни одного, и эффектов тоже.** Правило пришло
     * из строки списка (`SeatingHintTest`), а возврат фишки — та же конструкция: анимация
     * просится в эффект со своим ключом, и он разошёлся бы с бесключевым состоянием жеста
     * ровно в кадр отпускания пальца. Тот же корень уже дал зависание голосования и утечку
     * роли на раздаче.
     *
     * `rememberCoroutineScope` исключение названное: у него нет ключа и нет перезапуска —
     * это область жизни композиции, а не эффект. Без неё полёт негде запустить вовсе.
     */
    @Test
    fun `на рассадке нет ни ключа у remember, ни эффекта на своём ключе`() {
        val code = withoutComments(screen)

        assertEquals(
            emptyList(),
            Regex("""remember\s*\([^)]""").findAll(code).map { it.value }.toList(),
            "`remember(ключ)` рядом с бесключевым состоянием жеста — тот самый корень",
        )
        assertEquals(
            emptyList(),
            Regex("""\b(?:LaunchedEffect|DisposableEffect|SideEffect|produceState)\s*\(""")
                .findAll(code).map { it.value }.toList(),
            "эффект перезапускается на своём ключе и расходится с состоянием жеста",
        )
        assertEquals(
            1,
            Regex("""rememberCoroutineScope\(""").findAll(code).count(),
            "область для полёта фишки нужна ровно одна",
        )
    }

    /** Тот же текст без комментариев: объяснение, почему тут нет ключей, не должно ловиться. */
    private fun withoutComments(text: String): String {
        val out = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            when {
                text.startsWith("//", i) -> while (i < text.length && text[i] != '\n') { out.append(' '); i++ }
                text.startsWith("/*", i) -> {
                    val close = text.indexOf("*/", i + 2).takeIf { it >= 0 }?.plus(2) ?: text.length
                    while (i < close) { out.append(if (text[i] == '\n') '\n' else ' '); i++ }
                }
                else -> { out.append(text[i]); i++ }
            }
        }
        return out.toString()
    }

    private val spec: String by lazy {
        var dir: java.io.File? = java.io.File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null && !java.io.File(dir, SPEC).isFile) dir = dir.parentFile
        val root = dir ?: java.io.File(".")
        java.io.File(root, SPEC).readText()
    }

    /** Раздел 9 целиком: от заголовка до следующего. */
    private val section: String by lazy {
        val from = spec.indexOf("## 9. Движение")
        val to = spec.indexOf("## 9а.", from + 1)
        assertTrue(from >= 0 && to > from, "раздела 9 в спеке больше нет — движение описано где-то ещё")
        spec.substring(from, to)
    }

    private val screen: String by lazy {
        var dir: java.io.File? = java.io.File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null && !java.io.File(dir, SOURCE).isFile) dir = dir.parentFile
        java.io.File(dir ?: java.io.File("."), SOURCE).readText()
    }

    private companion object {
        const val SPEC = "docs/superpowers/specs/2026-08-30-visual-system.md"
        const val SOURCE = "app/src/main/kotlin/me/strlnkv/mafia/app/setup/SeatingScreen.kt"
    }
}
