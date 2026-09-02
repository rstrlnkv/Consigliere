# Аудит «Мафии» — ночной прогон 2026-09-02

Ветка `agent/night-run`, точка отсчёта — `9c8d9a0`. Только чтение; ничего из найденного
здесь не исправлено, кроме одного пункта, помеченного **исправлено в `7b68d49`** (это тот
дефект, ради которого прогон и был). Всё остальное — на решение владельца: в правилах игры
цена ошибки выше пользы ночного фикса.

**Второй прогон 2026-09-02, по решению владельца «исправляй всё».** Состояние пунктов:

| пункт | итог |
|---|---|
| 1.1, 1.6, 1.7, 2.7 (правило владельца), 2.8, 3.2, 3.3, 3.4, 3.5, 3.6, 3.7, 3.8, 3.9, 3.10, 3.11, 3.12 | исправлено в `83b507c` (движок) |
| 1.2, 1.4, 1.5, 2.2, 2.3, 2.6, 2.11, 3.13, 3.14, 3.17 | исправлено в `3fea6c2` |
| 1.3, 2.5, 2.10 | исправлено в `9686801` (черновики в `rememberSaveable`) |
| 2.4, 3.15 (шапка ночи и слот раздачи), 3.16, 3.18 | исправлено в `ccf78cc`; замеры `controlsFit`/`roundSlots` — composable-функции, в `remember` не заворачиваются, оставлены |
| 2.9 | не дефект по решению владельца: ничья допустима |
| 3.1 | дамп убран из ветки и из игнора (`6ebe002`); из истории — только переписыванием, ждёт команды |
| 2.1 | исправлено ещё в первом прогоне (`7b68d49`) |

Номера строк в `MafiaApp.kt` даны **по состоянию `9c8d9a0`**: коммит `7b68d49` добавил
в этот файл 27 строк после `returnToMain` (около строки 187) и ещё 11 ниже, всё остальное
не двигал. В прочих файлах строки актуальны.

---

## 0. Карта приложения

**Точка входа.** `MainActivity` (`app/src/main/kotlin/me/strlnkv/mafia/app/MainActivity.kt:25`)
— единственная Activity, `portrait`, без `configChanges`. `setContent { MafiaTheme { MafiaApp(data) } }`
(`:103-107`). `data` — синглтон `MafiaData.create(applicationContext)` (`data/.../DataModule.kt:34-40`).

**Навигация.** Библиотеки нет. Текущий экран и стек — `data class AppState(screen, backStack, inGame, leaving)`
(`AppState.kt:99`), в `rememberSaveable` (`MafiaApp.kt:123`). Экраны переключает
`AnimatedContent(targetState = appState.screen)` (`MafiaApp.kt:306`) с `when` на 16 веток;
движение выбирает `screenMotion` (`common/ScreenMotion.kt:73`) по паре состояний, а собирает
`transitionFor` (`common/ScreenTransitions.kt:37`). Это единственные два `rememberSaveable`
в приложении (второй — `restoredGameId`, `:124`).

**Состояние экранов.** «ViewModel»-ы — обычные классы, не `androidx.lifecycle.ViewModel`.
Семь справочных создаются один раз `remember { }` на корне (`MafiaApp.kt:127-135`): `Main`, `Club`,
`Archive`, `RoleEditor`, `Stats`, `Settings`, `About`. Игровые — по месту: `SeatingViewModel` на
«Новая партия» (`:330`), `TableSetupViewModel` на выходе с рассадки (`:522-528`), `DealViewModel`
на «Дальше» из стола (`:556`), `NightViewModel` на каждую ночь (`:209, :228`), `VoteViewModel`
на каждый день (`:205`). Все они — `remember { mutableStateOf(null) }` (`:154-167`).

**Партия.** `GameSession` (`GameSession.kt:27`) = `engine.Game` + `GameArchive`; живёт в
`remember` (`MafiaApp.kt:125`). Каждый ход через `record {}` (`GameSession.kt:110-124`): сперва
мутация движка, потом `archive.save` — весь лог событий заново сериализуется в колонку
`games.events` (`GameArchive.kt:65-78`), и только после записи публикуется `_state`. Лог
персистится **после каждого хода**. Восстановление — `LaunchedEffect(restoredGameId)`
(`MafiaApp.kt:237-245`) → `GameSession.restore`.

