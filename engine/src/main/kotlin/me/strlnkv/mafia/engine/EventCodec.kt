package me.strlnkv.mafia.engine

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
private data class EventEnvelope(val version: Int, val events: List<GameEvent>)

@Serializable
private data class VersionProbe(val version: Int)

object EventCodec {

    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    fun encode(events: List<GameEvent>): String =
        json.encodeToString(EventEnvelope(Engine.SCHEMA_VERSION, events))

    fun decode(payload: String): List<GameEvent> {
        // Версия читается отдельным проходом: иначе разбор незнакомого события падает
        // раньше проверки, и вместо «архив новее» пользователь видит ошибку сериализации.
        val version = versionOf(payload)
        require(version <= Engine.SCHEMA_VERSION) {
            "Партия записана более новой версией приложения: $version"
        }
        return json.decodeFromString<EventEnvelope>(payload).events
    }

    fun versionOf(payload: String): Int = json.decodeFromString<VersionProbe>(payload).version
}
