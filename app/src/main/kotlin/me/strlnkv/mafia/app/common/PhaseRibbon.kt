package me.strlnkv.mafia.app.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import me.strlnkv.mafia.app.R
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.engine.Faction

/**
 * Что стало со строкой ленты фаз. `SPENT` — не разновидность `PAST`: пройденный шаг вернётся
 * следующей ночью, а потраченный `ONCE_PER_GAME` не вернётся уже никогда, и ведущему это
 * надо видеть до конца партии, а не гадать, почему роль перестала просыпаться.
 *
 * Живёт рядом с самой лентой, а не в мастере ночи: лентой живёт и день — его круги
 * горят и тухнут тем же словарём. Пока словарь лежал у ночи, день импортировал ночь
 * ради трёх состояний, а ночь импортировала у дня слово отмены.
 */
enum class WakeStatus { PAST, CURRENT, FUTURE, SPENT }

/**
 * Одна строка ленты фаз — порядок пробуждения этой ночи. Как и `NightPrompt`,
 * `faction`/`roleName` взаимоисключающи по той же причине: коллективный шаг не хранит
 * роль-представителя, экрану неоткуда её напечатать.
 *
 * `wakeOrder` едет сюда, потому что колонку ленты задаёт он и только он: десятки — фаза,
 * единицы — порядок внутри неё. Экран не пересчитывает это правило и не знает второго.
 */
data class WakeItem(
    val faction: Faction?,
    val roleName: String?,
    val wakeOrder: Int,
    val status: WakeStatus,
)

/**
 * Колонка ленты фаз: заголовок десятка и роли этого десятка сверху вниз.
 *
 * Не список и не жёлоб. Плоский перечень имён отвечал только на «где я сейчас»; колонки
 * отвечают ещё и на «что вообще будет этой ночью» — ведущий видит форму ночи целиком,
 * не листая ([[the-game-screens-on-any-phone#The phase ribbon shows the shape of the whole night]]).
 *
 * @param status состояние **самой колонки**, когда ролей под ней нет вовсе. Ночь его
 *   не задаёт: там состояние колонки выводится из ролей в ней, и выводится верно. День
 *   показывает той же лентой круги голосования (макет 11), а у круга нет ни ролей,
 *   ни чего-либо ещё, из чего состояние можно вывести, — поэтому оно приходит снаружи.
 *   `null` значит «выведи из ролей», то есть ровно прежнее поведение.
 */
data class PhaseColumn(
    val title: String,
    val items: List<WakeItem>,
    val status: WakeStatus? = null,
)

/**
 * Состояние колонки: заданное снаружи, а иначе выведенное из ролей под ней.
 *
 * Выводится в два состояния из четырёх — текущая и будущая, — потому что ночь больше
 * от заголовка колонки и не требовала: пройденное там видно по ролям. Заданное снаружи
 * состояние живёт всеми четырьмя: «Перестрелка», которая не понадобилась, обязана
 * потухнуть, а не остаться ждущей.
 */
internal fun columnStatus(column: PhaseColumn): WakeStatus = column.status
    ?: if (column.items.any { it.status == WakeStatus.CURRENT }) WakeStatus.CURRENT else WakeStatus.FUTURE

/**
 * Какая колонка сейчас идёт. Ноль, если текущей нет вовсе, — лента тогда стоит с начала,
 * а не прячет начало ночи.
 */
fun currentPhaseIndex(columns: List<PhaseColumn>): Int =
    columns.indexOfFirst { column -> columnStatus(column) == WakeStatus.CURRENT }
        .coerceAtLeast(0)

/**
 * Что рисуется под заголовком колонки. **В сжатом виде — ничего, и колонка при этом
 * остаётся** ([[the-game-screens-on-any-phone#The phase ribbon shows the shape of the whole night]]): исчезают имена ролей, а не фазы.
 *
 * Зачёркнутые потраченные `ONCE_PER_GAME` в сжатом виде не показываются. Это осознанная
 * потеря: мастер ночи и так не позовёт потраченную роль, а на низком экране 36 dp стоят
 * дороже напоминания.
 */
fun ribbonRows(column: PhaseColumn, headsOnly: Boolean): List<WakeItem> =
    if (headsOnly) emptyList() else column.items

/**
 * Как шаг подписан в ленте. Коллективный — фракцией, а не ролью-представителем: она не
 * закреплена между ночами, и «Дон» сменялся бы на «Мафию» просто потому, что дон умер.
 *
 * Used to be a property, not a function: the faction dictionary moved onto `stringResource`
 * (Task 19, Stage 3), and a composition needs a call, not a field.
 */
internal fun wakeItemLabel(item: WakeItem, words: FactionWords): String =
    item.faction?.let { factionActorNoun(it, words) } ?: item.roleName.orEmpty()

