package me.strlnkv.mafia.app.common

import androidx.compose.ui.unit.dp
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * **Вместимость слота считается по измеренной высоте текста, а не по кеглю, умноженному
 * на масштаб** (§7).
 *
 * До Android 14 системный масштаб линеен, и «76 dp × 1.3 = 98» — правда. С Android 14
 * крупные кегли растут заметно медленнее мелких, `sp → dp` проходит через
 * `FontScaleConverter`, и пропорцией это быть перестаёт. Приложение живёт на обеих сторонах
 * границы, поэтому **ни константа, ни формула не бывают правы одновременно на обеих**:
 * права только измеренная высота. Проверяется здесь ровно это — и то, что старый порог
 * не вернулся ни числом, ни процентом в тексте отказа.
 */
class GameScaleTest {

    private fun slot(name: String, slot: Float, measured: Float) =
        PinnedSlot(name, slot.dp, measured.dp)

    @Test
    fun `нечего сказать, пока замер укладывается в слот`() {
        assertNull(
            gameSlotRefusal(
                listOf(
                    slot("реплика", 76f, 76f),
                    slot("подпись действия", 18f, 16f),
                    slot("вопрос", 26f, 26f),
                ),
            ),
        )
    }

    /**
     * Запас у всех трёх слотов **ровно нулевой по построению**: реплика 76 под две строки 38,
     * подпись 18 под 18, вопрос 26 под 26. Значит «ровно столько» — влезло, а «на волос
     * больше» — уже нет, и никакого допуска между ними не заводится.
     */
    @Test
    fun `запас нулевой по построению — ровно в слот влезает, на волос больше нет`() {
        assertFalse(slot("вопрос", 26f, 26f).overflows)
        assertTrue(slot("вопрос", 26f, 26.1f).overflows)
    }

    @Test
    fun `отказ называет слот и оба числа замера`() {
        val refusal = gameSlotRefusal(
            listOf(
                slot("реплика", 76f, 98f),
                slot("вопрос", 26f, 26f),
            ),
        )

        assertNotNull(refusal)
        assertTrue("реплика" in refusal, refusal)
        assertTrue("98" in refusal && "76" in refusal, "отказ обязан назвать замер: $refusal")
        assertFalse("вопрос" in refusal, "влезший слот в отказе не упоминается: $refusal")
    }

    /**
     * Процента в отказе нет и быть не может: порога больше нет, а один и тот же процент
     * на разных версиях Android означает разное. Строка «выше 130 %» — это ровно то число,
     * которое устареет вместе с версией системы, и появиться оно может только вместе
     * с вернувшейся константой.
     */
    @Test
    fun `отказ не называет процента — процента больше нет`() {
        val refusal = checkNotNull(gameSlotRefusal(listOf(slot("реплика", 76f, 98f))))

        assertFalse("%" in refusal, "в отказе снова стоит процент: $refusal")
        assertFalse("130" in refusal, "в отказе снова стоит старый порог: $refusal")
    }

    // ── Список экранов-исключений ────────────────────────────────────────────────

    /**
     * Список — по макетам, а не по памяти. Прошлая редакция знала три экрана и забыла два:
     * лист выбора голосующих (11b) и отказ города голосовать (11c). Оба — свои экраны
     * со своими закреплёнными слотами, а не состояния одиннадцатого.
     */
    @Test
    fun `в списке экранов есть и лист голосующих, и отказ города`() {
        val mockups = ScaledGameScreen.entries.map { it.mockups }

        assertTrue("11b" in mockups, "забыт лист выбора голосующих: $mockups")
        assertTrue("11c" in mockups, "забыт отказ города голосовать: $mockups")
        assertTrue("11" in mockups, "забыто само голосование: $mockups")
    }

    /**
     * **Раздача в списке по другой причине, и причину надо называть честно** — но правда
     * с тех пор изменилась, и признак вслед за ней.
     *
     * Закреплённых слотов у карточки роли по-прежнему нет: она гибкая и переносит текст,
     * а в списке экранов, игнорирующих системный масштаб, стоит потому, что ломается
     * около 1.4. Но раздача — это два режима одного экрана, и у второго, ночи знакомства,
     * слот есть: реплика «Просыпается <роль>» стоит в слоте, снятом с самой высокой реплики
     * ночи. Пока признак был `false`, он говорил про карточку и молчал про ночь знакомства —
     * а ездила именно она, на 38 dp между шагами.
     */
    @Test
    fun `у ночи знакомства слот есть, и список это признаёт`() {
        assertTrue(
            ScaledGameScreen.DEALING.pinnedSlots,
            "реплика ночи знакомства стоит в закреплённом слоте — признак обязан это говорить",
        )
        assertEquals(
            ScaledGameScreen.entries,
            ScaledGameScreen.entries.filter { it.pinnedSlots },
            "закреплённые слоты есть у всех экранов списка",
        )
    }

