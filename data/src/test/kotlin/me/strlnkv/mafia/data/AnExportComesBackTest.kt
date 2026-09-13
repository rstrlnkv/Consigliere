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
import kotlinx.serialization.json.Json
import me.strlnkv.mafia.engine.Ability
import me.strlnkv.mafia.engine.ActionKind
import me.strlnkv.mafia.engine.Actor
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.Cadence
import me.strlnkv.mafia.engine.EventCodec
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

            val report = restored.import.fromJsonChecked(text)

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
            val report = data.import.fromJsonChecked("""{"version":99,"club":[]}""")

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
    fun `an empty file is refused rather than emptying a populated club`() = runTest {
        val empty = inMemoryData()
        val data = inMemoryData()
        try {
            val emptyText = empty.export.json(at = 1)

            data.players.add(name = "Лена")
            data.archive.create("g1", startedAt = 1, game = playedGame())
            data.customRoles.save(guard)

            val report = data.import.fromJsonChecked(emptyText)

            assertTrue(
                report.rejected > 0,
                "a file with no players, no games and no roles erases the phone's own club and " +
                    "must be refused, not accepted with added = 0: ${report.problems}",
            )
            assertEquals(
                1,
                data.players.observeAll().first().size,
                "the club must survive a file the empty export left with no players",
            )
            assertEquals(
                1,
                data.archive.observeAll().first().size,
                "the archive must survive a file the empty export left with no games",
            )
            assertEquals(
                1,
                data.customRoles.observeAll().first().size,
                "custom roles must survive a file the empty export left with no roles",
            )
        } finally {
            empty.close()
            data.close()
        }
    }

    @Test
    fun `a file with players but no games is refused against a phone that has a game`() = runTest {
        val source = inMemoryData()
        val data = inMemoryData()
        try {
            source.players.add(name = "Ваня")
            val partialText = source.export.json(at = 1)

            data.players.add(name = "Лена")
            data.archive.create("g1", startedAt = 1, game = playedGame())
            data.settings.update { it.copy(hiddenRoles = setOf(BuiltInRoles.MANIAC)) }

            val report = data.import.fromJsonChecked(partialText)

            assertTrue(
                report.rejected > 0,
                "the file carries no game and the phone has one — this is not an ordinary " +
                    "replacement, it is the file erasing a kind it says nothing about: ${report.problems}",
            )
            assertTrue(
                report.problems.any { it is DataImport.ImportProblem.WouldOnlyErase && it.kind == DataImport.RowKind.GAME },
                "the refusal must name the kind the file would have wiped: ${report.problems}",
            )
            assertEquals(
                1,
                data.archive.observeAll().first().size,
                "the phone's own game must survive a file that carries none",
            )
            assertEquals(
                listOf("Лена"),
                data.players.observeAll().first().map { it.name },
                "a refused import must not touch the phone's own club either",
            )
            assertEquals(
                setOf(BuiltInRoles.MANIAC),
                data.settings.observe().first().hiddenRoles,
                "the hidden-role set is a DataStore write outside the Room transaction, so " +
                    "nothing rolls it back — a refusal has to return before it, not after",
            )
        } finally {
            source.close()
            data.close()
        }
    }

    /**
     * `erasuresIn` (`DataImport.kt`) checks games, then players, then roles, and nothing
     * before this test tied that order to anything: a file this same shape but with the two
     * checks swapped passed the whole suite (tester's repair-round finding). The order is not
     * cosmetic — `SettingsActivity` shows the host only `report.problems.firstOrNull()`
     * (`SettingsActivity.kt:315`, a plain read with no reordering of its own), and the archive
     * is the one of the three kinds nothing else on the phone holds a copy of, so if a file
     * erases a game and a player in the same read, the game is the one the host must be told
     * about first.
     *
     * Both kinds have to fire together, or `first()` below would prove nothing about which one
     * wins: a file that erased only one kind would put it first regardless of the order the
     * checks run in.
     */
    @Test
    fun `a file erasing both games and players names the games erasure first`() = runTest {
        val data = inMemoryData()
        try {
            data.players.add(name = "Лена")
            data.archive.create("g1", startedAt = 1, game = playedGame())

            // players and games both empty — the file says nothing about either — while
            // customRoles carries one row, so problemsIn's whole-file NothingToRestore refusal
            // does not fire first and erasuresIn is the one the report comes from.
            val text = Json.encodeToString(
                DataExport.serializer(),
                DataExport(
                    exportedAt = 1,
                    players = emptyList(),
                    games = emptyList(),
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
                ),
            )

            val report = data.import.fromJsonChecked(text)

            val erasures = report.problems.filterIsInstance<DataImport.ImportProblem.WouldOnlyErase>()
            assertEquals(
                setOf(DataImport.RowKind.GAME, DataImport.RowKind.PLAYER),
                erasures.map { it.kind }.toSet(),
                "this file must erase both games and players at once, or the position checked " +
                    "below says nothing about which check runs first: ${report.problems}",
            )
            assertEquals(
                DataImport.RowKind.GAME,
                (report.problems.first() as DataImport.ImportProblem.WouldOnlyErase).kind,
                "the screen reads only the first problem, and the archive is the one kind " +
                    "with no copy anywhere else — games must be checked, and named, ahead of " +
                    "players: ${report.problems}",
            )
        } finally {
            data.close()
        }
    }

    @Test
    fun `a file with no games against a phone with no games is an ordinary import`() = runTest {
        val source = inMemoryData()
        val data = inMemoryData()
        try {
            source.players.add(name = "Ваня")
            val text = source.export.json(at = 1)

            val report = data.import.fromJsonChecked(text)

            assertEquals(
                0,
                report.rejected,
                "neither side has a game of this kind, so this is an ordinary replacement, " +
                    "not an erasure: ${report.problems}",
            )
            assertEquals(listOf("Ваня"), data.players.observeAll().first().map { it.name })
        } finally {
            source.close()
            data.close()
        }
    }

    /**
     * The one state in which `NothingToRestore` is the only thing standing between the host and
     * a report of `added = 0, rejected = 0`: an empty phone cannot produce a single
     * `WouldOnlyErase`, because every count it could read is zero. Against a *populated* phone
     * the three `WouldOnlyErase` problems cover for `NothingToRestore` and the refusal stays
     * red-proof with the whole-file rule deleted — measured: computing `NothingToRestore` and
     * never adding it to the list leaves `./gradlew test` green.
     */
    @Test
    fun `an empty file is refused even when the phone holds nothing of its own`() = runTest {
        val empty = inMemoryData()
        val data = inMemoryData()
        try {
            val emptyText = empty.export.json(at = 1)

            val report = data.import.fromJsonChecked(emptyText)

            assertTrue(
                report.problems.any { it is DataImport.ImportProblem.NothingToRestore },
                "an empty phone makes every erasure count zero, so the whole-file refusal is " +
                    "the only problem that can fire here: ${report.problems}",
            )
        } finally {
            empty.close()
            data.close()
        }
    }

    /**
     * Where the erasure count is read, not merely what it answers. The counts decide whether
     * the file may wipe, and a count taken before the transaction opens can be stale by the
     * time `clearExisting()` runs — a game saved in between is a game this rule allowed to be
     * erased. No ordinary assertion on the report can see the difference (measured: hoisting
     * the count out of `db.withTransaction` leaves the whole suite green), so the caller is
     * asked directly: the DAO reports whether the database was inside a transaction at the
     * moment it was counted.
     */
    @Test
    fun `the count that decides an erasure is read inside the transaction that would wipe`() = runTest {
        val db = testDatabase()
        val job = Job()
        val scope = CoroutineScope(job + Dispatchers.IO)
        val file = File.createTempFile("import-transaction", ".preferences_pb").also { it.delete() }
        try {
            val store: DataStore<Preferences> = PreferenceDataStoreFactory.create(scope = scope) { file }
            val settings = DataStoreSettingsRepository(store)
            db.games().upsert(
                GameEntity(
                    id = "on-the-phone",
                    startedAt = 1,
                    finishedAt = 2,
                    playerCount = 3,
                    winner = null,
                    schemaVersion = 4,
                    events = EventCodec.encode(emptyList()),
                ),
            )
            val countedInside = mutableListOf<Boolean>()
            val games = CountWatchingGameDao(db.games()) { countedInside += db.inTransaction() }
            val import = DataImport(db, db.players(), games, db.customRoles(), settings)

            // A file with a player and no game, against a phone that holds a game: the one
            // shape that makes the rule ask the archive for its count.
            val text = Json.encodeToString(
                DataExport.serializer(),
                DataExport(
                    exportedAt = 1,
                    players = listOf(
                        ExportedPlayer(
                            id = "p1",
                            name = "Ваня",
                            shortName = "Ваня",
                            accusative = "Ваню",
                            surname = "",
                            gender = null,
                            active = true,
                        ),
                    ),
                    games = emptyList(),
                    customRoles = emptyList(),
                    hiddenRoles = emptyList(),
                ),
            )

            val report = import.fromJson(text)

            assertTrue(
                report.problems.any { it is DataImport.ImportProblem.WouldOnlyErase },
                "this file must be refused for erasing the archive — without that refusal the " +
                    "count below was never taken and this test would be watching nothing: " +
                    "${report.problems}",
            )
            assertTrue(
                countedInside.isNotEmpty(),
                "the rule never asked the archive how many games the phone holds, so nothing " +
                    "decided whether this file may erase it",
            )
            assertTrue(
                countedInside.all { it },
                "the archive was counted outside the transaction that does the wipe " +
                    "($countedInside): a game saved between that count and clearExisting() is " +
                    "a game this rule would let the import erase",
            )
        } finally {
            db.close()
            job.cancelAndJoin()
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

            val report = data.import.fromJsonChecked(truncated)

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

    /**
     * Every call to `fromJson` in this file goes through here rather than the raw method —
     * `rejected == 0 ⇒ added > 0` is the invariant the empty-file defect broke (a report of
     * `added = 0, rejected = 0` read as success), and checking it once, in one place, is what
     * stops a copy of the same assertion from drifting silently in a fifth test (CLAUDE.md's
     * rule against writing a shared check twice).
     */
    private suspend fun DataImport.fromJsonChecked(text: String): DataImport.Report {
        val report = fromJson(text)
        assertTrue(
            report.rejected > 0 || report.added > 0,
            "a report with rejected == 0 must have added > 0 — a successful import is never " +
                "silently empty: $report",
        )
        return report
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
     * Delegates everything and reports, at the moment `count()` is asked, whether the database
     * was inside a transaction — the same shape `DataImportAtomicityTest`'s rigged DAO uses to
     * make an invisible property of the call site visible to an assertion.
     */
    private class CountWatchingGameDao(
        private val delegate: GameDao,
        private val onCount: () -> Unit,
    ) : GameDao by delegate {
        override suspend fun count(): Int {
            onCount()
            return delegate.count()
        }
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
