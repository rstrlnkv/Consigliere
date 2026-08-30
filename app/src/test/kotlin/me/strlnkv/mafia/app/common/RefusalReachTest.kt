package me.strlnkv.mafia.app.common

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * **Выход из отказа обязан быть на экране.**
 *
 * Отказ по масштабу приходит на самом низком экране при самом крупном шрифте — то есть ровно
 * там, где сам он занимает больше всего места. На 320 × 480 при масштабе 1.5 причина
 * разворачивалась в три строки и выталкивала кнопку «Не масштабировать игровые экраны»
 * за нижний край: в дереве экрана её не было вовсе. Отказ, обещавший выход и не показавший
 * его, — это тупик, то есть та самая вещь, от которой он и заводился.
 *
 * Проверяется исходный текст: разница между видимой и вытолкнутой кнопкой живёт в одном
 * модификаторе, а на скриншоте обычного телефона её не отличить ни от чего.
 */
class RefusalReachTest {

    @Test
    fun `отказ прокручивается и держит высоту не меньше экрана`() {
        val body = bodyOf(source().readText(), "GameFontScaleRefusal")
            .lineSequence().map { it.substringBefore("//") }.joinToString("\n")

        assertTrue("verticalScroll(" in body, "содержимое отказа обязано прокручиваться:\n$body")
        assertTrue(
            "heightIn(min = screen)" in body,
            "без пола в высоту экрана центрирование внутри прокрутки ничего не значит:\n$body",
        )
        assertTrue(
            "Arrangement.Center" in body,
            "пока отказ влезает, он стоит по центру — так он и нарисован:\n$body",
        )
    }

    /** Тело функции по имени: от объявления до парной закрывающей скобки. */
    private fun bodyOf(source: String, function: String): String {
        val start = source.indexOf("fun $function(")
        require(start >= 0) { "в GameScale.kt нет функции $function" }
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

    private fun source(): File = File(sourceRoot, "me/strlnkv/mafia/app/common/GameScale.kt").also {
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
