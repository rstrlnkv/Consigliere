package me.strlnkv.mafia.app.roles

import me.strlnkv.mafia.app.common.phaseTitle
import me.strlnkv.mafia.engine.Ability
import me.strlnkv.mafia.engine.ActionKind
import me.strlnkv.mafia.engine.Actor
import me.strlnkv.mafia.engine.Cadence
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.Passive
import me.strlnkv.mafia.engine.Priority
import me.strlnkv.mafia.engine.Reveals
import me.strlnkv.mafia.engine.Role
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.RoleFault
import me.strlnkv.mafia.engine.RoleId
import me.strlnkv.mafia.engine.RoleProblem
import me.strlnkv.mafia.engine.RoleValidator
import me.strlnkv.mafia.engine.TargetRule

/**
 * Способность, пока её заполняют. Приоритета здесь нет и быть не может: он выводится
 * из действия ([priorityOf]), и вводить его руками означало бы дать ведущему поставить
 * проверку после выстрела — то есть сломать ночь молча.
 */
data class AbilityDraft(
    val action: ActionKind = ActionKind.BLOCK,
    val reveals: Reveals? = null,
    val target: TargetRule = TargetRule.NOT_SELF,
    val cadence: Cadence = Cadence.EVERY_NIGHT,
    val actor: Actor = Actor.SOLO,
    /**
     * Общая цель с другой способностью (`Ability.sharesTargetWith`). Форма это поле пока
     * не спрашивает — редактор узнает о связке отдельной задачей, — но **проносит его
     * через себя**: иначе ведущий, открывший красотку хотя бы посмотреть, сохранил бы
     * роль, которая спрашивает цель дважды.
     */
    val sharesTargetWith: Int? = null,
) {
    /**
     * `reveals` гасится у всего, кроме проверки: поле осталось от прошлого выбора действия,
     * и тащить его дальше значило бы собрать роль, которую движок не выразит.
     */
    fun toAbility(): Ability = Ability(
        action = action,
        reveals = if (action == ActionKind.CHECK) reveals else null,
        target = target,
        cadence = cadence,
        actor = actor,
        priority = priorityOf(action),
        sharesTargetWith = sharesTargetWith,
    )

    companion object {
        fun of(ability: Ability): AbilityDraft = AbilityDraft(
            action = ability.action,
            reveals = ability.reveals,
            target = ability.target,
            cadence = ability.cadence,
            actor = ability.actor,
            sharesTargetWith = ability.sharesTargetWith,
        )
    }
}

/**
 * Роль, пока её заводят. Живёт отдельно от экрана, потому что правила формы — поведение,
 * а не вёрстка: их надо проверять, и проверяются они здесь.
 *
 * Идентификатор подставляется от названия ровно до первой правки руками — то же правило,
 * что у короткого имени игрока (`PlayerDraft`). Роль, поднятая из базы ([of]), считается
 * тронутой: её идентификатор уже лежит в записи, и переписывать его при переименовании
 * значило бы завести вторую роль вместо правки первой.
 */
