package me.strlnkv.mafia.app.night

import me.strlnkv.mafia.app.common.SeatNames
import me.strlnkv.mafia.engine.ActionKind
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.RevealedInfo
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.SeatNo

/**
 * Русские подписи для ночи в одном месте — доска, мастер и разбор берут отсюда,
 * чтобы «Мафия стреляет» на шаге и «Мафия стреляет в Лену» на доске не разъехались
 * в двух независимо написанных строках.
 */

/**
 * Как называется фракция, когда ходит целиком. Чёрные за столом — «Мафия», а не
 * «Чёрные»: роль-представитель между ночами не закреплена, поэтому цвет был
 * единственным честным словом, но говорят не так.
 *
 * Слово единственного числа, и глагол к нему согласуют `wakeVerb`, `actionLabel` и
 * `factionClaim` через `factionActorIsSingular` — чтобы «Мафия стреляют» не собралось
 * где-нибудь заново.
 *
 * Это **имя группы, которая ходит**, а не ответ на вопрос «кто он». Отвечает [checkVerdict],
 * и словарь у него свой: там «Мафии нет» стоит против «Мафия», а тут против «Мафия» стоит
 * «Красные» — потому что красные просыпаются группой и звать её по-другому нечем.
 */
fun factionActorNoun(faction: Faction): String = when (faction) {
    Faction.RED -> "Красные"
    Faction.BLACK -> "Мафия"
    Faction.NEUTRAL -> "Нейтралы"
}

/**
 * Согласуется ли слово фракции с глаголом единственного числа. Публично, потому что реплика
 * мастера разнесена по двум строкам (§7): глагол пробуждения стоит отдельно от имени группы,
 * и согласовать их внутри одной функции больше нельзя.
 */
fun factionActorIsSingular(faction: Faction): Boolean = when (faction) {
    Faction.BLACK -> true
    Faction.RED, Faction.NEUTRAL -> false
}

/**
 * Верхняя строка реплики — та, что произносят первой. Тише и мельче имени группы под ней:
 * ведущий поднимает глаза на середине фразы и должен поймать именно имя (§7).
 */
fun wakeVerb(singular: Boolean): String = if (singular) "Просыпается" else "Просыпаются"

/**
 * Подпись действия под репликой: «Стреляет», «Лечит». С заглавной и без цели — цель
 * спрашивает вопрос строкой ниже, а не эта подпись.
 */
fun actionLabel(action: ActionKind, singular: Boolean): String {
    val verb = if (singular) actionVerbSingular(action) else actionVerbPlural(action)
    return verb.replaceFirstChar { it.uppercase() }
}

/** Та же реплика с целью — строка коллективной заявки на доске. */
fun factionClaim(faction: Faction, action: ActionKind, target: SeatNo, names: SeatNames): String =
    factionClaim(faction, listOf(action), target, names)

/** Та же строка, когда следствий у одной заявки несколько (см. `actionPhraseWithTargetSingular`). */
fun factionClaim(faction: Faction, actions: List<ActionKind>, target: SeatNo, names: SeatNames): String {
    val phrase = if (factionActorIsSingular(faction)) {
        actionPhraseWithTargetSingular(actions, target, names)
    } else {
        actionPhraseWithTargetPlural(actions, target, names)
    }
    return "${factionActorNoun(faction)} $phrase"
}

/** Вопрос ведущему на шаге — единственное число, обращение к носителю. */
fun questionFor(action: ActionKind): String = when (action) {
    ActionKind.ATTACK -> "Кого стреляют?"
    ActionKind.CHECK -> "Кого проверяешь?"
    ActionKind.BLOCK -> "К кому идёшь?"
    ActionKind.PROTECT_NIGHT -> "Кого лечишь?"
    ActionKind.PROTECT_VOTE -> "Кого прикрываешь на голосовании?"
}

/** Реплика коллективного шага — множественное число, фракция плюс действие. */
fun actionVerbPlural(action: ActionKind): String = when (action) {
    ActionKind.ATTACK -> "стреляют"
    ActionKind.CHECK -> "проверяют"
    ActionKind.BLOCK -> "идут"
    ActionKind.PROTECT_NIGHT -> "защищают"
    ActionKind.PROTECT_VOTE -> "прикрывают"
}

/** То же самое, единственное число — для фракции, названной словом в единственном. */
fun actionVerbSingular(action: ActionKind): String = when (action) {
    ActionKind.ATTACK -> "стреляет"
    ActionKind.CHECK -> "проверяет"
    ActionKind.BLOCK -> "идёт"
    ActionKind.PROTECT_NIGHT -> "защищает"
    ActionKind.PROTECT_VOTE -> "прикрывает"
}