**Данные.** Room `mafia.db` v4: `players`, `games` (лог JSON-строкой), `custom_roles`. DataStore
`host_settings`. Клуб на корне — подпиской (`MafiaApp.kt:156, :163`); архив, статистика, клуб,
роли — снимком `observeAll().first()` на открытие экрана.

**Движок.** `:engine` без `android.*` (закрыто `PurityTest`). Партия — лента `GameEvent`,
состояние — свёртка `GameReducer`; фасад `Game` отказывает громко, `EventCodec` отказывается
читать новее себя. Ночь: `NightPlanner` (порядок) → `NightResolver` (блоки → проверки → защита
→ выстрелы); день: `VoteResolver`; победа: `WinChecker`.

---

## 1. Ломает игру

### 1.1. Фракция из двух и более членов может выстрелить в две цели за одну ночь
`engine/src/main/kotlin/me/strlnkv/mafia/engine/Game.kt:241-246`:
```kotlin
val twice = actions.groupingBy { it.actorSeat to it.abilityIndex }.eachCount()
    .filterValues { it > 1 }.keys
```
Единственность заявки считается по **месту**, а не по шагу плана: две заявки на один
FACTION-шаг от разных мест проходят. `NightResolver.kt:93-95` и `:170-173` схлопывают
выстрелы по паре (фракция, цель) — разные цели дают два выстрела.
Сценарий: дон — 1, мафия — 2 и 3. `commitNight([NightAction(2, MAFIA, 0, 5), NightAction(3, MAFIA, 0, 6), NightAction(1, DON, 1, 4)])`
— все проверки `requireNightIsPlayable` проходят, в архив едет ночь с двумя трупами.
С экрана недостижимо (`app/.../night/NightDraft.kt:68-78` строит на FACTION-шаг одну заявку),
но `FacadeFuzzTest.kt:110-111` портит заявку **того же** места, а `legalNight` берёт на шаг одного
актора — этот случай не гоняется никем.

### 1.2. `Activity.display` — API 30 при `minSdk 26`: падение в `onCreate` на Android 8–10
`app/src/main/kotlin/me/strlnkv/mafia/app/MainActivity.kt:117-119`:
```kotlin
private fun requestHighestRefreshRate() {
    val display = display ?: return
```
`Context.getDisplay()` добавлен в API 30; зовётся без проверки `SDK_INT` из `onCreate` (`:101`).
На устройстве с API 26–29 — `NoSuchMethodError` до первого кадра. Соседние вызовы того же
класса защищены (`:50`, `:131`), этот — нет. `ApiLevelTest` ловит только `java.time`;
lint в сборке не настроен, `NewApi` никто не видит.

### 1.3. Пересоздание Activity или смерть процесса на рассадке, столе или раздаче — крэш
`MafiaApp.kt:489`, `:536`, `:539`, `:569`:
```kotlin
Screen.Seating -> {
    val seatingVm = checkNotNull(seatingViewModel) { "Рассадка открыта без прохода через «Новую партию»" }
```
Модели в `remember` (`:154, :164, :165`) гибнут с Activity, а экран сохранён в
`rememberSaveable` — `SCREEN_NAMES` включает `seating`, `table-setup`, `dealing`
(`AppState.kt:59-61`), и `ScreenSaverTest.kt:62` требует, чтобы `Screen.Seating` восстанавливался.
После восстановления ветка получает `null` → `IllegalStateException` в композиции.
Триггеры (манифест без `configChanges`): смена системного размера шрифта, **смена тёмной темы
по расписанию «от заката»** (приложение тёмное, но `uiMode` всё равно пересоздаёт Activity —
а играют вечером), язык, «размер экрана», складной телефон, split-screen, убийство процесса
в фоне. На раздаче ещё дороже: `DealViewModel.appAssignments` (`DealViewModel.kt:229-232`)
только в памяти, в архиве до `onFinish` ничего нет — розданные роли теряются.

### 1.4. Двойное нажатие «Дальше» / «Закончить ночь» — второй commit падает в движке
`MafiaApp.kt:750-766`: `scope.launch { vm.commit(); if (s.winState() != ...) }`.
`VoteViewModel.commit()` (`VoteViewModel.kt:161-169`) ставит `committed = true` **после**
`session.commitVote(...)`, который ждёт запись в базу. Второй тап в эту щель: `check(!committed)`
проходит, фаза уже `Night` → `Game.kt:266-269` бросает `IllegalStateException("Голосование
возможно только днём…")` в `rememberCoroutineScope` без обработчика. То же на доске:
`onFinishNight` (`MafiaApp.kt:859-870`) → `NightViewModel.commit()` (`NightViewModel.kt:280-284`)
→ `Game.kt:173-174`. `MafiaButton` (`Buttons.kt:176-198`) защиты от повторного нажатия не имеет.
В темноте ведущий нажимает дважды, потому что первый тап «не сработал» за 50 мс записи.

