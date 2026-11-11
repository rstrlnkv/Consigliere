package me.strlnkv.mafia.app

import java.io.File
import java.io.StringReader
import java.util.Locale
import kotlin.math.abs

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

    /**
     * Every file under the three modules' `src/`, any extension — what `CommentScannerTreeTest`
     * and `GreppableSourceTest` read their comments and text from.
     */
    fun projectFiles(): List<File> =
        listOf("engine/src", "data/src", "app/src").map { file(it) }.filter { it.isDirectory }
            .flatMap { it.walkTopDown().filter { f -> f.isFile } }
            .sortedBy { it.path }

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
     * The states [stripComments] threads while it walks a Kotlin file one character at a time.
     * [BLOCK_COMMENT] carries no depth of its own — the scanner keeps that separately, because
     * Kotlin nests a block comment's open and close markers and one flag cannot say how many are
     * still open. (Written as "open marker"/"close marker" throughout this doc rather than the
     * two-character sequences themselves, because either sequence appearing literally in a KDoc
     * comment opens or closes a *real* comment for the compiler reading this file.)
     */
    private enum class ScanState { CODE, LINE_COMMENT, BLOCK_COMMENT, STRING, RAW_STRING, CHAR }

    /**
     * One open `${…}` template: [returnState] is the string state to resume when its matching
     * close brace is found, and [depth] counts every `{`/`}` seen inside it, template's own
     * opening brace already counted — so a lambda or an object literal written inside a template
     * closes on its own brace and not on the template's.
     */
    private class TemplateFrame(val returnState: ScanState, var depth: Int)

    /**
     * [text] with every Kotlin comment blanked to spaces, one line at a time in effect but one
     * character at a time in fact — a block comment can open on one line and close three lines
     * later, which a check applied line by line cannot see, and a string can hold a `//` that is
     * not a comment at all.
     *
     * **Templates.** A `${` met while reading a [ScanState.STRING] or [ScanState.RAW_STRING] is
     * not string content — it reopens [ScanState.CODE] for what it introduces, pushing a
     * [TemplateFrame] that remembers which string kind to return to. From there the scan is
     * ordinary [ScanState.CODE] again: a nested string opens and closes as any string does, a
     * character literal the same, and a block comment's open marker, or a `//`, inside the
     * template are real comments once more — which is also the answer to whether a `'` inside
     * `${…}` is handled: it is, because by the
     * time the scan meets it the state is already [ScanState.CODE] or, if the `'` sits inside a
     * string the template itself opened (`${f("it's")}`), [ScanState.STRING], where an apostrophe
     * is not special at all. Nothing beyond re-entering [ScanState.CODE] is template-specific.
     * The frame's [TemplateFrame.depth] is what tells the matching `}` from an inner one: entering
     * the template counts its own opening brace as 1, every further `{` inside it — a lambda's, an
     * object literal's — counts up, and every `}` counts down; the template ends only when the
     * count reaches zero, which is also why a lambda closing inside the template does not end it.
     * A `$identifier` template with no braces needs none of this: nothing between a `$` and the
     * name that follows it can be a comment marker or a quote, so it is left as ordinary string
     * content, exactly as before. Nesting one template inside another (`"${ "${y}" }"`) works
     * unaided: the inner `${` pushes a second frame while the first is still on the stack, and
     * each `}` closes the frame nearest it.
     *
     * **What replaced what.** This used to be [Regex] run per line — `^\s*(//|/` followed by `*|*)`
     * — dropping a whole line that *starts* with a comment marker. It read a KDoc continuation
     * correctly and a whole-line `//` correctly, and it was wrong about everything else a comment
     * can be: a trailing `//` after real code dropped the code with it, `*arrayOf<Any>(appVersion),`
     * — a spread on its own line, not a comment — was dropped as if it were one, and worst, a
     * one-line block comment followed by code on the same line dropped the call it was meant to
     * guard whole, so a search for that call found none and a mutation that broke it passed
     * `PackagingCacheTest` at EXIT=0. Comment syntax is not a line property in Kotlin; this scanner
     * tracks it the way the compiler does, character by character, carrying across a newline
     * exactly the four things that can be open at one: a line comment, a block comment, a string,
     * a character literal.
     *
     * Before templates were parsed back into code, a block comment's open marker or a `//`
     * sitting inside one read as a real comment marker while [ScanState.STRING] still thought it
     * owned the input: the whole rest of the string's line, or with a nested string opening a
     * block comment inside a template, the whole rest of the file, blanked to spaces and silently
     * unsearched. Left uncaught this reached `MainActivity.kt` itself: a
     * `.coerceAtLeast(120f)` written after such a template stopped being visible to
     * `RefreshRateTest`'s hard-coded-hertz search, which passed at EXIT=0 over the literal it
     * exists to catch.
     *
     * **Nesting.** Kotlin block comments nest — an open marker, a nested open marker, a close
     * marker, then the outer close marker is one comment, not one comment followed by dead code —
     * so [BLOCK_COMMENT] is left by counting open/close pairs with a depth and not by the first
     * close marker seen; a KDoc example that itself demonstrates an open marker is exactly the
     * shape a first-close reading would cut short.
     *
     * **What is blanked and what is kept.** Every character of a `//` span or a block comment
     * span, the delimiters included, becomes a single space — a blank rather than a drop, so a
     * caller counting braces across the whole file (`PackagingCacheTest.bodyOf`) never has to
     * reinvent this scan to avoid counting one that only stood in a comment, and every 1-based line
     * number in the result is [text]'s own. A string or character literal — `"`, `'`, escapes and
     * all — is kept exactly as written: `"//not-a-comment"` stays code, and a `//` that happens to
     * sit inside a longer string does not open a comment, because [LINE_COMMENT] and
     * [BLOCK_COMMENT] can only be entered from [ScanState.CODE].
     *
     * A `"""..."""` string is read as one unbroken span with no escape inside it, matching Kotlin
     * itself, save for the `${…}` it may hold, which is parsed back into code exactly as a plain
     * string's is.
     *
     * **Known remaining gap, named rather than fixed here.** Two other shapes still leave a scan
     * outside [ScanState.CODE] at end of file, and neither is a template: a backtick-quoted
     * identifier holding an apostrophe (`` `a block comment's body…` ``, [CommentFilterTest]'s own
     * name at the time of writing) is read by [ScanState.CODE] as opening [ScanState.CHAR], since
     * this scanner has no notion of a backtick-quoted identifier at all; and a raw string whose
     * content ends in more than three consecutive quote characters closes on the first three of
     * that run rather than the last three, which is where real Kotlin closes it, splitting one
     * raw string into a shorter one plus stray code. Both are documented, not repaired, in
     * [CommentScannerTreeTest] — neither is a `${…}` shape, so neither is this fix's task.
     *
     * `internal` rather than `private` for one reason only: [CommentFilterTest] exercises it
     * directly, over an inline fixture, without a file on disk — a mutation to this scanner is
     * proved wrong there before it is ever proved wrong by a citation guard reading the wrong
     * line.
     *
     * **`blankLiterals`.** Off by default, so every existing caller — a text search for a literal
     * call, a citation guard — keeps reading string content exactly as written. On, the content of
     * every string, raw string and character literal is blanked the same way a comment is, quotes
     * and a `${…}` template's own code kept: a caller balancing braces over the result then treats
     * a stray `{` or `}` typed inside a plain string, or a `//` inside a URL, as harmless as it
     * really is, since neither can any longer look like the character it is not. A literal newline
     * inside a raw string is kept rather than blanked, so line numbers downstream still agree with
     * the file on disk. `settings.AboutFactsTest`'s own brace-balance search over
     * `app/build.gradle.kts` runs this mode over its own already comment-stripped text before
     * counting braces in it, rather than reinventing a second, string-blind scanner beside this
     * one.
     */
    internal fun stripComments(text: String, blankLiterals: Boolean = false): String {
        val out = StringBuilder(text.length)
        var i = 0
        var state = ScanState.CODE
        var blockDepth = 0
        val templates = ArrayDeque<TemplateFrame>()
        fun literal(c: Char) = if (blankLiterals && c != '\n') ' ' else c
        while (i < text.length) {
            val c = text[i]
            when (state) {
                ScanState.CODE -> when {
                    templates.isNotEmpty() && c == '{' -> { templates.last().depth++; out.append(c); i++ }
                    templates.isNotEmpty() && c == '}' -> {
                        val frame = templates.last()
                        frame.depth--
                        out.append(c); i++
                        if (frame.depth == 0) { templates.removeLast(); state = frame.returnState }
                    }
                    text.startsWith("//", i) -> { out.append("  "); i += 2; state = ScanState.LINE_COMMENT }
                    text.startsWith("/*", i) -> {
                        out.append("  "); i += 2; blockDepth = 1; state = ScanState.BLOCK_COMMENT
                    }
                    text.startsWith("\"\"\"", i) -> { out.append("\"\"\""); i += 3; state = ScanState.RAW_STRING }
                    c == '"' -> { out.append(c); i++; state = ScanState.STRING }
                    c == '\'' -> { out.append(c); i++; state = ScanState.CHAR }
                    else -> { out.append(c); i++ }
                }
                ScanState.LINE_COMMENT -> if (c == '\n') {
                    out.append(c); i++; state = ScanState.CODE
                } else {
                    out.append(' '); i++
                }
                ScanState.BLOCK_COMMENT -> when {
                    text.startsWith("/*", i) -> { out.append("  "); i += 2; blockDepth++ }
                    text.startsWith("*/", i) -> {
                        out.append("  "); i += 2; blockDepth--
                        if (blockDepth == 0) state = ScanState.CODE
                    }
                    c == '\n' -> { out.append(c); i++ }
                    else -> { out.append(' '); i++ }
                }
                ScanState.STRING -> when {
                    c == '\\' && i + 1 < text.length -> {
                        out.append(literal(c)); out.append(literal(text[i + 1])); i += 2
                    }
                    text.startsWith("\${", i) -> {
                        templates.addLast(TemplateFrame(ScanState.STRING, 1))
                        out.append("\${"); i += 2; state = ScanState.CODE
                    }
                    c == '"' -> { out.append(c); i++; state = ScanState.CODE }
                    else -> { out.append(literal(c)); i++ }
                }
                ScanState.RAW_STRING -> when {
                    text.startsWith("\"\"\"", i) -> { out.append("\"\"\""); i += 3; state = ScanState.CODE }
                    text.startsWith("\${", i) -> {
                        templates.addLast(TemplateFrame(ScanState.RAW_STRING, 1))
                        out.append("\${"); i += 2; state = ScanState.CODE
                    }
                    else -> { out.append(literal(c)); i++ }
                }
                ScanState.CHAR -> when {
                    c == '\\' && i + 1 < text.length -> {
                        out.append(literal(c)); out.append(literal(text[i + 1])); i += 2
                    }
                    c == '\'' -> { out.append(c); i++; state = ScanState.CODE }
                    else -> { out.append(literal(c)); i++ }
                }
            }
        }
        return out.toString()
    }

    /**
     * [path]'s own text with every comment blanked by [stripComments] — for a caller that scans a
     * whole file with one regex rather than reading it line by line. [RefreshRateTest] reads this
     * rather than carrying its own comment filter, which used to be a fourth dialect of the same
     * step, agreeing with [codeLines]'s old filter on a whole-line `//` and disagreeing on
     * everything else, including the one shape both got wrong: `*arrayOf<Any>(appVersion),`.
     */
    fun codeText(path: String): String = stripComments(file(path).readText())

    /**
     * The lines of a Kotlin source file at [path], each paired with its 1-based line number, every
     * comment blanked by [stripComments] before a caller sees it — so a search or a brace-balance
     * run over the result reads the code the compiler reads and not a comment that merely quotes
     * it, while the line a match is found on is still the line the file itself carries it on.
     *
     * Split with [StringReader.readLines] rather than [String.lines] on purpose: it is the same
     * reader `File.readLines()` uses internally, so the split agrees exactly with the numbering a
     * plain read of the file would give, trailing blank line and all.
     */
    fun codeLines(path: String): List<Pair<Int, String>> =
        StringReader(codeText(path)).readLines().mapIndexed { i, text -> (i + 1) to text }

    /**
     * Index of the bracket that closes the `{` or `(` at [open] in [code], or -1 — [code] being
     * text already read through [stripComments] with `blankLiterals = true`, so a bracket typed
     * in a comment, a string or a character literal is a blank and not a bracket. The one
     * bracket-pairing step of the source checks: three of them used to carry a balancer that
     * also skipped comments and literals itself, each a third of the work [stripComments]
     * already does, and a fourth paired brackets over a masker of its own.
     */
    fun closing(code: String, open: Int): Int {
        val o = code[open]
        val c = if (o == '{') '}' else ')'
        var depth = 0
        for (k in open until code.length) {
            if (code[k] == o) {
                depth++
            } else if (code[k] == c) {
                depth--
                if (depth == 0) return k
            }
        }
        return -1
    }

    /**
     * The index just past the bracket closing the one at [from] in raw source [text], or null:
     * [closing] over [text] with its comments and literals blanked first.
     */
    fun balanced(text: String, from: Int): Int? =
        closing(stripComments(text, blankLiterals = true), from).takeIf { it >= 0 }?.plus(1)

    /**
     * `<string name="key">value</string>`, wherever `name` sits among the tag's attributes —
     * `tools:ignore` may stand before it as well as after, and five keys of the `values/` pack
     * write it first (Task 19, Stage 3, part C, tester's finding 1). The one pattern every
     * reader of a `<string>` tag in this tree shares, so a tag shape agreed once here is not
     * a second decision made twice: `AppStrings.kt`'s own copy of this pattern required `name`
     * first and silently dropped those five, exactly what is warned against in
     * [[how-the-checking-is-arranged#Checks that read the source]]: a check that finds no sources goes green on everything.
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
     * One entry of the `values-ru/` pack, read by key.
     *
     * For a check that needs today's actual Russian word — a text width, a word count — and
     * not merely the resource id that names it: a plain-JVM test has no `Context` to ask
     * `stringResource` to resolve an id for, so it reads the files the same way production
     * resolves the id, minus the indirection. `AppIdentityTest` reads the same pack the same
     * way, inline, because it came first (Task 19, Stage 1); this is the one place a check
     * added afterwards borrows the reader from instead of writing the loop again.
     */
    fun russianString(key: String): String = stringOf(MAIN_RUSSIAN_PACK, key)

    /** [russianString]'s twin for the `values/` pack — the default locale a check reads to
     * confirm what an English phone shows, rather than assuming the same word for both. */
    fun englishString(key: String): String = stringOf(MAIN_ENGLISH_PACK, key)

    /**
     * One `<string>` of a [pack], read by key across every pack file that locale directory
     * holds — the resource merger folds them into one table, so which file the key sits in is
     * not something a caller should have to know, and a caller that did would have to be
     * edited every time a key moved between packs.
     */
    fun stringOf(pack: ResourcePack, key: String): String {
        for (path in pack.files) {
            val text = withoutXmlComments(file(path).readText())
            val raw = STRING_TAG.findAll(text).firstOrNull { it.groupValues[1] == key }?.groupValues?.get(2)
            if (raw != null) return aapt2Value(raw)
        }
        error("${pack.dir} has no $key in any of its ${pack.files.size} pack files")
    }

    /**
     * Every pack file of a [pack], comment-stripped and joined — for a reader that scans a
     * locale's whole vocabulary with a regex instead of asking for one key by name.
     *
     * Joining is what the resource merger does anyway, and it is what keeps such a reader from
     * having to know the split at all: before the pack files existed these readers read one
     * file, and after them a reader that picked one file would silently see a twelfth of the
     * words and stay green on the rest.
     */
    fun packText(pack: ResourcePack): String =
        pack.files.joinToString("\n") { withoutXmlComments(file(it).readText()) }

    /**
     * One `<item quantity="…">` of a `<plurals name="key">` in the `values-ru/` pack —
     * [russianString]'s plural counterpart (Task 19, Stage 4, part A). `quantity` is one of
     * `one`/`few`/`many`/`other`, matching a `<plurals>` element's own attribute name exactly —
     * a call site asking for `"two"` or a misspelt `"feww"` is a canary of its own, since
     * [error] fails loudly rather than falling back to an empty string a diff would not show.
     */
    fun russianPlural(key: String, quantity: String): String =
        pluralOf(MAIN_RUSSIAN_PACK, key, quantity)

    /** [russianPlural]'s twin for the `values/` pack. */
    fun englishPlural(key: String, quantity: String): String =
        pluralOf(MAIN_ENGLISH_PACK, key, quantity)

    /** [stringOf]'s counterpart for one `<item quantity="…">` of a `<plurals>` in a [pack]. */
    fun pluralOf(pack: ResourcePack, key: String, quantity: String): String {
        for (path in pack.files) {
            val text = withoutXmlComments(file(path).readText())
            val plural = PLURALS_TAG.findAll(text).firstOrNull { it.groupValues[1] == key } ?: continue
            val raw = ITEM_TAG.findAll(plural.groupValues[2]).firstOrNull { it.groupValues[1] == quantity }
                ?.groupValues?.get(2)
                ?: error("$path's <plurals name=\"$key\"> has no quantity=\"$quantity\"")
            return aapt2Value(raw)
        }
        error("${pack.dir} has no <plurals name=\"$key\"> in any of its ${pack.files.size} pack files")
    }

    /**
     * One resource pack: a locale in a source set. [locale] is the pack's own directory
     * qualifier, so a guard can say what language a file is supposed to hold without asking
     * the file. [dir] is that directory, and [files] the pack files it holds, in the order
     * [PACK_FILES] declares them.
     *
     * A pack is the directory and not one file in it: Android's resource merger folds every
     * `strings*.xml` of a `values…` directory into one table, so the pack is what a phone
     * resolves a key against, and a guard asking "does this locale hold that key" must ask all
     * of them or it is asking about storage rather than about the language.
     */
    data class ResourcePack(
        val locale: String,
        val sourceSet: String,
        val dir: String,
        val files: List<String>,
    )

    /** Where each source set keeps its resources — the roots [RESOURCE_PACKS] is read out of. */
    val RESOURCE_ROOTS: Map<String, String> = mapOf(
        "main" to "app/src/main/res",
        "debug" to "app/src/debug/res",
    )

    /**
     * The language `values/` holds. It is the one pack whose directory name carries no
     * qualifier, and the tree declares its language nowhere else: there is no `resConfigs`
     * and no `tools:locale` in the build, and reading it out of the pack's own
     * [RESOURCE_LANGUAGE] key would leave the guard that checks that key comparing the key
     * with itself.
     */
    const val DEFAULT_LOCALE = "en"

    /**
     * Every resource pack this tree ships, **read off the two source sets' `res/` directories**
     * rather than written down.
     *
     * It was four literals until Task 19, Stage 5, part B-1 (tester's finding 5), and a hand-led
     * list of what exists is a registry that has stopped being a rule: a fifth pack — a
     * `values-fr/` somebody adds, a `values-ru/` in another build type — stood outside every
     * guard that walks this list, including the one about a pack naming its own language,
     * and nothing went red about a pack nobody had entered here.
     *
     * **The locales are read off the whole tree and then required of every source set.** Until
     * Task 20's repair (tester's finding 2) a `values…` directory was a pack only while it held
     * [STRINGS_FILE], which made this scan blind to the loss of exactly that file: with
     * `values-ru/strings.xml` deleted the directory simply left the scan, every guard walking
     * this list stayed green, and the loss showed up as 703 other tests failing to find a key.
     * A directory is a locale now by holding any [PACK_FILE] at all, and a locale one source set
     * ships is a pack of every source set whether its own directory holds anything or not —
     * which is what keeps the debug pack, whose whole content is that one file, named when that
     * file goes.
     *
     * A tree where no root holds a `values…` directory with a pack file in it fails loudly
     * instead of reading as "no packs": a guard walking an empty list is green on everything.
     * Which files a pack holds is [PACK_FILES]'s statement and `ResourcePackTest`'s check, which
     * is where a file missing, extra or misplaced is named; a directory that is not on disk at
     * all is named by that file's canary.
     */
    val RESOURCE_PACKS: List<ResourcePack> by lazy {
        val onDisk = RESOURCE_ROOTS.mapValues { (_, resRoot) ->
            valuesDirectories(resRoot).associateBy { localeOfValuesDir(it.name) }
        }
        // Locale to the directory name it is spelled with, so that a source set missing the
        // directory altogether still gets a pack pointing where that directory would be.
        val shipped = onDisk.values.flatMap { it.entries }.associate { it.key to it.value.name }
        if (shipped.isEmpty()) {
            error(
                "no values*/ directory with a pack file in it under " +
                    RESOURCE_ROOTS.values.joinToString(" or ") +
                    " — the pack scan is looking at nothing",
            )
        }
        RESOURCE_ROOTS.flatMap { (sourceSet, resRoot) ->
            val declared = PACK_FILES[sourceSet]
                ?: error("no pack files declared for the \"$sourceSet\" source set")
            shipped.map { (locale, spelling) ->
                val name = onDisk.getValue(sourceSet)[locale]?.name ?: spelling
                ResourcePack(locale, sourceSet, "$resRoot/$name", declared.map { "$resRoot/$name/$it" })
            }.sortedBy { it.dir }
        }
    }

    /**
     * What counts as a string pack file at all — the shared [STRINGS_FILE] and a screen's
     * `strings_<area>.xml`. It stands here rather than in the guard that reads it because the
     * scan above and `ResourcePackTest` must recognise the same files, or the guard is checking
     * a set the scan never offered it.
     */
    val PACK_FILE = Regex("""strings(_[a-z]+)?\.xml""")

    /**
     * Every `values…` directory of a [resRoot] that holds a pack file — the locales that root
     * has on disk. A `values…` directory holding none of them is not a locale of this app and is
     * not scanned: a `values-night/` of themes or a `values-v31/` of a platform default is a
     * `values…` directory with nothing to say about language.
     */
    fun valuesDirectories(resRoot: String): List<File> =
        (file(resRoot).listFiles() ?: emptyArray())
            .filter { it.isDirectory && (it.name == "values" || it.name.startsWith("values-")) }
            .filter { values -> (values.listFiles() ?: emptyArray()).any { it.isFile && PACK_FILE.matches(it.name) } }
            .sortedBy { it.name }

    /**
     * The shared pack file — the one holding what belongs to no single screen: the conventions
     * header, [RESOURCE_LANGUAGE], and the `app_`, `common_` and `ability_` words. Every locale
     * of every source set holds it, and it is a declared pack file like the eleven others rather
     * than the mark a directory is recognised by, so its own loss is named where any missing
     * pack file is named.
     */
    const val STRINGS_FILE = "strings.xml"

    /**
     * **The one declaration of the string split**: which pack file each key prefix is written
     * in, per source set.
     *
     * Until Task 20 every screen's words stood in one `values/strings.xml` and one
     * `values-ru/strings.xml`, 1480 and 1249 lines of them, and every screen's migration edited
     * both — two of them collided by construction and two branches conflicted on merge over
     * words that had nothing to do with each other. The resource merger folds every file of a
     * `values…` directory into one table, so a pack file per screen costs a phone nothing and
     * gives each screen a file of its own.
     *
     * Written as prefix → file rather than as a list of files, so that the list of files
     * ([PACK_FILES]) is derived from it and the two cannot drift: a file deleted while its
     * prefix stands here is a red canary naming the file, and a file added without a prefix
     * entered here is a red canary naming that. `ResourcePackTest` is both, and it also holds
     * every key to the file its own prefix names — a `night_` key dropped into the club's pack
     * resolves exactly the same on the phone, which is precisely why nothing but a check can
     * notice it.
     */
    val PACK_OF_PREFIX: Map<String, Map<String, String>> = mapOf(
        "main" to mapOf(
            // What belongs to no one screen stays in the shared pack: `app_` (the root of the
            // Compose tree), `common_` and `ability_` (shared vocabulary), and the pack's own
            // language tag.
            "resources" to STRINGS_FILE,
            "app" to STRINGS_FILE,
            "common" to STRINGS_FILE,
            "ability" to STRINGS_FILE,
            "main" to "strings_main.xml",
            "over" to "strings_over.xml",
            "deal" to "strings_deal.xml",
            "stats" to "strings_stats.xml",
            "club" to "strings_club.xml",
            "setup" to "strings_setup.xml",
            "vote" to "strings_vote.xml",
            "archive" to "strings_archive.xml",
            "settings" to "strings_settings.xml",
            // `role_` and `roles_` are two prefixes and one screen package: `role_` is the
            // shipped catalogue's own names, read by `roles.roleNamePack`, and `roles_` is the
            // role editor around it. The pack is the screen package a word was written in, not
            // the spelling of its prefix, so both live in the roles pack — splitting them would
            // give one package two files and the next editor two places to look.
            "role" to "strings_roles.xml",
            "roles" to "strings_roles.xml",
            "night" to "strings_night.xml",
        ),
        // The debug source set holds one screen's words and only ever has: a pack file per
        // screen would name the same file twice over, and the `debug_` keys are the shared
        // pack of a source set whose whole content is that one screen.
        "debug" to mapOf("debug" to STRINGS_FILE),
    )

    /**
     * Every pack file a locale directory of a source set holds, derived from [PACK_OF_PREFIX]
     * so that the split is declared exactly once. Sorted, which is the order `ResourcePack.files`
     * and every message built from it reads in.
     */
    val PACK_FILES: Map<String, List<String>> =
        PACK_OF_PREFIX.mapValues { (_, prefixes) -> prefixes.values.distinct().sorted() }

    /**
     * The locale a `values*` directory name stands for: the qualifier, in the BCP 47 spelling
     * the pack's own [RESOURCE_LANGUAGE] key is written in, so the two can be compared. The
     * resource qualifier's own dialects are folded here — `values-ru-rRU` and `values-b+ru+RU`
     * both name `ru-RU` — because a pack added in either spelling must still be the pack the
     * guards read, and not a locale nothing recognises.
     */
    fun localeOfValuesDir(name: String): String {
        val qualifier = name.removePrefix("values").removePrefix("-")
        return when {
            qualifier.isEmpty() -> DEFAULT_LOCALE
            qualifier.startsWith("b+") -> qualifier.removePrefix("b+").replace('+', '-')
            else -> qualifier.replace(Regex("-r([A-Z]{2})\\b"), "-$1")
        }
    }

    /**
     * The key every locale pack fills with its own BCP 47 tag — the one `<string>` in the tree
     * that is not visible text. Written here once because three readers share it: the two word
     * fixtures, which must speak the language of the pack they read their words from, and
     * [ResourceLanguageTest], which is about the key itself.
     */
    const val RESOURCE_LANGUAGE = "resources_language"

    /**
     * The [Locale] a [pack] declares itself to be in, read the way `common/ResourceLanguage.kt`
     * reads it in production — `Locale.forLanguageTag` over [RESOURCE_LANGUAGE].
     *
     * A pack with no such key fails loudly here rather than falling back to a default: a silent
     * [Locale.ROOT] would format a date in English and select a plural by English's rule while
     * the words around it came from somewhere else, which is the very defect the key exists to
     * close.
     */
    fun packLocale(pack: ResourcePack): Locale = Locale.forLanguageTag(stringOf(pack, RESOURCE_LANGUAGE))

    /**
     * [packLocale] for a pack that may legitimately not declare the key at all — `null` then,
     * rather than a throw. A build-type pack is merged over the main pack of the same locale,
     * so it inherits that pack's tag by not writing one; whether it is allowed to write one is
     * [ResourceLanguageTest]'s statement to make, and it cannot make it if reading the absent
     * key kills the test first.
     */
    fun declaredLocale(pack: ResourcePack): Locale? {
        for (path in pack.files) {
            val text = withoutXmlComments(file(path).readText())
            val raw = STRING_TAG.findAll(text).firstOrNull { it.groupValues[1] == RESOURCE_LANGUAGE }
                ?.groupValues?.get(2) ?: continue
            return Locale.forLanguageTag(aapt2Value(raw))
        }
        return null
    }

    /**
     * The two locale directories of the main source set, written by hand — the anchor
     * [LocaleParityTest] and [EachLanguageTest] hold the scan against.
     *
     * Deliberately not derived from [RESOURCE_PACKS]: a scan checked against itself is a scan
     * that cannot be wrong, and these two guards exist to say that the directories every other
     * check reads are among the ones the scan found. Which *files* a directory holds is
     * [PACK_FILES]'s statement and [ResourcePackTest]'s check, and is not repeated here.
     */
    const val ENGLISH_PACK_DIR = "app/src/main/res/values"

    /** [ENGLISH_PACK_DIR]'s Russian twin. */
    const val RUSSIAN_PACK_DIR = "app/src/main/res/values-ru"

    /** The main source set's Russian pack — what [russianString] and [russianPlural] read. */
    val MAIN_RUSSIAN_PACK: ResourcePack get() = RESOURCE_PACKS.first { it.locale == "ru" && it.sourceSet == "main" }

    /** [MAIN_RUSSIAN_PACK]'s English twin — what [englishString] and [englishPlural] read. */
    val MAIN_ENGLISH_PACK: ResourcePack get() = RESOURCE_PACKS.first { it.locale == "en" && it.sourceSet == "main" }

    /** [russianString]'s counterpart for a fixture that must speak the language of the pack it
     * takes its words from, rather than name that language a second time itself. */
    val russianLocale: Locale get() = packLocale(MAIN_RUSSIAN_PACK)

    /** [russianLocale]'s twin for the `values/` pack. */
    val englishLocale: Locale get() = packLocale(MAIN_ENGLISH_PACK)

    /**
     * One `<string>` value or one `<plurals>` item, as [entriesOf] reads it from a [pack] —
     * the shared record a guard walking every key of every pack builds from, rather than a
     * tuple of its own. [quantity] is null for a `<string>`, and one of `one`/`few`/`many`/
     * `other` for a `<plurals>` item, matching the item's own attribute name. [raw] is the
     * value exactly as the tag holds it — decode it with [aapt2Value] to read it the way
     * aapt2 does. [line] is the line the entry's own tag opens on, counted in the
     * comment-stripped text, which keeps every newline of the file on disk.
     */
    data class ResourceEntry(
        val pack: ResourcePack,
        val file: String,
        val key: String,
        val quantity: String?,
        val raw: String,
        val line: Int,
    ) {
        /** Where a reader is to look for this entry — the pack file and the line in it. */
        val where: String get() = "$file:$line"
    }

    /**
     * Every [ResourceEntry] a [pack] holds — `<string>` values and `<plurals>` items alike,
     * across every pack file of the directory, in the order [PACK_FILES] declares the files
     * and the line order inside each.
     */
    fun entriesOf(pack: ResourcePack): List<ResourceEntry> = pack.files.flatMap { path ->
        val text = withoutXmlComments(file(path).readText())
        fun lineOf(offset: Int): Int = 1 + text.substring(0, offset).count { it == '\n' }
        val strings = STRING_TAG.findAll(text).map { match ->
            ResourceEntry(pack, path, match.groupValues[1], null, match.groupValues[2], lineOf(match.range.first))
        }.toList()
        val plurals = PLURALS_TAG.findAll(text).flatMap { plural ->
            val key = plural.groupValues[1]
            val bodyOffset = plural.range.first
            ITEM_TAG.findAll(plural.groupValues[2]).map { item ->
                ResourceEntry(
                    pack, path, key, item.groupValues[1], item.groupValues[2],
                    lineOf(bodyOffset + item.range.first),
                )
            }
        }.toList()
        (strings + plurals).sortedBy { it.line }
    }

    /**
     * The CLDR Russian plural category for [n] — `one`/`few`/`many`, matching a `<plurals>`
     * item's own `quantity` attribute — for a caller that must pick an item from [russianPlural]
     * before it can read one. It is the one place this rule is written, so that a test checking
     * a count against a fixed word — the hand-written table in `club/ClubRecordTest.kt:98-103`,
     * or `settings/AboutFactsTest.kt`'s `roleOne`/`roleFew`/`roleMany` — reads the same category
     * the production code resolves through `Resources.getQuantityString`.
     *
     * CLDR reads its operands off the *absolute* value — `i` is the integer digits, sign
     * discarded — so −1 selects `one` exactly as 1 does, in both languages. No counter in the
     * app can go negative today (`common/SpeechTimer.kt` answers `expired` at or below zero,
     * every other count is a collection size), but a fixture that answers a question wrongly
     * for an input nobody passes yet is a trap laid for the first caller who does.
     */
    fun russianQuantity(n: Int): String {
        val i = abs(n)
        return when {
            i % 100 in 11..14 -> "many"
            i % 10 == 1 -> "one"
            i % 10 in 2..4 -> "few"
            else -> "many"
        }
    }

    /**
     * [russianQuantity]'s English twin — CLDR's rule for the default locale, `one` for exactly
     * one and `other` for everything else. Here and not written again at a call site, for the
     * same reason its Russian neighbour is: a check that resolves a `<plurals>` item by hand
     * resolves it by a rule nobody else reads.
     */
    fun englishQuantity(n: Int): String = if (abs(n) == 1) "one" else "other"

    /**
     * One language the app ships, as a check reads it: the [pack] its words live in, the
     * [Locale] that pack declares itself to be in, and the three readers a claim about a
     * visible string needs — a `<string>` value, a `<plurals>` item, and the CLDR category a
     * count selects **in this language**.
     *
     * The three are on the language rather than beside the assertion so that a body written
     * once can be run in every one of them: [string] and [plural] read this pack and not the
     * Russian one, and [quantity] answers by this language's own rule and not by a rule the
     * check picked. A guard that reads a key with [russianString] and selects an item with
     * [russianQuantity] is a guard about Russian however general its sentence reads.
     */
    data class Language(val pack: ResourcePack, val locale: Locale) {

        /** The BCP 47 tag [pack] declares — what a failure names the language by. */
        val tag: String get() = locale.toLanguageTag()

        /** One `<string>` of this pack, decoded as aapt2 decodes it. */
        fun string(key: String): String = stringOf(pack, key)

        /** One `<item quantity="…">` of one `<plurals>` of this pack. */
        fun plural(key: String, quantity: String): String = pluralOf(pack, key, quantity)

        /**
         * The CLDR category [n] selects in this language — the `quantity` attribute of the
         * `<item>` production would resolve through `Resources.getQuantityString` on a phone
         * reading this pack.
         *
         * A language with no rule written here fails loudly rather than falling back to
         * English's: a pack added without its plural rule would otherwise have every
         * per-language check silently assert English's `one`/`other` over its words, which is
         * the very defect `common/ResourceLanguage.kt` exists to close, moved into the checks.
         */
        fun quantity(n: Int): String = (QUANTITY_RULES[locale.language]
            ?: error("no CLDR plural rule is written for \"${locale.language}\" (${pack.dir}) — " +
                "add one beside russianQuantity/englishQuantity rather than letting a check " +
                "select this pack's items by another language's rule"))(n)

        override fun toString(): String = tag
    }

    /** The plural rule of each language the tree ships, by the locale's own language subtag. */
    private val QUANTITY_RULES: Map<String, (Int) -> String> = mapOf(
        "ru" to ::russianQuantity,
        "en" to ::englishQuantity,
    )

    /**
     * Every language the app ships visible words in — one [Language] per main-source-set pack,
     * derived from [RESOURCE_PACKS] and never written down.
     *
     * The main source set only: a build type's pack is merged over a main pack of the same
     * locale and declares no language of its own ([ResourceLanguageTest]), so it is the same
     * language and not a second one.
     */
    val LANGUAGES: List<Language> by lazy {
        RESOURCE_PACKS.filter { it.sourceSet == "main" }.map { Language(it, packLocale(it)) }
    }

    /**
     * **[body], once per language.** The answer to a check that asserts about a visible string
     * in whichever language the author happened to read.
     *
     * Borrowed in shape from Helm's `Tests/Support/EachLanguage.swift`, which was written for
     * the same defect from the other side: there the suite runs in the machine's own language,
     * so a bare assertion about a string checks one of eight, and a mutation planted in an
     * English value passed a whole suite on a Russian Mac. Here nothing sets a language at all —
     * a plain-JVM test has no `Resources` to resolve an id through — so the language is which
     * pack the check reads, and reading `values-ru/` is the same "one of them" by another road:
     * [me.strlnkv.mafia.app.roles.RoleIdRefusalTest], [RefusalWrapperTest] and [me.strlnkv.mafia.app.archive.DateLanguageTest]
     * each carried a hand-written two-entry list of the two packs, three private copies of this
     * loop, and [me.strlnkv.mafia.app.settings.SpeechSecondsHintTest] read only the Russian one.
     *
     * The part worth having in one place is Helm's `defer`, transposed: there a body that fails
     * mid-loop leaves the process in the last language it was set to, and the next file to read
     * a string reports somebody else's failure. Here there is no state to restore, and the
     * failure itself is what goes wrong — `assertEquals` names the two values and not the pack
     * they came from, so "expected […] but was […]" three languages in reads as a defect in the
     * one language the author had in mind. Every failure out of [body] is re-thrown naming the
     * language and the file it was read from, which is the sentence each of the three private
     * copies had to write into every message by hand.
     *
     * Fewer than two languages is refused rather than looped over: "each language" over one
     * pack is the single-language assertion this helper exists to replace, and it would pass
     * silently.
     */
    fun eachLanguage(body: (Language) -> Unit) {
        val languages = LANGUAGES
        check(languages.size >= 2) {
            "eachLanguage found ${languages.size} language(s) — a body run in one language is the " +
                "single-language assertion this helper replaces, not a check of every language"
        }
        for (language in languages) {
            try {
                body(language)
            } catch (failure: Throwable) {
                // Every failure and not only an `AssertionError`: a key absent from one pack
                // leaves `stringByKey` with an `IllegalStateException`, and that is a statement
                // about this language exactly as a failed assertion is.
                throw AssertionError("in ${language.tag} (${language.pack.dir}): ${failure.message}", failure)
            }
        }
    }

    /**
     * One `java.util.Formatter` conversion in a resource value: `%s`, `%d`, `%1$s`, and the
     * flag/width/precision forms between them, plus `%%`, which is a literal percent sign and
     * fills no argument. Group 1 is the explicit argument index where one is written.
     *
     * Written here because three checks read a slot and each had written the pattern itself —
     * [RefusalWrapperTest] and [me.strlnkv.mafia.app.roles.RoleIdRefusalTest] both carried `%(\d+\$)?[a-zA-Z]`, and
     * [FormatArityTest] needs the same reading to count arguments. The space flag Java allows
     * (`% d`) is deliberately left out: `setup_warning_black_too_strong` writes a bare percent
     * sign with a space after it ("40 % of the table", in Russian), and a pattern admitting a
     * space would read that percent sign as a conversion.
     */
    val FORMAT_SLOT: Regex = Regex("""%(?:(\d+)\$)?[-#+0,(]*\d*(?:\.\d+)?([a-zA-Z%])""")

    /**
     * The highest argument index [value] reads — the number of arguments a call formatting it
     * must pass, and 0 for a value that formats nothing.
     *
     * Both spellings count, because `java.util.Formatter` accepts both: an explicit `%2$s`
     * names its index outright, while a bare `%s` takes the next ordinary argument, so a value
     * mixing them ("%s of %2$d") reads the higher of the two. `%%` is a literal percent sign
     * and takes no argument at all.
     */
    fun highestSlot(value: String): Int {
        var ordinary = 0
        var highest = 0
        for (slot in FORMAT_SLOT.findAll(value)) {
            if (slot.groupValues[2] == "%") continue
            val explicit = slot.groupValues[1]
            highest = if (explicit.isEmpty()) {
                ordinary++
                maxOf(highest, ordinary)
            } else {
                maxOf(highest, explicit.toInt())
            }
        }
        return highest
    }

    /**
     * Reads a `<string>`/`<item>` value the way aapt2 reads it, not the way a naive quote-strip
     * does — [ResourceQuoteTest] is the check built directly on this reading, and [stringByKey]/
     * [pluralByKey] use it for every other check that touches a resource's text.
     *
     * A bare `"` is markup, never text: it toggles quoted mode and never reaches the compiled
     * value. Outside a quoted run, whitespace collapses to a single space and the edges trim
     * away; inside one, whitespace is kept verbatim — the wrapper idiom (`" and "`, `" · retired"`)
     * is bought with exactly that edge space. `\"` is a literal quote character and never
     * toggles mode. `\` opens `\n \t \' \" \\ \uXXXX`; any other escape loses the slash and keeps
     * the escaped character. A value beginning with `@` is a resource reference and has no text
     * to decode this way — callers skip it before reaching here.
     */
    fun aapt2Value(raw: String): String {
        val out = StringBuilder()
        var inQuotes = false
        var pendingSpace = false
        var i = 0
        fun append(c: Char) {
            if (pendingSpace) {
                if (out.isNotEmpty()) out.append(' ')
                pendingSpace = false
            }
            out.append(c)
        }
        while (i < raw.length) {
            val c = raw[i]
            when {
                c == '\\' && i + 1 < raw.length -> {
                    val escaped = raw[i + 1]
                    when (escaped) {
                        'n' -> { append('\n'); i += 2 }
                        't' -> { append('\t'); i += 2 }
                        '\'' -> { append('\''); i += 2 }
                        '"' -> { append('"'); i += 2 }
                        '\\' -> { append('\\'); i += 2 }
                        '@' -> { append('@'); i += 2 }
                        'u' -> if (i + 5 < raw.length) {
                            append(raw.substring(i + 2, i + 6).toInt(16).toChar())
                            i += 6
                        } else {
                            append(escaped)
                            i += 2
                        }
                        else -> { append(escaped); i += 2 }
                    }
                }
                c == '"' -> {
                    if (pendingSpace) {
                        if (out.isNotEmpty()) out.append(' ')
                        pendingSpace = false
                    }
                    inQuotes = !inQuotes
                    i++
                }
                inQuotes -> { out.append(c); i++ }
                c.isWhitespace() -> { pendingSpace = true; i++ }
                else -> { append(c); i++ }
            }
        }
        return out.toString()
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
