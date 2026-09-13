package me.strlnkv.mafia.app.settings

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.io.File
import me.strlnkv.mafia.app.BuildConfig
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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
     * Task 19, Stage 3: `aboutFigures` no longer carries its own Russian literals — it takes
     * them from the caller ([AboutFigureWords]), the same shape `ArchiveWords`/`StatsWords`
     * already draw. Expected values come from `values-ru/` by key rather than a
     * second, hand-typed copy of the word, so a resource-only wording change cannot leave
     * this test green over a discarded expectation.
     *
     * Task 19, Stage 4, part B: [AboutFigureWords.roleWord] is read a category at a time from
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
        // система, внутри одной активности его нет вовсе (`MOTION_SPEC.md` §10).
        assertTrue("onClick = onAbout" in settings, "строка «О приложении» никуда не ведёт")
        assertTrue(
            "AboutActivity::class.java" in settingsActivity,
            "строка «О приложении» не открывает свою активность",
        )
        assertTrue("AboutScreen(" in aboutActivity, "активность есть, а экрана за ней нет")
        // Смотрим код, а не текст: слово `BackHandler` стоит в объяснении обеих активностей
        // именно затем, чтобы его туда не завели, — и запрет ловил бы сам себя.
        assertTrue(
            "BackHandler" !in codeOnly(aboutActivity) && "BackHandler" !in codeOnly(settingsActivity),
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
     * **Имя версии сверяется числом, номер сборки — устройством.** Имя редакция назначает
     * решением, и его можно закрепить; номер сборки — число коммитов в истории на момент
     * конфигурации (решение владельца: так же, как в Helm), и записать его сюда значило бы
     * снова хранить то, что должно только считаться. Поэтому проверяется не значение,
     * а то, что оно приходит из `git rev-list --count HEAD`, а не из литерала и не из файла
     * в дереве.
     */
    @Test
    fun `версия плиты совпадает со сборкой`() {
        assertEquals("0.2.0", BuildConfig.VERSION_NAME, "версия сборки разошлась с проверенной")
        assertTrue(BuildConfig.VERSION_CODE > 0, "номер сборки должен быть положительным")

        // `codeOnly` — the same filter `строка настроек ведёт в заведённый экран` above already
        // applies — because the raw text once let a comment quoting the call
        // (`app/build.gradle.kts:58,97`) satisfy this very assertion: a mutation that replaced
        // the whole counting block with a literal `12345` still left one of the two commented
        // echoes of `commandLine("git", "rev-list", "--count", "HEAD")` standing, and this test
        // stayed green while `versionCode` became a hand-written number. Anchored on the call
        // only, prose can no longer stand in for the code it describes.
        val gradle = codeOnly(AppSourceTree.file("app/build.gradle.kts").readText())
        assertTrue("versionCode = buildNumber" in gradle, "номер сборки снова вписан числом")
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
        // `run { ... }` block must end on `rawCount.toInt()`, and `rawCount` itself must be read
        // from `rawCountExec`, the exec the literal `commandLine` above belongs to.
        assertTrue(
            "val rawCount = rawCountExec.standardOutput.asText.get().trim()" in gradle,
            "rawCount is no longer read from the exec's own standard output — a hand-written " +
                "figure beside an untouched, unused exec block would otherwise satisfy every " +
                "other check here",
        )
        assertTrue(
            buildNumberBody(gradle).trim().endsWith("rawCount.toInt()"),
            "buildNumber's own run { ... } block no longer resolves to rawCount.toInt() as its " +
                "final expression — a literal answer computed beside a still-standing exec block " +
                "and returned in its place would otherwise leave every check above green while " +
                "versionCode stopped coming from git",
        )
        assertFalse(
            AppSourceTree.file("app/build-number.txt").isFile,
            "файл-счётчик вернулся: он пачкает дерево на каждой сборке ровно так же, как раньше",
        )
    }

    /**
     * The text between the braces of `val buildNumber: Int = run { ... }` in [gradle], found by
     * brace balance rather than by reading to the next blank line — the block nests nine more
     * pairs of its own. Anchoring on this exact declaration, and requiring its own last
     * expression to be `rawCount.toInt()`, is what ties the value `versionCode` reads to the
     * exec above it rather than to a hand-written figure sitting the same distance from an
     * untouched, unused exec block.
     */
    private fun buildNumberBody(gradle: String): String {
        val marker = "val buildNumber: Int = run"
        val start = gradle.indexOf(marker)
        require(start >= 0) { "`$marker` not found in app/build.gradle.kts" }
        val braceStart = gradle.indexOf('{', start)
        var depth = 0
        for (i in braceStart until gradle.length) {
            when (gradle[i]) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return gradle.substring(braceStart + 1, i)
                }
            }
        }
        error("unmatched brace for `$marker` in app/build.gradle.kts")
    }

    /** Исходник без комментариев: замки смотрят на код, а не на объяснения к нему. */
    private fun codeOnly(source: String): String = source
        .replace(Regex("""/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL), " ")
        .replace(Regex("""//.*"""), " ")
}