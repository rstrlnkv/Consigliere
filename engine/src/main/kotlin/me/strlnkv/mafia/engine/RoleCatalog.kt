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

    /**
     * Роли из коробочной «Мафии: вся семья в сборе». Пять — те, что ложатся на нынешнюю
     * модель без её расширения; остальные из коробки ждут движка.
     *
     * Две из них зовутся так же, как наши, а делают противоположное: их шериф стреляет,
     * наш проверяет; их адвокат проверяет, наш защищает от голосования. Поэтому у обеих
     * в названии стоит, что она делает: за столом это читается с первого взгляда, а
     * встроенные роли теперь правятся — переименовать их ведущему стоит одно касание.
     */
    val JUDGE = RoleId("judge")
    val BEAUTY = RoleId("beauty")
    val SHERIFF_SHOOTER = RoleId("sheriff-shooter")

    val MAFIA = RoleId("mafia")
    val DON = RoleId("don")
    val COURTESAN = RoleId("courtesan")
    val LAWYER = RoleId("lawyer")
    val GODFATHER = RoleId("godfather")
    val SILENT = RoleId("silent")
    val THIEF = RoleId("thief")
    val LAWYER_CHECKER = RoleId("lawyer-checker")

    val MANIAC = RoleId("maniac")
}

/**
 * A display name for a built-in role: the plain form and, where a language has one, the
 * feminine. `feminine == null` means "there is nothing to fill", exactly as in
 * [Role.nameFeminine] — in English that is every role.
 */
data class RoleName(val name: String, val feminine: String? = null)

/**
 * `overridden` — встроенные роли, которых ведущий поправил. Каталог отдаёт их как
 * встроенные (они ими и остались: идентификатор, место в очереди, право не быть
 * удалёнными), но с полями ведущего. Множество нужно списку ролей: он обязан сказать,
 * что роль изменена, и предложить вернуть исходную, — иначе правка встроенной роли
 * необратима на вид, а §8 обещает обратное.
 */
