package me.strlnkv.mafia.data

import androidx.room.withTransaction
import kotlinx.coroutines.flow.first
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import me.strlnkv.mafia.engine.EventCodec
import me.strlnkv.mafia.engine.RoleId

/**
 * The other side of [DataExporter]. Peaceable: a foreign or truncated file is refused
 * whole, before a single row moves — it lands on top of the club's own archive, and a
 * half-imported file is worse than no import at all.
 *
 * **Import replaces the club and the archive; it does not merge them.** This is a
 * restore of the one copy the host can make himself, not a combination of two
 * histories, and the caller is expected to say exactly that in the confirmation shown
 * before [fromJson] runs. A game already in the archive under an id the file also
 * carries does not need a merge rule: the whole table is cleared first, so the file's
 * row is simply what ends up there. Two rows sharing one id **inside the same file**
 * are a different question — see [duplicatesOf] — and are treated as a corrupt file,
 * because silently keeping one of them would be exactly the half-import this class
 * exists to refuse.
 *
 * Players, games and custom roles are written through the raw DAOs and not through
 * their repositories, for the same reason [DataExporter] reads games and custom roles
 * through `GameDao`/`CustomRoleDao` instead of a repository: [PlayerRepository.add]
 * always mints a fresh id and always sets `active = true`, and [CustomRoleRepository.save]
 * re-runs `RoleValidator` and the built-in-conflict rule against *today's* catalogue.
 * Neither is wrong for a host adding a player or a role by hand — both would be wrong
 * here, because a restore has to put back the id a retired player's old games still
 * name, and a role this build's catalogue no longer agrees with the way it was recorded,
 * not the way today's rules would allow it.
 *
 * **The wipe and the writes are one Room transaction.** [MafiaDatabase] is taken directly
 * rather than behind a `suspend (suspend () -> Unit) -> Unit` runner: [players], [games] and
 * [roles] are already Room `@Dao` types, so this class is not Room-ignorant today, and every
 * test that exercises it already builds a real (in-memory) [MafiaDatabase] through
 * Robolectric — the runner's one selling point, running this class without a database, buys
 * nothing here. A crash between [clearExisting] and the last insert used to leave the host
 * with neither his old archive nor the file's; now the same crash rolls the whole write back
 * and the old archive is exactly as it was.
 *
 * **`settings.update` runs last, after the transaction commits, and cannot join it** —
 * DataStore is a separate store from Room and has no shared transaction with it. Doing it
 * last means a failure there (or a process death right after the commit) leaves the club and
 * the archive whole, with only the hidden-role set stale; doing it first, or inside the
 * transaction, would risk the opposite: hidden roles updated while the archive that they
 * describe never lands.
 */
