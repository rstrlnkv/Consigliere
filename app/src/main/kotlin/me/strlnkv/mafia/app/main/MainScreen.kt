package me.strlnkv.mafia.app.main

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.ZoneId
import me.strlnkv.mafia.app.AppIdentity
import me.strlnkv.mafia.app.archive.timeText
import me.strlnkv.mafia.app.common.MafiaButton
import me.strlnkv.mafia.app.common.MafiaOutlinedButton
import me.strlnkv.mafia.app.common.MenuGlyph
import me.strlnkv.mafia.app.common.MenuMark
import me.strlnkv.mafia.app.common.measuredTextWidth
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaSpring
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.app.theme.motionSpec

/**
 * Главный экран — **воздух, два действия и мелкий ряд справочников**.
 *
 * Сетки два на три здесь больше нет, и разбор отклонил две редакции, прежде чем прийти
 * к этой. Сводка вечера с сеткой съедала половину высоты; живой журнал событий оказался
 * перегружен. Обе правки были про количество; принятая — про распределение.
 *
 * **К главному экрану у ведущего два вопроса, и оба про действие:** начать новую партию
 * или вернуться в начатую. Справочники он открывает в разы реже — им хватает мелкой
 * кнопки внизу, и четыре такие занимают 64 dp вместо прежних 308.
 *
 * **Название стоит на одном пикселе с карточкой продолжения и без неё.** Верхний воздух
 * капнут ([MainMenu.topAir]), нижний забирает остаток; действие и мелкий ряд прижаты
 * к низу, карточка растёт вверх. До разбора экран перестраивал под пальцем именно главную
 * кнопку: строка из одной клетки во всю ширину становилась двумя.
 *
 * **Подпись под названием отвечает на вопрос, которого экран себе не задавал.**
 * «Консильери» — имя программы, но не рассказ о ней: с тем же успехом это могла быть
 * онлайн-игра, свод правил или таймер.
 *
 * **Заливка по-прежнему ровно одна.** Есть незакрытая партия — она у карточки, и «Новая
 * партия» уходит в контур; нет — заливка достаётся «Новой партии». По этому пятну
 * состояние приложения читается не читая.
 *
 * Настройки уехали вниз по центру: круг в шапке был вторым входом в то же место,
 * а «приподнять всё» без снятия шапки дало бы всего 48 dp.
 *
 * Экран прокручивается, а не теряет содержимое: молчаливая обрезка стоила ему двух
 * разделов приложения целиком, и второй раз она не разрешается.
 */
@Composable
fun MainScreen(
    state: MainUiState,
    onContinue: () -> Unit,
    onNewGame: () -> Unit,
    onClub: () -> Unit,
    onArchive: () -> Unit,
    onStats: () -> Unit,
    onRoles: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        // Высота окна — то, ниже чего экран перестаёт помещаться. Спрашивается у раскладки,
        // а не считается по ритму: инсеты системных полос уже вычтены снаружи (§7б),
        // и вторая копия этого вычитания разошлась бы с первой на следующем телефоне.
        val viewport = maxHeight
        val standing = state.standing
        val resumable = state.resumable
        val hasCard = standing != null && resumable != null

        Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = viewport)
                    .padding(horizontal = MainMenu.SIDE_PAD),
            ) {
                Spacer(modifier = Modifier.height(MainMenu.TOP_PAD))
                Spacer(modifier = Modifier.height(MainMenu.topAir(viewport, hasCard)))

                MainTitle()

                Spacer(modifier = Modifier.height(MainMenu.bottomAir(viewport, hasCard)))

                if (state.error != null) {
                    Text(
                        text = state.error,
                        style = MafiaType.note,
                        color = LocalMafiaColors.current.warn,
                        modifier = Modifier.padding(bottom = MainMenu.CARD_GAP),
                    )
                }

                // **Карточка приезжает, а не оказывается.** Главный экран ведущий видит
                // между партиями по десятку раз за вечер, и карточка на нём — единственное,
                // что меняется: она то есть, то нет. Появляясь в тот же кадр, что и всё
                // вокруг, она читалась частью фона — а это самая важная кнопка экрана,
                // ради неё «Новая партия» и уступила заливку.
                //
                // Приезд снизу, потому что оттуда она и приходит: ниже неё нижний блок,
                // и своё место она занимает, раздвигая его.
                AnimatedVisibility(
                    visible = hasCard,
                    enter = fadeIn(motionSpec(MafiaSpring.DEFAULT_EFFECTS)) +
                        slideInVertically(motionSpec(MafiaSpring.DEFAULT_SPATIAL)) { it / CARD_RISE },
                ) {
                    if (standing != null && resumable != null) {
                        Column {
                            ResumeCard(
                                standing = standing,
                                startedAt = resumable.startedAt,
                                onClick = onContinue,
                            )
                            Spacer(modifier = Modifier.height(MainMenu.CARD_GAP))
                        }
                    }
                }

                if (hasCard) {
                    MafiaOutlinedButton(
                        text = MainMenu.NEW_GAME,
                        onClick = onNewGame,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    MafiaButton(
                        text = MainMenu.NEW_GAME,
                        onClick = onNewGame,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Spacer(modifier = Modifier.height(MainMenu.ROW_GAP))

                SmallRow(onClub = onClub, onRoles = onRoles, onArchive = onArchive, onStats = onStats)

                Spacer(modifier = Modifier.height(MainMenu.ROW_GAP))

                SettingsRow(onClick = onSettings)

                Spacer(modifier = Modifier.height(MainMenu.BOTTOM_PAD))
            }
        }
    }
}

