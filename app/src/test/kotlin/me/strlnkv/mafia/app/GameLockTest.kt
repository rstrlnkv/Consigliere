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
     * Системная кнопка «назад» внутри партии закрывает лист или доску, и больше не делает ничего
     * (`ARCHITECTURE.md § Reference screens are separate activities, game screens are states of one`).
     * Листы голосования соблюдали это своими обработчиками; доска —
     * нет, потому что живёт флагом, а не экраном, и общий обработчик при `inGame` молчал.
     *
     * Правило то же и у карточки партии: она стала листом над архивом (тот же раздел) и живёт таким
     * же флагом, а не экраном. Общий обработчик обязан молчать при обоих — иначе «назад»
     * уводит из архива, оставив лист висеть в состоянии.
     */
    @Test
    fun `системный жест закрывает лист, а не экран под ним`() {
        val app = codeOf("MafiaApp.kt")
        assertTrue(
            "BackHandler(enabled = boardOpen) { boardOpen = false }" in app,
            "доска снова не закрывается системным жестом",
        )
        // Карточка партии уехала вместе с архивом в своё окно (`ArchiveActivity`),
        // и обработчик её листа живёт там же. В главной активности его больше нет.
        assertTrue(
            "BackHandler(enabled = card != null) { card = null }" in codeOf("archive/ArchiveActivity.kt"),
            "карточка партии снова не закрывается системным жестом",
        )
        // Третье условие — про корневой экран: оттуда жест уходит системе, чтобы Android 16
        // показал, что за приложением (`AppState.exitsOnBack`). Листы это не отменяет:
        // пока лист открыт, `exitsOnBack` нас не касается — обработчик листа стоит выше.
        assertTrue(
            "BackHandler(enabled = !boardOpen && !appState.exitsOnBack)" in app,
            "общий обработчик перехватывает жест раньше листа или отбирает его у системы на корне",
        )
    }

    /**
     * **Смена экрана происходит кадром, и состояние меняется вместе с ней.**
     *
     * Переход экранов прожил четыре редакции — слоями, кроссфейдом, `SeekableTransitionState`
     * с предиктивным жестом — и каждая ломалась по-своему: то контент появлялся дважды,
     * то переход схлопывался в кадр, то экран «Статистика» всплывал после архива. У последнего
     * причина названа точно: `appState` менялся **после** доводки, и триста миллисекунд
     * приложение жило в старом состоянии — открытое в эти миллисекунды уходило не в тот стек.
     *
     * Решением владельца движение снято целиком. Проверка стоит здесь, чтобы следующая правка
     * не завела его заново мимо этого разговора.
     */
    @Test
    fun `экраны сменяются без перехода`() {
        val app = codeOf("MafiaApp.kt")

        for (moving in listOf(
            "SeekableTransitionState",
            "PredictiveBackHandler",
            "AnimatedContent",
            "rememberTransition",
            "animateTo(",
        )) {
            assertTrue(moving !in app, "переходу экранов вернули движение (`$moving`) — оно снято решением владельца")
        }
        assertTrue(
            "BackHandler(enabled = !boardOpen && !appState.exitsOnBack) {" in app,
            "шаг назад перестал менять состояние сразу — экран, открытый следом, уйдёт не в тот стек",
        )
    }

    private fun codeOf(rel: String): String {
        val path = "app/src/main/kotlin/me/strlnkv/mafia/app/$rel"
        val file = AppSourceTree.file(path)
        assertTrue(file.isFile, "не найден $path — проверка смотрит в пустоту")
        return file.readText()
            .replace(Regex("""/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL), " ")
            .lines().joinToString("\n") { it.substringBefore("//") }
    }
}
