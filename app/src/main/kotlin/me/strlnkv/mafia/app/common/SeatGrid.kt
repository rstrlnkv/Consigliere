package me.strlnkv.mafia.app.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaColors
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.SeatNo

/**
 * Одна плитка места — данные, а не решение. Экран, который строит список `SeatTile`,
 * решает, кто мёртв, кто недоступен и что выбрано; сама плитка только рисует. Порядок, в котором состояния раздаются каналам, — [[the-seat-tile#A seat tile's states are dealt by peripheral legibility]].
 *
 * `faction`/`roleName` независимы: значок фракции рисуется, когда он передан, точная роль —
 * только под долгим нажатием, и то в пилюле рядом, никогда печатью на самой плитке
 * ([[signs-and-glyphs#A seat tile is read over a shoulder]]: на плитке места знака роли нет никогда).
 *
 * **Кому его передавать, решает экран, и «всем живым» — неверный ответ.** Плитка читается
 * через плечо соседа целиком, а не только словом: синий ромб выдаёт мафию не хуже названия
 * роли. Мастер ночи и голосование не передают фракцию вовсе; раздача — только тому месту,
 * которое ведущий отмечает прямо сейчас. Открытый стол живёт на доске, в разборе ночи
 * и на конце партии.
 */
data class SeatTile(
    val seatNo: SeatNo,
    val name: String,
    val faction: Faction? = null,
    val dead: Boolean = false,
    /**
     * Допустимая цель этого шага. **Недопустимая — не мёртвая:** это живой человек,
     * который через шаг снова станет доступен, и красится он `textDim`, а не `textInert`.
     */
    val eligible: Boolean = true,
    val selected: Boolean = false,
    /** Линейка снизу — место действует на этом шаге. Цвет её независим от `faction` этого места. */
    val actingColor: Color? = null,
    val roleName: String? = null,
    /**
     * Режим голосования ([[the-seat-tile#The vote tile keeps the night tile's geometry]]): номер остаётся в углу, счёт встаёт посередине над именем, имя под ним
     * во всю ширину. Ноль рисуется прочерком, а не «0», — тогда любая цифра означает,
     * что голоса есть, и ведущий ищет глазами свет.
     */
    val count: Int? = null,
    /** Третья строка под именем: кто голосует за это место, куда уже ушла эта рука, «×2» мэра. */
    val note: String? = null,
    /**
     * Короткая замена [note] на случай, когда полная не влезает в плитку.
     *
     * Нужна ровно там, где строка растёт с числом мест: список проголосовавших
     * («1 · 2 · 3 · 4 · 5 · 6») занимает 71.6 dp в окне 76.7 и **седьмую руку уже
     * не вмещает**. Обрезка здесь молчалива и врёт не про длину, а про **состав**:
     * плитка скажет «за него 1·2·3·4·5·6», когда голосовали ещё и седьмой с девятым,
     * и ничем не покажет, что чего-то не хватает. Семь голосов из десяти живых —
     * обычный исход круга, а не край.
     *
     * Пусто здесь означает «у этой строки короткой формы нет и не нужно»: «×2» и «→ 3»
     * шире плитки не бывают ни при каком столе.
     */
    val noteShort: String? = null,
    /**
     * Сколько фолов у места. Ноль не рисуется вовсе: метка на каждой плитке перестала бы
     * означать «у него есть фолы» и стала бы частью рисунка плитки.
     *
     * Рисуется точками, а не числом, и до четырёх: считать точки быстрее, чем читать цифру,
     * а больше четырёх фолов не бывает ни при одном пороге — на четвёртом место уходит.
     */
    val fouls: Int = 0,
)

/**
 * Одна геометрия сетки, три режима экрана. 3 колонки при N ≤ 9, 4 иначе.
 *
 * Обе стороны плитки **вычисляются** ([SeatGridForm]), а не зашиты: 72 × 80 — это размер
 * на 360 dp, а не размер вообще. Ширину задаёт экран, высоту — остаток, и ряд занимает всю
 * ширину контента: потолка у плитки нет, потому что потолок на плитке оставлял дыру
 * в правом краю ряда ([[the-game-screens-on-any-phone#The tile takes its width from the screen and its height from the remainder]]).
 *
 * [form] приходит снаружи там, где раскладка экрана уже посчитала её себе, — иначе те же
 * колонки и та же плитка считались бы дважды и разошлись бы молча, а разъехавшись, дали бы
 * **сетку, съехавшую между шагами**. Где формы нет, сетка считает её из отданной ей рамки.
 *
 * Список `tiles` обязан покрывать все места стола, включая мёртвые и недопустимые —
 * фильтровать его нельзя ([[the-interface#The layout of the game screens is computed ahead and identically]]): форма сетки замораживается
 * на рассадке, а не пересчитывается по тому, кто сейчас может быть целью.
 */
