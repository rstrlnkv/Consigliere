package me.strlnkv.mafia.data

/** Игрок клуба. `id` — то, чем партия в архиве привязана к человеку, а не к его имени. */
data class ClubPlayer(
    val id: String,
    val name: String,
    val active: Boolean,
)
