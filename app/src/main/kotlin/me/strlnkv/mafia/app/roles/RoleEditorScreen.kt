package me.strlnkv.mafia.app.roles

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.common.BackArrow
import me.strlnkv.mafia.app.common.ChoicePill
import me.strlnkv.mafia.app.common.FactionGlyph
import me.strlnkv.mafia.app.common.ListRow
import me.strlnkv.mafia.app.common.MafiaButton
import me.strlnkv.mafia.app.common.MafiaButtonSize
import me.strlnkv.mafia.app.common.MafiaOutlinedButton
import me.strlnkv.mafia.app.common.ReasonLine
import me.strlnkv.mafia.app.common.RoleGlyph
import me.strlnkv.mafia.app.common.abilityWords
import me.strlnkv.mafia.app.common.cadenceLabel
import me.strlnkv.mafia.app.common.factionLabel
import me.strlnkv.mafia.app.common.factionWords
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.engine.ActionKind
import me.strlnkv.mafia.engine.Actor
import me.strlnkv.mafia.engine.Cadence
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.Passive
import me.strlnkv.mafia.engine.Reveals
import me.strlnkv.mafia.engine.Role
import me.strlnkv.mafia.engine.TargetRule

/**
 * Есть ли у открытой карточки что копировать.
 *
 * Только у сохранённой роли: у новой и у самой копии оригинала на диске ещё нет, и «завести
 * копию» удвоило бы черновик, который ведущий и так держит на экране. `editing` — это и есть
 * «форма открыта на роли, которая уже лежит в библиотеке».
 */
internal fun roleCardCopyable(draft: RoleDraft): Boolean = draft.editing != null

@Composable
/**
 * Форма по полям `Role`, экран 13 ([[what-computes-what#The role catalogue]]).
 *
 * Поля `priority` здесь нет, и почему — на той же странице. Вместо числа под каждой
 * способностью стоит её последствие: «сработает после блокировок, до защит и выстрелов».
 */
