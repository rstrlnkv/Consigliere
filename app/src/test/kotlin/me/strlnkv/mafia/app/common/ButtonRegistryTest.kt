package me.strlnkv.mafia.app.common

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree

/**
 * **Кнопки в приложении — свои, а не Material.**
 *
 * Сырая `Button` выглядит на скриншоте почти так же, и в этом вся беда: она не морфит при
 * нажатии ([[the-interface#Ripple is extinguished whole]]: форма вместо ripple, морф — работа кнопки),
 * берёт радиусы shape scale Material вместо пары «покой → нажато» ([[buttons-and-shapes#Each component has its own pair of radii]]) и заливается `primary` схемы вместо единственной сплошной заливки экрана.
 * Ни одну из трёх разниц нельзя увидеть на неподвижном кадре, и все три возвращаются одной строкой импорта.
 *
 * Поэтому проверяется **исходный текст**: разница между `Button` и `MafiaButton` живёт
 * в вызове, а не в отрисовке. Тем же способом держатся подписи (`ButtonLabelTest`)
 * и строки списков (`ListRowTest`).
 *
 * Проверок здесь три, и это три разных утверждения [[buttons-and-shapes#At most one filled button on a screen]]:
 *
 * 1. кнопку Material напрямую не зовут — ни по имени, ни импортом;
 * 2. текстовый стиль живёт только там, где его оставил этот раздел, — на отмене **в диалоге**;
 * 3. залитая — одна на экран.
 */
class ButtonRegistryTest {

    /**
     * Кто имеет право звать Material напрямую.
     *
     * `common/Buttons.kt` — сама лесенка: она из `Button` и `OutlinedButton` и сделана.
     *
     * Двух файлов ночи здесь больше нет, и ушли они **не по памяти**: доска и разбор перешли
     * на лесенку, канарейка ниже уронила проверку в ту же минуту, и вычеркнуть строки
     * пришлось, чтобы вернуть зелёный. Ровно затем она и написана — исключение, которому
     * нечего прощать, переживает свою причину молча.
     */
    private val allowedRaw = mapOf(
        "common/Buttons.kt" to "сама лесенка: из `Button` и `OutlinedButton` она и сделана",
    )

    /** Исключения, которые обязаны исчезнуть вместе с причиной. Сейчас таких нет. */
    private val temporary = emptySet<String>()

    /**
     * Где залитых в теле функции больше одной **законно** — с числом, а не с разрешением.
     *
     * `Controls` мастера ночи держит три в трёх взаимоисключающих ветках, и на экране
     * в любой момент залита ровно одна:
     *
     * - шагов у ночи нет — ряд схлопывается в одну кнопку «Доска», и главная она;
     * - ряд не встал в ширину экрана — «Дальше» уходит на свой этаж во всю ширину
     *   (третья ступень `NightControls`; подпись молча не режут — [[the-game-screens-on-any-phone#Nothing is clipped in silence]]);
     * - обычный ряд — «Дальше» ступенью M справа.
     *
     * Число здесь — потолок, а не отметка «проверено»: четвёртая залитая в этой функции
     * пройти не сможет. Растёт оно ровно на ветку, и каждая ветка названа выше.
     */
    private val twoFilledOnPurpose = mapOf(
        "night/NightScreen.kt · ColumnScope.Controls" to 3,
    )

    // ── Проверка правда видит исходники ──────────────────────────────────────────

    @Test
    fun `the test is actually looking at the screens`() {
        assertTrue(sourceRoot.isDirectory, "не найден $SOURCE_PATH — проверка смотрит в пустоту")
        assertTrue(sources.size >= 20, "файлов нашлось всего ${sources.size} — так не бывает")
        assertTrue(
            sources.sumOf { file -> ownButtons(file.readText()) } >= 30,
            "своих кнопок нашлось меньше тридцати — разбор сломался, а не кнопки кончились",
        )
    }

    // ── Кнопку Material напрямую не зовут ────────────────────────────────────────

