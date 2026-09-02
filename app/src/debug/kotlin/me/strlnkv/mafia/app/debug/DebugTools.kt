package me.strlnkv.mafia.app.debug

import android.app.Activity
import android.content.Intent
import me.strlnkv.mafia.app.DebugEntry

/** Дверь из настроек в экран «Отладка». Ищется из основного дерева по имени (`DebugDoor`). */
class DebugTools : DebugEntry {
    override fun open(activity: Activity) {
        activity.startActivity(Intent(activity, DebugActivity::class.java))
    }
}
