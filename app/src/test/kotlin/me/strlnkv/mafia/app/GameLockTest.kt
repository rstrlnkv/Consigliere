package me.strlnkv.mafia.app

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * **Из партии всегда есть выход, даже когда партию нечем показать.**
 *
 * Внутри партии `back()` намеренно не делает ничего: дорога назад в настройку закрыта
 * структурно, а не проверкой на каждом экране. Цена этого решения — правило: **экран
 * партии обязан сам предлагать выход**, если показать партию нечем.
 *
 * Правило нарушалось двумя разными путями, и оба кончались приложением, которое можно
 * только убить.
 */
class GameLockTest {

    /**
     * **Свежая партия запоминает свой идентификатор так же, как поднятая из архива.**
     *
     * `restoredGameId` ставился только в `openRestored`. Партия, начатая раздачей, его
     * не ставила — и после пересоздания активности навигация возвращалась с «партия идёт»,
     * а поднимать было нечего: эффект восстановления не запускался, потому что
     * идентификатора не было.
     */
    @Test
    fun `партия запоминает себя обоими путями`() {
        val app = codeOf("MafiaApp.kt")
        assertEquals(
            2,
            Regex("""restoredGameId = """).findAll(app).count(),
            "идентификатор партии ставится не в двух местах — один из двух путей её потеряет",
        )
        assertTrue("restoredGameId = restored.id" in app, "поднятая из архива перестала запоминаться")
        assertTrue("restoredGameId = id" in app, "свежая партия перестала запоминаться")
    }

    /**
     * **Закрытая партия не поднимается.** `finishGame` гасит `inGame`, а восстановление
     * вдобавок обходит экран итога: партия там уже кончена, и поднимать её значит открыть
     * мастер ночи на фазе `Finished` — экран без единого действия.
     */
    @Test
    fun `конец партии гасит признак идущей партии`() {
        val state = codeOf("AppState.kt")
        assertTrue(
            "copy(screen = Screen.GameOver, backStack = emptyList(), inGame = false)" in state,
            "экран итога снова считается идущей партией",
        )

        val app = codeOf("MafiaApp.kt")
        assertTrue(
            "appState.screen != Screen.GameOver" in app,
            "восстановление снова поднимает закрытую партию",
        )
    }

    /**
     * **Экран, которому нечего показать, предлагает выход.** Три ветки партии рисовали
     * заметку без единой цели касания, и `back()` внутри партии молчит — приложение
     * запиралось наглухо.
     */
    @Test
    fun `непОднятая партия отпускает на главный`() {
        val app = codeOf("MafiaApp.kt")

        assertEquals(
            3,
            Regex("""LostSession\(onLeave = ::returnToMain\)""").findAll(app).count(),
            "не все три экрана партии отпускают ведущего на главный",
        )
        // Заметка без выхода внутри партии больше не рисуется ни разу: `PlaceholderScreen`
        // остался только там, где `back()` работает.
        for (screen in listOf("\"Ночь\"", "\"Разбор ночи\"", "\"Голосование\"")) {
            assertFalse(
                "PlaceholderScreen($screen" in app,
                "экран партии $screen снова показывает заметку без выхода",
            )
        }
    }

    /**
     * §9б: «системная кнопка „назад" внутри партии закрывает лист или доску, и больше
     * не делает ничего». Листы голосования соблюдали это своими обработчиками; доска —
     * нет, потому что живёт флагом, а не экраном, и общий обработчик при `inGame` молчал.
     */
    @Test
    fun `системный жест закрывает доску`() {
        val app = codeOf("MafiaApp.kt")
        assertTrue(
            "BackHandler(enabled = boardOpen) { boardOpen = false }" in app,
            "доска снова не закрывается системным жестом",
        )
        assertTrue(
            "BackHandler(enabled = !boardOpen)" in app,
            "общий обработчик перехватывает жест раньше доски",
        )
    }

    private fun codeOf(rel: String): String {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        val path = "app/src/main/kotlin/me/strlnkv/mafia/app/$rel"
        while (dir != null && !File(dir, path).isFile) dir = dir.parentFile
        val file = File(dir ?: File("."), path)
        assertTrue(file.isFile, "не найден $path — проверка смотрит в пустоту")
        return file.readText()
            .replace(Regex("""/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL), " ")
            .lines().joinToString("\n") { it.substringBefore("//") }
    }
}