@Composable
fun SeatGrid(
    tiles: List<SeatTile>,
    onTap: (SeatNo) -> Unit,
    modifier: Modifier = Modifier,
    form: SeatGridForm? = null,
    /**
     * Долгое нажатие по месту. `null` — жест занят показом роли (`SeatTile.roleName`):
     * два действия на одном жесте не разведёшь, а роль под пальцем — то, ради чего этот
     * жест на плитке и появился.
     */
    onLongPress: ((SeatNo, Rect) -> Unit)? = null,
) {
    val colors = LocalMafiaColors.current
    // Поле, которое занимает сверху номер места, — по замеру, один раз на всю сетку.
    // Цифры Plex Mono табличные, все одной высоты, и мерить достаточно одну.
    val marks = rememberSeatTileMarks()
    BoxWithConstraints(modifier = modifier) {
        // **Форма, посчитанная снаружи, ужимается по настоящей рамке.**
        //
        // `form` приходит с экрана, чтобы день и ночь считали одну и ту же геометрию, — но
        // считает его экран по **предсказанному** остатку, а рамка здесь настоящая. Между
        // ними набегает округление: на телефоне владельца сетка просила 312.6 dp, получала
        // 311.3, и последний ряд обрезался нижним краем — у плиток 9 и 10 не было нижней
        // границы вовсе. Ровно то, что владелец увидел на экране как «кнопки перекрывают
        // сетку»: перекрытия не было, была срезанная строка.
        //
        // Ужимается **только высота плитки**. Колонки и ряды заморожены рассадкой ([[the-game-screens-on-any-phone#A seat keeps its place from step to step and from game to game]]),
        // и трогать их нельзя: место обязано остаться на своей строке до конца партии.
        val plan = (form ?: seatGridForm(tiles.size, maxWidth, maxHeight)).fitInto(maxHeight)

        if (plan.sideScroll) {
            SideScrollGrid(tiles = tiles, form = plan, marks = marks, onTap = onTap, onLongPress = onLongPress)
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(plan.columns),
                horizontalArrangement = Arrangement.spacedBy(SeatGridMetrics.GAP),
                verticalArrangement = Arrangement.spacedBy(SeatGridMetrics.GAP),
                // **Вниз, а не вверх** ([[the-game-screens-on-any-phone#The seat grid stands at the bottom, above the buttons]]): плитки стоят над кнопками, потому что большой
                // палец достаёт нижнюю треть экрана не сгибаясь, а перехват телефона
                // в темноте — это выпущенный телефон.
                //
                // Рамка задаёт высоту, но не говорит, где эта высота стоит в остатке, —
                // и до правки не говорил никто: сетка вставала в верх рамки. На мастере
                // ночи это не было видно, потому что там рамка равна росту сетки
                // (`NightRhythm.NightLayout.gridBox`), и верх рамки совпадает с низом.
                // Там же, где рамкой служит остаток `weight(1f)` — на ночи знакомства
                // и на голосовании, — сетка уезжала под шапку: на 448 × 997 со столом
                // на четыре под ней оставалось 374 dp пустоты, а низ рамки был занят
                // ничем. Одна и та же сетка стояла на двух экранах одной ночи по-разному.
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .width(plan.width),
            ) {
                items(tiles, key = { it.seatNo.value }) { tile ->
                    SeatTileView(
                        tile = tile,
                        width = plan.tileWidth,
                        height = plan.tileHeight,
                        marks = marks,
                        onTap = onTap,
                            onLongPress = onLongPress,
                    )
                }
            }
        }

        // **Ряд, уехавший вниз, обязан сказать, что он там есть.** Сетка выше отданной ей
        // рамки прокручивается (четвёртая уступка, [[the-game-screens-on-any-phone#Where the concessions end, the grid scrolls inside its frame]]), а обрыв без растушёвки читается как
        // конец стола — ровно то, за что растушёван ([[the-game-screens-on-any-phone#An edge that hides more is feathered]]) правый край ленты и боковой прокрутки.
        // Разница дороже, чем кажется: «мест больше нет» и «мест не видно» — это разные
        // ответы на один взгляд, и ведущий в темноте различает их только по этой полоске.
        //
        // **Признаков прокрутки два, и растушёвка одна.** `plan.scrolls` — предсказание
        // экрана: лестница уступок дошла до последней ступени, а на голосовании ещё и
        // строка промаха висит поверх отданного ей резерва (`VoteScreen`), и экран знает
        // об этом, а сетка нет. `plan.height > maxHeight` — правда этой рамки: между
        // предсказанным остатком и настоящим набегает округление, и `fitInto` его не всегда
        // добирает. Ни один из двух не покрывает другой, поэтому «или», а не выбор.
        //
        // Рисуется она **один раз**. До правки две ветки клали её порознь — 40 dp здесь
        // и 12 dp снаружи, — и на зажатой раскладке обе условия выполнялись разом:
        // два градиента в одном месте, и нижние 12 dp гасли вдвое быстрее задуманного.
        if (plan.scrolls || plan.height > maxHeight) BottomFeather()
    }
}