/**
 * Фазы ночи не придуманы — они уже лежат в движке. У `wakeOrder` **десятки задают группу,
 * а единицы порядок внутри неё**: 10 путана, 20–24 чёрные, 30 нейтралы, 40–41 проверки,
 * 50–52 защиты, 60 стрелок.
 *
 * **Само по себе это работает только для встроенных ролей**, чьи числа лежат в каталоге.
 * Своя роль заводится с `DEFAULT_WAKE_ORDER = 70`, а декада 7 имени не имеет — самодельная
 * «Провидица» уезжает в колонку «Ещё» вместо «Проверок», пока ведущий не переставит число.
 * Счётчик порядка пробуждения в редакторе — единственное, чем он это может, и убирать его
 * поэтому нельзя, хотя поле приоритета убрано верно: приоритет **выводится** из действия,
 * а очередь пробуждения не выводится ниоткуда. Шериф 40, ясновидящий 41 и судья 42 — все
 * красные, все проверяют, приоритет у всех один, а будят их по очереди.
 *
 * Личная проверка дона попадает в «Чёрных», а не в «Проверки», и это верно: у роли
 * `wakeOrder = 21`, ведущий спрашивает дона, не закрывая фракцию.
 */
fun phaseColumns(stack: List<WakeItem>, words: PhaseWords): List<PhaseColumn> = stack
    .groupBy { it.wakeOrder / 10 }
    .toSortedMap()
    .map { (decade, items) -> PhaseColumn(phaseTitle(decade, words), items.sortedBy { it.wakeOrder }) }

/**
 * Слова [phaseTitle] нужны, а `Context` у неё нет — Task 19, Stage 3, тот же приём,
 * что и `ClubWords`: снимаются один раз вызывающим composable ([phaseWords]).
 */
data class PhaseWords(
    val block: String,
    val black: String,
    val neutrals: String,
    val checks: String,
    val protection: String,
    val gunman: String,
    val more: String,
)

@Composable
fun phaseWords(): PhaseWords = PhaseWords(
    block = stringResource(R.string.common_phase_block),
    black = stringResource(R.string.common_phase_black),
    neutrals = stringResource(R.string.common_phase_neutrals),
    checks = stringResource(R.string.common_phase_checks),
    protection = stringResource(R.string.common_phase_protection),
    gunman = stringResource(R.string.common_phase_gunman),
    more = stringResource(R.string.common_phase_more),
)

/**
 * Те же десятки словами. Десяток без имени всё равно получает колонку: самодельная роль
 * с `wakeOrder = 70` законна, и потерять её из ленты хуже, чем показать под общим словом —
 * ведущий по крайней мере увидит, что кого-то ещё будят.
 */
fun phaseTitle(decade: Int, words: PhaseWords): String = when (decade) {
    1 -> words.block
    2 -> words.black
    3 -> words.neutrals
    4 -> words.checks
    5 -> words.protection
    6 -> words.gunman
    else -> words.more
}

/**
 * Заголовок колонки: 11 sp, прописные, разрядка 15 %, волосяная линия под ним.
 *
 * Публичный внутри модуля, потому что высота ленты снимается **с этого самого стиля**:
 * слот, померенный одним стилем и нарисованный другим, — два слота.
 */
internal val RibbonTitleStyle = MafiaType.micro.copy(
    fontWeight = FontWeight.SemiBold,
    letterSpacing = 0.15.em,
)

/**
 * Строка роли: тот же кегль, строка 18 dp — **и это пол, а не высота полосы**.
 *
 * Высоту даёт замер (`NightRhythm.SlotRows.ribbonRow`), потому что 18 sp при системном
 * масштабе 1.5 занимают около 27 dp, а не 18: `sp → dp` с Android 14 идёт через
 * `FontScaleConverter` и пропорцией быть перестало.
 *
 * `pinnedToSlot` тут нет намеренно, в отличие от закреплённых слотов шапки. Строка ленты
 * рисуется обычным `Text` и своим интерлиньяжем: 18 sp при кегле 11 — это 5 dp воздуха,
 * которые лента и нарисовала. Обрезав их у замера, полосу пришлось бы мерить одним, а рисовать другим — то есть
 * завести ровно ту рассогласованность, против которой замер и введён ([[the-game-screens-on-any-phone#A slot is measured from its text, not computed from its type size]]).
 */
internal val RibbonRoleStyle = MafiaType.micro.copy(lineHeight = 18.sp)

/** Образец строки: буква с выносным элементом вверх и вниз — строка полной высоты. */
internal const val RIBBON_SAMPLE = "Ару"

