package me.strlnkv.mafia.app.theme

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree

/**
 * §9: **всё мгновенно при `reduceMotion`.**
 *
 * Приложение не соблюдало этого нигде — ни одного упоминания во всём модуле, — а движение
 * у него живое: шесть пружин, лестница появления разбора, маятник имени, кроссфейды экранов,
 * морф кнопок, полёт фишки.
 *
 * Держать это честным словом нельзя: экран, зовущий `MafiaSpring.spec()` напрямую, обходит
 * правило и выглядит при этом совершенно обычно. Поэтому реестр — той же формы, что запрет
 * на сырые кнопки Material: **не «не зовите», а «зовите вот это»**.
 */
class ReduceMotionTest {

    private val sources: List<File> by lazy {
        val root = AppSourceTree.root(ROOT)
        assertTrue(root.isDirectory, "не найдены исходники $ROOT — тест смотрит в пустоту")
        root.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
    }

    /** Комментарии не считаются: упоминание в KDoc — это объяснение, а не вызов. */
    private fun codeOf(file: File): String = file.readText()
        .replace(Regex("""/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL), " ")
        .lines().joinToString("\n") { it.substringBefore("//") }

    @Test
    fun `тест смотрит на настоящие исходники`() {
        assertTrue(sources.size >= 40, "файлов нашлось ${sources.size} — так не бывает")
    }

    /**
     * Единственная дверь. `MafiaSpring.spec()` зовут два места, и оба — сама дверь и её
     * обход для тех контекстов, которые не композаблы: `transitionSpec` у `AnimatedContent`
     * и объект жеста перетаскивания. Оба получают флаг параметром и обязаны его учитывать —
     * это проверяется отдельно ниже.
     */
    @Test
    fun `пружину зовут только через ворота, которые знают про reduceMotion`() {
        // Ищется форма вызова, а не имя перечисления: пружину зовут и через переменную
        // (`motion.spring.spec()`), и такой вызов обошёл бы проверку по слову `MafiaSpring`.
        //
        // Скобки не обязательно пусты: у `spec` появился порог видимости, и дверь передаёт
        // его дальше. Проверяется само обращение к пружине, а не то, с чем к ней обратились.
        val callers = sources.filter { Regex("\\.spec\\(").containsMatchIn(codeOf(it)) }.map { it.name }.toSet()

        assertEquals(
            setOf("ReduceMotion.kt", "ScreenTransitions.kt"),
            callers,
            "пружину позвали мимо `motionSpec` — при выключенных анимациях это движение останется: $callers",
        )
    }

    /**
     * Два обхода — не лазейка, а необходимость: `transitionSpec` и объект жеста **не
     * композаблы**, и спросить `LocalReduceMotion` изнутри них нечем. Значит флаг обязан
     * приходить к ним параметром, и здесь проверяется, что он приходит и используется.
     */
    @Test
    fun `оба места вне композиции получают флаг параметром и учитывают его`() {
        val transitions = codeOf(sources.single { it.name == "ScreenTransitions.kt" })
        assertTrue("reduced: Boolean" in transitions, "переход экрана перестал принимать флаг")
        assertTrue(
            transitions.count { it == '\n' } > 0 && "if (reduced) snap()" in transitions,
            "переход экрана принимает флаг и не смотрит на него",
        )

        val seating = codeOf(sources.single { it.name == "SeatingScreen.kt" })
        assertTrue(
            "flightSpec: AnimationSpec<Offset>" in seating,
            "возврат фишки перестал принимать пружину снаружи",
        )
        assertTrue(
            "motionSpec<Offset>(MafiaSpring.FAST_SPATIAL)" in seating,
            "возврат фишки берёт пружину мимо ворот",
        )
    }

    /**
     * **Петля — третье место, которое дверь не закрывает**, и с тех пор, как маятник имени
     * поехал и ночью, это перестало быть мелочью: до правки он крутился на каждом ночном
     * экране независимо от настройки.
     *
     * Пружину ему подсунуть нечем по построению: `motionSpec` отдаёт `FiniteAnimationSpec`,
     * а `rememberInfiniteTransition` бесконечна. Значит флаг читается напрямую — и здесь
     * проверяется, что он и правда читается, и что при выключенных анимациях петля
     * не заводится, а не заводится с нулевой длительностью: заведённая, она тикала бы
     * каждый кадр на каждой длинной плитке стола.
     */
    @Test
    fun `маятник имени спрашивает про анимации и при выключенных не заводится`() {
        val grid = codeOf(sources.single { it.name == "ScrollingName.kt" })

        assertTrue(
            "LocalReduceMotion.current" in grid,
            "маятник перестал спрашивать про анимации — при выключенных он поедет всё равно",
        )
        assertTrue(
            "if (LocalReduceMotion.current) 0f else sweep(" in grid,
            "маятник спрашивает про анимации и не разветвляется по ответу",
        )
        assertEquals(
            1,
            // Со скобкой: без неё в счёт попадает строка импорта.
            Regex("""rememberInfiniteTransition\(""").findAll(grid).count(),
            "петель в приложении больше одной — вторая обойдёт эту проверку молча",
        )
    }

    /** И **единственная петля на всё приложение** — искать её надо во всех исходниках, а не в одном. */
    @Test
    fun `петля в приложении ровно одна`() {
        val loops = sources.filter { "rememberInfiniteTransition" in codeOf(it) }.map { it.name }

        assertEquals(listOf("ScrollingName.kt"), loops, "петлевую анимацию завели ещё где-то: $loops")
    }

    /**
     * Флаг раздаётся **один раз**, из темы. Второй провайдер значил бы, что часть дерева
     * живёт с чужим ответом — и заметить это можно было бы только записью экрана.
     */
    @Test
    fun `флаг раздаётся ровно из одного места`() {
        val providers = sources.filter { "LocalReduceMotion provides" in codeOf(it) }.map { it.name }
        assertEquals(listOf("Theme.kt"), providers, "reduceMotion раздают из нескольких мест: $providers")
    }

    /**
     * Умолчание `false` — это **«мы не спрашивали систему»**, а не «анимации включены».
     * Разница важна для превью и подделок: они получают честное «не спрашивали», а не
     * выдуманный ответ за пользователя.
     */
    @Test
    fun `умолчание значит «не спрашивали», а не «включено»`() {
        val gate = codeOf(sources.single { it.name == "ReduceMotion.kt" })
        assertTrue("compositionLocalOf { false }" in gate, "умолчание флага изменилось")
        assertTrue(
            "ANIMATOR_DURATION_SCALE" in gate,
            "флаг перестал спрашивать систему — тогда он всегда false и правило мертво",
        )
    }

    /**
     * **Флаг следит за системой, а не читает её один раз.**
     *
     * Прежняя редакция читала значение при первой композиции и опиралась на неверное
     * утверждение: «смена настройки анимаций пересоздаёт активность так же, как смена
     * масштаба шрифта». Масштаб шрифта — часть конфигурации, и активность он пересоздаёт;
     * `ANIMATOR_DURATION_SCALE` конфигурацией не является, и система о его смене приложению
     * не сообщает вовсе.
     *
     * Цена оказалась ровно та, на какую ошибка выглядит: включив анимации обратно, владелец
     * не увидел ни одной — приложение держало прочитанный при запуске ноль до конца жизни
     * процесса. Найдено на его телефоне, а не проверкой.
     *
     * Живая проверка сделана на устройстве и повторима: маятник имени — единственная
     * бесконечная петля приложения, и пока она идёт, `uiautomator` не может снять дамп
     * («could not get idle state»). Переключение системного тумблера **без перезапуска**
     * меняет ответ дампа в обе стороны.
     */
    @Test
    fun `флаг подписан на системную настройку, а не читает её один раз`() {
        val gate = codeOf(sources.single { it.name == "ReduceMotion.kt" })

        assertTrue(
            // Со скобкой и получателем: «unregisterContentObserver» содержит «registerContentObserver»
            // как подстроку, и проверка без якоря прошла бы на снятой подписке. Поймано мутацией.
            "resolver.registerContentObserver(" in gate,
            "флаг перестал слушать систему — включённые анимации не дойдут до работающего приложения",
        )
        assertTrue(
            "unregisterContentObserver" in gate,
            "слушатель заводится и не снимается — это утечка на каждой пересборке темы",
        )
        assertTrue(
            "produceState(" in gate,
            "значение перестало быть состоянием — подписка есть, а перекомпозиции по ней нет",
        )
    }

    private companion object {
        const val ROOT = "app/src/main/kotlin/me/strlnkv/mafia/app"
    }
}
