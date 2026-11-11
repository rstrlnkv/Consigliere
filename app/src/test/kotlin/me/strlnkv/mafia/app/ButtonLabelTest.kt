package me.strlnkv.mafia.app

import java.io.File
import java.util.regex.Matcher
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Подпись кнопки не пересказывает экран ([[how-the-words-are-chosen#A caption does not retell its screen]]). Предел — **два слова**: подписи в игре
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
     * Every Kotlin file of the source set, lexed once. The button scan, the binding lookup and
     * the words-object index all read the same brackets, so whether a character sits in a
     * string, a comment or code is decided in one place and not in three.
     */
    private val sources: List<Source> by lazy { AppSourceTree.files(SOURCE_PATH).map(::Source) }

    /** Names of every class declared in the source set: a constructor call is a call of one of these. */
    private val declaredClasses: Set<String> by lazy {
        sources.flatMap { source -> source.codeMatches(CLASS_DECLARATION).map { it.groupValues[1] }.toList() }.toSet()
    }

    /**
     * Function name → the type it returns, read off `fun name(...): Type` or `fun name(...) =
     * Type(`. This is how `val words = roleWords()` learns that `words` is a `RoleWords`.
     */
    private val resolverTypes: Map<String, Set<String>> by lazy {
        val types = mutableMapOf<String, MutableSet<String>>()
        for (source in sources) {
            for (declaration in source.codeMatches(FUN_DECLARATION)) {
                val close = source.closeOf(declaration.range.last) ?: continue
                val type = source.matchAt(RETURN_TYPE, close)?.group(1)
                    ?: source.matchAt(EXPRESSION_BODY_CALL, close)?.group(1)
                    ?: continue
                types.getOrPut(declaration.groupValues[1]) { mutableSetOf() } += type
            }
        }
        types
    }

    /** Class name → its primary constructor's parameter names in order, so a positional argument is read by its place. */
    private val constructorParameters: Map<String, List<String?>> by lazy {
        val parameters = mutableMapOf<String, List<String?>>()
        for (source in sources) {
            for (declaration in source.codeMatches(CLASS_WITH_PARAMETERS)) {
                parameters[declaration.groupValues[1]] =
                    source.argumentStarts(declaration.range.last).map { source.matchAt(PARAMETER_NAME, it)?.group(1) }
            }
        }
        parameters
    }

    /**
     * Words type → every construction of it, each read on its own.
     *
     * Task 19, Stage 3: the first reading of `text = words.saveAction` collected every
     * `field = stringResource(R.string.key)` line in the tree into one map keyed by the bare
     * field name, so the last file walked won. `VoteScreen`'s `words.cancel` was then judged by
     * `SettingsWords.cancel` and its `words.next` by `NightWords.next`, whichever `walkTopDown`
     * reached last, and a long caption behind a homonym stayed green. A field is now looked up
     * only in the construction that built its receiver's object, so a homonym in another file is
     * not consulted at all.
     *
     * The unit is the construction and not the type for the same reason one level down: a value
     * type such as `GenderedPhrase` is built in many places, each with its own keys, and pooling
     * them per type would judge `words.alive.masculine` by every gendered phrase in the tree. A
     * nested field points at the construction written in its own argument.
     *
     * A words type is a class declared in the source set that some construction gives at least
     * one argument `stringResource(R.string.key)`, named or positional, or a field holding a
     * nested words object (`controller = VoteControllerWords(...)`, `alive = GenderedPhrase(...)`).
     */
    private val wordsTypes: Map<String, List<WordsNode>> by lazy {
        val all = mutableListOf<WordsNode>()
        val byType = linkedMapOf<String, MutableList<WordsNode>>()
        for (source in sources) {
            val here = HashMap<Int, WordsNode>()
            val nestedHere = mutableListOf<Triple<WordsNode, String, Int>>()
            for (call in source.codeMatches(CONSTRUCTION)) {
                val name = call.groupValues[1]
                if (name !in declaredClasses) continue
                if (DECLARED_BEFORE.containsMatchIn(source.text.substring(maxOf(0, call.range.first - 24), call.range.first))) continue
                val node = WordsNode(name, "${source.path}:${source.line(call.range.first)}")
                here[call.range.last] = node
                all += node
                byType.getOrPut(name) { mutableListOf() } += node
                val parameters = constructorParameters[name].orEmpty()
                for ((index, start) in source.argumentStarts(call.range.last).withIndex()) {
                    val named = source.matchAt(NAMED_ARGUMENT, start)
                    val field = named?.group(1) ?: parameters.getOrNull(index) ?: continue
                    val valueAt = named?.end() ?: start
                    val key = source.matchAt(RESOURCE_VALUE, valueAt)?.group(1)
                    val callee = if (key == null) source.matchAt(CALL_VALUE, valueAt) else null
                    when {
                        key != null -> node.keys[field] = key
                        callee == null -> Unit
                        callee.group(1)!!.first().isUpperCase() -> nestedHere += Triple(node, field, callee.end() - 1)
                        else -> resolverTypes[callee.group(1)!!]?.singleOrNull()?.let { node.resolved[field] = it }
                    }
                }
            }
            for ((node, field, open) in nestedHere) here[open]?.let { node.children[field] = it }
        }
        val words = all.filter { it.keys.isNotEmpty() }.toMutableSet()
        do {
            val grew = all.filter { node ->
                node !in words && (
                    node.children.values.any { it in words } ||
                        node.resolved.values.any { type -> byType[type].orEmpty().any { it in words } }
                    )
            }
            words += grew
        } while (grew.isNotEmpty())
        byType.filterValues { nodes -> nodes.any { it in words } }
    }

    private val scan: Scan by lazy { scanButtons() }

    private val labels: List<AppString> get() = scan.labels

    @Test
    fun `the test is actually looking at the buttons`() {
        assertTrue(sourceRoot.isDirectory, "не найден $SOURCE_PATH — тест смотрит в пустоту")
        assertTrue(labels.size >= 25, "подписей кнопок нашлось всего ${labels.size} — так не бывает")
        assertTrue(
            labels.any { it.text == "Дальше" },
            "среди подписей нет «Дальше» — разбор кнопок сломался, а не кнопки кончились",
        )
    }

    /**
     * A caption threaded through a words object is judged by the resolver that built *its*
     * receiver's object, and one this check cannot read is a failure, not a skip: a silent skip
     * is how this scanner shrank the last time captions moved.
     *
     * Which receivers must resolve: every lower-case `receiver.field` in a caption position of a
     * button (`Text(receiver.field)`, `text = receiver.field`). Its declaration in scope — a
     * parameter, a local or a property — is found and its type read; a receiver declared with a
     * words type must resolve to a `stringResource` key of that type, one declared with any other
     * type is host data (a name, a count) and is not a caption, and a receiver with no declaration
     * in scope, a declaration whose type cannot be read, or a type/object receiver
     * (`String.format(...)`) fails here with its file and line.
     */
    @Test
    fun `every words caption inside a button resolves through its own receiver`() {
        assertEquals(
            emptyList(),
            scan.unresolved,
            "A caption inside a button that this check cannot read is a caption it never judges; " +
                "teach the check the shape instead of letting it pass:\n" + scan.unresolved.joinToString("\n"),
        )
    }

    /**
     * The index is what decides "words type" against "host data", so a words object it cannot read
     * would turn every button caption drawn from that object into data and let it through unjudged.
     * Every class named `…Words` in the source set is a words object by this tree's own convention
     * (`fooWords(): FooWords`), and each must be found by the index.
     */
    @Test
    fun `the words index reads every words object in the tree`() {
        val declared = declaredClasses.filter { it.endsWith("Words") }
        assertTrue(declared.isNotEmpty(), "no class named …Words in $SOURCE_PATH: the index looks at nothing")
        assertEquals(
            emptyList(),
            declared.filter { it !in wordsTypes }.sorted(),
            "these words objects are built in a shape the index does not read, so a button reading " +
                "them would be taken for host data and never judged",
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
            "Подпись в игре читается боковым зрением, и предел ей — два слова ([[how-the-words-are-chosen#A caption does not retell its screen]]):\n" +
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
            "Какая это ночь и какой день, экран уже сказал заголовком ([[how-the-words-are-chosen#A caption does not retell its screen]]): $offenders",
        )
    }

    /**
     * Captions found inside a button call, from its opening parenthesis to the end of its trailing
     * lambda: a literal, a `stringResource(R.string.key)`, or a `receiver.field` resolved through
     * the receiver's own words object. What cannot be read goes to [Scan.unresolved].
     */
    private fun scanButtons(): Scan {
        val labels = mutableListOf<AppString>()
        val unresolved = mutableListOf<String>()
        for (source in sources) {
            val found = mutableListOf<Pair<Int, String>>()
            for (call in source.codeMatches(BUTTON_CALL)) {
                val open = call.range.last
                var end = source.closeOf(open) ?: continue
                val after = source.skipBlank(end)
                if (after < source.text.length && source.text[after] == '{') end = source.closeOf(after) ?: end
                val line = source.line(open)
                for (match in source.codeMatches(LABEL, open, end)) {
                    match.groupValues[1].takeIf { CYRILLIC.containsMatchIn(it) }?.let { found += line to it }
                }
                for (match in source.codeMatches(LABEL_RESOURCE, open, end)) {
                    russian(match.groupValues[1], source, match.range.first, unresolved)?.let { found += line to it }
                }
                for (match in source.codeMatches(LABEL_WORDS, open, end)) {
                    val receiver = match.groups[1]!!
                    val chain = match.groupValues[2].removePrefix(".").split('.')
                    val where = "${source.path}:${source.line(receiver.range.first)} `${receiver.value}.${chain.joinToString(".")}`"
                    when (val resolution = resolve(source, receiver.value, receiver.range.first, chain)) {
                        is Resolution.Key ->
                            russian(resolution.key, source, receiver.range.first, unresolved)?.let { found += line to it }
                        Resolution.Data -> Unit
                        is Resolution.Unresolved -> unresolved += "$where: ${resolution.reason}"
                    }
                }
            }
            found.distinct().forEach { (line, text) -> labels += AppString(source.file.name, line, text) }
        }
        return Scan(labels, unresolved)
    }

    /** `receiver.field[.field…]` → the resource keys it can show, judged by the receiver's own declared type. */
    private fun resolve(source: Source, receiver: String, at: Int, chain: List<String>): Resolution {
        if (receiver.first().isUpperCase()) {
            return Resolution.Unresolved("`$receiver` is a type or an object, not a variable holding a words object")
        }
        val binding = source.bindingOf(receiver, at)
            ?: return Resolution.Unresolved("no declaration of `$receiver` is in scope here")
        val typeName = binding.type
            ?: binding.initializer?.let { callee ->
                if (callee.first().isUpperCase()) callee.takeIf { it in declaredClasses } else resolverTypes[callee]?.singleOrNull()
            }
            ?: return Resolution.Unresolved(
                "`$receiver` is declared at ${source.path}:${source.line(binding.declaredAt)}, " +
                    "but its type cannot be read from the declaration",
            )
        val nodes = wordsTypes[typeName] ?: return Resolution.Data
        var node = nodes.singleOrNull()
            ?: return Resolution.Unresolved(
                "$typeName is built at ${nodes.joinToString { it.at }}, and which of them reached `$receiver` is not in the text",
            )
        for (field in chain) {
            node.keys[field]?.let { return Resolution.Key(it) }
            node = node.children[field]
                ?: node.resolved[field]?.let { wordsTypes[it]?.singleOrNull() }
                ?: return Resolution.Unresolved(
                    "the ${node.type} built at ${node.at} assigns no field `$field` from stringResource(R.string.…)",
                )
        }
        return Resolution.Unresolved("the chain ends on a whole ${node.type}, not on a caption")
    }

    /** The Russian value of [key], or `null` when it holds no Cyrillic; a key with no entry is recorded, not dropped. */
    private fun russian(key: String, source: Source, offset: Int, unresolved: MutableList<String>): String? {
        val value = runCatching { AppSourceTree.russianString(key) }.getOrElse {
            unresolved += "${source.path}:${source.line(offset)} R.string.$key: no entry in $RESOURCE_PATH"
            return null
        }
        return value.takeIf { CYRILLIC.containsMatchIn(it) }
    }

    /** Слова подписи: шаблоны и точка-разделитель словами не считаются. */
    private fun wordsOf(label: String): Int = label
        .replace(TEMPLATE, " ")
        .replace("·", " ")
        .split(' ', '\n', '\t')
        .count { token -> token.any { it.isLetter() } }

    private class Scan(val labels: List<AppString>, val unresolved: List<String>)

    /** One construction of a class at [at], and what its arguments assign. */
    private class WordsNode(val type: String, val at: String) {
        /** Field → the resource key this construction assigns it. */
        val keys = linkedMapOf<String, String>()

        /** Field → the construction written in place as its value. */
        val children = linkedMapOf<String, WordsNode>()

        /** Field → the type a resolver call in its value returns. */
        val resolved = linkedMapOf<String, String>()
    }

    private sealed interface Resolution {
        class Key(val key: String) : Resolution
        data object Data : Resolution
        class Unresolved(val reason: String) : Resolution
    }

    /**
     * One source file, lexed: which characters are code, and where each bracket closes. Strings
     * (with `${…}` templates), character literals and both comment forms are not code, so a
     * bracket or a caption inside them counts for nothing.
     */
    private class Source(val file: File) {
        val text: String = file.readText()
        val path: String = file.relativeTo(AppSourceTree.repoRoot()).path
        private val code = BooleanArray(text.length)
        private val depth = IntArray(text.length)
        private val partner = HashMap<Int, Int>()
        private val opens: IntArray

        init {
            val stack = ArrayDeque<Int>()
            var i = 0
            while (i < text.length) {
                i = when {
                    text.startsWith("//", i) -> text.indexOf('\n', i).let { if (it < 0) text.length else it }
                    text.startsWith("/*", i) -> text.indexOf("*/", i + 2).let { if (it < 0) text.length else it + 2 }
                    text.startsWith("\"\"\"", i) -> text.indexOf("\"\"\"", i + 3).let { if (it < 0) text.length else it + 3 }
                    text[i] == '"' -> endOfString(i)
                    text[i] == '\'' -> endOfChar(i)
                    else -> {
                        code[i] = true
                        when (text[i]) {
                            '(', '[', '{' -> {
                                depth[i] = stack.size
                                stack.addLast(i)
                            }
                            ')', ']', '}' -> {
                                stack.removeLastOrNull()?.let { partner[it] = i + 1 }
                                depth[i] = stack.size
                            }
                            else -> depth[i] = stack.size
                        }
                        i + 1
                    }
                }
            }
            opens = partner.keys.sorted().toIntArray()
        }

        private fun endOfString(from: Int): Int {
            var i = from + 1
            while (i < text.length && text[i] != '"' && text[i] != '\n') {
                i = when {
                    text[i] == '\\' -> i + 2
                    text.startsWith("\${", i) -> {
                        var braces = 0
                        var j = i + 1
                        while (j < text.length) {
                            if (text[j] == '{') braces++
                            if (text[j] == '}' && --braces == 0) break
                            j++
                        }
                        j + 1
                    }
                    else -> i + 1
                }
            }
            return i + 1
        }

        private fun endOfChar(from: Int): Int {
            var i = from + 1
            while (i < text.length && text[i] != '\'' && text[i] != '\n') i += if (text[i] == '\\') 2 else 1
            return i + 1
        }

        fun line(offset: Int): Int = text.substring(0, offset).count { it == '\n' } + 1

        /** Index just past the partner of the bracket at [open]. */
        fun closeOf(open: Int): Int? = partner[open]

        fun codeMatches(regex: Regex, from: Int = 0, to: Int = text.length): Sequence<MatchResult> =
            regex.findAll(text, from)
                .takeWhile { it.range.first < to }
                .filter { it.range.last < to && code[it.range.first] }

        fun matchAt(regex: Regex, index: Int): Matcher? =
            regex.toPattern().matcher(text).region(index, text.length).takeIf { it.lookingAt() }

        fun skipBlank(from: Int, to: Int = text.length): Int {
            var i = from
            while (i < to) {
                i = when {
                    text[i].isWhitespace() -> i + 1
                    text.startsWith("//", i) -> text.indexOf('\n', i).let { if (it < 0) to else it }
                    text.startsWith("/*", i) -> text.indexOf("*/", i).let { if (it < 0) to else it + 2 }
                    else -> return i
                }
            }
            return i
        }

        /** Where each top-level argument of the call opened at [open] begins. */
        fun argumentStarts(open: Int): List<Int> {
            val end = partner[open] ?: return emptyList()
            val inside = depth[open] + 1
            val starts = mutableListOf(open + 1)
            for (i in open + 1 until end - 1) if (code[i] && text[i] == ',' && depth[i] == inside) starts += i + 1
            return starts.map { skipBlank(it, end - 1) }
        }

        /** The opening bracket of the innermost group around [offset]; groups nest, so it is the latest one that opens before it. */
        private fun innermost(offset: Int): Int? {
            var best: Int? = null
            for (open in opens) {
                if (open >= offset) break
                if (offset < partner.getValue(open)) best = open
            }
            return best
        }

        /**
         * The body a parameter list opens onto: past the list's `)`, over a return type, a
         * supertype call or `= Call(...)`, to the first `{` at the same depth. `null` when a
         * declaration or a closing bracket comes first — an expression body with no block.
         */
        fun bodyAfter(open: Int): IntRange? {
            var i = partner[open] ?: return null
            while (true) {
                i = skipBlank(i)
                if (i >= text.length) return null
                val c = text[i]
                when {
                    !code[i] -> i++
                    c == '{' -> return i until (partner[i] ?: return null)
                    c == '(' || c == '[' -> i = partner[i] ?: return null
                    c == ')' || c == ']' || c == '}' || c == ';' || c == '@' -> return null
                    (i == 0 || !text[i - 1].isJavaIdentifierPart()) && matchAt(STOP_WORD, i) != null -> return null
                    else -> i++
                }
            }
        }

        class Binding(val declaredAt: Int, val scope: IntRange, val type: String?, val initializer: String?)

        /**
         * The declaration of [name] that is in scope at [at]: a `val`/`var` (local, top-level or a
         * constructor property), a function or constructor parameter, a lambda parameter or a
         * `for` variable. The innermost scope wins, and within one scope the latest declaration.
         */
        fun bindingOf(name: String, at: Int): Binding? {
            val candidates = mutableListOf<Binding>()
            for (match in codeMatches(Regex("(?<![\\w.])${Regex.escape(name)}(?!\\w)"))) {
                val offset = match.range.first
                if (offset == at) continue
                val before = text.substring(maxOf(0, offset - 16), offset)
                val afterName = match.range.last + 1
                val container = innermost(offset)
                val kind = container?.let { text[it] }
                val typed = matchAt(TYPED_TAIL, afterName)?.group(1)
                val binding = when {
                    VAL_BEFORE.containsMatchIn(before) -> {
                        val scope = when {
                            container == null -> text.indices
                            kind == '(' -> bodyAfter(container)
                            else -> offset until partner.getValue(container)
                        }
                        scope?.let { Binding(offset, it, typed, matchAt(INITIALIZER, afterName)?.group(1)) }
                    }
                    container != null && kind == '(' && FOR_BEFORE.containsMatchIn(before) ->
                        bodyAfter(container)?.let { Binding(offset, it, null, null) }
                    container != null && kind == '(' && typed != null ->
                        bodyAfter(container)?.let { Binding(offset, it, typed, null) }
                    container != null && kind == '{' &&
                        LAMBDA_PREFIX.matches(text.substring(container + 1, offset)) &&
                        matchAt(LAMBDA_TAIL, afterName) != null ->
                        Binding(offset, container until partner.getValue(container), typed, null)
                    else -> null
                }
                if (binding != null && at in binding.scope) candidates += binding
            }
            return candidates.minWithOrNull(
                compareBy<Binding> { it.scope.last - it.scope.first }.thenByDescending { it.declaredAt },
            )
        }
    }

    private companion object {
        const val SOURCE_PATH = "app/src/main/kotlin"
        /** The pack a label's word is resolved from — which file of it holds the key is
         * `AppSourceTree.PACK_FILES`'s statement and not this check's business. */
        val RESOURCE_PATH = AppSourceTree.RUSSIAN_PACK_DIR
        val BUTTON_CALL = Regex("\\b(?:Mafia)?(?:Outlined|Text|FilledTonal|Elevated)?Button\\s*\\(")
        val LABEL = Regex("(?:Text\\(|text\\s*=\\s*)\"([^\"\\n]*)\"")
        /** Same call shape as [LABEL], a resource id in place of a literal. */
        val LABEL_RESOURCE = Regex("""(?:Text\(|text\s*=\s*)stringResource\(\s*R\.string\.(\w+)""")
        /** Same call shape again, `receiver.field[.field…]` in place of a literal. */
        val LABEL_WORDS = Regex("""(?:Text\(|text\s*=\s*)([A-Za-z_]\w*)((?:\.[A-Za-z_]\w*)+)""")
        val CLASS_DECLARATION = Regex("""\bclass\s+([A-Z]\w*)""")
        val CLASS_WITH_PARAMETERS =
            Regex("""\bclass\s+([A-Z]\w*)\s*(?:<[^>]*>)?\s*(?:(?:private|internal|public|protected)\s+)?(?:constructor\s*)?\(""")
        val PARAMETER_NAME =
            Regex("""(?:@\w+(?:\([^)]*\))?\s+)*(?:(?:private|internal|public|protected|override|open)\s+)*(?:(?:val|var)\s+)?(\w+)\s*:""")
        val FUN_DECLARATION = Regex("""\bfun\s+(?:<[^>]*>\s*)?(?:[A-Za-z_][\w.]*\.)?([A-Za-z_]\w*)\s*\(""")
        val RETURN_TYPE = Regex("""\s*:\s*([A-Z]\w*)""")
        val EXPRESSION_BODY_CALL = Regex("""\s*=\s*([A-Z]\w*)\s*\(""")
        val CONSTRUCTION = Regex("""(?<![\w.])([A-Z]\w*)\s*\(""")
        val DECLARED_BEFORE = Regex("""\b(?:class|fun|object|interface)\s+$""")
        val NAMED_ARGUMENT = Regex("""(\w+)\s*=(?!=)\s*""")
        val RESOURCE_VALUE = Regex("""stringResource\(\s*(?:id\s*=\s*)?R\.string\.(\w+)""")
        val CALL_VALUE = Regex("""([A-Za-z_]\w*)\s*\(""")
        val VAL_BEFORE = Regex("""\b(?:val|var)\s+$""")
        val FOR_BEFORE = Regex("""\bfor\s*\(\s*$""")
        val TYPED_TAIL = Regex("""\s*:(?!:)\s*([A-Z]\w*)""")
        val INITIALIZER = Regex("""(?:\s*:[^=\n]*)?\s*=\s*(?:remember\s*(?:\([^)]*\))?\s*\{\s*)?([A-Za-z_]\w*)\s*\(""")
        val LAMBDA_PREFIX = Regex("""[\s\w,:<>?.]*""")
        val LAMBDA_TAIL = Regex("""[\s\w,:<>?.]*->""")
        val STOP_WORD = Regex("""(?:fun|val|var|class|object|interface|private|internal|public|protected|override)\b""")
        val TEMPLATE = Regex("\\$\\{[^}]*}|\\$[A-Za-z_][A-Za-z0-9_]*")
        val NIGHT_OR_DAY = Regex("(ноч|дня|день|дню)[а-яё]*\\s*\\$")
        val CYRILLIC = Regex("[а-яёА-ЯЁ]")
    }
}