/**
 * Лента фаз — то, что стоит на месте левого жёлоба. Жёлоб забирал 44 dp ширины на всю высоту
 * экрана ради шести слов и заставлял реплику 34 sp переноситься по-разному на разных шагах;
 * лента лежит горизонтально сверху и не отнимает у реплики ничего.
 *
 * Уходит за правый край и прокручивается: обрез сам сообщает, что фаз больше, чем видно.
 * Полноширинная — поля 24 dp она рисует себе сама, поэтому в неё можно уехать пальцем
 * до самого края экрана.
 *
 * **На низком экране лента теряет имена, но не форму.** Третьей ступенью лестницы стояло
 * «лента в одну строку, только текущая фаза», и это был худший из возможных разменов:
 * лента существует, чтобы ведущий видел форму ночи и своё место в ней, и первым же
 * уплотнением она этой способности лишалась. Остаётся деталь, теряется контекст — при том
 * что деталь дублируется репликой в 34 sp рядом. Правильный размен обратный: **колонки
 * остаются все, исчезают имена ролей под ними**, и он вдвое выгоднее — 36 dp вместо 18.
 *
 * **Текущая фаза держится в видимой области сама.** На узком экране четыре заголовка
 * не помещаются, и уезжать должна пройденная часть, а не предстоящая: лента встаёт так,
 * чтобы текущая колонка стояла у левого края и всё, что после неё, было видно. Прокрутка
 * мгновенная: движущийся источник света в тёмной комнате не окупается ничем, а лента
 * ездит на каждом шаге ночи.
 *
 * **Лента закреплена на двух строках, а колонка длиннее прокручивается внутри себя.**
 * Раньше высота ленты шла за самой длинной колонкой. Внутри партии это было верно — состав
 * заморожен на рассадке, — но тогда **ответ на вопрос «помещается ли стол» зависел
 * от содержимого редактора ролей**: ведущий заводит шестую чёрную роль, и стол, помещавшийся
 * вчера, сегодня нет, без единой видимой причины. Полный набор чёрных (мафия, дон, адвокат,
 * тихушник, крёстный) добавлял 54 dp к и без того не помещающемуся экрану.
 *
 * **Лента не только ночная.** Тот же компонент стоит на дневном голосовании и показывает
 * там круги дня: «Круг 1», «Перестрелка», «Поднимать всех» (`VoteRhythm.circles`, макет 11).
 * Ролей под заголовками там нет вовсе, поэтому состояние колонки приходит полем
 * [PhaseColumn.status], а не выводится из них. Ночь этого поля не задаёт и ведёт себя
 * ровно как прежде.
 *
 * **Прозрачности здесь нет ни в одном состоянии.** Будущие шаги стояли на `textDim` под
 * `alpha = 0.3f`, что даёт 1.73:1 — ниже волосяной линии: компонент, чья работа показать
 * форму ночи целиком, показывал её неразличимо ([[light-colour-and-type#Inert is only for what cannot be touched]]). Состояния задаются токенами:
 * текущий шаг `text`, будущие `textDim`, пройденные и потраченные `textInert`.
 */
@Composable
fun PhaseRibbon(
    columns: List<PhaseColumn>,
    headsOnly: Boolean,
    rolesHeight: Dp,
    modifier: Modifier = Modifier,
    /**
     * Поля, которые лента рисует себе сама. Ночь стоит во всю ширину экрана и рисует их
     * сама (24 dp), чтобы в неё можно было уехать пальцем до края; день ставит ленту
     * внутрь уже отступленной колонки экрана, и вторые 24 dp были бы отступом от отступа.
     */
    sidePad: Dp = RIBBON_SIDE_PAD,
) {
    val colors = LocalMafiaColors.current
    val current = currentPhaseIndex(columns)
    val scroll = rememberLazyListState()
    // Текущая колонка встаёт к левому краю — значит уезжает пройденное, а предстоящее
    // остаётся видно. Список сам ничего не двигает, когда двигать нечего: на широком
    // экране все заголовки помещаются, и сдвиг выходит нулевым.
    LaunchedEffect(current, columns.size) { scroll.scrollToItem(current) }

    Box(modifier = modifier.clipToBounds()) {
        LazyRow(
            state = scroll,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = sidePad),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            items(columns.size, key = { columns[it].title }) { index ->
                PhaseColumnView(column = columns[index], headsOnly = headsOnly, rolesHeight = rolesHeight)
            }
        }

        // Обрез, а не многоточие: край сообщает «дальше есть ещё», ничего не занимая.
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(40.dp)
                .fillMaxHeight()
                .drawBehind {
                    drawRect(Brush.horizontalGradient(listOf(Color.Transparent, colors.ground)))
                },
        )
    }
}