### 1.5. Любая ошибка записи или чтения архива — крэш, а не сообщение
`GameSession.kt:114-120` откатывает ход и перебрасывает исключение; все вызывающие — голые
`scope.launch { s.giveFoul(...) }` (`MafiaApp.kt:781`), `scope.launch { vm.commit() ... }` (`:751`)
без `try`. `SQLiteFullException` посреди ночи = падение приложения. Отдельно восстановление
`MafiaApp.kt:242-243`: `GameSession.restore` бросает на записи новее сборки или с битым JSON
(`GameArchive.kt:92-94`); `MainViewModel.resume` и `ArchiveViewModel.resume` это ловят,
`LaunchedEffect` — нет. Откат на старую сборку при `inGame=1` → крэш при каждом открытии
из недавних. Это класс «одна плохая запись убивает экран» из `grabli.md`, только убивает
приложение целиком.

### 1.6. `finish()` принимается до раздачи и пишет победу красных на стол без ролей
`engine/.../Game.kt:345-348`: `val win = winState(); check(win != WinState.Continue)`.
`WinChecker.kt:32`: `if (black == 0 && neutral == 0) return WinState.Won(Faction.RED)` — место
без роли ни за кого не играет, нерозданный стол читается как победа красных. `ending()` держит
флаг `dealt` (`Game.kt:369-374`), `finish()` — нет. Сценарий: `start(...)`, `finish()` → лента
`[TableSet, GameFinished(RED)]`, `ending() == null`. `GameEndingTest.kt:132-143` `finish()` не зовёт.
Из приложения недостижимо, но это фасад, который обязан отказывать громко.

### 1.7. До раздачи нельзя ни удалить игрока, ни дать фол; после решившей ночи — тоже
`Game.kt:165-168`: `check(win == WinState.Continue) { "Партия решена ($win)…" }` — в
`RoleAssignment` `winState()` уже `Won(RED)` (п. 1.6), в `Setup` — `Draw`. Игрок матерится во
время раздачи → `giveFoul(3, ABUSE)` → `IllegalStateException("Партия решена (Won(RED))…")`.
`removePlayer` (`:114`) так же. И `giveFoul` начинается с `requirePlayable()` (`:138-139`):
ночь дала паритет, место 6 разговаривало ночью — `NIGHT_CONTACT` записать нельзя, в статистику
он не попадёт.

---

## 2. Портит UX

### 2.1. **Исправлено в `7b68d49`.** Первое открытие «Игроков», «Ролей», «Архива», «Статистики» — пустой кадр и список, въезжающий посреди перехода
`MafiaApp.kt:419-420` (и `:369-370`, `:401-404`, `:436`):
```kotlin
val clubState by clubViewModel.state.collectAsStateWithLifecycle()
LaunchedEffect(Unit) { clubViewModel.refresh() }
```
Модель начинает с `ClubUiState()` (`ClubViewModel.kt:78`), экран до `loaded` рисует одну
шапку (`ClubScreen.kt:137`; `ArchiveScreen.kt:114`; `StatsScreen.kt:83`; `RoleListScreen.kt:122`),
а `refresh()` идёт уже под входным переходом `AnimatedContent` (`MafiaApp.kt:306`). Замер на
эмуляторе: кадр с одной шапкой держался ~110 мс, под ним до голого фона гасло главное меню.
При втором заходе модель держит прошлый снимок — экран приезжает целиком. Подробно — `REPORT.md`.

### 2.2. «О приложении» — то же самое, не исправлено
`settings/AboutViewModel.kt:22`: `private val _roles = MutableStateFlow<Int?>(null)`;
`MafiaApp.kt:359-364` — `LaunchedEffect(Unit) { aboutViewModel.refresh() }`. Число ролей
приходит после первого кадра и подменяется на лету. Тот же класс, что 2.1; экран не входил
в задачу, поэтому не тронут. Лечится тем же `openLoaded` в `onAbout` (`MafiaApp.kt:355`).

