package me.strlnkv.mafia.app

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.SizeTransform
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import me.strlnkv.mafia.app.archive.ArchiveScreen
import me.strlnkv.mafia.app.archive.ArchiveViewModel
import me.strlnkv.mafia.app.archive.GameCard
import me.strlnkv.mafia.app.archive.GameCardScreen
import me.strlnkv.mafia.app.club.ClubScreen
import me.strlnkv.mafia.app.club.ClubViewModel
import me.strlnkv.mafia.app.common.GameScreenScale
import me.strlnkv.mafia.app.common.LocalIgnoreGameFontScale
import me.strlnkv.mafia.app.common.MafiaButton
import me.strlnkv.mafia.app.common.RisingSheet
import me.strlnkv.mafia.app.common.ScaledGameScreen
import me.strlnkv.mafia.app.common.ScreenMotion
import me.strlnkv.mafia.app.common.SeatNames
import me.strlnkv.mafia.app.common.gendersBySeat
import me.strlnkv.mafia.app.common.screenBrightnessFor
import me.strlnkv.mafia.app.common.screenMotion
import me.strlnkv.mafia.app.common.transitionFor
import me.strlnkv.mafia.app.common.AXIS_SHIFT
import me.strlnkv.mafia.app.deal.DealScreen
import me.strlnkv.mafia.app.deal.DealViewModel
import me.strlnkv.mafia.app.main.MainScreen
import me.strlnkv.mafia.app.main.MainViewModel
import me.strlnkv.mafia.app.night.NightBoard
import me.strlnkv.mafia.app.night.NightScreen
import me.strlnkv.mafia.app.night.NightSummaryScreen
import me.strlnkv.mafia.app.night.NightViewModel
import me.strlnkv.mafia.app.over.GameOverScreen
import me.strlnkv.mafia.app.roles.RoleEditorScreen
import me.strlnkv.mafia.app.roles.RoleEditorViewModel
import me.strlnkv.mafia.app.roles.RoleListScreen
import me.strlnkv.mafia.app.roles.roleCardCopyable
import me.strlnkv.mafia.app.settings.AboutScreen
import me.strlnkv.mafia.app.settings.AboutViewModel
import me.strlnkv.mafia.app.settings.SettingsScreen
import me.strlnkv.mafia.app.settings.SettingsViewModel
import me.strlnkv.mafia.app.setup.SeatingScreen
import me.strlnkv.mafia.app.setup.SeatingViewModel
import me.strlnkv.mafia.app.setup.TableSetupScreen
import me.strlnkv.mafia.app.setup.TableSetupViewModel
import me.strlnkv.mafia.app.stats.StatsScreen
import me.strlnkv.mafia.app.stats.StatsViewModel
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.LocalReduceMotion
import me.strlnkv.mafia.app.theme.MafiaSpring
import me.strlnkv.mafia.app.theme.motionSpec
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.app.vote.VoteScreen
import me.strlnkv.mafia.app.vote.VoteViewModel
import me.strlnkv.mafia.data.MafiaData
import me.strlnkv.mafia.engine.Game
import me.strlnkv.mafia.engine.GameEvent
import me.strlnkv.mafia.engine.NightAction
import me.strlnkv.mafia.engine.NightOutcome
import me.strlnkv.mafia.engine.Phase
import me.strlnkv.mafia.engine.WinState

/**
 * Навигация переживает пересоздание активности плоским списком строк — `Bundle` умеет хранить
 * список строк, а `AppState` с его `sealed` экранами не умеет.
 */
private val AppStateSaver: Saver<AppState, Any> = Saver(
    save = { it.saved() },
    restore = { saved ->
        @Suppress("UNCHECKED_CAST")
        restoredAppState(saved as List<String>)
    },
)

/**
 * Корень Compose-дерева и единственный владелец жизни текущей партии.
 *
 * `GameSession` живёт здесь, а не в `AppState`: `AppState` — чистый Kotlin без движка,
 * и намеренно не знает о сессии. Но `AppState.go(Screen.Main)` сам по себе ничего не
 * останавливает — ничто в `AppState` не мешает позвать его, пока партия ещё идёт, и тогда
 * `inGame` собьётся на `false`, а `GameSession` останется висеть без экрана, который её
 * читает. Поэтому уход на главный экран всегда идёт через [returnToMain]: она сначала
 * отпускает сессию и только потом переключает экран, и это единственное место, где
 * `Screen.Main` ставится с работающей партией на руках.
 */
