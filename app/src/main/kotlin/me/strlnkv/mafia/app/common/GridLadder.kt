package me.strlnkv.mafia.app.common

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * **Лестница уступок — одна на все экраны с сеткой мест** ([[the-game-screens-on-any-phone#A short screen is paid for in a fixed order, and refusal is not in it]]).
 *
 * Правило одно и то же и на мастере ночи, и на голосовании, и на листах: сетка мест
 * важнее всего остального, и место под неё отбирают по фиксированному порядку.
 *
 * 1–2. Высота плитки опускается до цели касания (первая уступка), и идут ступени шапки
 *    (вторая) — от нетронутой раскладки к самой ужатой. Первая ступень, на которой
 *    плитка дотягивает до цели касания, и есть ответ.
 * 3. Не дотянула ни на одной — сетка перестраивается в **две строки лицом к лицу** и уезжает
 *    вбок, а лестница шапки отрабатывает заново с начала. Заново, а не с оборвавшейся
 *    ступени: две строки дороже любой ступени шапки, и платить сперва обеими значило бы
 *    отдавать шапку там, где хватило бы перестройки.
 * 4. Не дотянула и так — плитка встаёт на свой пол, форма остаётся той, до которой дошли,
 *    и сетка прокручивается.
 *
 * **Написано это было дважды** — в ритме ночи и в ритме голосования, — и копии успели
 * разойтись в трёх местах. Две разницы были невидимы (цель попадания, смысл `strained`),
 * третья видна на экране: на последней ступени ночь оставалась в двух строках и уезжала
 * вбок, а день возвращался к обычной сетке и уезжал вниз. На столе любого размера,
 * при том что комментарий про четвёртую уступку стоял в обоих файлах слово в слово.
 *
 * Ни один тест этого не ловил: у ночи и у дня были свои проверки, и каждая подтверждала
 * свою половину. **Копия решения переживает любую проверку своей половины.**
 */
object GridLadder {

    /**
     * Ступень, на которой лестница остановилась.
     *
     * @param step индекс ступени в переданном `chrome`. По нему вызывающий берёт **свою**
     *   ступень: лестница знает только, сколько высоты она забирает, а что именно на ней
     *   ужато — дело экрана.
     * @param grid форма сетки целиком: колонки, ряды, обе стороны плитки, обе прокрутки.
     * @param space остаток высоты, доставшийся сетке на этой ступени.
     * @param wanted высота плитки, которую ступень попросила, — **до** подъёма до пола.
     *   По ней, а не по итоговой, видно, ужалась ли плитка ниже цели касания.
     * @param exhausted уступки кончились: цель не взята ни на одной ступени и ни в одной
     *   форме. Плитка стоит на полу, сетка прокручивается.
     */
    data class Rung(
        val step: Int,
        val grid: SeatGridForm,
        val space: Dp,
        val wanted: Dp,
        val exhausted: Boolean,
    )

    /**
     * Пройти лестницу и вернуть ступень, на которой остановились.
     *
     * @param chrome что занимает экран кроме сетки, ступень за ступенью — от нетронутой
     *   раскладки к самой ужатой. Один элемент значит «отдавать нечего»: так листы
     *   голосования получают замер и прокрутку, не имея уступок.
     * @param floor пол высоты плитки этого режима — **замер содержимого**, а не 48 dp.
     *   Плитка голосования при системном масштабе 1.5 просит 84.3, и оставленный потолок
     *   пропорции означал бы обрезку имени краем плитки. Форма плитки — предпочтение,
     *   вместимость — требование.
     */
    fun climb(
        available: Dp,
        seats: Int,
        screenWidth: Dp,
        chrome: List<Dp>,
        floor: Dp = SeatGridMetrics.FLOOR,
    ): Rung {
        // Task 19, Stage 3: left in English, not moved to values-ru/. Both callers
        // (VoteRhythm.layout, NightRhythm.layout) always pass a non-empty chrome — always at
        // least one step, "nothing to give up" — so this never actually reaches a phone; moving
        // it to a resource would mean threading AbilityWords-shaped state through vote/ and
        // night/, screens outside this commit's two packages, for a message nobody reads.
        require(chrome.isNotEmpty()) { "The step ladder is empty: there is nothing to size the layout by" }
        val columns = SeatGridMetrics.columns(seats)
        val gridRows = SeatGridMetrics.rows(seats, columns)
        val tileWidth = SeatGridMetrics.tileWidthOnScreen(screenWidth, columns)
        // Цель — не ниже пола режима: плитка, дошедшая до своего пола, уже держит содержимое
        // целиком, и требовать от неё 56 там, где содержимое просит 65, значило бы мерить
        // один режим меркой другого.
        val target = maxOf(SeatGridMetrics.TARGET, floor)

        chrome.forEachIndexed { step, taken ->
            val space = available - taken
            val wanted = tile(tileWidth, space, gridRows, floor)
            if (wanted >= target) {
                return Rung(step, form(columns, gridRows, tileWidth, wanted), space, wanted, false)
            }
        }

        // Третья уступка имеет смысл только там, где рядов больше двух: при ⌈N/cols⌉ ≤ 2
        // перестройка в две строки не убирает ни одного ряда, а колонок добавляет.
        val rebuild = gridRows > 2
        val finalColumns = if (rebuild) (seats + 1) / 2 else columns
        val finalRows = if (rebuild) 2 else gridRows

        if (rebuild) {
            chrome.forEachIndexed { step, taken ->
                val space = available - taken
                val wanted = tile(tileWidth, space, finalRows, floor)
                if (wanted >= target) {
                    return Rung(
                        step = step,
                        grid = form(finalColumns, finalRows, tileWidth, wanted, sideScroll = true),
                        space = space,
                        wanted = wanted,
                        exhausted = false,
                    )
                }
            }
        }

        // **Уступки кончились, и форма остаётся той, до которой дошли.** Две строки лицом
        // к лицу — если до них дошли: ряд места при боковой прокрутке не меняется никогда,
        // а вертикальная забирает у места и строку, и столбец. Решение владельца: зажатый
        // экран уезжает вбок, а не вниз, на любом экране одинаково.
        //
        // `scrolls` ставится всегда: значит оно «сетка может не влезть в отданную рамку»,
        // и на последней ступени это верно в обеих формах. Боковая прокрутка при этом
        // прокручивается и вниз тоже — растушёвку низа `SeatGrid` кладёт по этому признаку
        // или по настоящему росту, смотря что раньше.
        val space = available - chrome.last()
        val wanted = tile(tileWidth, space, finalRows, floor)
        return Rung(
            step = chrome.lastIndex,
            grid = form(
                columns = finalColumns,
                rows = finalRows,
                tileWidth = tileWidth,
                tileHeight = wanted.coerceAtLeast(floor),
                sideScroll = rebuild,
                scrolls = true,
            ),
            space = space,
            wanted = wanted,
            exhausted = true,
        )
    }

    /**
     * Высота плитки при этом бюджете.
     *
     * **Потолок пропорции поднимается до пола содержимого, когда они пересекаются.** На 320 dp
     * пропорция 80/72 даёт 68.9, а лицо голосования при системном масштабе 1.5 просит 84.3:
     * оставленный потолок означал бы обрезку имени краем плитки — то есть ровно то, против
     * чего написан [[the-game-screens-on-any-phone#Nothing is clipped in silence]].
     */
    private fun tile(tileWidth: Dp, space: Dp, rows: Int, floor: Dp): Dp {
        val ceiling = maxOf(SeatGridMetrics.proportionalHeight(tileWidth), floor)
        return minOf(ceiling, SeatGridMetrics.heightBudget(space, rows))
    }

    private fun form(
        columns: Int,
        rows: Int,
        tileWidth: Dp,
        tileHeight: Dp,
        sideScroll: Boolean = false,
        scrolls: Boolean = false,
    ) = SeatGridForm(
        columns = columns,
        rows = rows,
        tileWidth = tileWidth,
        tileHeight = tileHeight.coerceAtLeast(0.dp),
        sideScroll = sideScroll,
        scrolls = scrolls,
    )
}