@Composable
private fun PhaseColumnView(column: PhaseColumn, headsOnly: Boolean, rolesHeight: Dp) {
    val colors = LocalMafiaColors.current
    val status = columnStatus(column)
    val current = status == WakeStatus.CURRENT

    // Заголовок и его линейка меняют светлоту вместе: текущий шаг читается по обоим,
    // а не по одному только тексту.
    val rule = if (current) colors.border else colors.hairline
    val title = when (status) {
        WakeStatus.CURRENT -> colors.text
        WakeStatus.FUTURE -> colors.textDim
        WakeStatus.PAST, WakeStatus.SPENT -> colors.textInert
    }

    Column {
        Text(
            text = column.title.uppercase(),
            style = RibbonTitleStyle,
            // Три токена, а не два: ночь заголовками различала «здесь я сейчас» и «будет»,
            // и большего ей не требовалось. Круг, который не понадобился, — третье
            // состояние, и на `textDim` он остался бы неотличим от ждущего.
            color = title,
            maxLines = 1,
            // Линейка рисуется под текстом, а не отдельным элементом: ширина колонки задана
            // самым длинным словом в ней, и `fillMaxWidth` растянул бы её на весь экран.
            modifier = Modifier
                .drawBehind {
                    drawLine(
                        color = rule,
                        start = Offset(0f, size.height),
                        end = Offset(size.width, size.height),
                        strokeWidth = 1.dp.toPx(),
                    )
                }
                .padding(bottom = 7.dp),
        )
        val rows = ribbonRows(column, headsOnly)
        if (rows.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            // Две строки — и прокрутка внутри колонки, а не рост ленты. Прокрутка, а не обрез:
            // роль, выпавшая из ленты насовсем, — это молчаливая обрезка, которой нет нигде.
            //
            // Высота приходит замером, а не числом: 36 dp были верны ровно при масштабе 1.0,
            // а на 1.5 строка занимает около 27, и вторая роль выглядела срезанной пополам.
            // Что колонка при этом прокручивается, ведущему не видно, и разницы между
            // «обрезано» и «выглядит обрезанным» для него нет.
            Column(
                modifier = Modifier
                    .height(rolesHeight)
                    .verticalScroll(rememberScrollState()),
            ) {
                rows.forEach { item -> RoleLine(item) }
            }
        }
    }
}

@Composable
private fun RoleLine(item: WakeItem) {
    val colors = LocalMafiaColors.current
    Text(
        text = wakeItemLabel(item, factionWords()),
        style = RibbonRoleStyle,
        fontWeight = if (item.status == WakeStatus.CURRENT) FontWeight.SemiBold else FontWeight.Medium,
        color = when (item.status) {
            WakeStatus.CURRENT -> colors.text
            WakeStatus.FUTURE -> colors.textDim
            WakeStatus.PAST, WakeStatus.SPENT -> colors.textInert
        },
        // Потраченный `ONCE_PER_GAME` остаётся зачёркнутым до конца партии: он молча пропадает
        // из плана движка, и без этой строки ведущий гадает, почему тот перестал просыпаться.
        textDecoration = if (item.status == WakeStatus.SPENT) TextDecoration.LineThrough else null,
        maxLines = 1,
    )
}

/**
 * Поле ленты по умолчанию — то же, которым ночь стоит во всю ширину экрана.
 *
 * Число живёт здесь, а не в ритме ночи, откуда пришло: лента общая, и её умолчание —
 * её собственная мера. `NightRhythm.SIDE_PAD` этому числу равен и остаётся мерой ночи,
 * которой она отступает **всё остальное**.
 */
private val RIBBON_SIDE_PAD = 24.dp

/**
 * Меры самой ленты — те, что не зависят от того, чью ленту рисуют.
 *
 * Жили в ритме ночи, и ритм голосования брал их оттуда: `VoteRhythm.ribbonSlot` считал
 * полосу **тем же кодом**, что и ночь, — иначе два замера разошлись бы на первой же правке
 * ритма ленты. Правило верное, место чужое: пока меры лежали у ночи, день импортировал ночь,
 * а ночь импортировала у дня слово отмены, и два экрана держались кольцом ради двух чисел.
 */
object RibbonMetrics {

    /** Воздух над лентой — граница с системой, а не отступ ритма. */
    val TOP_GAP = 12.dp

    /** Строка заголовка колонки — нарисованная. Настоящую высоту снимает замер. */
    val HEAD_ROW = 14.dp

    /** Волосяная линия под заголовком: 7 до неё, 8 после. Числа ритма, а не текста. */
    private val HEAD_RULE = 7.dp
    private val HEAD_GAP = 8.dp

    /** Заголовок колонки с линейкой под ним: 14 текста, 7 до линии, 8 после. */
    val HEAD = HEAD_ROW + HEAD_RULE + HEAD_GAP

    /**
     * Заголовок с линейкой **по замеру строки**: ритм задаёт пол, замер — рост.
     *
     * Одна формула на ночь и на день. Совпадать двум замерам мало — они обязаны быть
     * одним замером.
     */
    fun head(headRow: Dp): Dp = maxOf(HEAD_ROW, headRow) + HEAD_RULE + HEAD_GAP
}

