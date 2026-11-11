package me.strlnkv.mafia.app.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import me.strlnkv.mafia.app.R
import me.strlnkv.mafia.engine.Ability
import me.strlnkv.mafia.engine.ActionKind
import me.strlnkv.mafia.engine.Actor
import me.strlnkv.mafia.engine.Cadence
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.Passive
import me.strlnkv.mafia.engine.Reveals
import me.strlnkv.mafia.engine.Role
import me.strlnkv.mafia.engine.RoleCatalog

/**
 * Слова, которые собирают [roleBriefing]/[cadenceLabel]/[abilityVerb]/[passiveSelfLabel] —
 * все четыре плоские функции без `Context`, а сами слова нужны на четырёх экранах в трёх
 * разных пакетах (карточка раздачи, список ролей, редактор ролей, мастер ночи).
 *
 * **Task 19, Stage 3.** Название `ability_`, а не имя одного из четырёх экранов: слово живёт
 * здесь, в `common`, с тех пор как вообще существует ([[how-the-words-are-chosen#A word two screens say is written once]]), и ни один из четырёх — не первый
 * его автор. `AbilityWords` резолвится один раз вызывающим composable, тем же приёмом,
 * что и `ClubWords`, и передаётся дальше без умолчания — по той же причине, по которой
 * [catalog] в [roleBriefing] умолчания не имеет: язык карточки решает экран, а не эта функция,
 * и однажды уже подставленное по умолчанию английское имя роли в русскую карточку молчало
 * ровно до тех пор, пока это не заметили (Task 19, Stage 2).
 */
data class AbilityWords(
    val cadenceEveryNight: String,
    val cadenceOncePerGame: String,
    val briefingTonight: String,
    val briefingExtra: String,
    val briefingKnow: String,
    /** «Спишь. Тебя не будят.» — у роли совсем без заявок. */
    val sleepNoWake: String,
    /** «Отдельно %1$s» — вторая и следующие заявки, добавкой к первой. */
    val extraPrefix: String,
    /** «Просыпаешься вместе со своими и %1$s.» — открывающая фраза коллективной заявки. */
    val wakesWithFaction: String,
    /** « одного игрока» — общая цель заявки, с ведущим пробелом: глагол склеивается с ней без пробела между ними. */
    val targetOnePlayer: String,
    /** « от изгнания» — хвост заявки с `PROTECT_VOTE`, тем же приёмом. */
    val protectVoteTail: String,
    /** « и », с пробелами по обе стороны: соединяет глаголы общей заявки, «блокируешь%1$sзащищаешь». */
    val andConjunction: String,
    val verbAttack: String,
    val verbCheck: String,
    val verbBlock: String,
    val verbProtectNight: String,
    val verbProtectVote: String,
    /** «Узнаёшь его роль.» */
    val revealsExactRole: String,
    /** «Узнаёшь, %1$s ли он.» — общий шаблон и для `ROLE_MATCH`, и для `FACTION`. */
    val revealsWhetherTemplate: String,
    /** «Проверка покажет «%1$s».» */
    val checkShowsTemplate: String,
    val survivesFirstAttack: String,
    val immuneToBlock: String,
    val doubleVote: String,
)

/** Резолвит [AbilityWords] один раз — единственное место в файле с `stringResource` в scope. */
@Composable
fun abilityWords(): AbilityWords = AbilityWords(
    cadenceEveryNight = stringResource(R.string.ability_cadence_every_night),
    cadenceOncePerGame = stringResource(R.string.ability_cadence_once_per_game),
    briefingTonight = stringResource(R.string.ability_briefing_tonight),
    briefingExtra = stringResource(R.string.ability_briefing_extra),
    briefingKnow = stringResource(R.string.ability_briefing_know),
    sleepNoWake = stringResource(R.string.ability_sleep_no_wake),
    extraPrefix = stringResource(R.string.ability_extra_prefix),
    wakesWithFaction = stringResource(R.string.ability_wakes_with_faction),
    targetOnePlayer = stringResource(R.string.ability_target_one_player),
    protectVoteTail = stringResource(R.string.ability_protect_vote_tail),
    andConjunction = stringResource(R.string.ability_and_conjunction),
    verbAttack = stringResource(R.string.ability_verb_attack),
    verbCheck = stringResource(R.string.ability_verb_check),
    verbBlock = stringResource(R.string.ability_verb_block),
    verbProtectNight = stringResource(R.string.ability_verb_protect_night),
    verbProtectVote = stringResource(R.string.ability_verb_protect_vote),
    revealsExactRole = stringResource(R.string.ability_reveals_exact_role),
    revealsWhetherTemplate = stringResource(R.string.ability_reveals_whether_template),
    checkShowsTemplate = stringResource(R.string.ability_check_shows_template),
    survivesFirstAttack = stringResource(R.string.ability_survives_first_attack),
    immuneToBlock = stringResource(R.string.ability_immune_to_block),
    doubleVote = stringResource(R.string.ability_double_vote),
)

