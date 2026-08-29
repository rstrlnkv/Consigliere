package me.strlnkv.mafia.data

import me.strlnkv.mafia.engine.Faction

/**
 * Строка списка партий. Всё, что нужно показать, лежит здесь готовым —
 * ради списка архива не разбирается ни одна партия.
 */
data class ArchivedGame(
    val id: String,
    val startedAt: Long,
    val finishedAt: Long?,
    val playerCount: Int,
    val winner: Faction?,
    /** false — партия записана более новой сборкой; показать в списке можно, открыть нельзя. */
    val readable: Boolean,
)