### 2.3. На время перехода уходящий игровой экран превращается в «Партия не открылась»
Состояние обнуляется в том же обработчике, что и смена экрана, а `AnimatedContent` держит
уходящий экран в композиции и перекомпонует его:
- `MafiaApp.kt:674-676` — `nightViewModel = null; …; appState = appState.go(Screen.Vote)` →
  уходящая `Screen.Night` попадает в `if (s == null || vm == null) LostSession(...)` (`:642-643`);
- `:719-720` — `nightOutcome = null; openDay(s)` → уходящий `NightSummary` показывает
  `LostSession` (`:692-693`); в ветке `firstDayNoVote` между ними ещё и `s.endDay()` (`:208`)
  ждёт запись в базу;
- `:755-756` — `voteViewModel = null; appState = appState.finishGame()` → уходящий `Vote` (`:731-732`);
- `:808-809`, `:817-821` — `session = null` → уходящий `GameOver` рисует `PlaceholderScreen`.
Пружины переходов 200–380 stiffness — это 300–500 мс текста «Она цела и лежит в архиве…»
каждую ночь, под кроссфейдом. Прямо относится к этапу 3: любой переход между фазами сейчас
анимирует не два экрана, а экран и заглушку.

### 2.4. Архив, статистика, клуб декодируют и переигрывают все партии на главном потоке
`ArchiveViewModel.kt:181, :233-235` (`archive.loadEvents` → `Game.from(events)`),
`StatsViewModel.kt:109-110`, `ClubViewModel.kt:119-122`. `GameArchive.loadEvents`
(`GameArchive.kt:85-88`) делает `EventCodec.decode` **после** возврата из suspend-запроса Room,
то есть на диспетчере вызывающего — `rememberCoroutineScope` = Main. `Dispatchers`/`withContext`
в `app` и `data` не встречаются ни разу. Стоимость линейна по архиву, и три экрана делают это
независимо. После `7b68d49` эта работа стоит **между касанием и началом перехода** — на большом
архиве кнопка будет казаться залипшей. Лечится `withContext(Dispatchers.Default)` вокруг
свёртки в `refresh()` (одна правка на модель) — в задачу не входило.

### 2.5. После пересоздания Activity партия цела, но ночь и день начинаются заново
`openRestored` (`MafiaApp.kt:224-233`) всегда собирает новый `NightViewModel` — черновик ночи
(`NightViewModel.kt:94`) только в памяти; `VoteController.playedRounds` (`VoteController.kt:60`)
— тоже; `nightOutcome` (`MafiaApp.kt:174`) — тоже, и после восстановления в `Day` разбор ночи
ведущий уже не увидит (`:232` → сразу голосование). Триггеры — те же, что в 1.3.

### 2.6. Заглушки «… — экран впереди» доступны пользователю
`MafiaApp.kt:929`. Показываются: на `GameOver` после смерти процесса (`inGame=false`,
`AppState.kt:135`; условие `:242` не выполняется) — «Итог партии — экран впереди» (`:789`);
на `GameCard` (`:412`, `gameCard` в `remember :144`); на `RoleEditor` (`:458`).

### 2.7. Единственный живой член фракции, заблокированный красоткой, всё равно стреляет
`engine/.../NightResolver.kt:44-46`: `ability(action, catalog).actor == Actor.FACTION || action.actorSeat !in blocked`.
Довод «стреляет вся фракция, а не один игрок» верен при двух и более членах; когда живой
член один, «вся фракция» и есть он. Закреплено `NightResolverBlockTest.kt:24-36` — решение
осознанное, но за столом читается как ошибка. Вопрос владельцу правил.

### 2.8. Самодельная чёрная роль с проверкой на индексе 0 получает отказ на законной ночи
`Game.kt:241`: ключ `it.actorSeat to it.abilityIndex`. FACTION-заявка несёт `roleId`
представителя шага (`:249-252`) и его индекс. Роль «Консильери» (BLACK, `[check, attack(FACTION)]`)
подаёт `(4, MAFIA, 0, 7)` и `(4, consigliere, 0, 8)` → «Одна способность ходит за ночь один раз».
Встроенные роли не задевает (у дона атака на 0, проверка на 1).

### 2.9. «Поднимать всех» может увести весь стол
`VoteResolver.kt:58-59`: `if (raiseAll) unprotected(state, candidates.sorted())` без оглядки
на число живых. Трое живых, дважды 1–1–1, «да» → `NO_ONE_ALIVE`, ничья. Нужно ли правило
«поднятие не проводится, если кончает партию» — вопрос к регламенту.

