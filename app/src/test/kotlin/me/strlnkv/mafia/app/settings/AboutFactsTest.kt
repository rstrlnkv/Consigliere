package me.strlnkv.mafia.app.settings

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.io.File
import me.strlnkv.mafia.app.BuildConfig
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.app.theme.TypeMetrics

/**
 * Плита «О приложении»: что в ней написано и встаёт ли она в экран.
 *
 * Числа плиты — те, которые приложение про себя знает: имя версии, номер сборки и размер
 * каталога ролей. Проверяется здесь не выбор (он назван в `AboutFacts`), а два его следствия:
 * пустое место вместо непрочитанного числа и ширина, которую эта плита требует.
 */
class AboutFactsTest {

    /**
     * `aboutFigures` no longer carries its own Russian literals — it takes
     * them from the caller ([AboutFigureWords]), the same shape `ArchiveWords`/`StatsWords`
     * already draw. Expected values come from `values-ru/` by key rather than a
     * second, hand-typed copy of the word, so a resource-only wording change cannot leave
     * this test green over a discarded expectation.
     *
     * [AboutFigureWords.roleWord] is read a category at a time from
     * a `<plurals>` element ([AppSourceTree.russianPlural]) rather than as three fixed
     * strings — [AppSourceTree.russianQuantity] picks the category for a given count the same
     * way the platform's own rule does.
     */
    private val words = AboutFigureWords(
        version = AppSourceTree.russianString("settings_about_figure_version"),
        build = AppSourceTree.russianString("settings_about_figure_build"),
        roleWord = { n -> AppSourceTree.russianPlural("settings_about_figure_role", AppSourceTree.russianQuantity(n)) },
    )

    /** The three named categories, for constructing expectations below — [roleOne]/[roleFew]/
     * [roleMany] name the exact ru form a given count reads, the same words the production
     * code's [AboutFigureWords.roleWord] resolves through [AppSourceTree.russianQuantity]. */
    private val roleOne = AppSourceTree.russianPlural("settings_about_figure_role", "one")
    private val roleFew = AppSourceTree.russianPlural("settings_about_figure_role", "few")
    private val roleMany = AppSourceTree.russianPlural("settings_about_figure_role", "many")

    @Test
    fun `плита называет версию, сборку и каталог`() {
        val figures = aboutFigures(version = "0.2.0", build = 2, roles = 21, words = words)

        assertEquals(listOf("0.2.0", "2", "21"), figures.map { it.value })
        assertEquals("020A2", aboutFigures("0.2.0", 2, 21, words, "020A2")[1].value)
        assertEquals(listOf(words.version, words.build, roleOne), figures.map { it.caption }, "21 role, not the many-form")

        // **The caption agrees with the count.** A fixed label held up exactly until the
        // catalogue the app has today: twenty-one roles read the wrong Russian plural category
        // on screen. The mistake is visible at a glance and cheaper than the rule the app
        // already has written — the same `<plurals>` resource [words.roleWord] reads above.
        val expected = mapOf(
            0 to roleMany, 1 to roleOne, 2 to roleFew, 4 to roleFew, 5 to roleMany,
            11 to roleMany, 21 to roleOne, 22 to roleFew, 101 to roleOne, 111 to roleMany,
        )
        for ((n, caption) in expected) {
            assertEquals(caption, aboutFigures("0.2.0", 2, n, words).last().caption, "подпись при $n")
        }
    }

    /**
     * Каталог читается с диска, и до первого ответа число неизвестно. Пусто — не ноль:
     * ноль означал бы, что играть нечем, а встроенных ролей двадцать одна.
     */
    @Test
    fun `непрочитанный каталог оставляет место пустым, а подпись на месте`() {
        val figures = aboutFigures(version = "0.2.0", build = 2, roles = null, words = words)

        assertEquals("", figures.last().value)
        // Родительное множественное — та форма, которая ни с чем не спорит, пока числа нет.
        assertEquals(roleMany, figures.last().caption, "caption stays put: the slot must not move")
    }

    @Test
    fun `ряд считает и зазоры, и поля`() {
        assertTrue(rowFits(listOf(40.dp, 40.dp), gap = 10.dp, padding = 5.dp, available = 100.dp))
        assertFalse(
            rowFits(listOf(40.dp, 41.dp), gap = 10.dp, padding = 5.dp, available = 100.dp),
            "один dp сверх ширины — это уже не влезло",
        )
        assertTrue(rowFits(emptyList(), gap = 10.dp, padding = 5.dp, available = 0.dp))
    }

