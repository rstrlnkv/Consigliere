package me.strlnkv.mafia.app.common

import androidx.compose.ui.unit.dp
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree

/**
 * **Вместимость слота считается по измеренной высоте текста, а не по кеглю, умноженному
 * на масштаб** ([[the-game-screens-on-any-phone#A slot is measured from its text, not computed from its type size]]).
 *
 * До Android 14 системный масштаб линеен, и «76 dp × 1.3 = 98» — правда. С Android 14
 * крупные кегли растут заметно медленнее мелких, `sp → dp` проходит через
 * `FontScaleConverter`, и пропорцией это быть перестаёт. Приложение живёт на обеих сторонах
 * границы, поэтому **ни константа, ни формула не бывают правы одновременно на обеих**:
 * права только измеренная высота. Проверяется здесь ровно это — и то, что старый порог
 * не вернулся ни числом, ни процентом в тексте отказа.
 */
class GameScaleTest {

    // Task 19, Stage 3: words read from values-ru/ by key — the same shape
    // ClubRecordTest already draws, never a second, hand-typed copy of the templates.
    private val slotTemplate = AppSourceTree.russianString("common_game_slot_template")
    private val refusalTemplate = AppSourceTree.russianString("common_game_slot_refusal")

    private fun gameSlotRefusal(slots: List<PinnedSlot>): String? =
        gameSlotRefusal(slots, slotTemplate, refusalTemplate)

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
     * Список, который никто не читает, — это список в голове. Каждая строка обязана стоять
     * на настоящем месте вызова: иначе экран «в списке» и экран «обёрнут» расходятся молча,
     * ровно как разошлись 11b и 11c.
     *
     * **Способов дойти до обёртки два, и второй появился не от хорошей жизни.** Листы
     * голосования (11b и 11c) сведены в один скелет `PickerSheet`, и обёртку он зовёт
     * своим параметром: `GameScreenScale(screen)`. Требовать литерал прямо в обёртке значило
     * бы требовать, чтобы одинаковые экраны были написаны дважды, — то есть проверять
     * не правило, а способ его исполнения.
     *
     * Поэтому проверок стало две, и вторая закрывает щель, которую открыла первая: экран
     * можно передать параметром **только туда, где этот параметр и вправду оборачивают**.
     */
    @Test
    fun `каждый экран из списка правда обёрнут`() {
        val sources = AppSourceTree.files().joinToString("\n") { it.readText() }

        val missing = ScaledGameScreen.entries.filterNot { screen ->
            "GameScreenScale(ScaledGameScreen.${screen.name})" in sources ||
                "screen = ScaledGameScreen.${screen.name}" in sources
        }

        assertEquals(
            emptyList(),
            missing,
            "экраны названы в списке, но нигде не обёрнуты: ${missing.map { it.name }}",
        )
    }

    @Test
    fun `экран, взятый параметром, этим же параметром и оборачивают`() {
        val forwarding = AppSourceTree.files()
            .filter { "screen: ScaledGameScreen" in it.readText() }
            // Сама обёртка берёт экран параметром по определению — иначе оборачивать было бы нечего.
            .filterNot { "fun GameScreenScale(" in it.readText() }
            .filterNot { "GameScreenScale(screen)" in it.readText() }
            .map { it.toRelativeString(AppSourceTree.root()) }

        assertEquals(
            emptyList(),
            forwarding,
            "здесь берут экран параметром и не оборачивают его: $forwarding. " +
                "Тогда `screen = ScaledGameScreen.X` в вызове ничего не значит, " +
                "и экран из списка тихо остаётся без своих закреплённых слотов",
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
     *
     * `maxLines` в этом списке третьим и по той же причине, только по другой оси: он режет
     * не снизу, а справа. «Сколько тут будет строк» — это ответ замера, а не число в вёрстке,
     * и написанная единица означала обрезку каждой строки, которая в неё не встала.
     */
    @Test
    fun `закреплённые слоты не режут ни по высоте, ни по ширине`() {
        val night = File(sourceRoot, "me/strlnkv/mafia/app/night/NightScreen.kt")
        assertTrue(night.isFile, "не найден ${night.path} — тест смотрит в пустоту")

        val offenders = listOf("CueSlot", "ActionSlot", "QuestionSlot").mapNotNull { name ->
            val body = bodyOf(night.readText(), name).withoutComments()
            val sins = buildList {
                if ("clipToBounds" in body) add("clipToBounds")
                if (Regex("""\.height\(""").containsMatchIn(body)) add(".height(")
                if ("maxLines" in body) add("maxLines")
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

    // ── One composition site for `content` ───────────────────────────────────────

    /**
     * **`content` composes from exactly one call site.** Task 19, Stage 3: found while fixing
     * the vote screen's double-tap crash (cd3fc1d..292bac1), predating it.
     *
     * A bare `content()` in the early-return branch and `content = content` forwarded into
     * `CompositionLocalProvider` in the other branch are two different points in the slot
     * table, even though `content` is the same lambda both times. Toggling
     * `LocalIgnoreGameFontScale` mid-screen while the system font scale is not 1 switches which
     * branch runs, and Compose reads that as `content` moving: everything it `remember`s is
     * dropped, while the model underneath keeps its own state — the vote screen's `skipAsk`
     * (`VoteScreen.kt`) among it, bringing the skip-miss regression this task closes right back.
     * No control that flips `LocalIgnoreGameFontScale` can appear after a skip attempt today, so
     * nothing yet proves this against a running screen; the check is anchored on the call
     * shapes themselves rather than a bare `content` — a comment naming the risk would not stop
     * a second call site from reappearing.
     */
    @Test
    fun `GameScreenScale composes content from one call site`() {
        val body = bodyOf(
            File(sourceRoot, "me/strlnkv/mafia/app/common/GameScale.kt").readText(),
            "GameScreenScale",
        ).withoutComments()

        val calls = Regex("""(?<![\w.])content\s*\(\s*\)""").findAll(body).count()
        val forwards = Regex("""\bcontent\s*=\s*content\b""").findAll(body).count()
        assertTrue(
            calls + forwards > 0,
            "GameScreenScale's body no longer runs `content` at all — the check looks at nothing",
        )
        assertEquals(
            1,
            calls + forwards,
            "GameScreenScale runs `content` from ${calls + forwards} call sites (direct calls: $calls, " +
                "forwarded: $forwards): each is a different point in the slot table, and toggling " +
                "LocalIgnoreGameFontScale between them drops everything content remembers",
        )
    }

    private val sourceRoot: File = AppSourceTree.root(SOURCE_PATH)

    private companion object {
        const val SOURCE_PATH = "app/src/main/kotlin"
    }
}
