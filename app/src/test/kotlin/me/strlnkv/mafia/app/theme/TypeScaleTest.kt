package me.strlnkv.mafia.app.theme

import androidx.compose.ui.text.TextStyle
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * **Шкала §3 и `MafiaType` называют одни и те же числа.**
 *
 * Разошлись они молча и держались так до тех пор, пока кегли не померили по пикселям
 * на живом телефоне. Механика расхождения одна и та же в обоих случаях: **одно имя
 * на две разные величины**. `seatNumber` в теме был 28 (крупный номер в строке рассадки),
 * а в таблице стоял против 13 (мелкая метка в углу плитки); `count` в теме 22 (цифра
 * в строке), в таблице 26 (счёт голосов). Обе «вторые» величины существуют — но живут
 * своим `copy` в `SeatTileType`, а не в теме, и в таблице у них теперь свои строки.
 *
 * Заодно ловится третий вид расхождения: **ступень, которую никто не зовёт**. `answer` (26)
 * простояла мёртвой при том, что §2 отдельно писала, что отдельной ступени под ответ
 * проверки нет.
 */
class TypeScaleTest {

    /** Ступень темы и её кегль — то, что таблица §3 обязана печатать без правки. */
    private val scale: List<Pair<String, TextStyle>> = listOf(
        "result" to MafiaType.result,
        "cue" to MafiaType.cue,
        "seatNumber" to MafiaType.seatNumber,
        "count" to MafiaType.count,
        "question" to MafiaType.question,
        "body" to MafiaType.body,
        "note" to MafiaType.note,
        "label" to MafiaType.label,
        "micro" to MafiaType.micro,
    )

    @Test
    fun `каждая ступень темы стоит в таблице со своим кеглем`() {
        val spec = specText()
        for ((name, style) in scale) {
            val row = Regex("""^\| `$name` \| (\d+) /""", RegexOption.MULTILINE).find(spec)
            assertTrue(row != null, "ступени `$name` нет в таблице §3")
            assertEquals(
                style.fontSize.value.toInt(),
                row.groupValues[1].toInt(),
                "§3 печатает против `$name` не тот кегль, что стоит в теме",
            )
        }
    }

    /**
     * И обратное: **в таблице нет имён темы, которых в теме нет**. Иначе следующий читатель
     * пойдёт искать ступень, которую удалили, и заведёт её заново.
     */
    @Test
    fun `таблица не называет ступеней, которых в теме нет`() {
        val spec = specText()
        val named = Regex("""^\| `(\w+)` \| \d+ /""", RegexOption.MULTILINE)
            .findAll(spec).map { it.groupValues[1] }.toSet()
        val known = scale.map { it.first }.toSet()

        assertEquals(
            emptySet(),
            named - known,
            "таблица §3 называет ступени, которых в `MafiaType` больше нет",
        )
    }

    /**
     * **Мёртвых ступеней в теме нет.** Ступень, которую не зовёт никто, — это приглашение
     * позвать её не туда: она выглядит частью шкалы и не проверена ни одним экраном.
     */
    @Test
    fun `каждую ступень темы кто-то зовёт`() {
        val sources = sourceRoot.walkTopDown()
            .filter { it.isFile && it.extension == "kt" && it.name != "Theme.kt" }
            .map { it.readText() }
            .toList()

        val unused = scale.map { it.first }.filter { name ->
            sources.none { "MafiaType.$name" in it }
        }
        assertEquals(emptyList(), unused, "ступени темы не зовёт никто: $unused")
    }

    private fun specText(): String = File(root(), SPEC).readText()

    private val sourceRoot: File get() = File(root(), SOURCE)

    private fun root(): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null && !File(dir, SPEC).isFile) dir = dir.parentFile
        val found = dir ?: File(".")
        assertTrue(File(found, SPEC).isFile, "не найдена спека — тест смотрит в пустоту")
        return found
    }

    private companion object {
        const val SPEC = "docs/superpowers/specs/2026-08-30-visual-system.md"
        const val SOURCE = "app/src/main/kotlin/me/strlnkv/mafia/app"
    }
}