/**
 * Две строки с боковой прокруткой — третья уступка ([[the-game-screens-on-any-phone#Two rows scrolling sideways rather than a grid scrolling down]]).
 *
 * **Две строки, а не вертикальная прокрутка:** при боковой ряд места не меняется никогда,
 * а вертикальная забирает и строку, и столбец — ведущий теряет и то, и другое разом. Форма
 * при этом совпадает с настоящим столом: два ряда лицом к лицу — это раскладка «только
 * напротив» из настройки стола.
 *
 * Порядок тот же построчный: места 1…⌈N/2⌉ сверху, остальные снизу. Плитка сохраняет
 * ширину, посчитанную для обычной сетки, — то есть выглядит ровно так, как ведущий привык,
 * и не сообщает размером, что что-то пошло не так.
 *
 * Правый край растушёван, как у ленты фаз: **обрыв без растушёвки читается как конец
 * списка**, а тут за краем есть ещё места.
 */
@Composable
private fun BoxScope.SideScrollGrid(
    tiles: List<SeatTile>,
    form: SeatGridForm,
    marks: SeatTileMarks,
    onTap: (SeatNo) -> Unit,
    onLongPress: ((SeatNo, Rect) -> Unit)?,
) {
    val colors = LocalMafiaColors.current

    // Вниз, как и обычная сетка: уступка меняет форму стола, а не то место экрана,
    // где ведущий его ищет.
    Box(modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().clipToBounds()) {
        // **Вертикальная прокрутка — не второй вид сетки, а обещание четвёртой уступки**
        // ([[the-game-screens-on-any-phone#Where the concessions end, the grid scrolls inside its frame]]): плитка зажата полом касания, ряды в отданную рамку не помещаются, и страница
        // разрешает крупному кеглю стоить возможности видеть все места разом, но не разрешает срезать молча.
        // Без неё ряд, не влезший в рамку, просто исчезал за её краем.
        //
        // Модификатор прокрутки, а не ленивый список: ленивый сочиняет строки, пока
        // не заполнит видимую часть, и на нулевой высоте не заполняет ничего.
        Box(modifier = Modifier.verticalScroll(rememberScrollState())) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(SeatGridMetrics.GAP),
            ) {
                for (column in 0 until form.columns) {
                    Column(verticalArrangement = Arrangement.spacedBy(SeatGridMetrics.GAP)) {
                        for (row in 0 until form.rows) {
                            val index = row * form.columns + column
                            if (index >= tiles.size) continue
                            Box(modifier = Modifier.width(form.tileWidth)) {
                                SeatTileView(
                                    tile = tiles[index],
                                    width = form.tileWidth,
                                    height = form.tileHeight,
                                    marks = marks,
                                    onTap = onTap,
                                        onLongPress = onLongPress,
                                )
                            }
                        }
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(SIDE_FEATHER)
                .fillMaxHeight()
                .drawBehind {
                    drawRect(Brush.horizontalGradient(listOf(Color.Transparent, colors.ground)))
                },
        )
    }
}


/** Растушёвка правого края — та же, что у ленты фаз: край сообщает «дальше есть ещё». */
private val SIDE_FEATHER = 40.dp

@Composable
private fun SeatTileView(
    tile: SeatTile,
    width: Dp,
    height: Dp,
    marks: SeatTileMarks,
    onTap: (SeatNo) -> Unit,
    onLongPress: ((SeatNo, Rect) -> Unit)? = null,
) {
    val colors = LocalMafiaColors.current
    val ink = seatTileInk(seatState(tile), colors)
    var revealing by remember(tile.seatNo) { mutableStateOf(false) }

    // **Плитка отвечала на касание единственная из всех целей приложения — ничем.**
    //
    // Отклик всего приложения (`MafiaIndication`) приезжает через `clickable`, а плитка
    // берёт жест сырым `pointerInput` — иначе долгое нажатие не отличить от обычного.
    // Значит ни щелчка, ни морфа до сих пор не доставалось самой частой цели партии: место
    // трогают по нескольку раз за каждый шаг ночи и за каждый круг дня.
    //
    // Отклик заводится **на том же детекторе жеста**, а не вторым путём: `onPress` уже
    // существует и уже дожидается отпускания. Второй `clickable` рядом дал бы два пути
    // к одному нажатию, и разошлись бы они молча — тот же корень, что у зависшего
    // голосования и утечки роли на раздаче.
    // **Морфа здесь нет намеренно, и это не забывчивость.** Плитка места со своей подложкой не морфит ([[motion-spec#What is refused, and why]]),
    // и довод у неё
    // из направления: «выбор плитки — 0 мс, мгновенная инверсия; тактильный отклик
    // и пиксель одновременны». Морф — движение краёв длиной 138 мс ровно на том контроле,
    // где потребован ноль. Я эту правку сделал и снял, прочитав таблицу форм: отклика
    // плитке не хватало, но не того.
    //
    // Щелчок при этом обязателен и его-то и не было — направление называет его в одной
    // строке с мгновенным пикселем.
    val haptics = LocalHapticFeedback.current
    val shape = TILE_SHAPE

    // Где плитка стоит на экране. Нужна тому, кто открывает над ней слой: карточка места
    // принадлежит месту, и вставать она обязана над **этой** плиткой, а не над серединой
    // экрана. Найдено на виртуалке: карточка четвёртого места открывалась там же, где
    // карточка первого, — то есть далеко от того, про кого рассказывала.
    var bounds by remember(tile.seatNo) { mutableStateOf(Rect.Zero) }

    var tileModifier = Modifier
        .fillMaxWidth()
        .height(height)
        .onGloballyPositioned { bounds = it.boundsInRoot() }
        .background(ink.fill, shape)
    ink.border?.let { tileModifier = tileModifier.border(1.dp, it, shape) }
    if (ink.tappable) {
        tileModifier = tileModifier.pointerInput(tile.seatNo) {
            detectTapGestures(
                onPress = {
                    // Щелчок на касании, а не на отпускании: подтверждать надо попадание,
                    // и подтверждать в тот же кадр (`MafiaIndication`).
                    haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                    tryAwaitRelease()
                    revealing = false
                },
                // **Один жест — одно действие.** Где плитка носит роль, долгое нажатие
                // показывает её; где не носит — даёт фол. Обоих сразу не бывает, и выбор
                // делает не плитка, а экран: тот, кто дал ей `roleName`, жест уже занял.
                onLongPress = when (onLongPress) {
                    null -> { _ -> revealing = true }
                    else -> { _ ->
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onLongPress(tile.seatNo, bounds)
                    }
                },
                onTap = { onTap(tile.seatNo) },
            )
        }
    }

    Box(modifier = tileModifier) {
        if (tile.faction != null && ink.glyph) {
            FactionGlyph(
                faction = tile.faction,
                color = if (ink.fill == colors.text) colors.ground else factionColor(tile.faction),
                modifier = Modifier.padding(6.dp).align(Alignment.TopStart),
            )
        }

        // Номер стоит один на оба лица плитки: он не зависит от того, идёт ночь или день,
        // и рисовать его дважды значило бы завести два места, где он может разойтись.
        SeatNumberMark(
            tile = tile,
            ink = ink,
            modifier = Modifier.align(Alignment.TopEnd).padding(top = SeatNameRule.NUMBER_TOP, end = SEAT_NUMBER_END),
        )

        if (tile.count != null) {
            VotingFace(tile = tile, ink = ink, width = width, height = height, marks = marks, colors = colors)
        } else {
            NightFace(tile = tile, ink = ink, width = width, height = height, marks = marks)
        }

        // **Череп несёт фракцию, если она у места есть.** Знак фракции покойной плитке
        // не рисуют — угол занят черепом, — и на открытом столе выходило, что раскрыты
        // только живые: на конце партии Ann и Dan оставались двумя одинаковыми тенями,
        // хотя экран для того и открыт, чтобы показать, кто кем был. Череп и есть тот
        // самый угол, и цвет ему ничего не стоит. Там, где фракция не передана (мастер
        // ночи, голосование), череп остаётся `textInert` — как и был.
        if (ink.skull) {
            DeadSkull(color = tile.faction?.let { factionColor(it) } ?: colors.textInert)
        }

        if (tile.actingColor != null && ink.ruler) {
            ActingRuler(color = tile.actingColor, shape = shape)
        }

        if (tile.fouls > 0) {
            Box(modifier = Modifier.align(Alignment.BottomStart)) {
                FoulDots(count = tile.fouls, ink = ink)
            }
        }

        if (revealing && tile.roleName != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .background(colors.raised, RoundedCornerShape(4.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Text(text = tile.roleName, style = MafiaType.micro, color = colors.text)
            }
        }
    }
}

/**
 * Фолы места — точками в нижнем левом углу плитки.
 *
 * **Точками, а не числом.** Счёт фолов ведущий читает боковым зрением, пока смотрит
 * на говорящего: три точки видно, не переводя взгляд, а цифру надо прочесть. Тот же довод,
 * по которому лента фаз показывает колонки, а не номер шага.
 *
 * Больше четырёх не бывает: регламентный порог — четыре, и на четвёртом место уходит.
 * Клуб может поставить три — тогда четвёртой точки не будет никогда, и это верно:
 * лишняя точка обещала бы запас, которого нет.
 *
 * Цвет — краска номера, а не своя: номер и точки это две служебные метки одного веса,
 * и на выбранном месте они обязаны перевернуться вместе с плиткой. Своя краска была бы
 * пятым каналом в `SeatTileInk` — там их четыре, и каждый чему-то отвечает.
 */
@Composable
private fun FoulDots(count: Int, ink: SeatTileInk) {
    Row(
        modifier = Modifier.padding(start = FOUL_DOTS_PAD, bottom = FOUL_DOTS_PAD),
        horizontalArrangement = Arrangement.spacedBy(FOUL_DOT_GAP),
    ) {
        repeat(count.coerceAtMost(FOUL_DOTS_MAX)) {
            Box(modifier = Modifier.size(FOUL_DOT).background(ink.number, CircleShape))
        }
    }
}

private val FOUL_DOT = 4.dp
private val FOUL_DOT_GAP = 3.dp
private val FOUL_DOTS_PAD = 6.dp

/** Больше четырёх фолов не бывает: на четвёртом место уходит при любом пороге стола. */
private const val FOUL_DOTS_MAX = 4

/**
 * Линейка «действует на шаге»: 2 dp по нижнему краю, цветом фракции, **внутри плитки**.
 *
 * Обрезка по [TILE_SHAPE] — не украшение. Нарисованная во всю ширину прямоугольником,
 * линейка выезжает из-под скругления 16 dp двумя углами и перестаёт быть частью плитки:
 * на сборке она читалась подчёркиванием под карточкой, то есть случайной полосой,
 * а не состоянием места. Собственный контейнер, а не `clip` на всей плитке: плитка носит
 * ещё и пилюлю роли под долгим нажатием, и она вправе вылезать за край.
 *
 * Кому линейка достаётся, здесь не решается — это `SeatTileInk.ruler` и `actingRulerShown`.
 */
@Composable
private fun BoxScope.ActingRuler(color: Color, shape: RoundedCornerShape) {
    Box(modifier = Modifier.matchParentSize().clip(shape)) {
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(SeatGridMetrics.ACTING_RULER)
                .background(color),
        )
    }
}

/**
 * Ночь, раздача, доска: **имя по центру плитки**, счёта нет.
 *
 * Номер места здесь не рисуется вовсе — он стоит в углу, один на оба лица плитки
 * ([SeatNumberMark]), зеркально знаку фракции.
 */
@Composable
private fun NightFace(tile: SeatTile, ink: SeatTileInk, width: Dp, height: Dp, marks: SeatTileMarks) {
    Box(
        // Имя не встаёт под номер: на плитке, зажатой полом касания, оно центрируется
        // в том, что осталось под ним. На высокой плитке отступ равен нулю, и нарисованная
        // раскладка не двигается ни на dp ([[the-seat-tile#On a seat tile the name leads and the number is a mark]], `SeatNameRule.nameTop`).
        modifier = Modifier.fillMaxSize().padding(top = marks.nameTop(height)),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            SeatNameLine(name = tile.name, color = ink.name, tileWidth = width)
            SeatNoteLine(tile = tile, color = ink.name, tileWidth = width)
        }
    }
}

