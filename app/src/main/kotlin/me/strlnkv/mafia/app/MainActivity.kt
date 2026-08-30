package me.strlnkv.mafia.app

import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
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
        // Полосы не красятся, а убираются (§7б). `Window.statusBarColor` и
        // `navigationBarColor` объявлены устаревшими и на API 35+ просто игнорируются:
        // система рисует полосы сама. Пока они рисовались системой, приложение стояло
        // на `ground` (#0E0D0C), а полосы — на настоящем `#000000`, и на OLED это два
        // разных чёрных с холодным швом поперёк экрана. Прозрачные полосы убирают шов
        // не подбором цвета, а тем, что «цвет полосы» становится фоном приложения.
        //
        // Зовётся до `super.onCreate`: так это делает сам `enableEdgeToEdge` в шаблонах
        // androidx — decor настраивается раньше, чем система восстановит окно.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)

        // **Половина всей починки, а выглядит мелочью.** Пока контраст навязан — а по
        // умолчанию он навязан, — Android в трёхкнопочном режиме кладёт поверх нижней
        // полосы собственный полупрозрачный скрим, и полоса остаётся тёмной, даже когда
        // под ней честно нарисован фон приложения. Прозрачность без этой строки не работает.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }

        // Светлые значки задаются явно, а не по умолчанию: приложение существует только
        // в тёмной теме, а часть оболочек наследует тёмные значки от системной темы —
        // и часы с батареей пропадают на `ground`. `SystemBarStyle.dark` просит о том же,
        // но просит через окно, и оболочка вправе перерешить при смене темы системы.
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }

        // Настройка приходит из DataStore асинхронно, Flow.observe() не отдаёт значение
        // синхронно на первом кадре. `HostSettings.keepScreenOn` по умолчанию `true` —
        // ставим флаг сразу с тем же умолчанием, чтобы экран не успел погаснуть в щели
        // между запуском Activity и первым значением из файла на диске.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        // Вторая оконная настройка, `screenBrightness`, живёт **не здесь**, и это не забывчивость:
        // она включается не на запуске приложения, а на входе в партию, а про то, какой экран
        // сейчас открыт, знает только дерево Compose (`MafiaApp`, `screenBrightnessFor`).
        // Умолчания у неё тоже нет: до первого значения с диска окно не трогается вовсе.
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
