package me.strlnkv.mafia.app.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.AppIdentity
import me.strlnkv.mafia.app.BuildConfig
import me.strlnkv.mafia.app.R
import me.strlnkv.mafia.app.common.BackArrow
import me.strlnkv.mafia.app.common.bottomInsets
import me.strlnkv.mafia.app.common.MafiaButtonSize
import me.strlnkv.mafia.app.common.MafiaOutlinedButton
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaType

/**
 * Every word `AboutScreen.kt` needs, resolved once — Task 19, Stage 3: the tagline, the two
 * buttons, the font licence and the author plate. [AboutFigureWords] stays separate
 * (`AboutFacts.kt`): it feeds a plain function with no `Context`, while everything here is
 * read directly by a composable.
 */
private data class AboutWords(
    val tagline: String,
    val rules: String,
    val feedback: String,
    val fontLicense: String,
    val authorLabel: String,
    val authorName: String,
    val buildMark: String,
)

@Composable
private fun aboutWords(): AboutWords = AboutWords(
    tagline = stringResource(R.string.settings_about_tagline),
    rules = stringResource(R.string.settings_rules_title),
    feedback = stringResource(R.string.settings_about_feedback_action),
    fontLicense = stringResource(R.string.settings_about_font_license),
    authorLabel = stringResource(R.string.settings_about_author_label),
    authorName = stringResource(R.string.settings_about_author_name),
    buildMark = stringResource(R.string.settings_about_build_mark),
)

/**
 * «О приложении»: значок, имя, три числа, автор и мелкий шрифт внизу.
 *
 * Экран заводится вместо строки «Версия» в настройках, и стрелка в него больше не обещает
 * пустоты: до сих пор её не было ровно потому, что вести её было некуда.
 *
 * **Устройство образца перенесено, рисунок — нет.** Из макета владельца (экран «О Helm»
 * его же macOS-приложения) взяты порядок и роли блоков: значок, имя с меткой сборки, строка
 * о том, что это, плита чисел, автор, мелкий шрифт. Не взято три вещи, и каждая по своей
 * причине:
 *
 * - **проверка обновлений и канал** — этого у Android-сборки нет вовсе; переключатель, за
 *   которым ничего не стоит, того же рода обещание, что стрелка в никуда;
 * - **кнопки «Что нового» и «GitHub»** — обе вели бы наружу, а наружу приложение пока
 *   не ходит ни разу; кнопка, которая ничего не делает, хуже отсутствующей;
 * - **декоративное кольцо вокруг значка** — наш значок сам сделан из кольца, и второе
 *   вокруг него читалось бы частью знака. Вместо него у значка волосяная рамка: подложка
 *   значка это тот же `ground`, что и фон экрана, и без рамки квадрат не виден вовсе.
 *
 * **Значок — тот самый, из лаунчера, а не его копия.** Оба слоя adaptive-значка векторные,
 * и рисуются они здесь теми же файлами ресурсов, с тем же отношением 108 к 72, по которому
 * система накладывает маску. Перерисовать кольцо и ромб числами из макета было бы дешевле
 * на строку и дороже потом: копия расходится с оригиналом молча и по одной правке за раз —
 * ровно то, что `IconTest` держит между передним планом и монохромом.
 */
