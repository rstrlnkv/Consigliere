package me.strlnkv.mafia.app.night

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import me.strlnkv.mafia.app.common.BottomRow
import me.strlnkv.mafia.app.common.MafiaButton
import me.strlnkv.mafia.app.common.MafiaButtonSize
import me.strlnkv.mafia.app.common.MafiaOutlinedButton
import me.strlnkv.mafia.app.common.ReasonNote
import me.strlnkv.mafia.app.common.RibbonTitleStyle
import me.strlnkv.mafia.app.common.SeatNames
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaMotionSteps
import me.strlnkv.mafia.app.theme.LocalReduceMotion
import me.strlnkv.mafia.app.theme.MafiaSpring
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.app.theme.motionSpec
import me.strlnkv.mafia.data.Gender
import me.strlnkv.mafia.engine.NightAction
import me.strlnkv.mafia.engine.NightOutcome
import me.strlnkv.mafia.engine.PlayerState
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.SeatNo

/**
 * Разбор ночи, собранный вокруг различия, которое спека повторяет весь текст:
 * **правда экрана и правда вслух — разные** (§8).
 *
 * Сверху «Вслух» — готовая фраза, которую можно прочесть не думая; ниже «Себе» — всё
 * остальное, включая то, что столу знать нельзя. Роли и причины смерти живут в «Себе»,
 * а над разделителем стоит только счёт: пока строка «Лена · мирная · выстрел: Мафия»
 * стояла под заголовком, вёрстка сама предлагала произнести её целиком.
 *
 * Заголовок считает погибших, а не секции. Прежнее «Эта ночь прошла тихо» висело
 * на пустом разборе — то есть на ночи, в которой не случилось ничего, — и ночь
 * с проверками, но без смертей, заголовка не получала вовсе. Это разные вещи, и стол
 * слышит вторую.
 *
 * Пустые разделы не печатаются вовсе: тихая ночь должна выглядеть тихой, а не строкой
 * из шести «нет». Полосы «роли открыты» здесь нет — её убрали и с доски
 * (§8б): это тоже экран, где видно всё, и тоже только для ведущего.
 *
 * Единственный экран, заслуживший настоящее движение (§5): секции въезжают с шагом 40 мс
 * по 160 мс каждая, в порядке чтения — ведущий читает «Вслух», пока «Себе» ещё прибывает.
 */