/**
 * Строка заявки на доске, множественное число — коллективный шаг с целью.
 *
 * Цель называется именем, а номер остаётся только там, где имени нет (§9г). Имя стоит
 * в винительном падеже, потому что четыре глагола из пяти им управляют.
 *
 * Пятый — `BLOCK`, и он единственный, кому пришлось сменить слово. «Идёт к месту 3» с именем
 * становится «идёт к Глебу», а это дательный падеж; третьей формы имени у игрока нет,
 * и вывести её на месте значит выдумать. Заявка говорит «блокирует» — тем самым словом,
 * которым приложение называет эту способность в списке ролей.
 *
 * Реплика шага и вопрос ведущему при этом остались в прежнем «идёт»: они произносятся вслух
 * за столом, где «Путана идёт» — то, как эту роль зовут, и цели в себе не несут вовсе,
 * то есть падежа не требуют. Расходятся здесь не слова про одно и то же, а разговор
 * с игроком и запись для ведущего.
 */
fun actionPhraseWithTargetPlural(action: ActionKind, target: SeatNo, names: SeatNames): String =
    actionPhraseWithTargetPlural(listOf(action), target, names)

/** То же самое, единственное число — шаг `SOLO` с целью. */
fun actionPhraseWithTargetSingular(action: ActionKind, target: SeatNo, names: SeatNames): String =
    actionPhraseWithTargetSingular(listOf(action), target, names)

/**
 * **Одна заявка, несколько следствий — одна строка:** «блокирует и защищает Глеба».
 *
 * Так ходит красотка: указывает на одного, и выбранный этой ночью не пользуется
 * способностями и не может быть убит. Двумя строками на одно и то же место ведущий
 * читал бы это как два совпавших хода, а ход один.
 *
 * Имя стоит один раз и достаётся всем глаголам сразу — падеж у них общий, винительный.
 * Глагол с предлогом («стреляет в») уходит в конец: имя обязано стоять сразу за ним,
 * иначе собирается «стреляет в и проверяет Глеба». Порядок глаголов в строке ничего
 * не говорит об очерёдности стадий — её знает движок, а не эта фраза.
 */
fun actionPhraseWithTargetSingular(actions: List<ActionKind>, target: SeatNo, names: SeatNames): String =
    phrase(actions, target, names, plural = false)

/** То же для множественного числа — коллективная заявка с несколькими следствиями. */
fun actionPhraseWithTargetPlural(actions: List<ActionKind>, target: SeatNo, names: SeatNames): String =
    phrase(actions, target, names, plural = true)

/**
 * **Место, названное прозвищем, разворачивает строку в назывную:** «Мафия стреляет, цель — Шум».
 *
 * Второй формы у прозвища нет (`SeatNames.accusative` возвращает `null`), а придумать её здесь
 * значило бы придумать её везде. Приём тот же, которым разбор обходит неизвестный род
 * (`NightBreakdown.deed`): падежная связка уступает место назывной, и цель встаёт
 * в именительный.
 *
 * Слово «цель» названо, а не подразумевается знаком: «Мафия стреляет — Шум» на доске, где
 * строки читают по одной и быстро, прочиталось бы как «Шум стреляет». Двоеточие после него —
 * подпись к значению, та же, что в «Под защитой: Лена»; тире на этом месте было бы двадцатым
 * в приложении и не сказало бы ничего сверх (§9г, `DashBudgetTest`). Глаголы при этом
 * остаются те же, и словарь у строки один.
 */
private fun phrase(
    actions: List<ActionKind>,
    target: SeatNo,
    names: SeatNames,
    plural: Boolean,
): String {
    val ordered = actions.sortedBy { needsPreposition(it) }
    val whom = names.accusative(target)
        ?: return ordered.joinToString(" и ") { nominalVerb(it, plural) } +
            ", цель: " + names.nominative(target)
    return ordered.joinToString(" и ") { if (plural) verbPlural(it) else verbSingular(it) } + " " + whom
}

/**
 * Тот же глагол без предлога. Предлог управляет падежом, а в назывной конструкции падежа нет
 * вовсе: «стреляет в, цель — Шум» не собирается ни во что. Словарь при этом остаётся один —
 * предлог снимается тем же признаком, которым он и ставится.
 */
