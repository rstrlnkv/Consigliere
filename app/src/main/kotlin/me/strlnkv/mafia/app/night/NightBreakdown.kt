package me.strlnkv.mafia.app.night

import me.strlnkv.mafia.app.common.GenderedPhrase
import me.strlnkv.mafia.app.common.SeatNames
import me.strlnkv.mafia.app.common.factionActorNoun
import me.strlnkv.mafia.app.common.roleNameFor
import me.strlnkv.mafia.data.Gender
import me.strlnkv.mafia.engine.ActionKind
import me.strlnkv.mafia.engine.Actor
import me.strlnkv.mafia.engine.CheckResult
import me.strlnkv.mafia.engine.NightAction
import me.strlnkv.mafia.engine.NightOutcome
import me.strlnkv.mafia.engine.PlayerState
import me.strlnkv.mafia.engine.RevealedInfo
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.RoleId
import me.strlnkv.mafia.engine.SeatNo

/**
 * Ночь словами. Живёт отдельно от экрана, который её показывает, потому что читателей
 * у разбора два: `NightSummaryScreen` сразу после ночи и карточка партии в архиве.
 *
 * Вторая копия этих строк разошлась бы с первой на первой же правке — и разошлась бы молча,
 * в архиве, где сверять не с чем: ведущий видит разбор один раз за партию, а карточку
 * открывает месяц спустя.
 */

/**
 * Заголовок и строки под ним. Пустых секций разбор не печатает вовсе.
 *
 * [asides] — врезки, стоящие **под** строкой с тем же номером. Строка говорит про ход,
 * а врезка про партию: ход был честный, а вышло из него не то, что видно из строки.
 * Ключ — номер строки в [lines], а не место за столом: врезка привязана к напечатанному
 * и собирается тем же проходом по тем же данным, так что разойтись им негде.
 *
 * Поле со значением по умолчанию, потому что врезка бывает у одной секции из шести:
 * без умолчания остальные пять пришлось бы заставить сказать «нет» — и карточку партии
 * вместе с ними, ради поля, которого у её собственных секций не бывает.
 */
data class Section(
    val title: String,
    val lines: List<String>,
    val asides: Map<Int, String> = emptyMap(),
)

/**
 * Строка заявки: «Мафия стреляет в Лену», «Шериф проверяет Глеба».
 *
 * Одна на доску, где заявку ещё правят, и на карточку партии, где её читают годы спустя.
 * `Actor.FACTION` называется фракцией, `SOLO` — своей ролью: у коллективного выстрела нет
 * одной руки, сколько бы мафиози ни подало заявку.
 *
 * **Одна заявка — одна строка, даже когда следствий два.** Ведомые способности
 * (`Ability.sharesTargetWith`) цель не выбирают, а берут эту же, и в строке они стоят
 * рядом: «Красотка блокирует и защищает Глеба». Две строки на одно и то же место
 * ведущий читал бы как два хода, а ход у него был один.
 *
 * **Кроме случая, когда строку уже назвали заголовком.** Доска раскладывает ночь
 * по стадиям конвейера, и заявка с двумя следствиями стоит в двух стадиях сразу —
 * иначе «Защита ночью» написала бы «защищать некому» в ту самую ночь, когда защита
 * была (`NightPipeline.actionsOf`). Полная фраза печаталась там дважды слово в слово,
 * и одна заявка выглядела двумя ходами — ровно тем, чего правило выше и не хочет.
 * [only] сужает строку до глагола своей стадии: «Красотка блокирует Bob» под
 * «Блокировками» и «Красотка защищает Bob» под «Защитой ночью». Там, где стадии нет —
 * карточка партии, — [only] не передают, и следствия по-прежнему стоят рядом.
 *
 * Список собирается из данных роли, а не из имени «Красотка»: самодельная роль,
 * собранная так же, назовётся так же.
 */
