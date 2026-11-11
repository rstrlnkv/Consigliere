package me.strlnkv.mafia.app

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Два запрета, которые легко нарушить и невозможно заметить на глаз: их не видно ни в диффе
 * одного файла, ни на экране телефона. Оба про то, где живут правила.
 *
 * Проверяется исходный текст, а не байт-код: запрет сформулирован про импорт, а импорт —
 * свойство текста. `import`, оставшийся без единого употребления, компилятор выкинет, и
 * проверка по классам его не увидела бы — а именно он и есть первый шаг к тому, ради чего
 * запрет введён.
 */
class ArchitectureTest {

    /**
     * Типы движка, в которых лежат сами правила: кто умер ночью, кого увёл город, кто победил,
     * кого будят. Всё остальное в `me.strlnkv.mafia.engine` — данные, и их читают свободно.
     */
    private val ruleTypes = listOf("NightResolver", "VoteResolver", "WinChecker", "NightPlanner")

    /**
     * Who may call the rules directly. The list is finite and lives here, not in memory:
     * the next place must become a deliberate decision rather than an accident, and this
     * test forces it to be named.
     *
     * - `GameSession.kt` — фасад партии для экранов; спрашивает `NightPlanner`, кого будить.
     * - `VoteController.kt` — голосование идёт кругами, и решение о перестрелке принимается
     *   между ними, задолго до единственного `commitVote` в конце. Иначе контроллеру пришлось
     *   бы повторить правила круга у себя — ровно то, ради чего запрет и введён.
     * - `NightViewModel.kt` — та же причина, что и у контроллера: шериф обязан увидеть результат
     *   проверки на своём шаге мастера, а ночь сводится одним `commitNight` только на доске.
     *   Модель не переписывает правило показа, она спрашивает его у `NightResolver`.
     * - `DealViewModel.kt` — ручной режим и есть ночь знакомства: роли записываются в том
     *   порядке, в каком фракции просыпаются, и порядок этот спрашивается у `NightPlanner`
     *   (`introOrder`), а не считается заново. Копия сортировки здесь разошлась бы с мастером
     *   ночи молча — ведущий записывал бы роли в одном порядке, а будил в другом.
     *
     * `NightDraft.kt` в списке нет и быть не должно: он собирает выбор ведущего и не считает
     * ничего до «Закончить ночь» — резолвер ему не нужен вовсе.
     */
    private val mayTouchTheRules = mapOf(
        "me/strlnkv/mafia/app/GameSession.kt" to "фасад партии: он и есть дверь экранов к движку",
        "me/strlnkv/mafia/app/vote/VoteController.kt" to "круг дня ведёт `VoteResolver`, а не экран",
        "me/strlnkv/mafia/app/night/NightViewModel.kt" to "шаги ночи планирует `NightPlanner`, а не мастер",
        "me/strlnkv/mafia/app/deal/DealViewModel.kt" to "роли раздаёт `RoleDealer`",
        // Доска **предсказывает** сведение: показывает, что движок посчитает, если
        // закончить ночь сейчас. Считает это тот же `NightResolver`, которым ночь и сведётся
        // по «Закончить ночь». Свой расчёт на его месте был бы вторым изложением правил ночи
        // — расходящимся с первым ровно в тот день, когда правила поправят.
        "me/strlnkv/mafia/app/night/NightBoard.kt" to "предсказание сведения тем же резолвером, которым ночь сведётся",
    )

    /** Пакеты экранов: они говорят с репозиториями из `:data`, а не с базой под ними. */
    private val screenPackages = listOf("night", "vote", "setup", "archive", "stats")

    /**
     * Корень исходников ищется вверх от рабочего каталога: Gradle запускает тесты модуля
     * из `app/`, а путь в [SOURCE_PATH] отсчитывается от корня репозитория.
     *
     * Не нашли — остаётся заведомо несуществующий путь, и падает первая проверка, которая
     * ровно про это. Бросать здесь нельзя: исключение в инициализаторе поля уронило бы все
     * проверки разом, и по красному было бы не понять, дело в архитектуре или в поиске файлов.
     */
    private val sourceRoot: File = AppSourceTree.root(SOURCE_PATH)

    private val sources: List<File> = AppSourceTree.files(SOURCE_PATH)

    /**
     * Тест, не нашедший исходников, зелен по той же причине, по какой зелен тест без
     * утверждений. Пусть падает.
     */
    @Test
    fun `the test is actually looking at the sources`() {
        assertTrue(sourceRoot.isDirectory, "не найден $SOURCE_PATH — тест смотрит в пустоту из ${System.getProperty("user.dir")}")
        assertTrue(sources.size >= 20, "в $SOURCE_PATH нашлось всего ${sources.size} файлов — так не бывает")
        assertTrue(
            sources.any { it.name == "MafiaApp.kt" },
            "среди найденных файлов нет MafiaApp.kt — тест смотрит не туда",
        )
    }