    @Test
    fun `сырую кнопку Material никто не зовёт`() {
        val offenders = sources.flatMap { file ->
            val path = relative(file)
            if (path in allowedRaw) return@flatMap emptyList()
            val text = file.readText()
            val calls = RAW_CALL.findAll(text)
                // Отмена в диалоге — единственное место, где остаётся текстовый стиль ([[buttons-and-shapes#At most one filled button on a screen]]);
                // её законность проверяется отдельно, ниже.
                .filterNot { it.groupValues[1] == "TextButton" }
                .map { "$path:${lineOf(text, it.range.first)} → ${it.groupValues[1]}" }
            val imports = RAW_IMPORT.findAll(text).map { "$path: импорт ${it.groupValues[1]}" }
            (calls + imports).toList()
        }

        assertEquals(
            emptyList(),
            offenders,
            "Сырая кнопка Material не морфит при нажатии, берёт чужие радиусы и чужую " +
                "заливку — ни одной из трёх разниц не видно на кадре ([[buttons-and-shapes#At most one filled button on a screen]]). " +
                "Зови `MafiaButton` или `MafiaOutlinedButton`:\n" + offenders.joinToString("\n"),
        )
    }

    /**
     * **Канарейка на исключение.** Список выше не может пережить свою причину: как только
     * ночь перейдёт на лесенку, её файлы обязаны уйти отсюда. Иначе через полгода никто
     * не вспомнит, временное это исключение или всегдашнее.
     */
    @Test
    fun `временное исключение живо только пока ему есть что прощать`() {
        val idle = temporary.filter { path ->
            val text = File(sourceRoot, path).takeIf { it.isFile }?.readText() ?: return@filter true
            RAW_CALL.findAll(text).none()
        }

        assertEquals(
            emptyList(),
            idle,
            "в этих файлах сырых кнопок больше нет — убери их из `allowedRaw`, " +
                "иначе исключение переживёт причину: $idle",
        )
    }

    // ── Текстовый стиль — только отмена в диалоге ────────────────────────────────

    /**
     * [[buttons-and-shapes#At most one filled button on a screen]]: текстовый стиль — только отмена в диалогах. Не по имени файла,
     * а по месту: каждый `TextButton` обязан стоять **внутри вызова `AlertDialog`**.
     *
     * Мест, где текстовая кнопка выглядела уместной, было больше: переключатель вида
     * в шапке списка, ▲▼ в строке рассадки, «Отменить» в форме роли. Первый стал обычным
     * текстом с целью касания (`ListModeButton`) — макет и рисует его текстом; второе
     * стало знаком в строке; третье — контурной кнопкой: форма роли это экран, а не диалог.
     */
    @Test
    fun `текстовая кнопка стоит только в диалоге`() {
        val offenders = sources.flatMap { file ->
            val path = relative(file)
            if (path == "common/Buttons.kt" || path in temporary) return@flatMap emptyList()
            val text = file.readText()
            val dialogs = spansOf(text, "AlertDialog")
            RAW_CALL.findAll(text)
                .filter { it.groupValues[1] == "TextButton" }
                .filterNot { call -> dialogs.any { call.range.first in it } }
                .map { "$path:${lineOf(text, it.range.first)}" }
                .toList()
        }

        assertEquals(
            emptyList(),
            offenders,
            "текстовый стиль оставлен отмене в диалоге и больше нигде ([[buttons-and-shapes#At most one filled button on a screen]]): $offenders",
        )
    }

    // ── Залитая — одна на экран ──────────────────────────────────────────────────