/**
 * Как часто способность можно применить — словами.
 *
 * Живёт в `common`, а не в словаре ночи: спрашивают об этом двое, и они в разных пакетах —
 * подпись действия у мастера ночи и переключатель «Как часто» в редакторе ролей. Слова
 * стояли в редакторе строкой, и второй экран, написавший их заново, разошёлся бы с первым
 * молча ([[how-the-words-are-chosen#A word two screens say is written once]]: словарь берётся из кода).
 *
 * Строчная буква, потому что чаще всего строка идёт хвостом: «Стреляет · один раз за партию».
 * Кому нужна заглавная, поднимает первую букву сам — тем же `replaceFirstChar`, что и
 * `actionLabel`.
 */
fun cadenceLabel(cadence: Cadence, words: AbilityWords): String = when (cadence) {
    Cadence.EVERY_NIGHT -> words.cadenceEveryNight
    Cadence.ONCE_PER_GAME -> words.cadenceOncePerGame
}

// ── Карточка показа роли: три строки инструкции ──────────────────────────────────

/**
 * Что игрок читает на карточке показа роли (макет 05b).
 *
 * **У игрока две секунды и один взгляд**, и за них он должен понять не только кто он,
 * но и что ему делать ночью. Отсюда три строки, и метки у них — «Ночью», «И ещё», «Знай»,
 * а не «Способность 1 / Способность 2 / Пассив»: игрок читает инструкцию, а не карточку
 * из справочника.
 *
 * Обращение на «ты» ([[how-the-words-are-chosen#One person is addressed, informally]]) и **второе лицо во всех трёх строках** — единственное, чем этот
 * словарь отличается от соседних. Мастер ночи говорит о носителе роли в третьем лице
 * («Стреляет», «переживает первый выстрел»), потому что читает его ведущий; здесь текст
 * читает сам носитель, и «стреляет» на его карточке означало бы кого-то другого.
 *
 * [tonight] и [know] есть у **любой** роли, включая мирного: строка, пропадающая узлом,
 * неотличима от «здесь ничего и не было», а «ночью спишь» и «проверка покажет» — сведения,
 * а не пустота. [extra] пусто у большинства ролей, и это отсутствие настоящее: у роли
 * с одной способностью второй нет.
 */
data class RoleBriefing(val tonight: String, val extra: String?, val know: String)

/**
 * Метки трёх строк.
 *
 * **«Дополнительно», а не «И ещё».** Метка стала заголовком над текстом, а не подписью
 * сбоку, и в этой роли «И ещё» звучит не названием раздела, а продолжением предыдущей
 * фразы — то есть ровно тем, чем заголовок быть не должен.
 *
 * **Task 19, Stage 3.** Метки читаются из [AbilityWords] и больше не `const val`: значение
 * ресурса известно только composable, а объявление константы — на этапе компиляции.
 * [briefingLabels] заменяет прежние `BRIEFING_TONIGHT`/`BRIEFING_EXTRA`/`BRIEFING_KNOW`
 * тем же порядком.
 */
fun briefingLabels(words: AbilityWords): List<String> =
    listOf(words.briefingTonight, words.briefingExtra, words.briefingKnow)

/**
 * Три строки карточки для роли [role].
 *
 * Способности разбиты на **заявки**, а не перечислены по одной: у красотки их две
 * (блок и защита), но `sharesTargetWith` говорит, что цель у них общая, — за столом
 * это один жест и одна фраза, и «Отдельно защищаешь» было бы враньём про вторую заявку,
 * которой нет. Та же группировка, что у `actionPhraseWithTargetSingular` на доске.
 *
 * Первая заявка — «Ночью», остальные — «И ещё». Порядок берётся из `abilities` как есть:
 * у всех встроенных ролей первой стоит та способность, с которой роль встречает ночь.
 *
 * [catalog] обязателен и умолчания не имеет: `RoleCatalog.builtIn()` без довода — английский
 * каталог сборки (Task 19, Stage 2), а карточку читает игрок на телефоне ведущего, чей язык
 * решает экран, а не эта функция. Умолчание однажды уже подставило английское имя шерифа
 * в русскую карточку дона молча — здесь тому, кто забыл каталог, вместо этого не даёт
 * собраться компилятор. [words] обязателен по той же причине и тем же способом (Task 19,
 * Stage 3): язык карточки решает экран, а не эта функция.
 *
 * [factionWords] is required for the same reason: "Know" names the check's verdict through
 * [factionVerdict], which moved onto `stringResource` the same way (Task 19, Stage 3).
 */
