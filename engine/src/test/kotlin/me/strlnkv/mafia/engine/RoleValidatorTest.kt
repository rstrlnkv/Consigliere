package me.strlnkv.mafia.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RoleValidatorTest {

    private fun role(vararg abilities: Ability) = Role(
        id = RoleId("test"),
        name = "Тест",
        faction = Faction.RED,
        abilities = abilities.toList(),
        passive = Passive.NONE,
        wakeOrder = 10,
        builtIn = false,
    )

    private val check = Ability(
        action = ActionKind.CHECK,
        reveals = Reveals.FACTION,
        target = TargetRule.NOT_SELF,
        cadence = Cadence.EVERY_NIGHT,
        actor = Actor.SOLO,
        priority = 20,
    )

    private val attack = Ability(
        action = ActionKind.ATTACK,
        reveals = null,
        target = TargetRule.NOT_SELF,
        cadence = Cadence.EVERY_NIGHT,
        actor = Actor.SOLO,
        priority = 40,
    )

    @Test
    fun `role without abilities is valid`() {
        assertEquals(emptyList(), RoleValidator.validate(role()))
    }

    @Test
    fun `role with two well-formed abilities is valid`() {
        assertEquals(emptyList(), RoleValidator.validate(role(check, attack)))
    }

    /** Ведомая способность — законная пара к первой, а не поломка. */
    @Test
    fun `a second ability sharing the target of the first is valid`() {
        val shield = attack.copy(action = ActionKind.PROTECT_NIGHT, priority = 30, sharesTargetWith = 0)
        assertEquals(emptyList(), RoleValidator.validate(role(check, shield)))
    }

    /**
     * Ссылаться некуда: у ведомой способности нет ведущей, и мастер ночи не спросит
     * цель, которую ей взять неоткуда. Роль просто не сработает — молча.
     */
    @Test
    fun `an ability sharing a target with nobody is invalid`() {
        val faults = RoleValidator.validate(role(attack.copy(sharesTargetWith = 1)))
        assertTrue(RoleFault(RoleProblem.SHARED_TARGET_BROKEN_LINK, 0) in faults)
    }

    /** На себя — тот же тупик другими словами. */
    @Test
    fun `an ability sharing a target with itself is invalid`() {
        val faults = RoleValidator.validate(role(check, attack.copy(sharesTargetWith = 1)))
        assertTrue(RoleFault(RoleProblem.SHARED_TARGET_BROKEN_LINK, 1) in faults)
    }

    /** Цепочки нет: ведомая способность ведёт за собой только сама себя. */
    @Test
    fun `an ability sharing a target with another follower is invalid`() {
        val first = check.copy(sharesTargetWith = 1)
        val second = attack.copy(sharesTargetWith = 0)
        val faults = RoleValidator.validate(role(first, second))
        assertTrue(RoleFault(RoleProblem.SHARED_TARGET_BROKEN_LINK, 1) in faults)
    }

    /**
     * Заявку спрашивают один раз, значит и описана она должна быть один раз: правило
     * выбора цели, частота и то, кто подаёт, у ведомой способности читать некому.
     * Разойдясь, они врут — каждое по-своему.
     */
    @Test
    fun `a follower that disagrees with its leader about the claim is invalid`() {
        val shield = attack.copy(action = ActionKind.PROTECT_NIGHT, priority = 30, sharesTargetWith = 0)

        fun faultsOf(follower: Ability) = RoleValidator.validate(role(check, follower))

        assertTrue(
            RoleFault(RoleProblem.SHARED_TARGET_MISMATCH, 1) in faultsOf(shield.copy(target = TargetRule.ANY_ALIVE)),
            "своё правило выбора цели — а места предлагает ведущая",
        )
        assertTrue(
            RoleFault(RoleProblem.SHARED_TARGET_MISMATCH, 1) in faultsOf(shield.copy(cadence = Cadence.ONCE_PER_GAME)),
            "своя частота — а спрашивают на шаге ведущей, и тратится тоже она",
        )
        assertTrue(
            RoleFault(RoleProblem.SHARED_TARGET_MISMATCH, 1) in faultsOf(shield.copy(actor = Actor.FACTION)),
            "свой подающий — а заявку подали один раз и одну",
        )
        assertEquals(emptyList(), faultsOf(shield), "совпали — и претензий нет")
    }

    /** Отличаться ведомая способность обязана следствием: другое действие, другая стадия. */
    @Test
    fun `a follower is free to differ in what it does and when it lands`() {
        val shield = attack.copy(action = ActionKind.PROTECT_NIGHT, priority = 30, sharesTargetWith = 0)
        assertEquals(emptyList(), RoleValidator.validate(role(check, shield)))
        assertTrue(check.priority != shield.priority, "стадии разные — их-то заявка и не сливает")
    }

    /** Встроенные роли обязаны проходить собственную проверку — красотка в первую очередь. */
    @Test
    fun `every built-in role is valid`() {
        val broken = catalog.all.filter { RoleValidator.validate(it).isNotEmpty() }
        assertEquals(emptyList(), broken.map { it.id.value })
    }

    @Test
    fun `check without reveals is invalid`() {
        val faults = RoleValidator.validate(role(check.copy(reveals = null)))
        assertTrue(RoleFault(RoleProblem.CHECK_WITHOUT_REVEALS, 0) in faults)
    }

    @Test
    fun `reveals on non-check ability is invalid`() {
        val badAttack = check.copy(action = ActionKind.ATTACK, reveals = Reveals.FACTION, priority = 40)
        val faults = RoleValidator.validate(role(badAttack))
        assertTrue(RoleFault(RoleProblem.REVEALS_ON_NON_CHECK, 0) in faults)
    }

    @Test
    fun `priority outside one to ninety nine is invalid`() {
        assertTrue(
            RoleFault(RoleProblem.PRIORITY_OUT_OF_RANGE, 0) in
                RoleValidator.validate(role(check.copy(priority = 0))),
        )
        assertTrue(
            RoleFault(RoleProblem.PRIORITY_OUT_OF_RANGE, 0) in
                RoleValidator.validate(role(check.copy(priority = 100))),
        )
    }

    @Test
    fun `priority at lower bound is accepted`() {
        assertEquals(emptyList(), RoleValidator.validate(role(check.copy(priority = 1))))
    }

    @Test
    fun `priority at upper bound is accepted`() {
        assertEquals(emptyList(), RoleValidator.validate(role(check.copy(priority = 99))))
    }

    @Test
    fun `exactly two abilities is accepted`() {
        val faults = RoleValidator.validate(role(check, check.copy(priority = 21)))
        assertTrue(RoleFault(RoleProblem.TOO_MANY_ABILITIES) !in faults)
    }

    @Test
    fun `more than two abilities is invalid`() {
        val faults = RoleValidator.validate(role(check, check.copy(priority = 21), check.copy(priority = 22)))
        assertTrue(RoleFault(RoleProblem.TOO_MANY_ABILITIES) in faults)
    }

    @Test
    fun `blank name is invalid`() {
        assertTrue(RoleFault(RoleProblem.BLANK_NAME) in RoleValidator.validate(role().copy(name = "  ")))
    }

    @Test
    fun `two abilities each missing reveals produce two indexed faults`() {
        val brokenCheck = check.copy(reveals = null)
        val faults = RoleValidator.validate(role(brokenCheck, brokenCheck.copy(priority = 21)))
        assertTrue(RoleFault(RoleProblem.CHECK_WITHOUT_REVEALS, 0) in faults)
        assertTrue(RoleFault(RoleProblem.CHECK_WITHOUT_REVEALS, 1) in faults)
    }

    @Test
    fun `collective once-per-game ability is invalid`() {
        val collective = check.copy(
            action = ActionKind.ATTACK,
            reveals = null,
            actor = Actor.FACTION,
            cadence = Cadence.ONCE_PER_GAME,
            priority = 40,
        )
        assertTrue(RoleFault(RoleProblem.COLLECTIVE_ONCE_PER_GAME, 0) in RoleValidator.validate(role(collective)))
    }

    @Test
    fun `collective repeat rule is invalid`() {
        val collective = check.copy(
            action = ActionKind.ATTACK,
            reveals = null,
            actor = Actor.FACTION,
            target = TargetRule.NOT_SAME_AS_LAST_NIGHT,
            priority = 40,
        )
        assertTrue(RoleFault(RoleProblem.COLLECTIVE_REPEAT_RULE, 0) in RoleValidator.validate(role(collective)))
    }
}
