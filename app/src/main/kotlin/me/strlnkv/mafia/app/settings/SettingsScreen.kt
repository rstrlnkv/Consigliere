package me.strlnkv.mafia.app.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.BuildConfig
import me.strlnkv.mafia.app.common.BackArrow
import me.strlnkv.mafia.app.common.bottomInsets
import me.strlnkv.mafia.app.common.GAME_BRIGHTNESS_STEPS
import me.strlnkv.mafia.app.common.MafiaButton
import me.strlnkv.mafia.app.common.MafiaButtonSize
import me.strlnkv.mafia.app.common.Stepper
import me.strlnkv.mafia.app.common.brightnessPercent
import me.strlnkv.mafia.app.common.plural
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.data.HostSettings
import me.strlnkv.mafia.data.MAX_GAME_BRIGHTNESS
import me.strlnkv.mafia.data.MAX_SPEECH_SECONDS
import me.strlnkv.mafia.data.MIN_GAME_BRIGHTNESS
import me.strlnkv.mafia.engine.DealMode

/**
 * Экран настроек: кнопка на главном была обещана с самого начала, экрана за ней не было,
 * и `keepScreenOn` применялся, но поменять его было нельзя.
 *
 * **У каждой строки есть подпись, и подпись — это причина**, а не пересказ заголовка.
 * Настройка, про которую ведущий не понимает, зачем она, — это настройка, которую он
 * не тронет; «Не масштабировать игровые экраны» без слов про закреплённые слоты не сообщает
 * ничего вовсе. Процента в подписи нет намеренно: порога больше нет — вместимость слота
 * меряется, и на разных версиях Android один и тот же процент означает разное (§7).
 *
 * **Самая ценная строка здесь — «Яркость в партии»** (§9 направления): экран ведущего
 * это самый яркий предмет за тёмным столом. Применяется она не тут, а на границе входа
 * в партию, и потому на этом экране её действие увидеть нельзя: лампы гасят на раздаче
 * (`screenBrightnessFor`).
 *
 * Пока настройки не прочитаны с диска, строк нет. Нарисовать их значениями по умолчанию
 * и переставить через кадр — значит показать ведущему чужие ответы на его вопросы.
 *
 * Краска, шрифты и формы Material 3 сюда ещё не натянуты — это отдельный проход.
 */
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    settings: HostSettings?,
    onKeepScreenOnChange: (Boolean) -> Unit,
    onGameBrightnessChange: (Float) -> Unit,
    onIgnoreSystemFontScaleChange: (Boolean) -> Unit,
    onDealModeChange: (DealMode) -> Unit,
    onSpeechSecondsChange: (Int) -> Unit,
    onAbout: () -> Unit,
    /**
     * Выгрузить всё, что приложение помнит о клубе, в файл. `null` — выгрузка на этой
     * сборке недоступна; строка тогда не рисуется вовсе, а не гаснет: гасят то, что
     * включится, а тут включать нечего.
     */
    onVoteByCountChange: (Boolean) -> Unit,
    onExport: (() -> Unit)?,
    /** Чем кончилась последняя выгрузка. `null` — её ещё не было. */
    exportNote: String?,
    /**
     * Завести файл экспорта поверх текущих данных. `null` — импорт на этой сборке
     * недоступен; строка тогда не рисуется, как и строка экспорта выше.
     */
    onImport: (() -> Unit)?,
    /** Чем кончился последний импорт. `null` — его ещё не было. */
    importNote: String?,
    modifier: Modifier = Modifier,
    /** Дверь в отладку: есть только в debug-сборке, где `DebugDoor.entry` не пуст. */
    onDebug: (() -> Unit)? = null,
) {
    val bottom = bottomInsets()
    // Спрашивается здесь, а не в активности: активность лишь читает файл и заводит его,
    // а вопрос "точно поверх текущего клуба?" — часть этого экрана, как и вопрос
    // об удалении игрока в клубе.
    var confirmingImport by remember { mutableStateOf(false) }
    Column(
        modifier = modifier
            .fillMaxSize()
            // Снаружи прокрутки: полоса кнопок. Внутри — поле экрана и жестовый индикатор,
            // под который содержимому ходить можно (§7б, `bottomInsets`).
            .padding(bottom = bottom.outer)
            .verticalScroll(rememberScrollState())
            .padding(start = 24.dp, end = 24.dp, top = 24.dp)
            .padding(bottom = 24.dp + bottom.underBar),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BackArrow(onClick = onBack, modifier = Modifier.padding(end = 8.dp))
            Text(text = "Настройки", style = MafiaType.cue, color = LocalMafiaColors.current.text)
        }

        if (settings == null) return@Column

        GroupTitle("Экран в партии")

        SwitchRow(
            title = "Не гасить экран",
            reason = "Партия идёт полчаса, и ведущий не трогает телефон между ходами",
            checked = settings.keepScreenOn,
            onChange = onKeepScreenOnChange,
        )

        BrightnessRow(
            value = settings.gameBrightness,
            onChange = onGameBrightnessChange,
        )

        // Заголовок называет действие переключателя, а не то, чем он управляет. «Крупный
        // шрифт системы» включённым **отключал** масштабирование — ведущий щёлкал его
        // ровно наоборот, и узнавал об этом за столом.
        SwitchRow(
            title = "Не масштабировать игровые экраны",
            reason = "Слоты игровых экранов закреплены, и крупный системный шрифт в них " +
                "не влезает. Приложение тогда отказывается вести шаг, а не режет строку. " +
                "Включи, чтобы игровые экраны не масштабировались вовсе.",
            checked = settings.ignoreSystemFontScaleInGame,
            onChange = onIgnoreSystemFontScaleChange,
        )

        SpeechRow(seconds = settings.speechSeconds, onChange = onSpeechSecondsChange)

        GroupTitle("Умолчания стола")

        SwitchRow(
            title = "Раздаёт приложение",
            reason = "С чем открывается новая партия. Собранный стол дальше запоминается сам.",
            checked = settings.dealMode == DealMode.APP_DEALS,
            onChange = { on -> onDealModeChange(if (on) DealMode.APP_DEALS else DealMode.MANUAL) },
        )

        // **Счёт против поимённого — способ ввода, а не правило стола.** Стоит он здесь,
        // потому что ставится раз на клуб и действует на все партии; в состав стола он
        // не идёт: записанная партия от него не отличается ничем.
        SwitchRow(
            title = "Голоса счётом",
            reason = "Поимённо приложение считает вес мэра и не даёт одному человеку " +
                "отдать два голоса. Счётом быстрее, но обе проверки теряются: за столом " +
                "с мэром он поэтому недоступен.",
            checked = settings.voteByCount,
            onChange = onVoteByCountChange,
        )

        // **Выгрузка стоит в умолчаниях стола, а не в справке.** Справка рассказывает
        // о приложении, а это действие над данными клуба — и живёт оно там же, где всё
        // остальное про клуб.
        if (onExport != null) {
            ValueRow(
                title = "Экспорт данных",
                reason = exportNote
                    ?: "Клуб, архив партий и свои роли одним файлом. Страховки от потери " +
                        "телефона у клуба нет никакой другой.",
                value = "",
                onClick = onExport,
            )
        }

        // Импорт стоит сразу под экспортом — это его пара, и вопрос перед ним подтверждает
        // ту же вещь, что вопрос перед удалением из клуба: что именно будет потеряно.
        if (onImport != null) {
            ValueRow(
                title = "Импорт данных",
                reason = importNote
                    ?: "Завести файл экспорта обратно. Это заменит собой клуб, архив партий " +
                        "и свои роли на телефоне.",
                value = "",
                onClick = { confirmingImport = true },
            )
        }

        GroupTitle("Приложение")

        // Экран за этой строкой теперь есть, и версия остаётся видна, не открывая его:
        // её называют, когда рассказывают о поломке, и ради этого не стоит второго касания.
        //
        // Строка ведёт в экран так же, как строки архива, клуба и списка ролей, — касанием
        // по всей строке и без знака в конце. Знака навигации в приложении нет ни одного,
        // и заводить его ради одной строки значило бы завести седьмой алфавит.
        ValueRow(
            title = "О приложении",
            reason = "Значок, номер сборки, каталог ролей и автор.",
            value = BuildConfig.VERSION_NAME,
            onClick = onAbout,
        )

        if (onDebug != null) {
            ValueRow(
                title = "Отладка",
                reason = "Случайные игроки и партии, переход на любой экран. Только в отладочной сборке; ярлыка на рабочем столе у неё нет.",
                value = "debug",
                onClick = onDebug,
            )
        }
    }

    if (confirmingImport && onImport != null) {
        ImportConfirm(
            onConfirm = {
                confirmingImport = false
                onImport()
            },
            onDismiss = { confirmingImport = false },
        )
    }
}

