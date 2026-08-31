package me.strlnkv.mafia.app.main

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.AppIdentity
import me.strlnkv.mafia.app.common.MenuGlyph
import me.strlnkv.mafia.app.common.MenuMark
import me.strlnkv.mafia.app.theme.motionSpec
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaSpring
import me.strlnkv.mafia.app.theme.MafiaType

/**
 * Главный экран — **сетка два на три**, а не столбец кнопок (§4, макет 01).
 *
 * Четыре справочника и два действия шестью клетками. Действия здесь не отдельный блок под
 * списком, а пятая и шестая клетки той же сетки: это и снимает вопрос, чем заполнить два
 * на три, если справочников всего четыре.
 *
 * **Белая заливка ровно одна — «Продолжить партию».** По ней состояние приложения читается
 * не читая: есть свет в правом нижнем углу — партия не закончена. Столбец из семи кнопок
 * отвечал на тот же вопрос словом в подписи, а сетка отвечает пятном, которое видно раньше,
 * чем экран прочитан.
 *
 * **Пустое состояние — макет 01b, и правило у него одно: пропадает то, что ведёт в объект,
 * которого нет.** Продолжать нечего — клетка не мертва, а отсутствует, и «Новая партия»
 * занимает всю нижнюю строку, оставаясь единственной залитой. Остальные четыре называют
 * возможность, а не объект, и живут всегда: мёртвая клетка «Архив партий» рассказала бы
 * новичку ровно столько же, сколько живая, но не дала бы заглянуть.
 *
 * **Настройки уехали из сетки в шапку.** Шестая клетка сетки нужна была действию, а не
 * настройкам; в шапке они стоят кругом справа от заголовка и не занимают строку.
 *
 * **Экран прокручивается, а не теряет клетки.** Сетка просит 308 dp на любой ширине при
 * системном масштабе 1.0, и с шапкой и полями это 440 — на 320 × 480 с тремя кнопками
 * навигации столько есть не всегда (`MainMenuFitTest` называет дефицит числом). `Column`,
 * которому не хватило высоты, просто рисует то, что влезло; молчаливая обрезка стоила
 * этому экрану двух разделов приложения целиком, и второй раз она не разрешается.
 *
 * Центрирование при этом остаётся: сетка стоит по центру остатка между шапкой и нижним
 * полем, пока помещается, — за это отвечает `heightIn(min = ...)` внутри прокрутки.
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
        val below = (viewport - MainMenu.TOP_PAD - MainMenu.HEADER - MainMenu.BOTTOM_PAD)
            .coerceAtLeast(0.dp)

        Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = viewport)
                    .padding(horizontal = MainMenu.SIDE_PAD),
            ) {
                Spacer(modifier = Modifier.height(MainMenu.TOP_PAD))

                MainHeader(onSettings = onSettings)

                Box(
                    modifier = Modifier.fillMaxWidth().heightIn(min = below),
                    contentAlignment = Alignment.Center,
                ) {
                    MainGrid(
                        state = state,
                        onContinue = onContinue,
                        onNewGame = onNewGame,
                        onClub = onClub,
                        onArchive = onArchive,
                        onStats = onStats,
                        onRoles = onRoles,
                    )
                }

                Spacer(modifier = Modifier.height(MainMenu.BOTTOM_PAD))
            }
        }
    }
}

/**
 * Шапка: заголовок по центру, настройки прижаты к правому краю той же строки.
 *
 * Подписи под названием нет намеренно. «Пульт ведущего» объясняло приложение самому себе,
 * а счётчик сыгранных партий повторял то, что и так написано в клетке архива.
 */
@Composable
private fun MainHeader(onSettings: () -> Unit) {
    Box(modifier = Modifier.fillMaxWidth().heightIn(min = MainMenu.HEADER)) {
        Text(
            text = AppIdentity.NAME,
            style = MainMenu.TITLE,
            color = LocalMafiaColors.current.text,
            modifier = Modifier.align(Alignment.Center),
        )

        SettingsSlot(
            onClick = onSettings,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                // Слот шире круга, и без сдвига круг встал бы на шесть dp левее правого
                // столбца сетки. Смещается зона касания, а не рисунок: она уходит в поле
                // экрана, где ей никто не мешает.
                .offset(x = (MainMenu.HEADER - MainMenu.SETTINGS_CIRCLE) / 2),
        )
    }
}

/**
 * Настройки в шапке. Круг рисуется [MainMenu.SETTINGS_CIRCLE], касание берётся со слота
 * [MainMenu.HEADER] — то же разведение рисунка и пальца, что у знака в строке списка.
 *
 * Подпись для TalkBack обязательна и называет раздел словом: рисунок экономит место
 * на экране, а не смысл.
 */
@Composable
private fun SettingsSlot(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalMafiaColors.current
    Box(
        modifier = modifier
            .size(MainMenu.HEADER)
            .clickable(onClick = onClick, role = Role.Button, onClickLabel = MainMenu.SETTINGS)
            // **Имя узла, а не только имя действия.** `onClickLabel` называет, что случится
            // по касанию, — но у слота нет ни одного текстового потомка, и без имени TalkBack
            // читает его как безымянную кнопку. Круг с шестерёнкой — единственная цель
            // на главном экране, у которой нет подписи рядом; остальные пять зовутся
            // своим же текстом. Тот же приём, что у `RowSignButton`.
            .semantics { contentDescription = MainMenu.SETTINGS },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(MainMenu.SETTINGS_CIRCLE)
                .clip(CircleShape)
                // Обводка `border`, а не `hairline`: шов между двумя почти чёрными и
                // контур единственной цели — разная работа. На волосяной линии (1.31:1)
                // круг выглядел недорисованным рядом с шестью клетками на 3.13:1.
                .border(MainMenu.HAIRLINE, colors.border, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            MenuGlyph(mark = MenuMark.SETTINGS, color = colors.textDim)
        }
    }
}

