package me.strlnkv.mafia.app.night

import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.common.SeatNames
import me.strlnkv.mafia.data.Gender
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.CheckResult
import me.strlnkv.mafia.engine.Death
import me.strlnkv.mafia.engine.DeathCause
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.NightOutcome
import me.strlnkv.mafia.engine.PlayerState
import me.strlnkv.mafia.engine.RevealedInfo
import me.strlnkv.mafia.engine.Seat
import me.strlnkv.mafia.engine.SeatNo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * **«Вслух» и «Себе» — разные правды, и делит их этот тест.**
 *
 * Над разделителем стоит счёт и готовая фраза; роли и причины смерти уходят под него.
 * Пока строка «Лена · мирная · выстрел: Мафия» стояла под заголовком, вёрстка сама
 * предлагала произнести её целиком — тест держит границу, которую глазом не видно.
 */
class NightAloudTest {

    private val players = listOf(
        PlayerState(SeatNo(1), "Лена", roleId = BuiltInRoles.CIVILIAN, alive = false),
        PlayerState(SeatNo(2), "Глеб", roleId = BuiltInRoles.MAFIA, alive = false),
        PlayerState(SeatNo(3), "Eve", roleId = BuiltInRoles.CIVILIAN, alive = false),
        PlayerState(SeatNo(4), "Кирилл", roleId = BuiltInRoles.SHERIFF),
        PlayerState(SeatNo(5), "Аня", roleId = BuiltInRoles.DOCTOR),
    )

    private val names = SeatNames.of(
        players.map { Seat(it.seat, it.name) },
        unnamedTemplate = AppSourceTree.russianString("common_seat_unnamed"),
    )
    private val words = testNightWords()

    private val genders = mapOf(
        SeatNo(1) to Gender.FEMALE,
        SeatNo(2) to Gender.MALE,
        SeatNo(4) to Gender.MALE,
        SeatNo(5) to Gender.FEMALE,
        // Место 3 — гость вечера: рода у него нет и взяться неоткуда.
    )

    private fun aloud(vararg dead: Int, checks: List<CheckResult> = emptyList()) = nightAloud(
        NightOutcome(
            deaths = dead.map { Death(SeatNo(it), DeathCause.NIGHT_ATTACK) },
            checks = checks,
            blocked = emptySet(),
            absorbed = emptyList(),
            immortalitySpent = emptySet(),
            voteProtected = emptySet(),
        ),
        players.map { if (it.seat.value in dead) it else it.copy(alive = true) },
        names,
        genders,
        words,
    )

    /**
     * **Тихая ночь — это ночь без смертей, а не ночь без событий.** Прежнее условие
     * смотрело на пустой разбор, и ночь с проверками, но без выстрелов, оставалась
     * вообще без заголовка — при том что столу говорят ровно то же самое.
     */
    @Test
    fun `ночь с проверками и без смертей всё равно называется тихой`() {
        val quiet = aloud(checks = listOf(CheckResult(SeatNo(4), SeatNo(2), RevealedInfo.OfFaction(Faction.BLACK))))

        assertEquals("Эта ночь прошла тихо", quiet.headline)
        assertEquals("Ночью город никого не потерял.", quiet.phrase)
        assertEquals("погибших 0 · живых 5", quiet.counts)
    }

    @Test
    fun `на одной смерти заголовок — это имя, согласованное с погибшим`() {
        assertEquals("Погибла Лена", aloud(1).headline)
        assertEquals("Погиб Глеб", aloud(2).headline)
    }

    /**
     * Гость. Рода нет — фраза меняет подлежащее, а не замолкает: глагол согласуется
     * с ночью, имя уходит в винительный.
     *
     * Прежде здесь стояло одно имя, и на телефоне владельца это выглядело так: «РАЗБОР
     * НОЧИ · НОЧЬ 2», под ним крупно «Leo», под ним счёт — заголовок, который сообщает
     * ровно ноль, рядом с соседней ночью, говорящей «Погиб Ростислав».
     */
    @Test
    fun `род не спрошен — заголовок говорит о ночи, а не о погибшем`() {
        val line = aloud(3)

        assertEquals("Ночь забрала Eve", line.headline)
        assertEquals("погибших 1 · живых 4", line.counts)
    }

    /**
     * Прозвище и рода нет — винительного у прозвища не бывает, и падежная связка уступает
     * назывной: тот же приём, каким обходятся все остальные фразы приложения.
     */
    @Test
    fun `у прозвища без рода заголовок уходит в назывную связку`() {
        val nicknamed = SeatNames.of(
            players.map { Seat(it.seat, it.name, nickname = if (it.seat == SeatNo(3)) "Шум" else "") },
            unnamedTemplate = AppSourceTree.russianString("common_seat_unnamed"),
        )
        val line = nightAloud(
            NightOutcome(
                deaths = listOf(Death(SeatNo(3), DeathCause.NIGHT_ATTACK)),
                checks = emptyList(),
                blocked = emptySet(),
                absorbed = emptyList(),
                immortalitySpent = emptySet(),
                voteProtected = emptySet(),
            ),
            players,
            nicknamed,
            genders,
            words,
        )

        assertEquals("Ночь забрала: Шум", line.headline)
    }

    @Test
    fun `с двух смертей заголовок переходит на счёт прописью`() {
        assertEquals("Погибли двое", aloud(1, 2).headline)
        assertEquals("Погибли трое", aloud(1, 2, 3).headline)
    }

    /**
     * Подлежащее «город» единственное — и потому глагол не меняется ни при каком числе
     * погибших и не требует их рода. Одно решение закрывает обе дыры ([[how-the-words-are-chosen#A phrase that needs data the application may lack is rewritten]]).
     */
    @Test
    fun `глагол фразы не меняется ни при каком числе погибших`() {
        val phrases = listOf(aloud().phrase, aloud(1).phrase, aloud(1, 2).phrase, aloud(1, 2, 3).phrase)

        assertTrue(phrases.all { "город" in it && "потерял" in it }, "подлежащее и глагол обязаны быть одни: $phrases")
        assertEquals(
            listOf(
                "Ночью город никого не потерял.",
                "Ночью город потерял Лену.",
                "Ночью город потерял Лену и Глеба.",
                "Ночью город потерял Лену, Глеба и Eve.",
            ),
            phrases,
        )
    }

    /**
     * Нерусское имя не склоняется вовсе — это забота правила падежа, а не фразы.
     * «Город потерял Eve» — нормальная фраза; «Evea» не бывает ни в каком падеже.
     */
    @Test
    fun `имя не на кириллице во фразе не склоняется`() {
        assertEquals("Ночью город потерял Eve.", aloud(3).phrase)
    }

    /**
     * **Главная граница экрана.** Всё, что стоит над разделителем, ведущий читает вслух,
     * поэтому роли и причины смерти туда попадать не имеют права ни в каком виде.
     */
    @Test
    fun `над разделителем нет ни ролей, ни причин смерти`() {
        val spoken = aloud(1, 2).let { listOf(it.headline, it.counts, it.phrase) }
        val forbidden = listOf("Мирная", "Мирный", "Мафия", "выстрел", "убит", "проверк")

        for (word in forbidden) {
            assertFalse(
                spoken.any { word in it },
                "«$word» стоит над разделителем — вёрстка предложит произнести это вслух: $spoken",
            )
        }
    }

    /** Порядок и во фразе, и в счёте один — по номеру места, как отдаёт движок. */
    @Test
    fun `порядок имён во фразе не зависит от порядка в исходе`() {
        assertEquals(aloud(1, 2).phrase, aloud(2, 1).phrase)
    }
}