    /**
     * Список, который никто не читает, — это список в голове. Каждая строка обязана стоять
     * на настоящем месте вызова: иначе экран «в списке» и экран «обёрнут» расходятся молча,
     * ровно как разошлись 11b и 11c.
     */
    @Test
    fun `каждый экран из списка правда обёрнут`() {
        val sources = sourceRoot.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .joinToString("\n") { it.readText() }

        val missing = ScaledGameScreen.entries.filterNot { screen ->
            "GameScreenScale(ScaledGameScreen.${screen.name})" in sources
        }

        assertEquals(
            emptyList(),
            missing,
            "экраны названы в списке, но нигде не обёрнуты: ${missing.map { it.name }}",
        )
    }

    /**
     * **Плотность передаётся замерщику, а не только в перевод px → dp.**
     *
     * `TextMeasurer` держит свою плотность, снятую при создании; без явного параметра замер
     * «как было бы без системного масштаба» возвращал ровно то же, что и замер с ним, —
     * и ветка «виноват масштаб, кнопка правда чинит» не срабатывала никогда. Дефект тихий:
     * экран при этом выглядит правильно, просто отказ приходит не тот.
     */
    @Test
    fun `замер получает плотность, а не только переводит его результат`() {
        val body = bodyOf(File(sourceRoot, "me/strlnkv/mafia/app/common/GameScale.kt").readText(), "measuredRowsHeight")
            .withoutComments()

        assertTrue("measurer.measure(" in body, "функция больше ничего не меряет: $body")
        assertTrue("density = " in body, "замерщику снова не передают плотность:\n$body")
    }

    // ── Молчаливой обрезки нет в коде ────────────────────────────────────────────

    /**
     * `clipToBounds` и жёсткая `height` на трёх закреплённых слотах — **это и есть молчаливая
     * обрезка**, против которой написан весь раздел. Проверяется исходный текст, потому что
     * на скриншоте срезанная строка выглядит как короткая строка.
     */
    @Test
    fun `закреплённые слоты не режут и не заданы жёсткой высотой`() {
        val night = File(sourceRoot, "me/strlnkv/mafia/app/night/NightScreen.kt")
        assertTrue(night.isFile, "не найден ${night.path} — тест смотрит в пустоту")

        val offenders = listOf("CueSlot", "ActionSlot", "QuestionSlot").mapNotNull { name ->
            val body = bodyOf(night.readText(), name).withoutComments()
            val sins = buildList {
                if ("clipToBounds" in body) add("clipToBounds")
                if (Regex("""\.height\(""").containsMatchIn(body)) add(".height(")
            }
            if (sins.isEmpty()) null else "$name: $sins"
        }

        assertEquals(
            emptyList(),
            offenders,
            "нож вернулся на закреплённые слоты — а это и есть та самая обрезка: $offenders",
        )
    }

    /**
     * Комментарии выбрасываются: запрет — про то, что делает код, а не про то, что о нём
     * написано. Строка «никакого `clipToBounds`» в объяснении рядом со слотом ловилась бы
     * как сам нож, и запрет заставлял бы молчать о себе.
     */
    private fun String.withoutComments(): String = lineSequence()
        .map { it.substringBefore("//") }
        .joinToString("\n")

    /** Тело функции по имени: от её объявления до парной закрывающей скобки. */
    private fun bodyOf(source: String, function: String): String {
        val start = source.indexOf("fun $function(")
        require(start >= 0) { "в NightScreen.kt нет функции $function" }
        val open = source.indexOf('{', source.indexOf(')', start))
        var depth = 0
        var i = open
        while (i < source.length) {
            when (source[i]) {
                '{' -> depth++
                '}' -> if (--depth == 0) return source.substring(open, i + 1)
            }
            i++
        }
        error("не найден конец функции $function")
    }

    private val sourceRoot: File = run {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null && !File(dir, SOURCE_PATH).isDirectory) {
            dir = dir.parentFile
        }
        File(dir ?: File("."), SOURCE_PATH)
    }

    private companion object {
        const val SOURCE_PATH = "app/src/main/kotlin"
    }
}
