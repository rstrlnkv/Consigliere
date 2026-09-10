package me.strlnkv.mafia.app.settings

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import me.strlnkv.mafia.data.CustomRoleRepository
import me.strlnkv.mafia.engine.RoleCatalog

/**
 * Единственное, чего экран «О приложении» не знает сам: сколько ролей в каталоге.
 *
 * Версия и номер сборки лежат в `BuildConfig` и доступны без диска; каталог собирается
 * из встроенных ролей и заведённых ведущим, то есть требует чтения базы.
 *
 * Снимок на открытие, а не подписка: каталог меняется в редакторе ролей, экран «О приложении»
 * при этом закрыт, и на обратном пути он открывается заново. Подписка здесь означала бы
 * живой поток ради числа, которое смотрят один раз.
 *
 * `null` до первого ответа — не ноль. Ноль ролей означал бы, что играть нечем, а встроенных
 * ролей в каталоге двадцать одна; показать ноль на кадр значило бы соврать.
 */
class AboutViewModel(private val customRoles: CustomRoleRepository) {

    private val _roles = MutableStateFlow<Int?>(null)
    val roles: StateFlow<Int?> = _roles

    suspend fun refresh(builtIn: RoleCatalog) {
        _roles.value = customRoles.catalog(builtIn).all.size
    }
}
