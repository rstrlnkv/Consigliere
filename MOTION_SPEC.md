# План движения под Android 16 — «Мафия», пульт ведущего

> **Состояние на 2026-09-03: движения в приложении нет.** Вторая редакция собрана по этой
> спеке и владельцем забракована — дефекты переходов остались. Всё движение снято целиком
> (замок `theme/NoMotionTest.kt`), и следующий заход начинается с пустого места, а не
> с правки существующего.
>
> Спека оставлена как **план и как список того, что уже не сработало** — особенно §10.
> Прежде чем заводить движение снова, прочитать §10 и понять, чем новая редакция
> отличается от четырёх прежних и от пятой.

Этап 3 ночного прогона 2026-09-02. Код основного приложения не тронут; единственный код
этого этапа — стенд `Motion Lab` в `app/src/debug` (см. §6).

## 0. Что реально прочитано

**Редакция вторая, 2026-09-02, вечер.** Первая редакция этой спеки описывала движение,
которое владелец забраковал: собранная по ней сборка принесла те же дефекты жеста «назад»
и переходов, что были до переделки. Решение владельца по второму заходу:

1. **Жест «назад» отдан системе.** Приложение не ведёт экран за пальцем — нигде.
2. Объём движения — группы A и B целиком, кроме отменённого этим решением.

Разбор документации перечитан заново в этот же вечер; ниже — то, что прочитано сегодня
и что решает дело.

| Страница | Что взято |
|---|---|
| `developer.android.com/guide/navigation/custom-back/predictive-back-gesture` | **Решающее:** «If your app enables an `OnBackPressedCallback` or an `OnBackInvokedCallback` with `PRIORITY_DEFAULT` or `PRIORITY_OVERLAY`, the predictive back animations don't run and you must handle the back event». `PRIORITY_SYSTEM_NAVIGATION_OBSERVER` (Android 16+) не потребляет событие — но и навигацию им не сделать |
| `developer.android.com/develop/ui/compose/system/predictive-back-setup` | «Predictive back and system animations are enabled by default»; «Intercepting back at the root activity (e.g. `MainActivity.kt`) disables the back-to-home animation, and intercepting back at an Activity disables the cross-activity animation» |
| `developer.android.com/about/versions/16/behavior-changes-16` | «For apps targeting Android 16 (API level 36)… the predictive back system animations (back-to-home, cross-task, and cross-activity) are enabled by default. Additionally, `onBackPressed` is not called and `KEYCODE_BACK` is not dispatched anymore» |
| `developer.android.com/guide/navigation/navigation-event/handle-back` | Новый слой `NavigationEventHandler` / `NavigationBackHandler` / `NavigationEventState` (`progress`, `swipeEdge`). Оговорка оттуда же: «if you're already using a navigation library with built-in Predictive Back support, like Navigation 3, use that instead of implementing the guidance here» |
| `developer.android.com/develop/ui/compose/animation/choose-api` | Дерево выбора: `AnimatedVisibility` — появление, `AnimatedContent` — смена содержимого, `animate*AsState` — одно значение, `updateTransition` — зависимые значения, `animateItem()` — списки, `Animatable` — жест |
| `developer.android.com/develop/ui/compose/lists` | «It is important to provide a key to each item to ensure `animateItem()` works as expected»; параметры `fadeInSpec`, `placementSpec`, `fadeOutSpec` |

**Вывод, из которого растёт вся вторая редакция.** Системной анимации возврата **внутри**
одной Activity не существует: back-to-home, cross-task и cross-activity — это переходы между
задачами и активностями, а у приложения одна Activity и экраны внутри неё. Как только
приложение включает `BackHandler`, чтобы снять свой экран со стека, системная анимация этого
события не играет — по прямому тексту документации. Значит выбор ровно из двух:

- **приложение рисует возврат само** — то есть перехватывает жест и ведёт экран за пальцем.
  Это делалось четырежды и четырежды ломалось (§10);
- **приложение жест не трогает.** На корне обработчика нет вовсе — система играет back-to-home
  сама. Внутри приложения обработчик снимает экран со стека, и движение играет не жест,
  а **последствие**: состояние сменилось, `AnimatedContent` отыграл переход. Палец к этому
  движению не привязан.

Взято второе.

---

Прочитанное в первом прогоне (2026-09-02, ночь), в силе:

| Страница | Что взято |
|---|---|
| https://developer.android.com/about/versions/16/features | `PRIORITY_SYSTEM_NAVIGATION_OBSERVER`, `SystemOnBackInvokedCallbacks.finishAndRemoveTaskCallback` / `moveTaskToBackCallback`, back-to-home анимация |
| https://developer.android.com/about/versions/16/behavior-changes-16 | «For apps targeting Android 16 (API level 36)… the predictive back system animations (back-to-home, cross-task, and cross-activity) are enabled by default. Additionally, `onBackPressed` is not called and `KEYCODE_BACK` is not dispatched anymore»; ориентация/`screenOrientation` игнорируются при `sw >= 600dp`; `windowOptOutEdgeToEdgeEnforcement` отключён |
| https://developer.android.com/guide/navigation/custom-back/predictive-back-gesture | `PredictiveBackHandler(enabled) { progress: Flow<BackEventCompat> -> … }`, `BackHandler` для перехвата без прогресса; «If your app enables an `OnBackPressedCallback`… the predictive back animations don't run» |
| https://developer.android.com/develop/ui/compose/animation/introduction | состав API |
| https://developer.android.com/develop/ui/compose/animation/choose-api | дерево выбора: `AnimatedContent`/`Crossfade` для смены содержимого, `AnimatedVisibility` для появления, `animate*AsState`/`updateTransition` для состояний, `Animatable` для жеста, `animateItem()` для списков |
| https://developer.android.com/develop/ui/compose/animation/customize | `spring(dampingRatio, stiffness, visibilityThreshold)`, `tween`, `snap`, `keyframes` |
| https://developer.android.com/develop/ui/compose/animation/quick-guide | «Compose by default uses spring animations for most animations» |
| https://developer.android.com/develop/ui/compose/animation/shared-elements | `SharedTransitionLayout`, `sharedElement` vs `sharedBounds`, требование `AnimatedVisibilityScope`, ограничения (нет анимации `ContentScale` и формы, нет `Dialog`/`ModalBottomSheet`) |
| https://developer.android.com/develop/ui/compose/lists (Item animations) | `Modifier.animateItem(fadeInSpec, placementSpec, fadeOutSpec)`, ключи обязательны |
| https://developer.android.com/reference/kotlin/androidx/compose/material3/MotionScheme | шесть спецификаций; «spatial… may change the shape or bounds», «effects… do not change the shape or bounds… For example, color animation»; `expressive()` — «for prominent UI elements and hero interactions», `standard()` — «for utilitarian UI elements and recurring interactions» |
| androidx `tokens/ExpressiveMotionTokens.kt` (raw.githubusercontent.com/androidx/androidx) | expressive: spatial default 0.8/380, fast 0.6/800, slow 0.8/200; effects default 1.0/1600, fast 1.0/3800, slow 1.0/800 |
| androidx `tokens/StandardMotionTokens.kt` | standard: spatial default 0.9/700, fast 0.9/1400, slow 0.9/300; effects те же, что expressive |
| https://m3.material.io/styles/motion/overview/specs | таблица «Web: convert springs to curves»: expressive default spatial ≈ 500 мс, fast spatial 350, slow spatial 650, fast effects 150, default effects 200, slow effects 300; «easing, duration, and path tokens are used by the legacy system» |
| https://m3.material.io/styles/motion/transitions/transition-patterns | шесть паттернов; Android: forward/backward — «a fade as screens slide… reduces the amount of motion»; top level — «exiting screen quickly fades out and then the entering screen fades in»; enter/exit — «expand and collapse along the x or y axis… Scale and z-axis motion is avoided»; «M3 transitions use the legacy easing and duration system» |
| https://developer.android.com/reference/kotlin/androidx/compose/ui/MotionDurationScale | «When the duration scaleFactor is 0, the motion will end in the next frame callback» — так Compose исполняет «Убрать анимации» |
| https://developer.android.com/reference/kotlin/androidx/compose/ui/hapticfeedback/HapticFeedbackType | `Confirm`, `Reject`, `LongPress`, `ContextClick`, `SegmentTick`, `SegmentFrequentTick`, `GestureThresholdActivate`, `GestureEnd`, `ToggleOn/Off`, `VirtualKey`, `KeyboardTap`, `TextHandleMove` (Compose 1.8+) |
| https://developer.android.com/reference/android/view/HapticFeedbackConstants | те же константы на уровне View, API 29+ (`CONFIRM`, `REJECT`, `GESTURE_END`, …) |
| https://developer.android.com/develop/ui/views/haptics/haptics-principles | «less is more»; «Given the choice of buzzy haptics or no haptics… choose no haptics»; «If your action is covered by a predefined action present in `HapticFeedbackConstants`, use that constant» |
| https://support.google.com/accessibility/android/answer/11183305 (через поиск) | «Settings → Accessibility → Color and motion → Remove animations»; «On supported apps, you can reduce various system and image transition effects» |

Не удалось прочитать (JS-страницы без тела, 404): `m3.material.io/styles/motion/overview`
(перекрыто `/specs` и токенами androidx), `developer.android.com/develop/ui/compose/designsystems/material3-expressive`
(404), `developer.android.com/guide/topics/ui/accessibility/principles` (о движении молчит).

**Официального Android-документа «reduce motion для разработчика» не существует.** Есть три
факта, из которых он складывается: настройка доступности пишет `Settings.Global.ANIMATOR_DURATION_SCALE = 0`;
Compose читает её как `MotionDurationScale.scaleFactor = 0` и **сам** доводит любую анимацию
за один кадр; приложение уже слушает ту же настройку подпиской (`theme/ReduceMotion.kt`) и
через `motionSpec` отдаёт `snap()`. Второй слой нужен затем, что `MotionDurationScale`
не выключает **задержки** (`delay` в лестнице разбора) и не выключает предпросмотр жеста.

