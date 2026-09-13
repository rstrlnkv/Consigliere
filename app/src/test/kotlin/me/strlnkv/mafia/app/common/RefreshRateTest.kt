package me.strlnkv.mafia.app.common

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree

/**
 * Какую частоту приложение просит у экрана.
 *
 * Android 15 раздаёт её по категориям, и окно, которое не просит ничего, получает `normal`.
 * На телефоне владельца это 60 Гц при экране в режиме 120: `frameRateCategoryRate
 * {normal=60.0, high=90.0}`. Анимация поднимала до 90 и упиралась.
 *
 * Правило проверяется на JVM, потому что вся его суть — **выбор из списка чисел**, а не
 * работа с платформой: платформенный `Display.Mode` сюда не заходит намеренно.
 */
class RefreshRateTest {

    /** Экран владельца: те же герцы на двух разрешениях сразу. */
    private val ownersPhone = listOf(
        ScreenMode(1272, 2772, 120f), ScreenMode(1272, 2772, 60f), ScreenMode(1272, 2772, 90f),
        ScreenMode(1272, 2772, 144f), ScreenMode(1272, 2772, 165f),
        ScreenMode(1080, 2354, 120f), ScreenMode(1080, 2354, 60f), ScreenMode(1080, 2354, 90f),
        ScreenMode(1080, 2354, 144f), ScreenMode(1080, 2354, 165f),
    )

    @Test
    fun `берётся максимум, а не первый попавшийся`() {
        assertEquals(165f, highestRefreshRate(ownersPhone, ScreenMode(1272, 2772, 120f)))
    }

    /**
     * **Разрешение не меняется.** Тот же список герц телефон предлагает и на меньшем
     * размере; выбор мимо размера сменил бы разрешение посреди партии — то есть переверстал
     * бы приложение ради плавности.
     */
    @Test
    fun `частота выбирается среди режимов нынешнего разрешения`() {
        val small = listOf(
            ScreenMode(1272, 2772, 60f),
            ScreenMode(1080, 2354, 165f),
        )

        assertEquals(
            60f,
            highestRefreshRate(small, ScreenMode(1272, 2772, 60f)),
            "выбрана частота чужого разрешения — приложение переверстается посреди партии",
        )
    }

    @Test
    fun `экран без выбора остаётся при своём`() {
        assertEquals(60f, highestRefreshRate(emptyList(), ScreenMode(1080, 1920, 60f)))
        assertEquals(
            60f,
            highestRefreshRate(listOf(ScreenMode(1080, 1920, 60f)), ScreenMode(1080, 1920, 60f)),
        )
    }

    /**
     * **Просится число, а не категория.** `high` на телефоне владельца значит 90 — категорией
     * потолка не достать, и «плавно» осталось бы на трёх четвертях возможного.
     */
    @Test
    fun `приложение просит число, а не категорию`() {
        val activity = AppSourceTree.file(ACTIVITY).readText()

        assertTrue("requestHighestRefreshRate()" in activity, "приложение перестало просить частоту")
        assertTrue(
            "REQUESTED_FRAME_RATE_CATEGORY" !in activity,
            "частота просится категорией: `high` на телефоне владельца значит 90, а экран умеет 165",
        )
        assertTrue(
            "requestedFrameRate = wanted" in activity,
            "просьба перестала быть числом, посчитанным из режимов экрана",
        )
    }

    /**
     * Число не зашито: следующий телефон даст другое, а «120» в коде некому пересчитать.
     *
     * Comments are stripped through [AppSourceTree.codeText] — this test used to carry its own
     * filter, a fourth dialect of the same step, diverging even from [AppSourceTree.codeLines]: a
     * trailing `// 120f` after code read as code, while `*arrayOf<Any>(appVersion),` read as a
     * comment though it is code on its own line.
     */
    @Test
    fun `частота не зашита числом`() {
        val activity = AppSourceTree.codeText(ACTIVITY)

        // A canary, on the model of PackagingCacheTest's and PackagingAddressTest's own line
        // floors: with the file blanked — a scanner defect, or a file gone empty — `hardcoded`
        // below would be `emptyList()` on nothing having been read at all, and the assertion
        // would pass having proved nothing.
        assertTrue(
            activity.length > MIN_CODE_LENGTH,
            "$ACTIVITY yielded only ${activity.length} characters of code under " +
                "${AppSourceTree.repoRoot().absolutePath} — reading almost nothing",
        )

        val hardcoded = Regex("""(?<![\w.])(60|90|120|144|165)f""").findAll(activity).map { it.value }.toList()
        assertEquals(emptyList(), hardcoded, "частота зашита числом: $hardcoded")
    }

    private companion object {
        const val ACTIVITY = "app/src/main/kotlin/me/strlnkv/mafia/app/MainActivity.kt"

        /** A floor on [ACTIVITY]'s stripped text, well under its actual size, so a blanked or
         * truncated file fails here rather than letting the search above find nothing and say
         * nothing. */
        const val MIN_CODE_LENGTH = 2000
    }
}
