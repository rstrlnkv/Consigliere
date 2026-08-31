# Консильери: главный экран — план реализации

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Главный экран перестаёт быть меню: между шапкой и кнопками стоит воздух, действий ровно два, четыре справочника уходят вниз мелким рядом, а незакрытая партия показывается карточкой с контекстом.

**Architecture:** Сетка 2 × 3 из шести клеток разбирается. Ритм становится фиксированным: верхний воздух капнут 90 dp, нижний забирает остаток — поэтому название и кнопка не двигаются при появлении карточки. Карточке нужны фаза и число живых; `MainViewModel` **уже читает события** незакрытой партии, чтобы проверить читаемость, и выбрасывает ответ — теперь он сохраняется.

**Tech Stack:** Kotlin, Compose material3, JUnit + `kotlin.test`. Зависит от плана 1 (`AppIdentity`).

---

## Структура файлов

| Файл | Ответственность |
|---|---|
| `app/src/main/kotlin/me/strlnkv/mafia/app/main/MainViewModel.kt` | Состояние обогащается фазой и живыми: `Standing` |
| `app/src/main/kotlin/me/strlnkv/mafia/app/main/MainStanding.kt` | **Создать.** Фразы карточки: «Ночь 3 · живых 7 из 10», «начата в 22:10» |
| `app/src/main/kotlin/me/strlnkv/mafia/app/main/MainMenu.kt` | Ритм: сетка 2 × 3 уходит, приходят мелкий ряд и слот настроек |
| `app/src/main/kotlin/me/strlnkv/mafia/app/main/MainScreen.kt` | Раскладка: воздух, карточка, действие, мелкий ряд, «Настройки» внизу |

---

### Task 1: Карточка знает, где партия стояла

`MainViewModel.refresh()` зовёт `archive.loadEvents(id)` ради одной проверки — читается ли
запись — и **выбрасывает прочитанное**. Фаза и живые лежат ровно там же: `Game.from(events)`
даёт `state.phase` и `state.alivePlayers`. Второго чтения не нужно.

**Files:**
- Create: `app/src/main/kotlin/me/strlnkv/mafia/app/main/MainStanding.kt`
- Create: `app/src/test/kotlin/me/strlnkv/mafia/app/main/MainStandingTest.kt`
- Modify: `app/src/main/kotlin/me/strlnkv/mafia/app/main/MainViewModel.kt`

- [ ] **Step 1: Написать падающий тест**

```kotlin
package me.strlnkv.mafia.app.main

import kotlin.test.Test
import kotlin.test.assertEquals
import me.strlnkv.mafia.engine.Phase

/**
 * Строки карточки продолжения.
 *
 * Клетка из двух слов не говорила ничего: ведущий, открывший приложение посреди партии,
 * видел «Продолжить партию» и не знал, где остановился. Фраза называет фазу и цену
 * ошибки — сколько человек ещё в игре.
 */
class MainStandingTest {

    @Test
    fun `фаза называется по-человечески`() {
        assertEquals("Ночь 3", standingPhase(Phase.Night(3)))
        assertEquals("День 2", standingPhase(Phase.Day(2)))
        assertEquals("Голосование дня 2", standingPhase(Phase.Vote(2)))
        assertEquals("Раздача ролей", standingPhase(Phase.RoleAssignment))
    }

    /** Живые называются дробью: одно число не говорит, много это или мало. */
    @Test
    fun `живые называются дробью`() {
        assertEquals("живых 7 из 10", standingAlive(alive = 7, total = 10))
    }
}
```

- [ ] **Step 2: Прогнать, убедиться, что падает**

Run: `./gradlew :app:testDebugUnitTest --tests '*MainStandingTest*'`
Expected: FAIL — `Unresolved reference: standingPhase`

- [ ] **Step 3: Завести фразы**

