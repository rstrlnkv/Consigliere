package me.strlnkv.mafia.app.setup

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Две вещи про подсказку из клуба, которых не видно в её поведении и которые ломаются
 * молча. Обе — про **устройство** строки, поэтому проверяются по исходнику: сломанной
 * оказывается конструкция, а не результат, и снимок экрана врёт про обе.
 *
 * 1. **Подсказка не занимает места в строке.** Она рисуется окном (`Popup`), которое
 *    в раскладке не участвует вовсе. Стоит однажды нарисовать её колонкой под полем —
 *    и строка станет выше ровно в тот момент, когда под пальцем ведущего идёт список.
 *
 * 2. **В строке нет ни ключа у `remember`, ни эффекта.** Черновик ввода живёт без ключей
 *    намеренно (`SeatRow` объясняет почему), и `remember(ключ)` рядом с ним разошёлся бы
 *    с черновиком в тот самый кадр, когда модель ответила на нажатую букву. Этот же корень
 *    дал зависание голосования и утечку роли на раздаче — симптомы несравнимые, ошибка одна.
 */
class SeatingHintTest {

    private val source: String by lazy {
        val root = run {
            var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
            while (dir != null && !File(dir, SOURCE_PATH).isDirectory) dir = dir.parentFile
            File(dir ?: File("."), SOURCE_PATH)
        }
        File(root, "me/strlnkv/mafia/app/setup/SeatingScreen.kt").readText()
    }

    @Test
    fun `the test is actually looking at the row`() {
        assertTrue(body("SeatRow").isNotEmpty(), "не нашлась SeatRow — проверка смотрит в пустоту")
        assertTrue(body("ClubHint").isNotEmpty(), "не нашлась ClubHint — проверка смотрит в пустоту")
        assertTrue("ClubHint(" in body("SeatRow"), "строка перестала звать подсказку — проверять нечего")
    }

    @Test
    fun `подсказка рисуется окном, а не строкой`() {
        val hint = body("ClubHint")
        val popup = hint.indexOf("Popup(")
        assertTrue(popup >= 0, "подсказка перестала быть окном — теперь она меняет высоту строки")

        val outside = EMITTERS.findAll(hint)
            .filter { it.range.first < popup }
            .map { it.value.trim() }
            .toList()

        assertEquals(
            emptyList(),
            outside,
            "перед окном подсказки появилась разметка — она встанет в раскладку строки " +
                "и список прыгнет под пальцем: $outside",
        )
    }

    @Test
    fun `в строке рассадки нет ни ключа у remember, ни эффекта`() {
        val row = body("SeatRow")

        assertEquals(
            emptyList(),
            KEYED_REMEMBER.findAll(row).map { it.value }.toList(),
            "`remember(ключ)` рядом с бесключевым черновиком ввода — тот самый корень, " +
                "что дал зависание голосования и утечку роли на раздаче",
        )
        assertEquals(
            emptyList(),
            EFFECT.findAll(row).map { it.value }.toList(),
            "эффект в строке списка запускается на своём ключе и расходится с черновиком; " +
                "подсказка считается в композиции, и заводить его незачем",
        )
    }

    /**
     * Тело функции [name]: от `{` после списка параметров до парной скобки — **без
     * комментариев**. Комментарий, объясняющий, почему в строке нет `remember(ключ)`,
     * не должен ловиться проверкой на `remember(ключ)`: тогда объяснение стоило бы дороже
     * ошибки, а проверка ловила бы слова вместо кода.
     */
    private fun body(name: String): String {
        val declared = Regex("fun\\s+$name\\s*\\(").find(source) ?: return ""
        val params = balanced(source.indexOf('(', declared.range.last - 1), '(', ')') ?: return ""
        val open = source.indexOf('{', params).takeIf { it >= 0 } ?: return ""
        val end = balanced(open, '{', '}') ?: return ""
        return withoutComments(source.substring(open, end))
    }

    /** Тот же текст, где комментарии заменены пробелами: длины и порядок не съезжают. */
    private fun withoutComments(text: String): String {
        val out = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            when {
                text.startsWith("//", i) -> {
                    while (i < text.length && text[i] != '\n') { out.append(' '); i++ }
                }
                text.startsWith("/*", i) -> {
                    val close = text.indexOf("*/", i + 2).takeIf { it >= 0 }?.plus(2) ?: text.length
                    while (i < close) { out.append(if (text[i] == '\n') '\n' else ' '); i++ }
                }
                text[i] == '"' -> {
                    out.append(text[i]); i++
                    while (i < text.length && text[i] != '"' && text[i] != '\n') {
                        out.append(text[i]); i += 1
                    }
                    if (i < text.length) { out.append(text[i]); i++ }
                }
                else -> { out.append(text[i]); i++ }
            }
        }
        return out.toString()
    }

    /** Индекс сразу за парной скобкой. Литералы и комментарии внутри в счёт скобок не идут. */
    private fun balanced(from: Int, open: Char, close: Char): Int? {
        var depth = 0
        var i = from
        while (i < source.length) {
            val c = source[i]
            when {
                source.startsWith("//", i) -> while (i < source.length && source[i] != '\n') i++
                source.startsWith("/*", i) -> {
                    i = source.indexOf("*/", i + 2).takeIf { it >= 0 }?.plus(2) ?: source.length
                }
                c == '"' -> {
                    i++
                    while (i < source.length && source[i] != '"' && source[i] != '\n') {
                        i += if (source[i] == '\\') 2 else 1
                    }
                    i++
                }
                c == '\'' -> {
                    i++
                    while (i < source.length && source[i] != '\'') i += if (source[i] == '\\') 2 else 1
                    i++
                }
                c == open -> { depth++; i++ }
                c == close -> { depth--; i++; if (depth == 0) return i }
                else -> i++
            }
        }
        return null
    }

    private companion object {
        const val SOURCE_PATH = "app/src/main/kotlin"

        /** Всё, что рисует: появившись до окна, оно займёт место в строке. */
        val EMITTERS = Regex("\\b(?:Box|Column|Row|Text|Spacer|Surface|Card|LazyColumn|HorizontalDivider)\\s*\\(")
        val KEYED_REMEMBER = Regex("remember\\s*\\([^)]")
        val EFFECT = Regex("\\b(?:LaunchedEffect|DisposableEffect|SideEffect|produceState|rememberCoroutineScope)\\s*\\(")
    }
}
