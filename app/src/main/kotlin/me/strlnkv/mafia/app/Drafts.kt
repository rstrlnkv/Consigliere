package me.strlnkv.mafia.app

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import me.strlnkv.mafia.app.deal.DealUiState
import me.strlnkv.mafia.app.roles.AbilityDraft
import me.strlnkv.mafia.app.roles.RoleDraft
import me.strlnkv.mafia.app.setup.SeatSlot
import me.strlnkv.mafia.app.setup.SeatingUiState
import me.strlnkv.mafia.app.common.SeatView
import me.strlnkv.mafia.app.setup.TableSetupUiState
import me.strlnkv.mafia.app.setup.TableShape
import me.strlnkv.mafia.data.ClubPlayer
import me.strlnkv.mafia.engine.DealMode
import me.strlnkv.mafia.engine.ActionKind
import me.strlnkv.mafia.engine.Actor
import me.strlnkv.mafia.engine.Cadence
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.NightAction
import me.strlnkv.mafia.engine.Passive
import me.strlnkv.mafia.engine.Reveals
import me.strlnkv.mafia.engine.RoleId
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.TargetRule

/**
 * Черновики, которые обязаны пережить пересоздание активности: рассадка, состав стола,
 * раздача, ночь до сведения, круги голосования, форма роли.
 *
 * Партия живёт в архиве лентой событий и восстанавливается сама; черновик — то, что ведущий
 * набрал **до** события, и до этой правки он жил только в памяти (AUDIT 1.3, 2.5, 2.10):
 * смена системного шрифта или тёмной темы по расписанию убивала рассадку, розданные роли
 * и половину ночи.
 *
 * Хранилище — `rememberSaveable`, то есть `Bundle`; он умеет список строк, и всё здесь
 * кодируется в него руками, без сериализатора: модуль `app` его не подключает, а формат
 * настолько прост, что ошибиться в нём труднее, чем в зависимости. Первая строка — имя
 * черновика: чужой список не разбирается, а отбрасывается.
 *
 * Разбор терпимый: испорченный черновик даёт `null`, и экран открывается пустым — как
 * на границе с хранилищем (строгий разбор там убивает экран
 * на всё время установки, а не одно чтение).
 */
internal object Drafts {

    /** Разделитель полей внутри строки — управляющий знак, которого в именах не бывает. */
    private const val SEP = ''

    // ---------------- рассадка ----------------

    fun encodeSeating(state: SeatingUiState): List<String> = arrayListOf<String>().apply {
        add("seating")
        add(state.view.name)
        add(state.shape.name)
        state.slots.forEach { add(listOf(it.name, it.playerId.orEmpty(), it.shortName, it.nickname).joinToString(SEP.toString())) }
    }

    // Compose starts with an empty list while the club is loading. Await the actual snapshot.
    suspend fun restoreSeating(saved: List<String>, club: Flow<List<ClubPlayer>>): SeatingUiState? =
        decodeSeating(saved, club.first())

    fun decodeSeating(saved: List<String>, club: List<ClubPlayer> = emptyList()): SeatingUiState? = runCatching {
        require(saved.firstOrNull() == "seating")
        SeatingUiState(
            slots = saved.drop(3).map { line ->
                val f = line.split(SEP)
                val playerId = f[1].ifEmpty { null }
                SeatSlot(
                    name = f[0], playerId = playerId, shortName = f[2], nickname = f[3],
                    surname = club.firstOrNull { it.id == playerId }?.surname.orEmpty(),
                )
            },
            view = SeatView.valueOf(saved[1]),
            shape = TableShape.valueOf(saved[2]),
        )
    }.getOrNull()

    // ---------------- состав стола ----------------

    fun encodeTable(state: TableSetupUiState): List<String> = arrayListOf<String>().apply {
        add("table")
        add(state.playerCount.toString())
        add(state.dealMode.name)
        add(state.firstNightIsIntro.toString())
        add(state.firstDayNoVote.toString())
        add(state.raiseAllOnTie.toString())
        add(state.skipVoteOnMajority.toString())
        add(state.factionMayShootItsOwn.toString())
        add(state.foulLimit.toString())
        state.roster.forEach { (role, count) -> add("${role.value}$SEP$count") }
    }

    /** Ошибки и предупреждения состава не хранятся: их пересчитывает модель по каталогу. */
    fun decodeTable(saved: List<String>): TableSetupUiState? = runCatching {
        require(saved.firstOrNull() == "table")
        TableSetupUiState(
            playerCount = saved[1].toInt(),
            dealMode = DealMode.valueOf(saved[2]),
            firstNightIsIntro = saved[3].toBooleanStrict(),
            firstDayNoVote = saved[4].toBooleanStrict(),
            raiseAllOnTie = saved[5].toBooleanStrict(),
            skipVoteOnMajority = saved[6].toBooleanStrict(),
            factionMayShootItsOwn = saved[7].toBooleanStrict(),
            foulLimit = saved[8].toInt(),
            roster = saved.drop(9).associate { line ->
                val f = line.split(SEP)
                RoleId(f[0]) to f[1].toInt()
            },
        )
    }.getOrNull()