    @Test
    fun `screens talk to repositories, not to the database`() {
        val offenders = sources
            .filter { file -> screenPackages.any { "/app/$it/" in file.path.replace(File.separatorChar, '/') } }
            .filter { file -> file.readLines().any { it.trimStart().startsWith("import androidx.room") } }
            .map { it.name }

        assertEquals(
            emptyList(),
            offenders,
            "Room не поднимается выше `:data`: экраны знают репозиторий, а не таблицу под ним. " +
                "Нарушители: $offenders",
        )
    }

    /**
     * Запрещается не обращение к резолверу, а переписывание правил в экране. Composable,
     * который сам считает лидеров голосования или сам решает, кто умер ночью, — ровно тот
     * дефект, ради которого запрет вводился, и начинается он с этого импорта.
     *
     * Поэтому у `*Screen.kt` запрет полный: не «через сессию», а вовсе. Экрану правила
     * приносят готовыми — `WinState` в `GameOverScreen`, исход круга в `VoteScreen`,
     * разбор ночи в `NightSummaryScreen`.
     */
    @Test
    fun `no composable screen touches the rules`() {
        val offenders = sources
            .filter { it.name.endsWith("Screen.kt") }
            .mapNotNull { file ->
                val touched = ruleTypes.filter { rule -> file.readText().touches(rule) }
                if (touched.isEmpty()) null else "${file.name}: $touched"
            }

        assertEquals(
            emptyList(),
            offenders,
            "Экран, знающий резолвер, рано или поздно посчитает правило сам. Нарушители: $offenders",
        )
    }

    @Test
    fun `only the places named here reach for the rules`() {
        val offenders = sources
            .filter { it.relativeToModule() !in mayTouchTheRules.keys }
            .mapNotNull { file ->
                val touched = ruleTypes.filter { rule -> file.readText().touches(rule) }
                if (touched.isEmpty()) null else "${file.relativeToModule()}: $touched"
            }

        assertEquals(
            emptyList(),
            offenders,
            "Появилось новое место, зовущее правила движка напрямую. Это не запрещено — но это " +
                "решение, а не случайность: разберись, делегирует оно правило или переписывает, " +
                "и назови файл в `mayTouchTheRules` вместе с причиной. Нарушители: $offenders",
        )
    }

    /**
     * Список разрешённых обязан оставаться списком тех, кто правда обращается к правилам.
     * Файл, попавший в него по недосмотру, ничего не запрещает и тихо разрешает лишнее —
     * так в нём уже однажды оказался `NightDraft.kt`, который резолвер не зовёт вовсе,
     * пока настоящий `NightViewModel.kt` в списке не значился.
     */
    @Test
    fun `every place named here really does reach for the rules`() {
        val idle = mayTouchTheRules.keys.sorted().filter { path ->
            val file = sources.firstOrNull { it.relativeToModule() == path }
                ?: return@filter true
            ruleTypes.none { rule -> file.readText().touches(rule) }
        }

        assertEquals(
            emptyList(),
            idle,
            "В `mayTouchTheRules` записаны файлы, которые правил не трогают (или которых уже нет). " +
                "Разрешение, ничего не разрешающее, — это будущая дыра: $idle",
        )
    }

    /**
     * Kotlin умеет дотянуться до типа двумя способами: импортом и полным именем. Проверять
     * только импорт значит оставить вторую дверь открытой. Упоминание имени в KDoc — не
     * обращение: там оно стоит без пакета, и `«NightDraft` никогда не зовёт `NightResolver`»
     * не должно ронять тест.
     */
    private fun String.touches(rule: String): Boolean {
        val imported = lineSequence().any { it.trimStart() == "import $ENGINE_PACKAGE.$rule" }
        val qualified = "$ENGINE_PACKAGE.$rule" in lineSequence()
            .filterNot { it.trimStart().startsWith("import ") }
            .joinToString("\n")
        return imported || qualified
    }

    /**
     * Путь от корня модуля, а не имя файла: два `GameSession.kt` в разных пакетах — два
     * разных файла, и переезд перечисленного файла обязан покраснеть, а не пройти молча
     * под тем же именем.
     */
    private fun File.relativeToModule(): String =
        relativeTo(sourceRoot).path.replace(File.separatorChar, '/')

    private companion object {
        const val SOURCE_PATH = "app/src/main/kotlin"
        const val ENGINE_PACKAGE = "me.strlnkv.mafia.engine"
        const val COMMON = "app/src/main/kotlin/me/strlnkv/mafia/app/common"
    }


