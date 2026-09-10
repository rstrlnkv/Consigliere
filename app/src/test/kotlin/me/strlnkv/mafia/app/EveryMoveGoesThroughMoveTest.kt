package me.strlnkv.mafia.app

import java.io.File
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.TestFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Every move goes through `move`.
 *
 * `move` (`MafiaApp.kt`) is the one place where a refusal becomes words on screen instead of
 * a crash: it catches what `GameSession.record` rethrows after rolling the event back, and
 * what a model's own `check`/`require` throws. A call that reaches a refusing door from
 * anywhere else — a tap, an effect, an activity result — kills the app mid-evening while the
 * data stays whole.
 *
 * **What is scanned is the send, not the handler's name.** The first edition of this check
 * kept a hand list of handler names and looked for a bare `scope.launch` under each; five of
 * its nine names had stopped existing, and it stayed green over `onFinishRound = {
 * vm.finishRound() }`, a direct call into a `check` that killed a vote on a second tap. Helm
 * met the same shape and settled it the same way (`OneRemovalAtATimeEverywhereTests`): a
 * scan by whether a place *sends* the call, not by whether its name looks like one that does.
 *
 * How it decides:
 *
 * - **Doors** are derived: every `mutableStateOf<Type?>` holder in `MafiaApp.kt` whose type is a
 *   class of `:app` with a public `fun` — the game session and the models of the game's
 *   screens. Nothing is listed by hand.
 * - **A move** is a public member of a door that is `suspend` (it writes the archive), or whose
 *   body refuses — `check`, `require`, `checkNotNull`, `requireNotNull`, `error`, `throw` —
 *   directly or through a member it calls on a field whose type is another `:app` class
 *   (`VoteViewModel.setVoters` → `VoteController.castVote`), a refusal inside `runCatching`
 *   excepted, or a member named in [declaredMoves].
 * - **A send** is a call anchored on the receiver and the member — `vm.finishRound(`,
 *   `vm::setVoters` — whose receiver resolves, by its nearest declaration in `MafiaApp.kt`, to a
 *   door. A name in a comment, a string or another identifier (`onFinishRound`) is not a send.
 *   A call to one of `MafiaApp`'s local functions is followed into its body, so a move cannot
 *   hide one call deeper (`onContinue` → `openRestored` → `openDay` → `GameSession.endDay`).
 * - **Guarded** means lexically inside `move { … }`, with no `launch { … }` or `async { … }`
 *   between: a coroutine started inside `move` escapes its `catch`.
 *
 * Each handler argument (`onX = …`) is its own test, so a red names the handler and the line;
 * a send outside any handler is a test of its own too.
 */
class EveryMoveGoesThroughMoveTest {

    /**
     * Moves whose text does not say they are moves: they neither refuse nor suspend today.
     * Everything else is derived, so this map holds only what a derivation cannot see — and it
     * holds members, never exemptions.
     */
    private val declaredMoves = mapOf(
        "VoteViewModel.finishRound" to
            "closes the round: the runoff, the question to the city or the verdict follows from it, " +
            "and a second tap is the next round rather than a repeat; `move` keeps a refusal that " +
            "returns here as words, and its busy gate drops a second tap that lands before dispatch",
        "VoteViewModel.answerRaiseAll" to
            "the city's answer decides the day, and the first answer is the answer; `move` keeps a " +
            "refusal that returns here as words",
    )

    private val scan = MoveScan(
        AppSourceTree.file("${AppSourceTree.PACKAGE}/MafiaApp.kt"),
        AppSourceTree.files(AppSourceTree.MODULE),
        declaredMoves.keys,
    )

    @Test
    fun `the scan reads MafiaApp and sees a guarded move`() {
        assertTrue(scan.appCode.isNotBlank(), "MafiaApp.kt read empty from ${System.getProperty("user.dir")} — the scan looks at nothing")
        assertTrue(Regex("""\bfun\s+move\s*\(""").containsMatchIn(scan.appCode), "MafiaApp.kt has no `fun move(` — the wrong file is being read")
        assertTrue(scan.doors.isNotEmpty(), "no door derived from MafiaApp.kt's state holders — the derivation looks at nothing")
        assertTrue(scan.handlers.isNotEmpty(), "no handler argument found in MafiaApp.kt — the scan looks at nothing")
        assertTrue(
            scan.sends.any { it.guarded },
            "not one move found inside `move { … }` — either the receivers stopped resolving or the guard " +
                "stopped being recognised, and every handler below passes on emptiness",
        )
    }

