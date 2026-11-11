package me.strlnkv.mafia.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class RoleCatalogTest {

    private val catalog = RoleCatalog.builtIn()

    @Test
    fun `catalog has twenty-one built-in roles`() {
        assertEquals(21, catalog.all.size)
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
        assertEquals(Reveals.ROLE_MATCH, check.reveals, "дон снова узнаёт точную роль")
        assertEquals(BuiltInRoles.SHERIFF, check.seeks, "дон ищет не шерифа")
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
        assertEquals(22, extended.all.size)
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
     * с полями, которые ведущий ей задал. Встроенную роль нельзя удалить
     * ([[what-computes-what#The role catalogue]]), и это держится: перекрытие снимается,
     * оригинал возвращается.
     */
    @Test
    fun `an override replaces the built-in it names`() {
        val mine = catalog.role(BuiltInRoles.SHERIFF).copy(name = "Комиссар", faction = Faction.BLACK)

        val patched = catalog.withOverrides(listOf(mine))

        assertEquals(21, patched.all.size, "перекрытие не добавляет роль, а замещает")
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
        assertEquals("Sheriff", back.role(BuiltInRoles.SHERIFF).name)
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

        assertEquals(22, full.all.size)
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
        assertEquals("Mafia", rebuilt.role(BuiltInRoles.MAFIA).name)
    }

    private fun Role.signature(): String =
        "${id.value}|$name|$faction|$wakeOrder|$passive|" +
            abilities.joinToString(";") { "${it.action},${it.actor},${it.cadence},${it.target},${it.reveals}" }

    @Test
    fun `every built-in role matches the reference table`() {
        val expected = listOf(
            "courtesan|Courtesan|BLACK|10|NONE|BLOCK,SOLO,EVERY_NIGHT,NOT_SELF,null",
            "beauty|Beauty|RED|11|NONE|BLOCK,SOLO,EVERY_NIGHT,NOT_SELF,null;PROTECT_NIGHT,SOLO,EVERY_NIGHT,NOT_SELF,null",
            "thief|Thief|BLACK|12|NONE|BLOCK,SOLO,EVERY_NIGHT,NOT_SELF,null",
            "mafia|Mafia|BLACK|20|NONE|ATTACK,FACTION,EVERY_NIGHT,NOT_SELF,null",
            "don|Don|BLACK|21|NONE|ATTACK,FACTION,EVERY_NIGHT,NOT_SELF,null;CHECK,SOLO,EVERY_NIGHT,NOT_SELF,ROLE_MATCH",
            "godfather|Godfather|BLACK|22|SHOWS_AS_RED|ATTACK,FACTION,EVERY_NIGHT,NOT_SELF,null",
            "silent|Silent|BLACK|23|IMMUNE_TO_BLOCK|ATTACK,FACTION,EVERY_NIGHT,NOT_SELF,null",
            "lawyer|Lawyer|BLACK|24|NONE|PROTECT_VOTE,SOLO,EVERY_NIGHT,NOT_SELF,null",
            "lawyer-checker|Lawyer (checks)|BLACK|25|NONE|CHECK,SOLO,EVERY_NIGHT,NOT_SELF,EXACT_ROLE",
            "maniac|Maniac|NEUTRAL|30|NONE|ATTACK,SOLO,EVERY_NIGHT,NOT_SELF,null",
            "sheriff|Sheriff|RED|40|NONE|CHECK,SOLO,EVERY_NIGHT,NOT_SELF,FACTION",
            "seer|Seer|RED|41|NONE|CHECK,SOLO,ONCE_PER_GAME,NOT_SELF,EXACT_ROLE",
            "judge|Judge|RED|42|NONE|CHECK,SOLO,EVERY_NIGHT,NOT_SELF,EXACT_ROLE;PROTECT_VOTE,SOLO,EVERY_NIGHT,ANY_ALIVE,null",
            "doctor|Doctor|RED|50|NONE|PROTECT_NIGHT,SOLO,EVERY_NIGHT,NOT_SAME_AS_LAST_NIGHT,null",
            "bodyguard|Bodyguard|RED|51|NONE|PROTECT_NIGHT,SOLO,EVERY_NIGHT,NOT_SELF,null",
            "defender|Defender|RED|52|NONE|PROTECT_VOTE,SOLO,EVERY_NIGHT,NOT_SELF,null",
            "gunman|Gunman|RED|60|NONE|ATTACK,SOLO,ONCE_PER_GAME,NOT_SELF,null",
            "sheriff-shooter|Sheriff (shoots)|RED|61|NONE|ATTACK,SOLO,EVERY_NIGHT,NOT_SELF,null",
            "immortal|Immortal|RED|90|SURVIVES_FIRST_ATTACK|",
            "mayor|Mayor|RED|91|DOUBLE_VOTE|",
            "civilian|Civilian|RED|99|NONE|",
        )
        assertEquals(expected, catalog.all.sortedBy { it.wakeOrder }.map { it.signature() })
    }

    /**
     * The shipped catalogue is English, and English marks no agreement with a woman: every
     * built-in role's `nameFeminine` is `null`, meaning "nothing to fill" rather than
     * "forgot to fill in" (`Role.nameFeminine`). A language that does mark it — Russian's,
     * built in `:app` from resources — supplies the form through [RoleCatalog.builtIn]'s
     * `names`, tested below.
     */
    @Test
    fun `the shipped English catalogue has no feminine form on any role`() {
        assertNull(catalog.role(BuiltInRoles.CIVILIAN).nameFeminine)
        assertNull(catalog.role(BuiltInRoles.SHERIFF).nameFeminine)
    }

    /**
     * A name pack replaces names **and** feminine forms id by id, and doing so is not an
     * override: `overridden` stays empty, because the host has edited nothing, and the role
     * list must not offer to restore an original he never touched (see the doc comment on
     * [RoleCatalog.builtIn]).
     */
    @Test
    fun `a name pack fills a feminine form the shipped default leaves empty, and is not an override`() {
        val localised = RoleCatalog.builtIn(
            mapOf(
                BuiltInRoles.CIVILIAN to RoleName("Мирный", "Мирная"),
                BuiltInRoles.SHERIFF to RoleName("Шериф"),
            ),
        )

        assertEquals("Мирная", localised.role(BuiltInRoles.CIVILIAN).nameFeminine)
        assertNull(localised.role(BuiltInRoles.SHERIFF).nameFeminine, "пакет не выдумывает форму, которой сам не дал")
        assertEquals(emptySet(), localised.overridden, "локализация имени — не правка ведущего")
    }

    // ── Пять ролей из коробочной «Мафии» ─────────────────────────────────────────

    /**
     * Судья — первое у нас сочетание проверки на точную роль с защитой от голосования.
     * Обе способности личные, и обе он подаёт каждую ночь.
     */
    @Test
    fun `the judge looks at a role by night and takes one off the lynch by day`() {
        val judge = catalog.role(BuiltInRoles.JUDGE)
        assertEquals(Faction.RED, judge.faction)
        assertEquals(2, judge.abilities.size)

        val check = judge.abilities.single { it.action == ActionKind.CHECK }
        assertEquals(Reveals.EXACT_ROLE, check.reveals)
        assertEquals(Cadence.EVERY_NIGHT, check.cadence)

        val shield = judge.abilities.single { it.action == ActionKind.PROTECT_VOTE }
        assertEquals(Actor.SOLO, shield.actor)
        // Коробка прямо пишет, что иммунитет судья может обеспечить и себе.
        assertEquals(TargetRule.ANY_ALIVE, shield.target)
    }

    /**
     * Один выбор с двумя следствиями — и записан он в самих данных роли: защита не
     * спрашивает цель, а берёт её у блокировки (`sharesTargetWith`). Стадии при этом
     * остаются разными — 10 и 30, — иначе объединение шага слило бы их в одну.
     */
    @Test
    fun `the beauty blocks and shields the same seat, from one claim`() {
        val beauty = catalog.role(BuiltInRoles.BEAUTY)
        assertEquals(Faction.RED, beauty.faction)
        assertEquals(
            listOf(ActionKind.BLOCK, ActionKind.PROTECT_NIGHT),
            beauty.abilities.map { it.action },
        )
        assertTrue(beauty.abilities.all { it.actor == Actor.SOLO && it.cadence == Cadence.EVERY_NIGHT })
        assertNull(beauty.nameFeminine, "имя уже женское, второй формы у него нет")

        val (block, shield) = beauty.abilities
        assertNull(block.sharesTargetWith, "цель выбирает блокировка — её и спрашивают")
        assertEquals(0, shield.sharesTargetWith, "а защита берёт ту же самую")
        assertEquals(block.target, shield.target, "правило выбора у общей цели одно")
        assertEquals(listOf(Priority.BLOCK, Priority.PROTECT), listOf(block.priority, shield.priority))
    }

    /** Общая цель — единственная связка в каталоге: остальные роли выбирают каждый раз заново. */
    @Test
    fun `the beauty is the only built-in role whose abilities share a target`() {
        val sharing = catalog.all.filter { role -> role.abilities.any { it.sharesTargetWith != null } }
        assertEquals(listOf(BuiltInRoles.BEAUTY), sharing.map { it.id })
    }

    /** Тот же приём, что у путаны, но роль мафии: разные игры зовут одно по-разному. */
    @Test
    fun `the thief blocks exactly like the courtesan, on the other side of the table`() {
        val thief = catalog.role(BuiltInRoles.THIEF)
        val courtesan = catalog.role(BuiltInRoles.COURTESAN)
        assertEquals(Faction.BLACK, thief.faction)
        assertEquals(courtesan.abilities, thief.abilities)
    }

    /** Красный, стреляющий каждую ночь: от нашего стрелка отличается только `cadence`. */
    @Test
    fun `the box sheriff shoots every night, where ours checks`() {
        val shooter = catalog.role(BuiltInRoles.SHERIFF_SHOOTER)
        assertEquals(Faction.RED, shooter.faction)
        val shot = shooter.abilities.single()
        assertEquals(ActionKind.ATTACK, shot.action)
        assertEquals(Actor.SOLO, shot.actor)
        assertEquals(Cadence.EVERY_NIGHT, shot.cadence)

        assertEquals(ActionKind.CHECK, catalog.role(BuiltInRoles.SHERIFF).abilities.single().action)
        assertEquals(
            Cadence.ONCE_PER_GAME,
            catalog.role(BuiltInRoles.GUNMAN).abilities.single().cadence,
            "наш стрелок стреляет раз за партию — в этом вся разница",
        )
    }

    @Test
    fun `the box lawyer checks the exact role, where ours shields from the vote`() {
        val checker = catalog.role(BuiltInRoles.LAWYER_CHECKER)
        assertEquals(Faction.BLACK, checker.faction)
        val check = checker.abilities.single()
        assertEquals(ActionKind.CHECK, check.action)
        assertEquals(Reveals.EXACT_ROLE, check.reveals)

        assertEquals(ActionKind.PROTECT_VOTE, catalog.role(BuiltInRoles.LAWYER).abilities.single().action)
    }

    /**
     * Десятки задают стадию, единицы — место внутри неё. Роль, вставшая в конец, будила бы
     * ведущего не в свой черёд: блокировка обязана идти до всех, проверки — до защит.
     */
    @Test
    fun `the new roles stand in their own stage, not at the end of the queue`() {
        fun stage(id: RoleId) = catalog.role(id).wakeOrder / 10

        assertEquals(stage(BuiltInRoles.COURTESAN), stage(BuiltInRoles.BEAUTY), "красотка блокирует")
        assertEquals(stage(BuiltInRoles.COURTESAN), stage(BuiltInRoles.THIEF), "вор блокирует")
        assertEquals(stage(BuiltInRoles.MAFIA), stage(BuiltInRoles.LAWYER_CHECKER), "адвокат — роль мафии")
        assertEquals(stage(BuiltInRoles.SHERIFF), stage(BuiltInRoles.JUDGE), "судья проверяет")
        assertEquals(stage(BuiltInRoles.GUNMAN), stage(BuiltInRoles.SHERIFF_SHOOTER), "стреляющие идут последними")
    }

    @Test
    fun `wake orders are unique`() {
        assertEquals(catalog.all.size, catalog.all.map { it.wakeOrder }.toSet().size)
    }
}