/**
 * Голосование — **та же геометрия**: счёт встаёт на место, освобождённое номером, имя под ним
 * во всю ширину плитки. Номер остаётся мелким в углу, как и ночью ([[the-seat-tile#The vote tile keeps the night tile's geometry]]).
 *
 * Прежнее лицо ставило номер 20 sp и счёт 22 sp одной строкой сверху, и на 320 dp эта строка
 * просила 50.4 dp при внутренних 50: плитка голосования не помещалась уже при масштабе 1.0,
 * а обрезка была молчаливой. Счёт, стоящий один, шире 33 dp не бывает и на самом узком
 * телефоне.
 */
@Composable
private fun VotingFace(
    tile: SeatTile,
    ink: SeatTileInk,
    width: Dp,
    height: Dp,
    marks: SeatTileMarks,
    colors: MafiaColors,
) {
    val count = tile.count ?: 0
    Box(
        modifier = Modifier.fillMaxSize().padding(top = marks.nameTop(height)),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                // Прочерк, а не «0»: ноль голосов — это отсутствие, и оно не должно
                // выглядеть как число, которое можно спутать с восьмёркой в темноте.
                text = if (count > 0) count.toString() else "—",
                style = SeatTileType.count,
                color = when {
                    ink.fill == colors.text -> colors.ground
                    count > 0 -> ink.name
                    // Прочерк сообщает — значит не ниже `textDim` ([[light-colour-and-type#Inert is only for what cannot be touched]]).
                    else -> colors.textDim
                },
            )
            SeatNameLine(name = tile.name, color = ink.name, tileWidth = width)
            SeatNoteLine(tile = tile, color = ink.name, tileWidth = width)
        }
    }
}

