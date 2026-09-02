package me.strlnkv.mafia.app

import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.Display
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
import me.strlnkv.mafia.app.common.ScreenMode
import me.strlnkv.mafia.app.common.highestRefreshRate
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
        // Зовётся после `super.onCreate`, как в шаблонах androidx: прежний порядок работал
        // на `ComponentActivity` случайно, а объяснение при нём было неверным (AUDIT 3.17).
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )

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

        // **Экран умеет больше, чем приложение просит, и по умолчанию даёт меньшее.**
        //
        // Android 15 раздаёт частоту по «категориям»: окно, которое ничего не просит,
        // получает `normal`. На телефоне владельца это 60 Гц при экране, стоящем в режиме
        // 120: `renderFrameRate 90.0, frameRateCategoryRate {normal=60.0, high=90.0}`.
        // Прокрутка поднимала до 90 и упиралась — до 120 не доходила никогда, и владелец
        // увидел это раньше, чем любой замер: «как будто 60 кадров».
        //
        // Просится **число, а не категория**: `high` на этом же телефоне значит 90, то есть
        // категорией потолка не достать. И просится максимум **того же разрешения** — тот же
        // список герц телефон предлагает и на меньшем размере, и выбор мимо размера сменил бы
        // разрешение посреди партии.
        //
        // Просьба, а не закрепление режима: система поднимает частоту, пока кадры и вправду
        // идут, и опускает, когда приложение стоит. Ведущий держит телефон включённым всю
        // партию, и платить за плавность неподвижным экраном нечем.
        requestHighestRefreshRate()

        // Просьба отладки открыть экран или партию — только в debug-сборке (`DebugRequest`).
        val debugRequest = DebugRequest.from(intent)
        setContent {
            MafiaTheme {
                MafiaApp(data, debugRequest)
            }
        }
    }

    /**
     * Попросить у системы самую высокую частоту, какую экран даёт при нынешнем разрешении.
     *
     * До API 35 просьба идёт окном (`preferredRefreshRate`) — она закрепляет режим, пока окно
     * в фокусе. С API 35 просьба идёт корневым видом, и система соблюдает её **по кадрам**:
     * поднимает, пока кадры идут, опускает, когда приложение стоит.
     */
    private fun requestHighestRefreshRate() {
        val display = currentDisplay() ?: return
        val active = display.mode
        val wanted = highestRefreshRate(
            modes = display.supportedModes.map { ScreenMode(it.physicalWidth, it.physicalHeight, it.refreshRate) },
            current = ScreenMode(active.physicalWidth, active.physicalHeight, active.refreshRate),
        )

        // Просьба подаётся **двумя способами разом**, и это не подстраховка наугад.
        // `preferredRefreshRate` — оконная: она просит систему выбрать режим экрана и живёт,
        // пока окно в фокусе. `requestedFrameRate` — покадровая (API 35): система поднимает
        // частоту, пока кадры идут, и опускает, когда приложение стоит. Первая без второй
        // на этом телефоне не сработала — экран остался на 90 при заявленных 165.
        window.attributes = window.attributes.also { it.preferredRefreshRate = wanted }
        if (Build.VERSION.SDK_INT >= 35) {
            window.decorView.requestedFrameRate = wanted
        }
    }

    /**
     * Экран, на котором стоит окно.
     *
     * `Activity.getDisplay()` заведён в API 30, а приложение живёт с 26: на Android 8–10
     * вызов **не существует в классе**, и это не деградация частоты, а `NoSuchMethodError`
     * в `onCreate` — приложение не открылось бы вовсе. Ни один тест этого не ловит:
     * проверки идут на JVM, а lint назвал ошибку и оказался не прочитан.
     *
     * До 30 то же самое спрашивают у оконного менеджера. Он объявлен устаревшим, и правильно:
     * на нескольких экранах «дисплей по умолчанию» — вопрос без ответа. У приложения одна
     * Activity в портрете, и второго экрана у неё не бывает.
     */
    private fun currentDisplay(): Display? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            display
        } else {
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay
        }
}