    /** Сегодняшняя версия на самом узком телефоне встаёт в ряд с запасом. */
    @Test
    fun `три числа встают в ряд`() {
        assertTrue(
            fits("0.2.0", roles = "21", fontScale = 1f),
            "плита требует ${plateWidth("0.2.0", "21", 1f)} при доступных $NARROW",
        )
    }

    /**
     * Два случая, в которых ряд не встаёт, — и каждый из них рабочий, а не выдуманный край.
     *
     * Первый: крупный системный шрифт. Второй: имя версии длиннее сегодняшнего — так
     * называются сборки в соседнем проекте владельца («0.7.2-dev.35»), и заводится такое имя
     * правкой одной строки в `build.gradle.kts`, а не переделкой экрана.
     *
     * Ровно поэтому ряд умеет рассыпаться в столбец: обрезать версию нельзя, за ней сюда
     * и приходят.
     */
    @Test
    fun `на крупном шрифте и на длинной версии ряд рассыпается`() {
        assertFalse(
            fits("0.2.0", roles = "21", fontScale = 2f),
            "на двойном шрифте плита требует ${plateWidth("0.2.0", "21", 2f)} при доступных $NARROW",
        )
        assertFalse(
            fits("0.11.10-dev.35", roles = "21", fontScale = 1f),
            "с длинным именем версии плита требует ${plateWidth("0.11.10-dev.35", "21", 1f)}",
        )
    }

    /**
     * Строка настроек ведёт в экран, а экран заведён. Именно эта пара и проверяется:
     * до сих пор строки не было ровно потому, что вести её было некуда, и стрелка в никуда
     * в этом проекте отдельно названа дефектом.
     */
    @Test
    fun `строка настроек ведёт в заведённый экран`() {
        val settings = File(sourceRoot, "settings/SettingsScreen.kt").readText()
        val settingsActivity = File(sourceRoot, "settings/SettingsActivity.kt").readText()
        val aboutActivity = File(sourceRoot, "settings/AboutActivity.kt").readText()

        // «О приложении» — отдельная активность: переход между активностями рисует
        // система, внутри одной активности его нет вовсе.
        assertTrue("onClick = onAbout" in settings, "строка «О приложении» никуда не ведёт")
        assertTrue(
            "AboutActivity::class.java" in settingsActivity,
            "строка «О приложении» не открывает свою активность",
        )
        assertTrue("AboutScreen(" in aboutActivity, "активность есть, а экрана за ней нет")
        // Смотрим код, а не текст: слово `BackHandler` стоит в объяснении обеих активностей
        // именно затем, чтобы его туда не завели, — и запрет ловил бы сам себя.
        assertTrue(
            "BackHandler" !in AppSourceTree.stripComments(aboutActivity) &&
                "BackHandler" !in AppSourceTree.stripComments(settingsActivity),
            "справочной активности завели обработчик «назад» — он глушит системную анимацию возврата",
        )
    }

    // ── Замер ────────────────────────────────────────────────────────────────────

    /**
     * Самый узкий экран, на котором приложение живёт: 360 dp ширины минус поля экрана
     * по 24 с каждой стороны.
     */
    private val NARROW: Dp = 360.dp - 24.dp * 2

    private fun cells(version: String, roles: String, fontScale: Float): List<Dp> =
        aboutFigures(version, build = 2, roles = roles.toInt(), words = words).map { figure ->
            maxOf(
                TypeMetrics.width(figure.value, MafiaType.count, fontScale),
                TypeMetrics.width(figure.caption, MafiaType.label, fontScale),
            )
        }

    private fun plateWidth(version: String, roles: String, fontScale: Float): Dp {
        val parts = cells(version, roles, fontScale)
        return parts.fold(0.dp) { sum, part -> sum + part } +
            AboutPlate.GAP * (parts.size - 1) + AboutPlate.PAD * 2
    }

    private fun fits(version: String, roles: String, fontScale: Float): Boolean =
        rowFits(cells(version, roles, fontScale), AboutPlate.GAP, AboutPlate.PAD, NARROW)