/**
 * Третья строка плитки — **и она не врёт про состав**.
 *
 * Полная строка рисуется, пока помещается; не поместилась — на её место встаёт короткая
 * форма ([SeatTile.noteShort]), а не обрезок. Разница не косметическая: имя, обрезанное
 * посередине, врёт про длину, а список голосовавших, обрезанный посередине, **врёт про то,
 * кто голосовал**, и молчит об этом. [[the-game-screens-on-any-phone#Nothing is clipped in silence]]: молчаливой обрезки нет ни при каком масштабе.
 *
 * Растушёванный обрез сюда не годится, хотя рядом и стоит: имя за столом одно и его ждут
 * целиком, а список рук, оборванный на середине, врёт про состав. Число вместо перечисления
 * отвечает на тот же вопрос и не растёт.
 *
 * Если короткой формы нет, а полная не влезла, строки не будет вовсе: соврать хуже,
 * чем промолчать, — но такого случая в приложении нет, и он проверяется
 * (`SeatGridTest`).
 */
@Composable
private fun SeatNoteLine(tile: SeatTile, color: Color, tileWidth: Dp) {
    val note = tile.note ?: return
    val style = MafiaType.micro
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val window = SeatNameRule.room(tileWidth)

    val shown = remember(note, tile.noteShort, style, density, window) {
        with(density) {
            fun fits(text: String) = measurer.measure(text, style, maxLines = 1).size.width.toDp() <= window
            when {
                fits(note) -> note
                tile.noteShort?.let(::fits) == true -> tile.noteShort
                else -> null
            }
        }
    }

    if (shown != null) {
        Text(text = shown, style = style, color = color, maxLines = 1)
    }
}