/**
 * Имя приложения и подпись под ним.
 *
 * Имя ступенью `result` (44 sp), а не `cue`: шапки над ним больше нет, и спорить за строку
 * ему не с кем. Подпись — `note`, тускло: она отвечает на вопрос один раз и потом не мешает.
 */
@Composable
private fun MainTitle() {
    val colors = LocalMafiaColors.current
    // **Имя и подпись — по центру экрана, а не по левому полю.**
    //
    // Решение владельца. Слева они стояли началом ленты, которой на этом экране нет:
    // ниже идут карточка, кнопка во всю ширину и ряд из четырёх — всё симметричное,
    // и левый край держал только заголовок. По центру он перестаёт спорить с блоком
    // под собой и читается тем, чем является, — именем приложения, а не первой строкой.
    //
    // Высота блока не меняется ([MainMenu.TITLE_BLOCK]): по вертикали заголовок стоит
    // там же, где стоял, и ритм экрана от выравнивания не двигается.
    Column(
        modifier = Modifier.fillMaxWidth().heightIn(min = MainMenu.TITLE_BLOCK),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = AppIdentity.NAME,
            style = MafiaType.result,
            color = colors.text,
            textAlign = TextAlign.Center,
        )
        Text(
            text = AppIdentity.TAGLINE,
            style = MafiaType.note,
            color = colors.textDim,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

/**
 * Карточка продолжения.
 *
 * Клетка из двух слов не говорила ничего: ведущий, открывший приложение посреди партии,
 * видел «Продолжить партию» и не знал, где остановился. Здесь названы фаза, цена ошибки
 * и время начала — всё, что он спросил бы вслух.
 *
 * Заливка достаётся ей, а не «Новой партии»: незакрытая партия — единственное на экране,
 * что требует решения прямо сейчас.
 */
@Composable
private fun ResumeCard(standing: Standing, startedAt: Long, onClick: () -> Unit) {
    val colors = LocalMafiaColors.current
    // Часовой пояс берётся у системы: экран не тестируется отрисовкой, и протаскивать
    // его через состояние ради одной строки значило бы завести шов там, где его нет.
    val zone = remember { ZoneId.systemDefault() }
    val label = "${MainMenu.RESUME}: ${standingPhase(standing.phase)}"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = MainMenu.CARD)
            .clickable(onClick = onClick, role = Role.Button, onClickLabel = MainMenu.RESUME)
            .semantics { contentDescription = label }
            .background(colors.text, RoundedCornerShape(MainMenu.CELL_RADIUS))
            .clip(RoundedCornerShape(MainMenu.CELL_RADIUS))
            .padding(horizontal = MainMenu.CELL_PAD_H, vertical = MainMenu.CELL_PAD_V),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(text = "Партия идёт", style = MafiaType.micro, color = colors.ground.copy(alpha = CARD_LABEL))
        Text(
            text = "${standingPhase(standing.phase)} · ${standingAlive(standing.alive, standing.total)}",
            style = MafiaType.question,
            color = colors.ground,
            modifier = Modifier.padding(top = 2.dp),
        )
        Text(
            text = "начата в ${timeText(startedAt, zone)}",
            style = MafiaType.label,
            color = colors.ground.copy(alpha = CARD_SUB),
        )
    }
}

/**
 * Четыре справочника мелкими кнопками.
 *
 * Слово под рисунком остаётся: рисунок навигации называет клетку быстрее подписи, но
 * заучивать его не приходится ровно потому, что подпись под ним есть (§5).
 */