internal fun claimText(
    roleId: RoleId,
    abilityIndex: Int,
    target: SeatNo,
    catalog: RoleCatalog,
    names: SeatNames,
    only: ActionKind? = null,
): String {
    val role = catalog.role(roleId)
    val ability = role.abilities[abilityIndex]
    val actions = (
        listOf(ability.action) +
            role.abilities.filter { it.sharesTargetWith == abilityIndex }.map { it.action }
        ).let { all -> if (only == null) all else all.filter { it == only }.ifEmpty { all } }
    return if (ability.actor == Actor.FACTION) {
        factionClaim(role.faction, actions, target, names)
    } else {
        role.name + " " + actionPhraseWithTargetSingular(actions, target, names)
    }
}

/**
 * Разбор ночи — полный, а не только список погибших. Пустые разделы не возвращаются вовсе:
 * тихая ночь должна выглядеть тихой, а не строкой из шести «нет».
 *
 * Это «Себе» из §8: роли и причины смерти живут здесь, а не над разделителем. Готовую фразу
 * столу собирает [nightAloud], и она знает про эту ночь ровно счёт.
 *
 * @param genders род по местам, только там, где он правда известен (`gendersBySeat`).
 *   Умолчания нет намеренно, ровно как у `seatFates`: `emptyMap()` означал бы «весь стол
 *   без рода» и вернулся бы молча, первым же вызовом, забывшим клуб.
 */
