package me.strlnkv.mafia.app.roles

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import me.strlnkv.mafia.engine.ActionKind
import me.strlnkv.mafia.engine.Actor
import me.strlnkv.mafia.engine.Cadence
import me.strlnkv.mafia.engine.Priority
import me.strlnkv.mafia.engine.Reveals
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.BuiltInRoles

/** Правила формы: что она даёт собрать, что подставляет и чего не спрашивает вовсе. */
class RoleDraftTest {

    // Task 19, Stage 3: words read from values-ru/strings.xml by key — `problem`/
    // `consequenceOf`/`nightChain` take them from the caller now, and the expected values
    // below come from the resource file rather than a second, hand-typed copy.
    private val words = testRoleWords()

    @Test
    fun `a third ability cannot be added`() {
        // Двух хватает на все известные роли: дону нужны коллективный выстрел и личная
        // проверка. Третья ломает читаемость формы, и решение это, а не нехватка места.
        val draft = RoleDraft().withName("Дон").addAbility().addAbility().addAbility()

        assertEquals(2, draft.abilities.size)
    }

    @Test
    fun `the priority of every ability comes from its action`() {
        assertEquals(Priority.BLOCK, priorityOf(ActionKind.BLOCK))
        assertEquals(Priority.CHECK, priorityOf(ActionKind.CHECK))
        assertEquals(Priority.PROTECT, priorityOf(ActionKind.PROTECT_NIGHT))
        assertEquals(Priority.PROTECT, priorityOf(ActionKind.PROTECT_VOTE))
        assertEquals(Priority.ATTACK, priorityOf(ActionKind.ATTACK))
    }

    /**
     * Проверка на том, что уже играет: приоритеты встроенных ролей выведены из действий,
     * а не написаны рядом. Разойдись эти два места — самодельная роль встала бы в ночи
     * не туда, где стоит встроенная с тем же действием.
     */
    @Test
    fun `the built-in roles agree with that rule`() {
        RoleCatalog.builtIn().all.flatMap { it.abilities }.forEach { ability ->
            assertEquals(priorityOf(ability.action), ability.priority, "${ability.action}")
        }
    }

    @Test
    fun `reveals set on a check does not survive a switch away from it`() {
        val check = AbilityDraft(action = ActionKind.CHECK, reveals = Reveals.EXACT_ROLE)

        assertEquals(null, check.copy(action = ActionKind.ATTACK).toAbility().reveals)
        assertEquals(Reveals.EXACT_ROLE, check.toAbility().reveals)
    }

    @Test
    fun `an empty feminine form means there is none, not that it was forgotten`() {
        val draft = RoleDraft().withName("Шериф")

        assertNull(draft.problem(words))
        assertNull(draft.toRole().nameFeminine)
        assertEquals("Мирная", RoleDraft().withName("Мирный").withNameFeminine("Мирная").toRole().nameFeminine)
    }

    @Test
    fun `the service name is filled in from the title until it is touched by hand`() {
        assertEquals("nochnoy-storozh", RoleDraft().withName("Ночной сторож").id)

        val byHand = RoleDraft().withName("Сторож").withId("guard")
        assertEquals("guard", byHand.withName("Ночной сторож").id, "тронутое поле правилу не принадлежит")
    }

    @Test
    fun `a role lifted out of the base keeps its service name through a rename`() {
        // Иначе переименование завело бы вторую роль вместо правки первой.
        val sheriff = RoleCatalog.builtIn().role(BuiltInRoles.SHERIFF)

        assertEquals("sheriff", RoleDraft.of(sheriff).withName("Комиссар").id)
    }

