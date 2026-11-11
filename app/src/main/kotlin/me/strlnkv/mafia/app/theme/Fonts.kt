package me.strlnkv.mafia.app.theme

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import me.strlnkv.mafia.app.R

/**
 * Две гарнитуры и пять начертаний — больше в макетах нет ни одного ([[light-colour-and-type#One typeface for language and one for figures]]).
 *
 * Обе под SIL Open Font License; текст лицензий лежит в `assets/licenses/` и уезжает
 * вместе с APK, потому что сборка приложения — это распространение шрифта.
 *
 * Шкала кеглей задана раньше и от подмены гарнитуры не двигается: размеры и интерлиньяж
 * в [MafiaType] проставлены числами, а не унаследованы от шрифта. Меняется ширина глифов —
 * то есть переносы строк, и только они.
 */

/**
 * Golos Text — один переменный файл на все три веса.
 *
 * Вес берётся **осью `wght`**, а не тремя отдельными файлами: `FontVariation.Settings`
 * здесь выписан руками, хотя `Font(resId, weight)` подставил бы его и сам. Причина в том,
 * как эта штука ломается: объявить три `Font` на один файл, не тронув ось, — рабочий код,
 * который собирается, запускается и рисует все три ступени одним начертанием. Разница между
 * 400 и 600 пропадает молча, и на скриншоте это выглядит как «шрифт просто такой».
 *
 * Ось файла покрывает 400…900, `ital` у неё нет — поэтому в настройках только `wght`.
 * Emphasized из M3E — это 600 по той же оси, а не отдельная гарнитура.
 */
internal val GolosFonts = listOf(
    Font(R.font.golos_text, FontWeight.Normal, variationSettings = golosWeight(400)),
    Font(R.font.golos_text, FontWeight.Medium, variationSettings = golosWeight(500)),
    Font(R.font.golos_text, FontWeight.SemiBold, variationSettings = golosWeight(600)),
)

val Golos = FontFamily(GolosFonts)

/**
 * IBM Plex Mono — цифры мест и счёт голосов. Табличные цифры у него по природе: все знаки
 * одной ширины, и колонки сетки не едут при смене счёта. `tnum` включать нечего и незачем.
 *
 * Здесь два статических файла, а не переменный: у Plex Mono веса лежат отдельными
 * начертаниями, и ось `wght` в них отсутствует.
 */
internal val PlexMonoFonts = listOf(
    Font(R.font.ibm_plex_mono_regular, FontWeight.Normal),
    Font(R.font.ibm_plex_mono_medium, FontWeight.Medium),
)

val PlexMono = FontFamily(PlexMonoFonts)

private fun golosWeight(value: Int) = FontVariation.Settings(FontVariation.weight(value))
