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

    val bottom = bottomInsets()

    Column(
        modifier = modifier
            .fillMaxSize()
            // Снаружи прокрутки: полоса кнопок. Внутри — поле экрана и жестовый индикатор,
            // под который содержимому ходить можно (§7б, `bottomInsets`).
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

        NameRow(modifier = Modifier.padding(top = 20.dp))

        Text(
            text = "Пульт ведущего: роли, ночь и голосование.",
            style = MafiaType.note,
            color = colors.textDim,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp),
        )

        FiguresPlate(
            figures = aboutFigures(BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE, roles),
            modifier = Modifier.padding(top = 24.dp),
        )

        AuthorPlate(modifier = Modifier.padding(top = 12.dp))

        // **Две двери наружу.** До сих пор у экрана не было ни одной, кроме стрелки назад:
        // он рассказывал о себе и на этом кончался. Обе — контурные и в столбец: заливка
        // §4 отдаётся главному действию экрана, а главного действия у справки нет.
        //
        // Правила внутри приложения и без сети: играют там, где интернета может не быть,
        // а вопрос «сколько минут на речь» возникает за столом.
        MafiaOutlinedButton(
            text = "Правила игры",
            onClick = onRules,
            modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
        )
        MafiaOutlinedButton(
            text = "Написать автору",
            onClick = onFeedback,
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        )

        // Мелкий шрифт. Строки копирайта здесь нет: без года она повторила бы плиту автора
        // слово в слово, а год приложению взять неоткуда — только с часов телефона, то есть
        // сочинить. Лицензия шрифтов — другое дело: их текст уезжает в APK вместе с файлами
        // (`assets/licenses`), и до сих пор приложение об этом нигде не говорило.
        Text(
            text = "Golos Text и IBM Plex Mono под лицензией SIL Open Font License",
            style = MafiaType.micro,
            // `textDim`, а не `textInert`: §2 отдаёт inert мёртвому, выключенному
            // и отсутствующему. Лицензия шрифтов — живой читаемый текст, и на 2.77:1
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
private fun NameRow(modifier: Modifier = Modifier) {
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
                    measured(measurer, density, BUILD_MARK, MafiaType.micro) + AboutPlate.PAD,
                ),
                gap = AboutPlate.GAP,
                padding = 0.dp,
                available = width,
            )
        }

        if (fits) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = name, style = nameStyle, color = LocalMafiaColors.current.text)
                BuildMark(modifier = Modifier.padding(start = AboutPlate.GAP))
            }
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(text = name, style = nameStyle, color = LocalMafiaColors.current.text)
                BuildMark(modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
}

/** Пилюля метки. Не кнопка и ничего не делает: это подпись в рамке. */
@Composable
private fun BuildMark(modifier: Modifier = Modifier) {
    val colors = LocalMafiaColors.current
    Text(
        text = BUILD_MARK,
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
private fun AuthorPlate(modifier: Modifier = Modifier) {
    val colors = LocalMafiaColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, colors.hairline, RoundedCornerShape(AboutPlate.RADIUS))
            .padding(AboutPlate.PAD),
    ) {
        Text(text = "автор", style = MafiaType.label, color = colors.textDim)
        Text(
            text = "Ростислав Стрельников",
            style = MafiaType.body,
            color = colors.text,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

/** Ширина строки в dp тем же движком, которым она потом и рисуется. */
private fun measured(measurer: TextMeasurer, density: Density, text: String, style: TextStyle): Dp =
    with(density) { measurer.measure(text, style).size.width.toDp() }

/** Числа плиты — моноширинные, как все числа приложения, которые стоят в колонках (§3). */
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

/** Метка отладочной сборки. Заглавными, потому что это метка, а не слово в строке. */
private const val BUILD_MARK = "ОТЛАДКА"
