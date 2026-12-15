package me.strlnkv.mafia.app

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import me.strlnkv.mafia.app.vote.VoteViewModel
import me.strlnkv.mafia.app.vote.VoteViewModelWords
import me.strlnkv.mafia.engine.EventCodec

/** Private scratch data only. Neither player labels nor the event log go into this file. */
internal class VoteDraftStore(private val directory: File) {
    private companion object {
        const val LIMIT = 65536
        const val PREFIX = "vote-draft-v1-"
        val lock = Mutex()
    }

    private fun digest(value: String): String =
        MessageDigest.getInstance("SHA-256").digest(value.toByteArray()).joinToString("") { "%02x".format(it) }

    private fun path(id: String) = File(directory, PREFIX + digest(id))

    private suspend fun <T> disk(operation: () -> T): T = withContext(NonCancellable) {
        lock.withLock { withContext(Dispatchers.IO) { operation() } }
    }

    suspend fun clear(id: String) = disk { remove(path(id)) }

    suspend fun clearAll() = disk {
        val files = directory.listFiles() ?: throw IOException("Cannot inspect local vote drafts")
        files.filter { it.name.startsWith(PREFIX) }.forEach(::remove)
    }

    private fun remove(file: File) {
        for (target in listOf(file, File(directory, file.name + ".tmp"))) {
            if (target.exists() && !target.delete()) {
                // Invalidate bytes even if an unlink was refused.
                FileOutputStream(target).use { it.fd.sync() }
            }
        }
    }

    private fun lines(vm: VoteViewModel, key: String): List<String> {
        val c = vm.controller
        return Drafts.encodeVote(
            Drafts.VoteSnapshot(
                key, vm.day, c.ballotRounds, c.countedRounds, c.ballots, c.countedBallots,
                c.byCount, c.raiseAllAnswer, c.skipVoters,
            ),
        )
    }

    suspend fun save(session: GameSession, vm: VoteViewModel) {
        val snapshot = lines(vm, "")
        val events = session.events.toList()
        val empty = vm.committed || (vm.controller.rounds.isEmpty() && vm.ui.handsRaised == 0 && !vm.ui.finished)
        disk {
            val file = path(session.id)
            if (empty) {
                remove(file)
                return@disk
            }
            val key = digest(session.id + "\n" + EventCodec.encode(events))
            val body = snapshot.toMutableList().apply { set(1, key) }.joinToString("\n")
            val bytes = (digest(body) + "\n" + body).toByteArray()
            val temp = File(directory, file.name + ".tmp")
            try {
                if (bytes.size > LIMIT) throw IOException("Vote draft too large")
                FileOutputStream(temp).use { it.write(bytes); it.fd.sync() }
                Files.move(temp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } catch (failure: IOException) {
                remove(file)
                throw failure
            }
        }
    }

    suspend fun open(session: GameSession, words: VoteViewModelWords): VoteViewModel {
        val events = session.events.toList()
        val saved = disk {
            val file = path(session.id)
            if (!file.exists()) return@disk null
            runCatching {
                require(file.length() in 1L..LIMIT.toLong())
                val raw = file.readText()
                val body = raw.substringAfter('\n')
                require(raw.substringBefore('\n') == digest(body))
                val rows = body.split('\n')
                val decoded = requireNotNull(Drafts.decodeVote(rows))
                require(decoded.gameId == digest(session.id + "\n" + EventCodec.encode(events)))
                require(Drafts.encodeVote(decoded) == rows)
                decoded
            }.getOrNull().also { if (it == null) remove(file) }
        } ?: return VoteViewModel(session, words)

        // Replay into a new model. Never publish a partial replay after a rejected ballot.
        val restored = runCatching {
            val vm = VoteViewModel(session, words)
            require(saved.day == vm.day && events == session.events)
            val limit = vm.ui.alive.size
            for (counts in saved.roundCounts + listOf(saved.currentCounts)) {
                require(counts.values.all { it in 1..limit })
            }
            vm.restore(
                saved.rounds, saved.roundCounts, saved.current, saved.currentCounts,
                saved.byCount, saved.raiseAllAnswer, saved.skipVoters,
            )
            require(lines(vm, saved.gameId) == Drafts.encodeVote(saved))
            vm
        }.getOrNull()
        if (restored != null) return restored
        clear(session.id)
        return VoteViewModel(session, words)
    }
}
