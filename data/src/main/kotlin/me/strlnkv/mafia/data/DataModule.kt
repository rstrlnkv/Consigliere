package me.strlnkv.mafia.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room

/**
 * `internal`, а не `private`: тест на восстановление после порчи файла (9.2) должен
 * открыть ровно этот делегат на настоящем контексте, а не пересобирать свою копию конфигурации,
 * которая могла бы разойтись с боевой и перестать её проверять.
 *
 * Настройки регенерируются сами по себе — обрезанный `.preferences_pb` не повод падать на
 * каждом чтении до переустановки; `emptyPreferences()` откатывает к умолчаниям `HostSettings`.
 */
internal val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(
    name = "host_settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

/**
 * Единственная точка сборки хранилища. Внедрения зависимостей в проекте нет намеренно:
 * приложение маленькое, и Hilt добавил бы больше сборочной магии, чем снял бы кода.
 */
class MafiaData private constructor(
    val players: PlayerRepository,
    val archive: GameArchive,
    val customRoles: CustomRoleRepository,
    val settings: SettingsRepository,
    /** Выгрузка клуба и архива одним файлом. Читает все три хранилища сразу. */
    val export: DataExporter,
    /** The reverse of [export]: rebuilds the club and the archive from a file, replacing what was there. */
    val import: DataImport,
) {
    companion object {
        @Volatile
        private var instance: MafiaData? = null

        fun create(context: Context): MafiaData = instance ?: synchronized(this) {
            instance ?: build(context.applicationContext).also { instance = it }
        }

        private fun build(context: Context): MafiaData {
            // Без `fallbackToDestructiveMigration`: в этой базе лежат сыгранные партии клуба,
            // и «не смог мигрировать — начну с чистой» здесь означает потерянный архив.
            val db = Room.databaseBuilder(context, MafiaDatabase::class.java, "mafia.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .build()
            val players = RoomPlayerRepository(db.players())
            val settings = DataStoreSettingsRepository(context.settingsStore)
            return MafiaData(
                players = players,
                archive = RoomGameArchive(db.games()),
                customRoles = RoomCustomRoleRepository(db.customRoles()),
                settings = settings,
                // Выгрузка ходит в таблицы напрямую, а не через фасады: партию она обязана
                // отдать **тем самым текстом**, который лежит в базе, а `GameArchive` его
                // разбирает — то есть отдаёт уже не то, что записано.
                export = DataExporter(players, db.games(), db.customRoles(), settings),
                // Import writes straight to the DAOs, not through `players`/`customRoles`
                // above — see `DataImport`'s KDoc: a restored player needs the exact `id`
                // and the exact `active` the file carries, not the ones `add()` would invent.
                import = DataImport(db, db.players(), db.games(), db.customRoles(), settings),
            )
        }
    }
}