    // ---------------- раздача ----------------

    data class DealSnapshot(
        val questionIndex: Int,
        val currentSeatIndex: Int,
        val manual: Map<SeatNo, RoleId>,
        val app: Map<SeatNo, RoleId>,
        val shown: Set<SeatNo>,
    )

    fun encodeDeal(state: DealUiState): List<String> = arrayListOf<String>().apply {
        add("deal")
        add(state.questionIndex.toString())
        add(state.currentSeatIndex.toString())
        state.manualAssignments.forEach { (seat, role) -> add("m$SEP${seat.value}$SEP${role.value}") }
        state.appAssignments.forEach { (seat, role) -> add("a$SEP${seat.value}$SEP${role.value}") }
        state.shownSeats.forEach { seat -> add("s$SEP${seat.value}") }
    }

    fun decodeDeal(saved: List<String>): DealSnapshot? = runCatching {
        require(saved.firstOrNull() == "deal")
        val manual = mutableMapOf<SeatNo, RoleId>()
        val app = mutableMapOf<SeatNo, RoleId>()
        val shown = mutableSetOf<SeatNo>()
        saved.drop(3).forEach { line ->
            val f = line.split(SEP)
            when (f[0]) {
                "m" -> manual[SeatNo(f[1].toInt())] = RoleId(f[2])
                "a" -> app[SeatNo(f[1].toInt())] = RoleId(f[2])
                "s" -> shown += SeatNo(f[1].toInt())
                // This message never reaches a screen — `runCatching` right
                // below swallows it and returns `null`, the same shape `decodeVote`'s own
                // "unknown vote draft line" throw already uses, so it stays a plain English
                // literal rather than a resource nobody can read.
                else -> throw IllegalArgumentException("unknown deal draft line: ${f[0]}")
            }
        }
        DealSnapshot(saved[1].toInt(), saved[2].toInt(), manual, app, shown)
    }.getOrNull()

    // ---------------- ночь ----------------

    data class NightSnapshot(
        val gameId: String,
        val night: Int,
        val actions: List<NightAction>,
        val stepIndex: Int,
        val actorIndex: Int,
    )

    fun encodeNight(snapshot: NightSnapshot): List<String> = arrayListOf<String>().apply {
        add("night")
        add(snapshot.gameId)
        add(snapshot.night.toString())
        add(snapshot.stepIndex.toString())
        add(snapshot.actorIndex.toString())
        snapshot.actions.forEach { a ->
            add(listOf(a.actorSeat.value, a.roleId.value, a.abilityIndex, a.target.value).joinToString(SEP.toString()))
        }
    }

    fun decodeNight(saved: List<String>): NightSnapshot? = runCatching {
        require(saved.firstOrNull() == "night")
        NightSnapshot(
            gameId = saved[1],
            night = saved[2].toInt(),
            stepIndex = saved[3].toInt(),
            actorIndex = saved[4].toInt(),
            actions = saved.drop(5).map { line ->
                val f = line.split(SEP)
                NightAction(SeatNo(f[0].toInt()), RoleId(f[1]), f[2].toInt(), SeatNo(f[3].toInt()))
            },
        )
    }.getOrNull()

    // ---------------- голосование ----------------

    data class VoteSnapshot(
        val gameId: String,
        val day: Int,
        /** Named ballots of the rounds already closed, by round: voter to candidate. */
        val rounds: List<Map<SeatNo, SeatNo>>,
        /**
         * Raised-hand counts of the rounds already closed, by round: candidate to hands.
         *
         * A round's entry here and the same round's entry in [rounds] are never both
         * non-empty: a round is counted by name or by hand, never both, and a round nobody
         * voted in at all is empty on both sides — see `VoteController.countedRounds`.
         */
        val roundCounts: List<Map<SeatNo, Int>>,
        /** Named ballots of the round still open. */
        val current: Map<SeatNo, SeatNo>,
        /** Raised-hand counts of the round still open, when it is counted by hand. */
        val currentCounts: Map<SeatNo, Int>,
        /**
         * The round still open is counted by hand, not by name — the one thing neither
         * [current] nor [currentCounts] can say on their own when the round has not taken a
         * single vote yet.
         */
        val byCount: Boolean,
        val raiseAllAnswer: Boolean?,
        /** Кто поднял руку за пропуск дня, если ставили; `null` — не ставили. */
        val skipVoters: Set<SeatNo>?,
    )