    /**
     * **Порядок мест обещан движком, и экран его не переписывает.**
     *
     * `GameState.players` приходит по номерам мест: `Game.start` этого требует, свёртка
     * порядок сохраняет. Сортировка на экране — второе место, где записано одно правило,
     * и разойтись эти два могут только молча.
     *
     * Так и было: четыре экрана сортировали на каждой перерисовке, а доска ночи успела
     * прочитать список **обоими способами разом** — ширину колонки номеров по
     * несортированному, строки по сортированному. Сходилось это лишь потому, что ширина
     * берётся максимумом.
     */
    @Test
    fun `screens do not re-sort what the engine already ordered`() {
        val guilty = AppSourceTree.files()
            .filter { Regex("players\\s*\\n?\\s*\\.?sortedBy \\{ it\\.seat").containsMatchIn(it.readText()) }
            .map { it.toRelativeString(AppSourceTree.root()) }

        assertEquals(
            emptyList(),
            guilty,
            "здесь снова сортируют места, уже пришедшие по порядку: $guilty. " +
                "Правило живёт в `Game.start`; вторая его запись переживёт первую и соврёт",
        )
    }
    // ── Слои пакетов ────────────────────────────────────────────────────────────

    /**
     * **Общий код не знает ни одного экрана.**
     *
     * `common` — то, чем пользуются все; экран — то, что пользуется. Стрелка в обратную
     * сторону означает, что «общее» на самом деле принадлежит одному экрану, а остальные
     * берут его взаймы.
     *
     * Так и было, дважды: `SeatNames` звал склонение имени из клуба, а разбор способностей —
     * слово о фракции из ночи. Оба слова общие, и в клубе с ночью они оказались потому, что
     * клуб и ночь попросили первыми.
     */
    @Test
    fun `common knows no screen`() {
        val guilty = AppSourceTree.files("$COMMON")
            .flatMap { file ->
                Regex("""^import me\.strlnkv\.mafia\.app\.(\w+)\.""", RegexOption.MULTILINE)
                    .findAll(file.readText())
                    .map { it.groupValues[1] }
                    .filter { it !in setOf("common", "theme") }
                    .map { "${file.name} → $it" }
            }
            .distinct()

        assertEquals(
            emptyList(),
            guilty,
            "общий код импортирует экран: $guilty. Значит это не общий код, а чужой",
        )
    }

    /**
     * **Два экрана не держатся друг за друга.**
     *
     * Кольцо между пакетами значит, что ни один из двух нельзя прочитать, понять или
     * перенести без другого. Заводятся кольца не замыслом, а словами: слово живёт там, где
     * его написали первым, и второй экран берёт его взаймы, а первый через месяц берёт
     * взаймы у второго.
     *
     * Так собралось сразу несколько колец — на числительных, на роде игрока, на доле
     * в процентах, на мерах ленты фаз и на слове отмены. Ни одно из них не было решением;
     * каждое было тем, что «уже написано вон там».
     */
    @Test
    fun `no two screen packages hold on to each other`() {
        val edges = mutableMapOf<String, MutableSet<String>>()
        for (file in AppSourceTree.files()) {
            val own = file.parentFile?.name?.takeIf { it != "app" } ?: "root"
            Regex("""^import me\.strlnkv\.mafia\.app\.(\w+)\.""", RegexOption.MULTILINE)
                .findAll(file.readText())
                .map { it.groupValues[1] }
                .filter { it != own }
                .forEach { edges.getOrPut(own) { mutableSetOf() }.add(it) }
        }

        val rings = edges.keys.flatMap { a ->
            edges[a].orEmpty().mapNotNull { b -> if (a in edges[b].orEmpty()) listOf(a, b).sorted() else null }
        }.distinct().map { it.joinToString(" ↔ ") }.filterNot { it in allowedRings }

        assertEquals(
            emptyList(),
            rings,
            "экраны снова держатся друг за друга: $rings. Разорвать кольцо — значит " +
                "положить общее слово в общее место, а не одолжить его у соседа",
        )
    }

    /**
     * Кольцо, которое разорвать нельзя переносом слова, — с причиной, а не с разрешением.
     *
     * Карточка партии показывает разбор ночи целиком (`buildSections`), а доска ночи
     * называет фазу дня словарём карточки (`voteDayPhase`). Это не общее слово, а два
     * готовых куска экрана, которые каждый показывает у себя; развязывается такое переносом
     * самого разбора в общее, а это уже не переименование, а решение о том, чей он.
     */
    private val allowedRings = setOf("archive ↔ night")

}
