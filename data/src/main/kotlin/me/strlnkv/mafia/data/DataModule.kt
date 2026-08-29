package me.strlnkv.mafia.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "host_settings")

/**
 * Единственная точка сборки хранилища. Внедрения зависимостей в проекте нет намеренно:
 * приложение маленькое, и Hilt добавил бы больше сборочной магии, чем снял бы кода.
 */
class MafiaData private constructor(
    val players: PlayerRepository,
    val archive: GameArchive,
    val customRoles: CustomRoleRepository,
    val settings: SettingsRepository,
) {
    companion object {
        @Volatile
        private var instance: MafiaData? = null

        fun create(context: Context): MafiaData = instance ?: synchronized(this) {
            instance ?: build(context.applicationContext).also { instance = it }
        }

        private fun build(context: Context): MafiaData {
            val db = Room.databaseBuilder(context, MafiaDatabase::class.java, "mafia.db").build()
            return MafiaData(
                players = RoomPlayerRepository(db.players()),
                archive = RoomGameArchive(db.games()),
                customRoles = RoomCustomRoleRepository(db.customRoles()),
                settings = DataStoreSettingsRepository(context.settingsStore),
            )
        }
    }
}
