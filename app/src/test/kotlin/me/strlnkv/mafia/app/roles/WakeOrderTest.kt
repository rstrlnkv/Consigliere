package me.strlnkv.mafia.app.roles

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.common.PhaseWords
import me.strlnkv.mafia.app.common.phaseTitle
import me.strlnkv.mafia.engine.Ability
import me.strlnkv.mafia.engine.ActionKind
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.RoleCatalog

/**
 * **Счётчик «Порядок пробуждения» — не поле приоритета, и убирать его нельзя.**
 *
 * Разбор макета 06 говорит: «своя роль ведущего встаёт в правильную колонку сама, без
 * отдельного поля в редакторе». Рядом стоит разбор макета 16, который убрал из формы
 * **приоритет**, и два утверждения легко сложить в одно — «числа в редакторе не нужны».
 * Сложить их нельзя: чисел два, и они отвечают на разные вопросы.
 *
 * | число | вопрос | откуда берётся |
 * |---|---|---|
 * | `Ability.priority` | на какой стадии ночи заявка **сработает** | выводится из действия (`priorityOf`) |
 * | `Role.wakeOrder` | в каком порядке ведущий **будит** роли | ниоткуда не выводится |
 *
 * Первое поле убрано и вернуться не должно. Второе — единственный способ сказать движку,
 * где новую роль будить, и проверки ниже держат именно это.
 */
class WakeOrderTest {

    private val catalog = RoleCatalog.builtIn()

    // Task 19, Stage 3: words read from values-ru/strings.xml by key — the same shape
    // ClubRecordTest already draws, never a second, hand-typed copy of the words.
    private val words = PhaseWords(
        block = AppSourceTree.russianString("common_phase_block"),
        black = AppSourceTree.russianString("common_phase_black"),
        neutrals = AppSourceTree.russianString("common_phase_neutrals"),
        checks = AppSourceTree.russianString("common_phase_checks"),
        protection = AppSourceTree.russianString("common_phase_protection"),
        gunman = AppSourceTree.russianString("common_phase_gunman"),
        more = AppSourceTree.russianString("common_phase_more"),
    )

    private fun phaseTitle(decade: Int) = phaseTitle(decade, words)

    /**
     * **Порядок пробуждения из действия не выводится.** Шериф, ясновидящий и судья — красные,
     * все трое проверяют, и всё же ведущий будит их по очереди: 40, 41, 42. Ничего, кроме
     * этого числа, очередь в `Role` не задаёт.
     *
     * Проверка ищет такую тройку **в каталоге**, а не сверяется со списком имён: роль,
     * переехавшая на другую ступень, не должна ронять проверку, а исчезнувшая разница
     * между ролями — должна.
     */
    @Test
    fun `порядок пробуждения не выводится ни из действия, ни из фракции`() {
        val collisions = catalog.all
            .filter { it.abilities.isNotEmpty() }
            .groupBy { role -> role.faction to role.abilities.map(::signature).toSet() }
            .filterValues { roles -> roles.map { it.wakeOrder }.distinct().size > 1 }

        assertTrue(
            collisions.isNotEmpty(),
            "в каталоге не осталось двух ролей с одинаковым действием и разной очередью — " +
                "проверить, что число не выводится из действия, стало нечем",
        )

        val (key, roles) = collisions.entries.first { (_, roles) -> roles.size >= 3 }
        assertEquals(
            roles.size,
            roles.map { it.wakeOrder }.distinct().size,
            "$key: у ролей с одинаковым действием совпали номера очереди",
        )
    }

    /**
     * **Стадия ночи из действия выводится — и на этом отличие держится.** У тех же трёх
     * ролей приоритет один на всех: они срабатывают на одной ступени конвейера, а будят
     * их по очереди. Ровно поэтому одно число из формы убрано, а второе оставлено.
     */
    @Test
    fun `стадия ночи у них общая, очередь — разная`() {
        val checks = catalog.all.filter { role ->
            role.faction == Faction.RED && role.abilities.map { it.action } == listOf(ActionKind.CHECK)
        }
        assertTrue(checks.size >= 2, "красных проверок в каталоге ${checks.size} — сравнивать нечего")

        assertEquals(
            1,
            checks.map { role -> role.abilities.map { priorityOf(it.action) } }.distinct().size,
            "приоритет у одинаковых действий разошёлся — он обязан выводиться из действия",
        )
        assertEquals(
            checks.size,
            checks.map { it.wakeOrder }.distinct().size,
            "очередь пробуждения у них совпала — значит, она и вправду вывелась из действия",
        )
    }

    /**
     * **А вот это — то самое место, где макет 06 неправ.**
     *
     * «Своя роль встаёт в правильную колонку сама» верно для встроенных: их числа лежат
     * в каталоге. Своя роль заводится с [RoleDraft.DEFAULT_WAKE_ORDER], декада 7 имени
     * не имеет, и «Провидица» уезжает в колонку «Ещё» — не потеряна, но и не там, где её
     * будят. В «Проверки» её ставит только счётчик.
     */
    @Test
    fun `своя роль в правильную колонку сама не встаёт`() {
        val fresh = RoleDraft(name = "Провидица", id = "providica")
            .addAbility()
            .let { draft -> draft.withAbility(0, draft.abilities[0].copy(action = ActionKind.CHECK)) }

        assertEquals(RoleDraft.DEFAULT_WAKE_ORDER, fresh.wakeOrder, "умолчание очереди уехало")

        val sheriff = catalog.all.first { role ->
            role.abilities.map { it.action } == listOf(ActionKind.CHECK) && role.faction == Faction.RED
        }
        assertNotEquals(
            phaseTitle(sheriff.wakeOrder / 10),
            phaseTitle(fresh.wakeOrder / 10),
            "своя проверка встала в колонку проверок сама — тогда счётчик и правда лишний",
        )
        assertEquals(
            phaseTitle(sheriff.wakeOrder / 10),
            phaseTitle(fresh.withWakeOrder(sheriff.wakeOrder).wakeOrder / 10),
            "счётчик перестал переставлять роль в нужную колонку — тогда он бесполезен",
        )
    }

    /**
     * **Счётчик из формы не исчезает молча.** Правка «в редакторе нет отдельного поля»
     * выглядит в диффе как приведение экрана к разбору макета, а стоит она ведущему
     * возможности вообще расставить свои роли по ночи.
     */
    @Test
    fun `счётчик очереди остаётся в форме`() {
        val source = File(root, SOURCE).readText()

        assertTrue("private fun WakeOrderRow(" in source, "счётчик очереди пропал из формы роли")
        assertTrue(
            "draft.withWakeOrder(" in source,
            "счётчик очереди перестал менять черновик — он остался рисунком",
        )
        assertTrue(
            "\"Приоритет\"" !in source,
            "в форму вернулось поле приоритета: оно выводится из действия (макет 16)",
        )
    }

    /** Подпись способности для сравнения: действие и то, что оно показывает. */
    private fun signature(ability: Ability): String =
        "${ability.action}|${ability.reveals}|${ability.actor}|${ability.target}"

    private val root: File = run {
        AppSourceTree.repoRoot()
    }

    private companion object {
        const val SOURCE = "app/src/main/kotlin/me/strlnkv/mafia/app/roles/RoleEditorScreen.kt"
    }
}
