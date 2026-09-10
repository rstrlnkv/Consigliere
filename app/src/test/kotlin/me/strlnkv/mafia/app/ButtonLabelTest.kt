package me.strlnkv.mafia.app

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Подпись кнопки не пересказывает экран (спека §9г). Предел — **два слова**: подписи в игре
 * читаются боковым зрением, и третье слово читателя уже не догоняет.
 *
 * Отсюда же и то, чего в подписи не бывает: номера ночи и номера дня. «Отменить сведение
 * ночи 2» повторяло заголовок, который стоял на том же экране в двух сантиметрах выше.
 *
 * Числа-счётчики словами не считаются: «Готово · 7» — это одно слово и число, которое
 * меняется каждым касанием, и оно на кнопке не пересказ, а единственный способ увидеть
 * итог до нажатия.
 */
class ButtonLabelTest {

    /**
     * Исключения — только названные, и обоих объединяет одно: их читают глазами, а не
     * боковым зрением, потому что это не кнопки хода партии.
     *
     * Подпись у кнопки на отказе масштабирования — слово в слово подпись переключателя
     * в настройках: ведущий, дошедший до настроек, должен узнать её, а не гадать, тот ли
     * он выключил. Экран отказа читают целиком и один раз.
     *
     * «Заполнить из клуба» — разовое действие на рассадке, до партии. Третье слово тут
     * предлог, и убрать его нечем: обе двухсловные формы теряют половину смысла.
     */
    private val namedExceptions = mapOf(
        "Не масштабировать игровые экраны" to "повторяет переключатель настроек слово в слово",
        "Заполнить из клуба" to "экран рассадки читают глазами, а не боковым зрением: " +
            "это подготовка, а не ход партии. Подпись названа макетом 12 и обязана назвать " +
            "и действие, и источник — «Заполнить» без «из клуба» спрашивает «чем?», " +
            "а «Из клуба» без глагола снова называет набор, а не действие. Предлог сюда " +
            "и добавляет третье слово",
    )

    private val sourceRoot: File = AppSourceTree.root(SOURCE_PATH)

    /**
     * `<string name="…">значение</string>` из `values-ru/strings.xml`, by key — Task 19,
     * Stage 3: a button whose caption moved to a resource stopped matching [LABEL] the moment
     * it moved, and this scanner would have quietly shrunk with every migrated screen, exactly
     * the failure `AppStrings`'s own KDoc names. [labelsOf] reads a resource key the same way
     * it already reads a literal, and resolves it here.
     */
    private val russianStrings: Map<String, String> by lazy {
        val xml = AppSourceTree.file(RESOURCE_PATH).readText()
        Regex("""<string\s+name="([^"]+)"[^>]*>([^<]*)</string>""")
            .findAll(xml)
            .associate { it.groupValues[1] to it.groupValues[2] }
    }

    /**
     * Field name → resource key, harvested from every `fooWords(): FooWords = FooWords(field =
     * stringResource(R.string.key), ...)` resolver in the source tree — Task 19, Stage 3: a
     * button whose caption is threaded through a words object (`text = words.saveAction`, the
     * same shape `ArchiveScreen`/`VoteScreen` already draw for a `MafiaButton`) is invisible to
     * [LABEL] and [LABEL_RESOURCE] alike, and this scanner would have quietly shrunk with the
     * roles screens exactly as `AppStrings`'s own KDoc warns. [labelsOf] resolves `words.field`
     * through this map and then through [russianStrings], the same two-step a running app takes.
     */
    private val wordFieldKeys: Map<String, String> by lazy {
        sourceRoot.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .flatMap { FIELD_ASSIGNMENT.findAll(it.readText()).asIterable() }
            .associate { it.groupValues[1] to it.groupValues[2] }
    }

    private val labels: List<AppString> by lazy {
        sourceRoot.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .sortedBy { it.path }
            .flatMap { file -> labelsOf(file.readText()).map { AppString(file.name, it.first, it.second) } }
            .toList()
    }

    @Test
    fun `the test is actually looking at the buttons`() {
        assertTrue(sourceRoot.isDirectory, "не найден $SOURCE_PATH — тест смотрит в пустоту")
        assertTrue(labels.size >= 25, "подписей кнопок нашлось всего ${labels.size} — так не бывает")
        assertTrue(
            labels.any { it.text == "Дальше" },
            "среди подписей нет «Дальше» — разбор кнопок сломался, а не кнопки кончились",
        )
    }

    @Test
    fun `подпись кнопки держится в двух словах`() {
        val offenders = labels
            .filter { it.text !in namedExceptions }
            .filter { wordsOf(it.text) > 2 }
            .map { "$it → ${wordsOf(it.text)} слова" }

        assertEquals(
            emptyList(),
            offenders,
            "Подпись в игре читается боковым зрением, и предел ей — два слова (§9г):\n" +
                offenders.joinToString("\n"),
        )
    }

