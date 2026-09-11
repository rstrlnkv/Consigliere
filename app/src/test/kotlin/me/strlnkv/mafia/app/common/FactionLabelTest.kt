package me.strlnkv.mafia.app.common

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.engine.Faction

/**
 * **Ряд из трёх значений — одна часть речи, и написан он один раз.**
 *
 * Редактор роли предлагал «Красная / Чёрная / Нейтрал»: два прилагательных и существительное,
 * да ещё с рассогласованием в роде. Это тот же дефект, за который забракован цветовой словарь
 * ответа проверки, — ряд, из которого одно значение выпадает из схемы. Прилагательные
 * согласуются с «ролью», а «нейтрал» не согласуется ни с чем.
 *
 * Соседний экран, состав стола, к тому времени уже говорил «Красные / Чёрные / Нейтралы» —
 * три существительных во множественном, где согласования по роду нет вовсе. Разошлись они
 * ровно потому, что слова стояли двумя копиями: ничего другого и не бывает.
 *
 * Проверяется поэтому и слово, и то, что источник у него один.
 *
 * **Task 19, Stage 3.** `factionLabel`/`factionVerdict`/`factionActorNoun` read `FactionWords`
 * now, resolved once by `factionWords()` — a plain-JVM test has no `Context` to resolve it with,
 * so this file reads the same values from `values-ru/strings.xml` by key
 * ([testFactionWords], the same shape `night/NightTestWords.kt`'s `testNightWords` already draws).
 */
class FactionLabelTest {

    private val words = testFactionWords()

    /**
     * Буквальные слова стоят один раз — здесь. Остальные проверки файла сверяются
     * с [factionLabel], а не с этим списком: тест, повторяющий слова вторым списком,
     * стал бы той самой второй копией, против которой он написан.
     */
    @Test
    fun `три существительных во множественном числе`() {
        assertEquals(
            mapOf(
                Faction.RED to "Красные",
                Faction.BLACK to "Чёрные",
                Faction.NEUTRAL to "Нейтралы",
            ),
            Faction.entries.associateWith { factionLabel(it, words) },
        )
    }

    /**
     * **Ни одно из трёх не стоит в единственном числе** — а ряд разошёлся ровно этим:
     * «Красная», «Чёрная» согласовывались с «ролью», «Нейтрал» не согласовывался ни с чем.
     * Именительный множественного кончается на «ы» или «е», единственное — на что угодно
     * ещё: «-ая» у прилагательного, согласный у «Нейтрала».
     *
     * Проверка названа через окончание, а не списком запрещённых слов: список повторил бы
     * прежний ряд четвёртой копией и устарел бы вместе с ним.
     */
    @Test
    fun `ни одно из трёх слов не стоит в единственном числе`() {
        val labels = Faction.entries.map { factionLabel(it, words) }
        val singular = labels.filterNot { it.last() in "ые" }

        assertEquals(
            emptyList(),
            singular,
            "из ряда $labels выпало значение: множественное " +
                "число тут не украшение, а то, чем снято согласование по роду",
        )
    }

    /**
     * Все три места берут слова отсюда, а не пишут свои. Третье — список ролей: копия стояла
     * и там, строчными и с тем же рассогласованием, «красная / чёрная / нейтрал».
     *
     * Состав стола словарь больше не зовёт сам: он зовёт `FactionHeadline`, а тот — словарь.
     * Заголовок фракции переехал в общее, когда его позвал второй экран — доска.
     */
    @Test
    fun `редактор роли, заголовок фракции и список ролей зовут общий словарь`() {
        for (path in listOf("roles/RoleEditorScreen.kt", "roles/RoleListScreen.kt", "common/FactionHeadline.kt")) {
            val text = source(path).readText()

            assertTrue("factionLabel(" in text, "$path не зовёт общий словарь фракций")
            for (faction in Faction.entries) {
                val word = factionLabel(faction, words)
                assertTrue("\"$word\"" !in text, "$path снова пишет «$word» сам")
                assertTrue(
                    "\"${word.lowercase()}\"" !in text,
                    "$path снова пишет «${word.lowercase()}» сам — регистр копию не оправдывает",
                )
            }
        }
    }

