package me.strlnkv.mafia.app.common

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree

/**
 * Проверка не на экран, а на **утверждение**: в строке списка не стоит слово, которое
 * повторяется в каждой строке.
 *
 * Правило ([[signs-and-glyphs#Words name an action and a sign repeats it]]) проведено по повторению,
 * а не по типу контрола: слово там, где действие **называют**, знак там, где оно **повторяется
 * в каждой строке**. «Карточка» на каждой из четырнадцати строк клуба — восемьдесят dp текста,
 * из которых ведущий за вечер нажмёт один; знак занимает 32 и говорит не меньше, а самое частое
 * действие строки вообще обходится без подписи — строку открывают тапом.
 *
 * Поэтому проверяется исходный текст экранов, а не отрисовка: утверждение сформулировано
 * про **подписи в строке списка**, и подпись — свойство текста. Разбор идёт по функции строки:
 * собственное действие экрана сюда не входит намеренно — «Завести роль» под списком ролей
 * называет действие один раз и словом остаётся.
 */
class ListRowTest {

    /**
     * Одна строка одного списка.
     *
     * @param opensByTap строка открывает свой объект тапом. Так живут карточка игрока,
     *   форма роли и карточка партии: действие есть у каждой строки, и подписи ему не нужно.
     * @param singleLine тексты строки не переносятся. Это не про красоту: список с правкой
     *   отбирает у текста ширину под управление, и переносящийся текст сменил бы высоту строки
     *   ровно в тот момент, когда ведущий нажал «Править». То же правило, что закрепление
     *   слотов на игровых экранах (`PinnedHeaderTest`), только здесь его держит `maxLines`.
     * @param words подписи словами, которые в этой строке законны, — с причиной, по которой
     *   каждая законна. Список конечный: следующее слово в строке должно стать осознанным
     *   решением, а не случайностью.
     */
    private data class Listed(
        val path: String,
        val row: String,
        val opensByTap: Boolean,
        val singleLine: Boolean,
        val words: Map<String, String> = emptyMap(),
    )

    private val registry: List<Listed> = listOf(
        Listed(
            path = "club/ClubScreen.kt",
            row = "ClubPlayerRow",
            opensByTap = true,
            singleLine = true,
        ),
        Listed(
            path = "club/ClubScreen.kt",
            row = "GuestRow",
            // Открывать нечего: карточки у гостя нет, в приложении о нём известно одно имя.
            // Действие в строке одно, и оно уже знак.
            opensByTap = false,
            singleLine = true,
        ),
        Listed(
            path = "roles/RoleListScreen.kt",
            row = "RoleRow",
            opensByTap = true,
            singleLine = true,
            words = mapOf(
                "Вернуть исходную" to "стоит у изменённой встроенной роли, то есть у одной-двух " +
                    "за всю библиотеку, — это действие называют, а не повторяют",
            ),
        ),
        Listed(
            path = "archive/ArchiveScreen.kt",
            row = "ArchiveGameRow",
            opensByTap = true,
            // Архив правкой строки не занимается: ширину у текста тут отбирать некому,
            // и вторая строка причины вправе перенестись целиком.
            singleLine = false,
            words = mapOf(
                "Продолжить" to "незакрытая партия в списке одна — ради неё архив и затевался",
                "Удалить" to "стоит только в режиме правки, то есть ровно тогда, когда ведущий " +
                    "сам позвал управление, — и в этом виде оно в строке единственное, потому что " +
                    "«Продолжить» ему место уступает. Знаком не лечится: набор знаков строки " +
                    "закрыт двумя (`RowSign`), и «−» там означает «убрать из списка», а не " +
                    "«уничтожить насовсем» — клубная отставка обратима, а удаление партии нет. " +
                    "Взять «−» сюда значило бы дать одному знаку два разных исхода",
            ),
        ),
        Listed(
            path = "setup/SeatingScreen.kt",
            row = "SeatRow",
            // Строка рассадки — это поле ввода: тап по ней ставит курсор, а не открывает
            // ничего. Порядок правится ▲▼, и они уже знаки. Слов в строке не осталось:
            // «Из клуба» ушла из каждой строки в подсказку самого поля и в разовое
            // «Заполнить из клуба» в шапке — долг закрыт, а не разрешён.
            opensByTap = false,
            singleLine = false,
        ),
    )

    // ── Само утверждение ─────────────────────────────────────────────────────────

