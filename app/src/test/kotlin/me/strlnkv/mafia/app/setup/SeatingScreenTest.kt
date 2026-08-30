package me.strlnkv.mafia.app.setup

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Экран рассадки против макетов 04–04d — **словами макета, а не пересказом**.
 *
 * Проверка читает `screens.html` и сверяет с исходником экрана. Так написано потому, что
 * пересказанное требование живёт ровно до первой правки макета: строка «рассажено» простояла
 * в коде рядом с макетом, который просит «занято», и заметить это было нечем — обе редакции
 * читаются осмысленно, и снимок экрана врёт про обе одинаково.
 */
class SeatingScreenTest {

    private val root: File = run {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null && !File(dir, SCREENS).isFile) dir = dir.parentFile
        dir ?: File(".")
    }

    private val mockups: String by lazy { File(root, SCREENS).readText() }

    private val source: String by lazy {
        File(root, "app/src/main/kotlin/me/strlnkv/mafia/app/setup/SeatingScreen.kt").readText()
    }

    /** Плита макета целиком: от её `<div class="plate" id="…">` до следующей плиты. */
    private fun plate(id: String): String {
        val from = mockups.indexOf("""<div class="plate" id="$id">""")
        assertTrue(from >= 0, "в $SCREENS не нашлась плита «$id» — проверка смотрит в пустоту")
        val to = mockups.indexOf("""<div class="plate""", from + 1).takeIf { it > from } ?: mockups.length
        return mockups.substring(from, to)
    }

    @Test
    fun `проверка правда видит макет и экран`() {
        assertTrue(mockups.length > 10_000, "макеты не прочитались")
        assertTrue("fun SeatingScreen(" in source, "не нашёлся SeatingScreen — проверять нечего")
    }

    /**
     * **Счётчик отвечает на «всех ли посадили», и слово у него макетное.** «Рассажено» —
     * причастие от действия, которое ведущий как раз и совершает, и потому читается как
     * отчёт о работе; «занято» отвечает про **места**, то есть про то, о чём спрашивают.
     */
    @Test
    fun `счётчик рассадки говорит словом макета`() {
        assertTrue(
            "занято <span class=\"mono\">5</span> из <span class=\"mono\">10</span>" in plate("rassadka"),
            "макет 04 перестал называть счётчик — сверьте слово руками",
        )
        assertTrue(
            """text = "занято ${'$'}{state.seatedCount} из ${'$'}{state.requiredCount}",""" in source,
            "экран называет счётчик не так, как макет 04",
        )
        assertTrue("рассажено " !in source, "«рассажено» вернулось в экран")
    }

    /**
     * **Кнопка называет, куда ведёт, а не то, что она следующая.** «Дальше» верно на любом
     * экране и потому не говорит ничего; за рассадкой стоит раздача ролей, и все четыре
     * плиты макета подписывают кнопку ею.
     */
    @Test
    fun `кнопка внизу рассадки названа макетом`() {
        for (id in listOf("rassadka", "table", "drag", "round")) {
            assertTrue(
                """<button class="b b-m b-full">Раздать роли</button>""" in plate(id),
                "макет «$id» перестал подписывать кнопку «Раздать роли»",
            )
        }
        assertTrue("""text = "Раздать роли",""" in source, "кнопка рассадки названа не по макету")
        assertTrue(""""Дальше"""" !in source, "«Дальше» вернулось на рассадку")
    }

    private companion object {
        const val SCREENS = "docs/design/screens.html"
    }
}
