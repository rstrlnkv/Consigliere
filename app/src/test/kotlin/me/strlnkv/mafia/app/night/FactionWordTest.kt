package me.strlnkv.mafia.app.night

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppStrings
import me.strlnkv.mafia.app.common.SeatNames
import me.strlnkv.mafia.app.common.factionVerdict
import me.strlnkv.mafia.data.Gender
import me.strlnkv.mafia.engine.Actor
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.CheckResult
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.NightOutcome
import me.strlnkv.mafia.engine.NightStep
import me.strlnkv.mafia.engine.PlayerState
import me.strlnkv.mafia.engine.RevealedInfo
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.Seat
import me.strlnkv.mafia.engine.SeatNo

/**
 * **У одного факта одно имя, и это имя — не цвет** (§8).
 *
 * Фракция игрока называется в трёх местах: слот ответа на мастере ночи, разбор ночи
 * и карточка партии. Ветка разработки оставила в первом вывод («Мафия», «Мафии нет»),
 * а в двух остальных цвет («Чёрный», «Красный»), рассудив, что довод про десять смотрящих
 * к приватному экрану не применяется. Довод верен, а решение нет, и спор решается
 * арифметикой: **цветовой словарь не покрывает предметную область.** У нейтрала цвета нет
 * вовсе — на его месте и в старом наборе стоял вывод. «Мафия / Мафии нет / Нейтрал»
 * отвечает на один вопрос тремя ответами; «Чёрный / Красный / Нейтрал» смешивает два цвета
 * и один вывод.
 *
 * Проверяются три разных утверждения, и ни одно не заменяет другие: словарь один на все
 * места, через него проходят все три ответа, и второго словаря в исходниках нет.
 */
class FactionWordTest {

    private val catalog = RoleCatalog.builtIn()

    // Task 19, Stage 3: nightCopy needs AbilityWords and NightWords, neither of which has a
    // Context — read from values-ru/strings.xml by key, the same shape ClubRecordTest already
    // draws.
    private val words = testNightWords()

    private fun nightCopy(prompt: NightPrompt, catalog: RoleCatalog, gameId: String, night: Int) =
        nightCopy(prompt, catalog, gameId, night, testAbilityWords(), words)

    private val players = listOf(
        PlayerState(SeatNo(1), "Аня", roleId = BuiltInRoles.SHERIFF),
        PlayerState(SeatNo(2), "Боря", roleId = BuiltInRoles.MAFIA),
    )

    private val names = SeatNames.of(players.map { Seat(it.seat, it.name) })

    /** Слот ответа мастера ночи: шериф выбрал цель, движок вернул фракцию. */
    private fun answerSlot(revealed: RevealedInfo): String {
        val prompt = NightPrompt.Individual(
            step = NightStep(BuiltInRoles.SHERIFF, abilityIndex = 0, Actor.SOLO, listOf(SeatNo(1))),
            roleName = catalog.role(BuiltInRoles.SHERIFF).name,
            actorSeat = SeatNo(1),
            position = 1,
            total = 1,
            allowedTargets = listOf(SeatNo(2)),
            chosen = SeatNo(2),
            checkResult = revealed,
        )
        val copy = nightCopy(prompt, catalog, gameId = "тест", night = 1)
        return checkNotNull(checkAnswer(prompt, copy, catalog, words)) { "на шаге проверки ответу быть" }.text
    }

    /**
     * Строка разбора — она же строка карточки партии: обе читают `buildSections`, вторая
     * копия этих строк разошлась бы с первой молча (см. KDoc `NightBreakdown`).
     */
    private fun breakdownLine(revealed: RevealedInfo): String {
        val outcome = NightOutcome(
            deaths = emptyList(),
            checks = listOf(CheckResult(SeatNo(1), SeatNo(2), revealed)),
            blocked = emptySet(),
            absorbed = emptyList(),
            immortalitySpent = emptySet(),
            voteProtected = emptySet(),
        )
        // Род шерифа известен — тест про словарь ответа, а не про конструкцию фразы,
        // и назывная форма только мешала бы читать, что именно проверяется.
        return buildSections(
            outcome, actions = emptyList(), players, catalog, names, mapOf(SeatNo(1) to Gender.MALE), words,
        )
            .first { it.title == "Проверки" }
            .lines
            .single()
    }