@Composable
fun AboutScreen(
    roles: Int?,
    onBack: () -> Unit,
    onRules: () -> Unit,
    onFeedback: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalMafiaColors.current
    val words = aboutWords()

    val bottom = bottomInsets()

    Column(
        modifier = modifier
            .fillMaxSize()
            // Снаружи прокрутки: полоса кнопок. Внутри — поле экрана и жестовый индикатор,
            // под который содержимому ходить можно ([[the-system-bars#A list runs under the gesture indicator and stops above three buttons]], `bottomInsets`).
            .padding(bottom = bottom.outer)
            .verticalScroll(rememberScrollState())
            .padding(start = 24.dp, end = 24.dp, top = 24.dp)
            .padding(bottom = 24.dp + bottom.underBar),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Возврат — стрелка слева, как на всех справочных экранах ([BackArrow]). Прежде
        // здесь стояло слово «Назад» контурной кнопкой в правом верхнем углу — самом дальнем
        // от большого пальца месте экрана, у которого нижняя треть пуста. Экранов с возвратом
        // было четыре из десяти и в трёх разных видах; теперь вид один.
        Row(modifier = Modifier.fillMaxWidth()) {
            BackArrow(onClick = onBack, modifier = Modifier.padding(end = 8.dp))
        }

        AppIcon(modifier = Modifier.padding(top = 16.dp))

        NameRow(buildMark = words.buildMark, modifier = Modifier.padding(top = 20.dp))

        Text(
            text = words.tagline,
            style = MafiaType.note,
            color = colors.textDim,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp),
        )

        FiguresPlate(
            figures = aboutFigures(BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE, roles, aboutFigureWords()),
            modifier = Modifier.padding(top = 24.dp),
        )

        AuthorPlate(
            authorLabel = words.authorLabel,
            authorName = words.authorName,
            modifier = Modifier.padding(top = 12.dp),
        )

        // **Две двери наружу.** Обе — контурные и в столбец: заливка принадлежит
        // одному главному действию экрана
        // ([[buttons-and-shapes#At most one filled button on a screen]]), а главного действия у справки нет.
        //
        // Правила внутри приложения и без сети: играют там, где интернета может не быть,
        // а вопрос «сколько минут на речь» возникает за столом.
        MafiaOutlinedButton(
            text = words.rules,
            onClick = onRules,
            modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
        )
        MafiaOutlinedButton(
            text = words.feedback,
            onClick = onFeedback,
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        )

        // Мелкий шрифт. Строки копирайта здесь нет: без года она повторила бы плиту автора
        // слово в слово, а год приложению взять неоткуда — только с часов телефона, то есть
        // сочинить. Лицензия шрифтов — другое дело: их текст уезжает в APK вместе с файлами
        // (`assets/licenses`).
        Text(
            text = words.fontLicense,
            style = MafiaType.micro,
            // `textDim`, а не `textInert`: inert — только мёртвому, выключенному
            // и отсутствующему ([[light-colour-and-type#Inert is only for what cannot be touched]]). Лицензия шрифтов — живой читаемый текст, и на 2.77:1
            // она была единственной строкой приложения ниже 4.5:1.
            color = colors.textDim,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 24.dp, bottom = 24.dp),
        )
    }
}

/**
 * Значок приложения: оба слоя adaptive-значка в маске.
 *
 * Холст adaptive-значка — 108, гарантированно видна из него середина 72 (`IconTest` считает
 * по тем же числам). Поэтому слои рисуются в полтора раза крупнее рамки и обрезаются ею:
 * это ровно то, что делает лаунчер, только маска здесь наша, скруглённый квадрат.
 */
@Composable
private fun AppIcon(modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(AboutIcon.RADIUS)
    Box(
        modifier = modifier
            .size(AboutIcon.SIDE)
            .clip(shape)
            .border(1.dp, LocalMafiaColors.current.border, shape),
        contentAlignment = Alignment.Center,
    ) {
        // Подпись не нужна: имя приложения стоит следующей строкой, и рисунок его повторяет.
        for (layer in listOf(R.drawable.ic_launcher_background, R.drawable.ic_launcher_foreground)) {
            Image(
                painter = painterResource(layer),
                contentDescription = null,
                modifier = Modifier.size(AboutIcon.SIDE * AboutIcon.CANVAS),
            )
        }
    }
}

/**
 * Имя и метка сборки.
 *
 * Метка говорит ровно то, что приложение про себя знает: отладочная это сборка или нет.
 * Каналов обновления у него нет, и выдумывать «DEV» на их месте нечего. В выпущенной сборке
 * метки нет вовсе — не пустая, а отсутствует.
 *
 * Ряд меряется: имя набрано самой крупной ступенью шкалы, и на двойном системном шрифте
 * оно занимает 306 dp — метке рядом места уже не остаётся. Тогда она встаёт под именем.
 */
@Composable
private fun NameRow(buildMark: String, modifier: Modifier = Modifier) {
    val name = stringResource(AppIdentity.nameRes)
    val nameStyle = MafiaType.result

    if (!BuildConfig.DEBUG) {
        Text(text = name, style = nameStyle, color = LocalMafiaColors.current.text, modifier = modifier)
        return
    }

    BoxWithConstraints(modifier = modifier) {
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val width = maxWidth
        val fits = remember(measurer, density, width) {
            rowFits(
                parts = listOf(
                    measured(measurer, density, name, nameStyle),
                    measured(measurer, density, buildMark, MafiaType.micro) + AboutPlate.PAD,
                ),
                gap = AboutPlate.GAP,
                padding = 0.dp,
                available = width,
            )
        }

        if (fits) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = name, style = nameStyle, color = LocalMafiaColors.current.text)
                BuildMark(text = buildMark, modifier = Modifier.padding(start = AboutPlate.GAP))
            }
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(text = name, style = nameStyle, color = LocalMafiaColors.current.text)
                BuildMark(text = buildMark, modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
}

