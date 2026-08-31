# Консильери: опознание и общие контролы — план реализации

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Приложение получает имя «Консильери» из одного источника и три общих контрола, на которых стоят все остальные экраны: карандаш вместо слова «Править», тоггл вида список/стол и разделители, стоящие между элементами списка, а не после каждого.

**Architecture:** Ничего не перерисовывается. Меняются четыре общих места: новый объект `AppIdentity` (имя и подпись), новый файл `common/ControlGlyph.kt` (третья категория рисунков — контролы внутри экрана, в отличие от навигации `MenuGlyph` и алфавита §5 `RoleGlyph`), переключатель вида в `common/RowSign.kt` и правило разделителей. Всё проверяется юнит-тестами в идиоме модуля: чистые функции плюс проверки по тексту исходников через `AppSourceTree`.

**Tech Stack:** Kotlin 2.x, Jetpack Compose (material3 1.4, `MaterialExpressiveTheme`), JUnit + `kotlin.test`, Gradle. Модуль `:app`, `minSdk 26`. Инструментальных тестов в проекте нет — все проверки JVM.

**Не входит:** перерисовка экранов. Она в планах 2–5 (главный экран, справочники, подготовка, партия).

---

## Порядок работ

| План | Что | Зависит от |
|---|---|---|
| **1 (этот)** | Опознание и общие контролы | — |
| 2 | Главный экран: воздух, две кнопки, мелкий ряд, настройки внизу | 1 |
| 3 | Справочники: настройки, о приложении, клуб, архив, статистика, роли, редактор | 1 |
| 4 | Подготовка: рассадка, состав стола, раздача | 1 |
| 5 | Партия: ночь, доска, разбор, голосование, итог + `GameScreenScale` на четыре поверхности | 1 |

---

## Структура файлов

| Файл | Ответственность |
|---|---|
| `app/src/main/kotlin/me/strlnkv/mafia/app/AppIdentity.kt` | **Создать.** Имя приложения и подпись — один источник на манифест, главный экран и «О приложении» |
| `app/src/main/kotlin/me/strlnkv/mafia/app/common/ControlGlyph.kt` | **Создать.** Рисунки контролов: карандаш, список, стол. Третья категория рядом с навигацией и алфавитом §5 |
| `app/src/main/kotlin/me/strlnkv/mafia/app/common/RowSign.kt` | Изменить: `ListModeButton` рисует карандаш в покое и слово «Готово» в правке |
| `app/src/main/kotlin/me/strlnkv/mafia/app/common/ViewToggle.kt` | **Создать.** Тоггл вида список/стол — там, где вид выбирают, а не действуют |
| `app/src/main/AndroidManifest.xml` | Изменить: `android:label` |
| `app/src/main/kotlin/me/strlnkv/mafia/app/main/MainScreen.kt` | Изменить одну строку: заголовок из `AppIdentity` |
| `app/src/main/kotlin/me/strlnkv/mafia/app/settings/AboutScreen.kt` | Изменить одну строку: имя из `AppIdentity` |
| `app/src/main/kotlin/me/strlnkv/mafia/app/club/ClubScreen.kt` | Изменить: разделители между строками |
| `app/src/main/kotlin/me/strlnkv/mafia/app/archive/ArchiveScreen.kt` | Изменить: разделители между строками |

---

### Task 1: Имя приложения из одного места

Сейчас «Мафия» записана тремя литералами: `AndroidManifest.xml:13`, `MainScreen.kt:139`,
`AboutScreen.kt:161`. Переименование втроём — это переименование, которое однажды сделают
дважды. Ловушка рядом: `FactionText.kt` держит «Мафия» как **название фракции**, и слепая
замена по файлам сломала бы речь ночи.

**Files:**
- Create: `app/src/main/kotlin/me/strlnkv/mafia/app/AppIdentity.kt`
- Create: `app/src/test/kotlin/me/strlnkv/mafia/app/AppIdentityTest.kt`
- Modify: `app/src/main/AndroidManifest.xml:13`
- Modify: `app/src/main/kotlin/me/strlnkv/mafia/app/main/MainScreen.kt:139`
- Modify: `app/src/main/kotlin/me/strlnkv/mafia/app/settings/AboutScreen.kt:161`

- [ ] **Step 1: Написать падающий тест**

Создать `app/src/test/kotlin/me/strlnkv/mafia/app/AppIdentityTest.kt`:

```kotlin
package me.strlnkv.mafia.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Имя приложения живёт в одном месте.
 *
 * Проверок здесь две, и вторая важнее первой. Первая: манифест и экраны называют
 * приложение одним и тем же словом. Вторая: слово это **не рассыпано литералами** —
 * иначе следующее переименование сделают дважды и найдут это на витрине магазина.
 *
 * Отдельная ловушка: «Мафия» — ещё и название фракции (`FactionText`). Замена по всем
 * файлам сломала бы речь ночи, поэтому здесь стоит проверка, что фракция цела.
 */
class AppIdentityTest {

    @Test
    fun `имя и подпись не пусты`() {
        assertTrue(AppIdentity.NAME.isNotBlank(), "у приложения нет имени")
        assertTrue(AppIdentity.TAGLINE.isNotBlank(), "у приложения нет подписи")
    }

    @Test
    fun `манифест называет приложение тем же именем`() {
        val manifest = AppSourceTree.file("app/src/main/AndroidManifest.xml").readText()
        assertTrue(
            manifest.contains("android:label=\"${AppIdentity.NAME}\""),
            "манифест и AppIdentity называют приложение по-разному",
        )
    }

    /**
     * Имя приложения встречается в исходниках ровно один раз — в самом [AppIdentity].
     * Всё остальное обязано читать его оттуда.
     */
    @Test
    fun `имя не рассыпано литералами`() {
        val offenders = AppSourceTree.files()
            .filter { it.name != "AppIdentity.kt" }
            .filter { it.readText().contains("\"${AppIdentity.NAME}\"") }
            .map { it.name }
        assertEquals(emptyList(), offenders, "имя приложения записано литералом мимо AppIdentity")
    }

    /**
     * «Мафия» осталась названием фракции. Проверка стоит затем, что переименование
     * приложения — самый частый способ случайно переименовать фракцию.
     */
    @Test
    fun `фракция по-прежнему называется Мафией`() {
        val faction = AppSourceTree
            .file("app/src/main/kotlin/me/strlnkv/mafia/app/common/FactionText.kt")
            .readText()
        assertTrue(faction.contains("\"Мафия\""), "фракция потеряла имя вместе с приложением")
    }
}
```

- [ ] **Step 2: Прогнать и убедиться, что падает**

Run: `./gradlew :app:testDebugUnitTest --tests '*AppIdentityTest*'`
Expected: FAIL — `Unresolved reference: AppIdentity`

- [ ] **Step 3: Завести источник имени**

Создать `app/src/main/kotlin/me/strlnkv/mafia/app/AppIdentity.kt`:

```kotlin
package me.strlnkv.mafia.app

/**
 * Как приложение себя называет.
 *
 * Одно место на манифест, главный экран и «О приложении». До этого имя стояло тремя
 * литералами, и переименование пришлось бы делать трижды — а промах нашёлся бы на
 * витрине магазина, где имя видно первым.
 *
 * **Подпись отвечает на вопрос, которого экран себе не задавал.** «Консильери» — имя
 * программы, но не рассказ о ней: с тем же успехом это могла быть онлайн-игра, свод
 * правил или таймер. Подпись стоит на главном экране под именем и в «О приложении».
 */
object AppIdentity {

    /** Имя приложения: в лаунчере, в шапке главного экрана, на экране «О приложении». */
    const val NAME = "Консильери"

    /** Чем приложение занято. Одна строка, без точки: это подпись, а не предложение. */
    const val TAGLINE = "Правая рука ведущего Мафии"
}
```

- [ ] **Step 4: Переставить три литерала на источник**

В `app/src/main/AndroidManifest.xml:13` заменить

```xml
        android:label="Мафия"
```

на

```xml
        android:label="Консильери"
```

В `app/src/main/kotlin/me/strlnkv/mafia/app/main/MainScreen.kt` заменить строку 139

```kotlin
            text = "Мафия",
```

на

```kotlin
            text = AppIdentity.NAME,
```

и добавить импорт в блок импортов файла:

```kotlin
import me.strlnkv.mafia.app.AppIdentity
```

В `app/src/main/kotlin/me/strlnkv/mafia/app/settings/AboutScreen.kt` заменить строку 161

```kotlin
    val name = "Мафия"
```

на

```kotlin
    val name = AppIdentity.NAME
```

и добавить импорт:

```kotlin
import me.strlnkv.mafia.app.AppIdentity
```

- [ ] **Step 5: Прогнать и убедиться, что проходит**

Run: `./gradlew :app:testDebugUnitTest --tests '*AppIdentityTest*'`
Expected: PASS, четыре теста

- [ ] **Step 6: Прогнать весь модуль — переименование трогает чужие проверки**

Run: `./gradlew :app:testDebugUnitTest`
Expected: PASS. Если падает `AppStrings`-проверка стиля речи — читать её сообщение:
она проверяет строки модуля, и новое имя обязано ей соответствовать.

- [ ] **Step 7: Коммит**