    /**
     * A door the scan never reaches is a door whose receivers stopped resolving: every call to it
     * would pass as "not a send" and the check would be green over nothing.
     */
    @Test
    fun `every door is modelled and reached`() {
        val unreached = scan.doors.keys.filter { door -> scan.calls.none { it.door == door } }
        assertEquals(emptyList(), unreached, "doors no call in MafiaApp.kt resolves to — the receiver resolution went blind")
        scan.doors.forEach { (door, model) ->
            assertTrue(model.members.isNotEmpty(), "$door has no public member in ${model.file} — the wrong class is being read")
        }
    }

    @Test
    fun `every move named by hand is still a member of its door`() {
        val dead = declaredMoves.keys.filter { address ->
            val (door, member) = address.split('.', limit = 2)
            scan.doors[door]?.members?.containsKey(member) != true
        }
        assertEquals(emptyList(), dead, "declared moves that name nothing — a registry entry outlived its member")
    }

    @TestFactory
    fun `no tap sends a move outside move`(): List<DynamicTest> = scan.handlers.map { handler ->
        DynamicTest.dynamicTest("${handler.name} (MafiaApp.kt:${handler.line})") {
            val bare = scan.sends.filter { !it.guarded && it.site in handler.range }
            if (bare.isNotEmpty()) {
                fail(bare.joinToString("\n", prefix = "${handler.name} at MafiaApp.kt:${handler.line} ", transform = ::describe))
            }
        }
    }

    @TestFactory
    fun `nothing outside a tap sends a move outside move either`(): List<DynamicTest> {
        val bare = scan.sends.filter { send -> !send.guarded && scan.handlers.none { send.site in it.range } }
        if (bare.isEmpty()) {
            return listOf(DynamicTest.dynamicTest("no effect or callback sends a move outside move") {})
        }
        return bare.map { send ->
            DynamicTest.dynamicTest("MafiaApp.kt:${send.siteLine}") { fail("MafiaApp.kt:${send.siteLine} " + describe(send)) }
        }
    }

    /**
     * **The finish-round tap names the round the screen drew.**
     *
     * Both taps of a double tap are drawn from one frame. The first closes the round; the second
     * lands before the screen redraws, and `VoteController.finishRound` can tell it from a real,
     * empty runoff only by the round the tap carries. The model's half is held by
     * `VoteViewModelTest` (a double tap at a tie leaves the runoff to be voted); this is the
     * caller's half, which no JVM test composes. The round must be a name bound outside the
     * handler to `<model>.ui.round` and passed to the call. A round read inside the lambda, the
     * call's default round or the controller's live round all name whichever round is open when
     * the second tap lands, and it closes the runoff with no hands — and the whole `:app` suite
     * stayed green over the first two of those edits before this check existed.
     */
    @Test
    fun `the finish-round tap names the round the screen drew`() {
        val code = scan.appCode
        val handler = scan.handlers.singleOrNull { it.name == "onFinishRound" }
            ?: fail("MafiaApp.kt has no single `onFinishRound = …` handler — the check looks at nothing")
        val call = Regex("""\b(\w+)\s*\.\s*finishRound\s*\(""").findAll(code).singleOrNull { it.range.first in handler.range }
            ?: fail("onFinishRound at MafiaApp.kt:${handler.line} makes no single `<model>.finishRound(` call — the check looks at nothing")
        val receiver = call.groupValues[1]
        val argument = code.substring(call.range.last + 1, KotlinCode.closing(code, call.range.last)).trim()
        val name = Regex("""^(?:forRound\s*=\s*)?([a-z]\w*)$""").matchEntire(argument)?.groupValues?.get(1)
            ?: fail(
                "onFinishRound at MafiaApp.kt:${handler.line} calls `$receiver.finishRound($argument)`: not a round bound when " +
                    "the screen was drawn, so the second tap of a double tap closes whichever round is open by then",
            )
        val declaration = Regex("""\bval\s+$name\s*=\s*([^\n]*)""").findAll(code).lastOrNull { it.range.first < call.range.first }
            ?: fail("`$name`, passed at MafiaApp.kt:${handler.line}, has no `val $name =` before it")
        val line = KotlinCode.lineOf(code, declaration.range.first)
        assertTrue(
            declaration.range.first !in handler.range,
            "`$name` is bound inside onFinishRound (MafiaApp.kt:$line), so it is read at tap time and not when the screen was drawn",
        )
        assertEquals(
            "$receiver.ui.round",
            declaration.groupValues[1].replace(Regex("""\s+"""), ""),
            "`$name` (MafiaApp.kt:$line) is not the round the screen drew: bind it to `$receiver.ui.round`, read once per composition",
        )
    }