fun RoleEditorScreen(
    onBack: () -> Unit,
    draft: RoleDraft,
    error: String?,
    roles: List<Role>,
    onChange: (RoleDraft) -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit,
    /**
     * Завести рядом ещё одну такую же. null — копировать нечего: форма открыта на новой роли
     * или на копии, которую ещё не сохранили.
     *
     * Действие стоит здесь, а не в строке списка, и словом, а не знаком: копию делают с
     * одной роли за вечер, а строк в библиотеке много. «+» в каждой из них превратился бы
     * в колонку одинаковых знаков и вдобавок читался бы как «добавить роль за стол».
     */
    onDuplicate: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    // Task 19, Stage 3: resolved here, where there is a Context, and handed down to the
    // private composables and the plain functions below — the same shape `ArchiveScreen`'s
    // `words` already draws.
    val words = roleWords()

    // **Форма прокручивается, кнопки — нет.** Пока весь экран был одним `verticalScroll`,
    // «Сохранить» стояла в конце прокрутки: на пустой форме — сразу под нижним краем,
    // на форме с двумя способностями — экраном ниже. Правило владельца «органы управления
    // внизу» говорит про **низ экрана**, а не про низ ленты.
    // Тот же приём, что в `RoleListScreen`: содержимое держит `weight(1f)`, кнопка живёт
    // под ним и никуда не уезжает.
    Column(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, top = 24.dp),
        ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BackArrow(onClick = onBack, modifier = Modifier.padding(end = 8.dp))
            Text(
                text = if (draft.editing == null) words.editorTitleNew else words.editorTitleExisting,
                style = MafiaType.cue,
                color = LocalMafiaColors.current.text,
                modifier = Modifier.weight(1f),
            )
            // Знак пересчитывается на каждой правке: фракция и способности — это и есть он.
            // Так ведущий видит, чем его роль будет отличаться за столом, до того как сохранит.
            RoleGlyph(role = draft.toRole(), size = 28.dp)
        }

        OutlinedTextField(
            value = draft.name,
            onValueChange = { onChange(draft.withName(it)) },
            label = { Text(words.nameFieldLabel) },
            textStyle = MafiaType.question,
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
        )

        // **Причина стоит под строкой, о которой говорит, а не под кнопкой.**
        //
        // Для кнопки, у которой причин много, причину держат под ней ([[buttons-and-shapes#A dead button instead of an error]]),
        // и это верно. Здесь причина одна и одна и та же: «Роль без названия ведущему
        // не назвать». Под кнопкой она заставляла глаз идти с низа экрана обратно к полю;
        // под полем — показывает пальцу, куда нажать. Решение владельца.
        (draft.problem(words) ?: error)?.let { ReasonLine(it, top = 16.dp, bottom = 0.dp) }

        FeminineFormField(
            value = draft.nameFeminine,
            words = words,
            onValueChange = { onChange(draft.withNameFeminine(it)) },
        )

        // У перекрытия встроенной роли служебное имя не своё: им перекрытие и узнаётся.
        // Поле остаётся на месте — ведущий должен видеть, какую роль он правит, — но
        // не редактируется: смена имени означала бы «завести вторую роль», а это «Копия».
        OutlinedTextField(
            value = draft.id,
            onValueChange = { onChange(draft.withId(it)) },
            enabled = !draft.builtInOrigin,
            label = { Text(words.idFieldLabel) },
            supportingText = {
                Text(
                    text = if (draft.builtInOrigin) words.idHintBuiltin else words.idHintCustom,
                    style = MafiaType.micro,
                )
            },
            textStyle = MafiaType.body,
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )

        FactionChoice(selected = draft.faction, words = words, onSelect = { onChange(draft.withFaction(it)) })

        WakeOrderRow(draft = draft, roles = roles, words = words, onChange = onChange)

        Choices(
            label = words.passiveFieldLabel,
            options = Passive.entries.map { it to (passiveLabel(it, words, factionWords()) ?: words.none) },
            selected = draft.passive,
            words = words,
            onSelect = { onChange(draft.withPassive(it)) },
        )

        HorizontalDivider(color = LocalMafiaColors.current.hairline, modifier = Modifier.padding(top = 24.dp))

        draft.abilities.forEachIndexed { index, ability ->
            AbilityForm(
                index = index,
                ability = ability,
                words = words,
                onChange = { onChange(draft.withAbility(index, it)) },
                onRemove = { onChange(draft.withoutAbility(index)) },
            )
        }

        if (draft.canAddAbility) {
            MafiaOutlinedButton(
                text = if (draft.abilities.isEmpty()) words.addAbilityFirst else words.addAbilitySecond,
                onClick = { onChange(draft.addAbility()) },
                size = MafiaButtonSize.S,
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
            )
        } else {
            // Двух хватает всем известным ролям: дону нужны коллективный выстрел и личная
            // проверка. Третья ломает читаемость формы — это решение, а не нехватка места.
            Text(
                text = words.abilityLimitNote,
                style = MafiaType.micro,
                color = LocalMafiaColors.current.textDim,
                modifier = Modifier.padding(top = 16.dp),
            )
        }

            // Копия берёт форму такой, какая она сейчас на экране, а не такой, какой роль
            // лежит на диске: ведущий копирует то, что видит. Оригинал при этом не трогается —
            // копия заводит новую роль рядом, и шапка формы честно меняется на «Новая роль».
            //
            // Стоит она в форме, а не в нижнем ряду: копия делает роль, а не выходит
            // с экрана, и внизу спорила бы за место с «Сохранить» и «Отменить».
            onDuplicate?.let {
                MafiaOutlinedButton(
                    text = words.duplicateAction,
                    onClick = it,
                    size = MafiaButtonSize.S,
                    modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
                )
            }

            Spacer(Modifier.height(24.dp))
        }

        Column(modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 24.dp)) {
            // **Одна строка, а не три.** Прежде «Сохранить», «Отменить» и «Завести копию»
            // стояли столбиком во всю ширину и занимали 176 dp низа — на форме, где низ
            // и так дефицит. Копия при этом навигацией не была: она делает роль, а не
            // выходит с экрана, и переехала в саму форму, к остальным её действиям.
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Форма — экран, а не диалог, и текстовый стиль отмены оставлен
                // **в диалоге** ([[buttons-and-shapes#At most one filled button on a screen]]). Здесь у выхода свой контур: текстом эта кнопка
                // не отличалась бы от подписи под полем.
                MafiaOutlinedButton(
                    text = words.formCancelAction,
                    onClick = onCancel,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(12.dp))
                MafiaButton(
                    text = words.saveAction,
                    onClick = onSave,
                    enabled = draft.ready,
                    modifier = Modifier.weight(1f),
                )
            }

        }
    }
}

