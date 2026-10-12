package me.strlnkv.mafia.app

import android.app.Activity
import android.content.Intent
import android.provider.Settings
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.util.UUID
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.CancellationException
import me.strlnkv.mafia.app.R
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
import me.strlnkv.mafia.app.common.reasonOf
import me.strlnkv.mafia.app.common.refusalReasonUnknown
import me.strlnkv.mafia.app.common.SeatNames
import me.strlnkv.mafia.app.common.seatUnnamedTemplate
import me.strlnkv.mafia.app.common.gendersBySeat
import me.strlnkv.mafia.app.common.screenBrightnessFor
import me.strlnkv.mafia.app.deal.DealScreen
import me.strlnkv.mafia.app.deal.DealViewModel
import me.strlnkv.mafia.app.deal.DealWords
import me.strlnkv.mafia.app.main.MainScreen
import me.strlnkv.mafia.app.main.MainViewModel
import me.strlnkv.mafia.app.night.NightBoard
import me.strlnkv.mafia.app.night.NightScreen
import me.strlnkv.mafia.app.night.NightSummaryScreen
import me.strlnkv.mafia.app.night.NightViewModel
import me.strlnkv.mafia.app.night.nightWords
import me.strlnkv.mafia.app.over.GameOverScreen
import me.strlnkv.mafia.app.roles.RoleEditorScreen
import me.strlnkv.mafia.app.roles.RoleEditorViewModel
import me.strlnkv.mafia.app.roles.RoleListScreen
import me.strlnkv.mafia.app.roles.roleCardCopyable
import me.strlnkv.mafia.app.common.roleNamePack
import me.strlnkv.mafia.app.settings.AboutScreen
import me.strlnkv.mafia.app.settings.SettingsActivity
import me.strlnkv.mafia.app.settings.AboutViewModel
import me.strlnkv.mafia.app.settings.RulesScreen
import me.strlnkv.mafia.app.settings.SettingsScreen
import me.strlnkv.mafia.app.settings.SettingsViewModel
import me.strlnkv.mafia.app.setup.SeatViewModel
import me.strlnkv.mafia.app.setup.SeatingScreen
import me.strlnkv.mafia.app.setup.TableSetupScreen
import me.strlnkv.mafia.app.setup.TableSetupViewModel
import me.strlnkv.mafia.app.stats.StatsScreen
import me.strlnkv.mafia.app.stats.StatsViewModel
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.app.vote.VoteControllerWords
import me.strlnkv.mafia.app.vote.VoteScreen
import me.strlnkv.mafia.app.vote.VoteViewModel
import me.strlnkv.mafia.app.vote.VoteViewModelWords
import me.strlnkv.mafia.data.MafiaData
import me.strlnkv.mafia.engine.Game
import me.strlnkv.mafia.engine.GameEvent
import me.strlnkv.mafia.engine.NightAction
import me.strlnkv.mafia.engine.NightOutcome
import me.strlnkv.mafia.engine.Phase
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.WinState
import kotlinx.coroutines.delay
import me.strlnkv.mafia.app.club.ClubActivity
import me.strlnkv.mafia.app.stats.StatsActivity
import me.strlnkv.mafia.app.archive.ArchiveActivity
import me.strlnkv.mafia.app.roles.RolesActivity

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
    // The strings MainViewModel needs from resources, read here where a composable scope
    // exists (Task 19, Stage 3; the template joined at Stage 5, part B): a view model has no
    // Context of its own.
    val unreadableGame = stringResource(R.string.main_unreadable)
    val unreadableTemplate = stringResource(R.string.main_unreadable_template)
    // Shared across every `…Template.format(x.message ?: …)` site in this file and beyond it
    // (Task 19, Stage 5, part B, tester's second round) — `common/Refusal.kt`.
    val refusalReasonUnknown = refusalReasonUnknown()
    val mainViewModel = remember(unreadableGame, unreadableTemplate, refusalReasonUnknown) {
        MainViewModel(data.archive, unreadableGame, unreadableTemplate, refusalReasonUnknown)
    }
    // DealViewModel's words, resolved the same way and for the same reason (Task 19, Stage 3):
    // the view model has no Context, and three construction sites below all need the same set.
    val dealWords = DealWords(
        seatTakenWith = stringResource(R.string.deal_seat_taken_with),
        seatTaken = stringResource(R.string.deal_seat_taken),
        roleFull = stringResource(R.string.deal_role_full),
        incompleteManual = stringResource(R.string.deal_incomplete_manual),
        incompleteApp = stringResource(R.string.deal_incomplete_app),
        seatUnnamedTemplate = seatUnnamedTemplate(),
    )
    // SeatViewModel/TableSetupViewModel have no Context either (Task 19, Stage 3): the same
    // two messages, resolved here once and handed to every construction and every call site.
    val setupMinPlayersMessage = stringResource(R.string.setup_min_players_below_floor)
    val setupSeatAlreadyTakenMessage = stringResource(R.string.setup_seat_already_taken)
    // VoteViewModel/VoteController have no Context either (Task 19, Stage 3): one bundle,
    // resolved here once and handed to every construction below.
    val voteViewModelWords = VoteViewModelWords(
        dayOnly = stringResource(R.string.vote_view_model_day_only),
        alreadyCommitted = stringResource(R.string.vote_view_model_already_committed),
        notDecided = stringResource(R.string.vote_view_model_not_decided),
        controller = VoteControllerWords(
            closed = stringResource(R.string.vote_error_closed),
            inputLocked = stringResource(R.string.vote_error_input_locked),
            notCountable = stringResource(R.string.vote_error_not_countable),
            voterNotAlive = stringResource(R.string.vote_error_voter_not_alive),
            voterAlreadyCast = stringResource(R.string.vote_error_voter_already_cast),
            notStanding = stringResource(R.string.vote_error_not_standing),
            roundByName = stringResource(R.string.vote_error_round_by_name),
            negativeHands = stringResource(R.string.vote_error_negative_hands),
            handsExceedAlive = stringResource(R.string.vote_error_hands_exceed_alive),
            alreadyFinished = stringResource(R.string.vote_error_already_finished),
            awaitingRaiseAll = stringResource(R.string.vote_error_awaiting_raise_all),
            raiseAllNotAsked = stringResource(R.string.vote_error_raise_all_not_asked),
            skipNotOffered = stringResource(R.string.vote_error_skip_not_offered),
            skipStrangers = stringResource(R.string.vote_error_skip_strangers),
        ),
    )
    // NightViewModel has no Context either (Task 19, Stage 3, part C): one bundle, resolved
    // here once and handed to every construction below — the same shape [nightWords] already
    // hands to `NightScreen`/`NightSummaryScreen`.
    val nightViewModelWords = nightWords()
    // The root's own words (Task 19, Stage 3): `move`, `openForDebug`'s random seeding and the
    // `restoredGameId` LaunchedEffect below all run outside composition — a plain `fun`, a
    // suspend lambda — so `stringResource` cannot be called where they use these, and they are
    // resolved here instead, once, and read through the closure the way `dealWords` already is.
    val moveRejectedTemplate = stringResource(R.string.app_move_rejected_template)
    val moveNotRecordedTemplate = stringResource(R.string.app_move_not_recorded_template)
    val debugGuestTemplate = stringResource(R.string.app_debug_guest_template)
    val gameGoneFromArchive = stringResource(R.string.app_game_gone_from_archive)
    val gameOpenFailedTemplate = stringResource(R.string.app_game_open_failed_template)
    // Клубу нужен архив: гости сегодняшнего вечера лежат в событиях сыгранных партий,
    // и другого места, где их имена вообще записаны, нет.
    val settingsViewModel = remember { SettingsViewModel(data.settings) }
    // Настройки читаются на корне, а не только на своём экране: масштаб игровых экранов
    // задаётся отсюда, и спросить его надо до того, как игровой экран начнёт мериться.
    // `null` до первого значения с диска — строки, нарисованные умолчаниями и переставленные
    // через кадр, показали бы ведущему чужие ответы.
    val hostSettings by settingsViewModel.state.collectAsStateWithLifecycle(initialValue = null)
    val ignoreGameFontScale = hostSettings?.ignoreSystemFontScaleInGame == true
    // Разобранная карточка партии живёт до ухода с её экрана: перечитывать события
    // на каждом кадре незачем — партия в архиве уже не меняется.
    // Каталог ролей не живёт в этой функции: он снимается с репозитория на выходе
    // с рассадки и дальше едет внутри `TableSetupViewModel` — в раздачу, в `Game`,
    // в `GameSession`. Держать его тут в `remember` значило бы, что роль, заведённая
    // редактором, доедет до стола не раньше перезапуска приложения — а самодельная роль,
    // поправленная посреди партии, ещё и переписала бы идущую партию под себя. Заново
    // заводимый экран не значит забытый стол: состав и переключатели приезжают из настроек —
    // их снимает `forNewTable` и кладёт обратно `rememberTable` в момент старта партии.
    // Число игроков приезжает не оттуда, а с рассадки: сохранённым оно только открывает
    // её (`SeatViewModel.forNewTable`), а решает ведущий, посчитав пришедших.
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
    var seatingViewModel by remember { mutableStateOf<SeatViewModel?>(null) }
    var dealViewModel by remember { mutableStateOf<DealViewModel?>(null) }
    var nightViewModel by remember { mutableStateOf<NightViewModel?>(null) }
    var voteViewModel by remember { mutableStateOf<VoteViewModel?>(null) }
    var boardOpen by remember { mutableStateOf(false) }
    // Итог последней сведённой ночи — держится тут, а не в NightViewModel, потому что
    // разбор смотрит партию уже после commit, когда мастер этой ночи мог быть отброшен
    // (следующая ночь заведёт свой NightViewModel). `actions` — черновик на момент commit:
    // блокировки и защита голосования в NightOutcome несут только цель, без автора,
    // а разбору нужен и он (см. NightSummaryScreen).
    // Разбор сведённой ночи — одним значением: `rememberLast` держит его, пока уходящий
    // экран дорисовывается, а тройка отдельных полей так не держится (AUDIT 2.3).
    var nightDebrief by remember { mutableStateOf<NightDebrief?>(null) }
    val context = LocalContext.current
    // Язык встроенного каталога решается тут, один раз: `roleNamePack` читает ресурсы,
    // которых нет ни у `TableSetupViewModel`, ни у `:data` (Task 19, Stage 2).
    val builtInCatalog = remember { RoleCatalog.builtIn(roleNamePack(context.resources)) }
    // `LocalActivity`, а не каст контекста: при обёрнутом контексте каст возвращал null.
    val activity = LocalActivity.current
    // Один ход за раз. Второе касание «Дальше», пришедшее, пока первое ждёт запись в базу,
    // раньше доходило до движка и падало в нём «голосование возможно только днём» —
    // приложение закрывалось посреди партии (AUDIT 1.4).
    var busy by remember { mutableStateOf(false) }
    // Отдача на записанный ход и на отвергнутый — системными типами (`MOTION_SPEC.md § How motion is chosen`).
    val haptics = LocalHapticFeedback.current
    // Отказ или сбой записи — строка внизу экрана, а не падение (AUDIT 1.5).
    var moveError by remember { mutableStateOf<String?>(null) }
    // Имена стола собираются один раз на партию: рассадка внутри партии не меняется,
    // а клуб между кадрами меняется редко.
    val seatUnnamed = seatUnnamedTemplate()
    val seatNames = remember(session, clubRoster, seatUnnamed) {
        session?.let { SeatNames.of(it.seats, clubRoster, unnamedTemplate = seatUnnamed) } ?: SeatNames.none(seatUnnamed)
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
                    // `block()` reaches `GameSession.record`, which rethrows `archive.save`'s
                    // own failure past this catch (Stage 5, part B, tester's second round):
                    // a `:data` refusal is caught here as surely as the engine's own, and its
                    // message can be null or blank on either side of this `when`.
                    is IllegalArgumentException, is IllegalStateException ->
                        moveRejectedTemplate.format(reasonOf(failure, refusalReasonUnknown))
                    else -> moveNotRecordedTemplate.format(reasonOf(failure, refusalReasonUnknown))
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
            voteViewModel = VoteViewModel(s, voteViewModelWords).also { vm ->
                val saved = voteDraft?.let(Drafts::decodeVote)
                if (saved != null && saved.gameId == s.id && saved.day == vm.day) {
                    vm.restore(
                        saved.rounds, saved.roundCounts, saved.current, saved.currentCounts,
                        saved.byCount, saved.raiseAllAnswer, saved.skipVoters,
                    )
                }
            }
            appState = if (starting) appState.startGame(Screen.Vote) else appState.go(Screen.Vote)
        } else {
            s.endDay()
            nightViewModel = NightViewModel(s, nightViewModelWords)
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
            NightViewModel(restored, nightViewModelWords).also { vm ->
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

    // Архив закрывается и говорит, какую партию поднять: `RESULT_OK` с номером. Отмена —
    // обычное закрытие окна, и поднимать нечего.
    val openArchive = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val id = result.data?.getStringExtra(ArchiveActivity.EXTRA_RESUME_GAME)
        if (result.resultCode == Activity.RESULT_OK && id != null) {
            move {
                // Битую запись архив уже отверг бы на своей стороне; здесь отказ значит,
                // что партию удалили между закрытием окна и возвратом. Молча ничего
                // не поднимаем — главный экран остаётся на месте.
                // `openRestored` beyond this point can still write (`openDay` → `endDay`), so
                // this runs through `move` rather than a bare `scope.launch` that would let
                // that write's own failure escape uncaught.
                runCatching { GameSession.restore(id, data.archive) }.getOrNull()?.let { openRestored(it) }
            }
        }
    }


    /**
     * Собрать заново модели рассадки, стола и раздачи после пересоздания активности — из
     * черновиков `Drafts`, насколько они есть. Чего нет, то отступает на шаг назад: стол без
     * черновика возвращает на рассадку, раздача без черновика — на стол. Раньше любой из трёх
     * экранов после пересоздания падал на `checkNotNull` (AUDIT 1.3).
     */
    suspend fun rebuildSetup(upTo: Screen) {
        val seating = seatingViewModel
            ?: seatingDraft?.let(Drafts::decodeSeating)?.let { SeatViewModel(it) }
            ?: SeatViewModel.forNewTable(data.settings)
        seatingViewModel = seating
        if (upTo == Screen.Seating) return

        val table = tableSetupViewModel ?: tableDraft?.let(Drafts::decodeTable)?.let { saved ->
            TableSetupViewModel.forNewTable(data.customRoles, data.settings, playerCount = seating.state.slots.size, builtIn = builtInCatalog, minPlayersMessage = setupMinPlayersMessage)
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
                names = SeatNames.of(seating.seats(), clubRoster, unnamedTemplate = dealWords.seatUnnamedTemplate),
                config = table.tableConfig(),
                catalog = table.catalog,
                mode = table.state.dealMode,
                words = dealWords,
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
        suspend fun randomSeating(): SeatViewModel {
            val club = data.players.observeActive().first()
            val seating = SeatViewModel.forNewTable(data.settings)
            seating.fillFromClub(club)
            seating.state.slots.forEachIndexed { index, slot ->
                if (!slot.isSeated) seating.assignGuest(index, debugGuestTemplate.format(index + 1))
            }
            return seating
        }
        suspend fun randomTable(seating: SeatViewModel): TableSetupViewModel =
            TableSetupViewModel.forNewTable(data.customRoles, data.settings, playerCount = seating.state.slots.size, builtIn = builtInCatalog, minPlayersMessage = setupMinPlayersMessage)

        when (request.screen) {
            Screen.Main -> Unit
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
                    names = SeatNames.of(seating.seats(), clubRoster, unnamedTemplate = dealWords.seatUnnamedTemplate),
                    config = table.tableConfig(),
                    catalog = table.catalog,
                    mode = table.state.dealMode,
                    words = dealWords,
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
                    moveError = gameGoneFromArchive
                    returnToMain()
                } else {
                    // `openRestored` can still write beyond this point (`openDay` → `endDay`),
                    // and `GameSession.record` rethrows on a failed write — routed through
                    // `move` so that lands as words on screen and not past this `catch`.
                    move { openRestored(restored, atDebrief = appState.screen == Screen.NightSummary) }
                }
            } catch (broken: IllegalArgumentException) {
                // Запись новее сборки или испорчена. `MainViewModel.resume` это ловит, а этот
                // путь ронял приложение при каждом открытии из недавних (AUDIT 1.5).
                // `broken.message` can be null or blank on a raw `kotlinx.serialization`
                // exception (Stage 5, part B, tester's second round) — the same seam `resume`
                // reads.
                moveError = gameOpenFailedTemplate.format(reasonOf(broken, refusalReasonUnknown))
                returnToMain()
            }
        }
    }

    // Отладка просит открыть экран или партию: только debug-сборка, только при запуске.
    // `openForDebug` can reach the same writing doors `openRestored` does (Night/Vote/
    // NightSummary/GameOver requests all restore a session), so it goes through `move` too.
    LaunchedEffect(debugRequest) {
        if (debugRequest != null) move { openForDebug(debugRequest) }
    }

    // Системное «назад» внутри партии закрывает лист или доску и больше ничего не делает
    // (`ARCHITECTURE.md § Reference screens are separate activities, game screens are states of one`).
    // Листы голосования это соблюдали своими обработчиками, доска — нет: она живёт не экраном,
    // а флагом, и общий обработчик при `inGame` молчал. Закрыть её можно было только словом в шапке.
    BackHandler(enabled = boardOpen) { boardOpen = false }

    // Для карточки партии обработчика «назад» здесь нет: она лист над архивом, а архив —
    // отдельная Activity, и свой `BackHandler`, живой только пока лист открыт, стоит там
    // (`ARCHITECTURE.md § Reference screens are separate activities, game screens are states of one`).
    // Лист закрывается и свайпом, и касанием полоски над ним — системное «назад» лишь
    // ещё один путь к тому же, поэтому `MainActivity` его не дублирует и экран архива
    // в `AppState` не заводит.

    // **Жест с корневого экрана приложение не берёт** — и это то, ради чего у Android 16
    // предиктивный «назад» вообще существует. Пока обработчик стоял без этого условия,
    // система не видела жеста ни разу: приложение закрывало себя само, и вместо кадра,
    // где из-под уезжающего окна показывается домашний экран, телефон просто гасил окно.
    // Теперь на корне жест доходит до системы, и она рисует его сама — вместе с возвратом,
    // если палец отпустили на полпути.
    BackHandler(enabled = !boardOpen && !appState.exitsOnBack) {
        appState = appState.back()
    }

    // Свет гасят не «когда началась партия», а по списку экранов: на раздаче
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

                when (appState.screen) {
                Screen.Main -> {
                    val uiState by mainViewModel.state.collectAsStateWithLifecycle()
                    LaunchedEffect(Unit) { mainViewModel.refresh() }

                    MainScreen(
                        state = uiState,
                        // A bare `scope.launch` here reached `openRestored` → `openDay` →
                        // `GameSession.endDay`, a write `GameSession.record` can reject or fail
                        // to save — and nothing caught it, so a rejected resume killed the app
                        // instead of leaving the host on the main screen with a message.
                        onContinue = { move { mainViewModel.resume()?.let { openRestored(it) } } },
                        // Новая партия начинается с людей: сперва рассадка — кто пришёл, —
                        // и уже с неё состав стола (`Screen.Seating` → `Screen.TableSetup`).
                        // Каталог ролей на этом шаге не нужен и потому не снимается: стол
                        // собирается тем каталогом, который есть у ведущего в момент, когда
                        // он до стола дошёл.
                        onNewGame = {
                            scope.launch {
                                seatingViewModel = SeatViewModel.forNewTable(data.settings)
                                appState = appState.go(Screen.Seating)
                            }
                        },
                        onClub = { context.startActivity(Intent(context, ClubActivity::class.java)) },
                        // **Архив — отдельная активность, и она возвращает результат.**
                        // Продолжить партию может только главная: сессия и игровые экраны
                        // живут здесь. Архив называет номер, поднимает его `openArchive`.
                        onArchive = { openArchive.launch(Intent(context, ArchiveActivity::class.java)) },
                        onStats = { context.startActivity(Intent(context, StatsActivity::class.java)) },
                        onRoles = { context.startActivity(Intent(context, RolesActivity::class.java)) },
                        // **Настройки — отдельная активность.** Переход и возврат рисует
                        // система (`SettingsActivity`), приложение анимации не пишет.
                        onSettings = { context.startActivity(Intent(context, SettingsActivity::class.java)) },
                    )
                }










                Screen.Seating -> run seating@{
                    val seatingVm = seatingViewModel ?: run {
                        // Пересоздание активности: модель погибла, черновик лежит в сохранённом состоянии.
                        LaunchedEffect(Unit) { rebuildSetup(Screen.Seating) }
                        return@seating
                    }
                    LaunchedEffect(seatingVm) {
                        snapshotFlow { seatingVm.state }.collect { seatingDraft = Drafts.encodeSeating(it) }
                    }
                    SeatingScreen(
                        onBack = { appState = appState.back() },
                        state = seatingVm.state,
                        clubPlayers = activeClubPlayers,
                        onAssignClubPlayer = { index, player -> seatingVm.assignClubPlayer(index, player, setupSeatAlreadyTakenMessage) },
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
                                        builtIn = builtInCatalog,
                                        minPlayersMessage = setupMinPlayersMessage,
                                    )
                                }
                                appState = appState.go(Screen.TableSetup)
                            }
                        },
                    )
                }

                Screen.TableSetup -> run tableSetup@{
                    val setupVm = tableSetupViewModel
                    val seatingVm = seatingViewModel
                    if (setupVm == null || seatingVm == null) {
                        LaunchedEffect(Unit) { rebuildSetup(Screen.TableSetup) }
                        return@tableSetup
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
                        hiddenRoles = hostSettings?.hiddenRoles.orEmpty(),
                            onNext = {
                            dealViewModel = DealViewModel(
                                seats = seatingVm.seats(),
                                names = SeatNames.of(seatingVm.seats(), clubRoster, unnamedTemplate = dealWords.seatUnnamedTemplate),
                                config = setupVm.tableConfig(),
                                catalog = setupVm.catalog,
                                mode = setupVm.state.dealMode,
                                words = dealWords,
                            )
                            appState = appState.go(Screen.Dealing)
                        },
                    )
                }

                Screen.Dealing -> run dealing@{
                    val dealVm = dealViewModel
                    val seatingVm = seatingViewModel
                    // Тот же каталог, которым собран стол: роли уже разложены по местам,
                    // и перечитывать библиотеку на этом шаге нечего.
                    val setupVm = tableSetupViewModel
                    if (dealVm == null || seatingVm == null || setupVm == null) {
                        LaunchedEffect(Unit) { rebuildSetup(Screen.Dealing) }
                        return@dealing
                    }
                    LaunchedEffect(dealVm) {
                        snapshotFlow { dealVm.state }.collect { dealDraft = Drafts.encodeDeal(it) }
                    }

                    GameScreenScale(ScaledGameScreen.DEALING) {
                    DealScreen(
                        state = dealVm.state,
                        catalog = setupVm.catalog,
                        onBack = { appState = appState.back() },
                        // Раздача — единственный момент, когда телефон уходит из рук ведущего,
                        // и единственный, где чужой баннер стоит роли. Спрашивается один раз
                        // за всё время: ответ запоминается любой (`HostSettings.doNotDisturbOffered`).
                        offerDoNotDisturb = hostSettings?.doNotDisturbOffered == false,
                        onOpenDoNotDisturb = {
                            // Режим включает сам ведущий: приложение уводит в настройки звука,
                            // где он живёт, и не просит доступа к политике уведомлений.
                            // Настроек может не быть на устройстве без них — тогда экран
                            // остаётся на месте, как и с почтой в справке.
                            runCatching { context.startActivity(Intent(Settings.ACTION_SOUND_SETTINGS)) }
                        },
                        onDoNotDisturbAnswered = { scope.launch { settingsViewModel.markDoNotDisturbOffered() } },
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
                                    nightViewModel = NightViewModel(newSession, nightViewModelWords)
                                    appState = appState.startGame()
                                }
                            }
                        },
                    )
                    }
                }

                Screen.Night -> {
                    // Модели держатся до конца перехода: обработчик, уводящий с экрана, обнуляет
                    // их в тот же кадр, а уходящий экран может ещё рисоваться —
                    // и рисовал он «Партия не открылась» (AUDIT 2.3). Последнее непустое значение
                    // живёт, пока живёт композиция этой ветки.
                    val s = rememberLast(session)
                    val vm = rememberLast(nightViewModel)
                    if (s == null || vm == null) {
                        LostSession(onLeave = ::returnToMain)
                    } else {
                        LaunchedEffect(vm) {
                            snapshotFlow { Triple(vm.draft, vm.actorIndex, vm.night) }.collect { (draft, actor, night) ->
                                nightDraft = Drafts.encodeNight(
                                    Drafts.NightSnapshot(s.id, night, draft.actions(), draft.index, actor),
                                )
                            }
                        }
                        val votedDay = voteViewModel?.takeIf { it.committed }
                        // Состояние партии читается **подпиской**, а не `state.value`. Прямое
                        // чтение давало верную картинку только потому, что внутри ночи партия
                        // не меняется, — то есть держалось на совпадении, а не на коде.
                        val gameState by s.state.collectAsStateWithLifecycle()
                        GameScreenScale(ScaledGameScreen.NIGHT_MASTER) {
                        NightScreen(
                            prompt = vm.prompt,
                            wakeStack = vm.wakeStack,
                            players = gameState.players,
                            catalog = s.catalog,
                            gameId = s.id,
                            night = vm.night,
                            canGoBack = vm.canGoBack,
                            undoVoteDay = votedDay?.day,
                            onChoose = vm::choose,
                            onNext = vm::next,
                            // Шаг назад по черновику и только по нему: до «Закончить ночь» черновик
                            // не записан в партию, откатывать в ней нечего (`ARCHITECTURE.md § A game is a list of events`).
                            onBack = vm::previous,
                            onOpenBoard = { boardOpen = true },
                            canFinishNight = vm.finished,
                            // **Ночь сводится отсюда, а не с доски** (`ARCHITECTURE.md § The board is a journal, and the night is ended from its last step`):
                            // доска — журнал, и открывать её ради действия, к журналу не относящегося,
                            // значит платить два касания за каждую ночь вечера.
                            onFinishNight = {
                                move {
                                    val night = vm.night
                                    val actionsSnapshot = vm.draft.actions()
                                    val outcome = vm.commit()
                                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                                    nightDraft = null
                                    nightDebrief = NightDebrief(night, outcome, actionsSnapshot)
                                    boardOpen = false
                                    appState = appState.go(Screen.NightSummary)
                                }
                            },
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
                        GameScreenScale(ScaledGameScreen.NIGHT_SUMMARY) {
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
                                    nightViewModel = NightViewModel(s, nightViewModelWords)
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
                        // **Режим ввода приходит из настроек ведущего, а не из стола.**
                        // Ключ — и настройка, и круг: способ ставится на круг, и новый
                        // круг обязан получить его заново. Модель сама откажет, если
                        // круг уже начат или за столом мэр.
                        // `setByCount` can refuse — a mayor at the table, a circle already under
                        // way — and routing it through `move` turns that refusal into words on
                        // screen instead of a crash from an effect nobody watches for one.
                        LaunchedEffect(hostSettings?.voteByCount, vm.ui.round) {
                            move { vm.setByCount(hostSettings?.voteByCount == true) }
                        }
                        // Черновик голосования переживает пересоздание активности (AUDIT 2.5).
                        LaunchedEffect(vm) {
                            snapshotFlow { vm.ui }.collect {
                                val c = vm.controller
                                voteDraft = Drafts.encodeVote(
                                    Drafts.VoteSnapshot(
                                        s.id, vm.day, c.ballotRounds, c.countedRounds,
                                        c.ballots, c.countedBallots, c.byCount,
                                        c.raiseAllAnswer, c.skipVoters,
                                    ),
                                )
                            }
                        }
                        // The round a "finish round" tap was drawn for: read here, once per
                        // recomposition of this screen, and closed over by the handler below —
                        // not read fresh inside it. A double tap can land a frame after the model
                        // has already moved to the next round while the grid on screen still shows
                        // the one that just closed; the handler below has to say which round it
                        // meant, or the second tap of the pair closes the new round with no votes
                        // in it (see `VoteController.finishRound`).
                        val roundBeingClosed = vm.ui.round

                        GameScreenScale(ScaledGameScreen.VOTE) {
                        VoteScreen(
                            day = vm.day,
                            ui = vm.ui,
                            players = vm.players,
                            names = seatNames,
                            // `castVote`/`setVotes` can refuse on a host's own mistake — a vote
                            // past the standing candidates, two votes from one seat — and today's
                            // sheets already bound the input so it never does; `move` is the
                            // checkable shape for that refusal all the same, not a live crash fix.
                            onSetVoters = { candidate, voters -> move { vm.setVoters(candidate, voters) } },
                            onSetVotes = { candidate, votes -> move { vm.setVotes(candidate, votes) } },
                            // A repeated tap already answers itself inside the controller — see
                            // `VoteController.finishRound`/`answerRaiseAll` — but routing through
                            // `move` still keeps this pair in the one place every mutating tap goes,
                            // so any refusal that ever returns here is words on screen, not a crash.
                            onFinishRound = { move { vm.finishRound(roundBeingClosed) } },
                            onAnswerRaiseAll = { raiseAll -> move { vm.answerRaiseAll(raiseAll) } },
                            // `move` only launches its block — `scope` is `AndroidUiDispatcher`,
                            // which always posts rather than running an undispatched block
                            // before `launch` returns — so a value read from this handler right
                            // after `move` would read it before the model has written anything
                            // (finding F1). The sheet reads `ui.lastSkipAttempt` instead, once
                            // the model actually publishes it.
                            onPutSkipToCity = { voters, ask -> move { vm.putSkipToTheCity(voters, ask) } },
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
                                        nightViewModel = NightViewModel(s, nightViewModelWords)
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
                            catalog = s.catalog,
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
                            title = stringResource(R.string.app_lost_session_over_title),
                            note = stringResource(R.string.app_lost_session_over_note),
                        )
                    } else {
                        val gameState by s.state.collectAsStateWithLifecycle()
                        GameScreenScale(ScaledGameScreen.GAME_OVER) {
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
                                    // Обе двери отпускают сессию — партия уже закрыта
                                    // в архиве. Архив открывается своим окном, а стек
                                    // приложения возвращается к главному экрану.
                                    session = null
                                    appState = AppState(screen = Screen.Main, backStack = emptyList())
                                    context.startActivity(Intent(context, ArchiveActivity::class.java))
                                },
                                // Та же дверь, что «Новая партия» на главном экране: рассадка,
                                // открытая вчерашним числом мест. Состав стола ждёт за ней и уже
                                // собран прошлой партией (`rememberTable`).
                                onNewGame = {
                                    scope.launch {
                                        seatingViewModel = SeatViewModel.forNewTable(data.settings)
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

            // **Поверх экранов партии лежат слои вне ветки `when`: строка отказа хода и лист
            // доски ночи.** Карточки партии среди них нет: архив — отдельная Activity, и карточка
            // там — `RisingSheet` в `ArchiveActivity`, который закрывается свайпом, касанием
            // полоски и системным «назад»
            // (`ARCHITECTURE.md § Reference screens are separate activities, game screens are states of one`).
            // Состоянием `AppState` карточка партии не бывает, и держать её в этом файле некому:
            // экран под ней — архив, а он живёт в своём окне.

            // **Отказ хода — строка внизу, а не падение** (AUDIT 1.5). Показ её потерялся
            // при слиянии веток: `moveError` заполнялся, а рисовать его было некому, и
            // правка лежала мёртвой. Движения у строки нет — она встаёт и исчезает кадром,
            // как и всё остальное в приложении.
            //
            // Держится шесть секунд или до касания. Последнее сообщение помнится отдельно
            // затем, что обнуление `moveError` и снятие строки — один кадр: без держателя
            // строка успела бы мигнуть пустой.
            LaunchedEffect(moveError) {
                if (moveError != null) {
                    delay(MOVE_ERROR_SHOWN_MS)
                    moveError = null
                }
            }
            if (moveError != null) {
                MoveErrorBar(
                    message = moveError.orEmpty(),
                    onDismiss = { moveError = null },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }

            // **Доска — слой поверх мастера, а не подмена ему.** Ведущий зовёт её по нескольку
            // раз за ночь и всякий раз возвращается туда же; полоска мастера над листом —
            // ответ на «куда я вернусь», и до этой правки его не было: доска подменяла экран
            // целиком, и возврат был предположением.
            //
            // Стоит **вне** отступа по инсетам (`ARCHITECTURE.md § A sheet drawn outside the insets reaches the bottom edge and its content steps back`):
            // поверхность листа обязана доходить до нижнего края экрана, а по полосам системы отступает
            // его содержимое. Внутри общего отступа под листом осталась бы полоса `ground` — тот самый шов.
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
                    // Журнал прилегает по содержимому: см. KDoc `NightBoard`.
                    hugContent = true,
                ) {
                    val boardState by boardSession.state.collectAsStateWithLifecycle()
                    GameScreenScale(ScaledGameScreen.NIGHT_BOARD) {
                        NightBoard(
                            night = boardVm.night,
                            state = boardState,
                            names = seatNames,
                            catalog = boardSession.catalog,
                            steps = boardVm.steps,
                            draft = boardVm.draft,
                            events = boardSession.events,
                            waitingFor = boardVm.waitingFor,
                        )
                    }
                }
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
    title: String = stringResource(R.string.app_lost_session_title),
    note: String = stringResource(R.string.app_lost_session_note),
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
            text = stringResource(R.string.app_lost_session_go_main),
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
            Text(
                text = stringResource(R.string.app_placeholder_ahead_template).format(title),
                style = MafiaType.body,
                color = LocalMafiaColors.current.textDim,
            )
            subtitle?.let { Text(text = it, style = MafiaType.micro, color = LocalMafiaColors.current.textDim) }
        }
    }
}

/** Куда идёт письмо из справки. Один адрес на приложение, и он же в подписи автора. */
private const val FEEDBACK_ADDRESS = "r.strlnkv@proton.me"

/** Тип выгружаемого файла. JSON, потому что его открывают глазами и читают программами. */
private const val EXPORT_MIME = "application/json"

/**
 * Имя, которое система предложит по умолчанию.
 *
 * Без даты: дату приложению взять неоткуда, кроме часов телефона, а системный выбор файла
 * и так покажет, что такое имя уже занято, — и предложит второе. Придуманная дата в имени
 * файла хуже отсутствующей: она выглядит как факт.
 */
private const val EXPORT_NAME = "consigliere.json"
/** Разбор сведённой ночи: номер, исход и заявки на момент сведения — одним значением. */
data class NightDebrief(val night: Int, val outcome: NightOutcome, val actions: List<NightAction>)

private class Last<T>(var value: T?)

/**
 * Последнее непустое значение, пока живёт композиция.
 *
 * Обработчик, уводящий с экрана, обнуляет его модели в тот же кадр, а уходящий экран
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

/** Отказ хода: строка внизу экрана, янтарём, как предупреждение стола (`ARCHITECTURE.md § Red means a faction and never an error`). Гаснет по касанию. */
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
        Text(
            text = stringResource(R.string.app_move_error_dismiss),
            style = MafiaType.label,
            color = colors.text,
            modifier = Modifier.padding(start = 12.dp),
        )
    }
}