    private fun describe(send: Send): String =
        "sends ${send.door}.${send.member} outside `move`" +
            (if (send.chain.isEmpty()) "" else " through ${send.chain.joinToString(" → ")}") +
            " (the call stands at MafiaApp.kt:${send.line}): ${scan.why(send)} — a refusal there is a crash mid-game, not words on screen"
}

/** One call from `MafiaApp.kt` into a door member — a move or not. */
private data class Call(val door: String, val member: String, val offset: Int)

/** A call into a move: where it stands, where the chain of local functions started, and whether `move` covers it. */
private data class Send(
    val door: String,
    val member: String,
    val line: Int,
    val site: Int,
    val siteLine: Int,
    val chain: List<String>,
    val guarded: Boolean,
)

/** A handler argument, `onX = { … }` or `onX = receiver::member`, with the range of its value. */
private data class Handler(val name: String, val line: Int, val range: IntRange)

private class MoveScan(appFile: File, sources: List<File>, private val declared: Set<String>) {

    // Patterns first: Kotlin initialises properties in declaration order, and the scan below
    // runs during construction.
    private val refusal = Regex("""(?<![\w.])(?:check|require|checkNotNull|requireNotNull|error)\s*\(|\bthrow\b""")
    private val memberCall = Regex("""\b([A-Za-z_]\w*)\s*(?:\?\.|\.)\s*([A-Za-z_]\w*)\s*[({]""")
    private val memberRef = Regex("""\b([A-Za-z_]\w*)\s*::\s*([A-Za-z_]\w*)""")
    private val bareCall = Regex("""(?<![\w.:])([A-Za-z_]\w*)\s*\(""")
    private val localRef = Regex("""(?<![\w)])::\s*([a-z]\w*)""")
    private val holderDecl = Regex("""\bva[rl]\s+(\w+)\s+by\s+remember(?:Saveable)?\b[^\n]*?mutableStateOf<([A-Z]\w*)\?>""")
    private val preserving = Regex("""^\??\.\s*(?:takeIf|takeUnless|also|apply)\b""")
    private val memo = mutableMapOf<String, Boolean>()

    val appCode: String = if (appFile.isFile) KotlinCode.mask(appFile.readText()) else ""

    private val classes: Map<String, ClassModel> by lazy {
        val byName = mutableMapOf<String, ClassModel>()
        sources.forEach { file ->
            val code = KotlinCode.mask(file.readText())
            KotlinCode.classDecl.findAll(code).forEach { m ->
                ClassModel.of(m.groupValues[1], file, code, m)?.let { byName.putIfAbsent(it.name, it) }
            }
        }
        byName
    }

    private val funs: List<KotlinCode.Fun> = KotlinCode.funs(appCode)

    /** Functions declared inside another function's body: followed at every call, never scanned as entries. */
    private val localFuns: Map<String, KotlinCode.Fun> = funs
        .filter { f -> funs.any { g -> g !== f && f.start in g.body } }
        .associateBy { it.name }

    val doors: Map<String, ClassModel> = holderDecl.findAll(appCode)
        .map { it.groupValues[2] }
        .distinct()
        .mapNotNull { type -> classes[type]?.takeIf { it.members.isNotEmpty() }?.let { type to it } }
        .toMap()

    private val decls: List<Decl> = declarations()

    private val guards: List<IntRange> = KotlinCode.blocks(appCode, Regex("""(?<![\w.:])move\s*\{"""))
    private val escapes: List<IntRange> = KotlinCode.blocks(appCode, Regex("""(?<![\w.:])(?:launch|async)\s*\{"""))