/**
 * Женская форма названия — второе поле, и оно **намеренно тише первого**.
 *
 * Волосяной контур вместо сплошного, 40 dp вместо 48, подпись сбоку, а не сверху.
 * Причина в данных: у одиннадцати ролей из шестнадцати это поле пусто **навсегда** —
 * у шерифа, доктора и дона женского рода не бывает, — и пустота там нормальное состояние,
 * а не незаполненная обязательная строка. Поле, кричащее наравне с «Названием», говорило бы
 * обратное.
 *
 * Отсюда же подсказка «нет», а не «Введите название»: поле **отвечает на вопрос**, а не
 * требует ответа. Пример «Мирный → мирная» стоит рядом, потому что за одну строку объясняет,
 * каким ролям форма вообще нужна, — тем, чьё имя прилагательное.
 *
 * Собрано на `BasicTextField`, а не на `OutlinedTextField`: у второго высота задаётся его
 * собственными правилами, и 40 dp из него не выходит без борьбы с чужой раскладкой.
 */
@Composable
private fun FeminineFormField(value: String, words: RoleWords, onValueChange: (String) -> Unit) {
    val colors = LocalMafiaColors.current

    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .height(FEMININE_FIELD_HEIGHT)
                .border(1.dp, colors.hairline, RoundedCornerShape(12.dp))
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = MafiaType.body.copy(color = colors.text),
                cursorBrush = SolidColor(colors.text),
                modifier = Modifier.fillMaxWidth(),
                decorationBox = { field ->
                    if (value.isEmpty()) {
                        Text(words.none, style = MafiaType.body, color = colors.textInert)
                    }
                    field()
                },
            )
        }

        Spacer(Modifier.width(12.dp))

        Text(
            text = words.feminineHint,
            style = MafiaType.micro,
            color = colors.textDim,
            modifier = Modifier.weight(1f),
        )
    }
}

/**
 * Цепочка ночного конвейера с подсвеченной ступенью.
 *
 * Предложение над ней говорит **словами**, где заявка сработает; цепочка показывает то же
 * **местом** — и второе читается взглядом, а первое чтением. Вместе они отвечают на вопрос,
 * ради которого в форме когда-то стояло число: почему именно двадцатка.
 *
 * У защиты от изгнания не горит ни одна ступень, и это честнее пустого места: ночью она
 * не срабатывает вовсе, её заявку читает голосование следующего дня.
 *
 * Стрелка — знак шрифта, как «·» в подписи действия и «—» на месте нуля голосов. Иконок
 * в приложении нет ни одной, и эта строка их не заводит.
 */
