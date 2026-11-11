package me.strlnkv.mafia.app.common

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.R
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaType
import kotlin.math.roundToInt

/**
 * Экран, которому переключатель «Не масштабировать игровые экраны» разрешает игнорировать
 * системный масштаб целиком.
 *
 * Список — **по макетам, а не по памяти** ([[the-game-screens-on-any-phone#Which screens may ignore the system font scale]]). Прошлая редакция знала три экрана и забыла
 * два: лист выбора голосующих и отказ города голосовать. У обоих свои закреплённые слоты,
 * и ровно поэтому они здесь.
 *
 * @param mockups номера макетов, по которым список сверяется. Не украшение: пока список жил
 *   прозой в KDoc, «голосование» означало то ли экран 11, то ли все три его состояния, —
 *   и два из трёх выпали молча.
 *
 * **Признака `pinnedSlots` у строк больше нет, и это не потеря сведений.** Он отвечал
 * на вопрос «есть ли у экрана слоты, закреплённые по высоте», а слоты есть не у всех: у доски,
 * разбора, итога и листа фолов закреплять нечего. Проверяется теперь другое — в
 * `PinnedHeaderTest`: каждый экран этого списка обязан стоять либо в реестре закреплённых
 * слотов (`registry`), либо в `pinnedWithoutSpread` («закреплено, показать нечего»; там стоит `CITY_SKIP`), либо в
 * `nothingToPin` («закреплять нечего») с названной причиной. Варианта «забыли» быть не должно:
 * экран, которого нет ни в одном из этих списков, тест называет по имени.
 */
enum class ScaledGameScreen(val mockups: String) {
    NIGHT_MASTER("06, 06p, 06z, 06e, 07, 08, 08b, 08c"),
    VOTE("11"),
    VOTER_PICKER("11b"),
    CITY_SKIP("11c"),
    DEALING("09"),

    /**
     * Доска ночи. **Поднимается поверх видимого мастера** — и до этой правки поднималась
     * в другом масштабе: обёртка мастера закрывалась выше по дереву, а лист стоял снаружи.
     * Ведущий, включивший «Не масштабировать игровые экраны», видел два масштаба
     * одновременно, а не по памяти.
     */
    NIGHT_BOARD("09"),

    /** Разбор ночи. */
    NIGHT_SUMMARY("10, 10b"),

    /** Итог партии. */
    GAME_OVER("13"),

    /** Лист фолов — поднимается поверх голосования, как доска поверх мастера. */
    FOUL_SHEET("11d"),
}

/**
 * Снимает ли текущее поддерево системный масштаб. Стоит `CompositionLocal`, а не параметром
 * у каждого экрана: 11b и 11c — всплывающие листы внутри голосования, и протаскивать флаг
 * через два уровня частных composable значило бы завести два места, где его можно забыть.
 */
val LocalIgnoreGameFontScale = staticCompositionLocalOf { false }

/**
 * Закреплённый слот и то, что в него намеряли.
 *
 * **Вместимость слота считается по измеренной высоте текста, а не по кеглю, умноженному
 * на масштаб** ([[the-game-screens-on-any-phone#A slot is measured from its text, not computed from its type size]]). Порог не константа и не формула: до Android 14 системный масштаб
 * линеен, и «76 dp × 1.3» — правда; с Android 14 крупные кегли растут заметно медленнее
 * мелких, `sp → dp` проходит через `FontScaleConverter`, и пропорцией это быть перестаёт.
 * Приложение живёт на обеих сторонах границы, поэтому число, верное на одной стороне,
 * ложно на другой, — а замер верен на обеих и переживёт следующее изменение кривой.
 */
data class PinnedSlot(val name: String, val slot: Dp, val measured: Dp) {

    /** Строго больше: слот сверяют с замером ([[the-game-screens-on-any-phone#A slot is measured from its text, not computed from its type size]]), и равенство ещё не переполнение. */
    val overflows: Boolean get() = measured > slot
}

/**
 * Что сказать ведущему — или `null`, когда говорить нечего.
 *
 * Отказ называет замер, а не процент: процента больше нет, и назвать его нельзя — на разных
 * Android он означает разное. Ведущему при этом нужен не замер, а знание, что ничего
 * не срезано, поэтому числа стоят в скобках, а фраза остаётся про поведение.
 */