class DataImport internal constructor(
    private val db: MafiaDatabase,
    private val players: PlayerDao,
    private val games: GameDao,
    private val roles: CustomRoleDao,
    private val settings: SettingsRepository,
) {
    data class Report(val added: Int, val rejected: Int, val problems: List<ImportProblem>)

    /**
     * The kind of row a [ImportProblem.DuplicateId] repeats — a type, not a word, because the
     * word a screen shows for it is `:app`'s own business (a `<string>` resource per constant,
     * one language each) and not a noun this module glues into a sentence for it. Task 19,
     * Stage 5, part B, repair round, second gap: the three names used to be a raw `String`
     * ("player"/"game"/"role") that reached the host verbatim, an English word standing inside
     * an otherwise Russian frame.
     */
    enum class DuplicateKind { PLAYER, GAME, ROLE }

    /**
     * One thing wrong with an imported file, structured rather than a pre-rendered sentence —
     * `:data` decides *what* is wrong and `:app`'s [me.strlnkv.mafia.app.common.reasonOf] decides
     * how much of a caught [Throwable]'s own words a screen shows (Task 19, Stage 5, part B,
     * repair round). A `SerializationException` message from a corrupted document is chosen by
     * whoever wrote the file and unbounded in length; gluing it into a `String` here, the way the
     * six lines below this class used to, is the channel the repair closes. Every subtype below
     * carries [cause] exactly where something was genuinely caught, and the record's own data —
     * a game id, a role id, a player's name, or a gender value naming no [Gender] variant — as
     * plain fields, so `:app` can name and cap them without anyone in `:data` composing a sentence
     * out of a value that was never an exception in the first place (tester's confirmation round:
     * a `String` a file's author wrote is not a reason to invent one).
     */
    sealed class ImportProblem {
        /** The document did not parse at all — [DataExport.serializer] itself refused it. */
        data class Unreadable(val cause: Throwable) : ImportProblem()

        /** The export names a format [version] newer than [DataExport.FORMAT_VERSION]. */
        data class NewerVersion(val version: Int) : ImportProblem()

        /** Two rows of [kind] inside the file share one of [ids]. */
        data class DuplicateId(val kind: DuplicateKind, val ids: List<String>) : ImportProblem()

        /**
         * [playerName]'s own `gender` field named [gender], which [Gender] has no variant for —
         * [gender] is data straight from the file and never a [Throwable] (Task 19, Stage 5,
         * part B, tester's confirmation round): the only thing wrong with it is the value
         * itself, so there is nothing here for a caught exception to explain.
         */
        data class UnknownGender(val playerName: String, val gender: String) : ImportProblem()

        /** [gameId]'s own event log failed the same decode [EventCodec] runs on every read. */
        data class BrokenGame(val gameId: String, val cause: Throwable) : ImportProblem()

        /** [roleId]'s own JSON failed [RoleJson.decode]. */
        data class BrokenRole(val roleId: String, val cause: Throwable) : ImportProblem()
    }

    suspend fun fromJson(text: String): Report {
        val export = try {
            LENIENT.decodeFromString(DataExport.serializer(), text)
        } catch (broken: SerializationException) {
            return Report(added = 0, rejected = 1, problems = listOf(ImportProblem.Unreadable(broken)))
        }

        // Everything wrong with the file is collected before a single row is touched —
        // a `require` here would stop at the first fault and hide the rest from the report.
        val problems = problemsIn(export)
        if (problems.isNotEmpty()) {
            return Report(added = 0, rejected = problems.size, problems = problems)
        }

        // One transaction: a row that fails to insert rolls the wipe back with it, so the
        // host keeps his old club and archive rather than neither. See the class KDoc.
        db.withTransaction {
            clearExisting()
            export.players.forEach { player -> players.insert(player.toEntity()) }
            export.games.forEach { game -> games.upsert(game.toEntity()) }
            export.customRoles.forEach { role -> roles.upsert(CustomRoleEntity(role.id, role.json)) }
        }
        // Deliberately after and outside the transaction: DataStore cannot join it, and a
        // failure here must not undo an archive that already committed successfully.
        settings.update { it.copy(hiddenRoles = export.hiddenRoles.map(::RoleId).toSet()) }

        val added = export.players.size + export.games.size + export.customRoles.size
        return Report(added = added, rejected = 0, problems = emptyList())
    }

    private fun problemsIn(export: DataExport): List<ImportProblem> {
        val problems = mutableListOf<ImportProblem>()

        if (export.version > DataExport.FORMAT_VERSION) {
            problems += ImportProblem.NewerVersion(export.version)
        }

        duplicatesOf(export.players.map { it.id }, DuplicateKind.PLAYER)?.let(problems::add)
        duplicatesOf(export.games.map { it.id }, DuplicateKind.GAME)?.let(problems::add)
        duplicatesOf(export.customRoles.map { it.id }, DuplicateKind.ROLE)?.let(problems::add)

        export.players.forEach { player ->
            if (player.gender != null && enumOrNull<Gender>(player.gender) == null) {
                problems += ImportProblem.UnknownGender(
                    playerName = player.name,
                    gender = player.gender,
                )
            }
        }

        // The same rule EventCodec enforces on every read of an archived game: a game
        // recorded by a newer schema is refused rather than half-understood.
        export.games.forEach { game ->
            runCatching { EventCodec.decode(game.events) }.onFailure { broken ->
                problems += ImportProblem.BrokenGame(game.id, broken)
            }
        }

        export.customRoles.forEach { role ->
            runCatching { RoleJson.decode(role.json) }.onFailure { broken ->
                problems += ImportProblem.BrokenRole(role.id, broken)
            }
        }

        return problems
    }

    /** A repeated id inside one file: nobody here decides which of the two copies wins. */
    private fun duplicatesOf(ids: List<String>, kind: DuplicateKind): ImportProblem.DuplicateId? {
        val repeated = ids.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
        return if (repeated.isEmpty()) null else ImportProblem.DuplicateId(kind, repeated.toList())
    }

    /** Wipes what a restore is about to replace — reached only after [problemsIn] found none. */
    private suspend fun clearExisting() {
        players.observeAll().first().forEach { players.delete(it.id) }
        games.observeAll().first().forEach { games.delete(it.id) }
        roles.all().forEach { roles.delete(it.id) }
    }

    private fun ExportedPlayer.toEntity() =
        PlayerEntity(id, name, shortName, accusative, surname, gender, active)

    private fun ExportedGame.toEntity() =
        GameEntity(id, startedAt, finishedAt, playerCount, winner, schemaVersion, events)

    private companion object {
        val LENIENT = Json { ignoreUnknownKeys = true }
    }
}