@Composable
fun MafiaApp(data: MafiaData, debugRequest: DebugRequest? = null) {
    // **Пересоздание активности — штатное событие**, а не редкость: поворот телефона, смена
    // системного шрифта, возврат из фона после того, как система убрала процесс. С обычным
    // `remember` ведущий оказывался на главном экране посреди ночи, и всё, что он ввёл
    // в текущую ночь, пропадало вместе с моделью.
    //
    // Сохраняется **навигация**, а не партия: партия и так лежит в архиве списком событий,
    // и её восстанавливает `GameSession.restore` по своему `id`. Два места правды тут были
    // бы хуже одного забытого экрана.
    var appState by rememberSaveable(stateSaver = AppStateSaver) { mutableStateOf(AppState()) }
    var restoredGameId by rememberSaveable { mutableStateOf<String?>(null) }
    // Черновики, которые обязаны пережить пересоздание активности (`Drafts`): модели ниже
    // живут в `remember` и гибнут вместе с ней, а набранное ведущим — нет.
    var seatingDraft by rememberSaveable { mutableStateOf<List<String>?>(null) }
    var tableDraft by rememberSaveable { mutableStateOf<List<String>?>(null) }
    var dealDraft by rememberSaveable { mutableStateOf<List<String>?>(null) }
    var nightDraft by rememberSaveable { mutableStateOf<List<String>?>(null) }
    var voteDraft by rememberSaveable { mutableStateOf<List<String>?>(null) }
    var roleDraft by rememberSaveable { mutableStateOf<List<String>?>(null) }
    var session by remember { mutableStateOf<GameSession?>(null) }
    val scope = rememberCoroutineScope()
    val mainViewModel = remember { MainViewModel(data.archive) }
    // Клубу нужен архив: гости сегодняшнего вечера лежат в событиях сыгранных партий,
    // и другого места, где их имена вообще записаны, нет.
    val clubViewModel = remember { ClubViewModel(data.players, data.archive) }
    val archiveViewModel = remember { ArchiveViewModel(data.archive, data.players) }
    val roleEditorViewModel = remember { RoleEditorViewModel(data.customRoles) }
    val statsViewModel = remember { StatsViewModel(data.archive, data.players) }
    val settingsViewModel = remember { SettingsViewModel(data.settings) }
    val aboutViewModel = remember { AboutViewModel(data.customRoles) }
    // Настройки читаются на корне, а не только на своём экране: масштаб игровых экранов
    // задаётся отсюда, и спросить его надо до того, как игровой экран начнёт мериться.
    // `null` до первого значения с диска — строки, нарисованные умолчаниями и переставленные
    // через кадр, показали бы ведущему чужие ответы.
    val hostSettings by settingsViewModel.state.collectAsStateWithLifecycle(initialValue = null)
    val ignoreGameFontScale = hostSettings?.ignoreSystemFontScaleInGame == true
    // Разобранная карточка партии живёт до ухода с её экрана: перечитывать события
    // на каждом кадре незачем — партия в архиве уже не меняется.
    var gameCard by remember { mutableStateOf<GameCard?>(null) }
    // Каталог ролей не живёт в этой функции: он снимается с репозитория на выходе
    // с рассадки и дальше едет внутри `TableSetupViewModel` — в раздачу, в `Game`,
    // в `GameSession`. Держать его тут в `remember` значило бы, что роль, заведённая
    // редактором, доедет до стола не раньше перезапуска приложения — а самодельная роль,
    // поправленная посреди партии, ещё и переписала бы идущую партию под себя. Заново
    // заводимый экран не значит забытый стол: состав и переключатели приезжают из настроек —
    // их снимает `forNewTable` и кладёт обратно `rememberTable` в момент старта партии.
    // Число игроков приезжает не оттуда, а с рассадки: сохранённым оно только открывает
    // её (`SeatingViewModel.forNewTable`), а решает ведущий, посчитав пришедших.
    var tableSetupViewModel by remember { mutableStateOf<TableSetupViewModel?>(null) }
    // Клуб для рассадки — активные игроки, не полный список: отставленных сажать не из чего.
    val activeClubPlayers by data.players.observeActive().collectAsStateWithLifecycle(initialValue = emptyList())
    // Весь клуб целиком, вместе с отставленными, и по двум причинам сразу. Имена:
    // человек, ушедший из клуба после партии, в той партии всё равно сидел, и карточка
    // обязана назвать его именем, а не номером; отсюда же вторая форма имени (`SeatNames`).
    // Род: он нужен и отставленному по той же причине. Пустой список до первого значения
    // с диска — это «род не спрошен», то же состояние, что у гостя, и раскрытие с ним
    // честно справляется.
    val clubRoster by data.players.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    var seatingViewModel by remember { mutableStateOf<SeatingViewModel?>(null) }
    var dealViewModel by remember { mutableStateOf<DealViewModel?>(null) }
    var nightViewModel by remember { mutableStateOf<NightViewModel?>(null) }
    var voteViewModel by remember { mutableStateOf<VoteViewModel?>(null) }
    var boardOpen by remember { mutableStateOf(false) }
    // Итог последней сведённой ночи — держится тут, а не в NightViewModel, потому что
    // разбор смотрит партию уже после commit, когда мастер этой ночи мог быть отброшен
    // (следующая ночь заведёт свой NightViewModel). `actions` — черновик на момент commit:
    // блокировки и защита голосования в NightOutcome несут только цель, без автора,
    // а разбору нужен и он (см. NightSummaryScreen).
    var nightDebrief by remember { mutableStateOf<NightDebrief?>(null) }
    val activity = LocalActivity.current
    // Один ход за раз. Второе касание «Дальше», пришедшее, пока первое ждёт запись в базу,
    // раньше доходило до движка и падало в нём «голосование возможно только днём» —
    // приложение закрывалось посреди партии (AUDIT 1.4).
    var busy by remember { mutableStateOf(false) }
    // Отдача на записанный ход и на отвергнутый — системными типами (MOTION_SPEC A14).
    val haptics = LocalHapticFeedback.current
    // Отказ или сбой записи — строка внизу экрана, а не падение (AUDIT 1.5).
    var moveError by remember { mutableStateOf<String?>(null) }
    // Имена стола собираются один раз на партию: рассадка внутри партии не меняется,
    // а клуб между кадрами меняется редко.
    val seatNames = remember(session, clubRoster) {
        session?.let { SeatNames.of(it.seats, clubRoster) } ?: SeatNames.NONE
    }

    fun returnToMain() {
        session = null
        appState = appState.go(Screen.Main)
    }

    /**
     * Ход партии: один за раз и с ответом на отказ.
     *
     * Пока ход ждёт записи в базу, второй не начинается — иначе второе касание доходило
     * до движка, который ход уже применил, и падало в нём. Отказ фасада и сбой записи
     * (`GameSession.record` откатывает ход и перебрасывает) показываются строкой внизу,
     * а не роняют приложение: у ведущего за столом десять человек, и «повтори» лучше
     * чёрного экрана. Отмена корутины — не ошибка и не глушится.
     */
    fun move(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                haptics.performHapticFeedback(HapticFeedbackType.Reject)
                moveError = when (failure) {
                    is IllegalArgumentException, is IllegalStateException -> "Ход отвергнут: ${failure.message}"
                    else -> "Ход не записан: ${failure.message ?: failure::class.simpleName}"
                }
            } finally {
                busy = false
            }
        }
    }

    /**
     * Открыть справочный экран, **когда его снимок уже прочитан**.
     *
     * Клуб, архив, статистика и роли начинают с пустого состояния и читают базу снимком
     * в `LaunchedEffect` уже внутри экрана. При первом заходе снимок приходит через
     * несколько кадров после начала перехода: экран приезжает одной шапкой, а список
     * проявляется посреди движения, будто въезжает сам. При втором заходе модель ещё держит
     * прошлый снимок, и тот же экран приезжает целиком. Два разных зрелища на одну дверь —
     * дефект, а не движение, и виден он ровно один раз на запуск, отчего долго сходил
     * за «шрифту нужно время».
     *
     * Чтение поэтому стоит **до** смены экрана: переход начинается, когда содержимое уже
     * есть, и первый кадр нового экрана не отличается от последнего. Повторный снимок внутри
     * экрана остаётся — он отвечает за возврат из формы и ничего не перерисовывает, когда
     * данные те же.
     *
     * `origin` — экран, с которого зовут: второе касание, пришедшее, пока читается первое,
     * не должно положить тот же экран в стек дважды.
     */
    fun openLoaded(target: Screen, load: suspend () -> Unit) {
        val origin = appState.screen
        scope.launch {
            load()
            if (appState.screen == origin) appState = appState.go(target)
        }
    }

    /**
     * Куда идёт партия, дошедшая до дня: на голосование или сразу в следующую ночь.
     *
     * Развилка одна и та же после разбора ночи, после «продолжить партию», остановленную
     * днём, и сразу после раздачи на столе с ночью знакомства (`starting`), поэтому живёт
     * в одном месте. `starting` меняет только то, как ставится экран: партия, начинающаяся
     * с дня, закрывает дорогу назад тем же `startGame`, что и партия, начинающаяся с ночи.
     *
     * День без голосования — не пустой экран голосования, а `endDay()`: в архиве
     * «не голосовали» обязано отличаться от «голосовали и никого не увели», и
     * `Game.commitVote` в первый день с `firstDayNoVote` просто откажется.
     */
    suspend fun openDay(s: GameSession, starting: Boolean = false) {
        val current = s.state.value
        val day = (current.phase as? Phase.Day)?.n
        if (day != null && !(day == 1 && current.config.firstDayNoVote)) {
            voteViewModel = VoteViewModel(s).also { vm ->
                val saved = voteDraft?.let(Drafts::decodeVote)
                if (saved != null && saved.gameId == s.id && saved.day == vm.day) {
                    vm.restore(saved.rounds, saved.current, saved.raiseAllAnswer, saved.skipVoters)
                }
            }
            appState = if (starting) appState.startGame(Screen.Vote) else appState.go(Screen.Vote)
        } else {
            s.endDay()
            nightViewModel = NightViewModel(s)
            voteViewModel = null
            boardOpen = false
            appState = if (starting) appState.startGame() else appState.go(Screen.Night)
        }
    }

    /**
     * Партия, поднятая из архива, открывается одинаково с обоих экранов: с главного
     * продолжают самую свежую незакрытую, из архива — любую. Разные ветки здесь означали бы
     * два разных способа войти в одну и ту же партию, расходящиеся молча.
     *
     * Мастер ночи строится, только если партия правда стоит ночью; остановленная днём
     * уходит на голосование через ту же развилку, что и после разбора ночи.
     */
    suspend fun openRestored(restored: GameSession, atDebrief: Boolean = false) {
        session = restored
        restoredGameId = restored.id
        val phase = restored.state.value.phase
        voteViewModel = null
        boardOpen = false
        val last = restored.events.lastOrNull()
        if (atDebrief && phase is Phase.Day && last is GameEvent.NightResolved) {
            // Разбор ночи переживает пересоздание сам: исход лежит последним событием ленты,
            // и экран уже стоит на разборе (AUDIT 2.5).
            nightViewModel = null
            nightDebrief = NightDebrief(last.night, last.outcome, last.actions)
            return
        }
        nightViewModel = if (phase is Phase.Night) {
            NightViewModel(restored).also { vm ->
                val saved = nightDraft?.let(Drafts::decodeNight)
                if (saved != null && saved.gameId == restored.id && saved.night == vm.night) {
                    vm.restore(saved.actions, saved.stepIndex, saved.actorIndex)
                }
            }
        } else {
            null
        }
        appState = appState.startGame()
        if (phase is Phase.Day) openDay(restored)
    }

    /**
     * Собрать заново модели рассадки, стола и раздачи после пересоздания активности — из
     * черновиков `Drafts`, насколько они есть. Чего нет, то отступает на шаг назад: стол без
     * черновика возвращает на рассадку, раздача без черновика — на стол. Раньше любой из трёх
     * экранов после пересоздания падал на `checkNotNull` (AUDIT 1.3).
     */
    suspend fun rebuildSetup(upTo: Screen) {
        val seating = seatingViewModel
            ?: seatingDraft?.let(Drafts::decodeSeating)?.let { SeatingViewModel(it) }
            ?: SeatingViewModel.forNewTable(data.settings)
        seatingViewModel = seating
        if (upTo == Screen.Seating) return

        val table = tableSetupViewModel ?: tableDraft?.let(Drafts::decodeTable)?.let { saved ->
            TableSetupViewModel.forNewTable(data.customRoles, data.settings, playerCount = seating.state.slots.size)
                .also { it.restore(saved) }
        }
        if (table == null) {
            appState = AppState(screen = Screen.Seating, backStack = listOf(Screen.Main))
            return
        }
        tableSetupViewModel = table
        if (upTo == Screen.TableSetup) return

        val deal = dealViewModel ?: dealDraft?.let(Drafts::decodeDeal)?.let { saved ->
            DealViewModel(
                seats = seating.seats(),
                names = SeatNames.of(seating.seats(), clubRoster),
                config = table.tableConfig(),
                catalog = table.catalog,
                mode = table.state.dealMode,
            ).also { it.restore(saved.questionIndex, saved.currentSeatIndex, saved.manual, saved.app, saved.shown) }
        }
        if (deal == null) {
            appState = AppState(screen = Screen.TableSetup, backStack = listOf(Screen.Main, Screen.Seating))
            return
        }
        dealViewModel = deal
    }

    /**
     * Открыть экран по просьбе отладки (`DebugRequest`), с теми же снимками и моделями, что
     * и в живом проходе: справочные экраны читают базу до показа, рассадка заполняется
     * клубом, стол и раздача собираются как после «Дальше», игровые экраны поднимают
     * партию из архива тем же `openRestored`.
     */
    suspend fun openForDebug(request: DebugRequest) {
        suspend fun randomSeating(): SeatingViewModel {
            val club = data.players.observeActive().first()
            val seating = SeatingViewModel.forNewTable(data.settings)
            seating.fillFromClub(club)
            seating.state.slots.forEachIndexed { index, slot ->
                if (!slot.isSeated) seating.assignGuest(index, "Гость ${index + 1}")
            }
            return seating
        }
        suspend fun randomTable(seating: SeatingViewModel): TableSetupViewModel =
            TableSetupViewModel.forNewTable(data.customRoles, data.settings, playerCount = seating.state.slots.size)

        when (request.screen) {
            Screen.Main -> Unit
            Screen.Club -> { clubViewModel.refresh(); appState = AppState(Screen.Club, listOf(Screen.Main)) }
            Screen.Roles -> { roleEditorViewModel.refresh(); appState = AppState(Screen.Roles, listOf(Screen.Main)) }
            Screen.RoleEditor -> {
                roleEditorViewModel.refresh()
                roleEditorViewModel.create()
                appState = AppState(Screen.RoleEditor, listOf(Screen.Main, Screen.Roles))
            }
            Screen.Archive -> { archiveViewModel.refresh(); appState = AppState(Screen.Archive, listOf(Screen.Main)) }
            Screen.GameCard -> {
                archiveViewModel.refresh()
                val entry = archiveViewModel.state.value.evenings.flatMap { it.games }.firstOrNull { it.openable }
                gameCard = entry?.let { archiveViewModel.open(it, clubRoster) }
                appState = AppState(Screen.GameCard, listOf(Screen.Main, Screen.Archive))
            }
            Screen.Stats -> { statsViewModel.refresh(); appState = AppState(Screen.Stats, listOf(Screen.Main)) }
            Screen.Settings -> appState = AppState(Screen.Settings, listOf(Screen.Main))
            Screen.About -> { aboutViewModel.refresh(); appState = AppState(Screen.About, listOf(Screen.Main, Screen.Settings)) }
            Screen.Seating -> {
                seatingViewModel = randomSeating()
                appState = AppState(Screen.Seating, listOf(Screen.Main))
            }
            Screen.TableSetup -> {
                val seating = randomSeating()
                seatingViewModel = seating
                tableSetupViewModel = randomTable(seating)
                appState = AppState(Screen.TableSetup, listOf(Screen.Main, Screen.Seating))
            }
            Screen.Dealing -> {
                val seating = randomSeating()
                val table = randomTable(seating)
                seatingViewModel = seating
                tableSetupViewModel = table
                dealViewModel = DealViewModel(
                    seats = seating.seats(),
                    names = SeatNames.of(seating.seats(), clubRoster),
                    config = table.tableConfig(),
                    catalog = table.catalog,
                    mode = table.state.dealMode,
                )
                appState = AppState(Screen.Dealing, listOf(Screen.Main, Screen.Seating, Screen.TableSetup))
            }
            Screen.Night, Screen.NightSummary, Screen.Vote -> {
                val restored = request.gameId?.let { GameSession.restore(it, data.archive) } ?: return
                appState = AppState(request.screen, emptyList(), inGame = true)
                openRestored(restored, atDebrief = request.screen == Screen.NightSummary)
            }
            Screen.GameOver -> {
                val restored = request.gameId?.let { GameSession.restore(it, data.archive) } ?: return
                session = restored
                appState = appState.finishGame()
            }
        }
    }

    // Партию поднимают обратно **один раз** и только если навигация говорит, что она шла:
    // ключ эффекта — сам идентификатор, и повторный проход по той же партии его не запустит.
    LaunchedEffect(restoredGameId) {
        val id = restoredGameId
        // Экран итога из этого исключён: партия там уже закрыта, поднимать её значит
        // открыть мастер ночи на фазе `Finished` — то есть на экране, у которого
        // для этой фазы нет ни одного действия.
        if (id != null && session == null && appState.inGame && appState.screen != Screen.GameOver) {
            try {
                val restored = GameSession.restore(id, data.archive)
                if (restored == null) {
                    moveError = "Партии больше нет в архиве"
                    returnToMain()
                } else {
                    openRestored(restored, atDebrief = appState.screen == Screen.NightSummary)
                }
            } catch (broken: IllegalArgumentException) {
                // Запись новее сборки или испорчена. `MainViewModel.resume` это ловит, а этот
                // путь ронял приложение при каждом открытии из недавних (AUDIT 1.5).
                moveError = "Партию не удалось открыть: ${broken.message}"
                returnToMain()
            }
        }
    }

    // Отладка просит открыть экран или партию: только debug-сборка, только при запуске.
    LaunchedEffect(debugRequest) {
        if (debugRequest != null) openForDebug(debugRequest)
    }

    // §9б: «системная кнопка „назад" внутри партии закрывает лист или доску, и больше
    // не делает ничего». Листы голосования это соблюдали своими обработчиками, доска — нет:
    // она живёт не экраном, а флагом, и общий обработчик при `inGame` молчал. Закрыть её
    // можно было только словом в шапке — а заходят туда каждую ночь, за «Закончить ночь».
    BackHandler(enabled = boardOpen) { boardOpen = false }

    // Обработчик стоит только там, где «назад» есть куда вести. На главном экране с пустым
    // стеком его нет вовсе: Android 16 включает предиктивный «назад» по умолчанию, а любой
    // зарегистрированный колбэк глушит системную анимацию back-to-home (AUDIT 2.11).
    // Внутри партии обработчик остаётся и молчит — §9б.
    BackHandler(enabled = !boardOpen && appState.inGame) {
        appState = appState.back()
    }

    // Жест «назад» на справочных экранах ведёт уходящий экран за пальцем: тот же сдвиг по
    // оси и то же гашение, что у перехода назад, только под пальцем (MOTION_SPEC A2).
    // Отпустили — экран доезжает и уходит, отменили — возвращается пружиной. Кнопка без
    // жеста уходит сразу, без доводки. Внутри партии обработчик выше глушит жест (§9б),
    // на главном с пустым стеком его отдают системе — и она играет свой back-to-home.
    var backGesture by remember { mutableStateOf<Screen?>(null) }
    val backProgress = remember { Animatable(0f) }
    val backSpec = motionSpec<Float>(MafiaSpring.DEFAULT_SPATIAL)
    PredictiveBackHandler(enabled = !boardOpen && !appState.inGame && appState.backStack.isNotEmpty()) { events ->
        backGesture = appState.screen
        var moved = false
        try {
            events.collect { event ->
                moved = true
                backProgress.snapTo(event.progress)
            }
            if (moved) backProgress.animateTo(1f, backSpec)
            appState = appState.back()
            // Уходящий экран держится погашенным, пока `AnimatedContent` доводит вход предыдущего.
            if (moved) delay(BACK_SETTLE_MS)
            backGesture = null
            backProgress.snapTo(0f)
        } catch (cancelled: CancellationException) {
            backProgress.animateTo(0f, backSpec)
            backGesture = null
        }
    }

    // «Назад» с главного экрана — системное действие: закрыть Activity, а не перерисовать
    // пустой экран. AppState сам этого не делает — leaving тут только флаг, а не команда.
    LaunchedEffect(appState.leaving) {
        if (appState.leaving) activity?.finish()
    }

    // Свет гасят не «когда началась партия», а там же, где стоит кроссфейд (§9б): на раздаче
    // `inGame` ещё false, а карточки роли показывают уже в темноте. Предикат один на оба —
    // `Screen.dimmed`, см. `screenBrightnessFor`.
    //
    // Яркость окна живёт здесь, а не в `MainActivity`: окно у Activity, а экран знает только
    // это дерево. Ключ эффекта — само применяемое число, поэтому лишних записей в окно нет,
    // а `-1` возвращает системную яркость на выходе из партии и вместе с уходом приложения
    // в фон: переопределение живёт ровно столько, сколько живёт окно.
    val screenBrightness = screenBrightnessFor(appState.screen, hostSettings)
    LaunchedEffect(activity, screenBrightness) {
        val window = activity?.window ?: return@LaunchedEffect
        window.attributes = window.attributes.also { it.screenBrightness = screenBrightness }
    }

    // Переключатель раздаётся деревом, а не параметром: 11b и 11c — всплывающие листы
    // внутри голосования, и протаскивать флаг через два уровня частных composable значило бы
    // завести два места, где его можно забыть (и где его уже забыли однажды).
    CompositionLocalProvider(LocalIgnoreGameFontScale provides ignoreGameFontScale) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        // Начиная с API 35 система сама рисует контент под строкой состояния и жестовой
        // полосой — таргет compileSdk/targetSdk 37 включает это без спроса. Без явного
        // отступа заголовок верхнего экрана оказывается буквально под часами.
        Box(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
                val turnOffGameFontScale = { scope.launch { settingsViewModel.setIgnoreSystemFontScaleInGame(true) } }

                // Движение между экранами считает `screenMotion` по паре состояний, а не
                // по паре экранов: направление живёт в глубине стека возврата. Обновление
                // стоит прямо в композиции, без эффекта — `remember(ключ)` рядом с эффектом
                // на другом ключе уже дважды давал в этом приложении несравнимые симптомы:
                // зависание голосования и утечку роли после сворачивания.
                var shownState by remember { mutableStateOf(appState) }
                var motion by remember { mutableStateOf(ScreenMotion.FORWARD) }
                if (shownState.screen != appState.screen) {
                    motion = screenMotion(shownState, appState)
                    shownState = appState
                }

                val density = LocalDensity.current
                val reduced = LocalReduceMotion.current
                val backShiftPx = with(density) { AXIS_SHIFT.toPx() }
                AnimatedContent(
                    targetState = appState.screen,
                    transitionSpec = { transitionFor(motion, density, reduced).using(SizeTransform(clip = false)) },
                    label = "экран",
                ) { currentScreen ->
                Box(
                    modifier = Modifier.fillMaxSize().graphicsLayer {
                        // Только экран под пальцем; после `back()` он же — уходящий, и
                        // держится погашенным, пока не уйдёт (см. `PredictiveBackHandler`).
                        if (backGesture == currentScreen) {
                            val p = backProgress.value
                            translationX = backShiftPx * p
                            alpha = 1f - p
                        }
                    },
                ) {
                when (currentScreen) {
                Screen.Main -> {
                    val uiState by mainViewModel.state.collectAsStateWithLifecycle()
                    LaunchedEffect(Unit) { mainViewModel.refresh() }

                    MainScreen(
                        state = uiState,
                        onContinue = {
                            scope.launch {
                                mainViewModel.resume()?.let { openRestored(it) }
                            }
                        },
                        // Новая партия начинается с людей: сперва рассадка — кто пришёл, —
                        // и уже с неё состав стола (`Screen.Seating` → `Screen.TableSetup`).
                        // Каталог ролей на этом шаге не нужен и потому не снимается: стол
                        // собирается тем каталогом, который есть у ведущего в момент, когда
                        // он до стола дошёл.
                        onNewGame = {
                            scope.launch {
                                seatingViewModel = SeatingViewModel.forNewTable(data.settings)
                                appState = appState.go(Screen.Seating)
                            }
                        },
                        onClub = { openLoaded(Screen.Club, clubViewModel::refresh) },
                        onArchive = { openLoaded(Screen.Archive, archiveViewModel::refresh) },
                        onStats = { openLoaded(Screen.Stats, statsViewModel::refresh) },
                        onRoles = { openLoaded(Screen.Roles, roleEditorViewModel::refresh) },
                        onSettings = { appState = appState.go(Screen.Settings) },
                    )
                }

                Screen.Settings -> {
                    SettingsScreen(
                        onBack = { appState = appState.back() },
                        settings = hostSettings,
                        onKeepScreenOnChange = { on -> scope.launch { settingsViewModel.setKeepScreenOn(on) } },
                        onGameBrightnessChange = { value ->
                            scope.launch { settingsViewModel.setGameBrightness(value) }
                        },
                        onIgnoreSystemFontScaleChange = { on ->
                            scope.launch { settingsViewModel.setIgnoreSystemFontScaleInGame(on) }
                        },
                        onDealModeChange = { mode -> scope.launch { settingsViewModel.setDealMode(mode) } },
                        onSpeechSecondsChange = { s -> scope.launch { settingsViewModel.setSpeechSeconds(s) } },
                        onAbout = { openLoaded(Screen.About, aboutViewModel::refresh) },
                        onDebug = DebugDoor.entry?.let { entry -> { activity?.let(entry::open) } },
                    )
                }

                Screen.About -> {
                    val roles by aboutViewModel.roles.collectAsStateWithLifecycle()
                    // Снимок на открытие: каталог меняется в редакторе ролей, а сюда
                    // возвращаются через этот же экран, то есть заново.
                    LaunchedEffect(Unit) { aboutViewModel.refresh() }

                    AboutScreen(roles = roles, onBack = { appState = appState.back() })
                }

                Screen.Archive -> {
                    val archiveState by archiveViewModel.state.collectAsStateWithLifecycle()
                    LaunchedEffect(Unit) { archiveViewModel.refresh() }

                    ArchiveScreen(
                        onBack = { appState = appState.back() },
                        state = archiveState,
                        // Дыра закрывается здесь: продолжить можно любую незакрытую партию,
                        // а не только ту одну, которую видит главный экран.
                        onResume = { id ->
                            scope.launch {
                                archiveViewModel.resume(id)?.let { openRestored(it) }
                            }
                        },
                        // Карточка открывается и у незакрытой партии: разобрать можно и то,
                        // что успело случиться.
                        onOpen = { entry ->
                            scope.launch {
                                archiveViewModel.open(entry, clubRoster)?.let {
                                    gameCard = it
                                    appState = appState.go(Screen.GameCard)
                                }
                            }
                        },
                        // Спросили на экране — здесь уже только исполнение. Идущая сессия
                        // ничего про это не знает и знать не должна: удаляют из архива,
                        // а не из партии, и удалённая незакрытая просто перестаёт быть
                        // той, которую предлагает «Продолжить» (`GameArchive.unfinished`).
                        onDelete = { entry -> scope.launch { archiveViewModel.delete(entry) } },
                    )
                }

                Screen.Stats -> {
                    val statsState by statsViewModel.state.collectAsStateWithLifecycle()
                    // Снимок на открытие, а не подписка: свод по всем партиям — работа
                    // не на каждый кадр, и живая партия пишет в архив после каждого хода.
                    LaunchedEffect(Unit) { statsViewModel.refresh() }

                    StatsScreen(onBack = { appState = appState.back() }, state = statsState)
                }

                Screen.GameCard -> {
                    val card = gameCard
                    if (card == null) {
                        // Карточка живёт в памяти и пересоздания не переживает: назад в архив,
                        // а не заглушка «экран впереди» (AUDIT 2.6).
                        LaunchedEffect(Unit) { appState = appState.back() }
                    } else {
                        GameCardScreen(card = card, onBack = { appState = appState.back() })
                    }
                }

                Screen.Club -> {
                    val clubState by clubViewModel.state.collectAsStateWithLifecycle()
                    LaunchedEffect(Unit) { clubViewModel.refresh() }

                    ClubScreen(
                        onBack = { appState = appState.back() },
                        state = clubState,
                        onAdd = { draft -> scope.launch { clubViewModel.add(draft) } },
                        onEdit = { id, draft -> scope.launch { clubViewModel.edit(id, draft) } },
                        onRetire = { id -> scope.launch { clubViewModel.retire(id) } },
                        onUnretire = { id -> scope.launch { clubViewModel.unretire(id) } },
                        onDelete = { id -> scope.launch { clubViewModel.delete(id) } },
                        onAdmit = { name -> scope.launch { clubViewModel.admit(name) } },
                    )
                }

                Screen.Roles -> {
                    // Список перечитывается при каждом заходе, в том числе при возврате
                    // из формы: сохранённая роль обязана быть видна сразу.
                    LaunchedEffect(Unit) { roleEditorViewModel.refresh() }

                    RoleListScreen(
                        onBack = { appState = appState.back() },
                        state = roleEditorViewModel.state,
                        onCreate = {
                            roleEditorViewModel.create()
                            appState = appState.go(Screen.RoleEditor)
                        },
                        onEdit = { role ->
                            roleEditorViewModel.edit(role)
                            appState = appState.go(Screen.RoleEditor)
                        },
                        onDelete = { role -> scope.launch { roleEditorViewModel.delete(role) } },
                        onRevert = { role -> scope.launch { roleEditorViewModel.revert(role) } },
                    )
                }

                Screen.RoleEditor -> {
                    val editing = roleEditorViewModel.draft
                    if (editing == null) {
                        // Форма поднимается из черновика после пересоздания активности; без
                        // черновика — назад к списку, а не заглушка (AUDIT 2.6, 2.10).
                        LaunchedEffect(Unit) {
                            val saved = roleDraft?.let(Drafts::decodeRoleDraft)
                            if (saved != null) {
                                roleEditorViewModel.refresh()
                                roleEditorViewModel.restoreDraft(saved)
                            } else {
                                appState = appState.back()
                            }
                        }
                    } else {
                        LaunchedEffect(editing) { roleDraft = Drafts.encodeRoleDraft(editing) }
                        RoleEditorScreen(
                            onBack = { appState = appState.back() },
                            draft = editing,
                            error = roleEditorViewModel.state.error,
                            // Соседи по пробуждению считаются по всему, что уже есть:
                            // встроенная роль и своя стоят в одной очереди.
                            roles = roleEditorViewModel.state.builtIn + roleEditorViewModel.state.custom,
                            onChange = roleEditorViewModel::change,
                            // Отказ оставляет форму открытой: ведущий заполнял её руками,
                            // и терять эту работу ради сообщения об ошибке нельзя.
                            onSave = {
                                scope.launch {
                                    if (roleEditorViewModel.save()) {
                                        roleEditorViewModel.refresh()
                                        roleDraft = null
                                        appState = appState.back()
                                    }
                                }
                            },
                            onCancel = {
                                roleEditorViewModel.dismiss()
                                roleDraft = null
                                appState = appState.back()
                            },
                            onDuplicate = if (roleCardCopyable(editing)) {
                                { roleEditorViewModel.duplicate(editing.toRole()) }
                            } else {
                                null
                            },
                        )
                    }
                }

                Screen.Seating -> {
                    val seatingVm = seatingViewModel ?: run {
                        // Пересоздание активности: модель погибла, черновик лежит в сохранённом состоянии.
                        LaunchedEffect(Unit) { rebuildSetup(Screen.Seating) }
                        return@AnimatedContent
                    }
                    LaunchedEffect(seatingVm) {
                        snapshotFlow { seatingVm.state }.collect { seatingDraft = Drafts.encodeSeating(it) }
                    }
                    SeatingScreen(
                        onBack = { appState = appState.back() },
                        state = seatingVm.state,
                        clubPlayers = activeClubPlayers,
                        onAssignClubPlayer = seatingVm::assignClubPlayer,
                        onAssignGuest = seatingVm::assignGuest,
                        onAssignNickname = seatingVm::setNickname,
                        onFillFromClub = { seatingVm.fillFromClub(activeClubPlayers) },
                        onMove = seatingVm::move,
                        onSwap = seatingVm::swap,
                        onViewChange = seatingVm::setView,
                        onShapeChange = seatingVm::setShape,
                        onAddSeat = seatingVm::addSeat,
                        onRemoveSeat = seatingVm::removeSeat,
                        // Каталог ролей снимается здесь — на выходе с рассадки, когда стало
                        // известно, на скольких человек собирать стол. Число игроков едет
                        // с рассадки в настройку стола и дальше в `RosterSuggester`
                        // и `RosterValidator`: состав ролей теперь считается на пришедших,
                        // а не пришедшие подгоняются под заранее названное число.
                        //
                        // Стол пересобирается **только если число мест изменилось**. Ведущий
                        // ходит сюда и обратно: правит состав, вспоминает, что Лену зовут
                        // Еленой, возвращается на рассадку и идёт вперёд снова. Пересобирать
                        // стол на каждый такой заход значило бы стирать его правки всякий раз,
                        // когда он поправил букву в имени. А вот с изменившимся числом мест
                        // прежний состав всё равно не играется, и подсказка на новое число
                        // честнее его же остатков.
                        onNext = {
                            scope.launch {
                                val seats = seatingVm.state.slots.size
                                if (tableSetupViewModel?.state?.playerCount != seats) {
                                    tableSetupViewModel = TableSetupViewModel.forNewTable(
                                        data.customRoles,
                                        data.settings,
                                        playerCount = seats,
                                    )
                                }
                                appState = appState.go(Screen.TableSetup)
                            }
                        },
                    )
                }

                Screen.TableSetup -> {
                    val setupVm = tableSetupViewModel
                    val seatingVm = seatingViewModel
                    if (setupVm == null || seatingVm == null) {
                        LaunchedEffect(Unit) { rebuildSetup(Screen.TableSetup) }
                        return@AnimatedContent
                    }
                    LaunchedEffect(setupVm) {
                        snapshotFlow { setupVm.state }.collect { tableDraft = Drafts.encodeTable(it) }
                    }
                    TableSetupScreen(
                        onBack = { appState = appState.back() },
                        state = setupVm.state,
                        catalog = setupVm.catalog,
                        onCountChange = setupVm::setCount,
                        onResetToSuggestion = setupVm::resetToSuggestion,
                        onDealModeChange = setupVm::setDealMode,
                        onFirstNightIsIntroChange = setupVm::setFirstNightIsIntro,
                        onFirstDayNoVoteChange = setupVm::setFirstDayNoVote,
                        onRaiseAllOnTieChange = setupVm::setRaiseAllOnTie,
                        onSkipVoteOnMajorityChange = setupVm::setSkipVoteOnMajority,
                        onFactionMayShootItsOwnChange = setupVm::setFactionMayShootItsOwn,
                        onFoulLimitChange = setupVm::setFoulLimit,
                        onNext = {
                            dealViewModel = DealViewModel(
                                seats = seatingVm.seats(),
                                names = SeatNames.of(seatingVm.seats(), clubRoster),
                                config = setupVm.tableConfig(),
                                catalog = setupVm.catalog,
                                mode = setupVm.state.dealMode,
                            )
                            appState = appState.go(Screen.Dealing)
                        },
                    )
                }

                Screen.Dealing -> {
                    val dealVm = dealViewModel
                    val seatingVm = seatingViewModel
                    // Тот же каталог, которым собран стол: роли уже разложены по местам,
                    // и перечитывать библиотеку на этом шаге нечего.
                    val setupVm = tableSetupViewModel
                    if (dealVm == null || seatingVm == null || setupVm == null) {
                        LaunchedEffect(Unit) { rebuildSetup(Screen.Dealing) }
                        return@AnimatedContent
                    }
                    LaunchedEffect(dealVm) {
                        snapshotFlow { dealVm.state }.collect { dealDraft = Drafts.encodeDeal(it) }
                    }

                    GameScreenScale(ScaledGameScreen.DEALING) {
                    DealScreen(
                        state = dealVm.state,
                        catalog = setupVm.catalog,
                        onMarkSeat = dealVm::markSeat,
                        onNextRole = dealVm::nextRole,
                        onPreviousRole = dealVm::previousRole,
                        onMarkShown = dealVm::markShown,
                        onAdvance = dealVm::advance,
                        onFinish = {
                            move {
                                val bySeat = dealVm.finish()
                                val id = UUID.randomUUID().toString()
                                val game = Game(setupVm.catalog)
                                val config = setupVm.tableConfig()
                                game.start(
                                    config,
                                    seatingVm.seats(),
                                    setupVm.state.roster.keys.map(setupVm.catalog::role),
                                )
                                game.assignRoles(bySeat)
                                // Стол и роли уезжают в архив **одной записью** вместе с заведением
                                // партии, до первой ночи: «продолжить партию» после убитого приложения
                                // посреди раздачи возвращает ведущего туда, где он был. Две записи
                                // подряд оставляли щель, в которой падение давало строку без событий —
                                // нечитаемую и неудаляемую (AUDIT 3.13).
                                data.archive.create(id, startedAt = System.currentTimeMillis(), game = game)
                                // Стол запоминается ровно здесь — партия уже началась и уже
                                // записана. Раньше, на «Дальше» из настройки, запоминался бы и
                                // стол, брошенный на рассадке; позже — не запомнился бы вовсе
                                // тот, за которым ведущий закрыл приложение посреди первой ночи.
                                setupVm.rememberTable()
                                val newSession = GameSession(id, game, setupVm.catalog, data.archive)
                                session = newSession
                                // **Запоминается и свежая партия, не только поднятая из архива.**
                                // Без этой строки партия, начатую раздачей, приложение
                                // не находило после пересоздания активности: `appState`
                                // возвращался с `inGame = 1`, а поднимать было нечего —
                                // и экран партии оказывался без выхода, потому что `back()`
                                // при `inGame` не делает ничего.
                                restoredGameId = id
                                boardOpen = false

                                if (config.firstNightIsIntro) {
                                    // Ночь знакомства только что прошла — ведущий вёл её на этом
                                    // экране, записывая роли. Показывать её мастером второй раз
                                    // нечего (действий в ней нет по определению), но в архиве она
                                    // обязана стоять: ночь была, и карточка партии без неё солжёт.
                                    // Отсюда пустой commitNight — событие есть, заявок нет — и
                                    // сразу день через ту же развилку, что и после разбора ночи.
                                    nightViewModel = null
                                    newSession.commitNight(emptyList())
                                    openDay(newSession, starting = true)
                                } else {
                                    nightViewModel = NightViewModel(newSession)
                                    appState = appState.startGame()
                                }
                            }
                        },
                    )
                    }
                }

                Screen.Night -> {
                    // Модели держатся до конца перехода: обработчик, уводящий с экрана, обнуляет
                    // их в тот же кадр, а `AnimatedContent` ещё полпружины рисует уходящий экран —
                    // и рисовал он «Партия не открылась» (AUDIT 2.3). Последнее непустое значение
                    // живёт, пока живёт композиция этой ветки.
                    val s = rememberLast(session)
                    val vm = rememberLast(nightViewModel)
                    if (s == null || vm == null) {
                        LostSession(onLeave = ::returnToMain)
                    } else {
                        val gameState by s.state.collectAsStateWithLifecycle()
                        LaunchedEffect(vm) {
                            snapshotFlow { Triple(vm.draft, vm.actorIndex, vm.night) }.collect { (draft, actor, night) ->
                                nightDraft = Drafts.encodeNight(
                                    Drafts.NightSnapshot(s.id, night, draft.actions(), draft.index, actor),
                                )
                            }
                        }
                        val votedDay = voteViewModel?.takeIf { it.committed }
                        GameScreenScale(ScaledGameScreen.NIGHT_MASTER) {
                        NightScreen(
                            prompt = vm.prompt,
                            wakeStack = vm.wakeStack,
                            players = gameState.players,
                            catalog = s.catalog,
                            canGoBack = vm.canGoBack,
                            undoVoteDay = votedDay?.day,
                            onChoose = vm::choose,
                            onNext = vm::next,
                            // Шаг назад по черновику и только по нему: до «Закончить ночь»
                            // в партии не меняется ничего, откатывать нечего (§9в).
                            onBack = vm::previous,
                            onOpenBoard = { boardOpen = true },
                            // Партия возвращается в тот день, а мастер этой ночи отбрасывается:
                            // ночь ещё не началась, и черновик, собранный по столу, в котором
                            // жив другой набор игроков, был бы черновиком не этой ночи.
                            onUndoVote = {
                                votedDay?.let { voteVm ->
                                    move {
                                        voteVm.cancel()
                                        nightViewModel = null
                                        boardOpen = false
                                        appState = appState.go(Screen.Vote)
                                    }
                                }
                            },
                            // Отказ по замеру живёт внутри экрана — он и меряет свои слоты.
                            // Выход из отказа один: снять масштабирование с игровых экранов.
                            onIgnoreScale = { turnOffGameFontScale() },
                        )
                        }
                    }
                }

                Screen.NightSummary -> {
                    val s = rememberLast(session)
                    val debrief = rememberLast(nightDebrief)
                    if (s == null || debrief == null) {
                        LostSession(onLeave = ::returnToMain)
                    } else {
                        val gameState by s.state.collectAsStateWithLifecycle()
                        NightSummaryScreen(
                            night = debrief.night,
                            outcome = debrief.outcome,
                            actions = debrief.actions,
                            players = gameState.players,
                            names = seatNames,
                            catalog = s.catalog,
                            // Род читается из клуба сейчас, а не из партии, — как и в раскрытии.
                            // У гостя записи в клубе нет вовсе, и разбор скажет о нём без рода,
                            // а не мужским по умолчанию.
                            genders = gendersBySeat(s.events, clubRoster),
                            // Откат снимает записанное событие, а мастер ночи заводится заново:
                            // черновик, собранный до сведения, после отката не нужен — ведущий
                            // проходит ночь с начала, как делал и `NightViewModel.cancel`. Мастер
                            // разбору больше не нужен, и разбор переживает пересоздание сам.
                            onCancel = {
                                move {
                                    s.undo()
                                    nightViewModel = NightViewModel(s)
                                    nightDebrief = null
                                    appState = appState.go(Screen.Night)
                                }
                            },
                            onContinue = {
                                move {
                                    if (s.winState() != WinState.Continue) {
                                        s.finish(System.currentTimeMillis())
                                        appState = appState.finishGame()
                                    } else {
                                        nightDebrief = null
                                        openDay(s)
                                    }
                                }
                            },
                        )
                    }
                }

                Screen.Vote -> {
                    val s = rememberLast(session)
                    val vm = rememberLast(voteViewModel)
                    if (s == null || vm == null) {
                        LostSession(onLeave = ::returnToMain)
                    } else {
                        val gameState by s.state.collectAsStateWithLifecycle()
                        // Контроллер захватывает состояние партии один раз и живёт с ним весь
                        // день (его KDoc объясняет, почему). Сменилось состояние — голосование
                        // начинается заново от нового, а не дочитывает круг по старому столу.
                        LaunchedEffect(gameState) { vm.syncToGame() }
                        LaunchedEffect(vm) {
                            snapshotFlow { vm.ui }.collect {
                                val c = vm.controller
                                voteDraft = Drafts.encodeVote(
                                    Drafts.VoteSnapshot(s.id, vm.day, c.ballotRounds, c.ballots, c.raiseAllAnswer, c.skipVoters),
                                )
                            }
                        }

                        GameScreenScale(ScaledGameScreen.VOTE) {
                        VoteScreen(
                            day = vm.day,
                            ui = vm.ui,
                            players = vm.players,
                            names = seatNames,
                            onSetVoters = vm::setVoters,
                            onFinishRound = { vm.finishRound() },
                            onAnswerRaiseAll = { vm.answerRaiseAll(it) },
                            onPutSkipToCity = { vm.putSkipToTheCity(it) },
                            onContinue = {
                                move {
                                    vm.commit()
                                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                                    voteDraft = null
                                    if (s.winState() != WinState.Continue) {
                                        s.finish(System.currentTimeMillis())
                                        voteViewModel = null
                                        appState = appState.finishGame()
                                    } else {
                                        // Модель дня едет в ночь живой: ошибку в подсчёте
                                        // замечают уже оттуда, и снять записанное
                                        // голосование больше нечем (см. `Screen.Night`).
                                        nightViewModel = NightViewModel(s)
                                        boardOpen = false
                                        appState = appState.go(Screen.Night)
                                    }
                                }
                            },
                            // Ведущий ошибся в подсчёте: голосование снимается вместе
                            // с событием, если оно уже записано, и день считается заново.
                            onCancel = { move { vm.cancel() } },
                            // Отказ по замеру живёт внутри экрана — он и меряет свои слоты.
                            // Выход из него один и тот же на всех игровых экранах.
                            onIgnoreScale = { turnOffGameFontScale() },
                            // Счёт фолов и порог приезжают из партии, а не из настроек:
                            // порог едет внутри стола, и партия, собранная вчера на четырёх,
                            // доигрывается по четырём.
                            fouls = gameState.fouls,
                            foulLimit = gameState.config.foulLimit,
                            // Длина речи — настройка ведущего: он меняет её между партиями
                            // одного вечера, а стол собирают один раз.
                            speechSeconds = hostSettings?.speechSeconds ?: 0,
                            onFoul = { seat, reason -> move { s.giveFoul(seat, reason) } },
                        )
                        }
                    }
                }
                Screen.GameOver -> {
                    val s = rememberLast(session)
                    if (s == null) {
                        // После смерти процесса на итоге сессии нет и поднимать её незачем:
                        // партия закрыта и лежит в архиве (AUDIT 2.6).
                        LostSession(
                            onLeave = ::returnToMain,
                            title = "Партия закрыта",
                            note = "Её итог лежит в архиве. Открой её оттуда.",
                        )
                    } else {
                        val gameState by s.state.collectAsStateWithLifecycle()
                        GameOverScreen(
                            win = s.winState(),
                            players = gameState.players,
                            events = s.events,
                            catalog = s.catalog,
                            // Род читается из клуба сейчас, а не из партии: в событиях его нет
                            // и быть не должно. У гостя записи в клубе нет вовсе — раскрытие
                            // скажет о нём без рода, а не мужским по умолчанию.
                            genders = gendersBySeat(s.events, clubRoster),
                            // Обе двери отпускают сессию — партия уже закрыта в архиве
                            // (`GameSession.finish`), и держать её дальше значит держать
                            // мёртвое. Стек назад собирается заново, а не дополняется:
                            // `finishGame` его очистил намеренно, и «назад» из архива обязано
                            // привести на главный экран, а не обратно к итогу партии, у
                            // которого сессии больше нет.
                            onArchive = {
                                scope.launch {
                                    // Снимок архива читается до смены экрана по той же причине,
                                    // что и с главного (`openLoaded`): только что закрытая партия
                                    // в старом снимке отсутствует и въезжала бы строкой уже
                                    // посреди перехода.
                                    archiveViewModel.refresh()
                                    session = null
                                    appState = AppState(screen = Screen.Archive, backStack = listOf(Screen.Main))
                                }
                            },
                            // Та же дверь, что «Новая партия» на главном экране: рассадка,
                            // открытая вчерашним числом мест. Состав стола ждёт за ней и уже
                            // собран прошлой партией (`rememberTable`).
                            onNewGame = {
                                scope.launch {
                                    seatingViewModel = SeatingViewModel.forNewTable(data.settings)
                                    session = null
                                    appState = AppState(
                                        screen = Screen.Seating,
                                        backStack = listOf(Screen.Main),
                                    )
                                }
                            },
                        )
                    }
                }
                }
                }
                }
            }

            // **Доска — слой поверх мастера, а не подмена ему.** Ведущий зовёт её по нескольку
            // раз за ночь и всякий раз возвращается туда же; полоска мастера над листом —
            // ответ на «куда я вернусь», и до этой правки его не было: доска подменяла экран
            // целиком, и возврат был предположением.
            //
            // Стоит **вне** отступа по инсетам: поверхность листа обязана доходить до нижнего
            // края экрана (§7б), а по полосам системы отступает его содержимое. Внутри общего
            // отступа под листом осталась бы полоса `ground` — тот самый шов.
            //
            // Мастер при этом продолжает жить: черновик ночи держит `nightViewModel` снаружи
            // дерева, и лист поверх него ничего не размонтирует.
            val boardSession = session
            val boardVm = nightViewModel
            if (boardSession != null && boardVm != null) {
                val boardState by boardSession.state.collectAsStateWithLifecycle()
                RisingSheet(
                    visible = boardOpen && appState.screen == Screen.Night,
                    onDismiss = { boardOpen = false },
                ) {
                    NightBoard(
                        night = boardVm.night,
                        state = boardState,
                        names = seatNames,
                        catalog = boardSession.catalog,
                        steps = boardVm.steps,
                        draft = boardVm.draft,
                        events = boardSession.events,
                        finished = boardVm.finished,
                        waitingFor = boardVm.waitingFor,
                        onFinishNight = {
                            move {
                                val night = boardVm.night
                                val actionsSnapshot = boardVm.draft.actions()
                                val outcome = boardVm.commit()
                                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                                nightDraft = null
                                nightDebrief = NightDebrief(night, outcome, actionsSnapshot)
                                boardOpen = false
                                appState = appState.go(Screen.NightSummary)
                            }
                        },
                    )
                }
            }

            // Отказ хода — строкой внизу, поверх всего: въезжает от нижнего края и проявляется,
            // уходя — гаснет (MOTION_SPEC A10). Гаснет сама и по касанию; пока гаснет, держит
            // последний текст.
            LaunchedEffect(moveError) {
                if (moveError != null) {
                    delay(MOVE_ERROR_SHOWN_MS)
                    moveError = null
                }
            }
            val shownError = rememberLast(moveError)
            AnimatedVisibility(
                visible = moveError != null,
                modifier = Modifier.align(Alignment.BottomCenter).safeDrawingPadding(),
                enter = slideInVertically(motionSpec(MafiaSpring.DEFAULT_SPATIAL)) { it } +
                    fadeIn(motionSpec(MafiaSpring.DEFAULT_EFFECTS)),
                exit = fadeOut(motionSpec(MafiaSpring.FAST_EFFECTS)),
            ) {
                MoveErrorBar(message = shownError.orEmpty(), onDismiss = { moveError = null })
            }


        }
    }
    }
}

