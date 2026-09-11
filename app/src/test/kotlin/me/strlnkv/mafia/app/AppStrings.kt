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
 *
 * **Task 19, Stage 3: два источника, а не один, на всё время миграции.** Экран, переехавший
 * на `values-ru/strings.xml`, перестаёт быть виден Kotlin-литералам — и без второго источника
 * [all] и [russian] не краснеют, а тихо худеют вместе с ним, что для проверок, само существование
 * которых спорит с исчезающим предметом (`AddressTest`, `DashBudgetTest`, `FactionWordTest`),
 * есть тот самый запрещённый исход: «проверка, не нашедшая исходников, зеленеет на всём»
 * (`CLAUDE.md`). Поэтому здесь читаются оба: Kotlin-литералы `:app`, как и прежде, и строки
 * `values-ru/strings.xml` — тем же способом, каким уже читает этот файл `AppIdentityTest`, то
 * есть регулярным выражением по тегу `<string>`, без `Context`, которого у JVM-теста нет.
 * В день, когда последний литерал переедет, второй источник просто останется единственным
 * растущим — менять здесь будет нечего.
 */
internal object AppStrings {

    /**
     * Корень исходников ищется вверх от рабочего каталога: Gradle запускает тесты модуля
     * из `app/`, а путь отсчитывается от корня репозитория. Не нашли — остаётся заведомо
     * несуществующий путь, и падает проверка, которая ровно про это.
     */
    private val sourceRoot: File = AppSourceTree.root(SOURCE_PATH)

    /** Русский пакет ресурсов — второй источник (см. KDoc класса). Тот же приём поиска корня. */
    private val resourceFile: File = AppSourceTree.file(RESOURCE_PATH)

    /**
     * И Kotlin-литералы, и ресурсы должны быть на месте: канарейка одна на оба источника,
     * потому что проверки ниже читают оба разом и не умеют сказать, какого из двух не хватило.
     */
    val sourcesFound: Boolean get() = sourceRoot.isDirectory && resourceFile.isFile

    val fileCount: Int get() = files.size

    private val files: List<File> = AppSourceTree.files(SOURCE_PATH)

    /** Всё, что написано в кавычках, в порядке чтения файлов, плюс всё, что лежит в `values-ru/`. */
    val all: List<AppString> by lazy {
        files.flatMap { file -> literalsOf(file.readText()).map { AppString(file.name, it.first, it.second) } } +
            resourceStrings()
    }

    /** Только то, в чём есть русские буквы: остальное — ключи, теги и имена шрифтов. */
    val russian: List<AppString> by lazy { all.filter { CYRILLIC.containsMatchIn(it.text) } }

    /**
     * `<string name="…">значение</string>` из `values-ru/strings.xml`, один элемент на тег.
     *
     * The tag is parsed by the same [AppSourceTree.STRING_TAG] both keyed readers use
     * ([AppSourceTree.russianString], [AppSourceTree.englishString]) — one tag shape for the
     * whole module, not a second one that can drift from the first (Task 19, Stage 3, part C,
     * tester's finding 1: this file's own copy of the pattern required `name` as the first
     * attribute and silently dropped the five keys that write `tools:ignore` before it).
     * `@string/…` references need not be known to this scanner — a reference carries no
     * Cyrillic of its own and does not pass the [russian] filter. `<plurals>` items do carry
     * Cyrillic of their own (Task 19, Stage 4, part A) and are read here too, one [AppString]
     * per `<item>`, so a plural word converted out of a Kotlin literal stays as visible to
     * [AppStringsCoverageTest] and its siblings as the `<string>` it replaced.
     */
    private fun resourceStrings(): List<AppString> {
        if (!resourceFile.isFile) return emptyList()
        val text = AppSourceTree.withoutXmlComments(resourceFile.readText())
        val strings = AppSourceTree.STRING_TAG.findAll(text).map { match ->
            val line = text.substring(0, match.range.first).count { it == '\n' } + 1
            AppString(resourceFile.name, line, match.groupValues[2])
        }
        val plurals = AppSourceTree.PLURALS_TAG.findAll(text).flatMap { plural ->
            val body = plural.groups[2]!!
            AppSourceTree.ITEM_TAG.findAll(body.value).map { item ->
                val line = text.substring(0, body.range.first + item.range.first).count { it == '\n' } + 1
                AppString(resourceFile.name, line, item.groupValues[2])
            }
        }
        return (strings + plurals).toList()
    }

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
    private const val RESOURCE_PATH = "app/src/main/res/values-ru/strings.xml"
    private const val RAW = "\"\"\""
    private val CYRILLIC = Regex("[а-яёА-ЯЁ]")
}