/**
 * Что плитка знает о своих метках: сколько сверху занимает номер и во сколько встаёт имя.
 *
 * Оба числа — **замер, а не кегль, умноженный на масштаб**: кривая системного масштаба
 * нелинейна и принадлежит Compose, а не платформе, — крупные кегли на ней почти не растут,
 * мелкие растут в полтора раза. Номер и имя стоят на мелких ступенях, то есть растут
 * сильно, а плитка при этом стоит на полу касания и не растёт вовсе. Отсюда и наезд.
 */
data class SeatTileMarks(val numberBand: Dp, val nameHeight: Dp) {
    fun nameTop(tileHeight: Dp): Dp = SeatNameRule.nameTop(tileHeight, numberBand, nameHeight)
}

/**
 * Метки плитки при текущей шкале и системном масштабе. Меряются один раз на всю сетку:
 * цифры Plex Mono табличные, а имя набрано одной ступенью на всех плитках.
 */
@Composable
private fun rememberSeatTileMarks(): SeatTileMarks {
    val scale = LocalGameTypeScale.current
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(measurer, density, scale) {
        with(density) {
            SeatTileMarks(
                numberBand = SeatNameRule.NUMBER_TOP +
                    measurer.measure("8", SeatTileType.number(scale), density = this)
                        .size.height.toDp(),
                nameHeight = measurer.measure("Ару", SeatTileType.name(scale), density = this)
                    .size.height.toDp(),
            )
        }
    }
}

/**
 * Номер места — **мелкая служебная метка в верхнем правом углу, зеркально знаку фракции**
 * ([[the-seat-tile#On a seat tile the name leads and the number is a mark]]). Два маркера по краям, содержание посередине.
 *
 * Из речи номер не уходит — разбор ночи и лента фаз называют места, — но перестаёт быть
 * первым, что видит глаз: сетка сообщает его позицией, потому что порядок построчный
 * и он же порядок рассадки.
 */
@Composable
private fun SeatNumberMark(tile: SeatTile, ink: SeatTileInk, modifier: Modifier = Modifier) {
    Text(
        text = tile.seatNo.value.toString(),
        style = SeatTileType.number(LocalGameTypeScale.current),
        color = ink.number,
        modifier = modifier,
    )
}

/**
 * Три кегля плитки ([[the-seat-tile#On a seat tile the name leads and the number is a mark]]). Стоят здесь, а не в шкале ([[light-colour-and-type#The type scale]]): шкала описывает ступени языка
 * и цифр, а это **роли внутри одного компонента**, и берутся они от ступеней шкалы,
 * а не рядом с ними.
 */
object SeatTileType {

    /**
     * Имя: 15 sp / 600. Ступень `note` в emphasized-начертании — тот же способ, каким M3E
     * получает вторую половину своей шкалы, а не ещё одна ступень шкалы ([[light-colour-and-type#The type scale]]).
     *
     * Было 13 sp / 500 подписью под цифрой. Иерархия стояла наизнанку: цифра дублировала
     * позицию в сетке, имя не дублировало ничего.
     */
    val name: TextStyle = MafiaType.note.copy(fontWeight = FontWeight.SemiBold, lineHeight = 19.sp)

    /** То же имя на компактной шкале: 15 → 13 ([[the-game-screens-on-any-phone#Type and slots shrink together below one measured height]]). */
    val nameCompact: TextStyle = name.copy(fontSize = 13.sp, lineHeight = 17.sp)

    /** Номер места в углу: 13 sp моноширинного — кегль `label`, гарнитура `count`. */
    val number: TextStyle = MafiaType.count.copy(fontSize = 13.sp, lineHeight = 14.sp)

    /** Он же на компактной шкале: 13 → 11. */
    val numberCompact: TextStyle = number.copy(fontSize = 11.sp, lineHeight = 12.sp)

    fun name(scale: GameTypeScale): TextStyle =
        if (scale == GameTypeScale.COMPACT) nameCompact else name

    fun number(scale: GameTypeScale): TextStyle =
        if (scale == GameTypeScale.COMPACT) numberCompact else number

    /**
     * Счёт голосов: 26 sp вместо 22. Счёт встаёт на место номера **по значимости**,
     * а не только по координате, — иначе перестановка была бы перестановкой,
     * а не сменой иерархии.
     */
    val count: TextStyle = MafiaType.count.copy(fontSize = 26.sp, lineHeight = 26.sp)
}