    /**
     * **Все три ответа фракции идут одним словарём, и во всех трёх местах он один.**
     *
     * Проверяется совпадение с [factionVerdict], а не буквальные строки: тест, повторяющий
     * «Мафии нет» третьим списком, был бы четвёртой копией словаря — ровно того, против чего
     * он написан. Буквальные слова стоят один раз, в `CheckAnswerTest`.
     */
    @Test
    fun `слот ответа, разбор и карточка партии говорят одним словарём`() {
        for (faction in Faction.entries) {
            val revealed = RevealedInfo.OfFaction(faction)
            val verdict = factionVerdict(faction)

            assertEquals(verdict, checkVerdict(revealed, catalog, words), "словарь ответа разошёлся сам с собой")
            assertEquals(verdict, answerSlot(revealed), "слот ответа завёл свои слова про $faction")
            assertEquals(
                "Sheriff проверил Борю: $verdict",
                breakdownLine(revealed),
                "разбор и карточка партии называют $faction не тем же словом, что мастер ночи",
            )
        }
    }

    /**
     * **Точная роль в словарь не входит.** `Reveals.EXACT_ROLE` называет роль по имени
     * и цвета не касается вовсе — переводить там нечего, и подмешивать туда вывод про мафию
     * значило бы ответить не на тот вопрос.
     */
    @Test
    fun `проверка на точную роль остаётся именем роли`() {
        val role = catalog.role(BuiltInRoles.DON)
        val revealed = RevealedInfo.OfRole(role.id)

        assertEquals(role.name, checkVerdict(revealed, catalog, words))
        assertEquals(role.name, answerSlot(revealed))
        assertEquals("Sheriff проверил Борю: ${role.name}", breakdownLine(revealed))
    }

    /**
     * **Ни одна строка приложения не называет цвет фракции.**
     *
     * Ловится именно то слово, которым отвечали на вопрос «кто он», — цвет в единственном
     * числе о человеке: «Чёрный», «Красный» и их падежи. Проверка идёт по исходному тексту,
     * потому что вернуть цвет в разбор стоит одной строки и не ломает ничего другого.
     *
     * **Комментарии сняты до разбора** — этим занимается `AppStrings`, и это не оптимизация:
     * объяснение «раньше тут говорили „Чёрный“» обязано пережить проверку, иначе она учит
     * не объяснять, а молчать. Один такой промах проект уже оплатил.
     *
     * Множественное число — «Чёрные», «Красные» — остаётся и остаётся сознательно: там цвет
     * называет **группу ролей**, а не фракцию игрока. Заголовок фазы в ленте, группировка
     * состава в редакторе стола и коллективная реплика отвечают на другой вопрос, и довод
     * про непокрытую область к ним не относится: у группы нейтралов имя есть, а «Мафией»
     * колонку чёрных не назвать — мафия там одна из пяти ролей.
     */
    @Test
    fun `ни одна строка приложения не называет цвет фракции`() {
        assertTrue(AppStrings.sourcesFound, "исходники :app не найдены — проверять нечего")

        // Списком форм, а не регулярным выражением: `\b` в Java опирается на `\w`, а кириллица
        // в него по умолчанию не входит — граница слова сработала бы не там, где кажется.
        val colourNames = listOf("чёрный", "черный", "красный").flatMap { stem ->
            val base = stem.dropLast(2)
            listOf(stem) + listOf("ого", "ому", "ым", "ом").map { base + it }
        }
        val named = AppStrings.russian.filter { string ->
            colourNames.any { string.text.contains(it, ignoreCase = true) }
        }

        assertEquals(
            emptyList(),
            named,
            "фракция игрока названа цветом: у одного факта одно имя, и это «Мафия», " +
                "«Мафии нет» или «Нейтрал» (§8)",
        )
    }

    /**
     * **Второго словаря в исходниках нет.**
     *
     * Совпадение трёх мест выше держится ровно до тех пор, пока слова написаны в одном месте:
     * стоит кому-нибудь набрать «Мафии нет» второй раз, и тесты выше останутся зелёными ещё
     * одну правку. Ответ «Мафии нет» произносит только словарь, и написан он один раз.
     *
     * «Мафия» и «Нейтрал» тем же способом не считаются: первое — ещё и имя приложения
     * на главном экране и имя группы, которая ходит ночью, второе — фракция роли в редакторе.
     * Это не копии словаря, а другие слова, совпавшие буквами.
     */
    @Test
    fun `словарь написан один раз`() {
        assertTrue(AppStrings.sourcesFound, "исходники :app не найдены — проверять нечего")

        val written = AppStrings.all.filter { it.text == factionVerdict(Faction.RED) }

        assertEquals(
            1,
            written.size,
            "ответ проверки написан не в одном месте, а в ${written.size}: $written",
        )
        assertEquals(
            "FactionText.kt",
            written.single().file,
            "словарь живёт в общем словаре фракций, а не в словах ночи: спрашивают его ночь, " +
                "список ролей и разбор способностей, и двое из троих — не ночь",
        )
    }
}
