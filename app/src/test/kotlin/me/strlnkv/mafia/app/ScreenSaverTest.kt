package me.strlnkv.mafia.app

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Навигация переживает пересоздание активности.
 *
 * До этого `AppState` жил в обычном `remember`, и **пересоздание теряло всё**: поворот
 * телефона, смена системного шрифта или возврат из фона после того, как система убрала
 * процесс, выбрасывали ведущего на главный экран посреди ночи. Найдено на телефоне владельца:
 * смена плотности во время партии вернула главное меню.
 *
 * Пересоздание — **штатное событие**, а не редкость, и лечится оно сохранением, а не запретом
 * `configChanges`: запрет скрыл бы симптом и сломал ровно то, ради чего пересоздание
 * существует, — в том числе смену системного шрифта, которую приложение обязано переживать: слоты меряются при реальном масштабе ([[the-game-screens-on-any-phone#A slot is measured from its text, not computed from its type size]]).
 */
class ScreenSaverTest {

    @Test
    fun `у каждого экрана есть своё сохраняемое имя`() {
        val source = source("app/src/main/kotlin/me/strlnkv/mafia/app/AppState.kt")
        // Экраны считаются по объявлению, а не по списку имён: список, сверяемый сам с собой,
        // ничего не держит. Забытый экран сохранится как «нет такого» и вернёт на главный.
        val declared = Regex("""data object (\w+) : Screen""").findAll(source).map { it.groupValues[1] }.toSet()

        // Двенадцать, а не пятнадцать: настройки, справка и правила ушли отдельными
        // активностями, и `Screen` их больше не описывает (`AppState`).
        // Восемь: все справочные экраны переехали отдельными активностями, и `Screen`
        // описывает только экраны `MainActivity` (`AppState`).
        assertTrue(declared.size >= 8, "экранов нашлось ${declared.size} — проверка смотрит не туда")
        assertEquals(
            declared.size,
            SCREEN_NAMES.size,
            "экранов ${declared.size}, а сохраняемых имён ${SCREEN_NAMES.size}",
        )
        assertEquals(
            SCREEN_NAMES.values.toSet().size,
            SCREEN_NAMES.size,
            "два экрана делят одно имя — вернётся не тот",
        )
    }

    /**
     * Имена не выводятся из порядка объявления и не берутся у языка. `ordinal` привязал бы
     * сохранённое состояние к порядку: переставили два экрана — и ведущий, вернувшийся
     * из фона, оказался в чужом.
     */
    @Test
    fun `имена не зависят ни от порядка, ни от языка`() {
        val source = source("app/src/main/kotlin/me/strlnkv/mafia/app/AppState.kt")
        assertTrue("ordinal" !in source, "сохранение поехало по порядку объявления")
        for (name in SCREEN_NAMES.values) {
            assertTrue(name.isNotBlank() && name == name.lowercase(), "имя «$name» не похоже на договор")
        }
    }

    @Test
    fun `состояние возвращается тем же, каким ушло`() {
        val deep = AppState().go(Screen.Seating).go(Screen.TableSetup)
        assertEquals(deep, restoredAppState(deep.saved()))

        val playing = AppState().go(Screen.TableSetup).go(Screen.Seating).startGame()
        assertEquals(playing, restoredAppState(playing.saved()))
        assertTrue(restoredAppState(playing.saved())!!.inGame, "партия вернулась не партией")

        assertEquals(AppState(), restoredAppState(AppState().saved()))
    }

    /**
     * Сохранённое состояние переживает и **обновление приложения**, где экран мог исчезнуть.
     * Вернуть ведущего некуда — но уронить его нельзя тем более.
     */
    @Test
    fun `испорченное сохранение не роняет приложение`() {
        assertNull(restoredAppState(emptyList()), "пустое сохранение обязано вернуть null, а не упасть")
        assertNull(restoredAppState(listOf("night")), "обрезанное сохранение обязано вернуть null")
        assertNull(restoredAppState(listOf("нет-такого", "0")), "исчезнувший экран обязан вернуть null")

        // Исчезнувший экран **в стеке возврата** партию не отменяет: назад станет короче,
        // а ведущий останется там, где был.
        val restored = restoredAppState(listOf("night", "1", "main", "нет-такого"))
        assertEquals(Screen.Night, restored?.screen)
        assertEquals(listOf(Screen.Main), restored?.backStack)
    }

    /**
     * Комментарии снимаются: KDoc, объясняющий, **почему** `ordinal` брать нельзя, — это
     * объяснение, а не вызов. На этом уже попадался `ApiLevelTest`, и попался снова здесь,
     * на первом же прогоне.
     */
    private fun source(rel: String): String {
        val file = AppSourceTree.file(rel)
        assertTrue(file.isFile, "не найден $rel — тест смотрит в пустоту")
        return file.readText()
            .replace(Regex("""/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL), " ")
            .lines().joinToString("\n") { it.substringBefore("//") }
    }
}