    fun encodeVote(snapshot: VoteSnapshot): List<String> = arrayListOf<String>().apply {
        add("vote")
        add(snapshot.gameId)
        add(snapshot.day.toString())
        add(snapshot.raiseAllAnswer?.toString() ?: "")
        add(snapshot.skipVoters?.joinToString(",") { it.value.toString() } ?: "-")
        add(snapshot.byCount.toString())
        snapshot.rounds.forEachIndexed { index, ballots ->
            ballots.forEach { (voter, target) -> add("r$SEP$index$SEP${voter.value}$SEP${target.value}") }
            add("end$SEP$index")
        }
        snapshot.roundCounts.forEachIndexed { index, counts ->
            counts.forEach { (candidate, votes) -> add("rc$SEP$index$SEP${candidate.value}$SEP$votes") }
        }
        snapshot.current.forEach { (voter, target) -> add("c$SEP${voter.value}$SEP${target.value}") }
        snapshot.currentCounts.forEach { (candidate, votes) -> add("cc$SEP${candidate.value}$SEP$votes") }
    }

    fun decodeVote(saved: List<String>): VoteSnapshot? = runCatching {
        require(saved.firstOrNull() == "vote")
        val rounds = mutableListOf<MutableMap<SeatNo, SeatNo>>()
        val roundCounts = mutableListOf<MutableMap<SeatNo, Int>>()
        val current = linkedMapOf<SeatNo, SeatNo>()
        val currentCounts = linkedMapOf<SeatNo, Int>()
        fun ensureRound(index: Int) {
            require(index in 0..1)
            while (rounds.size <= index) rounds += linkedMapOf()
            while (roundCounts.size <= index) roundCounts += linkedMapOf()
        }
        saved.drop(6).forEach { line ->
            val f = line.split(SEP)
            when (f[0]) {
                "r" -> {
                    val index = f[1].toInt()
                    ensureRound(index)
                    rounds[index][SeatNo(f[2].toInt())] = SeatNo(f[3].toInt())
                }
                "rc" -> {
                    val index = f[1].toInt()
                    ensureRound(index)
                    roundCounts[index][SeatNo(f[2].toInt())] = f[3].toInt()
                }
                "end" -> ensureRound(f[1].toInt())
                "c" -> current[SeatNo(f[1].toInt())] = SeatNo(f[2].toInt())
                "cc" -> currentCounts[SeatNo(f[1].toInt())] = f[2].toInt()
                else -> throw IllegalArgumentException("unknown vote draft line: ${f[0]}")
            }
        }
        VoteSnapshot(
            gameId = saved[1],
            day = saved[2].toInt(),
            rounds = rounds,
            roundCounts = roundCounts,
            current = current,
            currentCounts = currentCounts,
            byCount = saved[5].toBooleanStrict(),
            raiseAllAnswer = saved[3].ifEmpty { null }?.toBooleanStrict(),
            skipVoters = saved[4].takeIf { it != "-" }?.split(",")?.filter { it.isNotEmpty() }?.map { SeatNo(it.toInt()) }?.toSet(),
        )
    }.getOrNull()

    // ---------------- форма роли ----------------

    fun encodeRoleDraft(draft: RoleDraft): List<String> = arrayListOf<String>().apply {
        add("role")
        add(draft.id)
        add(draft.name)
        add(draft.nameFeminine)
        add(draft.faction.name)
        add(draft.passive.name)
        add(draft.wakeOrder.toString())
        add(draft.editing?.value.orEmpty())
        add(draft.idByHand.toString())
        add(draft.builtInOrigin.toString())
        draft.abilities.forEach { a ->
            add(
                listOf(
                    a.action.name, a.reveals?.name.orEmpty(), a.target.name, a.cadence.name, a.actor.name,
                    a.sharesTargetWith?.toString().orEmpty(),
                ).joinToString(SEP.toString()),
            )
        }
    }

    fun decodeRoleDraft(saved: List<String>): RoleDraft? = runCatching {
        require(saved.firstOrNull() == "role")
        RoleDraft(
            id = saved[1],
            name = saved[2],
            nameFeminine = saved[3],
            faction = Faction.valueOf(saved[4]),
            passive = Passive.valueOf(saved[5]),
            wakeOrder = saved[6].toInt(),
            editing = saved[7].ifEmpty { null }?.let(::RoleId),
            idByHand = saved[8].toBooleanStrict(),
            builtInOrigin = saved[9].toBooleanStrict(),
            abilities = saved.drop(10).map { line ->
                val f = line.split(SEP)
                AbilityDraft(
                    action = ActionKind.valueOf(f[0]),
                    reveals = f[1].ifEmpty { null }?.let(Reveals::valueOf),
                    target = TargetRule.valueOf(f[2]),
                    cadence = Cadence.valueOf(f[3]),
                    actor = Actor.valueOf(f[4]),
                    sharesTargetWith = f[5].ifEmpty { null }?.toInt(),
                )
            },
        )
    }.getOrNull()
}