## 1. Правила отбора

Ведущий работает быстро, в полутьме, часто одной рукой. Движение допускается, только если оно
**сообщает смену состояния** или **связывает два экрана**. Всё, что просто красиво, — в группу C
с причиной.

Из документации выводятся четыре правила, и они совпадают с §9 визуальной системы проекта:

1. **Положение и размер — пространственной пружиной, цвет и прозрачность — эффектной**
   (`MotionScheme`: spatial «may change the shape or bounds», effects «do not»). Перелёт
   читается как масса; у прозрачности массы нет.
2. **Схема — `expressive()`, но только на экранах при свете.** Google: expressive «for prominent
   UI elements and hero interactions», standard — «for utilitarian… recurring interactions».
   Игровые экраны — recurring по определению, но у проекта они уже на `defaultSpatial` 0.8/380
   решением владельца (§9), и в темноте перелёт в полтора процента не виден. Не меняем.
3. **Уходящий экран не сдвигается** — M3 forward/backward для Android: «a fade as screens
   slide… reduces the amount of motion». Проект это уже делает.
4. **Отдача — системными типами и редко.** «Less is more»; «use that constant».
5. **Жест не перехватывается ради анимации.** Ни один обработчик возврата не заводится
   затем, чтобы что-то нарисовать. `PredictiveBackHandler` в приложении не используется
   вовсе. Обработчик возврата существует только там, где ему есть что снять со стека, —
   и снимает молча; движение играет смена состояния, а не палец.

Длительности ниже — время успокоения пружины до 0.2 % (таблица `Motion.kt`, посчитана тестом):

| Пружина | ζ | k | мс |
|---|---|---|---|
| fastSpatial | 0.6 | 800 | 348 |
| defaultSpatial | 0.8 | 380 | 412 |
| fastEffects | 1.0 | 3800 | 138 |
| defaultEffects | 1.0 | 1600 | 212 |
| slowEffects | 1.0 | 800 | 300 |
| slowSettle (своя) | 1.0 | 500 | 378 (на экране ≈480) |

## 2. Группа A — анимируем обязательно