internal fun buildSections(
    outcome: NightOutcome,
    actions: List<NightAction>,
    players: List<PlayerState>,
    catalog: RoleCatalog,
    names: SeatNames,
    genders: Map<SeatNo, Gender>,
): List<Section> {
    /**
     * Роль игрока, согласованная с ним самим: «Тихушница проверила», «Лена · мирная».
     * Прилагательные по природе роли согласуются с человеком, а не с ролью (§8), и вторую
     * форму несёт сам каталог — `Role.nameFeminine`, а не список склоняемых на экране.
     */
    fun roleOf(seat: SeatNo): String? =
        players.firstOrNull { it.seat == seat }?.roleId
            ?.let(catalog::role)
            ?.let { roleNameFor(it.name, it.nameFeminine, genders[seat]) }

    fun roleNameOf(seat: SeatNo): String = roleOf(seat) ?: "?"

    /** Заявки данного действия на эту цель — блокировки и защита голосования несут
     * в `NightOutcome` только цель, а смерть не несёт и стрелявшего. Всё, чего в исходе
     * нет, ищется в самих заявках. */
    fun claimsOn(action: ActionKind, target: SeatNo): List<NightAction> =
        actions.filter { a ->
            a.target == target && catalog.role(a.roleId).abilities[a.abilityIndex].action == action
        }

    fun actorFor(action: ActionKind, target: SeatNo): SeatNo? =
        claimsOn(action, target).firstOrNull()?.actorSeat

    /**
     * Кто стрелял в эту цель — по способности, а не по `Death.by`: у коллективного
     * выстрела нет одной руки, и движок её больше не выдумывает. `FACTION` называется
     * фракцией, `SOLO` — своей ролью. Три заявки мафии — один стрелок «Мафия».
     */
    fun attackersOn(target: SeatNo): List<String> =
        claimsOn(ActionKind.ATTACK, target).map { a ->
            val role = catalog.role(a.roleId)
            if (role.abilities[a.abilityIndex].actor == Actor.FACTION) {
                factionActorNoun(role.faction)
            } else {
                role.name
            }
        }.distinct()

    val sections = mutableListOf<Section>()

    if (outcome.deaths.isNotEmpty()) {
        sections += Section(
            "Погибшие",
            // Порядок — по номеру места, как отдаёт движок. Не по времени и не по важности:
            // у одновременных атак порядка нет, и придумывать его экрану не из чего.
            outcome.deaths.sortedBy { it.seat.value }.map { death ->
                // Названы стрелявшие, а не место. Атаки одновременны — если их было
                // несколько, чья долетела, не знает никто, поэтому перечисляются все,
                // а не выбирается одна.
                //
                // Строка начинается с имени и на этом кончает про погибшего: «Погиб игрок 6
                // — Лена» называло человека дважды, номером и именем, а заголовок раздела
                // и так говорит «Погибшие». Глагол сюда не вернулся: «Погибла Лена» — это
                // заголовок экрана ([nightAloud]), и второй раз он тут не нужен.
                //
                // **Причина смерти осталась назывной, и это решение, а не недосмотр.**
                // «Убита мафией» просит творительный падеж от того, кто стрелял, а стрелявший —
                // это `Role.name` из редактора ролей: у него есть вторая форма (женская
                // именительная) и никакой третьей. Склонить «Красотку» в творительный экран
                // не может, а гнуть одну только фракцию значило бы печатать один и тот же
                // факт двумя разными фразами в одном списке.
                val attackers = attackersOn(death.seat)
                val by = when (attackers.size) {
                    0 -> null
                    1 -> "выстрел: ${attackers.single()}"
                    else -> "выстрелы: ${attackers.joinToString(", ")}"
                }
                listOfNotNull(names.nominative(death.seat), roleOf(death.seat), by).joinToString(" · ")
            },
        )
    }

    if (outcome.checks.isNotEmpty()) {
        sections += Section(
            title = "Проверки",
            lines = outcome.checks.map { check ->
                // Двоеточие вместо тире: ответ проверки — это её результат, а не второе имя цели.
                // Словарь тот же, что у мастера ночи, и это не экономия строки: у одного факта
                // одно имя, иначе ведущий сверяет «Мафии нет» из мастера с «Красным» отсюда (§8).
                deed(
                    who = roleNameOf(check.checkerSeat),
                    masculine = "проверил",
                    feminine = "проверила",
                    noun = "проверка",
                    target = check.target,
                    names = names,
                    gender = genders[check.checkerSeat],
                ) + ": " + checkVerdict(check.revealed, catalog)
            },
            // Врезка идёт **тем же проходом по тому же списку**: номер проверки и номер
            // строки — одно и то же число, и связь между ними не хранится, а получается.
            // Отдельный проход по `outcome.checks` дал бы её же ровно до первой правки,
            // после которой список строк собирался бы иначе, — и разъехались бы они молча.
            asides = outcome.checks.withIndex().mapNotNull { (index, check) ->
                maskedCheckAside(check, players, catalog, names, genders)?.let { index to it }
            }.toMap(),
        )
    }

    if (outcome.absorbed.isNotEmpty()) {
        sections += Section(
            "Поглощённые атаки",
            outcome.absorbed.map { a ->
                deed(
                    who = roleNameOf(a.by),
                    masculine = "закрыл",
                    feminine = "закрыла",
                    noun = "защита",
                    target = a.target,
                    names = names,
                    gender = genders[a.by],
                )
            },
        )
    }

    if (outcome.blocked.isNotEmpty()) {
        sections += Section(
            "Блокировки",
            outcome.blocked.sortedBy { it.value }.map { target ->
                val actor = actorFor(ActionKind.BLOCK, target)
                val who = actor?.let { roleNameOf(it) } ?: "Кто-то"
                // «Блокировал», а не «ходил к»: с именем это был бы дательный падеж, а второй
                // формы имени, кроме винительного, у игрока нет (см. `SeatNames`). Род теперь
                // берётся у игрока, а не у названия роли: «Путана» — слово женское, «Вор» —
                // мужское, и согласовывать глагол с ними значит говорить про роль, а не про
                // человека. Автора не нашли — рода тоже нет, и строка сама уходит в назывную.
                deed(
                    who = who,
                    masculine = "блокировал",
                    feminine = "блокировала",
                    noun = "блокировка",
                    target = target,
                    names = names,
                    gender = actor?.let { genders[it] },
                )
            },
        )
    }

    if (outcome.immortalitySpent.isNotEmpty()) {
        sections += Section(
            "Потраченное бессмертие",
            // Одно имя в строке: «у Глеба» — родительный падеж, которого у имени нет,
            // а заголовок раздела и так сказал, что именно сгорело.
            outcome.immortalitySpent.sortedBy { it.value }.map { seat -> names.nominative(seat) },
        )
    }

    if (outcome.voteProtected.isNotEmpty()) {
        sections += Section(
            "Защита от изгнания",
            outcome.voteProtected.sortedBy { it.value }.map { target ->
                val actor = actorFor(ActionKind.PROTECT_VOTE, target)
                val who = actor?.let { roleNameOf(it) } ?: "Кто-то"
                deed(
                    who = who,
                    masculine = "прикрыл",
                    feminine = "прикрыла",
                    noun = "прикрытие",
                    target = target,
                    names = names,
                    gender = actor?.let { genders[it] },
                    tail = "на завтра",
                )
            },
        )
    }

    return sections
}

