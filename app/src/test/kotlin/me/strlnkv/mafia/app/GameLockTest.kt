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
     *
     * Правило то же и у карточки партии: она стала листом над архивом (§6) и живёт таким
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
        assertTrue(
            "BackHandler(enabled = cardOpen) { gameCard = null }" in app,
            "карточка партии снова не закрывается системным жестом",
        )
        // Третье условие — про корневой экран: оттуда жест уходит системе, чтобы Android 16
        // показал, что за приложением (`AppState.exitsOnBack`). Листы это не отменяет:
        // пока лист открыт, `exitsOnBack` нас не касается — обработчик листа стоит выше.
        assertTrue(
            "BackHandler(enabled = !boardOpen && !cardOpen && !appState.exitsOnBack)" in app,
            "общий обработчик перехватывает жест раньше листа или отбирает его у системы на корне",
        )
    }

    /**
     * **Предиктивный жест внутри приложения перематывает переход, а не рисует второй слой.**
     *
     * Системе жест отдан только на корне: что показать за приложением, знает она. Внутри
     * показать предыдущий экран может только приложение — под «Ролями» стоит главный.
     *
     * Слоями это и было сделано сперва, и владелец увидел цену: «если делать длительный
     * возврат через жест, то повторно проигрывается анимация появления контента». Так и было —
     * экран собирался дважды: сначала нижним слоем, потом заново в `AnimatedContent`.
     * `SeekableTransitionState` перематывает **тот же** переход, и композиция остаётся одна.
     */
    @Test
    fun `жест назад перематывает переход экрана`() {
        val app = codeOf("MafiaApp.kt")

        assertTrue("val screenBody: @Composable (Screen) -> Unit" in app, "тело экрана снова размазано по дереву")
        assertTrue("SeekableTransitionState(appState.screen)" in app, "переход снова нельзя перемотать пальцем")
        // Прогресс берётся у события напрямую и линейно — так этот жест описан у Google
        // («Access the progress of a back gesture»): система уже нормировала его от нуля
        // до единицы.
        assertTrue("events.collect { screens.seekTo(it.progress, target) }" in app, "жест снова не ведёт переход")
        assertTrue(
            "screens.animateTo(appState.screen, animationSpec = screenPace)" in app,
            "отпущенный на полпути жест снова не отматывается",
        )
        // Без явной пружины `animateTo` берёт длительность у дочерних анимаций, а они
        // пружинные: переход схлопывался в кадр, и экран менялся резко.
        assertTrue("val screenPace = screenPace(motion, reduced)" in app, "переход снова идёт без своей пружины")
        // Цель ставится без условия: `currentState` меняется только по окончании анимации,
        // и «если он не равен» пропускало смену экрана, с которого ушли раньше времени, —
        // брошенная цель потом всплывала на возврате.
        assertTrue(
            "if (screens.currentState != appState.screen)" !in app,
            "цель перехода снова ставится по currentState — экран, с которого ушли рано, всплывёт позже",
        )
        // **Состояние меняется раньше анимации.** Пока `appState` менялся после доводки,
        // триста миллисекунд приложение жило в старом состоянии: нажатое в эти миллисекунды
        // применялось к экрану, с которого уже ушли, и он оставался в стеке возврата.
        val gesture = app.substringAfter("PredictiveBackHandler(").substringBefore("transition.AnimatedContent")
        val changed = gesture.indexOf("appState = appState.back()")
        val animated = gesture.indexOf("screens.animateTo(target")
        assertTrue(changed >= 0, "жест перестал менять состояние")
        assertTrue(
            animated < 0 || changed < animated,
            "состояние снова меняется после анимации — экран, открытый во время доводки, уйдёт не в тот стек",
        )
        assertTrue(
            "motion = screenMotion(appState, appState.back())" in app,
            "направление возврата ставится после начала жеста — переход сыграет «вперёд»",
        )
        assertTrue(
            "screenBody(under)" !in app,
            "предыдущий экран снова рисуется вторым слоем — его контент появится дважды",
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
