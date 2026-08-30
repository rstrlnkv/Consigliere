package me.strlnkv.mafia.app.setup

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import me.strlnkv.mafia.data.HostSettings
import me.strlnkv.mafia.data.SettingsRepository

/**
 * Тестовый двойник [SettingsRepository]. Robolectric и DataStore не нужны: их собственное
 * поведение — округление до диска, порченый файл, ключ из будущей сборки — уже проверено
 * в `:data`, а здесь проверяется только то, что настройку кто-то читает и кто-то пишет.
 *
 * Значение живёт в памяти между вызовами именно затем, чтобы «вышел и начал новую партию»
 * можно было сыграть без файла: второй `TableSetupViewModel` над тем же двойником — это
 * и есть следующая партия того же вечера.
 */
class FakeSettingsRepository(initial: HostSettings = HostSettings()) : SettingsRepository {

    private val saved = MutableStateFlow(initial)

    override fun observe(): Flow<HostSettings> = saved

    override suspend fun update(settings: HostSettings) {
        saved.value = settings
    }

    override suspend fun update(transform: (HostSettings) -> HostSettings) {
        saved.value = transform(saved.value)
    }
}
