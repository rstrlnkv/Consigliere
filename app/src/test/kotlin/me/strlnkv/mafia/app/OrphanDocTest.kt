package me.strlnkv.mafia.app

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * **Объяснение стоит над тем, что объясняет.**
 *
 * Два блока KDoc подряд — это молчаливая потеря: первый ни к чему не привязан, компилятор
 * и IDE его выбрасывают, и довод исчезает из вида, оставаясь в файле. В этом проекте объяснение
 * «почему» — часть кода, и потерять его дороже, чем потерять строку логики.
 *
 * Найдено разбором: шесть блоков, и среди них доводы **корня дерева композиции**, контроллера
 * голосования, формы роли и карточки показа. Четыре точки входа модуля стояли без документации
 * вовсе, а их объяснения висели над случайными приватными соседями.
 *
 * Проверка дешёвая и механическая — ровно тот случай, ради которого заводят реестр: заметить
 * это чтением нельзя, потому что в файле всё на месте.
 */
class OrphanDocTest {

    @Test
    fun `ни один блок KDoc не оторван от своего объявления`() {
        val orphans = mutableListOf<String>()

        for (file in sources) {
            val lines = file.readText().split("\n")
            lines.forEachIndexed { i, line ->
                val next = lines.getOrNull(i + 1)?.trim() ?: return@forEachIndexed
                if (line.trim() == "*/" && next.startsWith("/**")) {
                    orphans += "${file.name}:${i + 1}"
                }
            }
        }

        assertEquals(
            emptyList(),
            orphans,
            "блок KDoc стоит над другим блоком KDoc — значит он ни к чему не привязан: $orphans",
        )
    }

    @Test
    fun `проверка смотрит на настоящие исходники`() {
        assertTrue(sources.size >= 60, "файлов нашлось ${sources.size} — так не бывает")
    }

    private val sources: List<File> by lazy {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null && !File(dir, ROOT).isDirectory) dir = dir.parentFile
        val root = File(dir ?: File("."), ROOT)
        assertTrue(root.isDirectory, "не найдены исходники $ROOT")
        root.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
    }

    private companion object {
        const val ROOT = "app/src/main/kotlin/me/strlnkv/mafia/app"
    }
}