| # | Момент | Что меняется | API | Пружина / мс | Триггер | При «Убрать анимации» |
|---|---|---|---|---|---|---|
| A1 | Смена экрана при свете, **в обе стороны** (главный ↔ игроки, роли, архив, статистика, настройки) | Входящий сдвигается по X на 30 dp и проявляется; уходящий только гаснет. Вперёд — сдвиг влево, назад — вправо: направление берётся из глубины стека, а не из жеста | `AnimatedContent` + `slideInHorizontally` + `fadeIn` / `fadeOut` | сдвиг `defaultSpatial` 412; прозрачность `defaultEffects` 212 | смена `AppState.screen` — **после** того, как жест или кнопка уже отработали | `snap()` — экран подменяется за кадр |
| A2 | ~~Жест «назад» ведёт экран за пальцем~~ **Отменено.** Жест целиком у системы | На корне обработчика нет — Android 16 играет back-to-home сам. Внутри приложения `BackHandler` снимает экран со стека **без предпросмотра**: пока палец на экране, не меняется ничего; отпустили — состояние сменилось, и играет A1 | `BackHandler`, и только он. `PredictiveBackHandler` в приложении запрещён (§1.5) | — | — | — |
| A3 | Смена фазы (ночь → разбор → день → голосование) | Входящий поднимается на 8 dp и проявляется; уходящий гаснет. Горизонтали нет — назад не отматывается | `AnimatedContent`, `slideInVertically { 8dp }` + `fadeIn` (есть) | `defaultSpatial` 412 + `defaultEffects` 212 | коммит ночи/дня | `snap()` |
| A4 | Вход в партию и выход из неё (рассадка → раздача; итог → архив) | Кроссфейд через фон, одновременно понижается яркость окна — «гасят лампы» | `AnimatedContent` `fadeIn`/`fadeOut` (есть) + `screenBrightness` | `defaultEffects` 212 | `Screen.dimmed` меняется | `snap()`; яркость меняется как и раньше |
| A5 | Добавление и удаление игрока (клуб, гости, рассадка списком) | Новая строка проявляется на месте; соседи съезжаются; удалённая гаснет | `Modifier.animateItem(fadeInSpec, placementSpec, fadeOutSpec)` в `LazyColumn` с ключами (ключи уже есть: `ClubScreen.kt:152, :176`) | появление `defaultEffects` 212; сдвиг соседей `defaultSpatial` 412; исчезновение `fastEffects` 138 | изменение списка в `UiState` | все три спецификации — `snap()` через `motionSpec` |
| A6 | Изменение статуса игрока: жив → убит / выбыл / фол | Плитка **не двигается**; чернила имени и номера гаснут до `textInert`, по имени проходит прочерк; счётчик фолов проявляется. Инверсия «выбрано» остаётся 0 мс | `animateColorAsState`, `animateFloatAsState` (длина прочерка), `AnimatedVisibility` для счётчика | цвет и прочерк `defaultEffects` 212; счётчик `fastEffects` 138 | событие движка (`Death`, `PlayerRemoved`, `FoulGiven`) | `snap()` |
| A7 | Голосование: вердикт круга | Строка «уходит N» проявляется и поднимается на 8 dp; счёт при этом **не** анимируется (см. C2) | `AnimatedVisibility(fadeIn + slideInVertically { 8dp })` | `defaultEffects` 212 + `defaultSpatial` 412 | `VoteStep` решён | `snap()` |
| A8 | Минута речи: последние 10 с и конец | Цифры меняются мгновенно; на 10 с цвет цифр уходит в янтарь; на нуле — гонг (звук + вибрация, есть) и цвет возвращается | `animateColorAsState` | `defaultEffects` 212 | `left == 10`, `left == 0` | цвет подменяется за кадр; гонг без изменений |
| A9 | Диалог подтверждения (удалить игрока, партию, отменить сведение) | Подложка темнеет до 60 %; окно проявляется и поднимается на 8 dp. Уход — только гаснет и быстрее входа | `AnimatedVisibility` ×2 (подложка, окно); в M3 `AlertDialog` — через `properties`/свой контейнер | вход `defaultEffects` 212 + `defaultSpatial` 412; выход `fastEffects` 138 | `deleting != null` и т. п. | `snap()` |
| A10 | Снекбар («партия удалена — вернуть») | Въезжает снизу на свою высоту и проявляется; уходит — гаснет. Направление — от края, откуда его смахивают (M3 enter/exit) | `AnimatedVisibility(slideInVertically { it } + fadeIn, fadeOut)` | `defaultSpatial` 412 + `defaultEffects` 212; выход `fastEffects` 138 | действие с отменой | `snap()` |
| A11 | Лист снизу: доска, лист выбора, фол-лист | Едет слой (`graphicsLayer.translationY`), подложка — функция положения листа, своей пружины нет. Стягивается пальцем по самому листу; жест «назад» закрывает лист **без предпросмотра** — как кнопка | `Animatable` + `graphicsLayer`; закрытие — обычный `BackHandler`, не предиктивный | `slowSettle` 378/≈480, порог видимости 1/4000 | `boardOpen`, лист открыт | `snap()` |
| A12 | Разбор ночи: секции по очереди | Секции проявляются с шагом 40 мс и подъёмом в 1/40 своей высоты — темп объявления вслух | `AnimatedVisibility` + `delay` (есть: `NightSummaryScreen.kt`) | `defaultEffects` 212 + `defaultSpatial` 412; шаг 40 мс | вход на экран | **все разом**: `delay` обнуляется, пружины `snap()` (сегодня `delay` не обнуляется — доделать) |
| A13 | Нажатие кнопки | Радиус 28 → 16 dp под пальцем и обратно; света нет | `animateDpAsState` (есть: `Buttons.kt`) | `fastEffects` 138 | `PressInteraction` | `snap()` |
| A14 | Тактильная отдача | Не движение, но сигнал смены состояния: касание → `ContextClick` (есть); фол и показ роли → `LongPress` (есть); сведение ночи и дня записано → `Confirm`; отказ фасада → `Reject`; ступень числа игроков/секунд → `SegmentTick`; лист прошёл порог закрытия → `GestureThresholdActivate`, доехал → `GestureEnd`; 10 с речи → `SegmentTick` | `LocalHapticFeedback.performHapticFeedback` | — | по событию | не зависит от настройки анимаций |

Порядок исправления перед A3/A4: **AUDIT 2.3** — состояние экрана обнуляется до перехода, и
уходящий экран на время пружины превращается в «Партия не открылась». Пока это не убрано,
любое движение между фазами анимирует заглушку. Правильный порядок: сменить `appState`,
а модели отпустить в `onDispose`/после завершения `AnimatedContent` (`transition.isRunning`).

## 3. Группа B — опционально, за настройкой

Настройка одна, в «Настройках»: **«Меньше движения»** (по умолчанию выключена). Включённая —
всё из этой группы отключается, группа A остаётся.