@Composable
private fun NightChain(action: ActionKind, words: RoleWords) {
    val colors = LocalMafiaColors.current
    val lit = litStage(action)

    Row(
        modifier = Modifier.padding(top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        nightChain(words).forEachIndexed { index, stage ->
            if (index > 0) {
                Text(
                    text = "→",
                    style = MafiaType.micro,
                    color = colors.textInert,
                    modifier = Modifier.padding(horizontal = 6.dp),
                )
            }
            Text(
                text = stage.label,
                style = MafiaType.micro,
                color = if (stage.priority == lit) colors.text else colors.textInert,
            )
        }
    }
}

/** 40 dp против 48 у «Названия» — разница читается как разница в требовательности. */
private val FEMININE_FIELD_HEIGHT = 40.dp

@Composable
private fun AbilityForm(
    index: Int,
    ability: AbilityDraft,
    words: RoleWords,
    onChange: (AbilityDraft) -> Unit,
    onRemove: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = String.format(words.abilityNumberTemplate, index + 1),
                style = MafiaType.label,
                color = LocalMafiaColors.current.textDim,
                modifier = Modifier.weight(1f),
            )
            MafiaOutlinedButton(text = words.removeAction, onClick = onRemove, size = MafiaButtonSize.XS)
        }

        Choices(
            label = words.actionFieldLabel,
            options = ActionKind.entries.map { it to actionLabel(it, words).replaceFirstChar(Char::uppercase) },
            selected = ability.action,
            words = words,
            onSelect = { onChange(ability.copy(action = it)) },
        )

        // Вместо числа приоритета — то, что оно значит за столом.
        Text(
            text = consequenceOf(ability.action, words),
            style = MafiaType.micro,
            color = LocalMafiaColors.current.textDim,
            modifier = Modifier.padding(top = 4.dp),
        )

        NightChain(action = ability.action, words = words)

        // Спрашивается только у проверки: у всех остальных ответ ничего не значит,
        // и роль с ним движок не выразит.
        if (ability.action == ActionKind.CHECK) {
            Choices(
                label = words.revealsFieldLabel,
                options = listOf(
                    Reveals.FACTION to words.revealsFaction,
                    Reveals.EXACT_ROLE to words.revealsExactRole,
                ),
                selected = ability.reveals,
                words = words,
                onSelect = { onChange(ability.copy(reveals = it)) },
            )
        }

        Choices(
            label = words.targetFieldLabel,
            options = listOf(
                TargetRule.ANY_ALIVE to words.targetAnyAlive,
                TargetRule.NOT_SELF to words.targetNotSelf,
                TargetRule.NOT_SAME_AS_LAST_NIGHT to words.targetNotSameAsLastNight,
            ),
            selected = ability.target,
            words = words,
            onSelect = { onChange(ability.copy(target = it)) },
        )

        val abilityWords = abilityWords()
        Choices(
            label = words.cadenceFieldLabel,
            options = listOf(
                Cadence.EVERY_NIGHT to cadenceLabel(Cadence.EVERY_NIGHT, abilityWords).replaceFirstChar { it.uppercase() },
                Cadence.ONCE_PER_GAME to cadenceLabel(Cadence.ONCE_PER_GAME, abilityWords).replaceFirstChar { it.uppercase() },
            ),
            selected = ability.cadence,
            words = words,
            onSelect = { onChange(ability.copy(cadence = it)) },
        )

        Choices(
            label = words.actorFieldLabel,
            options = listOf(
                Actor.SOLO to words.actorSolo,
                Actor.FACTION to words.actorFaction,
            ),
            selected = ability.actor,
            words = words,
            onSelect = { onChange(ability.copy(actor = it)) },
        )

        HorizontalDivider(color = LocalMafiaColors.current.hairline, modifier = Modifier.padding(top = 16.dp))
    }
}

