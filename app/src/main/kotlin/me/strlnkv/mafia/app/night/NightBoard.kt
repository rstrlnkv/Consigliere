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
import me.strlnkv.mafia.app.archive.ArchiveWords
import me.strlnkv.mafia.app.archive.archiveWords
import me.strlnkv.mafia.app.archive.voteDayPhase
import me.strlnkv.mafia.app.common.ChoicePill
import me.strlnkv.mafia.app.common.FactionHeadline
import me.strlnkv.mafia.app.common.factionWords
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
 * Доска. Название нарочно не «показать всех» — это имя приглашает поднять
 * телефон над столом, а доска, как и разбор, только для ведущего ([[what-the-room-decides#The board and the breakdown are for the host alone]]).
 *
 * **Доска — конвейер, а не список мест** ([[what-computes-what]]). Заявки стоят в том порядке, в каком
 * их посчитает `NightResolver`: блокировки, проверки, защита, выстрелы. Порядок не выдуман
 * здесь и не взят из макета — он читается из движка, и за расхождение отвечает тест
 * (`NightPipelineTest`). Это единственное место, где порядок разрешения виден человеку,
 * и он же заранее объясняет исход, который ведущий через минуту объявит вслух.
 *
 * Список мест с доски не ушёл — он переехал под конвейер и потерял заявки: одна заявка
 * стоит в приложении один раз, там, где сработает. Место отвечает на «кто он», стадия —
 * на «что этой ночью произойдёт».
 *
 * «Закончить ночь» здесь нет: доска — журнал, и ничто на ней не кончает ночь; её кончают с последнего
 * шага экрана ночи ([[what-the-room-decides#The board is a journal, and the night is ended from its last step]]).
 *
 * **Три сегмента макета 09** ([BoardTab]) — три разных вопроса к одной партии: что будет
 * этой ночью, чем кончился день, кто вообще за столом. Одним списком они лежали затем,
 * что список был короче вопроса; на столе в двенадцать мест «Все места» отодвигали
 * конвейер на полтора экрана вниз.
 *
 * **Доска — только журнал, и кнопки «Закончить ночь» на ней нет.** Вопрос владельца:
 * «зачем нам вообще на доске досрочно заканчивать ночь? это же просто журнал действий».
 * Довод принят — смотреть и фиксировать разные дела, и совмещать их в одном месте значит
 * заставлять ведущего открывать журнал ради действия, которое к журналу не относится.
 * Ночь заканчивают на мастере, где «Дальше» последним шагом становится «Закончить»:
 * доска остаётся необязательной, и это **−8 касаний за вечер**.
 *
 * **Высота — по содержимому** (`RisingSheet(hugContent = true)`). Тот же замер 428 × 932:
 * журнал кончался на 546 dp, а лист стоял в рост экрана, и 373 dp пустоты под последней
 * строкой ведущий читал как «дальше что-то есть, но не прогружается». Содержимого больше
 * потолка — лист упирается в потолок и прокручивается внутри себя.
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
    /**
     * Чего ждёт ночь, пока не сведена, — или `null`, когда ждать нечего. Доска этим
     * **не распоряжается**, а только докладывает: заканчивают ночь на мастере.
     */
    waitingFor: String?,
    modifier: Modifier = Modifier,
) {
    // Task 19, Stage 3, part A: resolved once here, where there is a composition, and handed
    // down to the plain functions this composable calls (`checkVerdict`, `boardStages`) — the
    // same shape `ArchiveActivity` already draws. Part B adds the board's own words (the
    // heading, the segment names, the seat list) to the same bundle.
    val words = nightWords()
    // The "Votes" segment borrows the day/vote phase from archive/ArchiveWords.kt (`ArchitectureTest.kt`:
    // a word lives where it was first written) — the same shape `ArchiveActivity` resolves for
    // `GameCardScreen`.
    val archiveWords = archiveWords()

    // **Поверхность и подъём — работа листа, а не доски** (`RisingSheet`): фон доходит
    // до нижнего края экрана, скругление верхних углов и движение снизу живут там же.
    // Доске остаётся её содержимое.
    //
    // Отступ снизу берёт на себя контент: фон листа уходит под жестовую полосу,
    // а строки под неё — нет.
    //
    // **Полосы «роли открыты» здесь больше нет.** Она стояла постоянным янтарным рядом
    // в 20 dp и была единственным намеренным нарушением бюджета света ([[light-colour-and-type#Light is the budget]]). Решение владельца:
    // убрать. Довод против неё сильнее довода за: доску открывают по нескольку раз за ночь,
    // и предупреждение, которое видно каждый раз, перестаёт предупреждать на третий —
    // а светить продолжает.
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = JOURNAL_TAIL + WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding()),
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
                    text = words.boardTitleTemplate.format(night),
                    style = MafiaType.question,
                    color = LocalMafiaColors.current.text,
                    modifier = Modifier.weight(1f),
                )
                // **Строка говорит и то, и другое — с тех пор как кнопка ушла на мастер.**
                //
                // Раньше «сколько осталось» стояло под мёртвой кнопкой, там же, где ведущий
                // на неё нажмёт, и печатать это дважды было бы двумя одинаковыми строками.
                // Кнопки на доске больше нет ([[what-the-room-decides#The board is a journal, and the night is ended from its last step]]), и `waitingFor` перестал печататься
                // вовсе: параметр приходил и пропадал молча. Найдено на телефоне —
                // журнал не отвечал на «а всё ли я ввёл».
                Text(
                    text = waitingFor ?: words.boardAllStepsDone,
                    style = MafiaType.micro,
                    color = LocalMafiaColors.current.textDim,
                )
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
            // ведущий обязан снова увидеть ночь. Доску открывают, чтобы глянуть и поправить записи,
            // а не чтобы вернуться туда, где смотрели прошлый раз.
            var tab by remember { mutableStateOf(BoardTab.NIGHT) }
            BoardSegment(selected = tab, onSelect = { tab = it }, words = words)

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
                    val factionWords = factionWords()
                    val verdicts = remember(state, draft, catalog, words, factionWords) {
                        NightResolver.resolve(state, catalog, draft.actions())
                            .checks
                            .associate { it.checkerSeat to checkVerdict(it.revealed, catalog, words, factionWords) }
                    }
                    val stages = boardStages(state.players, steps, draft, catalog, names, words, factionWords, verdicts)
                    val pipeline = stages.onPipeline()

                    LazyColumn(modifier = Modifier.weight(1f).padding(top = 16.dp)) {
                        itemsIndexed(pipeline, key = { _, stage -> stage.action.name + stage.title }) { index, stage ->
                            BoardStageItem(
                                stage = stage,
                                first = index == 0,
                                // Спина кончается на последней стадии конвейера: ниже неё
                                // блок под конвейером, а нитка, уходящая под него,
                                // обещала бы пятый расчёт, которого ночью нет.
                                last = index == pipeline.lastIndex,
                                numberColumn = numberColumn,
                                hasAside = stages.underPipeline() != null,
                            )
                        }

                        stages.underPipeline()?.let { aside ->
                            item(key = "aside") { BoardAsideStage(aside, numberColumn, words) }
                        }

                    }

                }

                BoardTab.VOTES -> BoardVotes(
                    events = events,
                    config = state.config,
                    names = names,
                    words = words,
                    archiveWords = archiveWords,
                    modifier = Modifier.padding(top = 16.dp),
                )

                // **Стол разложен по фракциям, а не по местам.** Вопрос, с которым сюда
                // приходят, — «кто он» и «сколько кого осталось», и оба отвечаются группой:
                // ведущий ищет чёрных, а не место номер семь. Порядок групп и пропуск пустых
                // — те же, что на настройке стола (`Faction.entries`, `FactionHeadline`):
                // второй порядок фракций в приложении разошёлся бы с первым молча.
                //
                // Место при этом остаётся на своём номере внутри группы: столбец номеров
                // общий на весь список, и глаз находит место цифрой, а не позицией.
                BoardTab.SEATS -> LazyColumn(modifier = Modifier.padding(top = 16.dp)) {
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
                            BoardSeatRow(player, catalog, numberColumn, words)
                        }
                    }

                    // Места без роли группы не имеют и стоят последними без заголовка.
                    // За ночь такого не бывает — роли розданы до неё, — но свёртка обязана
                    // пережить любую записанную историю, и молча терять место нельзя.
                    val roleless = byFaction[null].orEmpty()
                    if (roleless.isNotEmpty()) {
                        items(roleless, key = { it.seat.value }) { player ->
                            BoardSeatRow(player, catalog, numberColumn, words)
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
                                text = words.aliveFractionTemplate.format(aliveOf(state.players)),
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
internal enum class BoardTab {
    NIGHT,
    VOTES,
    SEATS;

    /** Resolved from [words] rather than held on the constant itself: an enum entry is built
     * before there is any composition to call `stringResource` from. */
    fun title(words: NightWords): String = when (this) {
        NIGHT -> words.boardTabNight
        VOTES -> words.boardTabVotes
        SEATS -> words.boardTabSeats
    }
}

/**
 * Ряд сегментов — пилюлями, как весь остальной выбор в приложении (`ChoicePill`), а не
 * залитой полосой макета: выбранный сегмент отмечен контуром и цветом текста, без заливки,
 * потому что выбор в `ChoicePill` не действие и сплошной светлой заливки не получает.
 *
 * **Переносится, а не обрезается.** Три подписи с полями пилюли просят 237 dp — это влезает
 * и в 320. При системном шрифте вдвое они просят 385 при 272 доступных, и `Row` в этом месте
 * не ужимает и не переносит, а рисует за краем молча (`BoardSegmentTest`).
 */
@Composable
private fun BoardSegment(selected: BoardTab, onSelect: (BoardTab) -> Unit, words: NightWords) {
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(BoardSegmentMetrics.GAP),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        BoardTab.entries.forEach { tab ->
            ChoicePill(text = tab.title(words), selected = tab == selected, onClick = { onSelect(tab) })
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
    words: NightWords,
    archiveWords: ArchiveWords,
    modifier: Modifier = Modifier,
) {
    // Тот же разбор дня, что печатает карточку партии годы спустя (`voteDayPhase`). Свою
    // вторую копию доска не заводит — разойдясь, они разойдутся молча.
    val days = remember(events, config, names, archiveWords) { events.mapNotNull { voteDayPhase(it, config, names, archiveWords) } }

    LazyColumn(modifier = modifier) {
        if (days.isEmpty()) {
            item(key = "no-votes-yet") {
                Text(
                    text = words.boardNoVotesYet,
                    style = MafiaType.label,
                    color = LocalMafiaColors.current.textDim,
                )
            }
        }

        itemsIndexed(days, key = { _, day -> day.title }) { index, day ->
            // **Последний день своего хвоста не несёт.** Двадцать dp под группой отделяют
            // её от следующей; под последней отделять нечего, и они складывались с хвостом
            // журнала в неровную пустоту: на «Голосах» под текстом оставалось 60 dp,
            // на «Ночи» и «Всех местах» — 40. Правило то же, по которому список не рисует
            // разделитель после последней строки.
            val tail = if (index == days.lastIndex) 0.dp else 20.dp
            Column(modifier = Modifier.fillMaxWidth().padding(bottom = tail)) {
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
 * и в ней написано почему ([[what-the-room-decides#An empty stage says why it is empty]]).
 */
@Composable
private fun BoardStageItem(
    stage: BoardStage,
    first: Boolean,
    last: Boolean,
    numberColumn: Dp,
    /** Стоит ли под конвейером блок. Если да, последнему звену хвост ещё нужен. */
    hasAside: Boolean,
) {
    SpineItem(
        filled = stage.filled,
        first = first,
        last = last,
        bottom = if (last && !hasAside) 0.dp else SpineTail,
    ) {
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
private fun BoardAsideStage(stage: BoardStage, numberColumn: Dp, words: NightWords) {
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
            text = words.boardAsideNote,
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
    words: NightWords,
) {
    val role = player.roleId?.let(catalog::role)
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = player.seat.value.toString(),
            style = MafiaType.seatNumber,
            color = if (player.alive) LocalMafiaColors.current.text else LocalMafiaColors.current.textInert,
            modifier = Modifier.width(numberColumn),
        )
        // Третья и последняя поверхность со знаком роли ([[signs-and-glyphs#Where a role sign may stand]]) — доска открыта только ведущему.
        // Слот занят всегда, даже когда роли нет: иначе строки без роли съезжают влево,
        // и колонка имён перестаёт быть колонкой.
        Box(modifier = Modifier.padding(start = SeatColumn.GAP).size(20.dp)) {
            role?.let { RoleGlyph(role = it) }
        }
        Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
            Text(
                // Same dash join a pipeline claim uses (`dashJoinTemplate`): a second copy here
                // would read as a second word for one name.
                text = role?.let { words.dashJoinTemplate.format(player.name, it.name) } ?: player.name,
                style = MafiaType.body,
                color = if (player.alive) LocalMafiaColors.current.text else LocalMafiaColors.current.textInert,
            )
            if (!player.alive) {
                // **Не «мёртв».** Рода игрока доска не знает: он приходит из клуба, у гостя
                // его нет вовсе, а у старой записи он не спрошен ([[how-the-words-are-chosen#A phrase that needs data the application may lack is rewritten]], `GenderedPhrase`).
                // Мужская форма «на всякий случай» соврала бы на первом же женском имени,
                // а «мёртв(а)» — это скобка вместо слова. Поэтому меняется не слово,
                // а конструкция: назывное «вне игры» рода не требует вовсе.
                // Same word the pipeline's idle stage uses (`words.outOfGame`), named once.
                Text(text = words.outOfGame, style = MafiaType.label, color = LocalMafiaColors.current.textInert)
            }
        }
    }
}

/**
 * Живых из всех — дробью, а не двумя числами в разных местах.
 *
 * Ведущий спрашивает «сколько чёрных осталось» и держит в уме второе число, чтобы понять,
 * много это или мало. Дробь отвечает целиком: «2 / 3» — потеряли одного, «1 / 3» — двоих.
 */
private fun aliveOf(players: List<PlayerState>): String =
    "${players.count { it.alive }} / ${players.size}"

/**
 * Воздух под последней строкой журнала.
 *
 * Лист прилёг по содержимому, и без хвоста последняя строка упирается в скруглённый край
 * прямо над жестовой полосой: читать её приходится из-под собственного пальца.
 *
 * **Тридцать два, а не шестнадцать.** Замечание владельца: «нужно увеличить отступ от
 * нижнего края экрана». Шестнадцать — зазор *между группами*, и внизу листа он читался
 * не полем, а недоездом: край скругляется, под ним сразу полоса системы, и строка
 * оказывалась зажата между двумя рисунками. Тридцать два — то же поле, что у экрана
 * по бокам, и лист им кончается так же, как начинается.
 *
 * Хвост теперь **один на все три сегмента**: группы внутри своих не добавляют. До этого
 * «Голоса» кончались на 60 dp пустоты, а «Ночь» и «Все места» — на 40, и разница читалась
 * как «список не доехал».
 */
private val JOURNAL_TAIL = 32.dp

/** Тот же воздух между звеньями, что у спины: journal зовёт его по имени, а не числом. */
private val SpineTail = 20.dp