/**
 * Сетка. Порядок построчный: справочники в двух верхних строках, действия в нижней.
 *
 * Обе клетки строки одной высоты — `IntrinsicSize.Min` на строке и `fillMaxHeight` на
 * клетках. Без этого подпись, переехавшая в три строки на крупном системном шрифте,
 * растила бы одну клетку и оставляла соседку короче: сетка переставала быть сеткой ровно
 * там, где её труднее всего заметить, — на чужой настройке шрифта.
 */
@Composable
private fun MainGrid(
    state: MainUiState,
    onContinue: () -> Unit,
    onNewGame: () -> Unit,
    onClub: () -> Unit,
    onArchive: () -> Unit,
    onStats: () -> Unit,
    onRoles: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(MainMenu.GAP),
    ) {
        CellRow {
            MenuCell(MainMenu.CLUB, MenuMark.CLUB, onClub, Modifier.weight(1f).fillMaxHeight())
            MenuCell(MainMenu.ROLES, MenuMark.ROLES, onRoles, Modifier.weight(1f).fillMaxHeight())
        }

        CellRow {
            MenuCell(MainMenu.ARCHIVE, MenuMark.ARCHIVE, onArchive, Modifier.weight(1f).fillMaxHeight())
            MenuCell(MainMenu.STATS, MenuMark.STATS, onStats, Modifier.weight(1f).fillMaxHeight())
        }

        if (state.resumable == null) {
            // Продолжать нечего: клетка не мертва, а отсутствует, и её место забирает
            // «Новая партия» целой строкой. Залитая на экране по-прежнему одна.
            MenuCell(MainMenu.NEW_GAME, MenuMark.NEW_GAME, onNewGame, Modifier.fillMaxWidth(), filled = true)
        } else {
            CellRow {
                MenuCell(MainMenu.NEW_GAME, MenuMark.NEW_GAME, onNewGame, Modifier.weight(1f).fillMaxHeight())
                MenuCell(
                    title = MainMenu.RESUME,
                    mark = MenuMark.RESUME,
                    onClick = onContinue,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    filled = true,
                )
            }
        }

        state.error?.let { message ->
            Text(
                text = message,
                style = MafiaType.body,
                color = LocalMafiaColors.current.warn,
                modifier = Modifier.padding(top = 14.dp),
            )
        }
    }
}

@Composable
private fun CellRow(content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(MainMenu.GAP),
        content = content,
    )
}

/**
 * Клетка сетки: рисунок сверху, подпись снизу, между ними воздух.
 *
 * **Кнопкой лесенки она не стала, и это разбиралось.** Ступени §4 — это высота, паддинг
 * и кегль подписи, стоящей по центру; клетка ставит рисунок и слово по разным краям
 * и живёт на 96 dp, которых в лесенке нет ни у одной кнопки меню. Прецедент тот же, что
 * у [me.strlnkv.mafia.app.common.ChoicePill]: своя поверхность с морфом лесенки, а не
 * кнопка Material — чужих радиусов и чужой индикации на экране не остаётся.
 *
 * Скругление 16 → 12 — ступени карточки из §4, не кнопки: карточка здесь ближайшая родня.
 *
 * **Цель касания вопросов не вызывает и потому проверена отдельно.** Клетка вдвое выше
 * минимума M3, и `minimumInteractiveComponentSize`, из-за которого лесенка ниже 48 не
 * существовала на экране, сюда не достаёт: `Surface` в клетке нет вовсе.
 */
@Composable
private fun MenuCell(
    title: String,
    mark: MenuMark,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    filled: Boolean = false,
) {
    val colors = LocalMafiaColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val radius by animateDpAsState(
        targetValue = if (pressed) MainMenu.CELL_PRESSED_RADIUS else MainMenu.CELL_RADIUS,
        // `fastEffects` (§9): форма приходит к цели и встаёт, ничего не обещая переехать.
        animationSpec = motionSpec(MafiaSpring.FAST_EFFECTS),
        label = "cell-morph",
    )
    val shape = RoundedCornerShape(radius)

    Column(
        modifier = modifier
            .heightIn(min = MainMenu.CELL_MIN)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
                role = Role.Button,
            )
            .then(
                if (filled) {
                    Modifier.background(colors.text, shape)
                } else {
                    Modifier.border(MainMenu.HAIRLINE, colors.border, shape)
                },
            )
            .clip(shape)
            .padding(horizontal = MainMenu.CELL_PAD_H, vertical = MainMenu.CELL_PAD_V),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        MenuGlyph(
            mark = mark,
            // На залитой клетке рисунок — тот же фон, приглушённый: полный цвет фона спорил
            // бы с подписью за первенство, а подпись здесь главная.
            color = if (filled) colors.ground.copy(alpha = GLYPH_ON_FILL) else colors.textDim,
            size = MainMenu.GLYPH,
        )

        Text(
            text = title,
            style = MainMenu.LABEL,
            color = if (filled) colors.ground else colors.text,
            // Подпись не обрезается: «Продолжить партию» встаёт в две строки уже на
            // масштабе 1.0, а на крупном системном шрифте — в три. Сетка растёт, экран
            // прокручивается; молчаливая обрезка здесь стоила бы того же, что стоила
            // уехавшая за край кнопка.
            maxLines = Int.MAX_VALUE,
            modifier = Modifier.padding(top = MainMenu.GLYPH_GAP),
        )
    }
}

/** Насколько приглушён рисунок на залитой клетке. */
private const val GLYPH_ON_FILL = 0.72f
