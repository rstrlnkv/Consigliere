package me.strlnkv.mafia.app

import java.io.File

/** Одна строка приложения: где написана и что в ней. */
internal data class AppString(val file: String, val line: Int, val text: String) {
    override fun toString(): String = "$file:$line «$text»"
}

/**
 * Все строковые литералы `:app`, снятые с исходного текста, — материал для проверок §9г.
 *
 * **Комментарии снимаются до разбора, и это не оптимизация.** Проверка, которая ловит слово
 * в объяснении рядом с кодом, учит следующего не объяснять, а молчать: дешевле стереть KDoc,
 * чем спорить с красным. Один такой промах этот проект уже оплатил. Поэтому сканер идёт
 * по тексту посимвольно и отдаёт ровно то, что попадает в бинарник: `//`, `/* */` и KDoc
 * не доживают до первой проверки.
 *
 * Известное упрощение: в шаблоне `${...}` с вложенным литералом внешняя строка распадётся
 * на два куска по границам вложенного. Для счёта знаков и поиска слов этого хватает, а вложенный
 * литерал в шаблоне в `:app` встречается один раз.
 */
internal object AppStrings {

    /**
     * Корень исходников ищется вверх от рабочего каталога: Gradle запускает тесты модуля
     * из `app/`, а путь отсчитывается от корня репозитория. Не нашли — остаётся заведомо
     * несуществующий путь, и падает проверка, которая ровно про это.
     */
    private val sourceRoot: File = run {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null && !File(dir, SOURCE_PATH).isDirectory) {
            dir = dir.parentFile
        }
        File(dir ?: File("."), SOURCE_PATH)
    }

    val sourcesFound: Boolean get() = sourceRoot.isDirectory

    val fileCount: Int get() = files.size

    private val files: List<File> = sourceRoot
        .walkTopDown()
        .filter { it.isFile && it.extension == "kt" }
        .sortedBy { it.path }
        .toList()

    /** Всё, что написано в кавычках, в порядке чтения файлов. */
    val all: List<AppString> by lazy {
        files.flatMap { file -> literalsOf(file.readText()).map { AppString(file.name, it.first, it.second) } }
    }

    /** Только то, в чём есть русские буквы: остальное — ключи, теги и имена шрифтов. */
    val russian: List<AppString> by lazy { all.filter { CYRILLIC.containsMatchIn(it.text) } }

    private fun literalsOf(text: String): List<Pair<Int, String>> {
        val found = mutableListOf<Pair<Int, String>>()
        var i = 0
        var line = 1

        fun startsHere(token: String) = text.startsWith(token, i)

        while (i < text.length) {
            val c = text[i]
            when {
                c == '\n' -> { line++; i++ }

                startsHere("//") -> while (i < text.length && text[i] != '\n') i++

                startsHere("/*") -> {
                    i += 2
                    var depth = 1
                    while (i < text.length && depth > 0) {
                        when {
                            text[i] == '\n' -> { line++; i++ }
                            startsHere("/*") -> { depth++; i += 2 }
                            startsHere("*/") -> { depth--; i += 2 }
                            else -> i++
                        }
                    }
                }

                startsHere(RAW) -> {
                    val start = i + RAW.length
                    val end = text.indexOf(RAW, start).takeIf { it >= 0 } ?: text.length
                    val body = text.substring(start, end)
                    found += line to body
                    line += body.count { it == '\n' }
                    i = end + RAW.length
                }

                c == '"' -> {
                    i++
                    val body = StringBuilder()
                    while (i < text.length && text[i] != '"' && text[i] != '\n') {
                        if (text[i] == '\\' && i + 1 < text.length) {
                            body.append(text[i]).append(text[i + 1])
                            i += 2
                        } else {
                            body.append(text[i])
                            i++
                        }
                    }
                    found += line to body.toString()
                    if (i < text.length && text[i] == '"') i++
                }

                c == '\'' -> {
                    i++
                    while (i < text.length && text[i] != '\'' && text[i] != '\n') {
                        i += if (text[i] == '\\') 2 else 1
                    }
                    if (i < text.length && text[i] == '\'') i++
                }

                else -> i++
            }
        }
        return found
    }

    private const val SOURCE_PATH = "app/src/main/kotlin"
    private const val RAW = "\"\"\""
    private val CYRILLIC = Regex("[а-яёА-ЯЁ]")
}
