package me.strlnkv.mafia.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class RoleCatalogTest {

    private val catalog = RoleCatalog.builtIn()

    @Test
    fun `catalog has sixteen built-in roles`() {
        assertEquals(16, catalog.all.size)
        assertTrue(catalog.all.all { it.builtIn })
    }

    @Test
    fun `role ids are unique`() {
        assertEquals(catalog.all.size, catalog.all.map { it.id }.toSet().size)
    }

    @Test
    fun `every built-in role is valid`() {
        val broken = catalog.all.filter { RoleValidator.validate(it).isNotEmpty() }
        assertEquals(emptyList(), broken)
    }

    @Test
    fun `don has collective attack and personal check`() {
        val don = catalog.role(BuiltInRoles.DON)
        assertEquals(2, don.abilities.size)
        val attack = don.abilities.single { it.action == ActionKind.ATTACK }
        val check = don.abilities.single { it.action == ActionKind.CHECK }
        assertEquals(Actor.FACTION, attack.actor)
        assertEquals(Actor.SOLO, check.actor)
        assertEquals(Reveals.EXACT_ROLE, check.reveals)
    }

    @Test
    fun `mafia shoots as a faction`() {
        val mafia = catalog.role(BuiltInRoles.MAFIA)
        assertEquals(Actor.FACTION, mafia.abilities.single().actor)
        assertEquals(Faction.BLACK, mafia.faction)
    }

    @Test
    fun `civilian has no abilities`() {
        assertEquals(emptyList(), catalog.role(BuiltInRoles.CIVILIAN).abilities)
    }

    @Test
    fun `doctor cannot heal the same seat twice in a row`() {
        val doctor = catalog.role(BuiltInRoles.DOCTOR)
        assertEquals(TargetRule.NOT_SAME_AS_LAST_NIGHT, doctor.abilities.single().target)
    }

    @Test
    fun `maniac is neutral`() {
        assertEquals(Faction.NEUTRAL, catalog.role(BuiltInRoles.MANIAC).faction)
    }

    @Test
    fun `custom roles join the catalog`() {
        val custom = Role(
            id = RoleId("custom-guard"),
            name = "Сторож",
            faction = Faction.RED,
            abilities = emptyList(),
            passive = Passive.NONE,
            wakeOrder = 90,
            builtIn = false,
        )
        val extended = catalog.withCustom(listOf(custom))
        assertEquals(17, extended.all.size)
        assertEquals("Сторож", extended.role(RoleId("custom-guard")).name)
    }

    @Test
    fun `a custom role cannot reuse a built-in id`() {
        val impostor = Role(
            id = BuiltInRoles.SHERIFF,
            name = "Не шериф",
            faction = Faction.BLACK,
            abilities = emptyList(),
            passive = Passive.NONE,
            wakeOrder = 1,
            builtIn = false,
        )
        assertFailsWith<IllegalArgumentException> { catalog.withCustom(listOf(impostor)) }
        // Каталог не должен пострадать даже частично — встроенный шериф остаётся собой.
        assertTrue(catalog.role(BuiltInRoles.SHERIFF).builtIn)
    }

    /**
     * Перекрытие — не подмена: встроенная роль остаётся в каталоге на своём месте, но
     * с полями, которые ведущий ей задал. §8 обещает, что встроенную роль нельзя удалить,
     * и обещание держится: перекрытие снимается, оригинал возвращается.
     */
    @Test
    fun `an override replaces the built-in it names`() {
        val mine = catalog.role(BuiltInRoles.SHERIFF).copy(name = "Комиссар", faction = Faction.BLACK)

        val patched = catalog.withOverrides(listOf(mine))

        assertEquals(16, patched.all.size, "перекрытие не добавляет роль, а замещает")
        assertEquals("Комиссар", patched.role(BuiltInRoles.SHERIFF).name)
        assertEquals(Faction.BLACK, patched.role(BuiltInRoles.SHERIFF).faction)
    }

    @Test
    fun `the catalog names the built-ins that were overridden`() {
        val mine = catalog.role(BuiltInRoles.SHERIFF).copy(name = "Комиссар")

        assertEquals(emptySet(), catalog.overridden)
        assertEquals(setOf(BuiltInRoles.SHERIFF), catalog.withOverrides(listOf(mine)).overridden)
    }

    @Test
    fun `dropping the override brings the original back`() {
        val mine = catalog.role(BuiltInRoles.SHERIFF).copy(name = "Комиссар")
        val patched = catalog.withOverrides(listOf(mine))

        // Возврат — это сборка каталога без перекрытия, а не правка на месте: перекрытие
        // живёт записью в базе, и снимается оно удалением записи.
        val back = RoleCatalog.builtIn()
        assertEquals("Комиссар", patched.role(BuiltInRoles.SHERIFF).name)
        assertEquals("Шериф", back.role(BuiltInRoles.SHERIFF).name)
        assertEquals(emptySet(), back.overridden)
    }

    /**
     * Перекрывать нечего — не то же, что «завести роль»: перекрытие называет встроенную
     * роль, и если такой нет, зовущий ошибся. Молча превратить его в новую роль значило бы
     * пустить в каталог роль, которую ведущий никогда не заводил.
     */
    @Test
    fun `an override of nothing is refused`() {
        val stray = Role(
            id = RoleId("no-such-role"),
            name = "Ниоткуда",
            faction = Faction.RED,
            abilities = emptyList(),
            passive = Passive.NONE,
            wakeOrder = 70,
            builtIn = true,
        )

        assertFailsWith<IllegalArgumentException> { catalog.withOverrides(listOf(stray)) }
    }

    /** Перекрытие — послабление только для перекрытий: чужой идентификатор по-прежнему занят. */
    @Test
    fun `a custom role still cannot slip into a built-in id through an override`() {
        val impostor = Role(
            id = BuiltInRoles.SHERIFF,
            name = "Не шериф",
            faction = Faction.BLACK,
            abilities = emptyList(),
            passive = Passive.NONE,
            wakeOrder = 1,
            builtIn = false,
        )
        val patched = catalog.withOverrides(listOf(catalog.role(BuiltInRoles.SHERIFF).copy(name = "Комиссар")))

        assertFailsWith<IllegalArgumentException> { patched.withCustom(listOf(impostor)) }
        assertEquals("Комиссар", patched.role(BuiltInRoles.SHERIFF).name, "перекрытие не пострадало")
    }

    @Test
    fun `custom roles survive an override alongside them`() {
        val mine = catalog.role(BuiltInRoles.SHERIFF).copy(name = "Комиссар")
        val guard = Role(
            id = RoleId("custom-guard"),
            name = "Сторож",
            faction = Faction.RED,
            abilities = emptyList(),
            passive = Passive.NONE,
            wakeOrder = 90,
            builtIn = false,
        )

        val full = catalog.withOverrides(listOf(mine)).withCustom(listOf(guard))

        assertEquals(17, full.all.size)
        assertEquals("Комиссар", full.role(BuiltInRoles.SHERIFF).name)
        assertEquals("Сторож", full.role(RoleId("custom-guard")).name)
        assertEquals(setOf(BuiltInRoles.SHERIFF), full.overridden, "своя роль перекрытием не считается")
    }

    @Test
    fun `unknown role id fails loudly`() {
        assertFailsWith<IllegalArgumentException> { catalog.role(RoleId("nope")) }
    }

    @Test
    fun `a catalog can be rebuilt from a stored role list`() {
        val stored = listOf(catalog.role(BuiltInRoles.MAFIA), catalog.role(BuiltInRoles.CIVILIAN))
        val rebuilt = RoleCatalog.of(stored)
        assertEquals(2, rebuilt.all.size)
        assertEquals("Мафия", rebuilt.role(BuiltInRoles.MAFIA).name)
    }

    private fun Role.signature(): String =
        "${id.value}|$name|$faction|$wakeOrder|$passive|" +
            abilities.joinToString(";") { "${it.action},${it.actor},${it.cadence},${it.target},${it.reveals}" }

    @Test
    fun `every built-in role matches the reference table`() {
        val expected = listOf(
            "courtesan|Путана|BLACK|10|NONE|BLOCK,SOLO,EVERY_NIGHT,NOT_SELF,null",
            "mafia|Мафия|BLACK|20|NONE|ATTACK,FACTION,EVERY_NIGHT,NOT_SELF,null",
            "don|Дон|BLACK|21|NONE|ATTACK,FACTION,EVERY_NIGHT,NOT_SELF,null;CHECK,SOLO,EVERY_NIGHT,NOT_SELF,EXACT_ROLE",
            "godfather|Крёстный|BLACK|22|SHOWS_AS_RED|ATTACK,FACTION,EVERY_NIGHT,NOT_SELF,null",
            "silent|Тихушник|BLACK|23|IMMUNE_TO_BLOCK|ATTACK,FACTION,EVERY_NIGHT,NOT_SELF,null",
            "lawyer|Адвокат|BLACK|24|NONE|PROTECT_VOTE,SOLO,EVERY_NIGHT,NOT_SELF,null",
            "maniac|Маньяк|NEUTRAL|30|NONE|ATTACK,SOLO,EVERY_NIGHT,NOT_SELF,null",
            "sheriff|Шериф|RED|40|NONE|CHECK,SOLO,EVERY_NIGHT,NOT_SELF,FACTION",
            "seer|Ясновидящий|RED|41|NONE|CHECK,SOLO,ONCE_PER_GAME,NOT_SELF,EXACT_ROLE",
            "doctor|Доктор|RED|50|NONE|PROTECT_NIGHT,SOLO,EVERY_NIGHT,NOT_SAME_AS_LAST_NIGHT,null",
            "bodyguard|Телохранитель|RED|51|NONE|PROTECT_NIGHT,SOLO,EVERY_NIGHT,NOT_SELF,null",
            "defender|Заступник|RED|52|NONE|PROTECT_VOTE,SOLO,EVERY_NIGHT,NOT_SELF,null",
            "gunman|Стрелок|RED|60|NONE|ATTACK,SOLO,ONCE_PER_GAME,NOT_SELF,null",
            "immortal|Бессмертный|RED|90|SURVIVES_FIRST_ATTACK|",
            "mayor|Мэр|RED|91|DOUBLE_VOTE|",
            "civilian|Мирный|RED|99|NONE|",
        )
        assertEquals(expected, catalog.all.sortedBy { it.wakeOrder }.map { it.signature() })
    }

    @Test
    fun `a role-adjective carries the form that agrees with a woman`() {
        assertEquals("Мирная", catalog.role(BuiltInRoles.CIVILIAN).nameFeminine)
        assertNull(catalog.role(BuiltInRoles.SHERIFF).nameFeminine, "«шериф» женского рода не имеет")
    }

    @Test
    fun `only the roles that really decline carry a second name`() {
        // Список закрытый и живёт здесь: у десяти из шестнадцати ролей второй формы нет
        // навсегда, и «забыли заполнить» обязано отличаться от «заполнять нечего».
        assertEquals(
            mapOf(
                "godfather" to "Крёстная",
                "silent" to "Тихушница",
                "seer" to "Ясновидящая",
                "defender" to "Заступница",
                "immortal" to "Бессмертная",
                "civilian" to "Мирная",
            ),
            catalog.all.filter { it.nameFeminine != null }.associate { it.id.value to it.nameFeminine },
        )
    }

    @Test
    fun `wake orders are unique`() {
        assertEquals(catalog.all.size, catalog.all.map { it.wakeOrder }.toSet().size)
    }
}
