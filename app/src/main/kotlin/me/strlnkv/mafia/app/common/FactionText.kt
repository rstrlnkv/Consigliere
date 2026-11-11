package me.strlnkv.mafia.app.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import me.strlnkv.mafia.app.R
import me.strlnkv.mafia.engine.Faction

/**
 * Every word [factionLabel]/[factionVerdict]/[factionActorNoun] need, resolved once — Task 19,
 * Stage 3: these are plain functions with no `Context` of their own, and the dictionary is read
 * by five packages (deal, archive, roles, stats, night), so the words live here rather than in
 * any one of them (`ArchitectureTest.kt`: a word lives where it was first written, and a screen borrows it
 * back).
 */
data class FactionWords(
    val labelRed: String,
    val labelBlack: String,
    val labelNeutral: String,
    /** [factionLabel]'s own word, mid-sentence rather than as a heading — [factionLabelMidSentence]. */
    val labelMidRed: String,
    val labelMidBlack: String,
    val labelMidNeutral: String,
    val verdictRed: String,
    val verdictBlack: String,
    val verdictNeutral: String,
    /** [factionVerdict]'s own word, mid-sentence — only ever asked of black (see the call site). */
    val verdictMidBlack: String,
    val actorRed: String,
    val actorBlack: String,
    val actorNeutral: String,
)

/** Resolves [FactionWords] once — the only place in this file with `stringResource` in scope. */
@Composable
fun factionWords(): FactionWords = FactionWords(
    labelRed = stringResource(R.string.common_faction_label_red),
    labelBlack = stringResource(R.string.common_faction_label_black),
    labelNeutral = stringResource(R.string.common_faction_label_neutral),
    labelMidRed = stringResource(R.string.common_faction_label_mid_red),
    labelMidBlack = stringResource(R.string.common_faction_label_mid_black),
    labelMidNeutral = stringResource(R.string.common_faction_label_mid_neutral),
    verdictRed = stringResource(R.string.common_faction_verdict_red),
    verdictBlack = stringResource(R.string.common_faction_verdict_black),
    verdictNeutral = stringResource(R.string.common_faction_verdict_neutral),
    verdictMidBlack = stringResource(R.string.common_faction_verdict_mid_black),
    actorRed = stringResource(R.string.common_faction_actor_red),
    actorBlack = stringResource(R.string.common_faction_actor_black),
    actorNeutral = stringResource(R.string.common_faction_actor_neutral),
)

/**
 * Как называется фракция, когда её **классифицируют**: три существительных во множественном
 * числе, одна часть речи на все три.
 *
 * Ряд стоял двумя копиями и в одной из них разъехался: редактор роли предлагал
 * «Красная / Чёрная / **Нейтрал**» — два прилагательных и существительное. Прилагательные
 * согласуются с «ролью», а «нейтрал» не согласуется ни с чем, и одно значение из трёх
 * выпадало из схемы. Множественное число снимает согласование по роду вовсе: «Красные»
 * подходят и роли, и игроку, и колонке состава.
 *
 * **Живёт в `common`, потому что спрашивают об этом двое и они в разных пакетах** — редактор
 * роли и состав стола. Пока слова стояли в обоих экранах литералами, разойтись им ничего
 * не мешало, и они разошлись ([[how-the-words-are-chosen#A word two screens say is written once]]: словарь берётся из кода).
 *
 * **Это не словарь ответа проверки.** Тот отвечает на вопрос «кто он» про конкретного игрока
 * и цвета не называет вовсе — «Мафия / Мафии нет / Нейтрал» (`factionVerdict`, [[how-the-words-are-chosen#One fact has one name, and a verdict is not a colour]]). Здесь
 * фракцию классифицируют, и цвет — её имя, а не вывод о человеке.
 *
 * **И не имя группы, которая ходит ночью.** У той чёрные зовутся «Мафией» (`factionActorNoun`):
 * группа встаёт и слышит своё имя, а «Чёрные» за столом не говорят.
 */
fun factionLabel(faction: Faction, words: FactionWords): String = when (faction) {
    Faction.RED -> words.labelRed
    Faction.BLACK -> words.labelBlack
    Faction.NEUTRAL -> words.labelNeutral
}

/**
 * [factionLabel]'s own word, read mid-sentence rather than as a heading —
 * `roles/RoleListScreen.kt`'s row description lists it lower-cased among other facts about the
 * role: "changed · red · checks".
 *
 * A separate key rather than `factionLabel(...).lowercase()` (Task 19, Stage 3): lowering a word
 * is a Russian assumption (the vote screen's own seat card already made this call, `4721adf`) —
 * English keeps a faction's name capitalised regardless of where it stands in the sentence, and
 * each language now carries the form its own sentence needs.
 */
fun factionLabelMidSentence(faction: Faction, words: FactionWords): String = when (faction) {
    Faction.RED -> words.labelMidRed
    Faction.BLACK -> words.labelMidBlack
    Faction.NEUTRAL -> words.labelMidNeutral
}

/**
 * Три ответа на один вопрос — сам словарь, отдельно от того, что в него попало.
 *
 * Живёт рядом с [factionLabel], а не в словах ночи, откуда пришёл: спрашивают его ночь,
 * список ролей и разбор способностей, и двое из троих — не ночь. Слово о фракции — общее
 * слово; в пакет ночи оно попало потому, что ночь спросила первой.
 */
fun factionVerdict(faction: Faction, words: FactionWords): String = when (faction) {
    Faction.RED -> words.verdictRed
    Faction.BLACK -> words.verdictBlack
    Faction.NEUTRAL -> words.verdictNeutral
}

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
fun factionActorNoun(faction: Faction, words: FactionWords): String = when (faction) {
    Faction.RED -> words.actorRed
    Faction.BLACK -> words.actorBlack
    Faction.NEUTRAL -> words.actorNeutral
}
