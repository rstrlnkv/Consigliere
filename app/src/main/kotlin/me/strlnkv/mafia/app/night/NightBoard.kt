package me.strlnkv.mafia.app.night

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.archive.voteDayPhase
import me.strlnkv.mafia.app.common.ChoicePill
import me.strlnkv.mafia.app.common.FactionHeadline
import me.strlnkv.mafia.app.common.MafiaButton
import me.strlnkv.mafia.app.common.MafiaButtonSize
import me.strlnkv.mafia.app.common.ReasonLine
import me.strlnkv.mafia.app.common.RoleGlyph
import me.strlnkv.mafia.app.common.SeatColumn
import me.strlnkv.mafia.app.common.SeatNames
import me.strlnkv.mafia.app.common.SpineItem
import me.strlnkv.mafia.app.common.rememberSeatColumn
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.GameEvent
import me.strlnkv.mafia.engine.GameState
import me.strlnkv.mafia.engine.NightResolver
import me.strlnkv.mafia.engine.NightStep
import me.strlnkv.mafia.engine.PlayerState
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.TableConfig

/**
 * Доска. Название нарочно не «показать всех» (спека §8б) — это имя приглашает поднять
 * телефон над столом, а доска, как и разбор, только для ведущего.
 *
 * **Доска — конвейер, а не список мест** (спека §8). Заявки стоят в том порядке, в каком
 * их посчитает `NightResolver`: блокировки, проверки, защита, выстрелы. Порядок не выдуман
 * здесь и не взят из макета — он читается из движка, и за расхождение отвечает тест
 * (`NightPipelineTest`). Это единственное место, где порядок разрешения виден человеку,
 * и он же заранее объясняет исход, который ведущий через минуту объявит вслух.
 *
 * Список мест с доски не ушёл — он переехал под конвейер и потерял заявки: одна заявка
 * стоит в приложении один раз, там, где сработает. Место отвечает на «кто он», стадия —
 * на «что этой ночью произойдёт».
 *
 * «Закончить ночь» живёт здесь и только здесь (спека §6, момент 3) и стоит **в нижнем ряду**,
 * под прокруткой.
 *
 * Прежде она была последней строкой самого списка, и довод звучал так: до неё нужно
 * проскроллить мимо проверок и мимо всего стола — подтверждение из содержания, а не диалог,
 * на который тыкают не читая. Довод верен ровно там, где содержимого больше экрана. Замер
 * на телефоне владельца (428 × 932 dp): конвейер кончается на 546.6 dp, ниже 373 dp пустоты,
 * прокручивать нечего. Подтверждения не было, а цена за него платилась всегда — единственное
 * действие экрана висело на 53 % высоты, на 97 dp выше лёгкой для пальца трети.
 *
 * Подтверждение осталось, и оно надёжнее прокрутки: кнопка мертва, пока не заполнены заявки.
 *
 * Пока кнопка недоступна, под ней стоит причина словами ([waitingFor]) — ни красного,
 * ни значка. Серая кнопка без единого слова о том, чего не хватает, — тупик за живым
 * столом: ведущий заполнил все заявки, открыл доску и упёрся в молчание.
 *
 * **Три сегмента макета 09** ([BoardTab]) — три разных вопроса к одной партии: что будет
 * этой ночью, чем кончился день, кто вообще за столом. Одним списком они лежали затем,
 * что список был короче вопроса; на столе в двенадцать мест «Все места» отодвигали
 * конвейер на полтора экрана вниз.
 *
 * **«Закончить ночь» осталась внутри прокрутки — но прокрутки сегмента «Ночь».** Это плата
 * за сегменты, и она названа вслух: раньше до кнопки нужно было проскроллить и мимо
 * проверок, и мимо всего стола, теперь — только мимо проверок. Мимо стола прокрутка
 * подтверждением и не была: стол на доске ничего не подтверждает, он отвечает на «кто он».
 * Всё, что кнопка фиксирует, стоит над ней в том же сегменте.
 */