    val handlers: List<Handler> = Regex("""(?<![\w.])(on[A-Z]\w*)\s*=(?!=)\s*""").findAll(appCode).mapNotNull { m ->
        val v = m.range.last + 1
        val range = when {
            v < appCode.length && appCode[v] == '{' -> KotlinCode.closing(appCode, v).takeIf { it > 0 }?.let { v..it }
            else -> Regex("""\G\w*::\w+""").find(appCode, v)?.range
        } ?: return@mapNotNull null
        Handler(m.groupValues[1], KotlinCode.lineOf(appCode, m.range.first), range)
    }.toList()

    val calls = mutableListOf<Call>()

    val sends: List<Send> = run {
        val found = mutableListOf<Send>()
        val excluded = localFuns.values.map { it.start..it.body.last }
        scanRegion(appCode.indices, excluded, inherited = false, bodyRange = null, chain = emptyList(), site = null, into = found)
        found
    }

    fun why(send: Send): String = when {
        "${send.door}.${send.member}" in declared -> "declared a move"
        doors.getValue(send.door).members.getValue(send.member).suspend -> "it suspends and writes the archive"
        else -> "its body can refuse"
    }

    private fun isMove(door: String, member: String): Boolean {
        val model = doors[door] ?: return false
        val f = model.members[member] ?: return false
        return f.suspend || "$door.$member" in declared || refuses(model, f, mutableSetOf())
    }

    private fun refuses(model: ClassModel, f: KotlinCode.Fun, seen: MutableSet<String>): Boolean {
        val key = "${model.name}.${f.name}"
        memo[key]?.let { return it }
        if (!seen.add(key)) return false
        val body = KotlinCode.blank(model.code.substring(f.body.first, f.body.last + 1), Regex("""\brunCatching\s*\{"""))
        val result = refusal.containsMatchIn(body) ||
            (memberCall.findAll(body) + memberRef.findAll(body)).any { m -> hop(model, m.groupValues[1], m.groupValues[2], seen) } ||
            bareCall.findAll(body).any { m ->
                m.groupValues[1] != f.name && model.allFuns[m.groupValues[1]]?.let { refuses(model, it, seen) } == true
            }
        memo[key] = result
        return result
    }

    private fun hop(model: ClassModel, receiver: String, member: String, seen: MutableSet<String>): Boolean {
        val target = if (receiver == "this") model else model.fields[receiver]?.let { classes[it] } ?: return false
        val f = target.allFuns[member] ?: return false
        return refuses(target, f, seen)
    }

    private fun scanRegion(
        region: IntRange,
        excluded: List<IntRange>,
        inherited: Boolean,
        bodyRange: IntRange?,
        chain: List<String>,
        site: Int?,
        into: MutableList<Send>,
    ) {
        // A local function nested in the region is scanned at its calls, not where it is declared.
        fun skip(at: Int) = excluded.any { at in it && (bodyRange == null || it.first > bodyRange.first) }
        fun guarded(at: Int): Boolean {
            val inner = (guards.map { it to true } + escapes.map { it to false })
                .filter { (r, _) -> at in r && (bodyRange == null || r.first in bodyRange) }
                .minByOrNull { (r, _) -> r.last - r.first }
            return inner?.second ?: inherited
        }
        val text = appCode
        val memberSites = memberCall.findAll(text).filter { it.range.first in region } +
            memberRef.findAll(text).filter { it.range.first in region }
        for (m in memberSites) {
            val at = m.range.first
            if (skip(at)) continue
            val door = resolve(m.groupValues[1], at) ?: continue
            val member = m.groupValues[2]
            if (doors[door]?.members?.containsKey(member) != true) continue
            calls += Call(door, member, at)
            if (!isMove(door, member)) continue
            val origin = site ?: at
            into += Send(door, member, KotlinCode.lineOf(text, at), origin, KotlinCode.lineOf(text, origin), chain, guarded(at))
        }
        val localSites = bareCall.findAll(text).filter { it.range.first in region } +
            localRef.findAll(text).filter { it.range.first in region }
        for (m in localSites) {
            val at = m.range.first
            if (skip(at)) continue
            val name = m.groupValues[1]
            val f = localFuns[name] ?: continue
            if (name == "move" || name in chain) continue
            if (Regex("""\bfun\s*$""").containsMatchIn(text.substring(maxOf(0, at - 16), at))) continue
            scanRegion(f.body, excluded, guarded(at), f.body, chain + name, site ?: at, into)
        }
    }

