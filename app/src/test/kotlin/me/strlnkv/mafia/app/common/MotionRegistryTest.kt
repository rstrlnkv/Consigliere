package me.strlnkv.mafia.app.common

import kotlin.test.Test
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree

/**
 * **Где движение есть и где его нет — реестром, а не на глаз.**
 *
 * Экран, забывший приём, отличается от соседа только тем, как он появляется, и увидеть
 * это можно, лишь положив два экрана рядом. Обе половины правила держатся здесь.
 */
class MotionRegistryTest {

    private fun code(path: String) =
        AppSourceTree.file("app/src/main/kotlin/me/strlnkv/mafia/app/$path").readText()

    /**
     * Движение заведено там, где экран **меняется**.
     */
    @Test
    fun `движение стоит там, где меняется экран`() {
        assertTrue("animateColorAsState" in code("common/PhaseRibbon.kt"), "лента фаз снова меняет шаг подменой")
        assertTrue("animateColorAsState" in code("common/ChoicePill.kt"), "пилюля снова переключается кадром")
        assertTrue("animateFloatAsState" in code("common/Buttons.kt"), "плавающая кнопка снова возникает разом")
        assertTrue("AnimatedContent(" in code("common/Stepper.kt"), "счёт снова подменяется на месте")
        assertTrue("AnimatedVisibility(" in code("main/MainScreen.kt"), "карточка партии снова возникает разом")
        assertTrue(
            "animateFloatAsState" in code("vote/VoteScreen.kt"),
            "карточка места снова возникает разом после долгого нажатия",
        )
        assertTrue(
            "animateContentSize" in code("common/RisingSheet.kt"),
            "прилегающий лист снова меняет рост скачком",
        )
    }

    /**
     * **Шаг ночи и круг дня сменяются движением, а не подменой кадра — и движение это
     * горизонтальное.**
     *
     * Кроссфейда мало: строка гасла и зажигалась на том же месте, и ведущий, державший
     * взгляд на сетке, узнавал о новом шаге только прочитав его. День до этого не менялся
     * вовсе — сетка между кругами стоит на месте намеренно, и заголовок со счётом были
     * единственным, что могло сказать «идёт другой круг».
     *
     * Первым заходом строки ходили по вертикали, навстречу друг другу, и владелец сказал:
     * «местами прыгает вверх вниз». Вбок движется система, когда сменяет экран, — шаг ночи
     * то же движение вперёд, только внутри экрана.
     */
    @Test
    fun `шаг ночи и круг дня приезжают сбоку`() {
        val night = code("night/NightScreen.kt")
        val vote = code("vote/VoteScreen.kt")

        for ((name, text) in listOf("мастер ночи" to night, "голосование" to vote)) {
            assertTrue(
                "slideInHorizontally(" in text && "MafiaMotionSteps.STEP_SLIDE" in text,
                "«$name» снова меняет шаг подменой кадра",
            )
            assertTrue("slideOutHorizontally(" in text, "уходящая строка «$name» снова гаснет на месте")
            assertTrue(
                "slideInVertically(" !in text,
                "«$name» снова водит строки по вертикали — это и читалось как прыжки",
            )
        }

        assertTrue("AnimatedContent(targetState = title" in vote, "заголовок круга снова подменяется")
        assertTrue("AnimatedContent(targetState = score" in vote, "счёт круга снова подменяется")
    }

    /**
     * **Плитка места меняет светлоту переходом при смене шага и мгновенно — при касании.**
     *
     * §4 требует мгновенной инверсии, и требование остаётся: подтверждать надо попадание
     * пальцем. Но смена шага — не касание: за один кадр половина стола гасла, половина
     * зажигалась, и сетка щёлкала целиком, пока строки над ней уже ехали.
     */
    @Test
    fun `плитка места гаснет переходом, а выбирается мгновенно`() {
        val grid = code("common/SeatGrid.kt")
        val ink = code("common/SeatTileInk.kt")

        assertTrue("val ink = raw.animated(instant)" in grid, "плитка снова меняет цвет кадром")
        assertTrue(
            "tile.selected != rememberPrevious(tile.selected)" in grid,
            "выбор плитки снова анимируется — §4 требует от него мгновенной инверсии",
        )
        assertTrue("if (instant) snap() else motionSpec(MafiaSpring.FAST_EFFECTS)" in ink, "две скорости плитки сошлись в одну")
    }

    /**
     * И **не заведено** там, где §4 просит ноль.
     *
     * Плитке места направление назначает мгновенную инверсию: её трогают пальцем,
     * и подтверждать надо попадание, а не перемену.
     */
    @Test
    fun `плитка места движения не получает`() {
        assertTrue(
            "animateColorAsState" !in code("common/SeatGrid.kt"),
            "плитке места завели переход цвета — §4 требует от неё мгновенной инверсии",
        )
    }

    /**
     * **Строки списков появляются разом, а не лесенкой** — решение владельца, отменяющее
     * прежнее.
     *
     * Лесенка была заведена «чтобы приложение стало живее» и жила недолго: список — это
     * место, куда смотрят, чтобы **прочитать**, а не чтобы посмотреть на его появление.
     * Ведущий открывает клуб за столом, где его ждут восемь человек, и первое, что делает
     * лесенка, — заставляет ждать. Хуже того, поставленная в `LazyColumn`, она дважды
     * успела принести дефекты: играла заново на каждой прокрутке, а строка с задержкой
     * до 320 мс показывала пустое место там, где уже стояло имя.
     *
     * Реестр держит отмену: имени `EnteringRow` в приложении больше нет, и вернуться оно
     * может только вместе с этой проверкой.
     */
    @Test
    fun `списки появляются разом`() {
        val screens = mapOf(
            "club/ClubScreen.kt" to "клуб",
            "roles/RoleListScreen.kt" to "библиотека ролей",
            "archive/ArchiveScreen.kt" to "архив",
            "stats/StatsScreen.kt" to "статистика",
        )

        for ((path, name) in screens) {
            val text = code(path)
            assertTrue("EnteringRow" !in text, "список «$name» снова въезжает по очереди")
            assertTrue("rememberListEntrance" !in text, "у списка «$name» снова заведена лестница въезда")
        }

        val entrance = AppSourceTree.file("app/src/main/kotlin/me/strlnkv/mafia/app/common/EnteringRow.kt")
        assertTrue(!entrance.exists(), "лестница въезда вернулась в приложение отдельным файлом")
    }
}
