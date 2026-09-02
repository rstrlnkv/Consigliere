package me.strlnkv.mafia.app

import android.app.Activity
import android.content.Intent

/**
 * Дверь в отладочные инструменты. В основном дереве — только замок: сама дверь живёт
 * в `src/debug` (`me.strlnkv.mafia.app.debug.DebugTools`) и в release-сборке не существует,
 * поэтому ищется по имени, а не импортом. Нет класса — нет и строки в настройках.
 */
interface DebugEntry {
    /** Открыть экран «Отладка». */
    fun open(activity: Activity)
}

object DebugDoor {
    val entry: DebugEntry? by lazy {
        if (!BuildConfig.DEBUG) {
            null
        } else {
            runCatching {
                Class.forName("me.strlnkv.mafia.app.debug.DebugTools").getDeclaredConstructor().newInstance() as DebugEntry
            }.getOrNull()
        }
    }
}

/**
 * Что просит отладка при запуске главной активности: какой экран открыть и, для игровых
 * экранов, какую партию поднять из архива. Читается из `Intent` **только в debug-сборке**:
 * в release экспортированная активность на эти дополнения не смотрит.
 */
data class DebugRequest(
    val screen: Screen,
    val gameId: String? = null,
) {
    companion object {
        const val EXTRA_SCREEN = "me.strlnkv.mafia.debug.SCREEN"
        const val EXTRA_GAME = "me.strlnkv.mafia.debug.GAME"

        fun from(intent: Intent?): DebugRequest? {
            if (!BuildConfig.DEBUG || intent == null) return null
            val screen = intent.getStringExtra(EXTRA_SCREEN)?.let(::screenNamed) ?: return null
            return DebugRequest(screen, intent.getStringExtra(EXTRA_GAME))
        }
    }
}
