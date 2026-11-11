package me.strlnkv.mafia.app.common

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.engine.Faction

/**
 * Заголовок фракции — **знак, слово и счёт**: «Чёрные · 3» (макет 03).
 *
 * Знак стоял на каждой строке роли и там ничего не называл: у шестнадцати строк подряд
 * он повторяется вдоль экрана и превращается в колонку одинаковых фигур, а группировка
 * уже сказала то же самое. В заголовке он называет группу **один раз** — то самое правило,
 * по которому знак живёт там, где повторяется, а слово там, где действие называют.
 *
 * Счёт здесь не украшение и не сумма ради суммы. Стол собирают **по фракциям**: вопрос
 * ведущего — «сколько чёрных на десятерых», а не «сколько донов». Считать это глазами
 * по столбцу счётчиков он был вынужден на каждой правке. На доске тот же заголовок отвечает
 * на тот же вопрос уже в партии, и счёт там дробью: живых из всех.
 *
 * Счёт — **строка, а не число**: на настройке это «сколько мест», на доске «двое из трёх»,
 * и заворачивать вторую форму в число значило бы завести формат, который знает про обе.
 *
 * **Цвет знака остаётся нейтральным**, хотя макет красит его фракцией. Причина в соседе:
 * `factionNeutral` — бледный янтарь, и стоит он на одном экране с блоком предупреждений,
 * который янтарём и владеет ([[light-colour-and-type#Red means a faction and never an error]]). Фракцию здесь несут фигура и группировка.
 */
@Composable
fun FactionHeadline(faction: Faction, count: String, modifier: Modifier = Modifier) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        FactionGlyph(
            faction = faction,
            modifier = Modifier.padding(end = HEADLINE_GAP),
            color = LocalMafiaColors.current.textDim,
        )
        Text(
            text = "${factionLabel(faction, factionWords())} · $count",
            style = MafiaType.label,
            color = LocalMafiaColors.current.textDim,
        )
    }
}

/** Промежуток между знаком фракции и её именем — 8 dp по `sechead` макетов. */
private val HEADLINE_GAP = 8.dp