@Composable
fun NightSummaryScreen(
    night: Int,
    outcome: NightOutcome,
    actions: List<NightAction>,
    players: List<PlayerState>,
    names: SeatNames,
    catalog: RoleCatalog,
    /** Род по местам — им согласуются роли и глаголы разбора (`gendersBySeat`). */
    genders: Map<SeatNo, Gender>,
    onCancel: () -> Unit,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sections = remember(outcome, actions, players, names, genders) {
        buildSections(outcome, actions, players, catalog, names, genders)
    }
    val aloud = remember(outcome, players, names, genders) { nightAloud(outcome, players, names, genders) }
    val colors = LocalMafiaColors.current

    Column(modifier = modifier.fillMaxSize()) {

        Column(modifier = Modifier.fillMaxSize().padding(24.dp)) {
            // **«Вслух» едет вместе со списком, а не стоит над ним.** Шапка тут не
            // закреплённый слот, а текст: заголовок 44 sp переносится, фраза растёт с числом
            // погибших, и на 320 dp при системном масштабе 1.5 одна шапка выше экрана целиком
            // (`NightSummaryFitTest`). Закреплённая, она вытолкнула бы «Дальше» за нижний край —
            // тупик за живым столом. Прокрутка стоит того, что заголовок уезжает; кнопки
            // остаются внизу всегда.
            // **Обычная прокрутка, а не `LazyColumn`.** Секции въезжают из `visible = false`,
            // то есть с нулевой высоты, а ленивый список сочиняет ровно столько строк, сколько
            // нужно заполнить видимую часть. Шапка её заполняла целиком — и список считал,
            // что содержимого больше нет: секции не сочинялись, значит не получали высоту,
            // значит прокрутке было не за что взяться. Тупик воспроизводился на 320 dp при
            // системном масштабе 1.5 и снимался ровно этой заменой. Секций тут не больше
            // шести — ленивость не окупалась и до того.
            Column(
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            ) {
                Caps("Разбор ночи · Ночь $night")

                Spacer(Modifier.height(8.dp))
                Text(text = aloud.headline, style = MafiaType.result, color = colors.text)

                // Единственное, что стоит над разделителем, кроме заголовка: сколько погибло
                // и сколько осталось. Роли и причины ушли вниз — произносить их нельзя,
                // а вёрстка, поставившая их сюда, сама это и предлагает.
                Spacer(Modifier.height(8.dp))
                Text(text = aloud.counts, style = MafiaType.note, color = colors.textDim)

                Spacer(Modifier.height(20.dp))
                HorizontalDivider(color = colors.hairline)
                Spacer(Modifier.height(16.dp))

                Caps("Вслух")
                Spacer(Modifier.height(9.dp))
                Text(text = aloud.phrase, style = MafiaType.question, color = colors.text)
                // Граница названа словами, а не только линейкой: ведущий читает сверху вниз,
                // и без этой строки «Себе» выглядит продолжением сказанного.
                Spacer(Modifier.height(8.dp))
                Text(text = "Больше вслух ничего.", style = MafiaType.label, color = colors.textDim)

                Spacer(Modifier.height(18.dp))
                HorizontalDivider(color = colors.hairline)
                Spacer(Modifier.height(14.dp))

                Caps("Себе")
                Spacer(Modifier.height(10.dp))

                if (sections.isEmpty()) {
                    // Пустой раздел объясняет, почему он пуст, — как стадия на доске.
                    // Подпись «Себе» без единой строки под ней читалась бы как потеря записи.
                    Text("Ночь ничего не изменила", style = MafiaType.body, color = colors.textDim)
                }
                sections.forEachIndexed { index, section ->
                    AnimatedSection(section = section, delayMillis = index * 40)
                }
            }

            // **Вместо подписи — стрелка.** «Отменить сведение» не помещалось: половина
            // ширины на 320 dp — это 130 dp, а подпись просит 137 на 13 sp и 178 на 17 —
            // то есть не помещалась она уже при масштабе 1.0 и резалась как «отменить
            // свед». Молчаливая обрезка на кнопке отката §7 запрещает прямо.
            //
            // Сокращать было нечего: «Отменить» без «сведения» на разборе ночи двусмысленно
            // (отменить чью заявку?), а объяснять кнопку двумя строками — значит на экране,
            // который читают вслух за столом, завести абзац под кнопкой.
            //
            // Стрелка эту двусмысленность снимает тем же способом, каким её снимают все
            // семь справочных экранов: возврат — это возврат туда, откуда пришли. Пришли
            // с мастера ночи, и ночь там ещё правится, пока не начат день.
            //
            // Ряд общий (`BottomRow`), а не собранный здесь: возврат обязан стоять на том
            // же месте и той же ширины, что на рассадке, составе стола и раздаче. Свой ряд
            // разошёлся бы с общим на первой же правке — молча, потому что рядом они
            // никогда не стоят.
            BottomRow(
                onBack = onCancel,
                backLabel = "Отменить сведение ночи",
                modifier = Modifier.padding(top = 16.dp),
            ) {
                MafiaButton(
                    text = "Дальше",
                    onClick = onContinue,
                    size = MafiaButtonSize.M,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/**
 * Подпись раздела прописными. Стиль взят у заголовка колонки ленты фаз, а не заведён
 * второй: прописная подпись в приложении одна, и две таких разошлись бы на первой же
 * правке разрядки — молча, потому что рядом они никогда не стоят.
 */
@Composable
private fun Caps(text: String) {
    Text(
        text = text.uppercase(),
        style = RibbonTitleStyle,
        color = LocalMafiaColors.current.textDim,
    )
}

/**
 * Секция «Себе» со всеми её строками и врезками.
 *
 * **Врезка не украшение, а развязка партии.** Под строкой проверки, которая соврала, стоит
 * то, чего не знает даже тот, кого это касается: кем цель была на самом деле. Строку выше
 * ведущий прочтёт и запомнит неверно, если под ней ничего не стоит, — и завтрашний день
 * будет читать не тем ключом.
 *
 * Левая линейка взята у [ReasonNote], а не нарисована заново. Приложение уже показывает
 * так «причину того, что не вышло» — на мёртвой кнопке настройки стола и в списке ролей
 * (§4), — и вторая линейка тех же двух отступов разошлась бы с первой на первой же правке,
 * молча: рядом они не стоят никогда. Макет рисует 2 px и 13, живой контрол — 1 dp и 12;
 * расходиться в приложении на глаз тут дороже, чем совпасть с макетом на пиксель.
 *
 * Врезка живёт **внутри** секции, а не отдельной строкой под ней: она принадлежит одной
 * проверке из нескольких, и на двух проверках за ночь отдельный блок пришлось бы подписывать
 * заново, чтобы стало понятно, к которой из них он относится.
 */
@Composable
private fun AnimatedSection(section: Section, delayMillis: Int) {
    var visible by remember { mutableStateOf(false) }
    // При выключенных анимациях секции показываются разом: лестница — движение, и её
    // задержки снимаются вместе с пружинами (§9, MOTION_SPEC A12). Пружины снимал
    // `motionSpec`, задержку — никто, и разбор всё равно шёл лестницей по 40 мс.
    val reduced = LocalReduceMotion.current
    LaunchedEffect(Unit) {
        if (!reduced) delay(delayMillis.toLong())
        visible = true
    }
    AnimatedVisibility(
        visible = visible,
        // Прозрачность эффектной, подъём пространственной: секция приезжает, а приезд
        // с массой оседает. Одна пружина на оба ставила секцию как вкопанную — движение
        // было, а приезда не читалось.
        enter = fadeIn(motionSpec(MafiaSpring.DEFAULT_EFFECTS)) +
            slideInVertically(motionSpec(MafiaSpring.DEFAULT_SPATIAL)) { it / MafiaMotionSteps.DEBRIEF_RISE },
    ) {
        Column(modifier = Modifier.padding(bottom = 20.dp)) {
            Text(text = section.title, style = MafiaType.label, color = LocalMafiaColors.current.textDim)
            section.lines.forEachIndexed { index, line ->
                Text(text = line, style = MafiaType.body, color = LocalMafiaColors.current.text, modifier = Modifier.padding(top = 4.dp))
                section.asides[index]?.let { aside ->
                    ReasonNote(text = aside, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
    }
}