/**
 * Вопрос перед импортом, и он называет, что именно заменится, — так же, как вопрос перед
 * удалением из клуба называет, сколько партий теряется. «Точно импортировать?» не сказал бы
 * этого: ведущий и так знает, что нажал, а не знает — что произойдёт с тем, что уже на телефоне.
 */
@Composable
private fun ImportConfirm(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Импорт данных") },
        text = {
            Text(
                text = "Файл экспорта заменит собой клуб, архив партий и свои роли на " +
                    "телефоне. То, что записано сейчас и не попало в файл, будет потеряно.",
                style = MafiaType.micro,
                color = LocalMafiaColors.current.text,
            )
        },
        confirmButton = {
            MafiaButton(text = "Заменить", onClick = onConfirm, size = MafiaButtonSize.S)
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

@Composable
private fun GroupTitle(text: String) {
    Text(
        text = text,
        style = MafiaType.label,
        color = LocalMafiaColors.current.textDim,
        modifier = Modifier.padding(top = 24.dp, bottom = 4.dp),
    )
}

/**
 * Яркость окна в партии: ползунок и **число**.
 *
 * Число обязательно. Ползунок без него не настраивается, а угадывается: «где-то чуть левее
 * середины» нельзя ни повторить завтра, ни назвать вслух другому ведущему.
 *
 * Позиция бегунка живёт здесь, пока палец на экране, и это не второе место правды: настройка
 * едет на диск и возвращается подпиской, то есть на несколько кадров позже пальца. Правится
 * позиция **прямо в композиции**, как `shownState` в `MafiaApp`, а не эффектом на другом
 * ключе: `remember(ключ)` рядом с эффектом уже дважды давал в этом приложении симптомы,
 * которые с ним не связывались.
 *
 * На диск значение уходит **отпущенным пальцем**, а не каждым шагом ползунка: за диском
 * файл, а видеть здесь всё равно нечего. Настройка светит в партии, экран настроек не
 * затемняется, и живой отклик показал бы ведущему не то, что он получит за столом.
 */
@Composable
private fun BrightnessRow(value: Float, onChange: (Float) -> Unit) {
    var position by remember { mutableFloatStateOf(value) }
    var holding by remember { mutableStateOf(false) }
    if (!holding && position != value) position = value

    Column(modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                Text(
                    text = "Яркость в партии",
                    style = MafiaType.body,
                    color = LocalMafiaColors.current.text,
                )
                Text(
                    text = "Доля полной яркости, пока идёт партия; вне партии она системная. " +
                        "Комнаты разные: свечи и потолочная лампа различаются вдвое.",
                    style = MafiaType.micro,
                    color = LocalMafiaColors.current.textDim,
                )
            }
            // Число моноширинное, знак процента — нет: см. `percentFigure`. Табличная
            // ширина нужна цифрам, чтобы они не дёргались под пальцем, а неразрывный
            // пробел в моноширине занимал целую ячейку и оставлял провал шириной с цифру.
            Text(
                text = percentFigure(brightnessPercent(position)),
                style = MafiaType.count,
                color = LocalMafiaColors.current.text,
            )
        }
        Slider(
            value = position,
            onValueChange = {
                holding = true
                position = it
            },
            onValueChangeFinished = {
                holding = false
                onChange(position)
            },
            valueRange = MIN_GAME_BRIGHTNESS..MAX_GAME_BRIGHTNESS,
            // Шаг остаётся, отметки уходят. Material рисует точку на каждый шаг и обе
            // границы — при шаге в 5 % между 10 и 100 это девятнадцать точек по 4 dp
            // на полосе шириной с экран: пунктир, а не шкала. Сказать они могут только
            // то, что уже сказано числом справа, а стоят девятнадцать пятен костяного
            // цвета на экране со считанным световым бюджетом (§1).
            colors = SliderDefaults.colors(
                activeTickColor = Color.Transparent,
                inactiveTickColor = Color.Transparent,
            ),
            steps = GAME_BRIGHTNESS_STEPS,
        )
    }
    HorizontalDivider(color = LocalMafiaColors.current.hairline)
}

