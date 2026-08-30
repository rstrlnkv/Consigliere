package me.strlnkv.mafia.app.settings

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import me.strlnkv.mafia.app.setup.FakeSettingsRepository
import me.strlnkv.mafia.data.HostSettings
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.DealMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Экран настроек — вторая рука на том же файле, что и настройка стола: одна пишет
 * «не гасить экран», другая — состав. Поэтому проверяется не только то, что переключатель
 * доезжает до репозитория, но и то, чего он с собой не уносит.
 */
class SettingsViewModelTest {

    private val remembered = HostSettings(
        lastPlayerCount = 13,
        lastRoster = mapOf(BuiltInRoles.SHERIFF to 1, BuiltInRoles.CIVILIAN to 12),
        firstNightIsIntro = false,
    )

    @Test
    fun `the screen shows what is on disk, not the defaults`() = runTest {
        val settings = FakeSettingsRepository(HostSettings(keepScreenOn = false, ignoreSystemFontScaleInGame = true))

        val shown = SettingsViewModel(settings).state.first()

        assertFalse(shown.keepScreenOn)
        assertTrue(shown.ignoreSystemFontScaleInGame)
    }

    @Test
    fun `turning off keep screen on reaches the repository`() = runTest {
        val settings = FakeSettingsRepository()

        SettingsViewModel(settings).setKeepScreenOn(false)

        assertFalse(settings.observe().first().keepScreenOn)
    }

    @Test
    fun `the answer about the system font scale reaches the repository`() = runTest {
        val settings = FakeSettingsRepository()

        SettingsViewModel(settings).setIgnoreSystemFontScaleInGame(true)

        assertTrue(settings.observe().first().ignoreSystemFontScaleInGame)
    }

    @Test
    fun `the brightness knob reaches the repository`() = runTest {
        val settings = FakeSettingsRepository()

        SettingsViewModel(settings).setGameBrightness(0.25f)

        assertEquals(0.25f, settings.observe().first().gameBrightness)
    }

    /**
     * Ползунок отдаёт долю своего диапазона, а диапазон правится одной строкой на экране.
     * Настройка, которой ведущий гасит себе экран посреди ночи, чинится перезапуском
     * приложения, поэтому край держится в модели, а не только на чтении с диска.
     */
    @Test
    fun `the brightness never reaches the repository outside its range`() = runTest {
        val settings = FakeSettingsRepository()
        val vm = SettingsViewModel(settings)

        vm.setGameBrightness(0f)
        assertEquals(0.1f, settings.observe().first().gameBrightness)

        vm.setGameBrightness(3f)
        assertEquals(1f, settings.observe().first().gameBrightness)
    }

    @Test
    fun `the default deal mode reaches the repository`() = runTest {
        val settings = FakeSettingsRepository()

        SettingsViewModel(settings).setDealMode(DealMode.APP_DEALS)

        assertEquals(DealMode.APP_DEALS, settings.observe().first().dealMode)
    }

    /**
     * Главная ловушка этого экрана: настройка, записанная целым `HostSettings`, стёрла бы
     * стол, запомненный прошлой партией, — и «Новая партия» встретила бы ведущего пустым
     * составом сразу после того, как он сходил поменять яркость экрана.
     */
    @Test
    fun `a switch on this screen does not wipe the remembered table`() = runTest {
        val settings = FakeSettingsRepository(remembered)
        val vm = SettingsViewModel(settings)

        vm.setKeepScreenOn(false)
        vm.setGameBrightness(0.3f)
        vm.setIgnoreSystemFontScaleInGame(true)

        val saved = settings.observe().first()
        assertEquals(remembered.lastRoster, saved.lastRoster)
        assertEquals(13, saved.lastPlayerCount)
        assertFalse(saved.firstNightIsIntro)
    }
}