| # | Момент | Что меняется | API | Пружина / мс | Триггер | Без анимации |
|---|---|---|---|---|---|---|
| B1 | Показ победителя | Заголовок и победитель проявляются медленно — единственное театральное движение | `animateFloatAsState` + `alpha` (есть: `GameOverScreen.kt`) | `slowEffects` 300 | вход на экран итога | стоит сразу |
| B2 | Открытие карточки роли (список → редактор) | Строка роли расширяется в экран редактора: контейнер-трансформ; имя роли — общий элемент | `SharedTransitionLayout` вокруг корневого `AnimatedContent`, `Modifier.sharedBounds` на строке и на шапке редактора, `sharedElement` на названии | `defaultSpatial` 412 (границы) + `defaultEffects` 212 (содержимое) | `Screen.Roles → Screen.RoleEditor` | обычный A1 |
| B3 | Открытие карточки партии (архив → карточка) | То же, что B2, общий элемент — дата и исход | как B2 | как B2 | `Screen.Archive → Screen.GameCard` | обычный A1 |
| B4 | Маятник длинного имени на голосовании | Имя, не влезающее в плитку, качается с периодом 7 с (есть: `ScrollingName.kt`) — единственная петля | `rememberInfiniteTransition` | линейно, 7 с | имя шире плитки | имя обрезается многоточием |
| B5 | Смена формы стола на рассадке | Фишки переезжают по новой геометрии | `animateFloatAsState` ×5 (есть: `SeatingScreen.kt`) | `defaultSpatial` 412 | `setShape` | перескок |

B2/B3 — почему не A: связывают два экрана честно, но экраны справочные, при свете, и открывают
их не во время партии. Стоимость — `SharedTransitionLayout` над всей навигацией и ограничения
API (нет анимации формы и `ContentScale`, не работает через `Dialog`). Польза не окупает
риск для игровых переходов, которые пойдут через тот же слой.

## 4. Группа C — не анимируем

| # | Момент | Почему нет |
|---|---|---|
| C1 | Выбор плитки места | 0 мс по направлению проекта: инверсия и отдача одновременны; любая пружина здесь — задержка между пальцем и ответом |
| C2 | Приращение счёта голосов | Цифра — факт, а не событие; бегущий счётчик заставляет ждать, пока он «доедет», и в темноте читается хуже неподвижного |
| C3 | Показ роли на раздаче и по долгому нажатию | 0 мс туда и обратно — приватность: доля секунды полупрозрачной роли видна соседу |
| C4 | Ответ проверки шерифа/дона | Появляется `fastEffects` (есть), **задержки нет**: пауза прячет ответ от самого ведущего |
| C5 | Смена режима раскладки (сетка ↔ лента ↔ компактная шкала) | Выбирается размером экрана один раз на партию; «плавно перестроить» означало бы, что раскладка меняется во время игры |
| C6 | Скелетоны и шиммер загрузки | Загрузки, которую надо скрашивать, нет: снимок читается до смены экрана (`7b68d49`). Пульсирующий скелетон в темноте — свет без сообщения |
| C7 | Появление строк списка при первом открытии («лестница» въезда) | Это и был баг 1: одно и то же открытие выглядело по-разному. Список стоит целиком с первого кадра |
| C8 | Ripple, свечение, тени при нажатии | Световой бюджет (§1–2): волна светится; замена — морф формы и отдача (A13, A14) |
| C9 | Параллакс, масштаб и фон при прокрутке | Просто красиво; на 120 Гц ещё и дорого в отладочной сборке, а меряют в ней |
| C10 | Кольцо или полоса прогресса таймера | Непрерывное движение в темноте, на которое ведущий отвлекается; цифр достаточно, состояние сообщают цвет и гонг (A8) |
| C11 | Анимация запуска (splash) | Стартовое окно уже цвета фона; каждая миллисекунда до главного экрана — ожидание |
| C12 | Общие элементы между фазами партии | Фазы необратимы, между ними нет «той же вещи»; контейнер-трансформ обещал бы возврат |
| C13 | Вибрация на каждое действие сверх A14 | «Less is more»; отдача на каждое касание тикает там, где ведущий не хочет привлекать внимание |
| C14 | Анимация смены темы, динамические цвета | Тема одна, тёмная; светлой нет по §1 |
| C15 | Предпросмотр жеста «назад» внутри приложения | Решение владельца после четырёх провалившихся редакций (§10). Ведение экрана за пальцем требует перехватить жест, а перехват гасит системную анимацию и заводит второй источник правды о том, какой экран сейчас виден. Цена — четыре дефекта подряд; польза — предпросмотр на справочных экранах, куда заходят между партиями |

## 5. Раскадровки (кадр 0 / середина / финал)

**A1, вперёд (главный → игроки).** 0 мс: главный стоит целиком, поверх него — «Игроки» с
альфой 0, сдвинутые на 30 dp вправо; список уже прочитан. ~200 мс: главный на 30 % альфы,
«Игроки» на 70 %, сдвиг 6 dp. 412 мс: только «Игроки», сдвиг 0. Назад — то же зеркально,
сдвиг слева.

**A2 — раскадровки нет.** Предпросмотра жеста в приложении не существует (§1.5, C15):
пока палец на экране, не меняется ничего. Отпустили — играет A1 в обратную сторону.

**A3, фаза (ночь → разбор).** 0 мс: ночь стоит, разбор на 8 dp ниже своего места, альфа 0.
~100 мс: ночь на 50 %, разбор на 50 %, поднялся на 4 dp. 412 мс: разбор на месте, секции
начинают лестницу A12.