    private val sourceRoot: File = AppSourceTree.root(SOURCE_PATH)

    private companion object {
        const val SOURCE_PATH = "app/src/main/kotlin/me/strlnkv/mafia/app"
    }

    /**
     * **Версия в приложении — та же, что в сборке.**
     *
     * Пока номер стоял на месте, сорок шесть коммитов уехали на телефон под одной строкой:
     * система показывала «обновлено», приложение — прежнюю версию, и отличить свежую сборку
     * от вчерашней было нечем. Владелец так и сказал: «у меня ничего не изменилось».
     *
     * The version comes from the build script. The build number comes from Git history.
     */
    @Test
    fun `версия плиты совпадает со сборкой`() {
        assertTrue(BuildConfig.VERSION_CODE > 0, "номер сборки должен быть положительным")

        // `AppSourceTree.codeText` — the same instrument `строка настроек ведёт в заведённый
        // экран` above already reaches for through `stripComments` — because the raw text once
        // let a comment quoting the call (`app/build.gradle.kts:115,185`) satisfy this very
        // assertion: a mutation that replaced the whole counting block with a literal `12345`
        // still left one of the two commented echoes of
        // `commandLine("git", "rev-list", "--count", "HEAD")` standing, and this test stayed
        // green while `versionCode` became a hand-written number. Anchored on the call only,
        // prose can no longer stand in for the code it describes. This used to be a second,
        // naive regex filter of its own (`codeOnly`) — a `{`/`}` or a `//` sitting inside a
        // string in the block fooled it in ways `stripComments`'s character scan does not, so
        // the two dialects of one step are merged onto the one that actually understands a
        // string.
        val gradle = AppSourceTree.codeText("app/build.gradle.kts")
        val version = assertNotNull(
            Regex("""(?m)^val appVersion = "([^"]+)"$""").find(gradle),
            "The build script must declare appVersion",
        ).groupValues[1]
        assertEquals(version, BuildConfig.VERSION_NAME)
        val pattern = gradle.substringAfter("require(Regex(\"\"\"", "")
            .substringBefore("\"\"\").matches(appVersion)", "")
        assertTrue(pattern.isNotEmpty(), "Could not read the version validator")
        val versionValidator = Regex(pattern)
        assertTrue(versionValidator.matches(version), version)
        assertTrue(versionValidator.matches("0.0.0"))
        for (invalid in listOf("01.2.3", "1.02.3", "1.2.03", "1.2", "1.2.3-dev.1", "1.2.3+4")) {
            assertFalse(versionValidator.matches(invalid), invalid)
        }
        val projection = gradle.substringAfter("val packageBuildNumber = ").substringBefore("\nandroid {")
        assertTrue("versionCode = packageBuildNumber" in gradle)
        assertTrue("providers.environmentVariable(\"ANDROID_BUILD_RESERVATION\")" in projection)
        assertTrue("commandLine(\"git\", \"rev-parse\", \"HEAD\")" in projection)
        assertTrue("listOf(\"me.strlnkv.mafia\", distributionChannel, appVersion, source, buildNumber.toString())" in projection)
        assertTrue("code in buildNumber..2_100_000_000" in projection)
        assertTrue("} ?: buildNumber" in projection)
        assertTrue("consigliere-\$appVersion-\$packageBuildNumber-\$variant.apk" in gradle)
        assertTrue(
            """commandLine("git", "rev-list", "--count", "HEAD")""" in gradle,
            "the count is no longer taken through this exact literal call — the anchor that lets " +
                "a reader confirm the number still comes from git and not from a hand-written " +
                "figure; a lawful rewrite of the same call, even through the listOf(...) form " +
                "the git() helper itself uses, has to keep this literal present too",
        )
        // Presence of the two anchors above is not enough on its own: an exec block left
        // standing beside a literal `buildNumber` computed next to it — the shape a patch
        // written "so it builds on a machine without git" takes — keeps both green while
        // `versionCode` stops coming from git at all. These two close the loop from the value
        // `versionCode` actually reads back to the exec's own standard output: `buildNumber`'s
        // `run { ... }` block must end on `rawCount.toInt()` — read straight or through a bare
        // name the block itself assigns that exact call to, the shape a lawful extraction into a
        // named `val` takes — and `rawCount` itself must be read from `rawCountExec`, the exec
        // the literal `commandLine` above belongs to.
        val rawCountDecl = Regex(
            """val\s+(\w+)\s*=\s*rawCountExec\.standardOutput\.asText\.get\(\)\.trim\(\)""",
        ).find(gradle)
        assertTrue(
            rawCountDecl != null,
            "rawCount is no longer read from the exec's own standard output — a hand-written " +
                "figure beside an untouched, unused exec block would otherwise satisfy every " +
                "other check here",
        )
        assertEquals(
            "rawCount",
            rawCountDecl!!.groupValues[1],
            "the value read from rawCountExec's own standard output has been renamed to " +
                "`${rawCountDecl.groupValues[1]}` — a rename is what happened here, not a number " +
                "that stopped coming from git; teach this test the new name if the rename stands",
        )
        assertTrue(
            endsOnRawCountToInt(gradle),
            "buildNumber's own run { ... } block no longer resolves to rawCount.toInt(), directly " +
                "or through a bare name it assigns that exact call to, as its final expression — " +
                "a literal answer computed beside a still-standing exec block and returned in its " +
                "place would otherwise leave every check above green while versionCode stopped " +
                "coming from git",
        )
        assertFalse(
            AppSourceTree.file("app/build-number.txt").isFile,
            "файл-счётчик вернулся: он пачкает дерево на каждой сборке ровно так же, как раньше",
        )
    }