data class RoleDraft(
    val id: String = "",
    val name: String = "",
    val nameFeminine: String = "",
    val faction: Faction = Faction.RED,
    val abilities: List<AbilityDraft> = emptyList(),
    val passive: Passive = Passive.NONE,
    val wakeOrder: Int = DEFAULT_WAKE_ORDER,
    /** Какая запись правится. `null` — роль заводится заново. */
    val editing: RoleId? = null,
    val idByHand: Boolean = false,
    /**
     * Форма правит встроенную роль, а не заводит свою. Флаг едет в `Role.builtIn`
     * и служит библиотеке заявленным намерением: «это перекрытие встроенной», а не
     * «своя роль, случайно назвавшаяся `sheriff`». Различить их по одному
     * идентификатору нельзя, а от различия зависит, чью роль ведущий увидит за столом.
     */
    val builtInOrigin: Boolean = false,
) {

    val canAddAbility: Boolean get() = abilities.size < MAX_ABILITIES

    /**
     * Whether there is a reason to refuse saving — without the words. `problem` builds its
     * text from this same condition, and `ready` takes no words at all: the form's fitness
     * does not depend on the language the reason is named in (Task 19, Stage 3).
     */
    private val hasFault: Boolean get() = name.isBlank() || id.isBlank() || idTakenByBuiltIn || fault() != null

    /**
     * A custom role reaching for a built-in role's id — the one fault `RoleValidator` cannot
     * see, since it judges `Role` alone and a plain `Role` does not say whether its id was
     * meant as an override. An override ([builtInOrigin]) is exempt: its id is frozen at
     * [withId] and is a built-in id by construction. The call mirrors
     * `CustomRoleRepository.kt:65` so the screen and `:data` read one source rather than two
     * copies of "is this id built in" (Task 19, Stage 5, part B).
     */
    private val idTakenByBuiltIn: Boolean
        get() = !builtInOrigin && RoleCatalog.builtIn().contains(RoleId(id))

    private fun fault(): RoleFault? = RoleValidator.validate(toRole()).firstOrNull()

    fun withName(value: String): RoleDraft =
        copy(name = value, id = if (idByHand) id else latinId(value))

    fun withNameFeminine(value: String): RoleDraft = copy(nameFeminine = value)

    /**
     * У перекрытия служебное имя не своё, а встроенной роли: им перекрытие и узнаётся.
     * Сменить его — перестать перекрывать, то есть завести вторую роль вместо правки
     * первой; для этого есть «Копия», а не поле ввода.
     */
    fun withId(value: String): RoleDraft =
        if (builtInOrigin) this else copy(id = value.trim(), idByHand = true)

    fun withFaction(value: Faction): RoleDraft = copy(faction = value)

    fun withPassive(value: Passive): RoleDraft = copy(passive = value)

    fun withWakeOrder(value: Int): RoleDraft = copy(wakeOrder = value.coerceIn(1, 99))

    /** Третьей способности не будет: форма на две, и это решение, а не нехватка места. */
    fun addAbility(): RoleDraft =
        if (canAddAbility) copy(abilities = abilities + AbilityDraft()) else this

    fun withAbility(index: Int, value: AbilityDraft): RoleDraft =
        copy(abilities = abilities.mapIndexed { i, old -> if (i == index) value else old })

    /**
     * Связка общей цели снимается вместе со способностью: ссылаться становится не на что,
     * а форма номеров не показывает — ведущий увидел бы только кнопку «Сохранить», которая
     * почему-то не работает. Способностей здесь две, и после удаления остаётся одна,
     * которой не с кем делить цель.
     */
    fun withoutAbility(index: Int): RoleDraft = copy(
        abilities = abilities
            .filterIndexed { i, _ -> i != index }
            .map { it.copy(sharesTargetWith = null) },
    )

    fun toRole(): Role = Role(
        id = RoleId(id),
        name = name.trim(),
        // Пустая вторая форма — это «её нет», а не «забыли». Роль без неё живёт всю жизнь.
        nameFeminine = nameFeminine.trim().ifBlank { null },
        faction = faction,
        abilities = abilities.map { it.toAbility() },
        passive = passive,
        wakeOrder = wakeOrder,
        builtIn = builtInOrigin,
    )

    /**
     * Что мешает сохранить, словами. `null` — ничто.
     *
     * Судит [RoleValidator], а форма только подбирает слова: держать здесь свою копию
     * правил значило бы, что экран и движок расходятся молча. Претензии, до которых
     * форма дойти не даёт, всё равно перечислены — экран может ошибиться, и тогда
     * пусть кнопка гаснет, а не фасад бросает.
     *
     * The words come from the caller ([words]) — Task 19, Stage 3: this file has no `Context`
     * of its own to read them with.
     */
    fun problem(words: RoleWords): String? = when {
        name.isBlank() -> words.problemBlankName
        id.isBlank() -> words.problemBlankId
        idTakenByBuiltIn -> words.problemIdTakenTemplate.format(id)
        else -> fault()?.let { wordFor(it, words) }
    }

    val ready: Boolean get() = !hasFault

    private fun wordFor(fault: RoleFault, words: RoleWords): String = when (fault.problem) {
        RoleProblem.BLANK_NAME -> words.problemBlankName
        RoleProblem.CHECK_WITHOUT_REVEALS -> words.problemCheckWithoutReveals
        RoleProblem.ROLE_MATCH_WITHOUT_SEEKS -> words.problemRoleMatchWithoutSeeks
        RoleProblem.SEEKS_WITHOUT_ROLE_MATCH -> words.problemSeeksWithoutRoleMatch
        RoleProblem.COLLECTIVE_ONCE_PER_GAME -> words.problemCollectiveOncePerGame
        RoleProblem.COLLECTIVE_REPEAT_RULE -> words.problemCollectiveRepeatRule
        // Досюда форма дойти не даёт: способностей она держит две, `reveals` гасит сама,
        // приоритет не спрашивает вовсе, а общую цель пока только проносит через себя,
        // не давая её править. Строки на всякий случай, не для чтения вслух.
        RoleProblem.TOO_MANY_ABILITIES,
        RoleProblem.REVEALS_ON_NON_CHECK,
        RoleProblem.PRIORITY_OUT_OF_RANGE,
        RoleProblem.SHARED_TARGET_BROKEN_LINK,
        RoleProblem.SHARED_TARGET_MISMATCH,
        -> String.format(words.problemBrokenTemplate, fault.problem)
    }

    companion object {

        const val MAX_ABILITIES = 2

        /**
         * Поздняя, ничем не занятая ступень: между стрелком (60) и бессмертным (90).
         *
         * **Умолчание намеренно безымянное, и это не оплошность.** Декада 7 в ленте фаз
         * имени не имеет — колонка называется «Ещё» (`phaseTitle`), — то есть новая роль
         * встаёт **в конец ночи и отдельно от всех**, пока ведущий не скажет, где её будить.
         * Угадывать за него нечем: у трёх красных проверок числа 40, 41 и 42, и какое из них
         * взяла бы «Провидица», из её способности не следует.
         */
        const val DEFAULT_WAKE_ORDER = 70

        fun of(role: Role): RoleDraft = RoleDraft(
            id = role.id.value,
            name = role.name,
            nameFeminine = role.nameFeminine.orEmpty(),
            faction = role.faction,
            abilities = role.abilities.map(AbilityDraft::of),
            passive = role.passive,
            wakeOrder = role.wakeOrder,
            editing = role.id,
            idByHand = true,
            builtInOrigin = role.builtIn,
        )
    }
}

