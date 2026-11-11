package me.strlnkv.mafia.app.night

import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.common.SeatNames
import me.strlnkv.mafia.app.common.testFactionWords
import me.strlnkv.mafia.data.Gender
import me.strlnkv.mafia.engine.AttackAbsorbed
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.CheckResult
import me.strlnkv.mafia.engine.Death
import me.strlnkv.mafia.engine.DeathCause
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.NightAction
import me.strlnkv.mafia.engine.NightOutcome
import me.strlnkv.mafia.engine.PlayerState
import me.strlnkv.mafia.engine.RevealedInfo
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.Seat
import me.strlnkv.mafia.engine.SeatNo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * **Род в разборе, и главное — что происходит там, где его не спрашивали.**
 *
 * Пока глаголы стояли литералами в мужском роде, экран врал вслух на первом же женском
 * имени: «Ясновидящая проверил Лену». Мужская форма «на всякий случай» лечит половину
 * стола и ломает вторую, поэтому правило проекта другое: **нет данных — меняется
 * предложение, а не слово** ([[how-the-words-are-chosen#A phrase that needs data the application may lack is rewritten]]). Проверяется здесь именно оно, а не то, что женская
 * форма где-то появилась.
 *
 * `Gender?` с `null` — рабочее состояние, а не пропуск: у гостя карточки в клубе нет
 * вовсе, а у игрока, заведённого до появления поля, род не спрошен и взяться ему неоткуда.
 */
class NightGenderTest {

    private val catalog = RoleCatalog.builtIn()

    private val players = listOf(
        PlayerState(SeatNo(1), "Лена", roleId = BuiltInRoles.SEER),
        PlayerState(SeatNo(2), "Глеб", roleId = BuiltInRoles.SEER),
        PlayerState(SeatNo(3), "Eve", roleId = BuiltInRoles.SEER),
        PlayerState(SeatNo(4), "Кирилл", roleId = BuiltInRoles.CIVILIAN),
        PlayerState(SeatNo(5), "Аня", roleId = BuiltInRoles.CIVILIAN),
        PlayerState(SeatNo(6), "Ира", roleId = BuiltInRoles.THIEF),
        PlayerState(SeatNo(7), "Олег", roleId = BuiltInRoles.LAWYER),
        PlayerState(SeatNo(8), "Марк", roleId = BuiltInRoles.BODYGUARD),
    )

    private val names = SeatNames.of(
        players.map { Seat(it.seat, it.name) },
        unnamedTemplate = AppSourceTree.russianString("common_seat_unnamed"),
    )
    private val words = testNightWords()
    private val factionWords = testFactionWords()

    private val genders = mapOf(
        SeatNo(1) to Gender.FEMALE,
        SeatNo(2) to Gender.MALE,
        SeatNo(4) to Gender.MALE,
        SeatNo(5) to Gender.FEMALE,
        SeatNo(6) to Gender.FEMALE,
        SeatNo(8) to Gender.MALE,
        // Мест 3 и 7 тут нет намеренно: это гости вечера, и рода у них нет.
    )

    private fun outcome(
        deaths: List<Death> = emptyList(),
        checks: List<CheckResult> = emptyList(),
        blocked: Set<SeatNo> = emptySet(),
        absorbed: List<AttackAbsorbed> = emptyList(),
        voteProtected: Set<SeatNo> = emptySet(),
    ) = NightOutcome(
        deaths = deaths,
        checks = checks,
        blocked = blocked,
        absorbed = absorbed,
        immortalitySpent = emptySet(),
        voteProtected = voteProtected,
    )

    private fun lines(outcome: NightOutcome, actions: List<NightAction> = emptyList(), title: String) =
        buildSections(outcome, actions, players, catalog, names, genders, words, factionWords)
            .first { it.title == title }
            .lines

    private fun checkBy(seat: Int) = lines(
        outcome(checks = listOf(CheckResult(SeatNo(seat), SeatNo(4), RevealedInfo.OfFaction(Faction.BLACK)))),
        title = "Проверки",
    ).single()

    @Test
    fun `у женщины и роль, и глагол в женском роде`() {
        assertEquals("Seer проверила Кирилла: Мафия", checkBy(1))
    }

    @Test
    fun `у мужчины обе формы мужские`() {
        assertEquals("Seer проверил Кирилла: Мафия", checkBy(2))
    }

    /**
     * Гость. Глагола прошедшего времени без рода в русском не бывает вовсе, поэтому
     * строка меняет конструкцию: отглагольное существительное и цель в именительном
     * падеже. Родительного («проверка Кирилла») тут быть не может — у имени всего две
     * формы, и «проверка Лену» собралось бы на первом же женском имени.
     */
    @Test
    fun `род не спрошен — фраза становится назывной, а не мужской`() {
        val line = checkBy(3)

        assertEquals("Seer, проверка — Кирилл: Мафия", line)
        assertFalse("проверил" in line, "мужская форма «на всякий случай» — это и есть запрещённое: $line")
        assertFalse("проверила" in line, "женскую форму гостю тоже не выдумывают: $line")
    }

    /** Ответ проверки от конструкции не зависит: словарь один на все три формы ([[how-the-words-are-chosen#One fact has one name, and a verdict is not a colour]]). */
    @Test
    fun `ответ проверки один и тот же во всех трёх формах`() {
        for (seat in listOf(1, 2, 3)) {
            assertTrue(checkBy(seat).endsWith(": Мафия"), "вывод проверки не зависит от рода: ${checkBy(seat)}")
        }
    }

    @Test
    fun `защита, блокировка и прикрытие согласуются так же`() {
        val block = lines(
            outcome(blocked = setOf(SeatNo(4))),
            actions = listOf(NightAction(SeatNo(6), BuiltInRoles.THIEF, abilityIndex = 0, target = SeatNo(4))),
            title = "Блокировки",
        ).single()
        val absorbed = lines(
            outcome(absorbed = listOf(AttackAbsorbed(target = SeatNo(4), by = SeatNo(8)))),
            title = "Поглощённые атаки",
        ).single()
        val protectedFromVote = lines(
            outcome(voteProtected = setOf(SeatNo(4))),
            actions = listOf(NightAction(SeatNo(7), BuiltInRoles.LAWYER, abilityIndex = 0, target = SeatNo(4))),
            title = "Защита от изгнания",
        ).single()

        assertEquals("Thief блокировала Кирилла", block)
        assertEquals("Bodyguard закрыл Кирилла", absorbed)
        // Хвост «на завтра» у назывной формы стоит при существительном, а не при имени:
        // «прикрытие на завтра — Кирилл», а не «прикрытие — Кирилл на завтра».
        assertEquals("Lawyer, прикрытие на завтра — Кирилл", protectedFromVote)
    }

    /**
     * Автора заявки в исходе нет — значит нет и рода. Строка уходит в ту же назывную
     * конструкцию сама, без отдельной ветки на этот случай.
     */
    @Test
    fun `неизвестный автор блокировки — та же назывная строка`() {
        val line = lines(outcome(blocked = setOf(SeatNo(4))), title = "Блокировки").single()

        assertEquals("Кто-то, блокировка — Кирилл", line)
    }

    /**
     * Роль погибшего — это «Себе» ([[what-the-room-decides#The truth on the screen and the truth said aloud differ]]), и она согласуется с человеком ([[how-the-words-are-chosen#The name of a role agrees with the player]]): прилагательные
     * по природе роли («мирный», «ясновидящий») меняются вслед за игроком, а «Шериф»
     * и «Доктор» не меняются никогда, потому что второй формы у них нет.
     */
    @Test
    fun `роль погибшего согласуется с погибшим`() {
        val dead = lines(
            outcome(deaths = listOf(Death(SeatNo(5), DeathCause.NIGHT_ATTACK), Death(SeatNo(4), DeathCause.NIGHT_ATTACK))),
            actions = listOf(
                NightAction(SeatNo(2), BuiltInRoles.MAFIA, abilityIndex = 0, target = SeatNo(5)),
                NightAction(SeatNo(2), BuiltInRoles.MAFIA, abilityIndex = 0, target = SeatNo(4)),
            ),
            title = "Погибшие",
        )

        // Порядок — по номеру места, а не по порядку в исходе.
        assertEquals(
            listOf("Кирилл · Civilian · выстрел: Мафия", "Аня · Civilian · выстрел: Мафия"),
            dead,
        )
    }

    /** Род, которого не спрашивали, оставляет роль как она названа в редакторе. */
    @Test
    fun `у гостя роль стоит в том виде, в каком она заведена`() {
        val dead = lines(
            outcome(deaths = listOf(Death(SeatNo(3), DeathCause.NIGHT_ATTACK))),
            title = "Погибшие",
        ).single()

        assertEquals("Eve · Seer", dead)
    }
}