/**
 * **Партия идёт, а показать её нечем — и отсюда обязан быть выход.**
 *
 * Так бывает ровно в одном случае: навигация вернулась после пересоздания активности,
 * говорит «партия шла», а сессия не поднялась. Партия при этом цела — она в архиве,
 * и «Продолжить» на главном экране её найдёт; заперто не хранилище, а приложение:
 * `back()` внутри партии не делает ничего, и три экрана партии рисовали заметку без
 * единой цели касания.
 *
 * Поэтому выход тут не украшение, а единственная работа экрана. Слово вместо заметки:
 * ведущему надо сказать, что партия не потеряна, — иначе он решит, что потерял вечер.
 */
@Composable
private fun LostSession(
    onLeave: () -> Unit,
    title: String = "Партия не открылась",
    note: String = "Она цела и лежит в архиве. Открой её кнопкой «Продолжить партию».",
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = title,
            style = MafiaType.cue,
            color = LocalMafiaColors.current.text,
            textAlign = TextAlign.Center,
        )
        Text(
            text = note,
            style = MafiaType.body,
            color = LocalMafiaColors.current.textDim,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 12.dp),
        )
        MafiaButton(
            text = "На главный",
            onClick = onLeave,
            modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
        )
    }
}

@Composable
private fun PlaceholderScreen(title: String, subtitle: String? = null, onTap: (() -> Unit)? = null) {
    val base = Modifier.fillMaxSize()
    Box(
        modifier = if (onTap != null) base.clickable(onClick = onTap) else base,
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text = "$title — экран впереди", style = MafiaType.body, color = LocalMafiaColors.current.textDim)
            subtitle?.let { Text(text = it, style = MafiaType.micro, color = LocalMafiaColors.current.textDim) }
        }
    }
}

