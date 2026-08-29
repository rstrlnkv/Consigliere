package me.strlnkv.mafia.data

/** Значение, которого эта сборка не знает, — не повод уронить весь список. */
internal inline fun <reified T : Enum<T>> enumOrNull(stored: String?): T? =
    stored?.let { value -> enumValues<T>().firstOrNull { it.name == value } }