fun roleBriefing(role: Role, catalog: RoleCatalog, words: AbilityWords, factionWords: FactionWords): RoleBriefing {
    val claims = role.abilities.groupClaims()
    return RoleBriefing(
        tonight = claims.firstOrNull()?.let { tonightLine(it, catalog, words, factionWords) } ?: words.sleepNoWake,
        extra = claims.drop(1).takeIf { it.isNotEmpty() }
            ?.joinToString(" ") { claim ->
                String.format(words.extraPrefix, sentences(claim, catalog, words, factionWords).joinToString(" ").replaceFirstChar(Char::lowercase))
            },
        know = knowLine(role, words, factionWords),
    )
}

/**
 * Заявки роли: ведущая способность и те, что берут у неё цель.
 *
 * Ссылка на несуществующий номер и ссылка на себя сюда не доезжают — за этим следит
 * `RoleValidator`, — но группировка их переживает: способность со сломанной ссылкой
 * становится собственной заявкой, а не теряется.
 */
private fun List<Ability>.groupClaims(): List<List<Ability>> {
    val order = indices.filter { this[it].sharesTargetWith.let { to -> to == null || to !in indices || to == it } }
    return order.map { leader ->
        listOf(this[leader]) + indices.filter { it != leader && this[it].sharesTargetWith == leader }.map { this[it] }
    }
}

/**
 * «Ночью» — что происходит, когда игрока будят.
 *
 * Коллективная заявка говорит, что игрок встаёт не один, и знать это важнее самого
 * выстрела — с этого начинается вся игра чёрных. Одиночная не называет никого и обходится
 * без «просыпаешься»: метка слева уже сказала, что речь про ночь.
 *
 * **Фракция тут не называется, и это не потеря.** Своих игрок увидит глазами через секунду,
 * а имя фракции на карточке уже стоит дважды: строкой под названием роли и выводом проверки
 * в «Знай». Назвать её тут третий раз пришлось бы новым падежом, то есть шестым словарём
 * фракции, — а именно так разъехались первые три (`FactionLabelTest`).
 */
private fun tonightLine(claim: List<Ability>, catalog: RoleCatalog, words: AbilityWords, factionWords: FactionWords): String {
    val opening = if (claim.first().actor == Actor.FACTION) {
        String.format(words.wakesWithFaction, claimPhrase(claim, words))
    } else {
        sentences(claim, catalog, words, factionWords).first()
    }
    return (listOf(opening) + sentences(claim, catalog, words, factionWords).drop(1)).joinToString(" ")
}

/** Заявка предложениями: что делаешь, что узнаёшь, как часто. */
private fun sentences(claim: List<Ability>, catalog: RoleCatalog, words: AbilityWords, factionWords: FactionWords): List<String> = listOfNotNull(
    claimPhrase(claim, words).replaceFirstChar(Char::uppercase) + ".",
    revealsSentence(claim, catalog, words, factionWords),
    cadenceSentence(claim.first(), words),
)

/**
 * Глаголы заявки с общей целью — одной фразой: «блокируешь и защищаешь одного игрока».
 *
 * Цель называется один раз и достаётся всем глаголам сразу: падеж у них общий, винительный.
 * Глагол с предлогом уходит в конец — иначе собирается «стреляешь в и защищаешь». Ровно
 * то же правило и по той же причине держит строку заявки на доске.
 */
private fun claimPhrase(claim: List<Ability>, words: AbilityWords): String {
    val verbs = claim.sortedBy { it.action == ActionKind.ATTACK }.map { abilityVerb(it.action, words) }
    val tail = if (claim.any { it.action == ActionKind.PROTECT_VOTE }) words.protectVoteTail else ""
    return verbs.joinToString(words.andConjunction) + words.targetOnePlayer + tail
}

/**
 * Глагол способности во **втором лице**: карточку читает сам носитель роли.
 *
 * Блокировка названа «блокируешь», а не «идёшь», и это тот же выбор, что уже сделан
 * на доске: «идёт» произносят вслух за столом и цели в себе не несёт, а записанная строка
 * управляет винительным падежом. Карточка — запись, а не реплика.
 */
fun abilityVerb(action: ActionKind, words: AbilityWords): String = when (action) {
    ActionKind.ATTACK -> words.verbAttack
    ActionKind.CHECK -> words.verbCheck
    ActionKind.BLOCK -> words.verbBlock
    ActionKind.PROTECT_NIGHT -> words.verbProtectNight
    ActionKind.PROTECT_VOTE -> words.verbProtectVote
}