    /**
     * A custom role reaching for a built-in role's id is refused by the form itself, in words,
     * before it ever reaches `CustomRoleRepository.save` — the same call the repository makes
     * (`CustomRoleRepository.kt:65`), read here rather than duplicated. An override drafted
     * from the built-in role it overrides ([RoleDraft.of]) is exempt from this one fault:
     * [RoleDraft.withId] freezes its id to the built-in one, so the id it already carries is
     * not a clash to refuse (Task 19, Stage 5, part B).
     *
     * The override is checked against the id-taken message specifically, not against
     * [RoleDraft.ready] overall: the don's own override carries an unrelated, pre-existing gap
     * (`AbilityDraft` has no `seeks` field, so its role-match check loses `seeks` on the round
     * trip through the form and fails `RoleValidator` on that, not on its id) — a defect this
     * task does not touch.
     *
     * The assertion is on structure, not on a repeated call: comparing `clashing.problem(words)`
     * with a second, independently-taken `words.problemIdTakenTemplate.format(built.id.value)`
     * would compare the production code's own formula with itself, staying green even if the
     * template lost its `%1$s` slot — `RoleIdRefusalTest` is where that arity is proven against
     * the resource files instead.
     */
    @Test
    fun `a custom role clashing with any built-in id is refused, an override of that role is not refused for its id`() {
        for (built in RoleCatalog.builtIn().all) {
            val clashing = RoleDraft().withName("x").withId(built.id.value)

            assertFalse(clashing.ready, "${built.id.value} must refuse the form")
            val problem = assertNotNull(clashing.problem(words), "${built.id.value} must carry a refusal")
            assertTrue(built.id.value in problem, "the refusal must name the id it refuses: $problem")

            val overrideProblem = RoleDraft.of(built).problem(words)
            assertTrue(
                overrideProblem == null || built.id.value !in overrideProblem,
                "an override of ${built.id.value} must not be refused for its id",
            )
        }
    }

    @Test
    fun `a collective ability may not be spent once per game`() {
        // Потраченные способности считаются по игроку — фракции такое не выразить.
        val draft = RoleDraft().withName("Мафия")
            .addAbility()
            .withAbility(0, AbilityDraft(action = ActionKind.ATTACK, actor = Actor.FACTION, cadence = Cadence.ONCE_PER_GAME))

        assertFalse(draft.ready)
        assertEquals(words.problemCollectiveOncePerGame, draft.problem(words))
    }

    @Test
    fun `every action says what it means at the table instead of a number`() {
        ActionKind.entries.forEach { action ->
            assertTrue(consequenceOf(action, words).isNotBlank(), "$action без объяснения последствия")
        }
        assertEquals(words.consequenceCheck, consequenceOf(ActionKind.CHECK, words))
    }

    /**
     * Цепочка на экране обязана идти в том же порядке, в каком её проходит движок. Порядок
     * не написан словами: он сортируется по `Priority`, и проверка сверяет результат с этими
     * же числами, а не со своим списком.
     */
    @Test
    fun `the chain runs in the engine order, not in the order it was typed`() {
        val chain = nightChain(words)
        assertEquals(
            listOf(Priority.BLOCK, Priority.CHECK, Priority.PROTECT, Priority.ATTACK),
            chain.map { it.priority },
        )
        assertEquals(
            listOf(words.stageBlock, words.stageCheck, words.stageProtect, words.stageAttack),
            chain.map { it.label },
        )
        assertEquals(
            chain.map { it.priority }.sorted(),
            chain.map { it.priority },
            "цепочка разошлась с приоритетами движка",
        )
    }

    /**
     * Каждое действие зажигает **ровно одну** ступень — кроме защиты от изгнания, которая
     * не зажигает ни одной. Это не пропуск: ночью она не срабатывает вовсе, и погашенная
     * цепочка говорит то же, что предложение над ней.
     */
    @Test
    fun `every action lights exactly one stage, and the vote shield lights none`() {
        val chain = nightChain(words)
        for (action in ActionKind.entries) {
            val lit = litStage(action)
            if (action == ActionKind.PROTECT_VOTE) {
                assertNull(lit, "защита от изгнания зажгла ночную ступень")
            } else {
                assertEquals(
                    1,
                    chain.count { it.priority == lit },
                    "$action зажгло ${chain.count { it.priority == lit }} ступеней вместо одной",
                )
                assertEquals(priorityOf(action), lit, "$action горит не там, где считает движок")
            }
        }
    }
}