/** Пилюля метки. Не кнопка и ничего не делает: это подпись в рамке. */
@Composable
private fun BuildMark(text: String, modifier: Modifier = Modifier) {
    val colors = LocalMafiaColors.current
    Text(
        text = text,
        style = MafiaType.micro,
        color = colors.textDim,
        modifier = modifier
            .border(1.dp, colors.hairline, RoundedCornerShape(AboutIcon.MARK_RADIUS))
            .padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

/**
 * Плита с тремя числами.
 *
 * Ряд рассыпается в столбец, когда не встаёт в ширину, — см. [rowFits]. Обрезать версию
 * нельзя: за ней сюда и приходят.
 */
@Composable
private fun FiguresPlate(figures: List<AboutFigure>, modifier: Modifier = Modifier) {
    val colors = LocalMafiaColors.current

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val width = maxWidth
        val cells = remember(measurer, density, figures) {
            figures.map { figure ->
                maxOf(
                    measured(measurer, density, figure.value, FIGURE),
                    measured(measurer, density, figure.caption, MafiaType.label),
                )
            }
        }
        val inARow = remember(cells, width) {
            rowFits(cells, gap = AboutPlate.GAP, padding = AboutPlate.PAD, available = width)
        }

        val frame = Modifier
            .fillMaxWidth()
            .border(1.dp, colors.hairline, RoundedCornerShape(AboutPlate.RADIUS))
            .padding(AboutPlate.PAD)

        if (inARow) {
            // Воздух делится поровну, а не собирается справа: три числа разной ширины,
            // поставленные вплотную, кучкуются у левого края плиты. Зазор при этом остаётся
            // не меньше `GAP` — ровно того, по которому считался замер.
            Row(
                modifier = frame,
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                figures.forEach { Figure(it) }
            }
        } else {
            Column(
                modifier = frame,
                verticalArrangement = Arrangement.spacedBy(AboutPlate.GAP),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                figures.forEach { Figure(it) }
            }
        }
    }
}

/**
 * Одно число с подписью.
 *
 * Значение может быть пустым — каталог ролей ещё читается. Слот при этом остаётся своей
 * высоты, и приехавшее число ничего не двигает.
 */
@Composable
private fun Figure(figure: AboutFigure) {
    val colors = LocalMafiaColors.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = figure.value, style = FIGURE, color = colors.text, maxLines = 1)
        Text(
            text = figure.caption,
            style = MafiaType.label,
            color = colors.textDim,
            maxLines = 1,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

/**
 * Автор.
 *
 * Ссылки нет: наружу приложение не ходит ни одним экраном, и первая такая кнопка —
 * решение владельца, а не деталь этого экрана.
 */
@Composable
private fun AuthorPlate(authorLabel: String, authorName: String, modifier: Modifier = Modifier) {
    val colors = LocalMafiaColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, colors.hairline, RoundedCornerShape(AboutPlate.RADIUS))
            .padding(AboutPlate.PAD),
    ) {
        Text(text = authorLabel, style = MafiaType.label, color = colors.textDim)
        Text(
            text = authorName,
            style = MafiaType.body,
            color = colors.text,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

/** Ширина строки в dp тем же движком, которым она потом и рисуется. */
private fun measured(measurer: TextMeasurer, density: Density, text: String, style: TextStyle): Dp =
    with(density) { measurer.measure(text, style).size.width.toDp() }

/** Числа плиты — моноширинные, как все числа приложения, которые стоят в колонках ([[light-colour-and-type#One typeface for language and one for figures]]). */
private val FIGURE = MafiaType.count

/** Размеры значка и метки. */
private object AboutIcon {
    /** Рост значка на экране. */
    val SIDE: Dp = 96.dp

    /** Скругление маски. Доля стороны та же, что у скруглённого квадрата лаунчера. */
    val RADIUS: Dp = 22.dp

    /** Скругление пилюли метки. */
    val MARK_RADIUS: Dp = 6.dp

    /** Холст adaptive-значка к его видимой середине: 108 к 72. */
    const val CANVAS = 1.5f
}