/**
 * Порядок пробуждения — число, но ведущему важно не оно, а соседи: кого будят перед
 * этой ролью и кого после. Число под пальцем, соседи строкой под ним.
 *
 * **Это не приоритет, и путать их дорого.** Приоритет — стадия ночного конвейера
 * (`Priority`: блок 10, проверка 20, защита 30, выстрел 40), и он **выводится из действия**
 * (`priorityOf`), поэтому поля для него в форме нет и быть не может. `wakeOrder` отвечает
 * на другой вопрос — **в каком порядке ведущий будит роли за столом**, — и из действия
 * не выводится ничем: шериф (40), ясновидящий (41) и судья (42) красные, все трое проверяют,
 * и всё же ведущий будит их по очереди, а очередь эту в `Role` задаёт только это число.
 *
 * Читают его, например, `NightPlanner` — порядком шагов ночи — и лента фаз — десятками,
 * которые и есть колонки фаз. Знак роли его не читает: что знак согласуется с декадой
 * пробуждения у ролей с несколькими способностями, держит `RoleGlyphTest` ([[signs-and-glyphs#A sign follows what the role does]]).
 *
 * **Разбор макета 06 утверждает, что отдельного поля здесь нет: «своя роль ведущего встаёт
 * в правильную колонку сама».** Для встроенных ролей это правда — их числа лежат в каталоге.
 * Для самодельной неправда: `DEFAULT_WAKE_ORDER` равен 70, декада 7 имени не имеет, и своя
 * «Провидица» уезжает в колонку «Ещё» вместо «Проверок», пока ведущий не переставит число
 * сам. Счётчик — единственное, чем он может это сделать, и потому он остаётся
 * (`WakeOrderTest`).
 */
@Composable
private fun WakeOrderRow(draft: RoleDraft, roles: List<Role>, words: RoleWords, onChange: (RoleDraft) -> Unit) {
    val (before, after) = wakeNeighbours(draft.wakeOrder, roles)
    Column(modifier = Modifier.padding(top = 12.dp)) {
        // Промежуток тот же, что у счётчика ролей: у контурных кнопок счёт вплотную
        // к их линиям упирался в «+».
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = words.wakeOrderLabel,
                style = MafiaType.body,
                color = LocalMafiaColors.current.text,
                modifier = Modifier.weight(1f),
            )
            MafiaOutlinedButton(
                text = "−",
                onClick = { onChange(draft.withWakeOrder(draft.wakeOrder - 1)) },
                enabled = draft.wakeOrder > 1,
                size = MafiaButtonSize.XS,
            )
            Text(
                text = draft.wakeOrder.toString(),
                style = MafiaType.count,
                color = LocalMafiaColors.current.text,
                modifier = Modifier.widthIn(min = 28.dp),
            )
            MafiaOutlinedButton(
                text = "+",
                onClick = { onChange(draft.withWakeOrder(draft.wakeOrder + 1)) },
                enabled = draft.wakeOrder < 99,
                size = MafiaButtonSize.XS,
            )
        }
        Text(
            text = listOfNotNull(
                before?.let { String.format(words.wakeAfterTemplate, it.name) },
                after?.let { String.format(words.wakeBeforeTemplate, it.name) },
            ).joinToString(" · ").ifEmpty { words.wakeFirstNote },
            style = MafiaType.micro,
            color = LocalMafiaColors.current.textDim,
        )
    }
}

/**
 * Фракция — **пилюли со знаком**, а не радио-точки (макет 16).
 *
 * Разница не в красоте. Редактор — одна из трёх поверхностей, где знак роли **учат** ([[signs-and-glyphs#Where a role sign may stand]]),
 * и знак этот собирается из двух частей: примитив даёт фракция, модификатор добавляет
 * способность. Точка радиокнопки на месте выбора фракции говорила «одно из трёх» и молчала
 * о том, из чего знак роли потом соберётся; пилюля с примитивом показывает первую часть
 * ровно там, где её выбирают, — и шапка формы тут же пересобирает целый знак.
 *
 * Четвёртой поверхности при этом не заводится: пилюля несёт **примитив фракции**
 * (`FactionGlyph`), а не знак роли, — то же различие, что у ответа по долгому нажатию
 * на мастере ночи.
 *
 * **Ряд переносится, потому что не помещается.** Три пилюли со знаками просят 317.7 dp
 * с зазорами, а внутри полей 24 dp на телефоне 360 остаётся 312 (`RoleEditorScreenTest`).
 * `Row` в этом месте не ужимает и не переносит, а рисует за краем и молчит.
 *
 * Слова и порядок — из общего словаря: `Faction.entries` идёт красные, чёрные, нейтралы.
 * Выписанный рядом список был бы копией порядка.
 */