@Composable
fun NightBoard(
    night: Int,
    state: GameState,
    names: SeatNames,
    catalog: RoleCatalog,
    steps: List<NightStep>,
    draft: NightDraft,
    /**
     * События партии — из них читается сегмент «Голоса». Целиком, а не последним днём:
     * пока партия идёт, доска — **единственное** место, где прошедший день вообще виден.
     * Архив с картой партии лежит за главным экраном, а туда из партии дороги нет.
     */
    events: List<GameEvent>,
    finished: Boolean,
    /** Чего ждёт «Закончить ночь», пока она серая, — или `null`, когда ждать нечего. */
    waitingFor: String?,
    onFinishNight: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // **Поверхность и подъём — работа листа, а не доски** (`RisingSheet`): фон доходит
    // до нижнего края экрана, скругление верхних углов и движение снизу живут там же.
    // Доске остаётся её содержимое.
    //
    // Отступ снизу берёт на себя контент: фон листа уходит под жестовую полосу,
    // а строки под неё — нет.
    //
    // **Полосы «роли открыты» здесь больше нет.** Она стояла постоянным янтарным рядом
    // в 20 dp и была единственным намеренным нарушением бюджета света §1. Решение владельца:
    // убрать. Довод против неё сильнее довода за: доску открывают по нескольку раз за ночь,
    // и предупреждение, которое видно каждый раз, перестаёт предупреждать на третий —
    // а светить продолжает.
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp)
                .padding(bottom = WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding()),
        ) {
            // **Шапка листа, а не шапка экрана**, и отсюда обе правки против первой редакции.
            //
            // Ступень `question`, а не `cue`. `cue` — реплика мастера, самый крупный Golos
            // после результата, и лист печатал ею на месте мастера другой сорт вещи: ведущий,
            // стягивающий лист туда-обратно по пять раз за ночь, видел одну величину,
            // говорящую два разных сорта вещей.
            //
            // Слова «Доска» нет: оно отвечает на вопрос, которого нет. Ведущий секунду назад
            // нажал кнопку с этим словом, и лист приехал из-под неё.
            //
            // Кнопки «Назад» нет: выходов из листа и без неё три — свайп вниз, касание
            // по полоске мастера над листом и системный возврат. Освободившееся место занято
            // тем, за чем лист открывают: сведена ночь или чего ещё ждут.
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                Text(
                    text = "Ночь $night",
                    style = MafiaType.question,
                    color = LocalMafiaColors.current.text,
                    modifier = Modifier.weight(1f),
                )
                // **Только «пройдены», и только когда пройдены.** Чего ещё ждут, говорит
                // причина под мёртвой кнопкой (§4) — там же, где ведущий на неё и нажмёт.
                // Первая редакция печатала `waitingFor` и здесь, и там: на экране стояли
                // две одинаковые строки, верхняя без кнопки, к которой относится.
                if (waitingFor == null) {
                    Text(
                        text = "все шаги пройдены",
                        style = MafiaType.micro,
                        color = LocalMafiaColors.current.textDim,
                    )
                }
            }

            // Столбец номера один на весь список и считается по самому широкому номеру
            // стола: иначе колонка имён переезжает между местами 9 и 10, и список
            // перестаёт читаться сверху вниз. Число вместо замера тут не годится —
            // при 28 sp двузначное место просит 33.6 dp, а системный масштаб растит и это.
            //
            // Считается один раз на всю доску, а не по сегменту: колонка, переезжающая
            // при переключении, читалась бы как переезд списка.
            val numberColumn = rememberSeatColumn(state.players.map { it.seat.value })

            // Сегмент живёт ровно столько, сколько открыта доска: закрыв и открыв её,
            // ведущий обязан снова увидеть ночь. Доску открывают, чтобы свести ночь,
            // а не чтобы вернуться туда, где смотрели прошлый раз.
            var tab by remember { mutableStateOf(BoardTab.NIGHT) }
            BoardSegment(selected = tab, onSelect = { tab = it })

            when (tab) {
                BoardTab.NIGHT -> {
                    // **Ответ проверки берётся сведением черновика, а не догадкой.**
                    //
                    // Доска говорила «шериф проверил Глеба» и молчала о том, что он увидел, —
                    // а приходят на неё в том числе за этим. Ответ считает тот же
                    // `NightResolver`, которым ночь сведётся по «Закончить ночь», и словом
                    // его называет тот же `checkVerdict`, что и разбор.
                    //
                    // **Черновик, а не запись**: ответ меняется вместе с ним. Введут блок
                    // после проверки — проверка станет снятой, и доска перепишет строку
                    // в ту же секунду. Это верно: доска показывает, что движок посчитает
                    // **сейчас**, а не что он посчитал бы, будь ночь закончена раньше.
                    val verdicts = remember(state, draft, catalog) {
                        NightResolver.resolve(state, catalog, draft.actions())
                            .checks
                            .associate { it.checkerSeat to checkVerdict(it.revealed, catalog) }
                    }
                    val stages = boardStages(state.players, steps, draft, catalog, names, verdicts)
                    val pipeline = stages.onPipeline()

                    LazyColumn(modifier = Modifier.weight(1f).padding(top = 16.dp)) {
                        itemsIndexed(pipeline, key = { _, stage -> stage.action.name + stage.title }) { index, stage ->
                            BoardStageItem(
                                stage = stage,
                                first = index == 0,
                                // Спина кончается на последней стадии конвейера: ниже неё
                                // блок под конвейером и кнопка, а нитка, уходящая под них,
                                // обещала бы пятый расчёт, которого ночью нет.
                                last = index == pipeline.lastIndex,
                                numberColumn = numberColumn,
                            )
                        }

                        stages.underPipeline()?.let { aside ->
                            item(key = "под конвейером") { BoardAsideStage(aside, numberColumn) }
                        }

                    }

                    // **Кнопка вышла из прокрутки в нижний ряд.**
                    //
                    // Довод, по которому она стояла последней строкой списка, был такой:
                    // до неё нужно проскроллить мимо проверок и мимо всего стола, и это
                    // подтверждение из содержания, а не диалог, на который тыкают не читая.
                    // Довод верен ровно там, где содержимого больше экрана. Замер на телефоне
                    // владельца (428 × 932 dp): конвейер кончается на 546.6 dp, ниже —
                    // 373 dp пустоты, прокручивать нечего. То есть подтверждения не было,
                    // а цена за него платилась всегда: единственное действие экрана висело
                    // на 53 % высоты, выше лёгкой для большого пальца трети на 97 dp.
                    //
                    // Подтверждение при этом никуда не делось — оно в другом месте и надёжнее:
                    // кнопка мертва, пока не заполнены заявки, и под ней словами сказано,
                    // чего не хватает ([waitingFor]).
                    Column(modifier = Modifier.padding(top = 24.dp)) {
                        // **Причина стоит над кнопкой, а не под ней, и слот у неё закреплён.**
                        //
                        // §4 велит держать причину под мёртвой кнопкой, и для формы, где
                        // кнопка кончает прокрутку, это верно. Здесь кнопка закреплена нижним
                        // рядом, и «под ней» — это между кнопкой и жестовой полосой: последнее
                        // место в порядке чтения и первое, куда не смотрят. Сверху причина
                        // читается раньше кнопки, к которой относится, — «нельзя, потому что».
                        //
                        // Слот закреплён по той же причине, по какой закреплены слоты шапки
                        // мастера (§7а): появляясь и исчезая, строка двигала бы список над
                        // собой на свою высоту. Высота — одна строка `label`, и больше ей
                        // взяться неоткуда: счёт шагов не переносится ни при каком столе.
                        Box(
                            modifier = Modifier.fillMaxWidth().heightIn(min = REASON_SLOT),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (waitingFor != null) ReasonLine(text = waitingFor, top = 0.dp, bottom = 0.dp)
                        }

                        // M — ступень §4 для «закончить ночь», названная там дословно, и те же
                        // 56 dp, что стояли здесь своим числом. Недоступная кнопка теперь несёт
                        // вид лесенки: волосяной контур без заливки, а не серую плиту.
                        MafiaButton(
                            text = "Закончить ночь",
                            onClick = onFinishNight,
                            enabled = finished,
                            size = MafiaButtonSize.M,
                            modifier = Modifier.padding(top = 12.dp).fillMaxWidth(),
                        )
                    }
                }

                BoardTab.VOTES -> BoardVotes(
                    events = events,
                    config = state.config,
                    names = names,
                    modifier = Modifier.weight(1f).padding(top = 16.dp),
                )

                // **Стол разложен по фракциям, а не по местам.** Вопрос, с которым сюда
                // приходят, — «кто он» и «сколько кого осталось», и оба отвечаются группой:
                // ведущий ищет чёрных, а не место номер семь. Порядок групп и пропуск пустых
                // — те же, что на настройке стола (`Faction.entries`, `FactionHeadline`):
                // второй порядок фракций в приложении разошёлся бы с первым молча.
                //
                // Место при этом остаётся на своём номере внутри группы: столбец номеров
                // общий на весь список, и глаз находит место цифрой, а не позицией.
                BoardTab.SEATS -> LazyColumn(modifier = Modifier.weight(1f).padding(top = 16.dp)) {
                    val byFaction = state.players.groupBy { it.roleId?.let(catalog::role)?.faction }

                    Faction.entries.forEach { faction ->
                        val seats = byFaction[faction].orEmpty()
                        if (seats.isEmpty()) return@forEach

                        item(key = "head-${faction.name}") {
                            FactionHeadline(
                                faction = faction,
                                count = aliveOf(seats),
                                modifier = Modifier.padding(top = 20.dp, bottom = 4.dp),
                            )
                        }
                        items(seats, key = { it.seat.value }) { player ->
                            BoardSeatRow(player, catalog, numberColumn)
                        }
                    }

                    // Места без роли группы не имеют и стоят последними без заголовка.
                    // За ночь такого не бывает — роли розданы до неё, — но свёртка обязана
                    // пережить любую записанную историю, и молча терять место нельзя.
                    val roleless = byFaction[null].orEmpty()
                    if (roleless.isNotEmpty()) {
                        items(roleless, key = { it.seat.value }) { player ->
                            BoardSeatRow(player, catalog, numberColumn)
                        }
                    }

                    // **Итог внизу, а не вверху.** Дробь по фракциям стоит над каждой
                    // группой, и общая — там, где список кончается: ведущий досчитывает
                    // взглядом сверху вниз и внизу же получает сумму, а не сверяет её
                    // с началом экрана.
                    item(key = "total") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 20.dp, bottom = 8.dp),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            Text(
                                text = "Живых · " + aliveOf(state.players),
                                style = MafiaType.label,
                                color = LocalMafiaColors.current.text,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Три вопроса к одной партии, три сегмента макета 09.
 *
 * Порядок их — порядок нужды: доску открывают, чтобы свести ночь, изредка — чтобы сверить
 * вчерашний счёт, и совсем редко — чтобы посмотреть, кто за столом. Тот же порядок стоит
 * и в макете.
 */
internal enum class BoardTab(val title: String) {
    NIGHT("Ночь"),
    VOTES("Голоса"),
    SEATS("Все места"),
}

/**
 * Ряд сегментов — пилюлями, как весь остальной выбор в приложении (`ChoicePill`), а не
 * залитой полосой макета: сплошную светлую заливку §2 отдаёт плитке места и главной кнопке
 * шага, и залитый сегмент был бы на доске вторым главным действием рядом с «Закончить ночь».
 *
 * **Переносится, а не обрезается.** Три подписи с полями пилюли просят 237 dp — это влезает
 * и в 320. При системном шрифте вдвое они просят 385 при 272 доступных, и `Row` в этом месте
 * не ужимает и не переносит, а рисует за краем молча (`BoardSegmentTest`).
 */
@Composable
private fun BoardSegment(selected: BoardTab, onSelect: (BoardTab) -> Unit) {
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(BoardSegmentMetrics.GAP),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        BoardTab.entries.forEach { tab ->
            ChoicePill(text = tab.title, selected = tab == selected, onClick = { onSelect(tab) })
        }
    }
}

/** Числа ряда сегментов — там, где по ним меряет `BoardSegmentTest`. */
internal object BoardSegmentMetrics {

    /** Зазор между пилюлями — тот же, что у ряда форм на рассадке. */
    val GAP: Dp = 8.dp
}

/**
 * Сегмент «Голоса» — дни, которые партия уже прожила.
 *
 * **Ночью голосов нет, и это не довод против сегмента, а его причина.** Заявка ночи видна
 * на соседнем сегменте, пока её правят; день, наоборот, уже записан, и посмотреть на него
 * из партии больше негде — карточка партии лежит в архиве, за главным экраном, куда из
 * идущей партии дороги нет. Ровно этот счёт ведущий и пересматривает ночью: ошибку в числе
 * рук замечают за столом через минуту, когда мастер ночи уже открыт, и `NightScreen` держит
 * ради этого «Отменить голос».
 *
 * Дни стоят все и в том порядке, в каком шли: доска — ведомость, а не сводка, и «последний
 * день» ответил бы на вопрос, которого ведущий не задавал.
 *
 * Пустого дня здесь не бывает: события пишутся по факту, и если дня нет в списке, его
 * и не было. Пусто целиком — первая ночь, и она подписана словами: доска печатает пустое.
 */
@Composable
private fun BoardVotes(
    events: List<GameEvent>,
    config: TableConfig,
    names: SeatNames,
    modifier: Modifier = Modifier,
) {
    // Тот же разбор дня, что печатает карточку партии годы спустя (`voteDayPhase`). Свою
    // вторую копию доска не заводит — разойдясь, они разойдутся молча.
    val days = remember(events, config, names) { events.mapNotNull { voteDayPhase(it, config, names) } }

    LazyColumn(modifier = modifier) {
        if (days.isEmpty()) {
            item(key = "голосований не было") {
                Text(
                    text = "Голосований ещё не было",
                    style = MafiaType.label,
                    color = LocalMafiaColors.current.textDim,
                )
            }
        }

        itemsIndexed(days, key = { _, day -> day.title }) { index, day ->
            Column(modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
                if (index > 0) {
                    HorizontalDivider(
                        color = LocalMafiaColors.current.hairline,
                        modifier = Modifier.padding(bottom = 16.dp),
                    )
                }

                Text(text = day.title, style = MafiaType.body, color = LocalMafiaColors.current.text)

                day.lines.forEach { line ->
                    Text(
                        text = line,
                        style = MafiaType.label,
                        color = LocalMafiaColors.current.textDim,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }

                day.sections.forEach { section ->
                    Text(
                        text = section.title,
                        style = MafiaType.label,
                        color = LocalMafiaColors.current.textInert,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                    section.lines.forEach { line ->
                        Text(
                            text = line,
                            style = MafiaType.body,
                            color = LocalMafiaColors.current.text,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Стадия на спине. Залитая точка — на стадии что-то происходит, пустая — стадия пуста,
 * и в ней написано почему (§8).
 */
@Composable
private fun BoardStageItem(
    stage: BoardStage,
    first: Boolean,
    last: Boolean,
    numberColumn: Dp,
) {
    SpineItem(filled = stage.filled, first = first, last = last) {
        Text(text = stage.title, style = MafiaType.body, color = LocalMafiaColors.current.text)
        StageBody(stage, numberColumn)
    }
}

/**
 * Стадия **под** конвейером — защита от изгнания, и стоит она блоком, а не пятым звеном
 * спины.
 *
 * Это не вёрстка: нитка с точками показывает **порядок разрешения**, а `PROTECT_VOTE`
 * этой ночью не разрешается вовсе — её читает `VoteResolver` назавтра, и сам движок пишет
 * это в `NightResolver` своими словами. Пятой точкой на нитке стадия обещала бы, что после
 * выстрелов считают ещё и её, — расчёт, которого ночью нет.
 *
 * Точки у блока нет по той же причине, по какой у него нет места на нитке. Пустым он
 * остаётся так же, как стадии конвейера, и так же пишет, почему пуст.
 */
@Composable
private fun BoardAsideStage(stage: BoardStage, numberColumn: Dp) {
    Column(modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
        HorizontalDivider(color = LocalMafiaColors.current.hairline)

        Text(
            text = stage.title,
            style = MafiaType.body,
            color = LocalMafiaColors.current.text,
            modifier = Modifier.padding(top = 16.dp),
        )
        // Почему блок стоит в стороне — словами и на экране, а не только в этом KDoc.
        // Без строки блок читался бы как стадия, которую забыли поставить в очередь.
        Text(
            text = "сработает на голосовании назавтра",
            style = MafiaType.label,
            color = LocalMafiaColors.current.textInert,
            modifier = Modifier.padding(top = 2.dp),
        )

        StageBody(stage, numberColumn)
    }
}

/**
 * Содержимое стадии: заявки или причина, почему их нет.
 *
 * Одно на оба места — на звено спины и на блок под конвейером. Вторая копия разошлась бы
 * с первой ровно тогда, когда правят стадию, которую сегодня смотрят реже.
 */
@Composable
private fun ColumnScope.StageBody(stage: BoardStage, numberColumn: Dp) {
    stage.claims.forEach { claim ->
        Row(modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Text(
                // У коллективной заявки места нет: подаёт её фракция, и любое из её
                // мест на этой строке было бы выдумкой. Прочерк держит колонку.
                text = claim.actorSeat?.value?.toString() ?: "—",
                style = MafiaType.label,
                color = LocalMafiaColors.current.textDim,
                modifier = Modifier.width(numberColumn),
            )
            Text(
                text = claim.text,
                style = MafiaType.body,
                color = LocalMafiaColors.current.text,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
    }

    stage.emptyReason?.let { reason ->
        Text(
            text = reason,
            style = MafiaType.label,
            color = LocalMafiaColors.current.textDim,
            modifier = Modifier.padding(top = 4.dp),
        )
    }

    stage.emptyDetails.forEach { detail ->
        Text(
            text = detail,
            style = MafiaType.label,
            color = LocalMafiaColors.current.textInert,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

@Composable
private fun BoardSeatRow(
    player: PlayerState,
    catalog: RoleCatalog,
    numberColumn: Dp,
) {
    val role = player.roleId?.let(catalog::role)
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = player.seat.value.toString(),
            style = MafiaType.seatNumber,
            color = if (player.alive) LocalMafiaColors.current.text else LocalMafiaColors.current.textInert,
            modifier = Modifier.width(numberColumn),
        )
        // Третья и последняя поверхность со знаком роли (§5) — доска открыта только ведущему.
        // Слот занят всегда, даже когда роли нет: иначе строки без роли съезжают влево,
        // и колонка имён перестаёт быть колонкой.
        Box(modifier = Modifier.padding(start = SeatColumn.GAP).size(20.dp)) {
            role?.let { RoleGlyph(role = it) }
        }
        Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
            Text(
                text = player.name + (role?.let { " — ${it.name}" } ?: ""),
                style = MafiaType.body,
                color = if (player.alive) LocalMafiaColors.current.text else LocalMafiaColors.current.textInert,
            )
            if (!player.alive) {
                // **Не «мёртв».** Рода игрока доска не знает: он приходит из клуба, у гостя
                // его нет вовсе, а у старой записи он не спрошен (§8, `GenderedPhrase`).
                // Мужская форма «на всякий случай» соврала бы на первом же женском имени,
                // а «мёртв(а)» — это скобка вместо слова. Поэтому меняется не слово,
                // а конструкция: назывное «вне игры» рода не требует вовсе.
                Text(text = "вне игры", style = MafiaType.label, color = LocalMafiaColors.current.textInert)
            }
        }
    }
}

/**
 * Слот причины над кнопкой: одна строка `label` с её межстрочным.
 *
 * Закреплён, а не выведен из содержимого: пустой и занятый слот обязаны быть одной высоты,
 * иначе список над ними ездит на каждом шаге ночи (§7а, тот же довод, что у слотов шапки).
 */
private val REASON_SLOT = 20.dp

/**
 * Живых из всех — дробью, а не двумя числами в разных местах.
 *
 * Ведущий спрашивает «сколько чёрных осталось» и держит в уме второе число, чтобы понять,
 * много это или мало. Дробь отвечает целиком: «2 / 3» — потеряли одного, «1 / 3» — двоих.
 */
private fun aliveOf(players: List<PlayerState>): String =
    "${players.count { it.alive }} / ${players.size}"
