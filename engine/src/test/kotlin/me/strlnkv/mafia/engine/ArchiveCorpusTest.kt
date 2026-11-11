package me.strlnkv.mafia.engine

import java.io.File
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * **Записанные партии сворачиваются в то же самое, во что сворачивались вчера.**
 *
 * Ни один из прочих слоёв этого не видит. Тест правил проверяет правило и меняется вместе
 * с ним. Перебор играет партии **сегодняшним** движком, и если свёртка поедет, он поедет
 * вместе с ней и останется зелёным. Партия из архива ведущего так не умеет: она записана
 * раз и навсегда, и правильный ответ на неё известен заранее.
 *
 * Поэтому здесь лежат замороженные ленты событий и **ожидаемый итог словами**: кто жив,
 * кто как погиб, чем кончилось. Диff при поломке читается по-человечески — «место 4 было
 * мёртвым, стало живым», а не как разница двух блобов.
 *
 * Корпус пополняется, а не переписывается. Если правка **должна** изменить исход старой
 * партии — это разговор, а не правка ожидаемого файла: у ведущего в архиве лежат вечера,
 * и они обязаны читаться так же, как читались.
 *
 * Пересобрать ожидаемое (только осознанно): `./gradlew :engine:record -Prerecord=<seed>`
 * (несколько зёрен — через запятую).
 *
 * That rewrites `fuzz-<seed>.txt` from the tape already on disk and never touches the tape.
 * The test itself has no way to write an expectation, so a check that went red because the
 * meaning of an old recording changed cannot come back green having proved nothing. A
 * re-recording is therefore its own commit, whose message says what changed and why the old
 * reading was wrong.
 */
class ArchiveCorpusTest {

    @Test
    fun `корпус не пуст и читается целиком`() {
        assertTrue(archives.isNotEmpty(), "корпус пуст — проверка смотрит в пустоту")
        for (file in archives) {
            val events = EventCodec.decode(file.readText())
            assertTrue(events.isNotEmpty(), "${file.name}: лента пуста")
        }
    }

    @Test
    fun `каждая записанная партия сворачивается в тот же итог`() {
        for (file in archives) {
            val game = Game.from(EventCodec.decode(file.readText()))
            val actual = summary(game)
            val expected = File(file.parentFile, file.nameWithoutExtension + ".txt")

            assertTrue(
                expected.isFile,
                "${file.name}: нет ожидаемого итога — запиши его: ./gradlew :engine:record -Prerecord=${file.nameWithoutExtension.removePrefix("fuzz-")}",
            )
            assertEquals(
                expected.readText().trim(),
                actual.trim(),
                "${file.name}: записанная партия сворачивается иначе, чем сворачивалась",
            )
        }
    }

    /**
     * **Партия переживает круг «записать — прочитать» и остаётся собой.**
     *
     * Отдельно от свёртки: сюда попадает всё, что кодек мог потерять молча, — новое поле
     * без умолчания, переименованный вариант, забытый `encodeDefaults`.
     */
    @Test
    fun `корпус переживает перезапись`() {
        for (file in archives) {
            val events = EventCodec.decode(file.readText())
            assertEquals(events, EventCodec.decode(EventCodec.encode(events)), "${file.name}: круг записи потерял событие")
        }
    }

    private val archives: List<File> by lazy {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null && !File(dir, CORPUS).isDirectory) dir = dir.parentFile
        val root = File(dir ?: File("."), CORPUS)
        assertTrue(root.isDirectory, "не найден корпус $CORPUS")
        root.listFiles { f -> f.extension == "json" }?.sortedBy { it.name } ?: emptyList()
    }

    private companion object {
        const val CORPUS = "engine/src/test/resources/corpus"
    }
}

/**
 * Итог партии словами. Формат нарочно человеческий: файл ожидаемого читают глазами,
 * когда он вдруг разошёлся, и «SeatNo(value=4)» в этот момент помогает мало.
 *
 * File-scope rather than a class member, so both the test and `record`'s `main()` below
 * call the one function instead of two copies drifting apart.
 */
private fun summary(game: Game): String = buildString {
    val state = game.state
    appendLine("фаза: ${state.phase}")
    appendLine("итог: ${game.winState()}")
    game.ending()?.let { appendLine("исход: победа ${it.winner}, причина ${it.cause}, на ${it.at}") }
    appendLine("места:")
    state.players.sortedBy { it.seat.value }.forEach { p ->
        val role = p.roleId?.value ?: "без роли"
        val death = p.death?.let { "мёртв, ${it.cause}" } ?: "жив"
        appendLine("  ${p.seat.value}: $role — $death")
    }
    appendLine("событий: ${game.events.size}")
}

