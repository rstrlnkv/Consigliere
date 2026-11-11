package me.strlnkv.mafia.app.setup

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree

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
            AppSourceTree.root(SOURCE_PATH)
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
        val params = AppSourceTree.balanced(source, source.indexOf('(', declared.range.last - 1)) ?: return ""
        val open = source.indexOf('{', params).takeIf { it >= 0 } ?: return ""
        val end = AppSourceTree.balanced(source, open) ?: return ""
        return AppSourceTree.stripComments(source.substring(open, end))
    }

    private companion object {
        const val SOURCE_PATH = "app/src/main/kotlin"

        /** Всё, что рисует: появившись до окна, оно займёт место в строке. */
        val EMITTERS = Regex("\\b(?:Box|Column|Row|Text|Spacer|Surface|Card|LazyColumn|HorizontalDivider)\\s*\\(")
        val KEYED_REMEMBER = Regex("remember\\s*\\([^)]")
        val EFFECT = Regex("\\b(?:LaunchedEffect|DisposableEffect|SideEffect|produceState|rememberCoroutineScope)\\s*\\(")
    }
}
