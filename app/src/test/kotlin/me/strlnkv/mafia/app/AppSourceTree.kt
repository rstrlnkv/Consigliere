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

    /**
     * `:data`'s own sources — read by the checks that are about a decision `:app` and `:data`
     * share (`RefusalWrapperTest`: what a caught failure may say to the host). Declared as a
     * Gradle input at `app/build.gradle.kts` alongside `:engine`'s, so a change there is not
     * `UP-TO-DATE` here.
     */
    const val DATA_MODULE = "data/src/main/kotlin"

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

    /**
     * `<plurals name="key">…</plurals>`, the whole element — [russianPlural]'s outer half.
     * Task 19, Stage 4, part A: kept apart from the `<item>` reader below on purpose, the
     * same two-pass shape [STRING_TAG] does not need because a `<string>` carries no nested
     * tag of its own.
     */
    val PLURALS_TAG: Regex = Regex(
        """<plurals\b[^>]*\bname="([^"]+)"[^>]*>(.*?)</plurals>""",
        RegexOption.DOT_MATCHES_ALL,
    )

    /**
     * `<item quantity="…">value</item>`, wherever `quantity` sits among the tag's attributes —
     * [STRING_TAG]'s own tolerance for `name` floating among a tag's attributes, applied to
     * `quantity` here rather than assumed to sit first.
     */
    val ITEM_TAG: Regex = Regex(
        """<item\b[^>]*\bquantity="([^"]+)"[^>]*>(.*?)</item>""",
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
    fun russianString(key: String): String = stringByKey(RUSSIAN_STRINGS, key)

    /** The Russian pack, from the repository root — one declaration for [russianString],
     * [russianPlural] and `RussianPluralsMirrorTest`, rather than the path written again. */
    const val RUSSIAN_STRINGS = "app/src/main/res/values-ru/strings.xml"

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
     * One `<item quantity="…">` of a `<plurals name="key">` in `values-ru/strings.xml` —
     * [russianString]'s plural counterpart (Task 19, Stage 4, part A). `quantity` is one of
     * `one`/`few`/`many`/`other`, matching a `<plurals>` element's own attribute name exactly —
     * a call site asking for `"two"` or a misspelt `"feww"` is a canary of its own, since
     * [error] fails loudly rather than falling back to an empty string a diff would not show.
     */
    fun russianPlural(key: String, quantity: String): String =
        pluralByKey(RUSSIAN_STRINGS, key, quantity)

    /** [russianPlural]'s twin for `values/strings.xml`. */
    fun englishPlural(key: String, quantity: String): String =
        pluralByKey("app/src/main/res/values/strings.xml", key, quantity)

    private fun pluralByKey(path: String, key: String, quantity: String): String {
        val text = withoutXmlComments(file(path).readText())
        val plural = PLURALS_TAG.findAll(text).firstOrNull { it.groupValues[1] == key }
            ?: error("$path has no <plurals name=\"$key\">")
        val raw = ITEM_TAG.findAll(plural.groupValues[2]).firstOrNull { it.groupValues[1] == quantity }?.groupValues?.get(2)
            ?: error("$path's <plurals name=\"$key\"> has no quantity=\"$quantity\"")
        return unquoted(raw)
    }

    /**
     * The CLDR Russian plural category for [n] — `one`/`few`/`many`, matching a `<plurals>`
     * item's own `quantity` attribute — for a caller that must pick an item from [russianPlural]
     * before it can read one. It is the one place this rule is written, so that a test checking
     * a count against a fixed word — the hand-written table in `club/ClubRecordTest.kt:98-103`,
     * or `settings/AboutFactsTest.kt`'s `roleOne`/`roleFew`/`roleMany` — reads the same category
     * the production code resolves through `Resources.getQuantityString`.
     */
    fun russianQuantity(n: Int): String = when {
        n % 100 in 11..14 -> "many"
        n % 10 == 1 -> "one"
        n % 10 in 2..4 -> "few"
        else -> "many"
    }

    /**
     * [russianQuantity]'s English twin — CLDR's rule for the default locale, `one` for exactly
     * one and `other` for everything else. Here and not written again at a call site, for the
     * same reason its Russian neighbour is: a check that resolves a `<plurals>` item by hand
     * resolves it by a rule nobody else reads.
     */
    fun englishQuantity(n: Int): String = if (n == 1) "one" else "other"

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