    @Test
    fun `в строке списка не стоит слово, повторённое в каждой строке`() {
        val offenders = registry.flatMap { row ->
            labelsOf(bodyOf(row))
                .filter { CYRILLIC.containsMatchIn(it) }
                .filter { it !in row.words }
                .map { "${row.path}/${row.row}: «$it»" }
        }

        assertEquals(
            emptyList(),
            offenders,
            "слово, повторённое вдоль списка, перестаёт называть и начинает шуметь ([[signs-and-glyphs#Words name an action and a sign repeats it]]): " +
                "либо знак, либо тап по строке, либо причина в реестре: $offenders",
        )
    }

    /**
     * **Канарейка.** Проверка обязана ловить слово, вернувшееся в строку, а не радоваться
     * тому, что разбор ничего не нашёл. Слово подкладывается в текст функции строки —
     * ровно так, как его написал бы следующий.
     */
    @Test
    fun `слово, вернувшееся в строку списка, ловится`() {
        val fake = """
            @Composable
            private fun FakeRow(onEdit: () -> Unit) {
                Row {
                    Text(text = "Аня", style = MafiaType.body)
                    TextButton(onClick = onEdit) { Text("Карточка") }
                }
            }
        """.trimIndent()

        assertEquals(
            listOf("Карточка"),
            labelsOf(body(fake, "FakeRow")).filter { CYRILLIC.containsMatchIn(it) },
            "разбор не видит подписи кнопки внутри строки — тогда и утверждение выше ничего не значит",
        )
    }

    @Test
    fun `строку списка открывают тапом, а не подписью`() {
        val missed = registry
            .filter { it.opensByTap }
            .filter { ".clickable(" !in bodyOf(it) }
            .map { "${it.path}/${it.row}" }

        assertEquals(
            emptyList(),
            missed,
            "у строки отобрали подпись действия и не дали взамен тап — действие потеряно: $missed",
        )
    }

    /**
     * Каждый текст строки — в одну строку. Считается по совпадению: сколько в строке списка
     * текстов, столько и `maxLines = 1`. Так проверка ловит **добавленный** текст, а не только
     * снятый признак у старого.
     */
    @Test
    fun `текст строки списка не переносится`() {
        val offenders = registry.filter { it.singleLine }.mapNotNull { row ->
            val body = bodyOf(row)
            val texts = TEXT_CALL.findAll(withoutButtons(body)).count()
            val pinned = SINGLE_LINE.findAll(body).count()
            if (texts == pinned) null else "${row.path}/${row.row}: текстов $texts, в одну строку $pinned"
        }

        assertEquals(
            emptyList(),
            offenders,
            "переносящийся текст меняет высоту строки, когда управление отбирает у неё ширину, " +
                "и список прыгает под пальцем ведущего: $offenders",
        )
    }

    /**
     * Долг остаётся долгом ровно до тех пор, пока он есть. Разрешение, которое ничего
     * не разрешает, — будущая дыра: «Из клуба» лечится не знаком, а подсказкой прямо в поле
     * (макет 12 в [[design/screens.html]]), и когда её напишут, эта строка реестра обязана уйти
     * вместе с кнопкой.
     */
    @Test
    fun `записанный долг сверяется с исходниками`() {
        val paid = registry.flatMap { row ->
            row.words.filterValues { it == DEBT }.keys
                .filterNot { word -> labelsOf(bodyOf(row)).contains(word) }
                .map { "${row.path}/${row.row}: «$it»" }
        }

        assertEquals(
            emptyList(),
            paid,
            "долг в реестре есть, а слова в строке уже нет — вычеркни строку реестра: $paid",
        )
    }

    // ── Разбор исходников ────────────────────────────────────────────────────────

    @Test
    fun `the test is actually looking at the rows`() {
        assertTrue(sourceRoot.isDirectory, "не найден $SOURCE_PATH — тест смотрит в пустоту")
        registry.forEach { row ->
            val file = File(sourceRoot, "me/strlnkv/mafia/app/${row.path}")
            assertTrue(file.isFile, "не найден ${file.path} — строка реестра смотрит в пустоту")
            assertTrue(
                bodyOf(row).isNotEmpty(),
                "в ${row.path} не нашлась функция строки ${row.row} — её переименовали, " +
                    "и проверка молча перестала смотреть на список",
            )
        }
    }

