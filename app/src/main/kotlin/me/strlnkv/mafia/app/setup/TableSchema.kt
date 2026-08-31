package me.strlnkv.mafia.app.setup

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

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

    /**
     * Квадрат: места по **ширине и длине** стола, по всем четырём сторонам.
     *
     * Так садятся за сдвинутыми квадратными столами, и **в углы там не садится никто**:
     * угол стола — это место, где сходятся две столешницы, а не место, где ставят стул.
     * От круга форма отличается именно этим — углы остаются пустыми и работают опорными
     * точками, по которым ведущий сверяет схему с комнатой быстрее, чем по дуге.
     */
    SQUARE,

    /**
     * Круг: места равномерно по окружности.
     *
     * Тематически верен и **во время партии бесполезен** — тратит центр, даёт большому пальцу
     * цели под неудобным углом и переставляет место 7 при каждом изменении числа игроков.
     * Но здесь партия ещё не идёт: ведущий смотрит на схему двумя руками при свете, и
     * совпадение с реальным столом важнее скорости попадания. Ночная сетка от формы
     * не зависит вовсе.
     */
    CIRCLE;

    companion object {
        /**
         * Формы в порядке переключателя — **все четыре**, и порядок здесь и есть то,
         * что этот список объявляет.
         *
         * Раньше он объявлял подмножество: квадрат и круг были описаны спекой и посчитаны
         * схемой, но до переключателя не доходили, и вид «Стол» гасился по двум формам
         * из четырёх. Ценой был не только недоступный квадрат: на пятнадцати местах схема
         * жива именно им, а экран оставался списком.
         *
         * Порядок — «сначала длинный стол, потом геометрия»: две длинные формы отвечают
         * на один вопрос («сидит ли кто в голове стола») и стоят рядом. Он же порядок
         * умолчания — модель открывает стол первой формой, которую тот несёт.
         */
        val OFFERED: List<TableShape> = entries
    }
}

/** Центр фишки места в системе координат схемы (см. [TableSchema.WIDTH_DP] × [TableSchema.HEIGHT_DP]). */
data class ChipSpot(val seatNo: Int, val x: Float, val y: Float)

/**
 * Столешница схемы — прямоугольник со скруглением [radius].
 *
 * Круг записан здесь тем же прямоугольником с радиусом в половину стороны, а не отдельной
 * фигурой. Так у всех четырёх столов одна форма записи, и смена формы — это переезд пяти
 * чисел, а не подмена одного рисунка другим.
 */
