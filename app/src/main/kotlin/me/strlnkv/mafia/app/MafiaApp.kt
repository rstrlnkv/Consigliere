package me.strlnkv.mafia.app

import android.app.Activity
import android.content.Intent
import android.provider.Settings
import android.net.Uri
import androidx.activity.BackEventCompat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.util.UUID
import kotlinx.coroutines.CancellationException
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
import me.strlnkv.mafia.app.common.screenPace
import me.strlnkv.mafia.app.common.transitionFor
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
import me.strlnkv.mafia.app.theme.LocalReduceMotion
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.app.vote.VoteScreen
import me.strlnkv.mafia.app.vote.VoteViewModel
import me.strlnkv.mafia.data.MafiaData
import me.strlnkv.mafia.engine.Game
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
fun MafiaApp(data: MafiaData) {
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
    var nightOutcome by remember { mutableStateOf<NightOutcome?>(null) }
    var nightOutcomeActions by remember { mutableStateOf<List<NightAction>>(emptyList()) }
    var nightOutcomeNumber by remember { mutableStateOf(0) }
    val context = LocalContext.current
    val activity = context as? Activity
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
            voteViewModel = VoteViewModel(s)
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
    suspend fun openRestored(restored: GameSession) {
        session = restored
        restoredGameId = restored.id
        val phase = restored.state.value.phase
        nightViewModel = if (phase is Phase.Night) NightViewModel(restored) else null
        voteViewModel = null
        boardOpen = false
        appState = appState.startGame()
        if (phase is Phase.Day) openDay(restored)
    }

    // Партию поднимают обратно **один раз** и только если навигация говорит, что она шла:
    // ключ эффекта — сам идентификатор, и повторный проход по той же партии его не запустит.
    LaunchedEffect(restoredGameId) {
        val id = restoredGameId
        // Экран итога из этого исключён: партия там уже закрыта, поднимать её значит
        // открыть мастер ночи на фазе `Finished` — то есть на экране, у которого
        // для этой фазы нет ни одного действия.
        if (id != null && session == null && appState.inGame && appState.screen != Screen.GameOver) {
            GameSession.restore(id, data.archive)?.let { openRestored(it) }
        }
    }

    // §9б: «системная кнопка „назад" внутри партии закрывает лист или доску, и больше
    // не делает ничего». Листы голосования это соблюдали своими обработчиками, доска — нет:
    // она живёт не экраном, а флагом, и общий обработчик при `inGame` молчал. Закрыть её
    // можно было только словом в шапке — а заходят туда каждую ночь, за «Закончить ночь».
    BackHandler(enabled = boardOpen) { boardOpen = false }

    // То же и про карточку партии: она лист над архивом, и «назад» обязано закрывать её,
    // а не уводить из архива, оставив лист висеть в состоянии.
    //
    // Условие включает экран, а не только наличие карточки: карточка переживает уход
    // из архива (её держит `remember` всего приложения), и без этой половины «назад»
    // с главного экрана закрывало бы невидимый лист.
    val cardOpen = gameCard != null && appState.screen == Screen.Archive
    BackHandler(enabled = cardOpen) { gameCard = null }

    // **Жест с корневого экрана приложение не берёт** — и это то, ради чего у Android 16
    // предиктивный «назад» вообще существует. Пока обработчик стоял без этого условия,
    // система не видела жеста ни разу: приложение закрывало себя само, и вместо кадра,
    // где из-под уезжающего окна показывается домашний экран, телефон просто гасил окно.
    // Теперь на корне жест доходит до системы, и она рисует его сама — вместе с возвратом,
    // если палец отпустили на полпути.
    // Кнопкой «назад» (трёхкнопочная навигация) шаг назад делается сразу: предиктивного
    // прогресса у кнопки нет, показывать под ней нечего. Жест ведёт `PredictiveBackHandler`
    // ниже — тот, что рисует уезжающий экран.
    BackHandler(enabled = !boardOpen && !cardOpen && !appState.exitsOnBack) {
        appState = appState.back()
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

                // Состояние перехода живёт отдельно от `AnimatedContent`, потому что его
                // умеет **перематывать** жест назад (`PredictiveBackHandler` ниже). Без
                // жеста оно работает как обычный `AnimatedContent`: экран сменился —
                // переход доигрывается сам.
                //
                // **Пружина передаётся явно, и без неё перехода не было вовсе** — почему
                // именно, объясняет `screenPace` рядом с самим движением.
                val screens = remember { SeekableTransitionState(appState.screen) }
                val screenPace = screenPace(motion, reduced)
                // **Цель ставится без условия, и это не небрежность, а гонка.**
                //
                // Здесь стояло `if (screens.currentState != appState.screen)`, и оно врало:
                // `currentState` у перехода меняется, только когда анимация **доиграла**.
                // Уйти с экрана можно раньше — и тогда условие ложно, `animateTo` не зовётся,
                // а целью перехода остаётся экран, с которого уже ушли. Дальше, по исходнику
                // `animateTo`, следующий переход делает `currentState = oldTargetState`:
                // под новым экраном оказывается тот, брошенный, и всплывает на возврате.
                // Владелец поймал это так: «нажимаешь на статистику, выходишь, потом
                // на архив, выходишь — и появляется экран статистики».
                //
                // Повторный вызов с той же целью безопасен: «If the current targetState is
                // the same as targetState then the current transition animation is
                // continued» — то есть анимация продолжится, а не начнётся заново.
                LaunchedEffect(appState.screen) {
                    screens.animateTo(appState.screen, animationSpec = screenPace)
                }
                val transition = rememberTransition(screens, label = "экран")

                // **Тело экрана — лямбда, а не сразу содержимое `AnimatedContent`.**
                //
                // Предиктивному жесту нужны два экрана разом: текущий, который уезжает
                // за пальцем, и предыдущий, который из-под него показывается. Рисуются
                // они одним и тем же `when`, и второй копии у него быть не должно.
                val screenBody: @Composable (Screen) -> Unit = { currentScreen ->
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
                                seatingViewModel = SeatViewModel.forNewTable(data.settings)
                                appState = appState.go(Screen.Seating)
                            }
                        },
                        onClub = { appState = appState.go(Screen.Club) },
                        onArchive = { appState = appState.go(Screen.Archive) },
                        onStats = { appState = appState.go(Screen.Stats) },
                        onRoles = { appState = appState.go(Screen.Roles) },
                        onSettings = { appState = appState.go(Screen.Settings) },
                    )
                }

                Screen.Settings -> {
                    // **Файл выбирает система, а не приложение.** `CreateDocument` открывает
                    // системный выбор места, и приложению не нужно ни одного разрешения:
                    // оно получает поток на файл, который ведущий назвал сам. Просить доступ
                    // ко всему хранилищу ради одной выгрузки — плата не по счёту.
                    var exportNote: String? by remember { mutableStateOf<String?>(null) }
                    val saveTo = rememberLauncherForActivityResult(
                        ActivityResultContracts.CreateDocument(EXPORT_MIME),
                    ) { target ->
                        // Отмена выбора — не отказ: ведущий передумал, и говорить ему
                        // об этом нечего.
                        if (target == null) return@rememberLauncherForActivityResult
                        scope.launch {
                            exportNote = runCatching {
                                val text = data.export.json(System.currentTimeMillis())
                                context.contentResolver.openOutputStream(target)?.use { out ->
                                    out.write(text.toByteArray())
                                } ?: error("файл не открылся на запись")
                                "Выгружено: ${text.length} знаков"
                            }.getOrElse { failure ->
                                // Отказ называется словами и остаётся на строке: молчащая
                                // выгрузка неотличима от выгрузки, которой не было.
                                "Не выгрузилось: ${failure.message ?: "запись не удалась"}"
                            }
                        }
                    }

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
                        onAbout = { appState = appState.go(Screen.About) },
                        onVoteByCountChange = { on -> scope.launch { settingsViewModel.setVoteByCount(on) } },
                        onExport = { saveTo.launch(EXPORT_NAME) },
                        exportNote = exportNote,
                    )
                }

                Screen.Rules -> RulesScreen(onBack = { appState = appState.back() })

                Screen.About -> {
                    val roles by aboutViewModel.roles.collectAsStateWithLifecycle()
                    // Снимок на открытие: каталог меняется в редакторе ролей, а сюда
                    // возвращаются через этот же экран, то есть заново.
                    LaunchedEffect(Unit) { aboutViewModel.refresh() }

                    AboutScreen(
                        roles = roles,
                        onBack = { appState = appState.back() },
                        onRules = { appState = appState.go(Screen.Rules) },
                        // **Письмо, а не форма.** Форма требует сети и живёт на чужом
                        // сервере; почта уже настроена на телефоне, письмо уходит из
                        // черновиков при первом же интернете, и адрес виден отправителю.
                        //
                        // Тема письма несёт версию: первое, что спрашивают в ответ.
                        onFeedback = {
                            val subject = "${AppIdentity.NAME} ${BuildConfig.VERSION_NAME}"
                            // `setData`, а не `data =`: внутри `apply` имя `data` уже
                            // занято хранилищем приложения, и присваивание молча метило бы
                            // не туда — компилятор поймал, но читателю это тоже видно.
                            val letter = Intent(Intent.ACTION_SENDTO)
                                .setData(Uri.parse("mailto:$FEEDBACK_ADDRESS"))
                                .putExtra(Intent.EXTRA_SUBJECT, subject)
                            // Почтового клиента может не быть вовсе — на планшете без
                            // учётной записи это обычное дело. Тогда экран остаётся
                            // на месте: падать из-за отсутствия почты справка не должна.
                            runCatching { context.startActivity(letter) }
                        },
                    )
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
                                // **Лист, а не экран** (§6). Карточку смотрят и закрывают
                                // подряд по нескольким партиям вечера, и экран стоил бы
                                // каждому такому взгляду ухода из архива и возврата в него —
                                // вместе с пересчётом списка. Тот же довод, которым доска
                                // ночи и карточка игрока стали листами.
                                archiveViewModel.open(entry, clubRoster)?.let { gameCard = it }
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
                        hidden = hostSettings?.hiddenRoles.orEmpty(),
                        onHiddenChange = { role, hide ->
                            scope.launch { settingsViewModel.setRoleHidden(role.id, hide) }
                        },
                    )
                }

                Screen.RoleEditor -> {
                    val editing = roleEditorViewModel.draft
                    if (editing == null) {
                        PlaceholderScreen("Роль", onTap = { appState = appState.back() })
                    } else {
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
                                    if (roleEditorViewModel.save()) appState = appState.back()
                                }
                            },
                            onCancel = {
                                roleEditorViewModel.dismiss()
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
                    val seatingVm = checkNotNull(seatingViewModel) {
                        "Рассадка открыта без прохода через «Новую партию»"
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
                    val setupVm = checkNotNull(tableSetupViewModel) {
                        "Настройка стола открыта без каталога ролей: он снимается на выходе с рассадки"
                    }
                    val seatingVm = checkNotNull(seatingViewModel) {
                        "Настройка стола открыта без рассадки: число игроков приходит оттуда"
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
                    val dealVm = checkNotNull(dealViewModel) {
                        "Раздача открыта без прохода через состав стола"
                    }
                    val seatingVm = checkNotNull(seatingViewModel)
                    // Тот же каталог, которым собран стол: роли уже разложены по местам,
                    // и перечитывать библиотеку на этом шаге нечего.
                    val setupVm = checkNotNull(tableSetupViewModel)

                    GameScreenScale(ScaledGameScreen.DEALING) {
                    DealScreen(
                        state = dealVm.state,
                        catalog = setupVm.catalog,
                        onBack = { appState = appState.back() },
                        // Раздача — единственный момент, когда телефон уходит из рук ведущего,
                        // и единственный, где чужой баннер стоит роли. Спрашивается один раз
                        // за всё время: ответ запоминается любой (§9в).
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
                            val bySeat = dealVm.finish()
                            scope.launch {
                                val id = UUID.randomUUID().toString()
                                data.archive.create(id, startedAt = System.currentTimeMillis())
                                val game = Game(setupVm.catalog)
                                val config = setupVm.tableConfig()
                                game.start(
                                    config,
                                    seatingVm.seats(),
                                    setupVm.state.roster.keys.map(setupVm.catalog::role),
                                )
                                game.assignRoles(bySeat)
                                // Собранный стол и розданные роли пишутся в архив сразу, до первой
                                // ночи: иначе «продолжить партию» после убитого приложения посреди
                                // раздачи вернуло бы ведущего в пустую настройку, а не туда, где он был.
                                data.archive.save(id, game, finishedAt = null)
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
                    val s = session
                    val vm = nightViewModel
                    if (s == null || vm == null) {
                        LostSession(onLeave = ::returnToMain)
                    } else {
                        // Голосование, записанное перед этой ночью, — то самое, где ведущий
                        // мог ошибиться в подсчёте: ошибку замечают за столом через минуту,
                        // когда он уже здесь. Модель того дня жива всю ночь именно за этим,
                        // и снимает она записанное событие (`VoteViewModel.cancel`), а не
                        // круг на экране. Пока ночь не сведена, партия не меняется — значит
                        // голосование так и стоит последним событием, и предложение верно
                        // на любом шаге мастера.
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
                            // Шаг назад по черновику и только по нему: до «Закончить ночь»
                            // в партии не меняется ничего, откатывать нечего (§9в).
                            onBack = vm::previous,
                            onOpenBoard = { boardOpen = true },
                            canFinishNight = vm.finished,
                            // **Ночь сводится отсюда, а не с доски** (§14): доска — журнал,
                            // и открывать её ради действия, к журналу не относящегося, значит
                            // платить два касания за каждую ночь вечера.
                            onFinishNight = {
                                scope.launch {
                                    val night = vm.night
                                    val actionsSnapshot = vm.draft.actions()
                                    val outcome = vm.commit()
                                    nightOutcome = outcome
                                    nightOutcomeActions = actionsSnapshot
                                    nightOutcomeNumber = night
                                    boardOpen = false
                                    appState = appState.go(Screen.NightSummary)
                                }
                            },
                            // Партия возвращается в тот день, а мастер этой ночи отбрасывается:
                            // ночь ещё не началась, и черновик, собранный по столу, в котором
                            // жив другой набор игроков, был бы черновиком не этой ночи.
                            onUndoVote = {
                                votedDay?.let { voteVm ->
                                    scope.launch {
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
                    val s = session
                    val vm = nightViewModel
                    val outcome = nightOutcome
                    if (s == null || vm == null || outcome == null) {
                        LostSession(onLeave = ::returnToMain)
                    } else {
                        val gameState by s.state.collectAsStateWithLifecycle()
                        GameScreenScale(ScaledGameScreen.NIGHT_SUMMARY) {
                            NightSummaryScreen(
                                night = nightOutcomeNumber,
                                outcome = outcome,
                                actions = nightOutcomeActions,
                                players = gameState.players,
                                names = seatNames,
                                catalog = s.catalog,
                                // Род читается из клуба сейчас, а не из партии, — как и в раскрытии.
                                // У гостя записи в клубе нет вовсе, и разбор скажет о нём без рода,
                                // а не мужским по умолчанию.
                                genders = gendersBySeat(s.events, clubRoster),
                                onCancel = {
                                    scope.launch {
                                        vm.cancel()
                                        nightOutcome = null
                                        appState = appState.go(Screen.Night)
                                    }
                                },
                                onContinue = {
                                    scope.launch {
                                        if (s.winState() != WinState.Continue) {
                                            s.finish(System.currentTimeMillis())
                                            appState = appState.finishGame()
                                        } else {
                                            nightOutcome = null
                                            openDay(s)
                                        }
                                    }
                                },
                            )
                        }
                    }
                }

                Screen.Vote -> {
                    val s = session
                    val vm = voteViewModel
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
                        LaunchedEffect(hostSettings?.voteByCount, vm.ui.round) {
                            vm.setByCount(hostSettings?.voteByCount == true)
                        }

                        GameScreenScale(ScaledGameScreen.VOTE) {
                        VoteScreen(
                            day = vm.day,
                            ui = vm.ui,
                            players = vm.players,
                            names = seatNames,
                            onSetVoters = vm::setVoters,
                            onSetVotes = vm::setVotes,
                            onFinishRound = { vm.finishRound() },
                            onAnswerRaiseAll = { vm.answerRaiseAll(it) },
                            onPutSkipToCity = { vm.putSkipToTheCity(it) },
                            onContinue = {
                                scope.launch {
                                    vm.commit()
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
                            onCancel = { scope.launch { vm.cancel() } },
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
                            onFoul = { seat, reason -> scope.launch { s.giveFoul(seat, reason) } },
                        )
                        }
                    }
                }
                Screen.GameOver -> {
                    val s = session
                    if (s == null) {
                        PlaceholderScreen("Итог партии", onTap = { returnToMain() })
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
                                    session = null
                                    appState = AppState(screen = Screen.Archive, backStack = listOf(Screen.Main))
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

                // **Предиктивный «назад» внутри приложения — тем же переходом, который
                // экран играет и без жеста.**
                //
                // Системе жест отдан только на корневом экране: оттуда уходят из приложения,
                // и что показать за ним, знает она (`AppState.exitsOnBack`). Внутри показать
                // предыдущий экран может только приложение — под «Ролями» стоит главный,
                // и никакой системе об этом не известно.
                //
                // **Экран не рисуется вторым слоем, а перематывается.** Слоями это и было
                // сделано сперва: под уезжающим экраном собирался предыдущий, а после жеста
                // его собирал заново `AnimatedContent` — то есть дважды. Владелец увидел
                // ровно это: «если делать длительный возврат через жест, то повторно
                // проигрывается анимация появления контента». Композиция была вторая, и всё,
                // что играет при появлении экрана, играло по второму разу.
                //
                // `SeekableTransitionState` перематывает **тот же** переход пальцем:
                // экран возврата собирается один раз и остаётся собранным, когда жест
                // завершится. Отпустили на полпути — переход отматывается назад, и ничего
                // не произошло.
                val under = appState.backStack.lastOrNull()

                PredictiveBackHandler(enabled = under != null && !boardOpen && !cardOpen) { events ->
                    val target = under ?: return@PredictiveBackHandler
                    // Направление ставится до первого кадра: `motion` считается по паре
                    // состояний, а состояние меняется только в конце жеста — без этой строки
                    // возврат играл бы движением «вперёд».
                    motion = screenMotion(appState, appState.back())
                    try {
                        // Прогресс берётся у события напрямую и линейно — так этот жест
                        // описан у Google («Access the progress of a back gesture»):
                        // `backEvent.progress` уже нормирован системой от нуля до единицы,
                        // и второй раз его пересчитывать не по чему. Прежде здесь считалась
                        // доля по `touchX`, чтобы экран шёл ровно за пальцем; с уменьшением
                        // вместо разъезда вбок это лишнее — сжимается экран на месте.
                        events.collect { screens.seekTo(it.progress, target) }

                        // **Состояние меняется сразу, а не после того, как доиграет
                        // анимация.** Здесь стоял `animateTo` перед этой строкой, и триста
                        // миллисекунд доводки приложение жило в старом состоянии: всё,
                        // что ведущий нажимал в эти миллисекунды, применялось к экрану,
                        // с которого он уже ушёл. Владелец поймал это так: «нажимаешь
                        // на статистику, выходишь, потом на архив, выходишь — и появляется
                        // экран статистики». Так и было: «Архив» открывался от «Статистики»,
                        // и она оставалась в стеке возврата.
                        //
                        // Доводить переход отдельно не нужно: `LaunchedEffect` выше видит
                        // новый экран и продолжает ту же анимацию с той доли, на которой
                        // её оставил палец.
                        appState = appState.back()
                    } catch (cancelled: CancellationException) {
                        // Палец отпущен на полпути: перемотка возвращается туда, откуда шла.
                        screens.animateTo(appState.screen, animationSpec = screenPace)
                        throw cancelled
                    }
                }

                transition.AnimatedContent(
                    transitionSpec = { transitionFor(motion, density, reduced).using(SizeTransform(clip = false)) },
                ) { currentScreen ->
                    // **Экран непрозрачен.** `Surface` стоит выше и красит оба экрана перехода
                    // одной подложкой: пока они разъезжаются, уходящий читается сквозь
                    // приходящий, и на кадре видно два списка разом. Фон переезжает вместе
                    // со своим экраном, а при кроссфейде гаснет вместе с ним — прозрачность
                    // накладывается на слой целиком.
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(LocalMafiaColors.current.ground),
                    ) {
                        screenBody(currentScreen)
                    }
                }
            }

            // **Карточка партии — лист поверх архива** (§6), той же породы, что доска ночи.
            // Своего экрана у неё больше нет, и вместе с экраном ушёл вопрос возврата:
            // лист закрывается свайпом, касанием полоски и системным «назад», а кнопка
            // «Назад» четвёртым способом только объясняла бы три остальных.
            //
            // Живёт вне ветки `when` по той же причине, что и доска: экран под ним обязан
            // остаться собранным, иначе архив пересчитает список на каждый взгляд в карточку.
            RisingSheet(visible = cardOpen, onDismiss = { gameCard = null }) {
                gameCard?.let { card -> GameCardScreen(card = card) }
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
private fun LostSession(onLeave: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "Партия не открылась",
            style = MafiaType.cue,
            color = LocalMafiaColors.current.text,
            textAlign = TextAlign.Center,
        )
        Text(
            text = "Она цела и лежит в архиве. Открой её кнопкой «Продолжить партию».",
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
