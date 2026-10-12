package me.strlnkv.mafia.app.night

import me.strlnkv.mafia.app.common.FactionWords
import me.strlnkv.mafia.app.common.PhaseRibbon
import me.strlnkv.mafia.app.common.SeatNames
import me.strlnkv.mafia.engine.ActionKind
import me.strlnkv.mafia.engine.Actor
import me.strlnkv.mafia.engine.Cadence
import me.strlnkv.mafia.engine.NightStep
import me.strlnkv.mafia.engine.PlayerState
import me.strlnkv.mafia.engine.Role
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.SeatNo

/**
 * Ночь конвейером — то, что доска показывает вместо списка мест (`ARCHITECTURE.md § What computes what`).
 *
 * Живёт отдельно от экрана по той же причине, по какой отдельно живёт разбор: порядок
 * стадий — утверждение о движке, а не о вёрстке, и проверяется он тестом, а не глазами
 * на эмуляторе.
 *
 * **Порядок стадий взят из `NightResolver.resolve` — из порядка кода, а не из чисел
 * `Priority`.** Сам резолвер про свои приоритеты говорит, что они описательные: стадии
 * отличаются смыслом, а не только очерёдностью. Поэтому [PIPELINE] повторяет порядок
 * стадий резолвера, а `NightPipelineTest` читает `NightResolver.kt` и сверяет его с этим
 * списком: разойдись они — экран объяснял бы ведущему одну ночь, а движок сводил другую.
 *
 * Это не лента фаз (`PhaseRibbon`): та группирует по `wakeOrder`, то есть по порядку
 * **пробуждения**, и личная проверка дона стоит в ней среди чёрных. Здесь порядок
 * **разрешения**, и та же проверка стоит среди проверок. Две разные правды об одной ночи,
 * и обе нужны.
 */
internal val PIPELINE = listOf(
    ActionKind.BLOCK,
    ActionKind.CHECK,
    ActionKind.PROTECT_NIGHT,
    ActionKind.ATTACK,
)

/**
 * Заявка на стадии. [actorSeat] — место подающего, и `null` у коллективной заявки:
 * стреляет фракция, а не игрок, и любое выбранное из её мест было бы выдумкой — той же,
 * что запрещает печатать `Death.by` (`ARCHITECTURE.md § A game is a list of events`).
 */
internal data class BoardClaim(val actorSeat: SeatNo?, val text: String)

/**
 * Стадия конвейера: либо заявки, либо причина, почему их нет.
 *
 * **Пустая стадия не исчезает** (`ARCHITECTURE.md § An empty stage says why it is empty`): отсутствие заявки — тоже сведение, и молчащая
 * строка заставила бы ведущего гадать, не забыл ли он шаг. [emptyReason] отвечает
 * коротко, [emptyDetails] — местами, если стадии просто некем заняться.
 */
internal data class BoardStage(
    val action: ActionKind,
    val title: String,
    val claims: List<BoardClaim>,
    val emptyReason: String?,
    val emptyDetails: List<String>,
) {
    val filled: Boolean get() = claims.isNotEmpty()
}

/**
 * Конвейер этой ночи: четыре стадии [PIPELINE] всегда и пятая — защита от изгнания —
 * когда такая роль **есть за столом**.
 *
 * `PROTECT_VOTE` в ночном конвейере не участвует: это записано и в `Priority`, где она
 * делит тридцатку с ночной защитой, и в самом `NightResolver`, который её не разрешает
 * вовсе. Заявку подают ночью, читает её голосование назавтра — поэтому стадия стоит
 * **под** конвейером, отдельным блоком: внутри она соврала бы про порядок разрешения.
 *
 * Отдельный блок — не оборот речи: [onPipeline] и [underPipeline] разводят одно от другого,
 * и доска рисует спину только по первому. Полтора года стадия ехала пятым звеном той же
 * нитки — этот KDoc обещал одно, экран делал другое, и заметить это можно было только
 * за столом, где точка после «Выстрелов» обещала пятый расчёт, которого ночью нет.
 *
 * **Присутствие блока считается по составу стола, а не по заявке этой ночи**, и это
 * различение стоит дороже, чем кажется:
 *
 * - блока нет — «в этой партии такого не бывает»;
 * - блок есть и пуст — «бывает, но сегодня никто не ходил».
 *
 * Если бы блок появлялся и исчезал по наличию заявки, он вёл бы себя иначе, чем четыре
 * соседних, и хуже: **исчезнувший блок неотличим от роли, которой в партии нет.** Ровно
 * то же правило уже держат пустые стадии конвейера — «Защищать некому» пишет, почему она
 * пуста, а не исчезает.
 *
 * Отсюда же следует, что набор стадий **не меняется между ночами одной партии**: состав
 * заморожен на рассадке, значит заморожен и он — по той же причине, по какой не меняется
 * форма сетки. Умершего адвоката видно как «вне игры» в пустой стадии, а не как пропавший
 * блок.
 */
