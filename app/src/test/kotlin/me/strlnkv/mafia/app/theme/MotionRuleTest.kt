package me.strlnkv.mafia.app.theme

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * **Замок второй редакции движения** (`MOTION_SPEC.md` §1.5, §10).
 *
 * Прежде на этом месте стоял `NoMotionTest` — замок на отсутствие движения вовсе. Движение
 * вернулось по решению владельца, и замок сменился: запрещено не движение, а **тот способ**,
 * которым его делали четыре раза подряд и четыре раза ломали.
 *
 * Общее у всех четырёх редакций — два источника правды о том, какой экран виден: `AppState`
 * и внутреннее состояние перехода. Пока жест ведёт приложение, они обязаны существовать оба
 * и обязаны расходиться. Проверка держит первый источник единственным.
 */
class MotionRuleTest {

    private fun sources(): List<File> =
        File("src/main/kotlin").walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()

    /**
     * **Жест «назад» приложение не перехватывает ради анимации.**
     *
     * Прямой текст документации: «If your app enables an `OnBackPressedCallback`… the predictive
     * back animations don't run». Приложение и не должно их подменять: на корне обработчика нет
     * вовсе, и Android 16 играет back-to-home сам; внутри приложения обработчик снимает экран
     * со стека молча, а движение играет смена состояния.
     */
    @Test
    fun `предиктивного обработчика возврата в приложении нет`() {
        val guilty = sources().filter { "PredictiveBackHandler(" in it.readText() }
        assertTrue(
            guilty.isEmpty(),
            "предпросмотр жеста вернулся в ${guilty.map { it.name }} — редакции 2 и 4 ломались именно им",
        )
    }

    /**
     * **Состояние перехода наружу не выставляется.**
     *
     * `SeekableTransitionState` существует затем, чтобы переход можно было перематывать пальцем.
     * Перематывать нечего: жеста у приложения нет. Заодно уходит гонка, на которой сломалась
     * четвёртая редакция: `currentState` меняется только когда анимация доиграла, и брошенный
     * экран всплывал поверх нового.
     */
    @Test
    fun `перематываемого состояния перехода нет`() {
        val guilty = sources().filter {
            val text = it.readText()
            "SeekableTransitionState(" in text || "rememberTransition(" in text
        }
        assertTrue(
            guilty.isEmpty(),
            "перемотка перехода вернулась в ${guilty.map { it.name }} — редакции 3 и 4 ломались именно ею",
        )
    }

    /** Переход экрана играет смена состояния — обычным `AnimatedContent` (A1). */
    @Test
    fun `экраны сменяются через AnimatedContent`() {
        val app = File("src/main/kotlin/me/strlnkv/mafia/app/MafiaApp.kt").readText()
        assertTrue("AnimatedContent(" in app, "переход экрана снова снят")
        assertTrue(
            "targetState = appState.screen" in app,
            "цель перехода — не `AppState.screen`: завёлся второй источник правды о видимом экране",
        )
    }

    /**
     * **У экрана свой плотный фон.**
     *
     * Сдвиг вперёд и назад сделан «как у окон»: приходящий экран приезжает во всю ширину
     * и закрывает уходящий. Закрывать нечем, если экран прозрачен, — общая подложка лежит
     * под обоими, и во время сдвига два текста читаются один сквозь другой. Ровно это
     * владелец и увидел в первой сборке второй редакции.
     *
     * Проверка держит фон внутри `AnimatedContent`, а не снаружи: снаружи он не едет
     * вместе с экраном и не закрывает ничего.
     */
    @Test
    fun `у экрана внутри перехода плотный фон`() {
        val app = File("src/main/kotlin/me/strlnkv/mafia/app/MafiaApp.kt").readText()
        val body = app.substringAfter("AnimatedContent(").substringAfter("currentScreen ->")
        assertTrue(
            "background(MaterialTheme.colorScheme.background)" in body.take(2000),
            "экран внутри перехода снова прозрачен — при сдвиге тексты наложатся друг на друга",
        )
    }
}
