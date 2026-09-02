package me.strlnkv.mafia.app

sealed interface Screen {
    data object Main : Screen
    data object Club : Screen
    data object Roles : Screen

    /**
     * Форма роли — отдельный экран, а не шторка поверх списка: «назад» обязано вернуть
     * ведущего к списку, не потеряв заполненную форму заодно с экраном.
     */
    data object RoleEditor : Screen
    data object Archive : Screen
    data object Settings : Screen

    /**
     * «О приложении» — отдельный экран, а не строка в настройках: значок, версия,
     * номер сборки, каталог и автор в строку не встают, а стрелка в никуда была бы
     * обещанием, которого приложение не держит.
     */
    data object About : Screen

    /**
     * Правила игры — **внутри приложения и без сети**. Играют в мафию там, где интернета
     * может не быть вовсе, а вопрос «как ходит дон» возникает ровно за столом.
     */
    data object Rules : Screen
    data object Stats : Screen

    /**
     * Порядок объявления — порядок партии: сперва рассадка (кто пришёл), потом состав
     * стола (сколько мафии на этих людей), потом раздача. Сохранению он безразличен —
     * экраны пишутся именами ([SCREEN_NAMES]), — но читается этот файл как оглавление.
     */
    data object Seating : Screen
    data object TableSetup : Screen
    data object Dealing : Screen
    data object Night : Screen
    data object NightSummary : Screen
    data object Vote : Screen
    data object GameOver : Screen
}

/**
 * Имя экрана для сохранения — **не `ordinal` и не `toString()`**.
 *
 * `ordinal` привязывает сохранённое состояние к порядку объявления: переставили два экрана
 * местами, и ведущий, вернувшийся из фона, оказался в чужом. `toString()` у `data object`
 * даёт имя класса и работает — но это подробность языка, а не договор, и она меняется
 * без предупреждения. Имена здесь выписаны, и `ScreenSaverTest` следит, чтобы ни один
 * экран не остался без своего.
 */
internal val SCREEN_NAMES: Map<Screen, String> = mapOf(
    Screen.Main to "main",
    Screen.Club to "club",
    Screen.Roles to "roles",
    Screen.RoleEditor to "role-editor",
    Screen.Archive to "archive",
    Screen.Settings to "settings",
    Screen.About to "about",
    Screen.Rules to "rules",
    Screen.Stats to "stats",
    Screen.Seating to "seating",
    Screen.TableSetup to "table-setup",
    Screen.Dealing to "dealing",
    Screen.Night to "night",
    Screen.NightSummary to "night-summary",
    Screen.Vote to "vote",
    Screen.GameOver to "game-over",
)

private val SCREENS_BY_NAME: Map<String, Screen> = SCREEN_NAMES.entries.associate { (k, v) -> v to k }

/** Экран по сохраняемому имени; `null` — имени нет. */
internal fun screenNamed(name: String): Screen? = SCREENS_BY_NAME[name]

/**
 * Состояние навигации плоским списком строк и обратно.
 *
 * Пересоздание активности — не редкость, а **штатное событие**: поворот телефона, смена
 * системного шрифта, возврат из фона после того, как система убрала процесс. До этого
 * `AppState` жил в обычном `remember` и пропадал целиком, а ведущий оказывался на главном
 * экране посреди ночи.
 */
internal fun AppState.saved(): List<String> = buildList {
    add(SCREEN_NAMES.getValue(screen))
    add(if (inGame) "1" else "0")
    addAll(backStack.map(SCREEN_NAMES::getValue))
}

internal fun restoredAppState(saved: List<String>): AppState? {
    if (saved.size < 2) return null
    val screen = SCREENS_BY_NAME[saved[0]] ?: return null
    return AppState(
        screen = screen,
        inGame = saved[1] == "1",
        backStack = saved.drop(2).mapNotNull(SCREENS_BY_NAME::get),
    )
}

/**
 * Куда смотрит приложение. Чистый Kotlin: экраны решают, что показать, а не как сюда попали.
 *
 * Навигационной библиотеки нет намеренно. Поток партии линеен, экранов шестнадцать,
 * и таблица маршрутов со строковыми адресами стоила бы дороже, чем этот файл.
 */
data class AppState(
    val screen: Screen = Screen.Main,
    val backStack: List<Screen> = emptyList(),
    val inGame: Boolean = false,
) {

    /**
     * Отсюда «назад» уводит **из приложения**, и потому этот жест приложение не берёт.
     *
     * Пока его брали, система не видела жеста вовсе: приложение перехватывало «назад»
     * на любом экране, закрывало себя само (`Activity.finish`) — и Android 16 не мог
     * показать то, ради чего предиктивный жест и сделан. При медленном свайпе от края
     * телефон показывает, **что находится за приложением**: домашний экран или то
     * приложение, из которого сюда пришли, — а окно съезжает следом за пальцем и
     * возвращается, если палец отпустить на полпути. Нарисовать это может только система,
     * и только если жест дошёл до неё.
     *
     * Внутри приложения «назад» по-прежнему наше: там под текущим экраном стоит
     * предыдущий, и уйти из приложения посреди партии значило бы потерять её.
     */
    val exitsOnBack: Boolean get() = screen != Screen.GameOver && !inGame && backStack.isEmpty()

    fun go(target: Screen): AppState = copy(
        screen = target,
        backStack = backStack + screen,
        inGame = if (target == Screen.Main) false else inGame,
    )

    /**
     * Партия началась — дорога назад в настройку закрывается: стол собран, роли розданы,
     * и «назад» отсюда означало бы потерять партию. Отменить ход можно кнопкой внутри ночи.
     *
     * Обычно партия начинается ночью. Со столом, где первая ночь — знакомство, она началась
     * ещё на раздаче: ведущий записал в ней роли, и показывать ту же ночь второй раз нечего,
     * поэтому такая партия открывается сразу днём.
     */
    fun startGame(at: Screen = Screen.Night): AppState =
        copy(screen = at, backStack = emptyList(), inGame = true)

    /**
     * Партия кончилась — и **`inGame` гаснет вместе с ней**.
     *
     * Пока флаг оставался поднятым, сохранённое состояние экрана итога говорило «партия
     * идёт», и восстановление после пересоздания активности поднимало закрытую партию
     * в мастер ночи на фазе `Finished`: экран без единого действия и без выхода, потому
     * что `back()` при `inGame` не делает ничего.
     *
     * Возврат с итога от этого не появляется: его запрещает отдельная ветка `back()` —
     * с конца партии выходят двумя названными дверями, «Архив» и «Новая партия».
     */
    fun finishGame(): AppState =
        copy(screen = Screen.GameOver, backStack = emptyList(), inGame = false)


    /**
     * Шаг назад **внутри** приложения. Выхода из него здесь нет: с корневого экрана жест
     * уходит системе ([exitsOnBack]), и закрывает приложение она же — своей анимацией.
     *
     * Две ветки молчат намеренно. С итога партии назад не ходят: оттуда выходят двумя
     * названными дверями, «Архив» и «Новая партия». Внутри партии — тоже: «назад»
     * там закрывает лист или доску, а на самом шаге не делает ничего, чтобы ведущий
     * не терял партию жестом, которым листают экраны.
     */
    fun back(): AppState = when {
        screen == Screen.GameOver -> this
        inGame -> this
        backStack.isEmpty() -> this
        else -> copy(screen = backStack.last(), backStack = backStack.dropLast(1))
    }
}