    /**
     * **Единица счёта — функция, а не файл.** Экран с четырьмя состояниями лежит в одном
     * файле четырьмя `@Composable`, и на каждом из них своё главное действие: голосование
     * держит «Подвести круг», «Подвести · N», «Готово · N», «Да» и «Дальше» — пять залитых
     * в одном файле и ровно по одной на то, что ведущий видит.
     *
     * Считать по файлу значило бы либо запретить это, либо не проверять ничего.
     */
    @Test
    fun `залитая кнопка — одна на экран`() {
        val offenders = sources.flatMap { file ->
            val text = file.readText()
            functionsOf(text).mapNotNull { (name, body) ->
                val where = "${relative(file)} · $name"
                val filled = FILLED_CALL.findAll(body).count()
                if (filled > (twoFilledOnPurpose[where] ?: 1)) "$where → залитых $filled" else null
            }
        }

        assertEquals(
            emptyList(),
            offenders,
            "Вторая залитая на экране означает, что главных действий два ([[buttons-and-shapes#At most one filled button on a screen]]). " +
                "Понизь одну до контурной:\n" + offenders.joinToString("\n"),
        )
    }

    /**
     * **Плавающая кнопка — приём экранов-списков, и на каждом она одна** (решение владельца).
     *
     * Прежняя редакция правила отпускала ровно один FAB на всё приложение, и он стоял
     * в клубе; библиотека ролей делала то же действие полноширинной кнопкой внизу. Разошлись
     * два экрана-близнеца не по вкусу, а по свету: полноширинная занимает 20 190 dp²
     * сплошного костяного против 3 136 у FAB — в семь раз больше, и «Роли» от этого были
     * самым светлым экраном приложения, ярче любого ночного.
     *
     * Правило по-прежнему про количество, но счёт теперь **на экран**: две плавающие кнопки
     * на одном экране означали бы два главных действия. Список ведётся руками — «список ли
     * это» из текста файла не выводится, — но тест проверяет, что каждый его пункт ещё
     * существует и что FAB не завёлся там, где его не звали.
     *
     * Архива в списке нет намеренно: у него главного действия нет вовсе, и ноль честнее
     * выдуманного главного ([[buttons-and-shapes#At most one filled button on a screen]]).
     * `common/Buttons.kt` исключён — там она объявлена, а не позвана.
     */
    @Test
    fun `плавающая кнопка живёт на экранах-списках, по одной на экран`() {
        val callers = sources
            .filterNot { relative(it) == "common/Buttons.kt" }
            .map { relative(it) to FAB_CALL.findAll(it.readText()).count() }
            .filter { (_, calls) -> calls > 0 }
            .sortedBy { it.first }

        assertEquals(
            listOf("club/ClubScreen.kt" to 1, "roles/RoleListScreen.kt" to 1),
            callers,
            "FAB стоит не на тех экранах или не по одному: $callers",
        )
    }

    // ── Разбор ───────────────────────────────────────────────────────────────────

    /** Тела верхнеуровневых функций: от объявления до следующего объявления. */
    private fun functionsOf(text: String): List<Pair<String, String>> {
        val heads = DECLARATION.findAll(text).toList()
        return heads.mapIndexed { index, head ->
            val end = heads.getOrNull(index + 1)?.range?.first ?: text.length
            head.groupValues[1] to text.substring(head.range.first, end)
        }
    }

    /** Диапазоны вызовов [name] вместе с их скобками — по парной скобке, а не по отступу. */
    private fun spansOf(text: String, name: String): List<IntRange> =
        Regex("\\b$name\\s*\\(").findAll(text).mapNotNull { match ->
            val open = text.indexOf('(', match.range.last - 1).takeIf { it >= 0 } ?: return@mapNotNull null
            balanced(text, open)?.let { open..it }
        }.toList()

    /** Индекс парной закрывающей скобки. Литералы и комментарии внутри в счёт не идут. */
    private fun balanced(text: String, from: Int): Int? {
        var depth = 0
        var i = from
        while (i < text.length) {
            when {
                text.startsWith("//", i) -> while (i < text.length && text[i] != '\n') i++
                text.startsWith("/*", i) ->
                    i = text.indexOf("*/", i + 2).takeIf { it >= 0 }?.plus(2) ?: text.length
                text[i] == '"' -> {
                    i++
                    while (i < text.length && text[i] != '"' && text[i] != '\n') {
                        i += if (text[i] == '\\') 2 else 1
                    }
                    i++
                }
                text[i] == '(' -> { depth++; i++ }
                text[i] == ')' -> { depth--; i++; if (depth == 0) return i - 1 }
                else -> i++
            }
        }
        return null
    }