internal fun boardStages(
    players: List<PlayerState>,
    steps: List<NightStep>,
    draft: NightDraft,
    catalog: RoleCatalog,
    names: SeatNames,
    words: NightWords,
    factionWords: FactionWords,
    /**
     * Что увидел проверяющий, по местам. Пусто у стадий, где проверок нет, и у мест,
     * чью заявку снял блок: снятая проверка ответа не даёт, и приписать ей его значило бы
     * показать ведущему то, чего движок не посчитал.
     */
    verdicts: Map<SeatNo, String> = emptyMap(),
): List<BoardStage> {
    val vote = ActionKind.PROTECT_VOTE
    val kinds = if (players.any { it.carries(vote, catalog) }) PIPELINE + vote else PIPELINE

    return kinds.map { kind -> stageOf(kind, players, steps, draft, catalog, names, verdicts, words, factionWords) }
}

/**
 * Стадии, которые движок правда считает этой ночью, — те самые четыре и в том самом порядке.
 * Спина с точками рисуется только по ним: нитка показывает **порядок разрешения**, и лишняя
 * точка на ней — обещание расчёта.
 */
internal fun List<BoardStage>.onPipeline(): List<BoardStage> = filter { it.action in PIPELINE }

/**
 * Стадия под конвейером — защита от изгнания, или `null`, когда такой роли за столом нет.
 *
 * `null` здесь значит «в этой партии такого не бывает», и это не то же самое, что стадия
 * без заявок: пустой блок говорит «бывает, но сегодня никто не ходил». Различение считает
 * [boardStages] по составу стола, а не по заявке ночи.
 */
internal fun List<BoardStage>.underPipeline(): BoardStage? = singleOrNull { it.action !in PIPELINE }

/**
 * Несёт ли место такое действие. Смотрит на роль, а не на то, жив ли игрок и ходил ли он:
 * состав стола заморожен на рассадке, и смерть носителя не убирает стадию, а опустошает её.
 */
private fun PlayerState.carries(kind: ActionKind, catalog: RoleCatalog): Boolean =
    roleId?.let(catalog::role)?.abilities?.any { it.action == kind } == true

private fun stageOf(
    kind: ActionKind,
    players: List<PlayerState>,
    steps: List<NightStep>,
    draft: NightDraft,
    catalog: RoleCatalog,
    names: SeatNames,
    verdicts: Map<SeatNo, String>,
    words: NightWords,
    factionWords: FactionWords,
): BoardStage {
    val ofKind = steps.withIndex().filter { (_, step) -> kind in actionsOf(step, catalog) }
    val claims = ofKind.flatMap { (_, step) ->
        claimsOf(step, draft, catalog, names, verdicts, stage = kind, words = words, factionWords = factionWords)
    }

    val nobody = nobodyFor(kind, words)
    val reason = when {
        claims.isNotEmpty() -> null
        ofKind.isEmpty() -> nobody
        // Хотя бы один шаг стадии ещё впереди — заявка на ней может и появиться, и «прошли
        // без заявки» было бы неправдой раньше времени. Поэтому смешанный случай считается
        // непройденным: доску открывают и посреди ночи.
        ofKind.any { (i, _) -> i >= draft.index } -> words.stepNotReached
        else -> words.stepNoClaim
    }

    return BoardStage(
        action = kind,
        title = stageTitle(kind, words),
        claims = claims,
        emptyReason = reason,
        emptyDetails = if (reason == nobody) idleSeats(kind, players, catalog, words) else emptyList(),
    )
}

/**
 * Заявки одного шага. У `FACTION` она одна на всех, у `SOLO` — своя у каждого носителя:
 * ровно то различие, ради которого `NightDraft` держит два вида ключа.
 *
 * Фраза собирается `claimText` — тем же, что печатает карточку партии годы спустя. Свою
 * вторую копию этой строки доска не заводит: разойдясь, они разойдутся молча.
 */
