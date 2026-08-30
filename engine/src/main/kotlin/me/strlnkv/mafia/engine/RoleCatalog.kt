package me.strlnkv.mafia.engine

object BuiltInRoles {
    val CIVILIAN = RoleId("civilian")
    val SHERIFF = RoleId("sheriff")
    val DOCTOR = RoleId("doctor")
    val BODYGUARD = RoleId("bodyguard")
    val DEFENDER = RoleId("defender")
    val IMMORTAL = RoleId("immortal")
    val SEER = RoleId("seer")
    val GUNMAN = RoleId("gunman")
    val MAYOR = RoleId("mayor")

    val MAFIA = RoleId("mafia")
    val DON = RoleId("don")
    val COURTESAN = RoleId("courtesan")
    val LAWYER = RoleId("lawyer")
    val GODFATHER = RoleId("godfather")
    val SILENT = RoleId("silent")

    val MANIAC = RoleId("maniac")
}

class RoleCatalog private constructor(val all: List<Role>) {

    private val byId: Map<RoleId, Role> = all.associateBy { it.id }

    fun role(id: RoleId): Role =
        byId[id] ?: throw IllegalArgumentException("Роль не найдена: ${id.value}")

    fun contains(id: RoleId): Boolean = id in byId

    /**
     * Самодельная роль не может подменить существующую — §8 обещает, что встроенные
     * роли нельзя удалить, а `associateBy` в конструкторе тихо оставил бы последнюю.
     */
    fun withCustom(custom: List<Role>): RoleCatalog {
        val clashing = custom.map { it.id }.filter { it in byId }
        require(clashing.isEmpty()) {
            "Эти идентификаторы уже заняты: ${clashing.joinToString { it.value }}"
        }
        return RoleCatalog(all + custom)
    }

    companion object {

        /** Каталог из ролей, записанных в архивную партию. */
        fun of(roles: List<Role>): RoleCatalog = RoleCatalog(roles)

        private fun attack(actor: Actor, cadence: Cadence = Cadence.EVERY_NIGHT) = Ability(
            action = ActionKind.ATTACK,
            target = TargetRule.NOT_SELF,
            cadence = cadence,
            actor = actor,
            priority = Priority.ATTACK,
        )

        private fun check(reveals: Reveals, cadence: Cadence = Cadence.EVERY_NIGHT) = Ability(
            action = ActionKind.CHECK,
            reveals = reveals,
            target = TargetRule.NOT_SELF,
            cadence = cadence,
            actor = Actor.SOLO,
            priority = Priority.CHECK,
        )

        private fun protectNight(target: TargetRule) = Ability(
            action = ActionKind.PROTECT_NIGHT,
            target = target,
            cadence = Cadence.EVERY_NIGHT,
            actor = Actor.SOLO,
            priority = Priority.PROTECT,
        )

        private fun protectVote() = Ability(
            action = ActionKind.PROTECT_VOTE,
            target = TargetRule.NOT_SELF,
            cadence = Cadence.EVERY_NIGHT,
            actor = Actor.SOLO,
            priority = Priority.PROTECT,
        )

        private fun block() = Ability(
            action = ActionKind.BLOCK,
            target = TargetRule.NOT_SELF,
            cadence = Cadence.EVERY_NIGHT,
            actor = Actor.SOLO,
            priority = Priority.BLOCK,
        )

        private fun role(
            id: RoleId,
            name: String,
            faction: Faction,
            wakeOrder: Int,
            abilities: List<Ability> = emptyList(),
            passive: Passive = Passive.NONE,
            nameFeminine: String? = null,
        ) = Role(id, name, nameFeminine, faction, abilities, passive, wakeOrder, builtIn = true)

        fun builtIn(): RoleCatalog = RoleCatalog(
            listOf(
                role(BuiltInRoles.COURTESAN, "Путана", Faction.BLACK, wakeOrder = 10, abilities = listOf(block())),
                role(BuiltInRoles.MAFIA, "Мафия", Faction.BLACK, wakeOrder = 20, abilities = listOf(attack(Actor.FACTION))),
                role(
                    BuiltInRoles.DON, "Дон", Faction.BLACK, wakeOrder = 21,
                    abilities = listOf(attack(Actor.FACTION), check(Reveals.EXACT_ROLE)),
                ),
                role(BuiltInRoles.GODFATHER, "Крёстный", Faction.BLACK, wakeOrder = 22, abilities = listOf(attack(Actor.FACTION)), passive = Passive.SHOWS_AS_RED, nameFeminine = "Крёстная"),
                role(BuiltInRoles.SILENT, "Тихушник", Faction.BLACK, wakeOrder = 23, abilities = listOf(attack(Actor.FACTION)), passive = Passive.IMMUNE_TO_BLOCK, nameFeminine = "Тихушница"),
                role(BuiltInRoles.LAWYER, "Адвокат", Faction.BLACK, wakeOrder = 24, abilities = listOf(protectVote())),

                role(BuiltInRoles.MANIAC, "Маньяк", Faction.NEUTRAL, wakeOrder = 30, abilities = listOf(attack(Actor.SOLO))),

                role(BuiltInRoles.SHERIFF, "Шериф", Faction.RED, wakeOrder = 40, abilities = listOf(check(Reveals.FACTION))),
                role(BuiltInRoles.SEER, "Ясновидящий", Faction.RED, wakeOrder = 41, abilities = listOf(check(Reveals.EXACT_ROLE, Cadence.ONCE_PER_GAME)), nameFeminine = "Ясновидящая"),
                role(BuiltInRoles.DOCTOR, "Доктор", Faction.RED, wakeOrder = 50, abilities = listOf(protectNight(TargetRule.NOT_SAME_AS_LAST_NIGHT))),
                role(BuiltInRoles.BODYGUARD, "Телохранитель", Faction.RED, wakeOrder = 51, abilities = listOf(protectNight(TargetRule.NOT_SELF))),
                role(BuiltInRoles.DEFENDER, "Заступник", Faction.RED, wakeOrder = 52, abilities = listOf(protectVote()), nameFeminine = "Заступница"),
                role(BuiltInRoles.GUNMAN, "Стрелок", Faction.RED, wakeOrder = 60, abilities = listOf(attack(Actor.SOLO, Cadence.ONCE_PER_GAME))),

                role(BuiltInRoles.IMMORTAL, "Бессмертный", Faction.RED, wakeOrder = 90, passive = Passive.SURVIVES_FIRST_ATTACK, nameFeminine = "Бессмертная"),
                role(BuiltInRoles.MAYOR, "Мэр", Faction.RED, wakeOrder = 91, passive = Passive.DOUBLE_VOTE),
                role(BuiltInRoles.CIVILIAN, "Мирный", Faction.RED, wakeOrder = 99, nameFeminine = "Мирная"),
            )
        )
    }
}