/**
 * Приоритет способности выводится из её действия и ниоткуда больше.
 *
 * Поля `priority` в форме нет: ночной конвейер знает ровно четыре ступени, и число между
 * ними ничего не выражает, кроме ошибки. Побочно это делает недостижимой проверку §11
 * «приоритет вне диапазона 1–99» — но недостижимой на **экране**, а не в движке:
 * `RoleValidator` её сохраняет, потому что экран может ошибиться, а невозможное состояние
 * в архив попадать не должно.
 */
fun priorityOf(action: ActionKind): Int = when (action) {
    ActionKind.BLOCK -> Priority.BLOCK
    ActionKind.CHECK -> Priority.CHECK
    ActionKind.PROTECT_NIGHT, ActionKind.PROTECT_VOTE -> Priority.PROTECT
    ActionKind.ATTACK -> Priority.ATTACK
}

/**
 * Вместо числа приоритета ведущему показывается его последствие: ступень конвейера
 * называется тем, что она значит за столом.
 *
 * The words come from the caller ([words]) — this function has no `Context` of its own to
 * read them with (Task 19, Stage 3).
 */
fun consequenceOf(action: ActionKind, words: RoleWords): String = when (action) {
    ActionKind.BLOCK -> words.consequenceBlock
    ActionKind.CHECK -> words.consequenceCheck
    ActionKind.PROTECT_NIGHT -> words.consequenceProtectNight
    ActionKind.PROTECT_VOTE -> words.consequenceProtectVote
    ActionKind.ATTACK -> words.consequenceAttack
}

/**
 * Ступень ночного конвейера, как её видит ведущий: слово и то число, которым она живёт
 * в движке.
 */
data class NightStage(val label: String, val priority: Int)

/**
 * Цепочка ступеней в том порядке, в каком их проходит `NightResolver`.
 *
 * Порядок **не написан здесь руками** — он сортируется по `Priority`, то есть по тем же
 * числам, которые расставляет `priorityOf`. Поменяются числа в движке — переставится
 * цепочка, а не разойдётся с ним молча. Ровно эта развязка и позволила убрать поле
 * приоритета из формы: у проверки не бывает другого места в конвейере.
 *
 * A function rather than a `val` now that the labels come from the caller's words
 * (Task 19, Stage 3).
 */
fun nightChain(words: RoleWords): List<NightStage> = listOf(
    NightStage(words.stageBlock, Priority.BLOCK),
    NightStage(words.stageCheck, Priority.CHECK),
    NightStage(words.stageProtect, Priority.PROTECT),
    NightStage(words.stageAttack, Priority.ATTACK),
).sortedBy { it.priority }

/**
 * Какая ступень цепочки горит — или `null`, когда не горит ни одна.
 *
 * `null` у `PROTECT_VOTE`, и это не пропуск: защита от изгнания ночью **не срабатывает
 * вовсе**, её заявку читает голосование следующего дня. Погашенная цепочка говорит то же,
 * что предложение над ней, — и говорит это раскладом, а не ещё одной строкой текста.
 */
fun litStage(action: ActionKind): Int? =
    if (action == ActionKind.PROTECT_VOTE) null else priorityOf(action)

private val CYRILLIC = mapOf(
    'а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'д' to "d", 'е' to "e", 'ё' to "e",
    'ж' to "zh", 'з' to "z", 'и' to "i", 'й' to "y", 'к' to "k", 'л' to "l", 'м' to "m",
    'н' to "n", 'о' to "o", 'п' to "p", 'р' to "r", 'с' to "s", 'т' to "t", 'у' to "u",
    'ф' to "f", 'х' to "h", 'ц' to "c", 'ч' to "ch", 'ш' to "sh", 'щ' to "sch",
    'ъ' to "", 'ы' to "y", 'ь' to "", 'э' to "e", 'ю' to "yu", 'я' to "ya",
)

/**
 * Служебное имя роли по её названию. Латиницей — тем же алфавитом, что у встроенных:
 * идентификаторы сравниваются между собой, и «сторож» рядом с `sheriff` читался бы как
 * два разных вида имён.
 */
fun latinId(name: String): String = name.trim().lowercase()
    .map { char ->
        CYRILLIC[char] ?: when (char) {
            in 'a'..'z', in '0'..'9' -> char.toString()
            else -> "-"
        }
    }
    .joinToString("")
    .replace(Regex("-+"), "-")
    .trim('-')