private fun claimsOf(
    step: NightStep,
    draft: NightDraft,
    catalog: RoleCatalog,
    names: SeatNames,
    verdicts: Map<SeatNo, String>,
    stage: ActionKind,
    words: NightWords,
    factionWords: FactionWords,
): List<BoardClaim> = when (step.actor) {
    Actor.FACTION -> {
        val target = draft.choiceFor(step, step.actorSeats.first())
        if (target == null) {
            emptyList()
        } else {
            listOf(
                BoardClaim(
                    null,
                    claimText(step.roleId, step.abilityIndex, target, catalog, names, words, factionWords, only = stage),
                ),
            )
        }
    }

    // **Ответ проверки дописывается к заявке, а не встаёт отдельной строкой.** Это одно
    // событие ночи — «посмотрел и увидел», — и разрывать его на две строки значило бы
    // заставить ведущего складывать их глазами, читая вслух.
    //
    // Дописывается только там, где ответ есть: у нечековых заявок его нет по смыслу,
    // у снятых блоком — по расчёту, и тире, ведущее в пустоту, соврало бы про обе.
    Actor.SOLO -> step.actorSeats.sorted().mapNotNull { seat ->
        val target = draft.choiceFor(step, seat) ?: return@mapNotNull null
        val claim = claimText(step.roleId, step.abilityIndex, target, catalog, names, words, factionWords, only = stage)
        val verdict = verdicts[seat]
        BoardClaim(seat, if (verdict == null) claim else words.dashJoinTemplate.format(claim, verdict))
    }
}

/**
 * Все действия шага, а не только то, о котором спрашивают.
 *
 * Ведомая способность (`sharesTargetWith`) своего шага не имеет, но стадию занимает свою:
 * красотка блокирует на 10 и защищает на 30 одним указанием пальцем. Конвейер обязан
 * показать её дважды — иначе стадия защиты напишет «защищать некому» ровно в ту ночь,
 * когда защита была.
 *
 * Правило читается из данных роли, тем же полем, каким его читают `NightResolver`
 * и `claimText`.
 */
private fun actionsOf(step: NightStep, catalog: RoleCatalog): Set<ActionKind> {
    val role = catalog.role(step.roleId)
    val followers = role.abilities.filter { it.sharesTargetWith == step.abilityIndex }
    return (listOf(role.abilities[step.abilityIndex]) + followers).map { it.action }.toSet()
}

/**
 * Места, которые могли бы стоять на этой стадии, и почему не стоят: «3 · Доктор · вне игры».
 *
 * Без них «защищать некому» — утверждение без доказательства, а ведущий за столом сверяет
 * именно доказательство: доктор мёртв или он есть, а шаг потерялся.
 *
 * Про мёртвое место сказано **не словом, а конструкцией**: рода игрока доска не знает
 * (`ARCHITECTURE.md § A phrase that needs data the application may lack is rewritten`, `GenderedPhrase`), и «мёртв» на женском имени соврал бы вслух.
 */
private fun idleSeats(kind: ActionKind, players: List<PlayerState>, catalog: RoleCatalog, words: NightWords): List<String> =
    players
        .mapNotNull { player ->
            val role = player.roleId?.let(catalog::role) ?: return@mapNotNull null
            val index = role.abilities.indexOfFirst { it.action == kind }
            if (index < 0) return@mapNotNull null
            words.idleSeatTemplate.format(player.seat.value, role.name, whyIdle(player, role, index, words))
        }

/**
 * Почему носитель роли не стоит на своей стадии.
 *
 * Живой носитель с непотраченной способностью сюда попадает ровно в одном случае — ночь
 * знакомства, где плана нет вовсе. Придумывать ему «потрачено» нельзя: это неправда,
 * а неправда на доске стоит дороже, чем короткая строка.
 */
private fun whyIdle(player: PlayerState, role: Role, abilityIndex: Int, words: NightWords): String = when {
    !player.alive -> words.outOfGame
    role.abilities[abilityIndex].cadence == Cadence.ONCE_PER_GAME &&
        abilityIndex in player.usedAbilities -> words.abilitySpent
    else -> words.notActingTonight
}

/**
 * Имя стадии. Словарь общий с разбором ночи и со списком ролей: у одного факта одно имя
 * (`ARCHITECTURE.md § One fact has one name, and a verdict is not a colour`), и «Блокировки» на доске обязаны называться так же, как в разборе через минуту.
 *
 * Две защиты разведены словами, а не порядком: соседние «Защита» и «Защита» ведущий
 * читал бы как одну.
 */
internal fun stageTitle(kind: ActionKind, words: NightWords): String = when (kind) {
    ActionKind.BLOCK -> words.stageBlock
    ActionKind.CHECK -> words.stageCheck
    ActionKind.PROTECT_NIGHT -> words.stageProtectNight
    ActionKind.PROTECT_VOTE -> words.stageProtectVote
    ActionKind.ATTACK -> words.stageAttack
}

/** Стадия, которую этой ночью некем занять. Глагол стадии, а не «нет заявок». */
internal fun nobodyFor(kind: ActionKind, words: NightWords): String = when (kind) {
    ActionKind.BLOCK -> words.nobodyBlock
    ActionKind.CHECK -> words.nobodyCheck
    ActionKind.PROTECT_NIGHT -> words.nobodyProtectNight
    ActionKind.PROTECT_VOTE -> words.nobodyProtectVote
    ActionKind.ATTACK -> words.nobodyAttack
}