fun gameSlotRefusal(slots: List<PinnedSlot>, slotTemplate: String, refusalTemplate: String): String? {
    val over = slots.filter { it.overflows }
    if (over.isEmpty()) return null
    val listed = over.joinToString("; ") { slot ->
        String.format(slotTemplate, slot.name, slot.measured.value.roundToInt(), slot.slot.value.roundToInt())
    }
    return String.format(refusalTemplate, listed)
}

/**
 * Во сколько dp встанут [rows] строк стиля [style] при текущем системном масштабе.
 *
 * Меряется настоящим `TextMeasurer` — тем же движком, которым текст потом и рисуется.
 * Любой пересчёт «кегль × масштаб × интерлиньяж» повторил бы здесь кривую, которую система
 * вправе поменять в следующей версии, и разошёлся бы с ней молча.
 *
 * Меряется **образец, а не текст шага**: решение обязано зависеть от стиля и системного
 * масштаба, но не от того, какое слово стоит на экране сейчас. Иначе отказ появлялся бы
 * и исчезал посреди ночи — а сетка, стоящая на месте ([[the-game-screens-on-any-phone#Pinned header slots hold the seat grid still]]), держится ровно на том, что шапка между шагами не меняется.
 */
fun measuredRowsHeight(
    measurer: TextMeasurer,
    density: Density,
    style: TextStyle,
    rows: Int,
): Dp = with(density) {
    measurer.measure(
        text = List(rows.coerceAtLeast(1)) { SAMPLE_ROW }.joinToString("\n"),
        style = style.pinnedToSlot(),
        maxLines = rows.coerceAtLeast(1),
        constraints = Constraints(),
        // Плотность передаётся замерщику, а не только в перевод px → dp: `TextMeasurer` держит
        // свою, снятую при создании, и без этого параметра «померить без системного масштаба»
        // возвращало бы ровно то же, что и с ним, — а от этого зависит, честно ли предлагать
        // ведущему кнопку «не масштабировать игровые экраны».
        density = this@with,
    ).size.height.toDp()
}

/** Образец строки: буква с выносным элементом вверх и вниз — строка полной высоты. */
private const val SAMPLE_ROW = "Ару"

/**
 * Во сколько dp встанет [text] стилем [style], когда его рисуют на ширине [width].
 *
 * Отличие от [measuredRowsHeight] — в том, что рядов заранее не знают: их считает сам
 * замерщик по переносам, и ответ зависит и от ширины, и от системного масштаба. Именно это
 * и нужно закреплённому слоту ([[the-game-screens-on-any-phone#A pinned slot reserves the most it will ever show]]), чья высота не назначена рядами: «Просыпается Мафия»
 * на 360 dp встаёт в два ряда, «Просыпается Дон» — в один, и разницу обязан знать расчёт,
 * а не обнаруживать раскладка.
 *
 * Переносы считает `TextMeasurer` — тот же движок, которым текст потом и рисуется. Прикидка
 * «средняя ширина знака × число знаков» промахивается в обе стороны и промахивается молча
 * (та же причина, что у [measuredTextWidth]).
 */
fun measuredTextHeight(
    measurer: TextMeasurer,
    density: Density,
    style: TextStyle,
    text: String,
    width: Dp,
): Dp = measuredTextHeight(measurer, density, style, AnnotatedString(text), width)

/**
 * То же для строки, набранной **не одним начертанием**: подпись действия мастера ночи — это
 * «Прикрывает» полужирным и «· один раз за партию» тише, и переносится она как одна строка,
 * а не как два соседа.
 *
 * Перегрузка, а не второй расчёт: пока подпись была `Row` из двух `Text`, перенос был
 * невозможен вовсе — `Row` ширину делит, а не переносит, — и обе половины стояли
 * с `maxLines = 1`, то есть резались по правому краю молча.
 */
fun measuredTextHeight(
    measurer: TextMeasurer,
    density: Density,
    style: TextStyle,
    text: AnnotatedString,
    width: Dp,
): Dp = with(density) {
    measurer.measure(
        text = text,
        style = style,
        constraints = Constraints(maxWidth = width.roundToPx().coerceAtLeast(0)),
        // Та же причина, что и в `measuredRowsHeight`: `TextMeasurer` держит свою плотность,
        // снятую при создании, и без этого параметра замер «как было бы без системного
        // масштаба» вернул бы ровно то же, что и замер с ним.
        density = this@with,
    ).size.height.toDp()
}