    /**
     * The text between the braces of `val buildNumber: Int = run { ... }` in [gradle], found by
     * brace balance rather than by reading to the next blank line — the block nests nine more
     * pairs of its own. The balance itself runs over [AppSourceTree.stripComments] a second time,
     * with `blankLiterals = true`: [gradle] is already comment-free, but a `{`, a `}` or a `//`
     * sitting inside a string in the block is still real text there, and counting braces straight
     * over it once threw the balance off by one, or let a URL's own `//` blank out to the block's
     * closing brace. The two texts share every offset — blanking a literal's content changes no
     * character to a newline and drops none — so the matching close brace found in the blanked
     * copy is sliced out of [gradle] itself, keeping every string the caller above still needs to
     * read intact.
     */
    private fun buildNumberBody(gradle: String): String {
        val marker = "val buildNumber: Int = run"
        val start = gradle.indexOf(marker)
        require(start >= 0) { "`$marker` not found in app/build.gradle.kts" }
        val braceSafe = AppSourceTree.stripComments(gradle, blankLiterals = true)
        val braceStart = braceSafe.indexOf('{', start)
        var depth = 0
        for (i in braceStart until braceSafe.length) {
            when (braceSafe[i]) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return gradle.substring(braceStart + 1, i)
                }
            }
        }
        error("unmatched brace for `$marker` in app/build.gradle.kts")
    }

    /**
     * `body`'s own final expression, lines joined with no space of their own — a method call
     * moved to its own line (`rawCount\n    .toInt()`) carries no space in front of its `.`
     * either, and comparing that shape against one written on a single line must not fail on
     * whitespace alone. A continuation line is found by starting from the end and walking
     * backward while the line above still opens with a leading `.`, which is the one shape a
     * split call actually takes; anything else stands as one line already.
     */
    private fun finalExpression(body: String): String {
        val lines = body.trimEnd().lines()
        var start = lines.size - 1
        while (start > 0 && lines[start].trim().startsWith(".")) start--
        return lines.subList(start, lines.size).joinToString("") { it.trim() }
    }

    /**
     * True when `buildNumber`'s own block ends on `rawCount.toInt()` itself, or on a bare name
     * the same block assigns exactly that call to — the shape a lawful extraction into a named
     * `val`, returned on its own line at the end, takes. Anything else — a literal computed
     * beside the exec and returned in its place — is refused.
     */
    private fun endsOnRawCountToInt(gradle: String): Boolean {
        val body = buildNumberBody(gradle)
        val expr = finalExpression(body)
        if (expr == "rawCount.toInt()") return true
        if (!Regex("^[A-Za-z_][A-Za-z0-9_]*$").matches(expr)) return false
        val decl = Regex("""(?:val|var)\s+${Regex.escape(expr)}\s*=\s*rawCount\s*\.\s*toInt\s*\(\s*\)""")
        return decl.containsMatchIn(body)
    }
}