**A4, гасят лампы (рассадка → раздача).** 0 мс: рассадка при яркости системы. ~100 мс: обе
поверхности по 50 % над фоном `ground`; яркость окна уже понижена (окно переключается за
кадр, пружины у яркости нет и не нужно). 212 мс: раздача.

**A5, добавили игрока в конец.** 0 мс: строка есть в разметке, альфа 0, соседи на местах.
~100 мс: альфа 50 %. 212 мс: строка стоит. Удалили вторую: 0 мс — строка ещё на месте;
~70 мс — альфа 50 %, третья уже поехала вверх; 138 мс — строки нет, соседи доезжают до 412 мс.

**A6, убит.** 0 мс: имя костяное, прочерка нет. ~100 мс: чернила на полпути к `textInert`,
прочерк прошёл половину имени. 212 мс: имя серое, прочерк во всю ширину. Плитка не сдвинулась
ни на пиксель.

**A7, вердикт.** 0 мс: счёт стоит (пришёл мгновенно), строка вердикта на 8 dp ниже, альфа 0.
~100 мс: 4 dp, 50 %. 412 мс: на месте.

**A8, таймер.** 0:11 → 0:10: цифра поменялась за кадр, цвет начал уходить в янтарь, короткая
отдача. 0:10 + 212 мс: цифры янтарные. 0:00: гонг, отдача 25 мс (есть), цвет возвращается за 212.

**A9, диалог.** 0 мс: экран как был. ~100 мс: подложка на 30 %, окно на 50 % и на 4 dp ниже
места. 412 мс: окно стоит, подложка 60 %. Нажали «Отмена»: окно и подложка гаснут за 138 мс,
не двигаясь.

**A10, снекбар.** 0 мс: под нижним краем, альфа 0. ~200 мс: половина высоты видна, 70 %.
412 мс: стоит над нижним рядом. Через 2.5 с гаснет за 138 мс.

**A11, доска.** 0 мс: лист за нижним краем, подложка прозрачна. ~240 мс: лист на 80 % пути,
подложка на 48 %. ≈480 мс на экране: лист стоит, подложка 60 %; в конце нет ни прыжка, ни
отдачи. Жест назад на 20 %: лист опустился на 20 % своего порога, подложка посветлела на столько же.

**A12, разбор.** 0 мс: пусто. 40 мс: первая секция на 50 %. 80 мс: первая на месте, вторая на
50 %, третья пошла. ~330 мс: все четыре стоят. «Убрать анимации»: все четыре стоят на кадре 0.

**A13, кнопка.** Палец лёг: радиус 28 → 16 за 138 мс, никаких цветов. Палец ушёл: 16 → 28.

**B1, победитель.** 0 мс: пусто. 150 мс: 50 %. 300 мс: «Победили красные» стоит.

**B2, карточка роли.** 0 мс: строка «Шериф» в списке. ~200 мс: границы строки растут в экран,
название едет в шапку, список под ним гаснет. 412 мс: редактор роли, название в шапке.

## 6. Стенд `Motion Lab`

`app/src/debug/kotlin/me/strlnkv/mafia/app/debug/MotionLabActivity.kt` +
`app/src/debug/AndroidManifest.xml`. В release этих файлов нет, в манифест они не сливаются
(проверено по `build/intermediates/merged_manifest/release`).

- Отдельный ярлык «Мафия · Motion Lab» в отладочной сборке; в приложении двери нет.
- Каждое движение A1–A14, B1 — своя карточка: подпись, что меняется, пружина с ζ, k и
  временем успокоения при текущем ползунке.
- Один ползунок ×0.1…×4 двигает **жёсткость** всех пружин: у пружин нет длительности, есть
  физика; время в подписи пересчитывается численно тем же критерием (0.2 %), что таблица
  `Motion.kt`.
- Тумблер «как при выключенных анимациях» подменяет пружины на `snap()`; при настоящей
  системной настройке стенд читает `LocalReduceMotion` и делает то же сам.
- A2 из стенда убран: показывать нечего, жест ведёт система
  (кнопка «Взвести жест», потом жест назад от края).
- A14: палитра системных типов отдачи кнопками.

## 7. Что из Android 16 касается приложения без всякой анимации

- **Предиктивный «назад» включён по умолчанию** для `targetSdk 36+`: `onBackPressed` не
  зовётся, `KEYCODE_BACK` не приходит. Приложение уже на `BackHandler` (`OnBackPressedCallback`),
  но держит его включённым всегда (AUDIT 2.11) — на главном экране система не покажет
  back-to-home, пока колбэк зарегистрирован. Правка одной строки: `BackHandler(enabled = !boardOpen && appState.backStack.isNotEmpty())`,
  а `leaving`/`finish()` тогда не нужны вовсе.
- **`screenOrientation="portrait"` игнорируется на экранах от 600 dp** (планшет, раскрытый
  складной): приложение получит альбомную раскладку, которой у него нет; на телефонах — как было.