/**
 * **Развязка партии, а не примечание: единственное место, где приложение объясняет,
 * почему проверка соврала.**
 *
 * Шериф проверил крёстного и услышал «Мафии нет». Игрок этого не узнает никогда, а ведущий
 * обязан понимать, что случилось, — иначе он не поймёт завтрашний день, в котором шериф
 * уверенно защищает чёрного, а стол уверенно ему верит.
 *
 * **Факт считается здесь, потому что `NightOutcome` его не несёт.** Движок кладёт в проверку
 * уже замаскированный ответ (`RevealedInfo.OfFaction` от своей `shownFaction`) и правду рядом
 * не пишет — и правильно не пишет: она проехала бы в мастер ночи, где ответ читают при столе.
 * Расхождение собирается из двух вещей, которые у разбора есть: что проверка **показала**
 * и кем цель **была**.
 *
 * Отсюда три «нет», и ни одно не крайний случай:
 *
 * - **Проверка на точную роль соврать не может.** `RevealedInfo.OfRole` называет тот самый
 *   идентификатор, который у цели и стоит: маскировка живёт в фракции, а не в имени роли.
 * - **Врезка говорит про эту ночь, а не про каталог.** Крёстный за столом — ещё не повод:
 *   пока проверяли не его, врать было нечему. Сравнивается ответ конкретной проверки
 *   с ролью её конкретной цели.
 * - **Сама маскировка — тоже не повод.** Роль, помеченная `SHOWS_AS_RED` и красная по
 *   фракции, показывает ровно то, что есть; расхождения нет, и врезки нет. Поэтому считается
 *   разница ответа и правды, а не наличие пассива: пассив — причина, врезка — про следствие,
 *   а следствие бывает пустым.
 *
 * **Макет писал «Шериф увидел не то, что есть», и глагол туда не встаёт.** Русское прошедшее
 * время без рода не бывает, а род проверяющего приложение знает не всегда — та же стена,
 * в которую упёрлась [deed]. Подлежащим встала сама проверка: слово известного рода,
 * согласовывать его не с кем. Заодно ушёл повтор: кто проверял, написано строкой выше,
 * и врезка стоит прямо под ней.
 *
 * Место без роли — рабочее состояние, а не сбой: движок такую проверку в исход не кладёт
 * вовсе, а собранный руками исход разбор переживает молча, как и соседние стадии.
 */
internal fun maskedCheckAside(
    check: CheckResult,
    players: List<PlayerState>,
    catalog: RoleCatalog,
    names: SeatNames,
    genders: Map<SeatNo, Gender>,
): String? {
    val shown = (check.revealed as? RevealedInfo.OfFaction)?.faction ?: return null
    val roleId = players.firstOrNull { it.seat == check.target }?.roleId ?: return null
    if (!catalog.contains(roleId)) return null
    val role = catalog.role(roleId)
    if (shown == role.faction) return null

    // Роль согласована с человеком, а не сама с собой: «Лена — Крёстная», «Глеб — Крёстный».
    // Вторую форму несёт каталог, как и везде в разборе.
    //
    // Тире — определение, «это есть то»: один из четырёх законных случаев §9г. Заменить его
    // нечем: двоеточие обещало бы перечисление, запятая — приложение.
    //
    // Цвет не назван, и не из осторожности: назвать роль — сказать больше, чем назвать
    // фракцию, а ответ проверки ведущий уже прочитал строкой выше и тем же словарём.
    val name = names.nominative(check.target)
    val roleName = roleNameFor(role.name, role.nameFeminine, genders[check.target])
    return "$name — $roleName. Проверка показала не то, что есть."
}

