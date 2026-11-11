package me.strlnkv.mafia.app

import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test

/**
 * `minSdk` у приложения — 26, и это **не то же самое**, что версия JDK, которой собирают тесты.
 *
 * `java.time` появилась на Android в API 26 на уровне Java 8. Всё, что добавила Java 9 и позже,
 * приезжает на устройство только с новыми версиями системы — а на JVM оно есть всегда. Значит
 * такую ошибку **не поймает ни один обычный тест**: он зелёный на JDK 21 и падает у ведущего
 * на телефоне, причём падает на старте, до первого экрана.
 *
 * Так и случилось: `LocalDate.EPOCH` (Java 9, на Android — API 36) стояла в двух моделях
 * экранов. Приложение не запускалось ни на одном устройстве ниже API 36, то есть почти
 * ни на одном настоящем. Нашлось приёмкой на эмуляторе API 33, а не тестами.
 *
 * Отсюда список ниже — закрытый, как и список пар знаков: пополнять его можно, но осознанно,
 * и рядом с каждым именем должно быть видно, с какого API оно доступно.
 */
class ApiLevelTest {

    /**
     * Обращения к `java.time`, разрешённые при `minSdk 26`.
     *
     * `Instant.ofEpochMilli` — API 26, есть с самого появления `java.time` на Android.
     * `LocalDate.ofEpochDay` — тоже API 26; она и заменила собой `LocalDate.EPOCH`.
     *
     * Если сюда добавляется имя — проверь его по документации Android, а не по JDK:
     * совпадение имён ничего не значит, у платформы своя история добавлений.
     */
    private val allowed = setOf(
        "Instant.ofEpochMilli",
        "LocalDate.ofEpochDay",
        "LocalDate.now",
        "LocalDateTime.ofInstant",
    )

    private val timeTypes = listOf(
        "Instant", "LocalDate", "LocalDateTime", "LocalTime",
        "Duration", "Period", "ZonedDateTime", "OffsetDateTime",
    )

    /**
     * Canary: with the working directory pointed away from the repository, [AppSourceTree]
     * finds no sources and the test below goes green over an empty read. The scan must
     * contain the files that use the java.time names the check is about; a file count would go
     * red on a lawful deletion and stay green over a wrong tree that happens to be large.
     */
    @Test
    fun `this class actually reads sources`() {
        val names = sources.map { it.name }.toSet()
        val missing = setOf("ArchiveViewModel.kt", "ArchiveText.kt", "Evening.kt", "StatsText.kt", "StatsViewModel.kt") - names
        assertTrue(
            missing.isEmpty(),
            "the scan does not contain $missing — the root was not found, and everything below is green over nothing",
        )
    }

    @Test
    fun `java time is used only where API 26 already has it`() {
        val pattern = Regex("""\b(${timeTypes.joinToString("|")})\.([A-Za-z][A-Za-z0-9_]*)""")

        val used = sources
            .flatMap { file ->
                pattern.findAll(codeOf(file)).map { "${it.groupValues[1]}.${it.groupValues[2]}" }
            }
            .toSortedSet()

        val unknown = used - allowed
        assertEquals(
            emptySet(),
            unknown,
            "Обращения к java.time вне закрытого списка: $unknown. " +
                "Проверь каждое по документации Android — на JVM оно есть всегда, " +
                "на устройстве с minSdk 26 может не быть, и приложение упадёт на старте.",
        )
    }

    /**
     * Код без комментариев. Проверка по тексту читает и прозу, поэтому объяснение вроде
     * «`LocalDate.EPOCH` — Java 9, на Android API 36» само роняло бы этот тест — и первым
     * же ложным срабатыванием научило бы следующего не объяснять, а молчать.
     */
    private fun codeOf(file: File): String = file.readText()
        .let { AppSourceTree.stripComments(it) }

    private val sourceRoot: File = AppSourceTree.root(SOURCE_PATH)

    private val sources: List<File> = AppSourceTree.files(SOURCE_PATH)

    private companion object {
        const val SOURCE_PATH = "app/src/main/kotlin/me/strlnkv/mafia/app"
    }
}
