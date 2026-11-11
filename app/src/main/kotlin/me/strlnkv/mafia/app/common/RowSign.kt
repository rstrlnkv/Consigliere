package me.strlnkv.mafia.app.common

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.R
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaType

/**
 * Знак в строке списка — там, где действие **повторяется в каждой строке** ([[signs-and-glyphs#Words name an action and a sign repeats it]]).
 *
 * Слово выигрывает у силуэта, который надо заучивать, и системных иконок в приложении нет.
 * У правила есть граница, и она проходит по повторению: **слово, повторённое четырнадцать раз
 * вдоль списка, перестаёт называть и начинает шуметь.** «В отставку» на каждой строке клуба —
 * это восемьдесят dp текста, из которых ведущий за вечер нажмёт один; «−» занимает 32 и
 * говорит не меньше.
 *
 * Набор закрыт и состоит из **знаков шрифта**, а не из иконок: «+» и «−» — та же типографика,
 * что «·» в подписи действия и «—» на месте нуля голосов. Четвёртого знака здесь не будет:
 * набор значков — ровно то, чего это правило не заводит.
 *
 * Оба знака говорят про **список**, а не про человека и не про роль: «+» добавляет в него
 * строку, «−» убирает. Отсюда и то, что «−» никогда не значит «удалить навсегда»: в клубе это
 * отставка, а партии игрока остаются в архиве.
 */
enum class RowSign(val glyph: String) {
    /** Прибавить в список: вернуть в клуб, завести копию роли. */
    ADD("+"),

    /** Убрать из списка: отставка в клубе, удаление своей роли, скрытие встроенной. */
    REMOVE("−"),

    /**
     * Рассказать. Единственный знак, который ничего не меняет, — и потому единственный,
     * стоящий в спокойном виде списка.
     *
     * Строчная латинская «i», а не рисунок: знак справки во всех приложениях один и тот же,
     * и рисовать его своим вектором значило бы заводить второй словарь ради буквы, которая
     * уже есть в шрифте.
     */
    INFO("i"),
}

/** Размеры строки списка. Живут рядом со знаком, потому что связаны они друг с другом. */
object ListRow {
    /** Видимый круг знака: 32 dp, волосяной контур — как в макете [[design/screens.html]] §02. */
    val SIGN: Dp = 32.dp

    /**
     * Цель касания знака — 48 dp ([[buttons-and-shapes#The touch target is reserved outside the outline]]). Круг рисуется
     * меньше цели: знак в строке не обязан быть таким же крупным, как палец.
     */
    val SLOT: Dp = 48.dp

    /**
     * Пол строки списка, и он **не ниже цели касания**. От этого зависит больше, чем видно:
     * пока пол выше слота знака, появление знака не может поменять высоту строки — а значит,
     * «Править» в шапке не сдвинет список под пальцем ведущего.
     */
    val FLOOR: Dp = 64.dp

    /**
     * Высота строки списка: текст в ней стоит в одну строку каждой своей строкой, знак
     * занимает свой слот, и берётся большее из трёх.
     *
     * **Утверждение здесь одно: [sign] на результат не влияет.** Держится оно тем, что пол
     * не ниже слота, — и ровно это проверяет `ListRowTest`. Правило то же, что закрепление
     * слотов шапки на игровых экранах: список не имеет права поехать под пальцем оттого,
     * что ведущий позвал управление.
     */
    fun height(text: Dp, sign: Boolean): Dp = maxOf(FLOOR, text, if (sign) SLOT else 0.dp)

    /**
     * Подпись переключателя вида в шапке списка. «Готово» — не «Отмена»: правка в списке
     * применяется сразу, и выход из вида ничего не отменяет.
     *
     * **Task 19, Stage 3.** [doneLabel]/[editLabel] are `R.string.common_list_mode_done`/
     * `R.string.common_list_mode_edit` — this object has no `Context`, so [ListModeButton],
     * its one caller, resolves them and hands them in.
     */
    fun modeLabel(editing: Boolean, doneLabel: String, editLabel: String): String =
        if (editing) doneLabel else editLabel