@Composable
private fun SmallRow(onClub: () -> Unit, onRoles: () -> Unit, onArchive: () -> Unit, onStats: () -> Unit) {
    val entries = listOf(
        Triple(MainMenu.CLUB_SHORT, MenuMark.CLUB, onClub),
        Triple(MainMenu.ROLES, MenuMark.ROLES, onRoles),
        Triple(MainMenu.ARCHIVE_SHORT, MenuMark.ARCHIVE, onArchive),
        Triple(MainMenu.STATS, MenuMark.STATS, onStats),
    )

    // Подписи меряются **тем же стилем, которым рисуются**, и при текущем системном
    // масштабе: число из макета верно ровно на одном кегле и одной ширине экрана, а ряд
    // этот стоит на всех.
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val labels = entries.map { measuredTextWidth(measurer, density, MainMenu.SMALL_LABEL, it.first) }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth().height(MainMenu.SMALL_ROW)) {
        val cell = (maxWidth - MainMenu.SMALL_GAP * 3) / 4
        val even = smallRowEven(cell, labels.max())

        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(MainMenu.SMALL_GAP),
        ) {
            entries.forEachIndexed { index, (title, mark, onClick) ->
                SmallButton(
                    title = title,
                    mark = mark,
                    onClick = onClick,
                    // Ровный ряд — доля поровну; ряд по нужде — доля по тому, сколько
                    // подпись просит. Вес считается от нужды, а не от длины слова:
                    // поле кнопки — часть того, чего ей не хватает.
                    //
                    // **`fillMaxHeight` обязателен, и без него рост ряда не значил ничего.**
                    // `weight` в `Row` задаёт ширину; по высоте `Row` детей не растягивает,
                    // и кнопка брала рост по содержимому — рисунок, зазор, подпись, всего
                    // около пятидесяти dp. Ряд при этом честно стоял в свои 96, просто
                    // пустой снизу. Владелец трижды сказал «кнопки всё ещё маленькие»,
                    // и трижды был прав: 64, 76 и 96 давали на экране одно и то же число.
                    //
                    // Замер на телефоне владельца (476 dpi): контур кнопки 149 px = 50.1 dp
                    // при заявленных 96, тогда как «Новая партия» рядом — 167 px = 56.1 dp,
                    // ровно своя ступень. Одна из двух кнопок слушалась числа, другая нет.
                    modifier = Modifier
                        .weight(if (even) 1f else smallCellNeed(labels[index]).value)
                        .fillMaxHeight(),
                )
            }
        }
    }
}

/**
 * Одна мелкая кнопка справочника: рисунок и слово под ним.
 *
 * **Внутри есть поля, и это не отступ ради отступа.** Замечание владельца: «текст с глифом
 * касается контура». Так и было: рисунок и подпись стояли в `Center` без единого поля,
 * и на 360 dp до контура оставалось 4.5 dp по бокам и десять сверху — вдвое меньше
 * содержимого. Теперь поле объявлено числом (`SMALL_PAD`), и по нему же считается,
 * ровный ряд или по нужде.
 */
@Composable
private fun SmallButton(title: String, mark: MenuMark, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalMafiaColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val radius by animateDpAsState(
        targetValue = if (pressed) MainMenu.CELL_PRESSED_RADIUS else MainMenu.SMALL_RADIUS,
        // `fastEffects` (§9): форма приходит к цели и встаёт, ничего не обещая переехать.
        animationSpec = motionSpec(MafiaSpring.FAST_EFFECTS),
        label = "small-morph",
    )
    val shape = RoundedCornerShape(radius)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
                role = Role.Button,
            )
            .border(MainMenu.HAIRLINE, colors.hairline, shape)
            .clip(shape),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        MenuGlyph(mark = mark, color = colors.textDim, size = MainMenu.SMALL_GLYPH)
        Text(
            text = title,
            style = MainMenu.SMALL_LABEL,
            color = colors.textDim,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier
                .padding(top = MainMenu.SMALL_INNER_GAP)
                .padding(horizontal = MainMenu.SMALL_PAD),
        )
    }
}

/**
 * Настройки внизу по центру.
 *
 * Круг в шапке был вторым входом в то же место. Здесь рисунок стоит рядом со словом,
 * а не вместо него: строка одна на экран, и место под слово есть.
 */
@Composable
private fun SettingsRow(onClick: () -> Unit) {
    val colors = LocalMafiaColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(MainMenu.SETTINGS_ROW)
            .clickable(onClick = onClick, role = Role.Button, onClickLabel = MainMenu.SETTINGS)
            .semantics { contentDescription = MainMenu.SETTINGS },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            MenuGlyph(mark = MenuMark.SETTINGS, color = colors.textDim, size = MainMenu.GLYPH)
            Text(text = MainMenu.SETTINGS, style = MafiaType.note, color = colors.textDim)
        }
    }
}

/** Насколько приглушена метка «Партия идёт» на залитой карточке. */
private const val CARD_LABEL = 0.55f

/** Насколько приглушена строка времени под фразой. */
private const val CARD_SUB = 0.62f

/**
 * Доля высоты карточки, с которой она приезжает. Четверть: карточка высока (104 dp),
 * и полный ход читался бы переездом, а она не переезжает — она появляется.
 */
private const val CARD_RISE = 4
