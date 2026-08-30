package me.strlnkv.mafia.app.common

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Ширма поднимается **одинаковым способом со всех игровых экранов**.
 *
 * Договор с ведущим неровным быть не может: одно и то же действие, вызываемое по-разному
 * на соседних экранах, в темноте стоит дороже, чем сэкономленное место. Так уже было —
 * на мастере ночи кнопка не поместилась в ритм §7 и её заменили жестом, а на раздаче
 * и голосовании кнопка осталась. Жесту нельзя научиться, не зная о нём.
 *
 * Проверяется исходный текст, как и в `ArchitectureTest`, и по той же причине: композицию
 * тут не запускают, а «кнопка есть» — свойство, которое видно в тексте и не видно в тестах
 * моделей. Жест этой проверке не мешает и не заменяет её: он второй способ, не первый.
 */
class ShieldReachTest {

    private val sourceRoot: File = run {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null && !File(dir, SOURCE_PATH).isDirectory) {
            dir = dir.parentFile
        }
        File(dir ?: File("."), SOURCE_PATH)
    }

    /**
     * Экран, который умеет поднимать ширму, узнаётся по объявленному параметру, а не по
     * имени файла и не по списку в голове: `onRaiseShield:` пишет тот, кто ширму принимает,
     * `onRaiseShield =` — тот, кто её раздаёт (`MafiaApp`). Файл, названный не `*Screen.kt`,
     * от проверки этим не спрячется.
     */
    private val shieldRaisers: List<File> = sourceRoot
        .walkTopDown()
        .filter { it.isFile && it.extension == "kt" }
        .filter { "onRaiseShield:" in it.readText() }
        .sortedBy { it.name }
        .toList()

    @Test
    fun `the test is actually looking at the game screens`() {
        assertTrue(sourceRoot.isDirectory, "не найден $SOURCE_PATH — тест смотрит в пустоту")
        assertEquals(
            listOf("DealScreen.kt", "NightScreen.kt", "VoteScreen.kt"),
            shieldRaisers.map { it.name },
            "игровых экранов, поднимающих ширму, ровно три; список изменился — проверь, " +
                "что новый экран тоже даёт ведущему кнопку",
        )
    }

    /**
     * Мастер ночи в этом списке — главный. Кнопки там не было: она не поместилась в ритм §7,
     * и вместо неё завели смахивание вниз по шапке. Теперь она делит строку с лентой фаз
     * и не стоит ритму ни одного dp.
     */
    @Test
    fun `every game screen raises the shield by the same button`() {
        val withoutButton = shieldRaisers
            .filterNot { file -> "ShieldButton(" in file.readText() }
            .map { it.name }

        assertEquals(
            emptyList(),
            withoutButton,
            "Экран поднимает ширму, но кнопки «Скрыть» на нём нет. Жест — второй способ, " +
                "а не замена: ему нельзя научиться, не зная о нём. Нарушители: $withoutButton",
        )
    }

    /**
     * И кнопка ровно одна на всё приложение. Своя копия на одном экране — это тот же
     * неровный договор, только заметить его труднее: слово, кегль и цвет разойдутся
     * по одной правке за раз.
     */
    @Test
    fun `the button itself is written once, and its word lives with it`() {
        val declaring = sourceRoot.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { "fun ShieldButton(" in it.readText() }
            .map { it.name }
            .toList()

        assertEquals(listOf("Shield.kt"), declaring, "кнопок ширмы должно быть ровно одна")

        val saying = sourceRoot.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { "\"Скрыть\"" in it.readText() }
            .map { it.name }
            .toList()

        assertEquals(listOf("Shield.kt"), saying, "слово ширмы живёт там же, где кнопка")
    }

    private companion object {
        const val SOURCE_PATH = "app/src/main/kotlin"
    }
}