### 2.10. Черновики форм не переживают пересоздание Activity
Единственные `rememberSaveable` — навигация. Форма игрока (`ClubScreen.kt:92-100`), строки
рассадки (`SeatingScreen.kt:686, :701`), форма роли (`RoleEditorViewModel.kt:49`) — в памяти.

### 2.11. `BackHandler` включён всегда — на главном экране нет предиктивного «назад»
`MafiaApp.kt:253-255`: `BackHandler(enabled = !boardOpen) { appState = appState.back() }`.
С `targetSdk 37` предиктивный back включён по умолчанию, но пока зарегистрирован колбэк,
система анимацию «на домашний» не показывает; приложение закрывается через
`LaunchedEffect(appState.leaving) { activity?.finish() }` без превью. На `Main` с пустым
стеком обработчик надо выключать. См. этап 3, `MOTION_SPEC.md` §A2.

---

## 3. Технический долг

### 3.1. В истории репозитория лежит дамп кучи на 848 МБ
`java_pid2443.hprof` в корне, добавлен коммитом `ee0aa3e` («perf(app): лист двигает слой…»),
`git ls-files` его видит, `.gitignore` — нет. `size-pack` репозитория — 906 MiB. Каждый клон и
каждая рабочая копия тащат его; в `.gitignore` нужна строка `*.hprof`, а из истории его
убирает только переписывание (что запрещено этому прогону — не тронуто).

**Откуда он берётся — воспроизведено этой ночью.** `./gradlew :app:assembleRelease` падает
на `:app:mergeExtDexRelease` с `java.lang.OutOfMemoryError: Java heap space` в D8: в
`gradle.properties` нет `org.gradle.jvmargs`, демон живёт на умолчании (512 МБ), а демон
при OOM пишет дамп кучи **в корень проекта** — так появился и `java_pid2443.hprof`, и мой
`java_pid83911.hprof` (758 МБ, удалён, в коммит не попал). Debug-сборка проходит, потому что
не сливает dex. Лечится одной строкой `org.gradle.jvmargs=-Xmx3g` в `gradle.properties`
(не «поднятие версии», но и не в задаче прогона — не тронуто); с `GRADLE_OPTS=-Dorg.gradle.jvmargs=-Xmx3g`
release собирается — см. `REPORT.md`.

### 3.2. `commitVote` проверяет только последний круг
`Game.kt:274` → `VoteResolver.kt:20-21` читает `rounds.last()`. `commitVote([VoteRound([], {3: 5, 5: 1}), VoteRound([5], {5: 4})])`
записывает перестрелку, которой по правилам не было. С экрана недостижимо (`VoteController.kt:198-206`),
но «невозможное состояние в архив попадать не должно» здесь не проведено.

### 3.3. `finish()` можно вызвать дважды — в ленте два `GameFinished`
`Game.kt:345-348` не проверяет `state.phase != Phase.Finished`; `undo()` снимет одно из двух,
партия останется закрытой.

### 3.4. Состав с нулевым или отрицательным числом мест роли собирается, но не раздаётся
`RosterValidator.kt:25` считает только сумму; `Game.kt:97-98` сверяет `eachCount`, который
нулей не производит — любой `assignRoles` падает. Отрицательное число уронит `RoleDealer.kt:9`.
Приложение нули вычищает (`TableSetupViewModel.kt:75`), движок — нет.

### 3.5. Повтор идентификатора роли внутри одного списка проглатывается молча
`RoleCatalog.kt:51`: `all.associateBy { it.id }` — последняя побеждает; `withCustom` (`:68`)
сверяет только с существующими. Партия из архива с двумя `sheriff` читается по последней.

### 3.6. Фасад не связывает `roles` из `start` с каталогом, которым играет
`Game.kt:72` проверяет стол по `RoleCatalog.of(roles)`, ночь считает по `this.catalog` (`:18, :214`),
архив переигрывается по `RoleCatalog.of(start.roles)` (`:405`). Разойдутся — живая партия
и её архив дадут разные исходы молча.

### 3.7. `Phase.Vote` никогда не наступает
`GameState.kt:47` — ни одна ветка `GameReducer` её не производит; мёртвая ветка типа.

### 3.8. KDoc `Foul.kt:11-12` врёт про дисквалифицирующий фол
«Не прибавляют счёт» — `GameReducer.kt:63, 67` прибавляет всегда, `FoulTest.kt:109` это закрепляет.