    private data class Decl(val offset: Int, val name: String, val type: String?)

    /** The type a name has at [at]: its nearest declaration before it, or `null` if that one is unknown. */
    private fun resolve(name: String, at: Int, among: List<Decl> = decls): String? =
        among.lastOrNull { it.name == name && it.offset < at }?.type

    private fun declarations(): List<Decl> {
        val raw = mutableListOf<Triple<Int, String, (List<Decl>) -> String?>>()
        holderDecl.findAll(appCode).forEach { m -> raw += Triple(m.range.first, m.groupValues[1]) { _ -> m.groupValues[2] } }
        Regex("""\bval\s+(\w+)\s*(?::\s*([A-Z]\w*)\??\s*)?=\s*([^\n]*)""").findAll(appCode).forEach { m ->
            val explicit = m.groupValues[2].ifEmpty { null }
            raw += Triple(m.range.first, m.groupValues[1]) { known -> explicit ?: initializerType(m.groupValues[3], m.range.first, known) }
        }
        Regex("""(?:\?\.|\.)\s*(?:let|also|apply|run|takeIf|takeUnless)\s*\{\s*(\w+)\s*->""").findAll(appCode).forEach { m ->
            raw += Triple(m.range.first, m.groupValues[1]) { known -> receiverType(m.range.first, known) }
        }
        funs.forEach { f ->
            KotlinCode.splitTopLevel(appCode.substring(f.params.first + 1, f.params.last)).forEach { p ->
                Regex("""^\s*(\w+)\s*:\s*([\w.]+)""").find(p)?.let { pm ->
                    raw += Triple(f.params.first, pm.groupValues[1]) { _ -> pm.groupValues[2].substringAfterLast('.') }
                }
            }
        }
        val out = mutableListOf<Decl>()
        raw.sortedBy { it.first }.forEach { (offset, name, type) -> out += Decl(offset, name, type(out)) }
        return out
    }

    private fun initializerType(init: String, at: Int, known: List<Decl>): String? {
        val m = Regex("""^\s*([A-Za-z_]\w*)""").find(init) ?: return null
        val id = m.groupValues[1]
        val rest = init.substring(m.range.last + 1).trimStart()
        return when {
            rest.startsWith("(") && id[0].isUpperCase() -> id.takeIf { it in doors }
            rest.startsWith("(") -> initializerType(rest.substring(1), at, known)
            rest.isEmpty() || rest[0] in ",)" || rest.startsWith("?:") || preserving.containsMatchIn(rest) -> resolve(id, at, known)
            else -> null
        }
    }

    /** The type of what `.let {`/`.also {` is called on: a door constructor, or a name. */
    private fun receiverType(dot: Int, known: List<Decl>): String? {
        var k = dot - 1
        while (k >= 0 && (appCode[k] == '?' || appCode[k].isWhitespace())) k--
        if (k < 0) return null
        if (appCode[k] == ')') {
            val open = KotlinCode.opening(appCode, k).takeIf { it >= 0 } ?: return null
            val id = Regex("""(\w+)\s*$""").find(appCode.substring(0, open))?.groupValues?.get(1) ?: return null
            return id.takeIf { it in doors }
        }
        val id = Regex("""(\w+)$""").find(appCode.substring(0, k + 1))?.groupValues?.get(1) ?: return null
        return resolve(id, dot, known)
    }
}