data class TableTop(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val radius: Float,
)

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
 * кнопку «Раздать роли» за нижний край.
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

    /**
     * Насколько центр фишки выше центра ячейки: под фишкой стоит строка имени, и ячейка
     * от этого ниже фишки.
     *
     * Число нужно **возврату при перетаскивании**: поднятая фишка держится центром под
     * пальцем, а прилететь обязана ровно туда, где стоит лежащая, — иначе в последнем кадре
     * возврата фишка дёрнется на восемь dp вверх.
     */
    const val CHIP_RISE_DP = (CELL_HEIGHT_DP - CHIP_DP) / 2

    /** Центр боковой колонки: ячейка 52 dp встаёт в 8 dp от края схемы. */
    private const val SIDE_CENTER_DP = 34f

    /** Зазор между торцевой ячейкой и первой боковой. */
    private const val HEAD_GAP_DP = 8f

    /**
     * Радиус кольца мест у круга и половина стороны у квадрата — **одно число на обе формы**.
     *
     * Ограничивает кольцо не окружность, а **ячейка на ней**: имя под фишкой шире фишки,
     * и упираться в край схемы должен именно он.
     */
    private val RING_DP = min(WIDTH_DP - CELL_WIDTH_DP, HEIGHT_DP - CELL_HEIGHT_DP) / 2

    /**
     * Зазор между столешницей и кольцом мест: **ячейка целиком плюс просвет**. Меньше —
     * и имя под фишкой легло бы на столешницу, то есть на линию, а не на фон.
     */
    private const val TOP_GAP_DP = CELL_HEIGHT_DP + 16f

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
            TableShape.SQUARE -> aroundSquare(seatCount)
            TableShape.CIRCLE -> aroundCircle(seatCount)
        }
    }

    /**
     * Несёт ли схема стол на [seatCount] мест в форме [shape] — то есть расходятся ли ячейки
     * мест и остаются ли они внутри 360 × 470.
     *
     * **Считается по самой раскладке, а не по записанному числу.** Записанный предел — это
     * число, верное в день, когда его измерили, и не имеющее причины остаться верным: поменяй
     * ячейку, поля или полосу — и экран продолжит открывать схему, на которой имена налезли
     * друг на друга. Здесь тот же расчёт, которым предел меряет `TableSchemaTest`.
     *
     * «Расходятся» — это `>= CELL_WIDTH_DP` по X **или** `>= CELL_HEIGHT_DP` по Y: ячейкам
     * хватает разойтись по одной оси. Порог включающий, и у квадрата угловая пара стоит
     * ровно на нём — но теперь **по обеим осям сразу**: 52 dp по X и 60 по Y. Пока углы
     * были заняты, та же пара расходилась только по X, и проверка держалась на одном
     * числе; сейчас на двух, каждое из которых достаточно само по себе.
     *
     * Стола на ноль мест не бывает: пустая раскладка — не «несёт», а «нечего нести».
     *
     * **Почему круг кончается на четырнадцати, а не «несёт любое число, если уменьшать
     * фишки».** Такое решение было принято и **отменено собственным замером**. Ячейки на
     * кольце сходятся не там, где кажется: у верха и низа круга они сближаются по X,
     * у боков — по Y, и правило «разошлись» требует разойтись хотя бы по одной оси. Отсюда
     * лестница (радиус кольца 154 dp, ячейка 52 × 60):
     *
     * | ячейка | фишка | кегль имени | несёт мест |
     * |---|---|---|---|
     * | 52 × 60 | 44 | 11 sp | 14 |
     * | 44 × 48 | 44 | имени нет | 16 |
     * | 41 × 48 | 35 | 8.8 sp | 16 |
     * | 34 × 39 | 29 | 7.2 sp | 20 |
     * | 26 × 30 | 22 | 5.5 sp | 24 |
     *
     * Стол собирается **до 24 мест**, и круг их несёт — фишкой в 22 dp и именем в 5.5 sp.
     * То есть довод не «не помещается», а «чем за это платят». Фишка при этом перестаёт быть целью касания (§4 просит 48,
     * здесь и 44 уже уступка), а по схеме **перетаскивают** — это её единственное действие.
     * Имя в семь пунктов не читается, а схему за именами и открывают.
     *
     * То есть цена не «мельче, но так же», а «схема перестаёт делать обе свои работы».
     * Шестнадцать мест берутся только снятием имени — то есть тем же способом. Поэтому
     * предел остаётся там, где стоит, а стол крупнее ведут списком: список несёт любое
     * число мест и ничего при этом не теряет.
     */
    fun carries(shape: TableShape, seatCount: Int): Boolean {
        if (seatCount <= 0) return false
        val spots = spots(shape, seatCount)
        if (spots.size != seatCount) return false

        for (spot in spots) {
            if (spot.x - CELL_WIDTH_DP / 2 < 0f || spot.x + CELL_WIDTH_DP / 2 > WIDTH_DP) return false
            if (spot.y - CELL_HEIGHT_DP / 2 < 0f || spot.y + CELL_HEIGHT_DP / 2 > HEIGHT_DP) return false
        }
        for (i in spots.indices) {
            for (j in i + 1 until spots.size) {
                val a = spots[i]
                val b = spots[j]
                if (abs(a.x - b.x) < CELL_WIDTH_DP && abs(a.y - b.y) < CELL_HEIGHT_DP) return false
            }
        }
        return true
    }

    /**
     * Столешница под форму [shape].
     *
     * Без неё схема читается как два столбика фишек, а не как стол. У длинных форм это
     * полоса между колонками; у круга и квадрата — фигура внутри кольца мест, отступившая
     * от него на целую ячейку ([TOP_GAP_DP]), чтобы имена ложились на фон, а не на линию.
     *
     * **Круглый стол обязан читаться кругом.** Пока круг до переключателя не доходил, под
     * ним рисовалась та же длинная полоса, что и под длинным столом, — и это было незаметно
     * ровно потому, что до него было не дотянуться.
     */
    fun surface(shape: TableShape): TableTop = when (shape) {
        TableShape.WITH_HEADS -> TableTop(x = 70f, y = 72f, width = 220f, height = 326f, radius = 24f)
        TableShape.FACING_ONLY -> TableTop(x = 70f, y = 30f, width = 220f, height = 410f, radius = 24f)
        TableShape.SQUARE -> square(radius = 24f)
        TableShape.CIRCLE -> square(radius = RING_DP - TOP_GAP_DP)
    }

    /** Фигура, вписанная в кольцо мест: та же для квадрата и круга, разное только скругление. */
    private fun square(radius: Float): TableTop {
        val half = RING_DP - TOP_GAP_DP
        return TableTop(
            x = WIDTH_DP / 2 - half,
            y = HEIGHT_DP / 2 - half,
            width = half * 2,
            height = half * 2,
            radius = radius,
        )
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

    /**
     * Место 1 стоит **наверху по центру** у всех четырёх форм, и дальше номера идут по часовой.
     *
     * Это не украшение раскладки, а единственное, что делает формы сравнимыми: ведущий,
     * переключивший схему, должен найти место 7 там же, где оно было, а не искать заново.
     * У длинного стола наверху голова, у круга и квадрата — верхняя точка периметра.
     */
    private fun aroundCircle(seatCount: Int): List<ChipSpot> {
        val cx = WIDTH_DP / 2
        val cy = HEIGHT_DP / 2
        val radius = RING_DP

        return List(seatCount) { i ->
            val angle = -PI / 2 + 2 * PI * i / seatCount
            ChipSpot(i + 1, cx + radius * cos(angle).toFloat(), cy + radius * sin(angle).toFloat())
        }
    }

    /**
     * Квадрат раскладывает места **по сторонам**, а не равномерным обходом периметра,
     * и **углы держит пустыми у всех четырёх сторон**.
     *
     * Обход периметра схлопывается на углу: два места, разнесённые вдоль периметра на сотню
     * dp, оказываются в пятидесяти по **обеим** осям сразу, потому что между ними поворот
     * на прямой угол. Раскладка по сторонам эту беду снимает — каждая сторона получает свою
     * полосу, — но снимала её раньше только наполовину: горизонтальные стороны отступали
     * от угла на целую ячейку, а вертикальные шли от угла до угла, и крайние места верхней
     * и нижней сторон стояли ровно в углу.
     *
     * **Углы отступают все четыре, и на целую ячейку — мерянную вдоль своей стороны.**
     * Горизонтальным это [CELL_WIDTH_DP], вертикальным [CELL_HEIGHT_DP]: ячейка 52 × 60
     * не квадратная, и «отступить на ячейку» по ширине и по высоте — разные числа. Угол
     * от этого держит ровно одну пустую ячейку, а не половину её по одной оси.
     *
     * Цена — полезная длина сторон: у горизонтальных остаётся 204 dp из 308, у вертикальных
     * 188. **Предел формы от этого не просел и остался 16** (замерено `TableSchemaTest`),
     * но упёрся он теперь в другое: не в угловую пару, а в шаг внутри стороны — семнадцатое
     * место сажает на верхнюю сторону пятого, и шаг падает до 51 dp при ячейке в 52.
     *
     * Остаток от деления на четыре достаётся сторонам в порядке верх → право → низ → лево:
     * верхняя сторона видна первой, и лишнее место логичнее посадить туда, чем в угол обзора.
     */
    private fun aroundSquare(seatCount: Int): List<ChipSpot> {
        val half = RING_DP
        val cx = WIDTH_DP / 2
        val cy = HEIGHT_DP / 2

        val base = seatCount / 4
        val extra = seatCount % 4
        val counts = IntArray(4) { base + if (it < extra) 1 else 0 }

        // Полосы сторон: угол — зазор, а не место, и отступ в нём мерян вдоль стороны.
        val bandLeft = cx - half + CELL_WIDTH_DP
        val bandRight = cx + half - CELL_WIDTH_DP
        val bandTop = cy - half + CELL_HEIGHT_DP
        val bandBottom = cy + half - CELL_HEIGHT_DP

        val spots = mutableListOf<ChipSpot>()
        var no = 1
        // Верх слева направо, правая сверху вниз, низ справа налево, левая снизу вверх —
        // то есть по часовой, как у остальных трёх форм.
        spread(bandLeft, bandRight, counts[0]).forEach { spots += ChipSpot(no++, it, cy - half) }
        spread(bandTop, bandBottom, counts[1]).forEach { spots += ChipSpot(no++, cx + half, it) }
        spread(bandLeft, bandRight, counts[2]).asReversed()
            .forEach { spots += ChipSpot(no++, it, cy + half) }
        spread(bandTop, bandBottom, counts[3]).asReversed().forEach { spots += ChipSpot(no++, cx - half, it) }
        return spots
    }

    /**
     * [count] центров, равномерно разложенных от [from] до [to] включительно.
     *
     * Углы держит не эта функция, а полоса, которую ей передают: каждая сторона квадрата
     * приходит сюда уже укороченной на целую ячейку с каждого конца. Поэтому крайнее место
     * верхней стороны и крайнее место правой разведены и по `dx` (52 dp ширины ячейки),
     * и по `dy` (60 dp её высоты), а сам угол остаётся пустым.
     */
    private fun spread(from: Float, to: Float, count: Int): List<Float> {
        if (count <= 0) return emptyList()
        if (count == 1) return listOf((from + to) / 2)
        val step = (to - from) / (count - 1)
        return List(count) { from + it * step }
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

}

/**
 * Форма стола — то, что стоит в комнате: круг, квадрат, длинный прямоугольник.
 *
 * **Ось, а не список.** Четыре формы стояли одним рядом плоско, и «С торцами» с «Только
 * напротив» читались там как две разные мебели, хотя стол у них один и тот же. Вопросов
 * на самом деле два — какой стол и как за ним сели, — и ряд, отвечающий сразу на оба,
 * заставляет ведущего держать в голове их произведение.
 */
enum class TableForm { CIRCLE, SQUARE, OBLONG }

/** Как сели за прямоугольный стол. У круга и квадрата вопрос не возникает. */
enum class TableSeating { WHOLE, FACING }

/** Форма стола [shape] — то есть какая мебель. */
val TableShape.form: TableForm
    get() = when (this) {
        TableShape.CIRCLE -> TableForm.CIRCLE
        TableShape.SQUARE -> TableForm.SQUARE
        TableShape.WITH_HEADS, TableShape.FACING_ONLY -> TableForm.OBLONG
    }

/**
 * Как сели — или `null` у форм, где садятся единственным способом.
 *
 * `null` здесь не «неизвестно», а «вопрос не задаётся»: за круглым столом торцов нет,
 * и вторая ось на нём не прячется, а отсутствует.
 */
val TableShape.seating: TableSeating?
    get() = when (this) {
        TableShape.WITH_HEADS -> TableSeating.WHOLE
        TableShape.FACING_ONLY -> TableSeating.FACING
        TableShape.CIRCLE, TableShape.SQUARE -> null
    }

/**
 * Форма и рассадка обратно в одну из четырёх фигур.
 *
 * Прямоугольник без ответа на вторую ось садится «на весь стол»: это тот способ, которым
 * за длинным столом садятся по умолчанию, и он же первый в порядке переключателя.
 */
fun tableShapeOf(form: TableForm, seating: TableSeating?): TableShape = when (form) {
    TableForm.CIRCLE -> TableShape.CIRCLE
    TableForm.SQUARE -> TableShape.SQUARE
    TableForm.OBLONG -> if (seating == TableSeating.FACING) TableShape.FACING_ONLY else TableShape.WITH_HEADS
}
