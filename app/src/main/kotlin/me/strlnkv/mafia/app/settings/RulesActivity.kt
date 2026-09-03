package me.strlnkv.mafia.app.settings

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import me.strlnkv.mafia.app.common.MafiaWindowFrame
import me.strlnkv.mafia.app.common.applyMafiaWindow
import me.strlnkv.mafia.app.theme.MafiaTheme

/**
 * «Правила игры» — отдельная активность по той же причине, что и [SettingsActivity].
 *
 * Экран без состояния вовсе: текст и стрелка. Модели у него нет, снимка нет, возврат
 * ведёт система.
 */
class RulesActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyMafiaWindow()
        setContent { MafiaTheme { MafiaWindowFrame(bottomInset = false) { RulesScreen(onBack = ::finish) } } }
    }
}
