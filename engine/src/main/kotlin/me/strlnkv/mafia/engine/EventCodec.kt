package me.strlnkv.mafia.engine

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
private data class EventEnvelope(val version: Int, val events: List<GameEvent>)

object EventCodec {

    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    fun encode(events: List<GameEvent>): String =
        json.encodeToString(EventEnvelope(Engine.SCHEMA_VERSION, events))

    fun decode(payload: String): List<GameEvent> {
        val envelope = json.decodeFromString<EventEnvelope>(payload)
        require(envelope.version <= Engine.SCHEMA_VERSION) {
            "Партия записана более новой версией приложения: ${envelope.version}"
        }
        return envelope.events
    }

    fun versionOf(payload: String): Int =
        json.decodeFromString<EventEnvelope>(payload).version
}