/**
 * Из чего складывается плитка режима и сколько высоты она поэтому просит.
 *
 * **Пол плитки считается по содержимому, а 48 dp — нижняя граница этого счёта, а не ответ**
 * ([[the-game-screens-on-any-phone#A touch target keeps its floor where the drawing is smaller]]). Сорок восемь верны для ночного лица, которое держит одно имя в 18 dp, и неверны
 * для лица голосования, где под номером стоят счёт 26 sp и имя: прижатая к 48, эта плитка
 * режет имя собственным нижним краем — молча, ровно так, как не разрешает [[the-game-screens-on-any-phone#Nothing is clipped in silence]].
 *
 * Считается **то, что стоит одно под другим**. Номер в общий столбик не входит: он стоит
 * в углу рядом со счётом, а не над ним ([SeatNumberMark]), и высоты требует только своей
 * полосы сверху. Поэтому [numberBand] сравнивается со столбиком, а не прибавляется к нему.
 *
 * Подпись резервируется **всегда, когда режим её показывает**, а не когда она есть сейчас:
 * номера голосующих появляются под именем с первой поднятой рукой, и пол, посчитанный
 * без них, отдал бы сетку в тот момент, когда ведущий на неё смотрит.
 */
data class SeatTileContent(
    /** Полоса номера сверху: его собственный отступ плюс строка. */
    val numberBand: Dp,
    /** Счёт голосов — только на лице голосования; на ночном его нет вовсе. */
    val count: Dp,
    val name: Dp,
    /** Третья строка под именем: номера голосующих, «→ 5», «×2». */
    val note: Dp,
) {

    /** Столбик по центру плитки: счёт, имя и подпись — они и стоят друг под другом. */
    val stack: Dp get() = count + name + note

    /** Сколько высоты плитка просит, чтобы ничего не срезать. */
    val height: Dp get() = maxOf(numberBand, stack)

    /** Он же полом сетки: не ниже цели касания. */
    val floor: Dp get() = SeatGridMetrics.tileFloor(height)
}

/**
 * Замер содержимого плитки при текущей плотности, системном масштабе и шкале ([[the-game-screens-on-any-phone#Type and slots shrink together below one measured height]]).
 *
 * Меряется **настоящим `TextMeasurer`** — тем же движком, которым плитка потом и рисуется,
 * и теми же стилями. Пересчёт «кегль × масштаб» повторил бы кривую, которая приложению
 * не принадлежит: на Android 14 крупные кегли растут заметно медленнее мелких, и счёт
 * 26 sp при масштабе 1.5 занимает 37.3 dp, а не 50.5.
 *
 * @param voting лицо голосования: под номером стоит счёт.
 * @param note режим показывает третью строку под именем.
 * @param density плотность, при которой мерить. Умолчание — текущая; экран, которому нужно
 *   знать, виноват ли системный масштаб, прогоняет тот же замер с `fontScale = 1`.
 */
@Composable
fun rememberSeatTileContent(
    voting: Boolean,
    note: Boolean,
    density: Density = LocalDensity.current,
): SeatTileContent {
    val scale = LocalGameTypeScale.current
    val measurer = rememberTextMeasurer()
    return remember(voting, note, scale, density, measurer) {
        fun row(style: TextStyle, sample: String): Dp = with(density) {
            measurer.measure(sample, style, maxLines = 1, density = this).size.height.toDp()
        }
        SeatTileContent(
            numberBand = SeatNameRule.NUMBER_TOP + row(SeatTileType.number(scale), DIGIT_SAMPLE),
            count = if (voting) row(SeatTileType.count, DIGIT_SAMPLE) else 0.dp,
            name = row(SeatTileType.name(scale), TEXT_SAMPLE),
            note = if (note) row(MafiaType.micro, TEXT_SAMPLE) else 0.dp,
        )
    }
}

private val SEAT_NUMBER_END = 7.dp

/** Образец строки текста: буква с выносным элементом вверх и вниз — строка полной высоты. */
private const val TEXT_SAMPLE = "Ару"

/** Образец моноширинной строки. Кириллицы в ней нет: у Plex Mono она пришла бы подменой. */
private const val DIGIT_SAMPLE = "8"

/**
 * Имя целиком или началом наружу ([SeatNameRule]) — и пустым место остаётся только там, где имени
 * и правда нет. Ширина имени меряется, а не угадывается по числу букв: «Шшш» и «Ilil» — три
 * и четыре знака, и разница между ними больше, чем между «Ира» и «Кирилл».
 *
 * Раннего выхода по пустому имени тут нет намеренно: пустота — исход правила
 * ([SeatNameFit.HIDDEN]), а не отсечка перед ним. Пока она была отсечкой, `when` покрывал
 * не все случаи плитки, а тот единственный случай, который он не покрывал, и был случаем
 * исчезнувшего имени.
 */
@Composable
private fun SeatNameLine(name: String, color: Color, tileWidth: Dp) {
    ScrollingName(
        name = name,
        style = SeatTileType.name(LocalGameTypeScale.current),
        color = color,
        // Окно плитки — `плитка − 12`. То же число решает «влезло» и задаёт ширину окна:
        // пока их было два, имя длиной ровно между ними считалось влезшим и рисовалось
        // шире плитки.
        window = SeatNameRule.room(tileWidth),
    )
}