```kotlin
package me.strlnkv.mafia.app.main

import me.strlnkv.mafia.engine.Phase

/**
 * Где партия стояла — для карточки продолжения на главном экране.
 *
 * Архив называет фазу иначе («на четвёртой ночи»): там фраза стоит в конце предложения
 * про законченную партию. Здесь она **заголовок карточки** и стоит первой, поэтому
 * именительный и с числом цифрой: «Ночь 3» читается за один взгляд, «на третьей ночи» —
 * нет.
 */
fun standingPhase(phase: Phase): String = when (phase) {
    Phase.Setup -> "Стол собирается"
    Phase.RoleAssignment -> "Раздача ролей"
    is Phase.Night -> "Ночь ${phase.n}"
    is Phase.Day -> "День ${phase.n}"
    is Phase.Vote -> "Голосование дня ${phase.n}"
    Phase.Finished -> "Партия окончена"
}

/**
 * Сколько человек ещё в игре. **Дробью, а не числом:** «живых 7» не говорит, много это
 * или мало, а «7 из 10» называет и то, сколько партия уже стоила.
 */
fun standingAlive(alive: Int, total: Int): String = "живых $alive из $total"
```

- [ ] **Step 4: Прогнать, убедиться, что проходит**

Run: `./gradlew :app:testDebugUnitTest --tests '*MainStandingTest*'`
Expected: PASS

- [ ] **Step 5: Сохранить прочитанное в состоянии**

В `MainViewModel.kt` заменить `data class MainUiState` на

```kotlin
/** Где стоит незакрытая партия. Считается из событий, которые всё равно читаются. */
data class Standing(val phase: Phase, val alive: Int, val total: Int)

data class MainUiState(
    val resumable: ArchivedGame? = null,
    val standing: Standing? = null,
    val error: String? = null,
)
```

и в `refresh()` заменить тело `try` на

```kotlin
        _state.value = try {
            // Не только запись есть — она ещё и читается: `unfinished()` не разбирает
            // события, и битый архив всплывает только здесь. Заодно отсюда берётся
            // всё, что нужно карточке: второго чтения не требуется.
            val replayed = Game.from(archive.loadEvents(unfinished.id))
            MainUiState(
                resumable = unfinished,
                standing = Standing(
                    phase = replayed.state.phase,
                    alive = replayed.state.alivePlayers.size,
                    total = replayed.state.players.size,
                ),
            )
        } catch (broken: IllegalArgumentException) {
            MainUiState(error = "Недоигранную партию не удалось прочитать: ${broken.message}")
        }
```

Добавить импорты `me.strlnkv.mafia.engine.Game` и `me.strlnkv.mafia.engine.Phase`.

- [ ] **Step 6: Прогнать весь модуль**

Run: `./gradlew :app:testDebugUnitTest`
Expected: PASS. `MainViewModelTest` мог проверять состояние конструктором — если падает,
дописать в его ожидания `standing`.

- [ ] **Step 7: Коммит**

```bash
git add app/src/main/kotlin/me/strlnkv/mafia/app/main/ app/src/test/kotlin/me/strlnkv/mafia/app/main/
git commit -m "feat: главный экран знает, где стоит незакрытая партия"
```

---

### Task 2: Ритм главного экрана

Сетка 2 × 3 разбирается. Числа ниже — из стенда `docs/design/app.html`, плиты 01 и 01b.

**Files:**
- Modify: `app/src/main/kotlin/me/strlnkv/mafia/app/main/MainMenu.kt`
- Modify: `app/src/test/kotlin/me/strlnkv/mafia/app/main/MainMenuFitTest.kt`

- [ ] **Step 1: Написать падающий тест**

```kotlin
    /**
     * Верхний воздух капнут, и потому **название не двигается**, когда появляется
     * карточка продолжения. Съедается только нижний воздух: действие и мелкий ряд
     * прижаты к низу, карточка растёт вверх.
     */
    @Test
    fun `название стоит на одном месте с карточкой и без неё`() {
        val vp = 754.dp
        assertEquals(
            MainMenu.topAir(vp, card = false),
            MainMenu.topAir(vp, card = true),
            "название переехало при появлении карточки",
        )
    }

    /** На низком экране воздух делится долей, а не константой: иначе он уйдёт в минус. */
    @Test
    fun `на низком экране верхний воздух ужимается`() {
        assertTrue(MainMenu.topAir(432.dp, card = false) < MainMenu.TOP_AIR_CAP)
    }
```

