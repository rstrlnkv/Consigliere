package me.strlnkv.mafia.app

import java.io.File

/**
 * Дерево исходников `:app` — одно на все проверки, которые читают текст программы, а не
 * зовут её.
 *
 * Таких проверок три десятка, и живут они не от хорошей жизни: разница между `Button`
 * и `MafiaButton`, между стрелкой и словом «Назад», между стилем из шкалы и стилем
 * из воздуха не видна ни на кадре, ни в поведении — она видна только в вызове. Поэтому
 * текст программы здесь такой же предмет проверки, как её поведение.
 *
 * **Корень ищется вверх от рабочего каталога, и всегда по одной примете.** Gradle
 * запускает тесты модуля из `app/`, а пути отсчитываются от корня репозитория; глубина
 * между ними не константа, и записать её числом значит проверять то, откуда запустили.
 * Примета одна на все запросы — каталог [PACKAGE]: искать каждый путь по нему самому
 * значит иметь столько разных ответов на «где корень», сколько путей спрошено.
 *
 * Не нашли — возвращается заведомо несуществующий путь, и падает канарейка, которая ровно
 * про это. Молча читать пустоту нельзя: проверка исходников, не нашедшая исходников,
 * зеленеет на всём.
 *
 * До этого объекта тот же цикл стоял **в тридцати файлах, сорока двумя копиями**, и уже
 * в четырёх диалектах: с `System.getProperty` и без, с телом цикла в скобках и в строку,
 * с концом «путь под корнем» и «сам корень». Каждая копия была верной, и в этом вся беда:
 * одинаковый код в сорока местах не ошибается — он расходится. Переезд `:app` в другой
 * каталог правился бы сорок раз, и первый же пропущенный файл дал бы зелёный тест,
 * не смотрящий никуда.
 */
internal object AppSourceTree {

    /** Пакет приложения — то, что читает большинство проверок, и примета корня. */
    const val PACKAGE = "app/src/main/kotlin/me/strlnkv/mafia/app"

    /** Весь исходный каталог модуля, включая то, что лежит вне пакета. */
    const val MODULE = "app/src/main/kotlin"

    /** Debug source set: the debug screen lives here, and motion in it is the same motion. */
    const val DEBUG_MODULE = "app/src/debug/kotlin"

    /** Both source sets together — for checks that speak of `:app`, not of one of them. */
    fun appFiles(): List<File> = files(MODULE) + files(DEBUG_MODULE)

    /** Корень репозитория: ближайший вверх каталог, под которым лежит [PACKAGE]. */
    fun repoRoot(): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null && !File(dir, PACKAGE).isDirectory) {
            dir = dir.parentFile
        }
        return dir ?: File(".")
    }

    /** Каталог исходников по пути от корня. Не найден — путь заведомо несуществующий, и это видно проверке. */
    fun root(path: String = PACKAGE): File = File(repoRoot(), path)

    /** Один файл исходников по пути от корня. */
    fun file(path: String): File = File(repoRoot(), path)

    /**
     * `<string name="key">value</string>`, wherever `name` sits among the tag's attributes —
     * `tools:ignore` may stand before it as well as after, and five keys in `values/strings.xml`
     * write it first (Task 19, Stage 3, part C, tester's finding 1). The one pattern every
     * reader of a `<string>` tag in this tree shares, so a tag shape agreed once here is not
     * a second decision made twice: `AppStrings.kt`'s own copy of this pattern required `name`
     * first and silently dropped those five, exactly the "a check that finds no sources goes
     * green on everything" CLAUDE.md warns against.
     */
    val STRING_TAG: Regex = Regex(
        """<string\b[^>]*\bname="([^"]+)"[^>]*>(.*?)</string>""",
        RegexOption.DOT_MATCHES_ALL,
    )

    /** Strips `<!-- … -->` before [STRING_TAG] is applied — a commented-out tag is not a string. */
    fun withoutXmlComments(text: String): String {
        val out = StringBuilder()
        var i = 0
        while (i < text.length) {
            if (text.startsWith("<!--", i)) {
                i = text.indexOf("-->", i + 4).takeIf { it >= 0 }?.plus(3) ?: text.length
            } else {
                out.append(text[i])
                i++
            }
        }
        return out.toString()
    }

    /**
     * One entry of `values-ru/strings.xml`, read by key.
     *
     * For a check that needs today's actual Russian word — a text width, a word count — and
     * not merely the resource id that names it: a plain-JVM test has no `Context` to ask
     * `stringResource` to resolve an id for, so it reads the file the same way production
     * resolves the id, minus the indirection. `AppIdentityTest` reads this same file the same
     * way, inline, because it came first (Task 19, Stage 1); this is the one place a check
     * added afterwards borrows the reader from instead of writing the loop again.
     */
    fun russianString(key: String): String = stringByKey("app/src/main/res/values-ru/strings.xml", key)

    /** [russianString]'s twin for `values/strings.xml` — the default locale a check reads to
     * confirm what an English phone shows, rather than assuming the same word for both. */
    fun englishString(key: String): String = stringByKey("app/src/main/res/values/strings.xml", key)

    private fun stringByKey(path: String, key: String): String {
        val text = withoutXmlComments(file(path).readText())
        val raw = STRING_TAG.findAll(text).firstOrNull { it.groupValues[1] == key }?.groupValues?.get(2)
            ?: error("$path has no $key")
        return unquoted(raw)
    }

    /**
     * Снимает кавычки Android-XML, как это делает aapt2.
     *
     * Значение, у которого краевой пробел значим, пишется в кавычках — `" и "` —
     * иначе aapt2 срежет пробелы молча, и предложение на телефоне склеится. Кавычки
     * при этом разметка, а не текст: в собранном ресурсе их нет. Тест, читающий XML
     * как файл, обязан снять их сам, иначе он сверяет строку с разметкой и краснеет
     * на верном значении.
     */
    private fun unquoted(value: String): String =
        if (value.length >= 2 && value.startsWith('"') && value.endsWith('"')) {
            value.substring(1, value.length - 1)
        } else {
            value
        }

    /**
     * Все файлы Kotlin под [path], **в порядке пути**: отчёт проверки обязан быть одинаков
     * от запуска к запуску, а обход каталога этого не обещает.
     */
    fun files(path: String = PACKAGE): List<File> = root(path)
        .walkTopDown()
        .filter { it.isFile && it.extension == "kt" }
        .sortedBy { it.path }
        .toList()
}