@Composable
private fun FactionChoice(selected: Faction, words: RoleWords, onSelect: (Faction) -> Unit) {
    Column(modifier = Modifier.padding(top = 12.dp)) {
        Text(text = words.factionFieldLabel, style = MafiaType.label, color = LocalMafiaColors.current.textDim)
        FlowRow(
            modifier = Modifier.padding(top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(PILL_GAP),
            horizontalArrangement = Arrangement.spacedBy(PILL_GAP),
        ) {
            val factionWords = factionWords()
            Faction.entries.forEach { faction ->
                ChoicePill(
                    text = factionLabel(faction, factionWords),
                    selected = faction == selected,
                    onClick = { onSelect(faction) },
                    leading = { FactionGlyph(faction) },
                )
            }
        }
    }
}

/** Зазор между пилюлями — тот же 8, что в ряду форм стола. */
private val PILL_GAP = 8.dp

/**
 * Выбор из нескольких — **свёрнутый до строки со значением**.
 *
 * Раскрытыми были все шесть групп сразу, и форма роли шла в три экрана: у «Что делает»
 * пять вариантов по 48 dp, у «Кого выбирает» три, и так далее — 260 dp на группу, которая
 * отвечает одним словом. Ведущий при этом читал сверху вниз **невыбранное**: выбранный
 * вариант ничем, кроме точки и светлоты, из пяти строк не выделялся.
 *
 * Свёрнутая группа говорит ровно то, что от неё нужно, — что выбрано, — и раскрывается
 * касанием. Выбор её закрывает: держать открытым то, на что уже ответили, значит снова
 * показывать невыбранное.
 *
 * **Не выпадающий список.** Раскрытая группа остаётся тем же рядом радио-строк на месте:
 * у формы нет ни одного набора длиннее шести, и всплывающий список прятал бы от ведущего
 * ровно то, из чего он выбирает, — а заодно уводил бы палец со строки, к которой вернётся.
 */
@Composable
private fun <T> Choices(
    label: String,
    options: List<Pair<T, String>>,
    selected: T?,
    words: RoleWords,
    onSelect: (T) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val colors = LocalMafiaColors.current

    Column(modifier = Modifier.padding(top = 12.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = ListRow.SLOT)
                .clickable(onClickLabel = String.format(words.choiceSelectLabelTemplate, label)) { open = !open },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MafiaType.body,
                color = colors.text,
                modifier = Modifier.weight(1f),
            )
            // Значение стоит справа и **всегда**, даже когда группа раскрыта: закрывая её,
            // ведущий обязан увидеть ответ на том же месте, где увидит его в следующий раз.
            Text(
                text = options.firstOrNull { it.first == selected }?.second ?: words.choiceUnselected,
                style = MafiaType.label,
                color = if (selected == null) colors.textInert else colors.textDim,
            )
        }

        if (open) {
            options.forEach { (value, title) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = ListRow.SLOT)
                        .clickable {
                            onSelect(value)
                            open = false
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // **Невыбранная точка стоит `border`, а не `hairline`.** На волосяной
                    // линии (1.31:1) она пропадала совсем, и шесть строк «Особенности»
                    // читались списком утверждений, а не выбором из шести. Швом эта точка
                    // не работает — она единственный знак того, что строку можно выбрать,
                    // и правило инертного ([[light-colour-and-type#Inert is only for what cannot be touched]]) меряет её как знак.
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(
                                color = if (value == selected) colors.text else colors.border,
                                shape = CircleShape,
                            ),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = title,
                        style = MafiaType.body,
                        color = if (value == selected) colors.text else colors.textDim,
                    )
                }
            }
        }
    }
}