/**
 * Круг / ромб / треугольник — красные / чёрные / нейтралы, различимы на малом размере даже
 * без цвета ([[signs-and-glyphs#Faction by silhouette and role by one mark]]). Тот же силуэт, что у знака роли, и рисуется он тем же кодом: две почти
 * одинаковые фигуры хуже одной, потому что расходятся они молча и по одной правке за раз.
 *
 * [glyphSize] — **рамка, а не мера** ([[signs-and-glyphs#Primitives are equalised by emitted light]]). Прежний код рисовал фигуру в габарит рамки,
 * и это ровно та ошибка, из-за которой ромб был вдвое тусклее круга: одинаковый габарит
 * даёт разную площадь. Внутри рамки каждый примитив стоит своей долей, и все трое излучают
 * поровну. Красная точка от этого теряет 5 % диаметра — незаметно глазу; синий ромб
 * прибавляет половину площади.
 */
@Composable
fun FactionGlyph(
    faction: Faction,
    modifier: Modifier = Modifier,
    color: Color = factionColor(faction),
    glyphSize: Dp = FACTION_GLYPH_FRAME,
) {
    Canvas(modifier = modifier.size(glyphSize)) {
        drawPrimitive(
            primitive = primitiveOf(faction),
            center = Offset(size.width / 2f, size.height / 2f),
            frame = size.minDimension,
            style = null,
            color = color,
        )
    }
}

/** Рамка значка фракции: 10 dp по §07 макетов, круг внутри неё — 7.56. */
val FACTION_GLYPH_FRAME = 10.dp

fun factionColor(faction: Faction, colors: MafiaColors): Color = when (faction) {
    Faction.RED -> colors.factionRed
    Faction.BLACK -> colors.factionBlack
    Faction.NEUTRAL -> colors.factionNeutral
}

/**
 * Та же таблица для вызова из композиции. Перегрузка, а не единственная `@Composable`-версия:
 * цвет фракции считают и вне композиции — там, где из состояния партии собирается список
 * плиток, — и `@Composable` заставила бы пометить этой аннотацией чистое преобразование данных.
 */
@Composable
@ReadOnlyComposable
fun factionColor(faction: Faction): Color = factionColor(faction, LocalMafiaColors.current)

/**
 * Радиус 16 из shape scale. **Пара «покой → нажато» плитке не положена** ([[motion-spec#What is refused, and why]]):
 * выбор плитки идёт без отклика формы — см. довод в `SeatTileView`.
 */
private val TILE_SHAPE = RoundedCornerShape(16.dp)

/**
 * Череп у выбывшего места.
 *
 * **Раньше здесь была диагональ через всю плитку**, и читалась она не тем: перечёркнутая
 * ячейка говорит «поле выключено», а выключить надо не ячейку, а человека. Череп говорит
 * про состояние игрока и стоит там же, где стоят остальные пометки места, — в углу,
 * не споря с номером и именем за середину.
 *
 * Рисуется вектором, как знаки ролей и рисунки навигации: набора значков в приложении нет.
 * Размер мал намеренно — 12 dp: пометка, а не картинка. Цвет инертный, тот же, каким
 * набрано имя выбывшего.
 */
@Composable
private fun DeadSkull(color: Color) {
    Canvas(modifier = Modifier.size(SeatGridMetrics.SKULL).offset(x = 6.dp, y = 5.dp)) {
        val u = size.minDimension / 14f
        val line = Stroke(width = 1.1f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)

        // Купол и челюсть одной ломаной: на двенадцати dp отдельная челюсть слипается
        // с куполом в пятно, а вместе они остаются черепом.
        drawPath(
            Path().apply {
                moveTo(7f * u, 1.3f * u)
                cubicTo(4.3f * u, 1.3f * u, 2.4f * u, 3.2f * u, 2.4f * u, 5.7f * u)
                cubicTo(2.4f * u, 7.2f * u, 3.1f * u, 8.1f * u, 3.8f * u, 8.7f * u)
                lineTo(3.8f * u, 10.3f * u)
                cubicTo(3.8f * u, 10.9f * u, 4.3f * u, 11.4f * u, 4.9f * u, 11.4f * u)
                lineTo(9.1f * u, 11.4f * u)
                cubicTo(9.7f * u, 11.4f * u, 10.2f * u, 10.9f * u, 10.2f * u, 10.3f * u)
                lineTo(10.2f * u, 8.7f * u)
                cubicTo(10.9f * u, 8.1f * u, 11.6f * u, 7.2f * u, 11.6f * u, 5.7f * u)
                cubicTo(11.6f * u, 3.2f * u, 9.7f * u, 1.3f * u, 7f * u, 1.3f * u)
                close()
            },
            color = color,
            style = line,
        )
        drawCircle(color, 1.15f * u, Offset(5.2f * u, 6.2f * u))
        drawCircle(color, 1.15f * u, Offset(8.8f * u, 6.2f * u))
    }
}