private fun nominalVerb(action: ActionKind, plural: Boolean): String {
    val verb = if (plural) verbPlural(action) else verbSingular(action)
    return if (needsPreposition(action)) verb.removeSuffix(" в") else verb
}

/** Единственный глагол заявки, которому мало винительного падежа: «стреляет **в** Глеба». */
private fun needsPreposition(action: ActionKind): Boolean = action == ActionKind.ATTACK

private fun verbSingular(action: ActionKind): String = when (action) {
    ActionKind.ATTACK -> "стреляет в"
    ActionKind.CHECK -> "проверяет"
    ActionKind.BLOCK -> "блокирует"
    ActionKind.PROTECT_NIGHT -> "защищает"
    ActionKind.PROTECT_VOTE -> "прикрывает"
}

private fun verbPlural(action: ActionKind): String = when (action) {
    ActionKind.ATTACK -> "стреляют в"
    ActionKind.CHECK -> "проверяют"
    ActionKind.BLOCK -> "блокируют"
    ActionKind.PROTECT_NIGHT -> "защищают"
    ActionKind.PROTECT_VOTE -> "прикрывают"
}

/**
 * **Как называется фракция игрока — одним словарём на всё приложение.** То, что видит шериф
 * или дон на шаге проверки, то же самое стоит в разборе ночи и в карточке партии.
 *
 * Словарь **выводом, а не цветом** (§8): «Мафия», «Мафии нет», «Нейтрал».
 *
 * Одного довода про «десять смотрящих» на это не хватало: он про мастера ночи, который
 * читают вслух и сразу, и к приватному разбору после факта не применяется. Решают два других.
 *
 * Первый: **у одного факта одно имя.** Ведущий учит словарь один раз, и держать «Мафии нет»
 * в мастере, а «Красный» в разборе — значит заставить его сверять одно с другим в час ночи.
 *
 * Второй, и он арифметический: **цветовой словарь не покрывает предметную область.**
 * У нейтрала цвета, который надо переводить, нет вовсе, и на его месте всё равно стоял бы
 * вывод. «Мафия / Мафии нет / Нейтрал» отвечает на один вопрос тремя ответами;
 * «Чёрный / Красный / Нейтрал» смешивает два цвета и один вывод.
 *
 * Проверка на **точную роль** сюда не попадает: `RevealedInfo.OfRole` называет роль по имени
 * и цвета не касается вовсе — переводить там нечего.
 *
 * Для крёстного `revealed` уже `RevealedInfo.OfFaction(RED)` — движок посчитал маскировку
 * заранее (§6, момент 2), тут её не перепроверяют и не дописывают правду рядом.
 */
fun checkVerdict(revealed: RevealedInfo, catalog: RoleCatalog): String = when (revealed) {
    is RevealedInfo.OfFaction -> factionVerdict(revealed.faction)
    is RevealedInfo.OfRole -> catalog.role(revealed.roleId).name
    // **Тот же словарь, что у шерифа, только про роль.** Дон спрашивает «шериф ли это»,
    // и ведущий обязан прочитать ответ вслух не задумываясь: «Шериф» или «Шерифа нет».
    // Имя роли берётся из каталога **той** партии — ведущий мог переименовать её с тех пор.
    is RevealedInfo.Match -> roleVerdict(catalog.role(revealed.sought).name, revealed.matched)
}

/**
 * Ответ на вопрос об одной роли: **«Шериф» или «Не шериф»**.
 *
 * Форма выбрана отрицанием, а не родительным падежом, и это не вкус. У мафии пара
 * «Мафия / Мафии нет» написана руками и верна навсегда; у роли имя приходит **из каталога**,
 * в том числе самодельное, и склонять его в коде нечем: «Шерифа нет» получается приписыванием
 * буквы, а «Красоткаа нет» — тем же приписыванием. Отрицание работает с любым именем,
 * которое ведущий заведёт.
 *
 * «Да» и «нет» были бы ещё короче и хуже: они не называют, о чём вопрос, а вопрос
 * у разных ролей разный.
 */
fun roleVerdict(roleName: String, matched: Boolean): String =
    if (matched) roleName else "Не ${roleName.replaceFirstChar(Char::lowercase)}"

/** Три ответа на один вопрос — сам словарь, отдельно от того, что в него попало. */
fun factionVerdict(faction: Faction): String = when (faction) {
    Faction.RED -> "Мафии нет"
    Faction.BLACK -> "Мафия"
    Faction.NEUTRAL -> "Нейтрал"
}
