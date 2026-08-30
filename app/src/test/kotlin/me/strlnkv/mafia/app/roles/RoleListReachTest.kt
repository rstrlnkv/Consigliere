package me.strlnkv.mafia.app.roles

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * **Действие библиотеки ролей стоит внизу экрана, а не под заголовком.**
 *
 * Владелец сказал это словами: «постарайся все кнопки и органы управления переносить
 * в нижнюю часть; например кнопка добавить игрока у нас внизу, а кнопка завести роль
 * у нас вверху». Довод не про вкус: телефон держат одной рукой, низ экрана достаётся
 * большим пальцем, верх приходится доставать перехватом.
 *
 * Правило — про **действия**, а не про всё, что нажимается. «Править» / «Готово» в шапке
 * остаётся наверху и проверяется здесь именно на это: он не действие, а переключатель вида,
 * и власть его кончается на всём списке — значит стоять ему у заголовка списка (то же
 * правило, что у переключателя формы на рассадке).
 *
 * Проверяется исходный текст: разница между кнопкой под заголовком и кнопкой под списком
 * живёт в порядке двух вызовов, и на скриншоте телефона, где библиотека влезла целиком,
 * её не видно вовсе.
 */
class RoleListReachTest {

    /**
     * Порядок в теле экрана: список, потом действие. Сравниваются позиции вызовов, а не
     * номера строк в файле, — комментарий между ними ничего не меняет.
     */
    @Test
    fun `«Завести роль» стоит ниже списка ролей`() {
        val body = screenBody()
        val list = body.indexOf("LazyColumn(")
        val create = body.indexOf("text = \"Завести роль\"")

        assertTrue(list >= 0, "в RoleListScreen пропал список ролей")
        assertTrue(create >= 0, "в RoleListScreen пропала кнопка «Завести роль»")
        assertTrue(
            create > list,
            "«Завести роль» — действие, и стоять ему под списком, у большого пальца, " +
                "а не под заголовком: до верха экрана одной рукой не дотянуться",
        )
    }

    /**
     * **Список обязан держать `weight(1f)`.** Без него кнопка под ним уезжает за нижний край
     * ровно на той библиотеке, что доросла до прокрутки, — то есть там, где своих ролей уже
     * много и заводят ещё. Тот же дефект, что выталкивал выход из отказа по масштабу
     * (`RefusalReachTest`), и увидеть его так же нечем: на коротком списке всё на месте.
     */
    @Test
    fun `список отдаёт кнопке её высоту, а не выталкивает за край`() {
        val body = screenBody()
        assertTrue(
            "LazyColumn(modifier = Modifier.weight(1f)" in body,
            "список без `weight(1f)` заберёт всю высоту и вытолкнет «Завести роль» " +
                "за нижний край:\n$body",
        )
    }

    /**
     * Переключатель вида вниз **не уезжает**, и это не исключение из правила владельца,
     * а его граница: правило про действия. «Править» ничего не делает с ролями — он меняет
     * вид всего списка, и стоит там, где власть его кончается, у заголовка.
     */
    @Test
    fun `переключатель вида остаётся в шапке, у заголовка списка`() {
        val body = screenBody()
        val title = body.indexOf("text = \"Роли\"")
        val mode = body.indexOf("ListModeButton(")
        val list = body.indexOf("LazyColumn(")

        assertTrue(title >= 0 && mode >= 0 && list >= 0, "шапка библиотеки разобрана не целиком")
        assertTrue(
            mode > title && mode < list,
            "«Править» — переключатель вида, а не действие: он стоит у заголовка, " +
                "власть которого кончается на всём списке",
        )
    }

    /** Тело `RoleListScreen` — от объявления до парной закрывающей скобки. */
    private fun screenBody(): String {
        val source = sourceFile().readText()
        val start = source.indexOf("fun RoleListScreen(")
        require(start >= 0) { "в RoleListScreen.kt нет функции RoleListScreen" }
        val open = source.indexOf('{', source.indexOf("modifier: Modifier = Modifier,", start))
        var depth = 0
        var i = open
        while (i < source.length) {
            when (source[i]) {
                '{' -> depth++
                '}' -> if (--depth == 0) return source.substring(open, i + 1)
            }
            i++
        }
        error("не найден конец функции RoleListScreen")
    }

    private fun sourceFile(): File =
        File(sourceRoot, "me/strlnkv/mafia/app/roles/RoleListScreen.kt").also {
            assertTrue(it.isFile, "не найден ${it.path} — проверка смотрит в пустоту")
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
