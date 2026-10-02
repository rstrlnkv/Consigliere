package me.strlnkv.mafia.app.theme

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree

/**
 * **В приложении нет движения — ни одного вызова, а не «выключено настройкой».**
 *
 * Решение владельца: «Удали всю анимацию в приложении, пойдём другим путём». До него
 * движение прожило несколько редакций переходов между экранами (счёт им и то, что в итоге
 * отдано системе, — в `MOTION_SPEC.md § What was handed to the system`), и каждая ломалась
 * по-своему: контент появлялся дважды на длинном возврате жестом; переход схлопывался в кадр,
 * потому что `animateTo` без своей пружины берёт длительность у дочерних анимаций; экран
 * «Статистика» всплывал после архива, потому что состояние менялось позже доводки и триста
 * миллисекунд приложение жило в старом. Цена набралась больше, чем то, что движение давало.
 *
 * Поэтому снято **физически**: файлы, перечисленные в проверке «ворота движения удалены»
 * ниже, — с пружинами, с системным флагом и с переходами экранов — удалены, а вместе с ними
 * и все вызовы, что на них опирались. Проверять «выключено ли» больше нечего: выключателя нет,
 * потому что нет того, что он выключал.
 *
 * Список ниже — единственные ворота обратно. Заводить движение снова можно, но не молча:
 * тест краснеет на первом же вызове, и следующий разговор об этом начнётся с него,
 * а не с чьего-то экрана в живой партии.
 *
 * Исключений в списке нет намеренно. Перетаскивание листа и фишки движением не считается:
 * они идут **за пальцем** — доля пути прибавляется от жеста, а не доводится пружиной, —
 * и ни одного из перечисленных вызовов не зовут.
 */
class NoMotionTest {

    /**
     * Canary: with the working directory pointed away from the repository, [AppSourceTree]
     * finds no sources and every test below goes green over an empty read. The floor is the
     * tree's own shape, not a number: the package root resolves, both source sets this guard
     * names hold files, and every package directly under the root contributes at least one —
     * so a root that is missing, or half read, fails here and a new file never does.
     */
    @Test
    fun `this class actually reads sources`() {
        val pkg = AppSourceTree.root()
        assertTrue(pkg.isDirectory, "${pkg.path} does not exist — the root was not found, and everything below is green over nothing")
        val main = AppSourceTree.files(AppSourceTree.MODULE)
        val debug = AppSourceTree.files(AppSourceTree.DEBUG_MODULE)
        assertTrue(main.isNotEmpty(), "no sources under ${AppSourceTree.MODULE}")
        assertTrue(debug.isNotEmpty(), "no sources under ${AppSourceTree.DEBUG_MODULE}")
        assertEquals(main + debug, AppSourceTree.appFiles(), "appFiles() is not the two source sets this guard names")

        val empty = pkg.listFiles { f -> f.isDirectory }.orEmpty()
            .filter { dir -> main.none { it.startsWith(dir) } }.map { it.name }
        assertEquals(emptyList(), empty, "packages that were read as holding no sources")
    }

    /** Вызовы, которыми в Compose заводится движение. Ни одного из них в `:app` быть не должно. */
    @Test
    fun `в приложении не осталось ни одного движения`() {
        val moving = listOf(
            "animateDpAsState(",
            "animateFloatAsState(",
            "animateIntAsState(",
            "animateColorAsState(",
            "animateContentSize(",
            "AnimatedContent(",
            "AnimatedVisibility(",
            "Crossfade(",
            "Animatable(",
            "updateTransition(",
            "rememberTransition(",
            "rememberInfiniteTransition(",
            "SeekableTransitionState(",
            "PredictiveBackHandler(",
            "animateTo(",
            "spring(",
            "tween(",
            "keyframes(",
            "snap(",
        )

        val found = AppSourceTree.appFiles().flatMap { file ->
            val code = codeOf(file)
            moving.filter { it in code }.map { "${file.name}: $it" }
        }

        assertEquals(
            emptyList(),
            found,
            "движение вернулось в приложение — оно снято решением владельца, а не отключено:\n" +
                found.joinToString("\n"),
        )
    }

    /**
     * **Выключателя движения нет, потому что нечего выключать.** Пока стоял `LocalReduceMotion`,
     * каждое новое движение могло завестись мимо него — и заводилось: три места жили вне
     * композиции и спрашивали флаг руками. Теперь этот вопрос не задаётся вовсе.
     */
    @Test
    fun `ворота движения удалены вместе с ним`() {
        for (gone in listOf(
            "app/src/main/kotlin/me/strlnkv/mafia/app/theme/Motion.kt",
            "app/src/main/kotlin/me/strlnkv/mafia/app/theme/ReduceMotion.kt",
            "app/src/main/kotlin/me/strlnkv/mafia/app/common/ScreenTransitions.kt",
            "app/src/main/kotlin/me/strlnkv/mafia/app/common/ScreenMotion.kt",
        )) {
            assertTrue(!AppSourceTree.file(gone).exists(), "$gone вернулся — вместе с ним вернётся и движение")
        }

        val code = AppSourceTree.appFiles().joinToString("\n") { codeOf(it) }
        for (name in listOf("MafiaSpring", "motionSpec", "LocalReduceMotion", "MafiaMotionSteps")) {
            assertTrue(name !in code, "`$name` снова живёт в приложении")
        }
    }

    /** Текст без комментариев: разговор о снятом движении в KDoc законен, вызов — нет. */
    private fun codeOf(file: java.io.File): String = file.readText()
        .replace(Regex("""/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL), " ")
        .lines()
        .joinToString("\n") { it.substringBefore("//") }
}
