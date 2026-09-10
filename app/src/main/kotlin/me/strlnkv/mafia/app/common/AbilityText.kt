package me.strlnkv.mafia.app.common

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
 * Как часто способность можно применить — словами.
 *
 * Живёт в `common`, а не в словаре ночи: спрашивают об этом двое, и они в разных пакетах —
 * подпись действия у мастера ночи и переключатель «Как часто» в редакторе ролей. Слова
 * стояли в редакторе строкой, и второй экран, написавший их заново, разошёлся бы с первым
 * молча (§10а: словарь берётся из кода).
 *
 * Строчная буква, потому что чаще всего строка идёт хвостом: «Стреляет · один раз за партию».
 * Кому нужна заглавная, поднимает первую букву сам — тем же `replaceFirstChar`, что и
 * `actionLabel`.
 */
fun cadenceLabel(cadence: Cadence): String = when (cadence) {
    Cadence.EVERY_NIGHT -> "каждую ночь"
    Cadence.ONCE_PER_GAME -> "один раз за партию"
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
 * Обращение на «ты» (§9г) и **второе лицо во всех трёх строках** — единственное, чем этот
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
 */
const val BRIEFING_TONIGHT = "Ночью"
const val BRIEFING_EXTRA = "Дополнительно"
const val BRIEFING_KNOW = "Знай"

val BRIEFING_LABELS = listOf(BRIEFING_TONIGHT, BRIEFING_EXTRA, BRIEFING_KNOW)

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
 * собраться компилятор.
 */
fun roleBriefing(role: Role, catalog: RoleCatalog): RoleBriefing {
    val claims = role.abilities.groupClaims()
    return RoleBriefing(
        tonight = claims.firstOrNull()?.let { tonightLine(it, catalog) } ?: "Спишь. Тебя не будят.",
        extra = claims.drop(1).takeIf { it.isNotEmpty() }
            ?.joinToString(" ") { claim -> "Отдельно ${sentences(claim, catalog).joinToString(" ").replaceFirstChar(Char::lowercase)}" },
        know = knowLine(role),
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
private fun tonightLine(claim: List<Ability>, catalog: RoleCatalog): String {
    val opening = if (claim.first().actor == Actor.FACTION) {
        "Просыпаешься вместе со своими и ${claimPhrase(claim)}."
    } else {
        sentences(claim, catalog).first()
    }
    return (listOf(opening) + sentences(claim, catalog).drop(1)).joinToString(" ")
}

/** Заявка предложениями: что делаешь, что узнаёшь, как часто. */
private fun sentences(claim: List<Ability>, catalog: RoleCatalog): List<String> = listOfNotNull(
    claimPhrase(claim).replaceFirstChar(Char::uppercase) + ".",
    revealsSentence(claim, catalog),
    cadenceSentence(claim.first()),
)

/**
 * Глаголы заявки с общей целью — одной фразой: «блокируешь и защищаешь одного игрока».
 *
 * Цель называется один раз и достаётся всем глаголам сразу: падеж у них общий, винительный.
 * Глагол с предлогом уходит в конец — иначе собирается «стреляешь в и защищаешь». Ровно
 * то же правило и по той же причине держит строку заявки на доске.
 */
private fun claimPhrase(claim: List<Ability>): String {
    val verbs = claim.sortedBy { it.action == ActionKind.ATTACK }.map { abilityVerb(it.action) }
    val tail = if (claim.any { it.action == ActionKind.PROTECT_VOTE }) " от изгнания" else ""
    return verbs.joinToString(" и ") + " одного игрока" + tail
}

/**
 * Глагол способности во **втором лице**: карточку читает сам носитель роли.
 *
 * Блокировка названа «блокируешь», а не «идёшь», и это тот же выбор, что уже сделан
 * на доске: «идёт» произносят вслух за столом и цели в себе не несёт, а записанная строка
 * управляет винительным падежом. Карточка — запись, а не реплика.
 */
fun abilityVerb(action: ActionKind): String = when (action) {
    ActionKind.ATTACK -> "стреляешь в"
    ActionKind.CHECK -> "проверяешь"
    ActionKind.BLOCK -> "блокируешь"
    ActionKind.PROTECT_NIGHT -> "защищаешь"
    ActionKind.PROTECT_VOTE -> "прикрываешь"
}

/**
 * Что проверка приносит носителю. Слово «мафия» берётся у `factionVerdict` — того самого
 * словаря, которым приложение отвечает на проверку (§8): игрок читает на карточке ровно
 * то слово, которое ведущий назовёт ему ночью.
 */
private fun revealsSentence(claim: List<Ability>, catalog: RoleCatalog): String? {
    val check = claim.firstOrNull { it.action == ActionKind.CHECK } ?: return null
    return when (check.reveals) {
        Reveals.EXACT_ROLE -> "Узнаёшь его роль."
        // Вопрос называется **целиком**: «узнаёшь, шериф ли он» — теми же словами,
        // какими ведущий объявит ответ ночью. «Узнаёшь, совпало ли» не сказало бы,
        // о чём вопрос, а у разных ролей он разный. Имя искомой роли берётся из каталога:
        // ведущий вправе переименовать шерифа, и карточка обязана назвать его так же,
        // как назовёт ночь.
        Reveals.ROLE_MATCH -> check.seeks
            ?.let { "Узнаёшь, ${catalog.role(it).name.lowercase()} ли он." }
        Reveals.FACTION -> "Узнаёшь, ${factionVerdict(Faction.BLACK).lowercase()} ли он."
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
private fun cadenceSentence(ability: Ability): String? = when (ability.cadence) {
    Cadence.EVERY_NIGHT -> null
    Cadence.ONCE_PER_GAME -> cadenceLabel(Cadence.ONCE_PER_GAME).replaceFirstChar(Char::uppercase) + "."
}

/**
 * «Знай» — что о носителе узнают другие.
 *
 * Первым предложением всегда стоит вывод проверки, и он один и тот же и у крёстного,
 * и у мирного: маскировка — не отдельное сообщение, а другое значение того же вывода.
 * Пока строка про маскировку стояла добавкой к настоящей фракции, карточка крёстного
 * говорила про него две противоположные вещи подряд.
 */
private fun knowLine(role: Role): String = listOfNotNull(
    "Проверка покажет «${factionVerdict(checkShowsFaction(role))}».",
    passiveSelfLabel(role.passive),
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
fun passiveSelfLabel(passive: Passive): String? = when (passive) {
    Passive.NONE, Passive.SHOWS_AS_RED, Passive.SHOWS_AS_BLACK -> null
    Passive.SURVIVES_FIRST_ATTACK -> "Первый выстрел тебя не убьёт."
    Passive.IMMUNE_TO_BLOCK -> "Тебя нельзя заблокировать."
    Passive.DOUBLE_VOTE -> "Твой голос считается за два."
}