    /**
     * **Второй копии в приложении нет.**
     *
     * Ищется не слово, а **словарь**: место, где значение `Faction` переводится в русскую
     * строку. Считать по словам было бы неверно — «Красные» и «Нейтралы» стоят ещё
     * и в имени группы, которая ходит ночью, а «Чёрные» и «Нейтралы» — в заголовке колонки
     * ленты фаз, где они называют десяток очереди пробуждения, а не фракцию.
     *
     * Словарей пять, и каждый отвечает на свой вопрос:
     *
     * | вопрос | словарь | где |
     * |---|---|---|
     * | какая это фракция | [factionLabel] | `FactionText.kt` |
     * | кто он (ответ проверки) | `factionVerdict` | `NightText.kt` |
     * | кто сейчас встаёт | `factionActorNoun` | `NightText.kt` |
     * | чем кончилась партия | `winnerLine` | `GameOverScreen.kt` |
     * | чем кончилась партия, строкой архива | `winnerText` | `ArchiveText.kt` |
     *
     * Последние два — **целые фразы про исход**, а не имена фракции, и словарь классификации
     * они не повторяют. Между собой они, впрочем, уже разошлись: «Победили красные» против
     * «победил город». Это отдельная болезнь и отдельная правка; здесь они стоят затем, чтобы
     * проверка про **классификацию** не молчала о том, что видит.
     *
     * Шестого быть не должно: именно так и разъехались первые три.
     *
     * **Task 19, Stage 3: the literal scanner no longer sees these three dictionaries** — they
     * read `FactionWords` instead of a string literal. The check below holds the same branch
     * count the same way `winnerLine`/`winnerText` already do below: by the call `words.<field>`,
     * not by the literal.
     *
     * Four `when`s, not three: [factionLabelMidSentence] is not a sixth dictionary but the
     * mid-sentence form of the first, [factionLabel], and lives in the same file rather than
     * drifting from it — exactly what this test guards against.
     */
    @Test
    fun `словарей фракции ровно пять и каждый на своём месте`() {
        val fields = FIELD_DICTIONARY.findAll(source("common/FactionText.kt").readText())
            .map { it.groupValues[2] }
            .toList()

        assertEquals(Faction.entries.size * 4, fields.size, "the branches across the four `when`s in FactionText.kt are no longer twelve: $fields")
        assertEquals(fields.size, fields.toSet().size, "two dictionary branches read the same field: $fields")
    }

    /**
     * Четвёртый словарь — `winnerLine` — не пропал, а переехал на `stringResource` (Task 19,
     * Stage 3), и литеральный сканер выше об этом не знает. Здесь считаются не слова, а поля:
     * ровно три ветки, и у каждой фракции — своё поле, а не общее на всех, которое стёрло бы
     * разницу между «победили красные» и «победил нейтрал» тем же способом, каким её однажды
     * стёрло совпадение по родовому окончанию (см. класс-комментарий).
     */
    @Test
    fun `словарь конца партии называет три разных поля слов, по одному на фракцию`() {
        val fields = FIELD_DICTIONARY.findAll(source("over/GameOverScreen.kt").readText())
            .map { it.groupValues[2] }
            .toList()

        assertEquals(Faction.entries.size, fields.size, "веток в winnerLine стало не три: $fields")
        assertEquals(fields.size, fields.toSet().size, "две фракции читают одно и то же поле: $fields")
    }

    /**
     * The fifth dictionary — `winnerText` in `ArchiveText.kt` — moved by the same trick
     * (Task 19, Stage 3): the same check as `winnerLine`'s above, because the literal scanner
     * does not see the indirection through `ArchiveWords`.
     */
    @Test
    fun `the archive dictionary names three distinct word fields, one per faction`() {
        val fields = FIELD_DICTIONARY.findAll(source("archive/ArchiveText.kt").readText())
            .map { it.groupValues[2] }
            .toList()

        assertEquals(Faction.entries.size, fields.size, "winnerText's branches are no longer three: $fields")
        assertEquals(fields.size, fields.toSet().size, "two factions read the same field: $fields")
    }

    private fun source(path: String): File = File(sourceRoot, path).also {
        assertTrue(it.isFile, "не найден ${it.path} — проверка смотрит в пустоту")
    }

    private val sourceRoot: File = AppSourceTree.root(SOURCE_PATH)

    private companion object {
        const val SOURCE_PATH = "app/src/main/kotlin/me/strlnkv/mafia/app"

        /** A branch shaped `Faction.RED -> words.field` — a field, not a string (Task 19, Stage 3). */
        val FIELD_DICTIONARY = Regex("""Faction\.(RED|BLACK|NEUTRAL)\s*->\s*words\.(\w+)""")
    }
}
