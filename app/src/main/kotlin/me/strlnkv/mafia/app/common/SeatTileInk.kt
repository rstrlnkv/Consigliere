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
    /** Номер места — мелкая служебная метка в углу, и красится он вторым (§6). */
    val number: Color,
    /** Имя — главное на плитке, и светлота достаётся ему первой (§6). */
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
 * **Светлота достаётся имени, а не номеру.** Номер дублирует то, что сетка уже сообщает
 * позицией: порядок построчный и он же порядок рассадки. Имя не сообщает ничего, кроме
 * себя, и заменить его нечем — поэтому на живой плитке `text` носит имя, а номер садится
 * до `textDim` (§6). Раньше было наоборот, и самый сильный из оставшихся каналов тратился
 * на то, что и так известно из координаты плитки.
 *
 * `textInert` здесь встречается **один раз** — у мёртвого. Недопустимая цель живёт
 * на `textDim` (6.4:1): она сообщает, и через шаг её снова можно будет нажать.
 */
fun seatTileInk(state: SeatState, colors: MafiaColors): SeatTileInk = when (state) {
    SeatState.LIVE -> SeatTileInk(
        fill = Color.Transparent,
        number = colors.textDim,
        name = colors.text,
        border = colors.border,
        diagonal = false,
        glyph = true,
        tappable = true,
    )

    SeatState.SELECTED -> SeatTileInk(
        fill = colors.text,
        // Номер — тем же цветом на 50 %: инверсия обязана сохранить ту же иерархию, что
        // и покой, иначе выбранная плитка читается по другому правилу, чем все соседние.
        number = colors.ground.copy(alpha = SELECTED_NUMBER_ALPHA),
        name = colors.ground,
        // Границы нет: инвертированная плитка и есть граница.
        border = null,
        diagonal = false,
        glyph = true,
        tappable = true,
    )

    SeatState.INELIGIBLE -> SeatTileInk(
        fill = Color.Transparent,
        // Имя садится с `text` до `textDim` — на ту же ступень, где уже стоит номер. Плитка
        // гаснет ровно настолько, чтобы перестать звать палец, и остаётся читаемой на
        // расстоянии.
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

/**
 * Насколько номер тусклее имени на инвертированной плитке. На покойной плитке ту же работу
 * делает ступень шкалы (`textDim` против `text`), но по светлому фону `textDim` — это уже
 * другой контраст, и брать его тем же токеном значило бы поменять иерархию местами.
 */
private const val SELECTED_NUMBER_ALPHA = 0.5f