/**
 * Длина речи — шагами по десять секунд, а не ползунком.
 *
 * Ползунок здесь врал бы точностью: минута, полторы и сорок секунд — три числа, между
 * которыми ведущий выбирает, а не подкручивает. Шаг десять потому, что речь короче
 * не отмеряют вслух ни в одном регламенте.
 *
 * Ноль назван словами: часов не будет вовсе. Это выбор клуба, а не выключенная возможность,
 * и подпись обязана сказать, что случится, а не что отключено.
 */
@Composable
private fun SpeechRow(seconds: Int, onChange: (Int) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
            Text(text = "Таймер речи", style = MafiaType.body, color = LocalMafiaColors.current.text)
            Text(
                text = speechSecondsHint(seconds),
                style = MafiaType.micro,
                color = LocalMafiaColors.current.textDim,
            )
        }
        Stepper(
            value = seconds,
            onChange = onChange,
            min = 0,
            max = MAX_SPEECH_SECONDS,
            step = SPEECH_STEP,
        )
    }
}

/** Шаг счётчика речи: десять секунд. Короче речь не отмеряют вслух ни в одном регламенте. */
private const val SPEECH_STEP = 10

/** Что случится при этом числе — словами, а не цифрой рядом с цифрой. */
internal fun speechSecondsHint(seconds: Int): String = when {
    seconds <= 0 -> "часов на экране дня нет"
    seconds % 60 == 0 -> "${seconds / 60} ${plural(seconds / 60, "минута", "минуты", "минут")} на речь"
    else -> "$seconds ${plural(seconds, "секунда", "секунды", "секунд")} на речь"
}


