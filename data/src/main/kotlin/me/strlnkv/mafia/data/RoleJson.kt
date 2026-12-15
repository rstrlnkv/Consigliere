package me.strlnkv.mafia.data

import kotlinx.serialization.json.Json
import me.strlnkv.mafia.engine.Role

/**
 * Своя сериализация, не архивная. `EventCodec` держит формат партии и его версию;
 * связать с ним библиотеку ролей значило бы, что правка в списке ролей
 * ломает чтение уже записанных партий.
 */
internal object RoleJson {

    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    fun encode(role: Role): String = json.encodeToString(role)

    fun decode(payload: String): Role = json.decodeFromString(payload)

    // The catalog can ignore future fields. Editing must not silently erase them.
    fun decodeForEdit(payload: String): Role = Json.decodeFromString(payload)
}
