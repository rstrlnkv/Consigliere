package me.strlnkv.mafia.app

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch
import me.strlnkv.mafia.app.theme.MafiaTheme
import me.strlnkv.mafia.data.MafiaData

/**
 * Единственная Activity приложения. Партия линейна: экраны переключаются внутри Compose
 * через `AppState` (Task 2), а не через несколько Activity.
 */
class MainActivity : ComponentActivity() {

    /** `MafiaData.create` сам синглтон и потокобезопасен — пересоздание Activity его не дублирует. */
    private val data by lazy { MafiaData.create(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Настройка приходит из DataStore асинхронно, Flow.observe() не отдаёт значение
        // синхронно на первом кадре. `HostSettings.keepScreenOn` по умолчанию `true` —
        // ставим флаг сразу с тем же умолчанием, чтобы экран не успел погаснуть в щели
        // между запуском Activity и первым значением из файла на диске.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                data.settings.observe().collect { settings ->
                    if (settings.keepScreenOn) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }
            }
        }

        setContent {
            MafiaTheme {
                MafiaApp(data)
            }
        }
    }
}