/**
 * Строка, которая ничего не спрашивает: слева вопрос, справа ответ приложения.
 *
 * [onClick] задан — строка ведёт в экран, и подпись касания обязательна: без неё TalkBack
 * прочитает строку, но не скажет, что она куда-то ведёт.
 */
@Composable
private fun ValueRow(title: String, reason: String, value: String, onClick: (() -> Unit)? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onClick == null) Modifier
                else Modifier.clickable(onClick = onClick, role = Role.Button, onClickLabel = title),
            )
            .heightIn(min = 56.dp)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
            Text(text = title, style = MafiaType.body, color = LocalMafiaColors.current.text)
            Text(text = reason, style = MafiaType.micro, color = LocalMafiaColors.current.textDim)
        }
        Text(text = value, style = MafiaType.count, color = LocalMafiaColors.current.textDim)
    }
    HorizontalDivider(color = LocalMafiaColors.current.hairline)
}

/**
 * Тап-цель не меньше 56 dp — экран держат в руках, как и главный.
 *
 * **Ловит строка целиком, а не сам переключатель.** Пока касание висело на `Switch`,
 * две одинаковые на вид строки одного списка отвечали по-разному: соседняя «О приложении»
 * ведёт в экран нажатием в любом месте, а эта — только пятном 52 dp у самого правого края,
 * то есть дальше всего от большого пальца. `toggleable` вместо `clickable`: он же сообщает
 * TalkBack, что строка **переключается**, а не открывается, и отдаёт ей текущее состояние.
 */
@Composable
private fun SwitchRow(title: String, reason: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, onValueChange = onChange, role = Role.Switch)
            .heightIn(min = 56.dp)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
            Text(text = title, style = MafiaType.body, color = LocalMafiaColors.current.text)
            Text(text = reason, style = MafiaType.micro, color = LocalMafiaColors.current.textDim)
        }
        // Касание уже взято строкой: у самого переключателя своего обработчика нет,
        // иначе одно нажатие по нему считалось бы дважды.
        Switch(checked = checked, onCheckedChange = null)
    }
    HorizontalDivider(color = LocalMafiaColors.current.hairline)
}