- **Edge-to-edge без права отказа** — уже сделано (`enableEdgeToEdge`, `safeDrawingPadding`).

## 8. Сверка живого движения с документацией (2026-09-02, первая редакция)

> **Раздел историчен.** Он описывает сверку той редакции движения, которую владелец
> забраковал целиком. Строка про жест «назад» ниже отменена решением второго захода
> (§0): предпросмотра в приложении нет. Остальные строки в силе.

Владелец уточнил: анимацию из приложения снимали, чтобы собрать заново по правилам Google;
что осталось — не удалять, а проверить. Проверено по страницам из §0, пункт за пунктом.

| Движение в коде | Где | Правило | Итог |
|---|---|---|---|
| Переход между экранами: сдвиг 30 dp `defaultSpatial` + кроссфейд `defaultEffects`, уходящий не двигается | `ScreenTransitions.kt` | M3 forward/backward для Android: «a fade as screens slide… reduces the amount of motion»; `MotionScheme`: положение — spatial, прозрачность — effects | **верно**, не тронуто |
| Смена фазы: подъём 8 dp + кроссфейд | там же | те же два правила; вертикаль без обещания возврата | **верно** |
| Вход в партию: кроссфейд через фон | там же | M3 top-level: «exiting screen quickly fades out and then the entering screen fades in» | **верно** (у M3 fade-through с паузой, здесь одновременный — осознанно: в темноте пауза читается как зависание) |
| Жест «назад» | `MafiaApp.kt` | Android 16: предиктивный «назад» по умолчанию; `PredictiveBackHandler` с `BackEventCompat.progress`; «если зарегистрирован `OnBackPressedCallback`, системная анимация не играет» | **было неверно**: `BackHandler` стоял всегда, глушил back-to-home на главном и не вёл экран за пальцем. **Исправлено**: на главном обработчика нет; на справочных экранах уходящий экран следует за пальцем (A2); внутри партии — молчит (§9б) |
| Лист доски: `slowSettle`, порог 1/4000, подложка следует за листом, стягивается пальцем | `RisingSheet.kt` | M3 enter/exit «beyond screen bounds» снизу; `Animatable` для жеста как единственного источника правды (choose-api) | **верно**; **добавлен** жест «назад» за пальцем (A11) |
| Морф формы кнопки `fastEffects` | `Buttons.kt`, `ChoicePill.kt`, `MainScreen.kt` | форма — effects; `animateDpAsState` для одного свойства (choose-api) | **верно** |
| Лестница разбора ночи: `delay` 40 мс + `fadeIn`/`slideIn` | `NightSummaryScreen.kt` | «всё мгновенно при reduceMotion» (§9); `MotionDurationScale = 0` заканчивает анимации, но не `delay` | **было неверно**: пружины снимались, задержки — нет. **Исправлено**: при выключенных анимациях секции разом |
| Показ победителя `slowEffects` | `GameOverScreen.kt` | `animateFloatAsState` + `alpha` для появления (choose-api) | **верно**; остаётся кандидатом на настройку (B1) |
| Возврат фишки `fastSpatial`, смена формы стола `defaultSpatial` | `SeatingScreen.kt` | `Animatable` для жеста, `animate*AsState` для целей | **верно** |
| Маятник имени 7 с | `ScrollingName.kt` | `rememberInfiniteTransition`; при `reduceMotion` не заводится | **верно** |
| Ответ проверки `fastEffects`, без задержки | `NightScreen.kt` | — | **верно** |
| Выбор плитки, счёт голосов, показ роли — 0 мс | — | группа C | **верно** |
| Пружины: шесть из `MotionScheme.expressive()` + `slowSettle` | `Motion.kt` | значения совпадают с `ExpressiveMotionTokens.kt` androidx по всем шести | **верно** |
| «Убрать анимации» | `ReduceMotion.kt` | `ANIMATOR_DURATION_SCALE = 0`; подписка, а не чтение раз | **верно** |
| Отдача: `ContextClick` на касание, `LongPress` на фол и показ роли, гонг на нуле таймера | `Indication.kt`, `SeatGrid.kt`, `SpeechTimer.kt` | «use that constant», «less is more» | **верно**; `Confirm`/`Reject`/`SegmentTick`/`GestureEnd` из A14 — не добавлены: отдача не движение, и второй прогон её не трогал |

**Новое движение группы A — добавлено по решению владельца (2026-09-02, третий заход).**
Всё через `motionSpec`: при «Убрать анимации» — мгновенно.