/**
 * Высота закреплённого слота шапки игрового экрана, который на разных шагах показывает разный
 * текст.
 *
 * **Слот держит всё, что в нём когда-либо встанет, и потому не зависит от того, что стоит
 * в нём сейчас** — это и есть закрепление. Ради него [current] и [others] принимаются
 * порознь, а не одним списком: подпись говорит, что текущий шаг входит в расчёт **наравне**
 * с остальными, и любая правка, начинающая мерить только его, видна и в диффе, и тесту.
 *
 * Именно эта проверка и нарушалась на ночи знакомства: соседний слот — под строку отказа —
 * стоял всегда, «иначе появившаяся строка сдвигает сетку под пальцем ведущего», а к реплике
 * то же правило не применили. Правило было сформулировано и прогнано по одному элементу
 * из двух соседних.
 *
 * @param current текст этого шага.
 * @param others всё, что тот же слот показывает на других шагах. Набор известен заранее:
 *   состав стола заморожен на рассадке.
 * @param measure высота текста при той ширине, на которой его рисуют.
 */
fun pinnedHeaderSlot(current: String, others: List<String>, measure: (String) -> Dp): Dp =
    (others + current).maxOf(measure)

/**
 * Сколько по горизонтали займёт [text] стилем [style] при текущем системном масштабе.
 *
 * Та же причина, что и у [measuredRowsHeight], только по другой оси: **ширина столбца
 * считается по содержимому, а не назначается числом.** Оценка «средняя ширина знака ×
 * число знаков» промахивается в обе стороны и промахивается молча — в Golos Text слово
 * «партий» при 11 sp занимает 38.4 dp против прикидочных тридцати, — а число, снятое
 * с одной ширины экрана, перестаёт быть верным на первом же шаге системной настройки шрифта.
 *
 * В отличие от [measuredRowsHeight] меряется **настоящий текст**, а не образец: столбец
 * держит то, что в нём стоит. Ездить между шагами ему нечем — на доске, в раскрытии
 * и в таблице статистики содержимое столбца за время показа не меняется.
 */
fun measuredTextWidth(
    measurer: TextMeasurer,
    density: Density,
    style: TextStyle,
    text: String,
): Dp = with(density) {
    measurer.measure(text = text, style = style, maxLines = 1, constraints = Constraints())
        .size.width.toDp()
}

/**
 * Стиль закреплённого слота: интерлиньяж применяется **точно**, без добавочных полей шрифта
 * сверху и снизу.
 *
 * Без этого одна строка `cue` (34 / 38) занимает 40 dp вместо 38: Golos Text просит под
 * выносные элементы больше, чем задано интерлиньяжем, и Compose по умолчанию эту разницу
 * оставляет. Слоты из таблицы [GameTypeScale] посчитаны по интерлиньяжу (76 = 38 × 2), а не измерены ([[the-game-screens-on-any-phone#A slot is measured from its text, not computed from its type size]]), — то есть **реплика
 * не помещалась в свой слот уже при масштабе 1.0**, и `clipToBounds` срезал 4 dp молча.
 *
 * Применяется и к замеру, и к рисованию — одним и тем же значением: слот, померенный одним
 * стилем и нарисованный другим, это два слота.
 */
fun TextStyle.pinnedToSlot(): TextStyle = copy(
    lineHeightStyle = LineHeightStyle(
        alignment = LineHeightStyle.Alignment.Center,
        trim = LineHeightStyle.Trim.Both,
    ),
    platformStyle = PlatformTextStyle(includeFontPadding = false),
)

