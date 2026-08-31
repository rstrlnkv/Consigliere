package me.strlnkv.mafia.app.common

import androidx.compose.ui.unit.dp
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * **Нижний ряд — одна строка на всех экранах, где он есть** (решение владельца).
 *
 * До этого низ собирали три разных способа: одна кнопка во всю ширину (рассадка, состав
 * стола — и без возврата вовсе), три кнопки столбиком (редактор роли, 176 dp низа) и пара
 * «отмена над действием» (исход круга). Ряд, который жмут вслепую, обязан быть один
 * и той же геометрии: круг 56 под возврат, зазор 12, действие во всю оставшуюся ширину —
 * ровно то, что мастер ночи вывел первым.
 */
class BottomRowTest {

    /** Экраны, чей низ собран общим рядом. Список ведётся руками — и проверяется. */
    private val users = listOf(
        "setup/SeatingScreen.kt",
        "setup/TableSetupScreen.kt",
        "vote/VoteScreen.kt",
    )

    @Test
    fun `нижний ряд собран одним компонентом`() {
        for (rel in users) {
            assertTrue("BottomRow(" in codeOf(rel), "$rel: низ собран мимо общего ряда")
        }
    }

    /**
     * **У сборки партии возврат появился, и он внизу.** Рассадка — первый экран партии,
     * и выйти с неё было нечем: стрелку в шапке получили справочные экраны, а игровые
     * держат управление внизу. Найдено владельцем: «в новой партии нет кнопки назад».
     */
    @Test
    fun `у экранов сборки партии есть возврат`() {
        for (rel in listOf("setup/SeatingScreen.kt", "setup/TableSetupScreen.kt")) {
            val code = codeOf(rel)
            assertTrue("onBack: () -> Unit" in code, "$rel: экран не принимает возврата")
            assertTrue("BottomRow(\n            onBack = onBack" in code || "onBack = onBack" in code,
                "$rel: возврат принят и не подключён")
        }
    }

    /**
     * **Слепое нажатие после «Подвести круг» приходит на «Дальше», а не на отмену дня.**
     *
     * Это та самая ловушка, ради которой отмена сперва вообще ушла из нижнего ряда: обе
     * кнопки занимали одну полосу — 2486..2652 px на телефоне владельца, совпадение
     * до пикселя. Ведущий подводит круг, поднимает глаза объявить исход и жмёт вслепую
     * туда же.
     *
     * Ряд одной строкой ловушку закрывает **геометрией**, а не разносом по вертикали:
     * «Подвести круг» стоит во всю ширину, её центр — середина ряда; отмена занимает слева
     * ровно круг 56 и зазор 12. Пока середина ряда правее 68 dp, слепое нажатие приходит
     * на действие. Проверяется на самом узком экране проекта, где запас наименьший.
     */
    @Test
    fun `слепое нажатие в центр ряда не попадает на возврат`() {
        val narrow = 320.dp - 24.dp * 2      // самый узкий экран минус поля
        val backEnds = MafiaButtonSize.M.height + 12.dp

        assertTrue(
            narrow / 2 > backEnds,
            "на $narrow центр ряда (${narrow / 2}) попадает в возврат, который кончается на $backEnds",
        )
        // И запас не символический: половина ряда вдвое дальше конца возврата.
        assertTrue(narrow / 2 > backEnds * 1.5f, "запас между центром и возвратом стал тонким")
    }

    /** Возврат — того же роста, что действие рядом: полоса, а не лесенка из двух высот. */
    @Test
    fun `возврат и действие одной высоты`() {
        val row = codeOf("common/BottomRow.kt")
        assertTrue("size = MafiaButtonSize.M" in row, "возврат перестал быть ступенью M")
        assertTrue(
            "width(MafiaButtonSize.M.height)" in row,
            "возврат перестал быть кругом — ширина и высота разошлись",
        )
    }

    /**
     * **Знак вслух не читается, поэтому имя приходит параметром.** На исходе круга та же
     * стрелка означает не «назад», а «переиграть день» — другое действие с другой ценой,
     * и TalkBack обязан произнести именно его.
     */
    @Test
    fun `знак возврата называет себя, и на исходе круга — своим словом`() {
        assertTrue("contentDescription = backLabel" in codeOf("common/BottomRow.kt"))
        assertTrue(
            "backLabel = VoteRhythm.UNDO_DAY" in codeOf("vote/VoteScreen.kt"),
            "на исходе круга стрелка называется «Назад», хотя отменяет день",
        )
    }

    /** Редактор роли: одна строка вместо трёх кнопок столбиком. */
    @Test
    fun `низ редактора роли — одна строка`() {
        val code = codeOf("roles/RoleEditorScreen.kt")
        val bottom = code.substringAfterLast("Column(modifier = Modifier.padding(start = 24.dp")
        assertTrue("Row(" in bottom, "кнопки редактора снова стоят столбиком")
        assertTrue(
            "Завести копию" !in bottom,
            "копия вернулась в нижний ряд — она делает роль, а не выходит с экрана",
        )
    }

    private fun codeOf(rel: String): String {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        val path = "app/src/main/kotlin/me/strlnkv/mafia/app/$rel"
        while (dir != null && !File(dir, path).isFile) dir = dir.parentFile
        val file = File(dir ?: File("."), path)
        assertTrue(file.isFile, "не найден $path — проверка смотрит в пустоту")
        return file.readText()
            .replace(Regex("""/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL), " ")
            .lines().joinToString("\n") { it.substringBefore("//") }
    }
}