```bash
git add app/src/main/kotlin/me/strlnkv/mafia/app/AppIdentity.kt \
        app/src/test/kotlin/me/strlnkv/mafia/app/AppIdentityTest.kt \
        app/src/main/AndroidManifest.xml \
        app/src/main/kotlin/me/strlnkv/mafia/app/main/MainScreen.kt \
        app/src/main/kotlin/me/strlnkv/mafia/app/settings/AboutScreen.kt
git commit -m "feat: приложение называется Консильери, и называется в одном месте

Имя стояло тремя литералами: манифест, главный экран, «О приложении».
Переименование втроём — это переименование, которое однажды сделают дважды.

Рядом ловушка: «Мафия» это ещё и название фракции. Проверка на неё стоит
в тесте, потому что замена по файлам сломала бы речь ночи молча."
```

---

### Task 2: Рисунки контролов — карандаш, список, стол

Три новых рисунка. Они **не относятся к `MenuGlyph`**: тот заведён под навигацию главного
экрана и так и записан в своём KDoc. Карандаш, список и стол — третья категория:
контрол внутри экрана. Отдельный файл со своим доводом дешевле, чем растянуть чужой.

Вокабуляр чернил (`MenuInk`, поле 24 × 24, толщина) переиспользуется — вторая копия
примитивов разошлась бы с первой молча.

**Files:**
- Create: `app/src/main/kotlin/me/strlnkv/mafia/app/common/ControlGlyph.kt`
- Create: `app/src/test/kotlin/me/strlnkv/mafia/app/common/ControlGlyphTest.kt`

- [ ] **Step 1: Написать падающий тест**

Создать `app/src/test/kotlin/me/strlnkv/mafia/app/common/ControlGlyphTest.kt`:

```kotlin
package me.strlnkv.mafia.app.common

import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Рисунки контролов: карандаш, список, стол.
 *
 * Проверяется то же, что у рисунков навигации, и по той же причине: на скриншоте одного
 * телефона не видно, вылезла ли обводка за поле. Плюс одно своё: **набор закрыт**.
 * Четвёртый рисунок здесь заводится решением, а не тем, что понадобился значок.
 */
class ControlGlyphTest {

    @Test
    fun `у каждого контрола есть рисунок`() {
        ControlMark.entries.forEach { mark ->
            assertTrue(controlInk(mark).isNotEmpty(), "$mark рисуется ничем")
        }
    }

    /**
     * Рисунок вместе с обводкой помещается в поле 24 × 24 с запасом на половину толщины:
     * обводка ложится по центру линии, и фигура, дотянувшаяся до края, срезалась бы
     * `Canvas` без единого слова.
     */
    @Test
    fun `рисунок с обводкой не вылезает за поле`() {
        val margin = MENU_STROKE / 2f
        ControlMark.entries.forEach { mark ->
            val box = controlBounds(mark)
            assertTrue(box.left >= margin, "$mark вылез за левый край: ${box.left}")
            assertTrue(box.top >= margin, "$mark вылез за верхний край: ${box.top}")
            assertTrue(box.right <= GLYPH_FIELD - margin, "$mark вылез за правый край: ${box.right}")
            assertTrue(box.bottom <= GLYPH_FIELD - margin, "$mark вылез за нижний край: ${box.bottom}")
        }
    }

    @Test
    fun `набор контролов закрыт`() {
        assertTrue(
            ControlMark.entries.size == 3,
            "в наборе контролов ${ControlMark.entries.size} рисунков: четвёртый заводится решением",
        )
    }
}

/** Габарит рисунка в единицах поля. */
private data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float)

private fun controlBounds(mark: ControlMark): Box {
    var minX = Float.MAX_VALUE
    var minY = Float.MAX_VALUE
    var maxX = -Float.MAX_VALUE
    var maxY = -Float.MAX_VALUE
    fun eat(x: Float, y: Float) {
        if (x < minX) minX = x
        if (x > maxX) maxX = x
        if (y < minY) minY = y
        if (y > maxY) maxY = y
    }
    controlInk(mark).forEach { ink ->
        when (ink) {
            is MenuInk.Ring -> {
                eat(ink.center.x - ink.radius, ink.center.y - ink.radius)
                eat(ink.center.x + ink.radius, ink.center.y + ink.radius)
            }
            is MenuInk.Poly -> ink.points.forEach { eat(it.x, it.y) }
            is MenuInk.Curve -> listOf(ink.from, ink.c1, ink.c2, ink.to).forEach { eat(it.x, it.y) }
            is MenuInk.Solid -> {
                eat(ink.center.x - ink.frame / 2f, ink.center.y - ink.frame / 2f)
                eat(ink.center.x + ink.frame / 2f, ink.center.y + ink.frame / 2f)
            }
        }
    }
    return Box(minX, minY, maxX, maxY)
}
```

- [ ] **Step 2: Прогнать и убедиться, что падает**

Run: `./gradlew :app:testDebugUnitTest --tests '*ControlGlyphTest*'`
Expected: FAIL — `Unresolved reference: ControlMark`

- [ ] **Step 3: Завести рисунки**

Создать `app/src/main/kotlin/me/strlnkv/mafia/app/common/ControlGlyph.kt`:

```kotlin
package me.strlnkv.mafia.app.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp

/**
 * Три рисунка контролов: карандаш, список, стол.
 *
 * **Это третья категория, и она заведена решением разбора.** Первая — алфавит §5: фракции
 * и роли, закрытый набор, который ведущий обязан читать. Вторая — навигация главного
 * экрана ([MenuMark]): рисунок называет клетку быстрее подписи, и под каждым стоит слово.
 * Здесь третья: **контрол внутри экрана**, у которого слова нет и не будет, потому что
 * слово на этом месте занимало бы шапку списка целиком.
 *
 * Правило §5 «слово выигрывает у силуэта» этим не отменяется, а получает границу:
 * силуэт выигрывает там, где слово повторяется вдоль списка или спорит с заголовком.
 * Карандаш стоит вместо «Править», два знака вида — вместо «Список» и «Стол».
 *
 * Чернила берутся у навигации ([MenuInk], поле 24 × 24, толщина [MENU_STROKE]): вторая
 * копия примитивов разошлась бы с первой молча и по одной правке за раз.
 *
 * Набор закрыт тремя. Четвёртый рисунок заводится решением, а не тем, что понадобился
 * значок, — иначе через полгода здесь набор значков, которого §5 не заводит.
 */
enum class ControlMark {
    /** Войти в режим правки списка. Выход из режима — слово «Готово», а не знак. */
    EDIT,

    /** Вид списком: три строки. */
    LIST,

    /** Вид столом: круг стола и три места вокруг. */
    TABLE,
}

/**
 * Чернила рисунков контролов. Координаты — в единицах поля 24 × 24 ([GLYPH_FIELD]),
 * как у навигации.
 */
internal fun controlInk(mark: ControlMark): List<MenuInk> = when (mark) {
    // Карандаш: корпус ломаной с хвостом-остриём и поперечина ободка. Ластика нет —
    // на двадцати dp он превращается в утолщение и читается как ошибка рисунка.
    ControlMark.EDIT -> listOf(
        MenuInk.Poly(
            points = listOf(
                Offset(16.2f, 4.4f),
                Offset(19.6f, 7.8f),
                Offset(8.4f, 19.0f),
                Offset(4.4f, 19.6f),
                Offset(5.0f, 15.6f),
            ),
            closed = true,
        ),
        MenuInk.Poly(listOf(Offset(13.2f, 7.4f), Offset(16.6f, 10.8f))),
    )

    // Список: три строки одной длины. Разной длины они читались бы как текст, а это вид.
    ControlMark.LIST -> listOf(
        MenuInk.Poly(listOf(Offset(4.4f, 7.2f), Offset(19.6f, 7.2f))),
        MenuInk.Poly(listOf(Offset(4.4f, 12.0f), Offset(19.6f, 12.0f))),
        MenuInk.Poly(listOf(Offset(4.4f, 16.8f), Offset(19.6f, 16.8f))),
    )

    // Стол: столешница и три места вокруг. Три, а не четыре: четыре читаются как сетка,
    // а сетка мест в приложении есть и значит другое.
    ControlMark.TABLE -> listOf(
        MenuInk.Ring(Offset(12f, 12f), 5.2f),
        MenuInk.Ring(Offset(12f, 4.2f), 1.7f),
        MenuInk.Ring(Offset(18.6f, 15.6f), 1.7f),
        MenuInk.Ring(Offset(5.4f, 15.6f), 1.7f),
    )
}

/**
 * Рисунок контрола. Цвет передаётся, а не берётся из палитры: на выбранном сегменте он
 * цвет фона, на невыбранном — приглушённый, и решает это контрол, а не рисунок.
 */
@Composable
fun ControlGlyph(mark: ControlMark, color: Color, modifier: Modifier = Modifier, size: Dp = MENU_GLYPH) {
    require(size >= MENU_GLYPH_MIN) { "рисунок контрола в $size: ниже $MENU_GLYPH_MIN он не читается" }
    Canvas(modifier = modifier.size(size)) { drawInk(controlInk(mark), color) }
}
```

- [ ] **Step 3b: Выделить отрисовку чернил, чтобы не копировать её**

Сейчас `MenuGlyph.kt:247` держит `drawMenuMark`, который сам зовёт `menuInk(mark)`
и тут же рисует. Второй набор чернил ему не передать. Разделить на два: цикл отрисовки
и выбор чернил.

В `app/src/main/kotlin/me/strlnkv/mafia/app/common/MenuGlyph.kt` заменить тело
`drawMenuMark` на