/** A class of `:app`: its fields' declared types, and its functions declared directly in its body. */
private class ClassModel(
    val name: String,
    val file: File,
    val code: String,
    val fields: Map<String, String>,
    val allFuns: Map<String, KotlinCode.Fun>,
) {
    val members: Map<String, KotlinCode.Fun> = allFuns.filterValues { !it.private }

    companion object {
        private val nextDeclaration = listOf("fun ", "class ", "@", "private ", "internal ", "data ", "sealed ", "object ", "interface ", "enum ")

        fun of(name: String, file: File, code: String, decl: MatchResult): ClassModel? {
            var k = decl.range.last + 1
            var depth = 0
            while (k < code.length) {
                val c = code[k]
                if (c == '(') {
                    depth++
                } else if (c == ')') {
                    depth--
                } else if (c == '{' && depth == 0) {
                    break
                } else if (c == '\n' && depth == 0) {
                    val next = code.substring(k + 1).trimStart()
                    if (nextDeclaration.any { next.startsWith(it) }) return ClassModel(name, file, code, emptyMap(), emptyMap())
                }
                k++
            }
            if (k >= code.length) return null
            val bodyEnd = KotlinCode.closing(code, k).takeIf { it > 0 } ?: return null
            val header = code.substring(decl.range.last + 1, k)
            fun topLevel(at: Int): Boolean {
                var d = 0
                for (i in k + 1 until at) if (code[i] == '{') d++ else if (code[i] == '}') d--
                return d == 0
            }
            val fields = mutableMapOf<String, String>()
            val field = Regex("""\bva[lr]\s+(\w+)\s*:\s*([A-Z]\w*)""")
            field.findAll(header).forEach { fields[it.groupValues[1]] = it.groupValues[2] }
            field.findAll(code, k)
                .filter { it.range.first < bodyEnd && topLevel(it.range.first) }
                .forEach { fields.putIfAbsent(it.groupValues[1], it.groupValues[2]) }
            val funs = KotlinCode.funs(code).filter { it.start in k..bodyEnd && topLevel(it.start) }.associateBy { it.name }
            return ClassModel(name, file, code, fields, funs)
        }
    }
}

/**
 * Just enough of Kotlin's surface to find calls in code and not in its comments or strings.
 * Internal rather than private so a neighbouring source check (`FindingsReproTest`'s sheet
 * half of F1) reads the same masked text instead of a second masker that could drift from it.
 */
internal object KotlinCode {

    data class Fun(val name: String, val start: Int, val params: IntRange, val body: IntRange, val suspend: Boolean, val private: Boolean)

    val classDecl = Regex("""(?m)^[ \t]*(?:(?:public|internal|private|data|open|abstract|inner|value)\s+)*class\s+([A-Z]\w*)""")

    private val funDecl = Regex("""\bfun\s+(?:<[^>]*>\s*)?(?:[A-Za-z_][\w.]*\.)?([A-Za-z_]\w*)\s*\(""")

    /** The text with every comment and every string or char literal blanked to spaces; offsets and lines kept. */
    fun mask(src: String): String {
        val out = src.toCharArray()
        fun blank(from: Int, to: Int) {
            for (k in from until minOf(to, out.size)) if (out[k] != '\n') out[k] = ' '
        }
        var i = 0
        while (i < src.length) {
            when {
                src.startsWith("//", i) -> {
                    val end = src.indexOf('\n', i).let { if (it < 0) src.length else it }
                    blank(i, end)
                    i = end
                }
                src.startsWith("/*", i) -> {
                    var depth = 0
                    var j = i
                    while (j < src.length) {
                        if (src.startsWith("/*", j)) {
                            depth++
                            j += 2
                        } else if (src.startsWith("*/", j)) {
                            depth--
                            j += 2
                            if (depth == 0) break
                        } else {
                            j++
                        }
                    }
                    blank(i, j)
                    i = j
                }
                src.startsWith("\"\"\"", i) -> {
                    var end = src.indexOf("\"\"\"", i + 3).let { if (it < 0) src.length else it }
                    while (end + 3 < src.length && src[end + 3] == '"') end++
                    blank(i + 3, end)
                    i = end + 3
                }
                src[i] == '"' -> {
                    var j = i + 1
                    while (j < src.length && src[j] != '"' && src[j] != '\n') {
                        j = when {
                            src[j] == '\\' -> j + 2
                            src.startsWith("\${", j) -> templateEnd(src, j + 2)
                            else -> j + 1
                        }
                    }
                    blank(i + 1, j)
                    i = j + 1
                }
                src[i] == '\'' -> {
                    var j = i + 1
                    j += if (j < src.length && src[j] == '\\') 2 else 1
                    while (j < src.length && src[j] != '\'' && src[j] != '\n') j++
                    blank(i + 1, j)
                    i = j + 1
                }
                else -> i++
            }
        }
        return String(out)
    }