/** Разбор сведённой ночи: номер, исход и заявки на момент сведения — одним значением. */
data class NightDebrief(val night: Int, val outcome: NightOutcome, val actions: List<NightAction>)

private class Last<T>(var value: T?)

/**
 * Последнее непустое значение, пока живёт композиция.
 *
 * Обработчик, уводящий с экрана, обнуляет его модели в тот же кадр, а `AnimatedContent`
 * ещё полпружины рисует уходящий экран — и рисовал он «Партия не открылась» (AUDIT 2.3).
 * Держатель — не snapshot-состояние: он не должен ни на что подписывать, только помнить.
 */
@Composable
private fun <T : Any> rememberLast(value: T?): T? {
    val holder = remember { Last(value) }
    if (value != null) holder.value = value
    return holder.value
}

private const val MOVE_ERROR_SHOWN_MS = 6_000L

/** Сколько уходящий экран держится погашенным после жеста «назад» — время входа предыдущего. */
private const val BACK_SETTLE_MS = 450L

/** Отказ хода: строка внизу экрана, янтарём, как предупреждение стола (§2). Гаснет по касанию. */
@Composable
private fun MoveErrorBar(message: String, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalMafiaColors.current
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier = modifier
            .padding(16.dp)
            .fillMaxWidth()
            .background(colors.raised, shape)
            .border(1.dp, colors.hairline, shape)
            .clickable(onClick = onDismiss)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = message, style = MafiaType.body, color = colors.warn, modifier = Modifier.weight(1f))
        Text(text = "Понятно", style = MafiaType.label, color = colors.text, modifier = Modifier.padding(start = 12.dp))
    }
}