/**
 * «Шериф проверил Глеба» — строка о том, что один игрок сделал с другим.
 *
 * Три формы, и третья — не мужская на всякий случай. Русский глагол прошедшего времени
 * без рода не бывает вовсе, поэтому там, где род не спрошен, глагол уступает место
 * отглагольному существительному, а цель встаёт в именительный падеж: «Шериф, проверка —
 * Глеб». Приём тот же, что у судьбы в `over/Reveal.kt` («голосование, день 4»), и правило
 * одно на оба места: **если фраза требует данных, которых у приложения может не быть,
 * переписывается фраза** (§8).
 *
 * Родительного падежа тут нет и быть не может: у имени ровно две формы, именительная
 * и винительная (см. `SeatNames`). «Проверка Глеба» собралось бы верно, а «проверка Лену» —
 * на первом же женском имени, и разошлись бы они молча.
 *
 * [tail] — хвост, который у падежной формы стоит после имени, а у назывной после
 * существительного: «прикрыл Глеба **на завтра**» против «прикрытие **на завтра** — Глеб».
 *
 * **Прозвище приходит сюда третьей формой, а не четвёртой.** У места, названного прозвищем,
 * второй формы нет вовсе (`SeatNames.accusative` возвращает `null`), и падежные ветки
 * собрать не из чего — но собирать их и не нужно: назывная конструкция уже стоит здесь
 * ради неизвестного рода и цель ставит в именительный. Одна и та же стена, один и тот же
 * обход: если фраза требует данных, которых у приложения может не быть, переписывается
 * фраза (§8).
 */
private fun deed(
    who: String,
    masculine: String,
    feminine: String,
    noun: String,
    target: SeatNo,
    names: SeatNames,
    gender: Gender?,
    tail: String = "",
): String {
    fun words(vararg parts: String) = parts.filter { it.isNotBlank() }.joinToString(" ")
    val nominal = words("$who,", noun, tail, "—", names.nominative(target))
    val whom = names.accusative(target) ?: return nominal
    return GenderedPhrase(
        masculine = words(who, masculine, whom, tail),
        feminine = words(who, feminine, whom, tail),
        genderless = nominal,
    ).forGender(gender)
}

/**
 * «Вслух» — то, что ведущий читает столу, и подпись, по которой он это читает.
 *
 * Живёт рядом с «Себе» ([buildSections]) и отдельно от экрана по той же причине: разбор
 * ночи и карточка партии — два читателя одних и тех же фактов, и вторая копия этих правил
 * разошлась бы с первой молча.
 *
 * Разделение и есть смысл экрана (§8): **правда экрана и правда вслух — разные.** Роли
 * и причины смерти сюда не попадают вовсе — над разделителем только счёт, иначе вёрстка
 * сама предлагает произнести их целиком.
 */
data class NightAloud(
    /** Заголовок: «Эта ночь прошла тихо», «Погибла Лена», «Погибли двое». */
    val headline: String,
    /** «погибших 1 · живых 8» — единственное, что стоит над разделителем, кроме заголовка. */
    val counts: String,
    /** Готовая фраза столу, которую можно прочесть не думая. */
    val phrase: String,
)

/**
 * Ночь для стола. [players] берутся уже сведёнными: живых считает состояние после ночи,
 * а не до неё.
 *
 * @param genders род по местам (`gendersBySeat`) — им согласуется заголовок на одной смерти.
 *   Умолчания нет по той же причине, что у [buildSections].
 */
internal fun nightAloud(
    outcome: NightOutcome,
    players: List<PlayerState>,
    names: SeatNames,
    genders: Map<SeatNo, Gender>,
): NightAloud {
    val deaths = outcome.deaths.sortedBy { it.seat.value }
    return NightAloud(
        headline = headline(deaths.map { it.seat }, names, genders),
        counts = "погибших ${deaths.size} · живых ${players.count { it.alive }}",
        phrase = phrase(deaths.map { it.seat }, names),
    )
}