### 3.9. Кодек: незнакомый тип события при версии ≤ текущей падает сырым `SerializationException`
`EventCodec.kt:26-29` — версия только ворота «новее — отказ»; `EventCodecTest.kt:276-293`
закрывает только тот случай.

### 3.10. Стол из нуля мест собирается и «закрывается ничьей»
`Game.kt:39-73` не требует `seats.isNotEmpty()`.

### 3.11. `ending()` пересчитывает всю ленту при каждом вызове
`Game.kt:367-377`.

### 3.12. Число голосов не ограничено числом живых
`VoteResolver.kt:101-104` есть, `Game.commitVote` не зовёт; решение записано (`:90-99`).

### 3.13. Заведение партии — два несвязанных write, осиротевшая строка не удаляется
`MafiaApp.kt:589-602`: `archive.create` → `game.start` → `archive.save`. Крэш между ними
оставляет строку с `events = "[]"`; `unfinished()` вернёт её «Продолжить» с ошибкой, в архиве
она `Unreadable` и `deletable = false` (`ArchiveViewModel.kt:82`) навсегда. `GameArchive.save`
(`GameArchive.kt:65-78`) — `byId` + `upsert` без транзакции. Два быстрых фола (`MafiaApp.kt:781`)
при ошибке откатят `game.undo()` (`GameSession.kt:117`) чужой ход.

### 3.14. Чтение `StateFlow.value` в композиции
`MafiaApp.kt:657, :699, :851` — не snapshot-состояние; спасает перекомпозиция по другим причинам.

### 3.15. Замер текста на каждую перекомпозицию
`NightScreen.kt:281, :293-294, :172, :184-186`; `DealScreen.kt:163-166`; `VoteScreen.kt:296, :319`.

### 3.16. Ключи списков
`NightBoard.kt:214 itemsIndexed(pipeline)` без `key`.

### 3.17. `enableEdgeToEdge` до `super.onCreate`
`MainActivity.kt:40-44`; комментарий ссылается на шаблоны androidx, где вызов после.

### 3.18. Lint красный и никем не гоняется
`./gradlew :app:lintDebug` на `9c8d9a0` падает: 6 ошибок — `NewApi` (п. 1.2, `ContextWrapper#getDisplay`,
API 30 при min 26), `StateFlowValueCalledInComposition` ×3 (п. 3.14), `ContextCastToActivity` ×2
(`MafiaApp.kt:177`, `DealScreen.kt:84` — Compose даёт `LocalActivity`). Плюс `ObsoleteSdkInt`
(`mipmap-anydpi-v26` при `minSdk 26`) и `UnusedResources` (`R.drawable.ic_notification`).
В `app/build.gradle.kts` нет `lint { }`, в `test`/`assemble` lint не входит — ошибки живут незамеченными.
Отчёт: `app/build/reports/lint-results-debug.html`.

---

## Проверено и верно (коротко)

- Порог фолов `count >= foulLimit` без off-by-one; мёртвое место не ходит, не цель, не голосует,
  не считается в победе; смерть записывается один раз.
- Ночь: блок → проверка → защита → атака; блок неблокируем; разовая способность тратится под
  блоком; доктор не лечит одно место две ночи подряд; `Death.by` только у одиночной атаки.
- `WinChecker`: все четыре исхода; проверка победы перед каждым ходом (`requirePlayable`).
- Голосование: нулевой круг, перестрелка, «поднимать всех», отказ города, `firstDayNoVote`;
  адвокат не обходится.
- Room: все DAO suspend/Flow; нет `allowMainThreadQueries`, `runBlocking`, `GlobalScope`;
  миграции 1→4 без destructive; DataStore с `ReplaceFileCorruptionHandler`.
- Контекст не течёт: `MafiaData` держит `applicationContext`; `collectAsState` без `WithLifecycle`
  — ноль вхождений; `ContentObserver`, `ToneGenerator`, `FLAG_SECURE`, яркость — снимаются.
- Устаревших API (`onBackPressed`, `SYSTEM_UI_FLAG_*`, `FLAG_FULLSCREEN`) нет.
- Шрифты локальные (`res/font`, `Fonts.kt:33-50`), `windowBackground = @color/ground`
  (`themes.xml:6`), корень — `Surface(color = background)` (`MafiaApp.kt:281`), `values-night`
  нет и не нужен — тема одна.