- [ ] **Step 2: Прогнать, убедиться, что падает**

Run: `./gradlew :app:testDebugUnitTest --tests '*MainMenuFitTest*'`
Expected: FAIL — `Unresolved reference: topAir`

- [ ] **Step 3: Переписать ритм**

В `MainMenu.kt` заменить константы сетки на

```kotlin
    /** Блок названия: 44 sp имя плюс подпись 15 sp. */
    val TITLE_BLOCK: Dp = 76.dp

    /** Потолок верхнего воздуха. Выше него название уезжает к середине и теряет верх. */
    val TOP_AIR_CAP: Dp = 90.dp

    /** Доля верхнего воздуха на низком экране, где потолка не достать. */
    const val TOP_AIR_SHARE = 0.3f

    /** Ряд из четырёх мелких кнопок справочников. */
    val SMALL_ROW: Dp = 64.dp

    /** Строка «Настройки» внизу по центру. */
    val SETTINGS_ROW: Dp = 32.dp

    /** Карточка продолжения: заголовок, фаза с живыми, время начала. */
    val CARD: Dp = 104.dp

    /**
     * Верхний воздух. **Капнут, а не поделён пополам** — от этого зависит больше, чем
     * видно: пока он константа, название стоит на одном пикселе с карточкой и без неё,
     * а съедается только нижний воздух.
     */
    fun topAir(viewport: Dp, card: Boolean): Dp {
        val fixed = TOP_PAD + TITLE_BLOCK + ACTION + 14.dp + SMALL_ROW + 14.dp +
            SETTINGS_ROW + BOTTOM_PAD + if (card) CARD + 16.dp else 0.dp
        val air = (viewport - fixed).coerceAtLeast(0.dp)
        return minOf(TOP_AIR_CAP, air * TOP_AIR_SHARE)
    }
```

где `ACTION` — существующая ступень M (56 dp).

- [ ] **Step 4: Прогнать, убедиться, что проходит**

Run: `./gradlew :app:testDebugUnitTest --tests '*MainMenuFitTest*'`
Expected: PASS

- [ ] **Step 5: Коммит**

```bash
git add app/src/main/kotlin/me/strlnkv/mafia/app/main/MainMenu.kt app/src/test/kotlin/me/strlnkv/mafia/app/main/MainMenuFitTest.kt
git commit -m "feat: ритм главного экрана — воздух вместо сетки"
```

---

### Task 3: Раскладка

**Files:**
- Modify: `app/src/main/kotlin/me/strlnkv/mafia/app/main/MainScreen.kt`

- [ ] **Step 1: Переписать тело экрана**

Порядок сверху вниз: `TOP_PAD` → верхний воздух → блок названия → нижний воздух →
карточка (когда есть) → «Новая партия» → 14 → мелкий ряд → 14 → «Настройки» → `BOTTOM_PAD`.

Круг настроек из шапки **убрать**: два входа в одно место — дубль, а «приподнять всё»
без снятия шапки дало бы всего 48 dp.

Мелкий ряд — четыре кнопки: Игроки, Роли, Архив, Статистика; знак `MenuGlyph` 20 dp
и подпись 12 sp. «Новая партия» залита, когда карточки нет, и уходит в контур, когда есть:
заливка на экране по-прежнему ровно одна.

- [ ] **Step 2: Собрать и прогнать всё**

Run: `./gradlew :app:assembleDebug && ./gradlew :app:testDebugUnitTest`
Expected: BUILD SUCCESSFUL, тесты зелёные

- [ ] **Step 3: Коммит**

```bash
git add app/src/main/kotlin/me/strlnkv/mafia/app/main/MainScreen.kt
git commit -m "feat: главный экран — воздух, две кнопки, мелкий ряд, настройки внизу"
```

---

## Приёмка плана

- [ ] `./gradlew :app:testDebugUnitTest` — зелёный
- [ ] `./gradlew :app:assembleDebug` — собирается
- [ ] Название стоит на одном месте с карточкой и без неё
- [ ] Заливка на экране ровно одна
