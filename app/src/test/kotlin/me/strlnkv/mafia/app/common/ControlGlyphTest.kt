package me.strlnkv.mafia.app.common

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Рисунки контролов: карандаш, список, стол.
 *
 * Проверяется то же, что у рисунков навигации, и по той же причине: на скриншоте одного
 * телефона не видно, вылезла ли обводка за поле. Плюс одно своё: **набор закрыт**.
 * Четвёртый рисунок здесь заводится решением, а не тем, что понадобился значок.
 */
class ControlGlyphTest {

    @Test
    fun `у каждого контрола есть рисунок`() {
        ControlMark.entries.forEach { mark ->
            assertTrue(controlInk(mark).isNotEmpty(), "$mark рисуется ничем")
        }
    }

    /**
     * Рисунок вместе с обводкой помещается в поле 24 × 24 с запасом на половину толщины:
     * обводка ложится по центру линии, и фигура, дотянувшаяся до края, срезалась бы
     * `Canvas` без единого слова.
     */
    @Test
    fun `рисунок с обводкой не вылезает за поле`() {
        val margin = MENU_STROKE / 2f
        ControlMark.entries.forEach { mark ->
            val box = controlBounds(mark)
            assertTrue(box.left >= margin, "$mark вылез за левый край: ${box.left}")
            assertTrue(box.top >= margin, "$mark вылез за верхний край: ${box.top}")
            assertTrue(box.right <= GLYPH_FIELD - margin, "$mark вылез за правый край: ${box.right}")
            assertTrue(box.bottom <= GLYPH_FIELD - margin, "$mark вылез за нижний край: ${box.bottom}")
        }
    }

    /**
     * Набор закрыт тремя. Четвёртый рисунок — решение, а не следствие того, что
     * понадобился значок: набор значков ровно так и заводится.
     */
    @Test
    fun `набор контролов закрыт`() {
        assertEquals(3, ControlMark.entries.size, "в наборе контролов завёлся четвёртый рисунок")
    }
}

/** Габарит рисунка в единицах поля. */
private data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float)

private fun controlBounds(mark: ControlMark): Box {
    var minX = Float.MAX_VALUE
    var minY = Float.MAX_VALUE
    var maxX = -Float.MAX_VALUE
    var maxY = -Float.MAX_VALUE
    fun eat(x: Float, y: Float) {
        if (x < minX) minX = x
        if (x > maxX) maxX = x
        if (y < minY) minY = y
        if (y > maxY) maxY = y
    }
    controlInk(mark).forEach { ink ->
        when (ink) {
            is MenuInk.Ring -> {
                eat(ink.center.x - ink.radius, ink.center.y - ink.radius)
                eat(ink.center.x + ink.radius, ink.center.y + ink.radius)
            }
            is MenuInk.Poly -> ink.points.forEach { eat(it.x, it.y) }
            is MenuInk.Curve -> listOf(ink.from, ink.c1, ink.c2, ink.to).forEach { eat(it.x, it.y) }
            is MenuInk.Solid -> {
                eat(ink.center.x - ink.frame / 2f, ink.center.y - ink.frame / 2f)
                eat(ink.center.x + ink.frame / 2f, ink.center.y + ink.frame / 2f)
            }
        }
    }
    return Box(minX, minY, maxX, maxY)
}