/**
 * Что проверка приносит носителю. Слово «мафия» берётся у `factionVerdict` — того самого
 * словаря, которым приложение отвечает на проверку ([[how-the-words-are-chosen#One fact has one name, and a verdict is not a colour]]): игрок читает на карточке ровно
 * то слово, которое ведущий назовёт ему ночью.
 */
private fun revealsSentence(claim: List<Ability>, catalog: RoleCatalog, words: AbilityWords, factionWords: FactionWords): String? {
    val check = claim.firstOrNull { it.action == ActionKind.CHECK } ?: return null
    return when (check.reveals) {
        Reveals.EXACT_ROLE -> words.revealsExactRole
        // Вопрос называется **целиком**: «узнаёшь, шериф ли он» — теми же словами,
        // какими ведущий объявит ответ ночью. «Узнаёшь, совпало ли» не сказало бы,
        // о чём вопрос, а у разных ролей он разный. Имя искомой роли берётся из каталога:
        // ведущий вправе переименовать шерифа, и карточка обязана назвать его так же,
        // как назовёт ночь.
        Reveals.ROLE_MATCH -> check.seeks
            ?.let { String.format(words.revealsWhetherTemplate, catalog.role(it).name.lowercase()) }
        // The mid-sentence form, not `.lowercase()` over `factionVerdict` — the same rule
        // as `RoleListScreen.describe()` (Task 19, Stage 3).
        Reveals.FACTION -> String.format(words.revealsWhetherTemplate, factionWords.verdictMidBlack)
        null -> null
    }
}

/**
 * Частота — только когда она новость.
 *
 * `EVERY_NIGHT` не печатается вовсе: метка «Ночью» уже это и сказала, а «каждую ночь»
 * рядом с ней съедало бы одну из двух секунд. **Третьего значения у частоты нет** —
 * «одна проверка за ночь» из макета 05b не собирается из `Cadence` и здесь не появляется.
 */
private fun cadenceSentence(ability: Ability, words: AbilityWords): String? = when (ability.cadence) {
    Cadence.EVERY_NIGHT -> null
    Cadence.ONCE_PER_GAME -> cadenceLabel(Cadence.ONCE_PER_GAME, words).replaceFirstChar(Char::uppercase) + "."
}

/**
 * «Знай» — что о носителе узнают другие.
 *
 * Первым предложением всегда стоит вывод проверки, и он один и тот же и у крёстного,
 * и у мирного: маскировка — не отдельное сообщение, а другое значение того же вывода.
 * Пока строка про маскировку стояла добавкой к настоящей фракции, карточка крёстного
 * говорила про него две противоположные вещи подряд.
 */
private fun knowLine(role: Role, words: AbilityWords, factionWords: FactionWords): String = listOfNotNull(
    String.format(words.checkShowsTemplate, factionVerdict(checkShowsFaction(role), factionWords)),
    passiveSelfLabel(role.passive, words),
).joinToString(" ")

/**
 * Какой фракцией носитель видится проверке.
 *
 * Копия правила, которое считает `NightResolver`, — и копия сознательная: функция там
 * приватная, а карточка обязана обещать ровно то, что ночью произойдёт. Расхождение
 * ловится тестом, который прогоняет настоящую проверку через движок и сверяет ответ
 * с этой строкой, а не сверяет две таблицы глазами.
 *
 * Без `else`: новый пассив-маскировка должен ломать сборку, а не проходить мимо.
 */
private fun checkShowsFaction(role: Role): Faction = when (role.passive) {
    Passive.SHOWS_AS_RED -> Faction.RED
    Passive.SHOWS_AS_BLACK -> Faction.BLACK
    Passive.NONE,
    Passive.SURVIVES_FIRST_ATTACK,
    Passive.IMMUNE_TO_BLOCK,
    Passive.DOUBLE_VOTE -> role.faction
}

/**
 * Особенность роли **носителю**, а не ведущему.
 *
 * Список ролей говорит «переживает первый выстрел» — там роль третье лицо в перечислении.
 * Здесь она второе лицо и адресат, и общего текста у двух словарей быть не может.
 *
 * Маскировка сюда не попадает: её уже сказал вывод проверки строкой выше, и повторять
 * значило бы напечатать один факт дважды разными словами.
 */
fun passiveSelfLabel(passive: Passive, words: AbilityWords): String? = when (passive) {
    Passive.NONE, Passive.SHOWS_AS_RED, Passive.SHOWS_AS_BLACK -> null
    Passive.SURVIVES_FIRST_ATTACK -> words.survivesFirstAttack
    Passive.IMMUNE_TO_BLOCK -> words.immuneToBlock
    Passive.DOUBLE_VOTE -> words.doubleVote
}