class RoleCatalog private constructor(
    val all: List<Role>,
    val overridden: Set<RoleId> = emptySet(),
) {

    init {
        val twice = all.groupingBy { it.id }.eachCount().filterValues { it > 1 }.keys
        require(twice.isEmpty()) {
            "Один идентификатор — одна роль, а здесь повторяются: ${twice.joinToString { it.value }}"
        }
    }

    private val byId: Map<RoleId, Role> = all.associateBy { it.id }

    fun role(id: RoleId): Role =
        byId[id] ?: throw IllegalArgumentException("Роль не найдена: ${id.value}")

    fun contains(id: RoleId): Boolean = id in byId

    /**
     * Самодельная роль не может подменить существующую — §8 обещает, что встроенные
     * роли нельзя удалить, а `associateBy` в конструкторе тихо оставил бы последнюю.
     *
     * Правку встроенной роли выражает [withOverrides], и это две разные операции нарочно.
     * Ослабь эту проверку — и роль, заведённая ведущим много сборок назад, однажды молча
     * заместила бы встроенную только потому, что новая сборка выбрала тот же
     * идентификатор. Перекрытие — заявленное намерение, конфликт — совпадение.
     */
    fun withCustom(custom: List<Role>): RoleCatalog {
        val clashing = custom.map { it.id }.filter { it in byId }
        require(clashing.isEmpty()) {
            "Эти идентификаторы уже заняты: ${clashing.joinToString { it.value }}"
        }
        return RoleCatalog(all + custom, overridden)
    }

    /**
     * Правки встроенных ролей. Каждая называет роль, которая в каталоге уже есть,
     * и занимает её место — порядок каталога не меняется, число ролей тоже.
     *
     * Перекрытие ничего не удаляет: снимут его — вернётся оригинал, потому что оригинал
     * живёт в сборке, а не в базе ведущего. Именно этим §8 («встроенную роль нельзя
     * удалить») остаётся выполненным при том, что править её можно.
     *
     * Перекрытие роли, которой в каталоге нет, — ошибка зовущего, а не повод завести
     * новую: молча превратив его в `withCustom`, каталог пустил бы за стол роль,
     * которую ведущий не заводил.
     */
    fun withOverrides(overrides: List<Role>): RoleCatalog {
        val stray = overrides.map { it.id }.filterNot { it in byId }
        require(stray.isEmpty()) {
            "Перекрывать нечего, таких ролей в каталоге нет: ${stray.joinToString { it.value }}"
        }
        if (overrides.isEmpty()) return this

        val byOverride = overrides.associateBy { it.id }
        return RoleCatalog(
            all = all.map { role -> byOverride[role.id] ?: role },
            overridden = overridden + byOverride.keys,
        )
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

        private fun check(
            reveals: Reveals,
            cadence: Cadence = Cadence.EVERY_NIGHT,
            seeks: RoleId? = null,
        ) = Ability(
            action = ActionKind.CHECK,
            reveals = reveals,
            target = TargetRule.NOT_SELF,
            cadence = cadence,
            actor = Actor.SOLO,
            priority = Priority.CHECK,
            seeks = seeks,
        )

        private fun protectNight(target: TargetRule, sharesTargetWith: Int? = null) = Ability(
            action = ActionKind.PROTECT_NIGHT,
            target = target,
            cadence = Cadence.EVERY_NIGHT,
            actor = Actor.SOLO,
            priority = Priority.PROTECT,
            sharesTargetWith = sharesTargetWith,
        )

        private fun protectVote(target: TargetRule = TargetRule.NOT_SELF) = Ability(
            action = ActionKind.PROTECT_VOTE,
            target = target,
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

        /**
         * The built-in roles. [names] replaces the shipped English names id by id and is how
         * a second language reaches a module that may not see `android.*`. The default
         * argument keeps every existing call site compiling on the English catalogue.
         *
         * A localised name is **not** an override: `overridden` stays empty below, because
         * the host has edited nothing and the role list must not offer to restore an
         * original he never touched.
         */
        fun builtIn(names: Map<RoleId, RoleName> = emptyMap()): RoleCatalog = RoleCatalog(
            listOf(
                role(BuiltInRoles.COURTESAN, "Courtesan", Faction.BLACK, wakeOrder = 10, abilities = listOf(block())),
                // Одна заявка красотки — два действия: выбранный этой ночью не ходит
                // и не умирает. Способностей в модели по-прежнему две, потому что стадии
                // разные (блок 10, защита 30), но цель у них общая: защита её не выбирает,
                // а берёт у блокировки (`sharesTargetWith = 0`). Ведущего спрашивают один
                // раз — так же, как за столом красотка указывает на одного.
                //
                // `NOT_SELF` у обеих: коробка пишет «одного игрока» без «другого», но
                // решение о себе принято раньше и здесь не пересматривается. Правила
                // выбора у общей цели обязаны совпадать — места предлагает ведущая.
                role(
                    BuiltInRoles.BEAUTY, "Beauty", Faction.RED, wakeOrder = 11,
                    abilities = listOf(block(), protectNight(TargetRule.NOT_SELF, sharesTargetWith = 0)),
                ),
                // Механика вора — путанина, но роль мафии и зовётся иначе. Законный
                // дубликат: разные игры называют одно и то же по-разному.
                role(BuiltInRoles.THIEF, "Thief", Faction.BLACK, wakeOrder = 12, abilities = listOf(block())),
                role(BuiltInRoles.MAFIA, "Mafia", Faction.BLACK, wakeOrder = 20, abilities = listOf(attack(Actor.FACTION))),
                role(
                    BuiltInRoles.DON, "Don", Faction.BLACK, wakeOrder = 21,
                    // **Дон ищет шерифа, а не узнаёт роль.** Точная роль давала ему заодно
                    // доктора, красотку и всех прочих — сильнее любого свода правил, и
                    // ведущему такое не объявишь одним словом. Теперь ответ ровно тот,
                    // который произносят за столом: «шериф» или «не шериф».
                    abilities = listOf(
                        attack(Actor.FACTION),
                        check(Reveals.ROLE_MATCH, seeks = BuiltInRoles.SHERIFF),
                    ),
                ),
                role(BuiltInRoles.GODFATHER, "Godfather", Faction.BLACK, wakeOrder = 22, abilities = listOf(attack(Actor.FACTION)), passive = Passive.SHOWS_AS_RED),
                role(BuiltInRoles.SILENT, "Silent", Faction.BLACK, wakeOrder = 23, abilities = listOf(attack(Actor.FACTION)), passive = Passive.IMMUNE_TO_BLOCK),
                role(BuiltInRoles.LAWYER, "Lawyer", Faction.BLACK, wakeOrder = 24, abilities = listOf(protectVote())),
                role(BuiltInRoles.LAWYER_CHECKER, "Lawyer (checks)", Faction.BLACK, wakeOrder = 25, abilities = listOf(check(Reveals.EXACT_ROLE))),

                role(BuiltInRoles.MANIAC, "Maniac", Faction.NEUTRAL, wakeOrder = 30, abilities = listOf(attack(Actor.SOLO))),

                role(BuiltInRoles.SHERIFF, "Sheriff", Faction.RED, wakeOrder = 40, abilities = listOf(check(Reveals.FACTION))),
                role(BuiltInRoles.SEER, "Seer", Faction.RED, wakeOrder = 41, abilities = listOf(check(Reveals.EXACT_ROLE, Cadence.ONCE_PER_GAME))),
                // Судья смотрит роль ночью и снимает одного с суда назавтра. Себя в том
                // числе: коробка прямо пишет, что иммунитет он может обеспечить и себе, —
                // поэтому здесь ANY_ALIVE, а не NOT_SELF, как у адвоката с заступником.
                role(
                    BuiltInRoles.JUDGE, "Judge", Faction.RED, wakeOrder = 42,
                    abilities = listOf(check(Reveals.EXACT_ROLE), protectVote(TargetRule.ANY_ALIVE)),
                ),
                role(BuiltInRoles.DOCTOR, "Doctor", Faction.RED, wakeOrder = 50, abilities = listOf(protectNight(TargetRule.NOT_SAME_AS_LAST_NIGHT))),
                role(BuiltInRoles.BODYGUARD, "Bodyguard", Faction.RED, wakeOrder = 51, abilities = listOf(protectNight(TargetRule.NOT_SELF))),
                role(BuiltInRoles.DEFENDER, "Defender", Faction.RED, wakeOrder = 52, abilities = listOf(protectVote())),
                role(BuiltInRoles.GUNMAN, "Gunman", Faction.RED, wakeOrder = 60, abilities = listOf(attack(Actor.SOLO, Cadence.ONCE_PER_GAME))),
                // Красный, стреляющий каждую ночь. Наш стрелок стреляет раз за партию,
                // и разница здесь единственная — `cadence`.
                role(BuiltInRoles.SHERIFF_SHOOTER, "Sheriff (shoots)", Faction.RED, wakeOrder = 61, abilities = listOf(attack(Actor.SOLO))),

                role(BuiltInRoles.IMMORTAL, "Immortal", Faction.RED, wakeOrder = 90, passive = Passive.SURVIVES_FIRST_ATTACK),
                role(BuiltInRoles.MAYOR, "Mayor", Faction.RED, wakeOrder = 91, passive = Passive.DOUBLE_VOTE),
                role(BuiltInRoles.CIVILIAN, "Civilian", Faction.RED, wakeOrder = 99),
            ).map { role -> names[role.id]?.let { role.copy(name = it.name, nameFeminine = it.feminine) } ?: role }
        )
    }
}
