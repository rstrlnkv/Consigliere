package me.strlnkv.mafia.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import me.strlnkv.mafia.engine.Ability
import me.strlnkv.mafia.engine.ActionKind
import me.strlnkv.mafia.engine.Actor
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.Cadence
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.Game
import me.strlnkv.mafia.engine.NightAction
import me.strlnkv.mafia.engine.Passive
import me.strlnkv.mafia.engine.Priority
import me.strlnkv.mafia.engine.Role
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.RoleId
import me.strlnkv.mafia.engine.Seat
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.TableConfig
import me.strlnkv.mafia.engine.TargetRule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * An export, read back, gives the same club and the same archive.
 *
 * The one copy the host can make himself was one-way until now: `DataExporter` wrote,
 * and nothing read. With cloud backup off (`data_extraction_rules.xml`), this is the
 * insurance, and insurance is only as good as its return trip.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class AnExportComesBackTest {

    private val guard = Role(
        id = RoleId("guard"),
        name = "Сторож",
        faction = Faction.RED,
        abilities = listOf(
            Ability(
                action = ActionKind.PROTECT_NIGHT,
                target = TargetRule.NOT_SELF,
                cadence = Cadence.EVERY_NIGHT,
                actor = Actor.SOLO,
                priority = Priority.PROTECT,
            ),
        ),
        passive = Passive.NONE,
        wakeOrder = 55,
        builtIn = false,
    )

    @Test
    fun `the club, the archive, custom roles and hidden roles come back the same`() = runTest {
        val source = inMemoryData()
        val restored = inMemoryData()
        try {
            source.players.add(name = "Лена", surname = "Иванова", gender = Gender.FEMALE)
            source.archive.create("g1", startedAt = 1_700_000_000_000, game = playedGame())
            source.customRoles.save(guard)
            source.settings.update { it.copy(hiddenRoles = setOf(BuiltInRoles.MANIAC)) }
            val text = source.export.json(at = 1_700_000_100_000)

            val report = restored.import.fromJson(text)

            assertEquals(0, report.rejected, "часть выгрузки не завелась: ${report.problems}")
            assertEquals(
                source.players.observeAll().first().map { it.shortName },
                restored.players.observeAll().first().map { it.shortName },
            )
            assertEquals(
                source.archive.observeAll().first().map { it.id },
                restored.archive.observeAll().first().map { it.id },
            )
            assertEquals(source.archive.load("g1")?.events, restored.archive.load("g1")?.events)
            assertEquals(source.customRoles.observeAll().first(), restored.customRoles.observeAll().first())
            assertEquals(
                source.settings.observe().first().hiddenRoles,
                restored.settings.observe().first().hiddenRoles,
            )
        } finally {
            source.close()
            restored.close()
        }
    }

    @Test
    fun `a foreign file is rejected as a whole, not by half`() = runTest {
        val data = inMemoryData()
        try {
            val report = data.import.fromJson("""{"version":99,"club":[]}""")

            assertTrue(report.rejected > 0)
            assertEquals(
                emptyList(),
                data.players.observeAll().first(),
                "отвергнутая выгрузка не должна оставить половину записей",
            )
        } finally {
            data.close()
        }
    }

    @Test
    fun `a truncated file is rejected as a whole, not by half`() = runTest {
        val source = inMemoryData()
        val data = inMemoryData()
        try {
            source.players.add(name = "Лена")
            val wholeText = source.export.json(at = 1)
            val truncated = wholeText.take(wholeText.length / 2)

            val report = data.import.fromJson(truncated)

            assertTrue(report.rejected > 0)
            assertEquals(
                emptyList(),
                data.players.observeAll().first(),
                "обрезанный файл не должен завести ни одной записи",
            )
        } finally {
            source.close()
            data.close()
        }
    }

    private fun playedGame(): Game {
        val catalog = RoleCatalog.builtIn()
        val roster = mapOf(BuiltInRoles.MAFIA to 1, BuiltInRoles.CIVILIAN to 2)
        val game = Game(catalog)
        game.start(
            TableConfig(roster),
            listOf(
                Seat(SeatNo(1), "Аня", playerId = "p1"),
                Seat(SeatNo(2), "Боря", playerId = "p2"),
                Seat(SeatNo(3), "Вика", playerId = "p3"),
            ),
            roster.keys.map { catalog.role(it) },
        )
        game.assignRoles(
            mapOf(
                SeatNo(1) to BuiltInRoles.MAFIA,
                SeatNo(2) to BuiltInRoles.CIVILIAN,
                SeatNo(3) to BuiltInRoles.CIVILIAN,
            ),
        )
        game.commitNight(listOf(NightAction(SeatNo(1), BuiltInRoles.MAFIA, 0, SeatNo(2))))
        return game
    }

    /**
     * A whole set of `:data`'s repositories over its own in-memory database and its own
     * temporary settings file — never the `MafiaData` singleton, which would hand a second
     * call the very same instance the first one already built and make a round trip
     * impossible to test within one process.
     */
    private class InMemoryData(
        private val db: MafiaDatabase,
        private val settingsJob: Job,
        val players: PlayerRepository,
        val archive: GameArchive,
        val customRoles: CustomRoleRepository,
        val settings: SettingsRepository,
        val export: DataExporter,
        val import: DataImport,
    ) {
        suspend fun close() {
            db.close()
            settingsJob.cancelAndJoin()
        }
    }

    private fun inMemoryData(): InMemoryData {
        val db = testDatabase()
        val job = Job()
        val scope = CoroutineScope(job + Dispatchers.IO)
        val file = File.createTempFile("import-test", ".preferences_pb").also { it.delete() }
        val store: DataStore<Preferences> = PreferenceDataStoreFactory.create(scope = scope) { file }
        val players = RoomPlayerRepository(db.players())
        val settings = DataStoreSettingsRepository(store)
        return InMemoryData(
            db = db,
            settingsJob = job,
            players = players,
            archive = RoomGameArchive(db.games()),
            customRoles = RoomCustomRoleRepository(db.customRoles()),
            settings = settings,
            export = DataExporter(players, db.games(), db.customRoles(), settings),
            import = DataImport(db, db.players(), db.games(), db.customRoles(), settings),
        )
    }
}
