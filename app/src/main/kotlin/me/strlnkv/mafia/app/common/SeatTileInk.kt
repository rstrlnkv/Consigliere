package me.strlnkv.mafia.app.common

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import me.strlnkv.mafia.app.theme.MafiaColors

/**
 * Четыре состояния плитки, и они **не пересекаются**. Раньше два из них были схлопнуты
 * в одну переменную `hole = dead || !eligible`, и живой игрок, недоступный как цель на этом
 * шаге, был нарисован контрастом трупа.
 *
 * Порядок разбора — приоритет при столкновении (§08 макетов):
 * мёртвое бьёт всё, недопустимое бьёт выбранное.
 */
enum class SeatState {
    /** Живое и доступное. */
    LIVE,

    /** Выбрано на этом шаге. */
    SELECTED,

    /**
     * Живой человек, которого нельзя выбрать **на этом шаге**: доктор не лечит того же
     * второй раз, место уже названо за прошлую роль, кандидат снят с голосования. Через шаг
     * он снова станет доступен — и потому он читается, а не гаснет.
     */
    INELIGIBLE,

    /** Мёртвое. Единственное состояние, которого нельзя коснуться никогда. */
    DEAD,
}

/**
 * Чем красится плитка. Отдельный тип, а не четыре `when` по месту использования: правило
 * «`textInert` — только для того, чего нельзя коснуться» проверяется тестом ровно тогда,
 * когда есть что проверять, и ломается молча, когда цвет считается прямо в композиции.
 */
@Immutable
data class SeatTileInk(
    /** Заливка всей плитки — самый сильный канал. Достаётся ровно одному состоянию. */
    val fill: Color,
    val number: Color,
    val name: Color,
    /** `null` — границы нет вовсе. */
    val border: Color?,
    /** Диагональ через плитку. Только у мёртвого. */
    val diagonal: Boolean,
    /** Значок фракции. **Гасится только смертью** — недопустимая цель его сохраняет. */
    val glyph: Boolean,
    val tappable: Boolean,
)

fun seatState(tile: SeatTile): SeatState = when {
    tile.dead -> SeatState.DEAD
    !tile.eligible -> SeatState.INELIGIBLE
    tile.selected -> SeatState.SELECTED
    else -> SeatState.LIVE
}

/**
 * Каналы кодирования по убыванию периферийной читаемости (§6):
 * заливка → граница → позиция → светлота текста → мелкий значок. Состояния раздаются
 * строго в этом порядке, поэтому «выбрано» получает инверсию, а не рамку потолще,
 * а «мёртво» и «недопустимо» разведены границей, а не только цветом.
 *
 * `textInert` здесь встречается **один раз** — у мёртвого. Недопустимая цель живёт
 * на `textDim` (6.4:1): она сообщает, и через шаг её снова можно будет нажать.
 */
fun seatTileInk(state: SeatState, colors: MafiaColors): SeatTileInk = when (state) {
    SeatState.LIVE -> SeatTileInk(
        fill = Color.Transparent,
        number = colors.text,
        name = colors.textDim,
        border = colors.border,
        diagonal = false,
        glyph = true,
        tappable = true,
    )

    SeatState.SELECTED -> SeatTileInk(
        fill = colors.text,
        number = colors.ground,
        name = colors.ground,
        // Границы нет: инвертированная плитка и есть граница.
        border = null,
        diagonal = false,
        glyph = true,
        tappable = true,
    )

    SeatState.INELIGIBLE -> SeatTileInk(
        fill = Color.Transparent,
        // Цифра садится с `text` до `textDim` — та же ступень, что у имени. Плитка гаснет
        // ровно настолько, чтобы перестать звать палец, и остаётся читаемой на расстоянии.
        number = colors.textDim,
        name = colors.textDim,
        // Граница до `outlineVariant`: она есть, значит место на столе, а не дыра.
        border = colors.hairline,
        diagonal = false,
        glyph = true,
        tappable = false,
    )

    SeatState.DEAD -> SeatTileInk(
        fill = Color.Transparent,
        number = colors.textInert,
        name = colors.textInert,
        border = null,
        diagonal = true,
        glyph = false,
        tappable = false,
    )
}