/**
 * Заголовок по числу погибших: 0 — строка из кода, 1 — имя, 2 и больше — счёт прописью (§8).
 *
 * **Две смерти ломали заголовок, свёрстанный ровно под одну.** «Погибла Лена и Кирилл»
 * не согласуется ни с чем; со второй смерти заголовок переходит на счёт, а имена уходят
 * во фразу [phrase], где они и нужны, и не повторяются 44-м кеглем над ней.
 *
 * На одной смерти род берётся у погибшего. Где его не спрашивали — **фраза меняет
 * подлежащее, а не замолкает**: «Ночь забрала Leo». Глагол согласуется с ночью, а не
 * с погибшим, и рода у него спрашивать не нужно; имя уходит в винительный, который
 * у приложения уже есть.
 *
 * Прежде на этом месте стояло одно имя — «назывное предложение», как это было названо.
 * На телефоне владельца оно выглядело так: «РАЗБОР НОЧИ · НОЧЬ 2», под ним крупно «Leo»,
 * под ним счёт. Заголовок, который сообщает ровно ноль, и соседняя ночь тут же говорит
 * «Погиб Ростислав» — читается это как недоделка, а не как приём.
 *
 * У прозвища винительного нет вовсе, и тогда работает тот же приём, что и в остальных
 * фразах: падежная связка уступает место назывной — «Ночь забрала: Шум».
 *
 * Прежнее условие было другим и молча врало: «Эта ночь прошла тихо» стояло на пустом
 * разборе, то есть на ночи, в которой не случилось **ничего**. Ночь с проверками и без
 * смертей не получала заголовка вовсе, хотя тихой она была ровно в том смысле, который
 * стол и слышит.
 */
private fun headline(deaths: List<SeatNo>, names: SeatNames, genders: Map<SeatNo, Gender>): String =
    when (deaths.size) {
        0 -> "Эта ночь прошла тихо"
        1 -> deaths.single().let { seat ->
            val name = names.nominative(seat)
            val gender = genders[seat]
            when {
                gender != null -> GenderedPhrase("Погиб $name", "Погибла $name", name).forGender(gender)
                else -> names.accusative(seat)?.let { "Ночь забрала $it" } ?: "Ночь забрала: $name"
            }
        }
        else -> COLLECTIVE.getOrNull(deaths.size - 2)?.let { "Погибли $it" } ?: "Погибших ${deaths.size}"
    }

/**
 * Собирательные числительные, именительный падеж. Дальше десяти их в русском практически
 * нет, а стол больше десяти за ночь не теряет; на всякий случай заголовок переходит
 * на назывное «Погибших 11», а не выдумывает слово.
 */
private val COLLECTIVE = listOf(
    "двое", "трое", "четверо", "пятеро", "шестеро", "семеро", "восьмеро", "девятеро", "десятеро",
)

/**
 * Готовая фраза столу. Подлежащее «город» единственное **и потому решает сразу две задачи**:
 * глагол не меняется ни при каком числе погибших и не требует их рода. Записано это правилом,
 * а не удачей: если фраза требует данных, которых у приложения может не быть, переписывается
 * фраза (§8).
 *
 * Имена стоят в винительном падеже, между последними — союз «и», между остальными запятые.
 * Нерусское имя не склоняется вовсе, и это забота самого правила (`club/Accusative.kt`):
 * «Город потерял Eva» — нормальная фраза, а «Evea» не бывает ни в каком падеже.
 *
 * **Прозвище второй формы не имеет, и тогда фраза переходит на перечисление:** «Ночью город
 * потерял: Шум и Лена.» Двоеточие здесь законно ровно потому, чем оно незаконно в определении
 * (`maskedCheckAside`): оно обещает перечисление — а после него и стоит перечисление,
 * и падеж в нём назывной у всех сразу.
 *
 * **У всех сразу — и это не мелочь.** Хватило бы одного прозвища на четверых, чтобы список
 * поехал в двух падежах: «потерял: Лену и Шум». Список из одного вечера обязан быть в одном
 * падеже, иначе ведущий читает его вслух и спотыкается на середине.
 */
private fun phrase(deaths: List<SeatNo>, names: SeatNames): String {
    if (deaths.isEmpty()) return "Ночью город никого не потерял."
    val declinable = deaths.all { names.declinable(it) }
    val spoken = deaths.map { if (declinable) checkNotNull(names.accusative(it)) else names.nominative(it) }
    val listed = if (spoken.size == 1) {
        spoken.single()
    } else {
        spoken.dropLast(1).joinToString(", ") + " и " + spoken.last()
    }
    return if (declinable) "Ночью город потерял $listed." else "Ночью город потерял: $listed."
}
