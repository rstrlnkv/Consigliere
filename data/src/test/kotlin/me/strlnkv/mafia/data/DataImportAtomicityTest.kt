package me.strlnkv.mafia.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import me.strlnkv.mafia.engine.EventCodec
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.Passive
import me.strlnkv.mafia.engine.Role
import me.strlnkv.mafia.engine.RoleId
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The whole point of wrapping `fromJson`'s writes in one Room transaction: a row that
 * fails to insert must leave the club and the archive exactly as they were, not half-wiped.
 * Before `withTransaction`, `clearExisting()` committed its deletes on its own, so this same
 * setup — a poisoned row after the wipe — used to leave neither the old club nor the new one.
 *
 * The failing row is a rigged [PlayerDao], not a row that [DataImport]'s own validation
 * would already refuse — [DataImport.problemsIn] runs before a single row moves, so it is
 * not this defect's target; the target is a write that fails for a reason validation cannot
 * see, such as the process dying mid-insert. A thrown exception from the DAO stands in for
 * that.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class DataImportAtomicityTest {

    @Test
    fun `a row that fails to insert leaves the club and the archive exactly as they were`() = runTest {
        val db = testDatabase()
        val job = Job()
        val scope = CoroutineScope(job + Dispatchers.IO)
        val file = File.createTempFile("import-atomicity", ".preferences_pb").also { it.delete() }
        try {
            val store: DataStore<Preferences> = PreferenceDataStoreFactory.create(scope = scope) { file }
            val settings = DataStoreSettingsRepository(store)

            val survivor = PlayerEntity(
                id = "survivor",
                name = "Оля",
                shortName = "Оля",
                accusative = "Олю",
                surname = "",
                gender = null,
                active = true,
            )
            val survivorGame = GameEntity(
                id = "survivor-game",
                startedAt = 1,
                finishedAt = 2,
                playerCount = 3,
                winner = "RED",
                schemaVersion = 4,
                events = """[{"kind":"GameStarted","seats":3}]""",
            )
            val survivorRole = CustomRoleEntity(id = "survivor-role", json = """{"id":"survivor-role"}""")
            db.players().insert(survivor)
            db.games().upsert(survivorGame)
            db.customRoles().upsert(survivorRole)

            val export = DataExport(
                exportedAt = 100,
                players = listOf(
                    ExportedPlayer(
                        id = "ok",
                        name = "Ваня",
                        shortName = "Ваня",
                        accusative = "Ваню",
                        surname = "",
                        gender = null,
                        active = true,
                    ),
                    ExportedPlayer(
                        id = POISON_ID,
                        name = "Боря",
                        shortName = "Боря",
                        accusative = "Борю",
                        surname = "",
                        gender = null,
                        active = true,
                    ),
                ),
                // One game and one role, not empty lists: an empty list here now reads as
                // "the file carries no games/roles" and the erasure rule (this same
                // DataImport, the defect this class exists to fix) would refuse the whole
                // file before the poisoned player ever reaches an insert — as red as the
                // atomicity defect this test targets, and for an unrelated reason.
                games = listOf(
                    ExportedGame(
                        id = "ok-game",
                        startedAt = 1,
                        finishedAt = 2,
                        playerCount = 3,
                        winner = null,
                        schemaVersion = 4,
                        events = EventCodec.encode(emptyList()),
                    ),
                ),
                customRoles = listOf(
                    ExportedRole(
                        id = "ok-role",
                        json = RoleJson.encode(
                            Role(
                                id = RoleId("ok-role"),
                                name = "Своя роль",
                                faction = Faction.RED,
                                abilities = emptyList(),
                                passive = Passive.NONE,
                                wakeOrder = 90,
                                builtIn = false,
                            ),
                        ),
                    ),
                ),
                hiddenRoles = emptyList(),
            )
            val text = Json.encodeToString(DataExport.serializer(), export)

            val riggedPlayers = RiggedPlayerDao(db.players())
            val import = DataImport(db, riggedPlayers, db.games(), db.customRoles(), settings)

            assertFailsWith<IllegalStateException> { import.fromJson(text) }

            assertEquals(
                listOf(survivor),
                db.players().observeAll().first(),
                "a failed insert must not leave the wipe standing on the players table",
            )
            assertEquals(
                listOf(survivorGame),
                db.games().observeAll().first(),
                "the games table was wiped by the same transaction and must roll back with it",
            )
            assertEquals(
                listOf(survivorRole),
                db.customRoles().all(),
                "the custom roles table was wiped by the same transaction and must roll back with it",
            )
        } finally {
            db.close()
            job.cancelAndJoin()
        }
    }

    /** Delegates everywhere except the one id the test poisons, to fail an insert mid-transaction. */
    private class RiggedPlayerDao(private val delegate: PlayerDao) : PlayerDao by delegate {
        override suspend fun insert(player: PlayerEntity) {
            if (player.id == POISON_ID) error("rigged failure for the atomicity test")
            delegate.insert(player)
        }
    }

    private companion object {
        const val POISON_ID = "poison"
    }
}
