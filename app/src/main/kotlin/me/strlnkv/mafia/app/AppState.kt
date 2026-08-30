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
    data object Stats : Screen
    data object GameCard : Screen
    data object TableSetup : Screen
    data object Seating : Screen
    data object Dealing : Screen
    data object Night : Screen
    data object NightSummary : Screen
    data object Vote : Screen
    data object GameOver : Screen
}

/**
 * Куда смотрит приложение. Чистый Kotlin: экраны решают, что показать, а не как сюда попали.
 *
 * Навигационной библиотеки нет намеренно. Поток партии линеен, экранов десять,
 * и таблица маршрутов со строковыми адресами стоила бы дороже, чем этот файл.
 */
data class AppState(
    val screen: Screen = Screen.Main,
    val backStack: List<Screen> = emptyList(),
    val inGame: Boolean = false,
    val shielded: Boolean = false,
    val leaving: Boolean = false,
) {

    fun go(target: Screen): AppState = copy(
        screen = target,
        backStack = backStack + screen,
        inGame = if (target == Screen.Main) false else inGame,
        shielded = false,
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

    fun finishGame(): AppState = copy(screen = Screen.GameOver, backStack = emptyList())

    fun shield(up: Boolean): AppState = copy(shielded = up)

    fun back(): AppState = when {
        shielded -> copy(shielded = false)
        screen == Screen.GameOver -> this
        inGame -> this
        backStack.isEmpty() -> copy(leaving = true)
        else -> copy(screen = backStack.last(), backStack = backStack.dropLast(1))
    }
}