    /**
     * Номер ночи и номер дня в подписи — это заголовок экрана, сказанный второй раз.
     * Проверка отдельная от счёта слов: «отменить сведение $night» уложилось бы в два слова
     * и осталось бы пересказом.
     */
    @Test
    fun `подпись не повторяет номер ночи или дня`() {
        val offenders = labels.filter { NIGHT_OR_DAY.containsMatchIn(it.text) }

        assertEquals(
            emptyList<AppString>(),
            offenders,
            "Какая это ночь и какой день, экран уже сказал заголовком (§9г): $offenders",
        )
    }

    /** Подписи, найденные внутри вызова кнопки, — от её открывающей скобки до конца её лямбды. */
    private fun labelsOf(text: String): List<Pair<Int, String>> {
        val found = mutableListOf<Pair<Int, String>>()
        for (match in BUTTON_CALL.findAll(text)) {
            val open = text.indexOf('(', match.range.last - 1).takeIf { it >= 0 } ?: continue
            var end = balanced(text, open, '(', ')') ?: continue
            var after = end
            while (after < text.length && text[after].isWhitespace()) after++
            if (after < text.length && text[after] == '{') {
                end = balanced(text, after, '{', '}') ?: end
            }
            val line = text.substring(0, open).count { it == '\n' } + 1
            val body = text.substring(open, end)
            LABEL.findAll(body)
                .map { it.groupValues[1] }
                .filter { CYRILLIC.containsMatchIn(it) }
                .forEach { found += line to it }
            LABEL_RESOURCE.findAll(body)
                .mapNotNull { russianStrings[it.groupValues[1]] }
                .filter { CYRILLIC.containsMatchIn(it) }
                .forEach { found += line to it }
            LABEL_WORDS.findAll(body)
                .mapNotNull { wordFieldKeys[it.groupValues[1]] }
                .mapNotNull { russianStrings[it] }
                .filter { CYRILLIC.containsMatchIn(it) }
                .forEach { found += line to it }
        }
        return found.distinct()
    }

    /** Индекс сразу за парной скобкой. Литералы и комментарии внутри в счёт скобок не идут. */
    private fun balanced(text: String, from: Int, open: Char, close: Char): Int? {
        var depth = 0
        var i = from
        while (i < text.length) {
            val c = text[i]
            when {
                text.startsWith("//", i) -> while (i < text.length && text[i] != '\n') i++
                text.startsWith("/*", i) -> {
                    i = text.indexOf("*/", i + 2).takeIf { it >= 0 }?.plus(2) ?: text.length
                }
                c == '"' -> {
                    i++
                    while (i < text.length && text[i] != '"' && text[i] != '\n') {
                        i += if (text[i] == '\\') 2 else 1
                    }
                    i++
                }
                c == '\'' -> {
                    i++
                    while (i < text.length && text[i] != '\'') i += if (text[i] == '\\') 2 else 1
                    i++
                }
                c == open -> { depth++; i++ }
                c == close -> { depth--; i++; if (depth == 0) return i }
                else -> i++
            }
        }
        return null
    }

    /** Слова подписи: шаблоны и точка-разделитель словами не считаются. */
    private fun wordsOf(label: String): Int = label
        .replace(TEMPLATE, " ")
        .replace("·", " ")
        .split(' ', '\n', '\t')
        .count { token -> token.any { it.isLetter() } }

    private companion object {
        const val SOURCE_PATH = "app/src/main/kotlin"
        const val RESOURCE_PATH = "app/src/main/res/values-ru/strings.xml"
        val BUTTON_CALL = Regex("\\b(?:Mafia)?(?:Outlined|Text|FilledTonal|Elevated)?Button\\s*\\(")
        val LABEL = Regex("(?:Text\\(|text\\s*=\\s*)\"([^\"\\n]*)\"")
        /** Same call shape as [LABEL], a resource id in place of a literal. */
        val LABEL_RESOURCE = Regex("""(?:Text\(|text\s*=\s*)stringResource\(\s*R\.string\.(\w+)""")
        /** Same call shape again, a words-object field in place of a literal. */
        val LABEL_WORDS = Regex("""(?:Text\(|text\s*=\s*)\w+\.(\w+)\b""")
        /** A words-object resolver's own `field = stringResource(R.string.key)` line. */
        val FIELD_ASSIGNMENT = Regex("""(\w+)\s*=\s*stringResource\(\s*R\.string\.(\w+)""")
        val TEMPLATE = Regex("\\$\\{[^}]*}|\\$[A-Za-z_][A-Za-z0-9_]*")
        val NIGHT_OR_DAY = Regex("(ноч|дня|день|дню)[а-яё]*\\s*\\$")
        val CYRILLIC = Regex("[а-яёА-ЯЁ]")
    }
}