```kotlin
internal fun DrawScope.drawMenuMark(mark: MenuMark, color: Color) = drawInk(menuInk(mark), color)

/**
 * Отрисовка чернил — одна на все наборы: навигацию ([menuInk]) и контролы
 * ([controlInk]). Вторая копия этого цикла разошлась бы с первой молча и по одной
 * правке за раз — ровно то, от чего заведён сам [MenuInk].
 */
internal fun DrawScope.drawInk(ink: List<MenuInk>, color: Color) {
    val unit = size.minDimension / GLYPH_FIELD
    val line = Stroke(
        width = glyphStrokePx(MENU_STROKE, unit),
        cap = StrokeCap.Round,
        join = StrokeJoin.Round,
    )

    ink.forEach { piece ->
        when (piece) {
            is MenuInk.Solid -> drawPrimitive(
                primitive = piece.primitive,
                center = piece.center * unit,
                frame = piece.frame * unit,
                style = null,
                color = color,
            )

            is MenuInk.Ring -> drawCircle(color, piece.radius * unit, piece.center * unit, style = line)

            is MenuInk.Poly -> drawPath(polyPath(piece, unit), color, style = line)

            is MenuInk.Curve -> drawPath(curvePath(piece, unit), color, style = line)
        }
    }
}
```

Поведение не меняется: тот же цикл, тот же `Stroke`, те же ветки. Меняется только то,
что чернила теперь **передаются**, а не выбираются внутри.

- [ ] **Step 4: Прогнать и убедиться, что проходит**

Run: `./gradlew :app:testDebugUnitTest --tests '*ControlGlyphTest*'`
Expected: PASS, три теста

- [ ] **Step 5: Коммит**

```bash
git add app/src/main/kotlin/me/strlnkv/mafia/app/common/ControlGlyph.kt \
        app/src/test/kotlin/me/strlnkv/mafia/app/common/ControlGlyphTest.kt \
        app/src/main/kotlin/me/strlnkv/mafia/app/common/MenuGlyph.kt
git commit -m "feat: рисунки контролов — карандаш, список, стол

Третья категория рядом с алфавитом §5 и навигацией главного экрана: контрол
внутри экрана, у которого слова нет, потому что слово заняло бы шапку списка.

Правило «слово выигрывает у силуэта» не отменяется, а получает границу:
силуэт выигрывает там, где слово повторяется вдоль списка или спорит
с заголовком. Набор закрыт тремя."
```

---

### Task 3: «Править» становится карандашом

Слово в шапке списка спорит ростом с заголовком и занимает место, которого на 360 dp нет.
В покое — карандаш в круге, тем же кругом, что несут настройки. В правке — слово «Готово»:
**вход показывается, выход называется**, потому что выход из режима надо найти наверняка.

**Files:**
- Modify: `app/src/main/kotlin/me/strlnkv/mafia/app/common/RowSign.kt`
- Modify: `app/src/test/kotlin/me/strlnkv/mafia/app/common/ListModeTest.kt`

- [ ] **Step 1: Дописать падающий тест**

В `app/src/test/kotlin/me/strlnkv/mafia/app/common/ListModeTest.kt` добавить внутрь класса:

```kotlin
    // ── Вход показывается, выход называется ──────────────────────────────────────

    /**
     * В покое переключатель — карандаш, в правке — слово. Разведены они не для красоты:
     * войти в правку ведущий может наугад и без потерь, а **выйти обязан найти наверняка**,
     * и слово находится быстрее силуэта.
     */
    @Test
    fun `в покое карандаш, в правке слово`() {
        assertTrue(ListRow.modeShowsGlyph(editing = false), "в покое переключатель не карандаш")
        assertFalse(ListRow.modeShowsGlyph(editing = true), "в правке переключатель не слово")
    }

    /**
     * Подпись для TalkBack есть в обоих видах: знак экономит место на экране,
     * а не смысл (§5).
     */
    @Test
    fun `подпись есть в обоих видах`() {
        assertEquals("Править", ListRow.modeLabel(editing = false))
        assertEquals("Готово", ListRow.modeLabel(editing = true))
    }
```

- [ ] **Step 2: Прогнать и убедиться, что падает**

Run: `./gradlew :app:testDebugUnitTest --tests '*ListModeTest*'`
Expected: FAIL — `Unresolved reference: modeShowsGlyph`

- [ ] **Step 3: Завести правило и перерисовать контрол**

В `app/src/main/kotlin/me/strlnkv/mafia/app/common/RowSign.kt` внутри `object ListRow`
**после** существующей `modeLabel` добавить:

```kotlin
    /**
     * Показывает ли переключатель вида рисунок вместо слова.
     *
     * В покое — карандаш: слово «Править» в шапке спорит ростом с заголовком списка
     * и на 360 dp отнимает у него треть строки. В правке — слово «Готово»: войти
     * в режим можно наугад, а **выйти надо найти наверняка**.
     */
    fun modeShowsGlyph(editing: Boolean): Boolean = !editing
```

Затем заменить тело `ListModeButton` целиком на:

```kotlin
@Composable
fun ListModeButton(editing: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val label = ListRow.modeLabel(editing)
    val colors = LocalMafiaColors.current
    Box(
        modifier = modifier
            .size(ListRow.SLOT)
            .clickable(onClick = onClick, role = Role.Button, onClickLabel = label)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        if (ListRow.modeShowsGlyph(editing)) {
            Box(
                modifier = Modifier
                    .size(ListRow.SIGN)
                    .clip(CircleShape)
                    .border(1.dp, colors.border, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                ControlGlyph(mark = ControlMark.EDIT, color = colors.textDim, size = MENU_GLYPH_MIN)
            }
        } else {
            Text(text = label, style = MafiaType.body, color = colors.text)
        }
    }
}
```

Имена цветов проверены по палитре: `text`, `textDim`, `ground`, `textInert`, `hairline`,
`border`, `raised` — других в `LocalMafiaColors` нет. Ширина слота не меняется:
`ListRow.SLOT` = 48 dp в обоих видах, поэтому шапка не дёргается при переключении.

- [ ] **Step 4: Прогнать и убедиться, что проходит**

Run: `./gradlew :app:testDebugUnitTest --tests '*ListModeTest*'`
Expected: PASS

- [ ] **Step 5: Прогнать реестр кнопок — он следит за чужими компонентами**

Run: `./gradlew :app:testDebugUnitTest --tests '*ButtonRegistryTest*'`
Expected: PASS. Если падает — прочитать сообщение: реестр знает, какими контролами
разрешено рисовать, и новый вид переключателя мог в него не входить.

- [ ] **Step 6: Коммит**

```bash
git add app/src/main/kotlin/me/strlnkv/mafia/app/common/RowSign.kt \
        app/src/test/kotlin/me/strlnkv/mafia/app/common/ListModeTest.kt
git commit -m "feat: «Править» стало карандашом, «Готово» осталось словом

Слово в шапке спорит ростом с заголовком списка и на 360 dp отнимает у него
треть строки. Разведены вход и выход намеренно: войти в правку можно наугад
и без потерь, а выйти надо найти наверняка — слово находится быстрее силуэта.

Слот 48 dp в обоих видах, поэтому шапка не дёргается при переключении."
```

---

### Task 4: Тоггл вида список/стол

Вид выбирают на рассадке и на итоге партии. Сейчас это две пилюли со словами; слова
занимают строку, которая нужнее счётчику мест. Тоггл — знаки без слов, цель касания 48.

**Files:**
- Create: `app/src/main/kotlin/me/strlnkv/mafia/app/common/ViewToggle.kt`
- Create: `app/src/test/kotlin/me/strlnkv/mafia/app/common/ViewToggleTest.kt`

- [ ] **Step 1: Написать падающий тест**

Создать `app/src/test/kotlin/me/strlnkv/mafia/app/common/ViewToggleTest.kt`:

```kotlin
package me.strlnkv.mafia.app.common

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Переключатель вида: список или стол.
 *
 * Утверждение одно: **у знака без слова обязана быть подпись для TalkBack**, и она
 * называет вид, а не действие. «Показать столом» — это действие; «Стол» — это вид,
 * в который переключаются, и именно его объявляет экранный диктор.
 */
class ViewToggleTest {

    @Test
    fun `у каждого вида есть подпись`() {
        SeatView.entries.forEach { view ->
            assertTrue(viewLabel(view).isNotBlank(), "$view без подписи для TalkBack")
        }
    }

    @Test
    fun `подписи называют вид`() {
        assertEquals("Список", viewLabel(SeatView.LIST))
        assertEquals("Стол", viewLabel(SeatView.TABLE))
    }

    @Test
    fun `набор видов закрыт двумя`() {
        assertEquals(2, SeatView.entries.size, "третий вид заводится решением, а не значком")
    }
}
```

- [ ] **Step 2: Прогнать и убедиться, что падает**

Run: `./gradlew :app:testDebugUnitTest --tests '*ViewToggleTest*'`
Expected: FAIL — `Unresolved reference: SeatView`

- [ ] **Step 3: Завести тоггл**

Создать `app/src/main/kotlin/me/strlnkv/mafia/app/common/ViewToggle.kt`:

```kotlin
package me.strlnkv.mafia.app.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.theme.LocalMafiaColors

/** Вид, в котором показывают места: списком или столом. */
enum class SeatView { LIST, TABLE }

/** Подпись вида для экранного диктора. Называет **вид**, а не действие над ним. */
fun viewLabel(view: SeatView): String = when (view) {
    SeatView.LIST -> "Список"
    SeatView.TABLE -> "Стол"
}

/**
 * Переключатель вида — знаки без слов.
 *
 * Слова «Список» и «Стол» занимали строку, которая на рассадке нужнее счётчику мест,
 * а на итоге партии — заголовку победителя. Знаки заучивать не приходится: их два,
 * они соседи, и один из них всегда выбран — то есть значение второго читается
 * из первого.
 *
 * Цель касания каждого сегмента — 48 dp (§4), рисунок 16. Выбранный сегмент залит
 * костью: это тот же способ показать состояние, что у выбранной плитки места.
 */
@Composable
fun ViewToggle(
    current: SeatView,
    onSelect: (SeatView) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalMafiaColors.current
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .border(1.dp, colors.hairline, RoundedCornerShape(24.dp))
            .padding(2.dp),
    ) {
        SeatView.entries.forEach { view ->
            val selected = view == current
            val label = viewLabel(view)
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .then(if (selected) Modifier.background(colors.text) else Modifier)
                    .clickable(onClick = { onSelect(view) }, role = Role.Button, onClickLabel = label)
                    .semantics { contentDescription = label },
                contentAlignment = Alignment.Center,
            ) {
                ControlGlyph(
                    mark = if (view == SeatView.LIST) ControlMark.LIST else ControlMark.TABLE,
                    color = if (selected) colors.ground else colors.textDim,
                    size = MENU_GLYPH_MIN,
                )
            }
        }
    }
}
```

`colors.ground` — цвет фона экрана, он же цвет текста на залитой кнопке; имя проверено
по палитре.

- [ ] **Step 4: Прогнать и убедиться, что проходит**

Run: `./gradlew :app:testDebugUnitTest --tests '*ViewToggleTest*'`
Expected: PASS, три теста

- [ ] **Step 5: Прогнать весь модуль**

Run: `./gradlew :app:testDebugUnitTest`
Expected: PASS

- [ ] **Step 6: Коммит**

```bash
git add app/src/main/kotlin/me/strlnkv/mafia/app/common/ViewToggle.kt \
        app/src/test/kotlin/me/strlnkv/mafia/app/common/ViewToggleTest.kt
git commit -m "feat: переключатель вида список/стол знаками

Слова занимали строку, которая на рассадке нужнее счётчику мест, а на итоге
партии — заголовку победителя. Знаки заучивать не приходится: их два, они
соседи, и один всегда выбран — значение второго читается из первого.

Компонент заведён, но ещё никем не вызывается: рассадка и итог партии
переходят на него в планах 4 и 5."
```

---

### Task 5: Разделители стоят между элементами списка

В модуле **двадцать** вызовов `HorizontalDivider`, и только один под условием
(`SeatingScreen.kt:844`). Но не все двадцать одинаковы: часть разделяет **секции**
(«Экран в партии» и «Умолчания стола» в настройках, группы фракций в составе стола),
и там линия принадлежит разрыву между группами, а не последнему элементу.

Правило: **линия внутри цикла по элементам списка стоит между ними**. Линия между
секциями — не она, и условия не требует. Проверка держит список разрешённых мест
с причиной у каждого — тем же способом, что `ButtonRegistryTest` держит реестр кнопок.

**Files:**
- Create: `app/src/test/kotlin/me/strlnkv/mafia/app/common/DividerRuleTest.kt`
- Modify: `app/src/main/kotlin/me/strlnkv/mafia/app/club/ClubScreen.kt:158,184`
- Modify: `app/src/main/kotlin/me/strlnkv/mafia/app/archive/ArchiveScreen.kt:143`
- Modify: `app/src/main/kotlin/me/strlnkv/mafia/app/roles/RoleListScreen.kt:143,161`
- Modify: `app/src/main/kotlin/me/strlnkv/mafia/app/stats/StatsScreen.kt:122`
- Modify: `app/src/main/kotlin/me/strlnkv/mafia/app/over/GameOverScreen.kt:115`
- Modify: `app/src/main/kotlin/me/strlnkv/mafia/app/archive/GameCardScreen.kt:87`

- [ ] **Step 1: Написать падающий тест**

Создать `app/src/test/kotlin/me/strlnkv/mafia/app/common/DividerRuleTest.kt`:

