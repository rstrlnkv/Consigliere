package me.strlnkv.mafia.app.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import me.strlnkv.mafia.app.R

/**
 * Три рисунка контролов: карандаш, список, стол.
 *
 * **Это третья категория, и она заведена решением разбора.** Первая — алфавит ([[signs-and-glyphs#Faction by silhouette and role by one mark]]): фракции
 * и роли, закрытый набор, который ведущий обязан читать. Вторая — навигация главного
 * экрана ([MenuMark]): рисунок называет клетку быстрее подписи, и под каждым стоит слово.
 * Здесь третья: **контрол внутри экрана**, у которого слова нет и не будет, потому что
 * слово на этом месте занимало бы шапку списка целиком.
 *
 * Правило «слово выигрывает у силуэта» ([[signs-and-glyphs#Words name an action and a sign repeats it]]) этим не отменяется, а получает границу:
 * силуэт выигрывает там, где слово повторяется вдоль списка или спорит с заголовком.
 * Карандаш стоит вместо «Править», два знака вида — вместо «Список» и «Стол».
 *
 * Чернила берутся у навигации ([MenuInk], поле 24 × 24, толщина [MENU_STROKE]): вторая
 * копия примитивов разошлась бы с первой молча и по одной правке за раз.
 *
 * Набор закрыт тремя. Четвёртый рисунок заводится решением, а не тем, что понадобился
 * значок, — иначе через полгода здесь набор значков, которого это правило не заводит.
 */
enum class ControlMark {
    /** Войти в режим правки списка. Выход из режима — слово «Готово», а не знак. */
    EDIT,

    /** Вид списком: три строки. */
    LIST,

    /** Вид столом: круг стола и три места вокруг. */
    TABLE,
}

/**
 * Чернила рисунков контролов. Координаты — в единицах поля 24 × 24 ([GLYPH_FIELD]),
 * как у навигации.
 */
internal fun controlInk(mark: ControlMark): List<MenuInk> = when (mark) {
    // Карандаш: корпус ломаной с хвостом-остриём и поперечина ободка. Ластика нет —
    // на двадцати dp он превращается в утолщение и читается как ошибка рисунка.
    ControlMark.EDIT -> listOf(
        MenuInk.Poly(
            points = listOf(
                Offset(16.2f, 4.4f),
                Offset(19.6f, 7.8f),
                Offset(8.4f, 19.0f),
                Offset(4.4f, 19.6f),
                Offset(5.0f, 15.6f),
            ),
            closed = true,
        ),
        MenuInk.Poly(listOf(Offset(13.2f, 7.4f), Offset(16.6f, 10.8f))),
    )

    // Список: три строки одной длины. Разной длины они читались бы как текст, а это вид.
    ControlMark.LIST -> listOf(
        MenuInk.Poly(listOf(Offset(4.4f, 7.2f), Offset(19.6f, 7.2f))),
        MenuInk.Poly(listOf(Offset(4.4f, 12.0f), Offset(19.6f, 12.0f))),
        MenuInk.Poly(listOf(Offset(4.4f, 16.8f), Offset(19.6f, 16.8f))),
    )

    // Стол: столешница и три места вокруг. Три, а не четыре: четыре читаются как сетка,
    // а сетка мест в приложении есть и значит другое.
    ControlMark.TABLE -> listOf(
        MenuInk.Ring(Offset(12f, 12f), 5.2f),
        MenuInk.Ring(Offset(12f, 4.2f), 1.7f),
        MenuInk.Ring(Offset(18.6f, 15.6f), 1.7f),
        MenuInk.Ring(Offset(5.4f, 15.6f), 1.7f),
    )
}

/**
 * Рисунок контрола. Цвет **передаётся, а не берётся из палитры**: на выбранном сегменте
 * он цвет фона, на невыбранном — приглушённый, и решает это контрол, а не рисунок.
 */
@Composable
fun ControlGlyph(mark: ControlMark, color: Color, modifier: Modifier = Modifier, size: Dp = MENU_GLYPH) {
    require(size >= MENU_GLYPH_MIN) { stringResource(R.string.common_control_glyph_too_small, size.toString(), MENU_GLYPH_MIN.toString()) }
    Canvas(modifier = modifier.size(size)) { drawInk(controlInk(mark), color) }
}
