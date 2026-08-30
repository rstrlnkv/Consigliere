package me.strlnkv.mafia.app.night

import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.Death
import me.strlnkv.mafia.engine.DeathCause
import me.strlnkv.mafia.engine.NightAction
import me.strlnkv.mafia.engine.NightOutcome
import me.strlnkv.mafia.engine.PlayerState
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.RoleId
import me.strlnkv.mafia.engine.SeatNo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Разбор ночи ведущий читает вслух. Пока строка про погибшего бралась из `Death.by`,
 * коллективный выстрел получал имя одного из стрелявших — того, кого движок выбрал
 * тайбрейком, — и стол слышал номер места, которого никто не называл. Стрелявшего
 * теперь определяет способность из заявок: фракция названа фракцией, одиночка — ролью.
 */
class NightSummaryTest {

    private val catalog = RoleCatalog.builtIn()

    private fun attack(seat: Int, role: RoleId, target: Int) =
        NightAction(SeatNo(seat), role, abilityIndex = 0, target = SeatNo(target))

    private fun quietOutcome(deaths: List<Death>) = NightOutcome(
        deaths = deaths,
        checks = emptyList(),
        blocked = emptySet(),
        absorbed = emptyList(),
        immortalitySpent = emptySet(),
        voteProtected = emptySet(),
    )

    private fun deathLine(
        outcome: NightOutcome,
        actions: List<NightAction>,
        players: List<PlayerState>,
    ): String = buildSections(outcome, actions, players, catalog)
        .first { it.title == "Погибшие" }
        .lines
        .single()

    /** Все числа строки — чтобы поймать номер места, который в разбор попадать не должен. */
    private fun numbersIn(line: String): List<String> =
        Regex("\\d+").findAll(line).map { it.value }.toList()

    @Test
    fun `a kill by three mafiosi is credited to the mafia, with no seat number`() {
        val players = listOf(
            PlayerState(SeatNo(1), "Аня", roleId = BuiltInRoles.DON),
            PlayerState(SeatNo(2), "Боря", roleId = BuiltInRoles.MAFIA),
            PlayerState(SeatNo(3), "Вова", roleId = BuiltInRoles.GODFATHER),
            PlayerState(SeatNo(4), "Гена", roleId = BuiltInRoles.CIVILIAN),
            PlayerState(SeatNo(5), "Дима", roleId = BuiltInRoles.CIVILIAN),
        )
        val actions = listOf(
            attack(1, BuiltInRoles.DON, target = 5),
            attack(2, BuiltInRoles.MAFIA, target = 5),
            attack(3, BuiltInRoles.GODFATHER, target = 5),
        )
        val line = deathLine(quietOutcome(listOf(Death(SeatNo(5), DeathCause.NIGHT_ATTACK))), actions, players)

        assertTrue(line.contains("Мафия"), "стрелял коллективный шаг — его и надо назвать: $line")
        assertEquals(
            listOf("5"),
            numbersIn(line),
            "в строке допустим только номер погибшего: стрелявших было трое, называть одного нечестно — $line",
        )
    }

    @Test
    fun `a kill by the maniac names the role`() {
        val players = listOf(
            PlayerState(SeatNo(1), "Аня", roleId = BuiltInRoles.MANIAC),
            PlayerState(SeatNo(2), "Боря", roleId = BuiltInRoles.CIVILIAN),
        )
        val actions = listOf(attack(1, BuiltInRoles.MANIAC, target = 2))
        // Движок кладёт настоящую руку маньяка в `by` — разбор всё равно называет роль,
        // а не место: за столом говорят «маньяк», а номер стрелка ведущий не произносит.
        val death = Death(SeatNo(2), DeathCause.NIGHT_ATTACK, by = SeatNo(1))
        val line = deathLine(quietOutcome(listOf(death)), actions, players)

        assertTrue(line.contains("Маньяк"), "одиночного убийцу разбор называет ролью: $line")
        assertEquals(listOf("2"), numbersIn(line), "в строке допустим только номер погибшего: $line")
    }

    /**
     * Красный, стреляющий каждую ночь, — новая для каталога механика, и разбор обязан
     * назвать его так же, как маньяка: своей ролью. Заявка одиночная, рука настоящая.
     */
    @Test
    fun `a red who shoots every night is named in the breakdown by his role`() {
        val players = listOf(
            PlayerState(SeatNo(1), "Аня", roleId = BuiltInRoles.SHERIFF_SHOOTER),
            PlayerState(SeatNo(2), "Боря", roleId = BuiltInRoles.MAFIA),
            PlayerState(SeatNo(3), "Вова", roleId = BuiltInRoles.CIVILIAN),
        )
        val actions = listOf(attack(1, BuiltInRoles.SHERIFF_SHOOTER, target = 2))
        val line = deathLine(
            quietOutcome(listOf(Death(SeatNo(2), DeathCause.NIGHT_ATTACK, by = SeatNo(1)))),
            actions,
            players,
        )

        assertTrue(line.contains("Шериф (стреляет)"), "стрелявшего надо назвать ролью: $line")
        assertEquals(listOf("2"), numbersIn(line), "номер в строке только у погибшего: $line")
    }
}