/**
 * Пополнить корпус: сыграть партии сегодняшним движком и записать их лентами.
 *
 * Запускается руками (`./gradlew :engine:record`), не тестом: корпус — это то, что уже
 * записано, и пополнять его каждой сборкой значит потерять смысл слоя.
 *
 * Refuses to overwrite a recording that already exists: the corpus exists because it does
 * not move with the engine, and a schema bump would silently replace old-schema evidence
 * with tapes the current engine wrote — `summary()` above reports phase, outcome, seats
 * and event count, none of which would change on a schema-version bump alone. Growth is
 * adding a seed to the list below, not rewriting what is already there.
 */
fun main(args: Array<String>) {
    // Путь ищется вверх от рабочего каталога: у `JavaExec` он — каталог модуля, а не
    // корень репозитория, и относительный путь однажды уже записал корпус не туда.
    var dir: File? = File(".").absoluteFile
    while (dir != null && !File(dir, "settings.gradle.kts").isFile) dir = dir.parentFile
    val root = File(dir ?: File("."), "engine/src/test/resources/corpus").apply { mkdirs() }
    val catalog = RoleCatalog.builtIn()

    // `-Prerecord=<seed>[,<seed>]`: переписать ожидаемый итог по ленте, что уже лежит в корпусе.
    // Ленту это не трогает; нужно, когда старое прочтение партии было неверным, и это
    // отдельный коммит с объяснением, что изменилось и почему.
    if (args.isNotEmpty()) {
        for (seed in args.flatMap { it.split(",") }.filter { it.isNotBlank() }) {
            val json = File(root, "fuzz-$seed.json")
            require(json.isFile) { "нет записанной партии fuzz-$seed.json — нечего пересобирать" }
            File(root, "fuzz-$seed.txt").writeText(summary(Game.from(EventCodec.decode(json.readText()))))
            println("ожидаемое fuzz-$seed.txt переписано по ленте fuzz-$seed.json")
        }
        return
    }

    // Партии из перебора: разные столы, разные исходы, воспроизводимые по зерну.
    for (seed in listOf(3, 17, 42, 101, 777)) {
        val random = Random(seed)
        val playerCount = random.nextInt(6, 16)
        val roster = RosterSuggester.suggest(playerCount)
        val roles = roster.flatMap { (id, n) -> List(n) { id } }.shuffled(random)
        val game = Game(catalog)
        game.start(
            config = TableConfig(roster, raiseAllOnTie = random.nextBoolean()),
            seats = roles.mapIndexed { i, _ -> Seat(SeatNo(i + 1), "И${i + 1}") },
            roles = roster.keys.map { catalog.role(it) },
        )
        game.assignRoles(roles.mapIndexed { i, r -> SeatNo(i + 1) to r }.toMap())

        var guard = 0
        while (game.winState() == WinState.Continue && guard++ < 200) {
            when (game.state.phase) {
                is Phase.Night -> game.commitNight(
                    NightPlanner.plan(game.state, catalog).mapNotNull { step ->
                        val actor = step.actorSeats.random(random)
                        val targets = NightPlanner.allowedTargets(game.state, catalog, step, actor)
                        if (targets.isEmpty()) null
                        else NightAction(actor, step.roleId, step.abilityIndex, targets.random(random))
                    },
                )
                is Phase.Day -> {
                    val alive = game.state.alivePlayers.map { it.seat }
                    val victim = alive.random(random)
                    game.commitVote(listOf(VoteRound(listOf(victim), mapOf(victim to alive.size))))
                }
                else -> break
            }
        }
        val json = File(root, "fuzz-$seed.json")
        if (json.isFile) {
            // The corpus exists because it does not move with the engine: the tree holds
            // tapes at schema version 3 while the engine writes 4, and that gap is exactly
            // what this layer checks. Overwriting would replace that evidence with tapes
            // the current engine wrote, and `summary()` reports phase, outcome, seats and
            // event count — none of which would move on a schema bump, so the replacement
            // would be silent.
            println("skipped fuzz-$seed.json: already recorded; the corpus grows by a new seed, not by overwriting")
            continue
        }
        json.writeText(EventCodec.encode(game.events))
        File(root, "fuzz-$seed.txt").writeText(summary(game))
        println("записана fuzz-$seed.json: ${game.events.size} событий, ${game.winState()}")
    }
}
