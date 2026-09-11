package me.strlnkv.mafia.engine

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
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
            "The game was recorded by a newer version of the app: $version"
        }
        return try {
            json.decodeFromString<EventEnvelope>(payload).events
        } catch (broken: SerializationException) {
            // `SerializationException` и так наследует `IllegalArgumentException`, но её текст —
            // про JSON, а не про партию. Незнакомый тип события при знакомой версии — это
            // испорченная запись, и отказ обязан сказать это словами.
            throw IllegalArgumentException("The game record cannot be read: ${broken.message}", broken)
        }
    }

    fun versionOf(payload: String): Int = json.decodeFromString<VersionProbe>(payload).version
}