    private fun bodyOf(row: Listed): String =
        body(File(sourceRoot, "me/strlnkv/mafia/app/${row.path}").readText(), row.row)

    /** Тело функции [name]: от `{` после списка параметров до парной скобки. */
    private fun body(text: String, name: String): String {
        val declared = Regex("fun\\s+$name\\s*\\(").find(text) ?: return ""
        val params = balanced(text, text.indexOf('(', declared.range.last - 1), '(', ')') ?: return ""
        val open = text.indexOf('{', params).takeIf { it >= 0 } ?: return ""
        val end = balanced(text, open, '{', '}') ?: return ""
        return text.substring(open, end)
    }

    /** Подписи кнопок внутри куска текста. Разбор тот же, что у `ButtonLabelTest`. */
    private fun labelsOf(text: String): List<String> = callsOf(text)
        .flatMap { (from, to) -> LABEL.findAll(text.substring(from, to)).map { it.groupValues[1] } }
        .distinct()

    /** Границы вызовов кнопок: от открывающей скобки до конца лямбды подписи. */
    private fun callsOf(text: String): List<Pair<Int, Int>> = BUTTON_CALL.findAll(text)
        .mapNotNull { match ->
            val open = text.indexOf('(', match.range.last - 1).takeIf { it >= 0 } ?: return@mapNotNull null
            var end = balanced(text, open, '(', ')') ?: return@mapNotNull null
            var after = end
            while (after < text.length && text[after].isWhitespace()) after++
            if (after < text.length && text[after] == '{') {
                end = balanced(text, after, '{', '}') ?: end
            }
            match.range.first to end
        }
        .toList()

    /**
     * Тот же текст без вызовов кнопок. Подпись кнопки — это тоже `Text`, но переносится она
     * по своим правилам: считать её среди текстов строки значило бы требовать `maxLines`
     * от подписи, у которой свой `maxLines` и высота-минимум (`heightIn(min = size.height)` в `Buttons.kt`):
     * при крупном системном шрифте кнопка растёт, а не обрезает себя ([[the-game-screens-on-any-phone#Nothing is clipped in silence]]).
     */
    private fun withoutButtons(text: String): String {
        var result = text
        for (call in callsOf(text).sortedByDescending { it.first }) {
            result = result.removeRange(call.first, call.second)
        }
        return result
    }

    /** Индекс сразу за парной скобкой. Литералы и комментарии внутри в счёт скобок не идут. */
    private fun balanced(text: String, from: Int, open: Char, close: Char): Int? {
        var depth = 0
        var i = from
        while (i < text.length) {
            val c = text[i]
            when {
                text.startsWith("//", i) -> while (i < text.length && text[i] != '\n') i++
                text.startsWith("/*", i) -> {
                    i = text.indexOf("*/", i + 2).takeIf { it >= 0 }?.plus(2) ?: text.length
                }
                c == '"' -> {
                    i++
                    while (i < text.length && text[i] != '"' && text[i] != '\n') {
                        i += if (text[i] == '\\') 2 else 1
                    }
                    i++
                }
                c == open -> { depth++; i++ }
                c == close -> { depth--; i++; if (depth == 0) return i }
                else -> i++
            }
        }
        return null
    }

    private val sourceRoot: File = AppSourceTree.root(SOURCE_PATH)

    private companion object {
        const val SOURCE_PATH = "app/src/main/kotlin"

        /**
         * Причина, которая честно говорит, что причины нет: кнопка «Из клуба» стоит в каждой
         * строке рассадки и правилу ([[signs-and-glyphs#Words name an action and a sign repeats it]]) противоречит. Знаком она не лечится — макет 12 убирает
         * её вовсе, заменяя подсказкой из клуба прямо в поле ввода, а это уже не подпись,
         * а поведение поля.
         */
        const val DEBT = "долг: правилу противоречит, лечится не знаком, а подсказкой в поле (макет 12)"

        val BUTTON_CALL = Regex("\\b(?:Mafia)?(?:Outlined|Text|FilledTonal|Elevated)?Button\\s*\\(")
        val LABEL = Regex("(?:Text\\(|text\\s*=\\s*)\"([^\"\\n]*)\"")
        val TEXT_CALL = Regex("\\bText\\s*\\(")
        val SINGLE_LINE = Regex("maxLines\\s*=\\s*1\\b")
        val CYRILLIC = Regex("[а-яёА-ЯЁ]")
    }
}
