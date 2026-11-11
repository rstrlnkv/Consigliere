package me.strlnkv.mafia.app.theme

import androidx.compose.ui.text.TextStyle
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import me.strlnkv.mafia.app.AppSourceTree

/**
 * **В теме нет мёртвых ступеней.**
 *
 * Разошлись когда-то шкала и `MafiaType` молча: **одно имя на две разные величины**.
 * `seatNumber` в теме был 28 (крупный номер в строке рассадки), а в таблице стоял против 13
 * (мелкая метка в углу плитки). Обе величины существуют — но «вторая» живёт своим `copy`
 * в `SeatTileType`, а не в теме. Размеры каждой ступени держит `MafiaThemeTest`; здесь ловится
 * **ступень, которую никто не зовёт**.
 */
class TypeScaleTest {

    /** Ступень темы и её имя. */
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

    private val sourceRoot: File get() = File(root(), SOURCE)

    private fun root(): File = AppSourceTree.repoRoot()

    private companion object {
        const val SOURCE = "app/src/main/kotlin/me/strlnkv/mafia/app"
    }
}