| # | Где в коде | Как |
|---|---|---|
| A5 | `common/ListMotion.kt` `rowMotion()`; `ClubScreen.kt` (гости, клуб), `SeatingScreen.kt` (список мест) | `Modifier.animateItem`: появление `defaultEffects`, сдвиг соседей `defaultSpatial`, уход `fastEffects` |
| A6 | `common/SeatGrid.kt` | чернила имени и номера — `animateColorAsState` `defaultEffects` **только** на входе в «выбыл» и из него (выбор плитки — `snap`, 0 мс, C1); прочерк растёт по диагонали `defaultEffects`; точки фолов проявляются `Reveal(rise = false)` |
| A7 | `vote/VoteScreen.kt` `Outcome` | `RevealOnEnter`: проявление `defaultEffects` + подъём 8 dp `defaultSpatial`; счёт голосов не анимируется (C2) |
| A8 | `common/SpeechTimer.kt` | цвет цифр → янтарь `defaultEffects` с десятой секунды при идущей минуте, на десятой `SegmentTick`; на нуле — гонг как был |
| A9 | `common/ListMotion.kt` `dialogEntrance()`; три `AlertDialog` (клуб ×2, архив) | проявление `defaultEffects` + подъём 8 dp `defaultSpatial` через `graphicsLayer` окна; уход — системный (окно отдельное) |
| A10 | `MafiaApp.kt` строка отказа хода | `AnimatedVisibility`: въезд снизу `defaultSpatial` + проявление `defaultEffects`, уход `fastEffects`; пока гаснет — держит последний текст |
| A14 | `MafiaApp.kt`, `RisingSheet.kt`, `SpeechTimer.kt` | `Confirm` на записанную ночь и день, `Reject` на отвергнутый ход, `GestureThresholdActivate` на пороге закрытия листа, `GestureEnd` по приезде листа, `SegmentTick` на десятой секунде. Ступень `Stepper` не тронута: у её кнопок уже есть `ContextClick`, вторая отдача на то же касание — «buzzy» |

Не сделано: анимация ухода диалога (окно системы закрывается сразу); `controlsFit`/`roundSlots`
— см. AUDIT 3.15.

## 10. Четыре редакции, которые не повторяем

Раздел существует затем, чтобы пятая редакция не была шестой попыткой того же. Все четыре
делали одно и то же — **приложение вело возврат само** — и ломались каждая по-своему.

| № | Что сделали | Как сломалось |
|---|---|---|
| 1 | Shared axis X на 30 dp | «Картинка дрогнула и сменилась»: сдвиг читался рывком, а не переходом |
| 2 | Два слоя: под уезжающим экраном рисовался предыдущий | Длинный возврат жестом собирал экран дважды — сначала нижним слоем, потом заново в `AnimatedContent`. Владелец: «если делать длительный возврат через жест, то повторно проигрывается анимация появления контента» |
| 3 | `SeekableTransitionState` без своей пружины | `animateTo` брал длительность у дочерних пружин, переход схлопывался в кадр — «анимации вообще нет» |
| 4 | Та же перемотка со своей пружиной | «Статистика» всплывала после архива: `currentState` меняется только когда анимация доиграла, уйти можно раньше — и целью перехода оставался брошенный экран |

Общее у всех четырёх — **два источника правды о том, какой экран виден**: `AppState.screen`
и внутреннее состояние перехода. Пока жест ведёт приложение, они обязаны существовать оба
и обязаны расходиться. Пятая редакция убирает второй: состояние перехода живёт внутри
`AnimatedContent` и наружу не выставляется, а жест до него не доходит вовсе.

**Признак нарушения, который стоит искать при разборе:** в `MafiaApp.kt` появились
`PredictiveBackHandler`, `SeekableTransitionState`, `rememberTransition` или лямбда с телом
экрана, вызываемая дважды. Любое из четырёх означает, что редакция снова пятая по счёту
и первая по ошибке.

## 11. Чем это кончилось: движение отдано системе

**2026-09-03.** Разбор §10 кончился находкой, которой не хватало пяти редакциям сразу.

Владелец заметил, что в одном месте приложения анимация есть — и ровно та, которую он
хотел с самого начала: переход в отладку и обратно. Отладка была **отдельной Activity**,
и рисовала переход система. Приложение не писало ни строки анимации: поиск по API давал ноль.

Из этого следует то, что объясняет все пять неудач разом: **системного перехода внутри
одной Activity не существует**. `back-to-home`, `cross-task` и `cross-activity` живут между
задачами и активностями; у приложения была одна активность и экраны внутри неё, и системе
там нечего анимировать. Пять редакций подряд рисовали руками то, что рядом работало само.

Решение владельца: справочные экраны становятся отдельными активностями. Сделано —
восемь окон вместо восьми веток `when`, и переход между ними рисует система, как в отладке.
Приложение по-прежнему не пишет анимации.

**Что это значит для этой спеки.** Группы A и B описывали движение внутри одной активности,
и большая их часть теперь не нужна: A1, A3 и A4 (переходы экранов, фаз, входа в партию)
отданы системе там, где экраны стали окнами. Осталась область, ради которой спека и живёт
дальше — **фазы одной партии**: ночь, разбор, день, голосование, итог. Между ними «назад»
не ходит, окнами их не разнести, и движение там придётся проектировать заново, из другого
довода: не «переход между экранами», а «смена состояния одного экрана».

Прежде чем заводить его, прочитать §10 и не повторить шестую редакцию пятой.