```kotlin
package me.strlnkv.mafia.app.common

import kotlin.test.Test
import kotlin.test.assertEquals
import me.strlnkv.mafia.app.AppSourceTree

/**
 * Разделитель стоит **между** строками списка, а не после каждой.
 *
 * Хвостовая линия закрывает список снизу и читается как начало следующей строки,
 * которой нет. Видно это только на последнем экране прокрутки — поэтому проверка
 * читает текст программы, а не кадр.
 *
 * **У правила есть граница, и проходит она по тому, что линия разделяет.** Между
 * секциями («Экран в партии» и «Умолчания стола», группы фракций в составе стола)
 * линия принадлежит разрыву между группами, а не последнему элементу, и условия
 * не требует. Такие места перечислены поимённо: список с причиной у каждого дешевле
 * догадливой проверки, которая однажды пропустит настоящее нарушение.
 */
class DividerRuleTest {

    /**
     * Линии между секциями. Каждая — не список, а разрыв между группами.
     * Ключ — имя файла, значение — почему.
     */
    private val sectionRules = mapOf(
        "SettingsScreen.kt" to "разрывы между группами настроек",
        "TableSetupScreen.kt" to "разрывы между фракциями и правилами",
        "RoleEditorScreen.kt" to "разрывы между группами формы",
        "SeatingScreen.kt" to "разрыв под шапкой и линия между строками уже под условием",
        "NightSummaryScreen.kt" to "границы «Вслух» и «Себе» — они и есть содержание экрана",
        "NightBoard.kt" to "разрывы между стадиями конвейера",
    )

    @Test
    fun `разделитель списка не рисуется после последней строки`() {
        val offenders = AppSourceTree.files()
            .filter { it.name !in sectionRules }
            .flatMap { file ->
                val lines = file.readText().lines()
                lines.mapIndexedNotNull { i, line ->
                    if (!line.contains("HorizontalDivider(")) return@mapIndexedNotNull null
                    val guarded = line.contains("if (") ||
                        (i > 0 && lines[i - 1].contains("if ("))
                    if (guarded) null else "${file.name}:${i + 1}"
                }
            }
        assertEquals(
            emptyList(),
            offenders,
            "разделитель рисуется безусловно — значит и после последней строки",
        )
    }

    /**
     * Список разрешённых мест **не разрастается молча**. Каждое новое имя в нём —
     * это решение, а не способ погасить красный тест.
     */
    @Test
    fun `список секционных линий закрыт`() {
        assertEquals(6, sectionRules.size, "в списке секционных линий прибавилось имя — это решение")
        sectionRules.forEach { (file, reason) ->
            assertEquals(true, reason.isNotBlank(), "$file попал в список без причины")
        }
    }
}
```

- [ ] **Step 2: Прогнать и убедиться, что падает**

Run: `./gradlew :app:testDebugUnitTest --tests '*DividerRuleTest*'`
Expected: FAIL. В отчёте — `ClubScreen.kt:158`, `ClubScreen.kt:184`, `ArchiveScreen.kt:143`,
`RoleListScreen.kt:143`, `RoleListScreen.kt:161`, `StatsScreen.kt:122`,
`GameOverScreen.kt:115`, `GameCardScreen.kt:87`

- [ ] **Step 3: Поставить условие в каждом месте из отчёта**

Открыть каждый файл из отчёта. Все восемь мест — линии внутри цикла по строкам списка.
Привести каждое к виду

```kotlin
                            if (index < items.lastIndex) {
                                HorizontalDivider(color = LocalMafiaColors.current.hairline)
                            }
```

где `index` — индекс текущей строки, `items` — список, по которому идёт цикл.

**Если цикл сейчас без индекса** (`items(list) { item -> ... }` или `forEach`), заменить
на `itemsIndexed(list) { index, item -> ... }` либо `forEachIndexed { index, item -> ... }`
и взять `index` оттуда.

**Если строки идут секциями** (клуб: гости и клуб; роли: свои, встроенные, скрытые), условие
берёт `lastIndex` **своей** секции: линия закрывает секцию не снизу, а между её строками.

- [ ] **Step 4: Прогнать и убедиться, что проходит**

Run: `./gradlew :app:testDebugUnitTest --tests '*DividerRuleTest*'`
Expected: PASS, два теста

- [ ] **Step 5: Прогнать весь модуль**

Run: `./gradlew :app:testDebugUnitTest`
Expected: PASS

- [ ] **Step 6: Коммит**

```bash
git add app/src/main/kotlin/me/strlnkv/mafia/app/ \
        app/src/test/kotlin/me/strlnkv/mafia/app/common/DividerRuleTest.kt
git commit -m "fix: разделитель стоит между строками списка, а не после каждой

Хвостовая линия закрывала список снизу и читалась как начало следующей
строки, которой нет. Видно это только на последнем экране прокрутки,
поэтому проверка читает текст программы, а не кадр.

У правила есть граница: линия между секциями принадлежит разрыву между
группами, а не последнему элементу. Такие места перечислены поимённо
с причиной у каждого — список с доводами дешевле догадливой проверки,
которая однажды пропустит настоящее нарушение."
```

---

## Приёмка плана

- [ ] `./gradlew :app:testDebugUnitTest` — зелёный
- [ ] `./gradlew :app:assembleDebug` — собирается
- [ ] Имя приложения в лаунчере — «Консильери»
- [ ] Шапка клуба, ролей и архива несёт карандаш; в правке — «Готово»
- [ ] `ViewToggle` заведён и покрыт тестом, но ещё никем не вызывается — это ожидаемо

## Чего этот план не делает

Не трогает раскладку ни одного экрана. Главный экран, справочники, подготовка и партия —
планы 2–5. Причина порядка: карандаш, тоггл и разделители нужны всем четырём, и делать
их по ходу перерисовки значило бы сделать трижды по-разному.