    /**
     * Показывает ли переключатель вида рисунок вместо слова.
     *
     * В покое — карандаш: слово «Править» в шапке спорит ростом с заголовком списка
     * и на 360 dp отнимает у него треть строки. В правке — слово «Готово»: войти
     * в режим можно наугад и без потерь, а **выйти надо найти наверняка**, и слово
     * находится быстрее силуэта.
     */
    fun modeShowsGlyph(editing: Boolean): Boolean = !editing
}

/**
 * Круг со знаком в конце строки списка.
 *
 * Касание берётся со всего слота 48 dp, а круг рисуется 32 — цель касания и рисунок здесь
 * разные вещи ([[the-game-screens-on-any-phone#A touch target keeps its floor where the drawing is smaller]]). Подпись для TalkBack обязательна и называет действие словами: знак
 * экономит место на экране, а не смысл.
 */
@Composable
fun RowSignButton(
    sign: RowSign,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .height(ListRow.SLOT)
            .widthIn(min = ListRow.SLOT)
            .clickable(onClick = onClick, role = Role.Button, onClickLabel = label)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(ListRow.SIGN)
                .clip(CircleShape)
                .border(1.dp, LocalMafiaColors.current.border, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            // Кегль строки, а не крупнее: знак стоит в ряду с именем и не спорит с ним
            // за первенство. Круг задан в dp и от системного масштаба не растёт, поэтому
            // взять сюда ступень выше значило бы однажды обрезать знак его же кругом.
            Text(
                text = sign.glyph,
                style = MafiaType.body,
                color = LocalMafiaColors.current.text,
            )
        }
    }
}

/**
 * Переключатель вида списка в шапке — «Править» / «Готово».
 *
 * **В покое это карандаш, в правке — слово.** Разведены они по тому, чем отличается вход
 * от выхода: войти в правку можно наугад и без потерь, а выйти надо найти наверняка.
 * Слово «Править» при этом спорило ростом с заголовком списка и на 360 dp отнимало
 * у него треть строки; карандаш стоит в круге 32 — том же, что несут настройки на главном.
 *
 * Ширина слота в обоих видах одна ([ListRow.SLOT]), поэтому шапка не дёргается
 * при переключении — то же правило, что у знака в строке.
 *
 * **Кнопкой лесенки он не стал намеренно.** Макеты 02 и 13 рисуют его обычным текстом цвета
 * кости: без контура и без заливки. Пилюля на этом месте спорила бы ростом с заголовком
 * списка и читалась бы как действие **над списком**, а он переключает вид — не делает
 * ничего и ничего не отменяет. Текстовый стиль отдан отмене в диалоге ([[buttons-and-shapes#At most one filled button on a screen]]), и здесь он
 * был бы нарушен, если бы это была кнопка Material; это не она — это текст с целью касания,
 * поэтому чужих радиусов и чужой индикации в шапке не остаётся.
 *
 * Цель касания — [ListRow.SLOT], тот же слот, что у знака в строке. **Ширину слово берёт
 * себе**, а высоту оставляет слоту: закреплённые 48 dp ломали «Готово» на две строки —
 * «Готов» и «о», — то есть делали ровно то, против чего написано правило ([[the-game-screens-on-any-phone#Nothing is clipped in silence]]), только переносом
 * вместо обрезки. Знак в ширину слота помещается, слово — нет, и спорить с ним не о чем:
 * шапка всё равно кончается правым краем экрана.
 */
@Composable
fun ListModeButton(editing: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val label = ListRow.modeLabel(
        editing,
        doneLabel = stringResource(R.string.common_list_mode_done),
        editLabel = stringResource(R.string.common_list_mode_edit),
    )
    val colors = LocalMafiaColors.current
    Box(
        modifier = modifier
            .height(ListRow.SLOT)
            .widthIn(min = ListRow.SLOT)
            .clickable(onClick = onClick, role = Role.Button, onClickLabel = label)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        if (ListRow.modeShowsGlyph(editing)) {
            Box(
                modifier = Modifier
                    .size(ListRow.SIGN)
                    .clip(CircleShape)
                    .border(1.dp, colors.border, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                ControlGlyph(mark = ControlMark.EDIT, color = colors.textDim, size = MENU_GLYPH_MIN)
            }
        } else {
            Text(text = label, style = MafiaType.body, color = colors.text, maxLines = 1)
        }
    }
}