    private fun templateEnd(src: String, from: Int): Int {
        var depth = 1
        var j = from
        while (j < src.length && depth > 0) {
            when (src[j]) {
                '{' -> depth++
                '}' -> depth--
            }
            j++
        }
        return j
    }

    /** Index of the bracket closing the one at [open] in masked code, or -1. */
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

    /** Index of the `(` opening the `)` at [close] in masked code, or -1. */
    fun opening(code: String, close: Int): Int {
        var depth = 0
        for (k in close downTo 0) {
            if (code[k] == ')') {
                depth++
            } else if (code[k] == '(') {
                depth--
                if (depth == 0) return k
            }
        }
        return -1
    }

    /** The ranges of the `{ … }` blocks that [opener] opens — its match must end on the `{`. */
    fun blocks(code: String, opener: Regex): List<IntRange> = opener.findAll(code).mapNotNull { m ->
        val open = m.range.last
        closing(code, open).takeIf { it > 0 }?.let { open..it }
    }.toList()

    /** [code] with the contents of every block [opener] opens blanked out. */
    fun blank(code: String, opener: Regex): String {
        val out = code.toCharArray()
        blocks(code, opener).forEach { r -> for (k in r) if (out[k] != '\n') out[k] = ' ' }
        return String(out)
    }

    fun lineOf(code: String, offset: Int): Int {
        var line = 1
        for (k in 0 until minOf(offset, code.length)) if (code[k] == '\n') line++
        return line
    }

    fun splitTopLevel(params: String): List<String> {
        val parts = mutableListOf<String>()
        var depth = 0
        var from = 0
        params.forEachIndexed { k, c ->
            when (c) {
                '(', '<', '{', '[' -> depth++
                ')', '>', '}', ']' -> depth--
                ',' -> if (depth == 0) {
                    parts += params.substring(from, k)
                    from = k + 1
                }
            }
        }
        parts += params.substring(from)
        return parts
    }

    /** Every `fun` in masked code: its parameter list and its body, block or expression. */
    fun funs(code: String): List<Fun> = funDecl.findAll(code).mapNotNull { m ->
        val open = m.range.last
        val close = closing(code, open).takeIf { it > 0 } ?: return@mapNotNull null
        var k = close + 1
        while (k < code.length && code[k] != '{' && !isAssignment(code, k)) {
            if (code[k] == '\n' && code.substring(k + 1).trimStart().startsWith("fun ")) return@mapNotNull null
            k++
        }
        if (k >= code.length) return@mapNotNull null
        val body = if (code[k] == '{') {
            k..(closing(code, k).takeIf { it > 0 } ?: return@mapNotNull null)
        } else {
            var from = k + 1
            while (from < code.length && code[from].isWhitespace()) from++
            from..expressionEnd(code, from)
        }
        val lineStart = code.lastIndexOf('\n', m.range.first) + 1
        val modifiers = code.substring(lineStart, m.range.first)
        Fun(
            name = m.groupValues[1],
            start = m.range.first,
            params = open..close,
            body = body,
            suspend = Regex("""\bsuspend\b""").containsMatchIn(modifiers),
            private = Regex("""\bprivate\b""").containsMatchIn(modifiers),
        )
    }.toList()

    private fun isAssignment(code: String, k: Int): Boolean =
        code[k] == '=' && code.getOrNull(k + 1) != '=' && code.getOrNull(k - 1) !in setOf('!', '<', '>', '=')

    private fun expressionEnd(code: String, from: Int): Int {
        var depth = 0
        var k = from
        while (k < code.length) {
            when (code[k]) {
                '(', '{', '[' -> depth++
                ')', '}', ']' -> {
                    if (depth == 0) return k - 1
                    depth--
                }
                '\n' -> if (depth == 0) {
                    var n = k + 1
                    while (n < code.length && code[n].isWhitespace()) n++
                    if (n >= code.length || (code[n] != '.' && code[n] != '?')) return k
                }
            }
            k++
        }
        return code.length - 1
    }
}