/**
 * Оболочка игрового экрана: [screen] — тот самый список, по которому переключатель работает.
 *
 * **Переключатель не поднимает порог — порога больше нет.** Он снимает системный масштаб
 * с игровых экранов целиком, чтобы ведущий с масштабом 1.5 не терял раскладку там, где она
 * выучена; всё остальное приложение масштабируется как обычно — настройки, клуб, архив
 * и статистика читают текст, а не ведут партию.
 *
 * Подменяется `LocalDensity`, а не кегли: кеглей на игровых экранах два десятка, и вычесть
 * масштаб из каждого значит завести двадцать мест, где это можно забыть.
 *
 * `content` composes from this one `CompositionLocalProvider`, never from a second, earlier call
 * site. A bare `content()` before the provider and `content = content` inside it are two
 * different points in the slot table for the same lambda; a mid-screen toggle of
 * `LocalIgnoreGameFontScale` that switches between them would read to Compose as `content`
 * moving, dropping everything it `remember`s while the model underneath keeps its own state —
 * exactly the shape of the skip-miss regression this task closes for the vote screen's
 * `skipAsk`. No control that flips the local can appear mid-vote today, so nothing yet proves
 * this against a running screen; `GameScaleTest` holds the shape instead.
 */
@Composable
fun GameScreenScale(screen: ScaledGameScreen, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val effective = if (LocalIgnoreGameFontScale.current && density.fontScale != 1f) {
        Density(density = density.density, fontScale = 1f)
    } else {
        density
    }
    CompositionLocalProvider(LocalDensity provides effective, content = content)
}

/**
 * Причина обычным текстом с левой линейкой — так в этом приложении выглядит всё, что не
 * получилось ([[buttons-and-shapes#A dead button instead of an error]]). Ни красного, ни значка: **мёртвый путь вперёд громче красной строки.**
 */
@Composable
fun ReasonNote(text: String, modifier: Modifier = Modifier) {
    val colors = LocalMafiaColors.current
    // `IntrinsicSize.Min` — иначе `fillMaxHeight` у линейки берёт всю высоту родителя,
    // и строка причины выталкивает с экрана то, что стоит под ней.
    Row(modifier = modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Spacer(
            Modifier
                .width(1.dp)
                .fillMaxHeight()
                .drawBehind { drawRect(colors.hairline) },
        )
        Text(
            text = text,
            style = MafiaType.note,
            color = colors.textDim,
            modifier = Modifier.padding(start = 12.dp),
        )
    }
}

/**
 * Экран вместо экрана: игровой шаг, чей текст не встаёт в закреплённые слоты при этом
 * системном масштабе.
 *
 * Отказ, а не срезанная строка, — и отказ с выходом: одна кнопка, снимающая масштабирование
 * с игровых экранов. Тупик, из которого ведущий уходит в системные настройки посреди партии,
 * был бы хуже обрезки.
 *
 * **Выход обязан быть на экране, а не за его краем.** Отказ приходит на самом низком экране
 * при самом крупном шрифте — то есть ровно там, где сам он занимает больше всего места:
 * на 320 × 480 при масштабе 1.5 причина в три строки выталкивала кнопку за нижний край,
 * и предложенного выхода не было видно вовсе. Отказ с невидимым выходом — это тупик,
 * то есть та самая вещь, которую он обещал не делать.
 *
 * Поэтому колонка **прокручивается**, а высоту держит не меньше экрана: пока содержимое
 * влезает, оно стоит по центру, как и было нарисовано; когда перестаёт — прокручивается,
 * а не обрезается. `heightIn(min = экран)` тут не украшение: без него центрирование внутри
 * прокрутки перестаёт что-либо значить, и на просторном экране отказ прилипал бы к верху.
 */
@Composable
fun GameFontScaleRefusal(
    title: String,
    reason: String,
    onIgnoreScale: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val screen = maxHeight
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .heightIn(min = screen)
                .fillMaxWidth()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(text = title, style = MafiaType.cue, color = LocalMafiaColors.current.text)
            Spacer(Modifier.height(16.dp))
            ReasonNote(reason)
            Spacer(Modifier.height(24.dp))
            // Подпись — слово в слово та же, что у переключателя в настройках: ведущий должен
            // узнать её, когда дойдёт до настроек, а не гадать, ту ли он выключил. **Слово
            // в слово и значит целиком:** двух строк ей хватало на 360 dp при масштабе 1.0
            // и не хватало при 1.5 — на экране оставалось «Не масштабировать», то есть
            // другая команда, а не сокращённая эта. Кнопка держит рост минимумом и растёт
            // вместе с подписью; экран под ней прокручивается.
            MafiaOutlinedButton(
                text = stringResource(R.string.common_ignore_game_font_scale),
                onClick = onIgnoreScale,
                modifier = Modifier.fillMaxWidth(),
                maxLines = 4,
            )
        }
    }
}
