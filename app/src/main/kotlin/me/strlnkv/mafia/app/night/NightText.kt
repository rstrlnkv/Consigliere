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
 * где-нибудь заново. Ответ проверки этим словом
 * не пользуется: там роль называют цветом (`factionNounSingular`).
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
fun factionClaim(faction: Faction, action: ActionKind, target: SeatNo, names: SeatNames): String {
    val phrase = if (factionActorIsSingular(faction)) {
        actionPhraseWithTargetSingular(action, target, names)
    } else {
        actionPhraseWithTargetPlural(action, target, names)
    }
    return "${factionActorNoun(faction)} $phrase"
}

fun factionNounSingular(faction: Faction): String = when (faction) {
    Faction.RED -> "Красный"
    Faction.BLACK -> "Чёрный"
    Faction.NEUTRAL -> "Нейтрал"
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
fun actionPhraseWithTargetPlural(action: ActionKind, target: SeatNo, names: SeatNames): String {
    val whom = names.accusative(target)
    return when (action) {
        ActionKind.ATTACK -> "стреляют в $whom"
        ActionKind.CHECK -> "проверяют $whom"
        ActionKind.BLOCK -> "блокируют $whom"
        ActionKind.PROTECT_NIGHT -> "защищают $whom"
        ActionKind.PROTECT_VOTE -> "прикрывают $whom"
    }
}

/** То же самое, единственное число — шаг `SOLO` с целью. */
fun actionPhraseWithTargetSingular(action: ActionKind, target: SeatNo, names: SeatNames): String {
    val whom = names.accusative(target)
    return when (action) {
        ActionKind.ATTACK -> "стреляет в $whom"
        ActionKind.CHECK -> "проверяет $whom"
        ActionKind.BLOCK -> "блокирует $whom"
        ActionKind.PROTECT_NIGHT -> "защищает $whom"
        ActionKind.PROTECT_VOTE -> "прикрывает $whom"
    }
}

/**
 * То же самое, что видит шериф или дон на шаге проверки (спека §6, момент 2): для
 * крёстного `revealed` уже `RevealedInfo.OfFaction(RED)` — движок посчитал маскировку
 * заранее, тут её не перепроверяют и не дописывают правду рядом.
 */
fun revealedText(revealed: RevealedInfo, catalog: RoleCatalog): String = when (revealed) {
    is RevealedInfo.OfFaction -> factionNounSingular(revealed.faction)
    is RevealedInfo.OfRole -> catalog.role(revealed.roleId).name
}

/**
 * Тот же ответ **выводом, а не цветом** — так он стоит в строке вопроса на шаге проверки
 * (§8): «Мафия» и «Мафии нет» вместо «Чёрный» и «Красный».
 *
 * Разница с [revealedText] не косметическая. Ответ мастера ночи читают **вслух и сразу**,
 * при десяти смотрящих: перевод цвета в смысл ведущий делает в уме, и на этой секунде его
 * и читают. Разбор ночи — экран для одного и после факта, и там цвет остаётся записью
 * результата, а не выводом из него.
 *
 * У нейтрала вывод и есть его имя: цвета, который надо переводить, у него нет.
 */
fun checkVerdict(revealed: RevealedInfo, catalog: RoleCatalog): String = when (revealed) {
    is RevealedInfo.OfFaction -> when (revealed.faction) {
        Faction.RED -> "Мафии нет"
        Faction.BLACK -> "Мафия"
        Faction.NEUTRAL -> "Нейтрал"
    }
    is RevealedInfo.OfRole -> catalog.role(revealed.roleId).name
}