    private fun ownButtons(text: String): Int = OWN_CALL.findAll(text).count()

    private fun lineOf(text: String, at: Int): Int = text.substring(0, at).count { it == '\n' } + 1

    private fun relative(file: File): String = file.path.removePrefix(sourceRoot.path + "/")

    private val sourceRoot: File = AppSourceTree.root(SOURCE_PATH)

    private val sources: List<File> =
        sourceRoot.walkTopDown().filter { it.isFile && it.extension == "kt" }.sortedBy { it.path }.toList()

    private companion object {
        const val SOURCE_PATH = "app/src/main/kotlin/me/strlnkv/mafia/app"

        /**
         * Кнопки Material поимённо. Tonal и Elevated в приложении не используются
         * ([[buttons-and-shapes#At most one filled button on a screen]]), `IconButton` — тоже: системных
         * иконок нет ни одной. Названы все, чтобы запрет не пришлось дописывать после того, как чужая кнопка уже приедет.
         *
         * **`FloatingActionButton` остаётся в списке и после того, как FAB завёлся.**
         * Экранам-спискам её отпускает ([[buttons-and-shapes#The floating button starts a new record]]), по одной на экран — проверка выше,
         * и живёт она в `common/Buttons.kt` (`MafiaFab`, размеры в `MafiaFabSize`) —
         * то есть ровно в том единственном файле, которому этот список и так всё разрешает.
         * Запрет от этого не ослаб: плавающая кнопка, позванная из экрана напрямую, уронит
         * проверку так же, как уронила бы вчера.
         *
         * Взгляд назад по букве и точке отсекает свои имена: в `MafiaOutlinedButton`
         * и `RowSignButton` границы слова перед `Button` нет, а `ButtonDefaults.` идёт
         * через точку.
         */
        val RAW_NAMES = listOf(
            "Button",
            "OutlinedButton",
            "TextButton",
            "FilledTonalButton",
            "ElevatedButton",
            "IconButton",
            "FilledIconButton",
            "OutlinedIconButton",
            "FloatingActionButton",
            "ExtendedFloatingActionButton",
        )

        val RAW_CALL = Regex("(?<![A-Za-z0-9_.])(${RAW_NAMES.joinToString("|")})\\s*\\(")

        /**
         * Импорт ловится отдельно от вызова: имя, приехавшее в файл, рано или поздно будет
         * позвано. `TextButton` в этот запрет не входит — одно законное место ему оставлено ([[buttons-and-shapes#At most one filled button on a screen]]),
         * а где оно, решает проверка по месту вызова, не по строке импорта.
         */
        val IMPORT_NAMES = RAW_NAMES - "TextButton"
        val RAW_IMPORT = Regex(
            "import androidx\\.compose\\.material3\\.(${IMPORT_NAMES.joinToString("|")})\\s*$",
            RegexOption.MULTILINE,
        )

        val OWN_CALL = Regex("(?<![A-Za-z0-9_.])Mafia(?:Outlined)?Button\\s*\\(")

        /**
         * Что считается залитой. `MafiaFab` считается наравне с `MafiaButton`: заливка
         * у него та же самая и единственная, и «не больше одной на экран» перестало бы
         * что-либо значить, если бы плавающая кнопка проходила мимо счёта. В клубе поэтому
         * залитых по-прежнему одна — FAB вместо прежней «Добавить игрока».
         */
        val FAB_CALL = Regex("(?<![A-Za-z0-9_.])MafiaFab\\s*\\(")
        val FILLED_CALL = Regex("(?<![A-Za-z0-9_.])(?:MafiaButton|MafiaFab)\\s*\\(")

        /** Верхнеуровневое объявление функции — с начала строки, как их и пишут в этом коде. */
        val DECLARATION = Regex("^(?:private |internal )?fun (?:<[^>]*> )?([A-Za-z0-9_.]+)\\s*\\(", RegexOption.MULTILINE)
    }
}
