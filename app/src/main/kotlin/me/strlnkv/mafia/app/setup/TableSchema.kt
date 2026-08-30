package me.strlnkv.mafia.app.setup

import kotlin.math.ceil

/**
 * Два вида одного экрана рассадки. «Список» — умолчание и самый быстрый способ **завести**
 * людей: имена вводятся сверху вниз. «Стол» — схема, на которой их **рассаживают** так,
 * как они сидят. Вид живёт в шапке и есть всегда.
 */
enum class SeatingView { LIST, TABLE }

/**
 * Форма стола — тоже про то, где сидят люди, а не про украшение схемы.
 *
 * Контрол формы живёт **только внутри вида «Стол»**: списку форму задавать нечего, и правило
 * общее — контрол стоит там, где кончается его власть. Ночная сетка от формы не зависит вовсе.
 */
enum class TableShape {
    /** Длинный стол: 1 сверху, 4 справа, 1 снизу, 4 слева. Кто-то сидит в голове стола. */
    WITH_HEADS,

    /** Только напротив: 5 + 5, торцы пустые — в голове стола не сидит никто. */
    FACING_ONLY,
}

/** Центр фишки места в системе координат схемы (см. [TableSchema.WIDTH_DP] × [TableSchema.HEIGHT_DP]). */
data class ChipSpot(val seatNo: Int, val x: Float, val y: Float)

/**
 * Геометрия вида «Стол» — чистые числа, отдельно от рисования.
 *
 * **Стол лежит длиной по высоте экрана, и поворота нет.** Поворот был заплаткой на неверную
 * ориентацию: схема рисовалась поперёк портретного экрана, и ведущий с торца каждый раз
 * переводил «слева от меня» в «сверху на телефоне». Вертикальный стол в вертикальном экране
 * снимает перевод сам и заодно перестаёт тратить полотно — горизонтальный оставлял пустые
 * поля сверху и снизу, из-за которых фишки приходилось делать мельче.
 *
 * Схема выходит за поля 24 dp — единственное место в приложении, где это разрешено: схема
 * не текст, читать её по колонке не нужно. Экран **центрирует её флексом и ужимает целиком**,
 * а не пересчитывает отступы: при крупном системном шрифте схема уменьшается, а не выталкивает
 * кнопку «Дальше» за нижний край.
 */
object TableSchema {

    const val WIDTH_DP = 360f
    const val HEIGHT_DP = 470f

    /** Фишка — настоящая цель для пальца, а не значок: по ней перетаскивают. */
    const val CHIP_DP = 44f

    /** Колонка имени под фишкой; она же задаёт шаг между соседними местами по горизонтали. */
    const val NAME_COLUMN_DP = 52f
    const val NAME_SIZE_SP = 11f

    /** Ячейка места — фишка плюс строка имени под ней. Ею меряется «не налезают ли». */
    const val CELL_WIDTH_DP = NAME_COLUMN_DP
    const val CELL_HEIGHT_DP = 60f

    /** Центр боковой колонки: ячейка 52 dp встаёт в 8 dp от края схемы. */
    private const val SIDE_CENTER_DP = 34f

    /** Зазор между торцевой ячейкой и первой боковой. */
    private const val HEAD_GAP_DP = 8f

    /**
     * Средняя ширина знака имени под фишкой. Не измерение шрифта, а его замена: точную ширину
     * знает только `TextMeasurer` на устройстве, а решение «рисовать или нет» нужно принять
     * до раскладки. Коэффициент подобран по двум точкам спеки — «Кирилл» это 37 dp, а
     * «Александра» 60 — и обе они воспроизводятся с точностью до dp.
     */
    private const val ADVANCE_RATIO = 0.56f

    /**
     * Места по кругу, а не змейкой поперёк стола: правая сторона сверху вниз, левая снизу
     * вверх. Порядок здесь — это и есть «кто где сидит»; номера мест он не переназначает,
     * потому что номер места — просто позиция в списке слотов.
     */
    fun spots(shape: TableShape, seatCount: Int): List<ChipSpot> {
        if (seatCount <= 0) return emptyList()
        return when (shape) {
            TableShape.WITH_HEADS -> withHeads(seatCount)
            TableShape.FACING_ONLY -> facingOnly(seatCount)
        }
    }

    private fun withHeads(seatCount: Int): List<ChipSpot> {
        val middle = WIDTH_DP / 2
        val headTopY = CELL_HEIGHT_DP / 2 + 4f
        val headBottomY = HEIGHT_DP - CELL_HEIGHT_DP / 2 - 4f
        if (seatCount == 1) return listOf(ChipSpot(1, middle, headTopY))

        val sideCount = seatCount - 2
        val right = ceil(sideCount / 2f).toInt()
        val left = sideCount - right
        val bandTop = headTopY + CELL_HEIGHT_DP / 2 + HEAD_GAP_DP
        val bandBottom = headBottomY - CELL_HEIGHT_DP / 2 - HEAD_GAP_DP

        val spots = mutableListOf(ChipSpot(1, middle, headTopY))
        column(bandTop, bandBottom, right).forEachIndexed { i, y ->
            spots += ChipSpot(2 + i, WIDTH_DP - SIDE_CENTER_DP, y)
        }
        spots += ChipSpot(2 + right, middle, headBottomY)
        column(bandTop, bandBottom, left).asReversed().forEachIndexed { i, y ->
            spots += ChipSpot(3 + right + i, SIDE_CENTER_DP, y)
        }
        return spots
    }

    private fun facingOnly(seatCount: Int): List<ChipSpot> {
        val right = ceil(seatCount / 2f).toInt()
        val left = seatCount - right

        val spots = mutableListOf<ChipSpot>()
        column(0f, HEIGHT_DP, right).forEachIndexed { i, y ->
            spots += ChipSpot(1 + i, WIDTH_DP - SIDE_CENTER_DP, y)
        }
        column(0f, HEIGHT_DP, left).asReversed().forEachIndexed { i, y ->
            spots += ChipSpot(1 + right + i, SIDE_CENTER_DP, y)
        }
        return spots
    }

    /** Центры [count] ячеек, равномерно разложенных в полосе от [top] до [bottom]. */
    private fun column(top: Float, bottom: Float, count: Int): List<Float> {
        if (count <= 0) return emptyList()
        val first = top + CELL_HEIGHT_DP / 2
        val last = bottom - CELL_HEIGHT_DP / 2
        if (count == 1) return listOf((first + last) / 2)
        val step = (last - first) / (count - 1)
        return List(count) { first + it * step }
    }

    /**
     * Имя под фишкой — **целиком или никак**. Обрезок читается хуже пустого места и врёт про
     * длину: «Александ…» ведущий сверяет с человеком за столом дольше, чем номер. Не влезло —
     * месту остаётся номер, а полное имя живёт в списке.
     *
     * У игрока клуба для этого есть [me.strlnkv.mafia.data.ClubPlayer.shortName] — то имя,
     * которым его зовут за столом; экран передаёт сюда именно его.
     */
    fun nameUnderChip(name: String): String? {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return null
        return if (widthDp(trimmed) <= NAME_COLUMN_DP) trimmed else null
    }

    private fun widthDp(name: String): Float = name.length * NAME_SIZE_SP * ADVANCE_RATIO
}
