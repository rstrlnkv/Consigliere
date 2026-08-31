package me.strlnkv.mafia.app.common

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree

/**
 * **Подпись секции — одна на приложение, и причина — не экономия строк.**
 *
 * Клуб, статистика, архив, карточка партии и список ролей читаются подряд, одним движением
 * большого пальца. Ритм между подписью и тем, что она называет, — это обещание «ты всё ещё
 * в том же приложении», и разъехавшийся отступ виден не как «другой экран», а как
 * «сломанный экран».
 *
 * Копий было пять: три собственные функции `SectionTitle` и два `Text` со стилем подписи
 * прямо в разметке. Разошлись они уже тогда — одна брала верхний воздух параметром, другая
 * зашивала шестнадцать внутрь, третья не давала низа вовсе, — и увидеть это можно было
 * только сравнив пять файлов построчно. Ни один скриншот не показал бы: два таких экрана
 * не бывают на виду одновременно.
 *
 * Проверяется исходный текст, потому что копия подписи — это не «другой результат», а
 * «тот же результат, посчитанный отдельно»: пока значения совпадают, отличить нельзя ничем.
 *
 * **Проверяется заведение копии, а не стиль подписи в разметке.** Первая написанная здесь
 * проверка запрещала `MafiaType.label` везде, кроме общей подписи, — и назвала одиннадцать
 * файлов, ни один из которых копией не был: тем же кеглем набраны имя фазы в ленте, номер
 * дня в шапке, подпись под полем формы. Чтобы её удержать, пришлось бы выписать одиннадцать
 * исключений, а список из одиннадцати исключений — это не правило, это список. Разница
 * между подписью секции и меткой в строке — в том, что подпись стоит **над списком**,
 * и исходный текст этого не знает.
 */
class CaptionRegistryTest {

    private val sources = AppSourceTree.files()

    @Test
    fun `the test is actually looking at the captions`() {
        assertTrue(sources.size >= 20, "файлов нашлось всего ${sources.size} — проверка смотрит в пустоту")
        assertTrue(
            "fun SectionTitle" in AppSourceTree.file("$CAPTIONS").readText(),
            "не нашлась общая подпись секции — проверка сравнивает с пустотой",
        )
    }

    @Test
    fun `подпись секции не заводится второй раз`() {
        val own = sources
            .filter { Regex("fun SectionTitle\\b").containsMatchIn(code(it)) }
            .map { it.toRelativeString(AppSourceTree.root()) }
        assertEquals(
            listOf("common/Captions.kt"),
            own,
            "подпись секции завели ещё раз: $own. Пять таких копий уже разошлись отступами, " +
                "и ни одна не была неверной сама по себе",
        )
    }

    @Test
    fun `причина закрытого пути не заводится второй раз`() {
        val own = sources
            .filter { Regex("fun ReasonLine\\b").containsMatchIn(code(it)) }
            .map { it.toRelativeString(AppSourceTree.root()) }
        assertEquals(listOf("common/Captions.kt"), own, "причину закрытого пути завели ещё раз: $own")
    }

    /** Комментарии выброшены: подпись, названная в KDoc, — не подпись. */
    private fun code(file: File): String = file.readText()
        .replace(Regex("""/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL), " ")
        .lines()
        .joinToString("\n") { it.substringBefore("//") }

    private companion object {
        const val CAPTIONS = "app/src/main/kotlin/me/strlnkv/mafia/app/common/Captions.kt"
    }
}
