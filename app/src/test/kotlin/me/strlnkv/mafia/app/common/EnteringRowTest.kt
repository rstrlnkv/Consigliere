package me.strlnkv.mafia.app.common

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.theme.MafiaMotionSteps

/**
 * **Списки въезжают по очереди, и очередь эта считается числом.**
 *
 * Приём пришёл из разбора ночи и вынесен в общий: приложение — это шесть списков, и все
 * шесть до сих пор возникали разом, как перерисованный кадр. Разом появляется картинка;
 * список появляется сверху вниз.
 */
class EnteringRowTest {

    /**
     * **Лестница играет один раз — при открытии экрана.**
     *
     * Пока она жила внутри строки, `LazyColumn` играл её столько раз, сколько раз строку
     * пролистали: список уничтожает композицию ушедшей за край строки и собирает заново
     * при возврате. Строки, которых при открытии на экране не было, въезжали посреди
     * прокрутки, а задержка до 320 мс прятала их текст.
     *
     * Проверка держит устройство: решение «играть ли» принимается один раз, при первой
     * композиции строки, и спрашивается у лестницы экрана, а не у самой строки.
     */
    @Test
    fun `лестница принадлежит экрану, а не строке`() {
        val код = AppSourceTree
            .file("app/src/main/kotlin/me/strlnkv/mafia/app/common/EnteringRow.kt")
            .readText()

        assertTrue("class ListEntrance" in код, "лестница снова стала свойством строки")
        assertTrue("val plays = remember { !entrance.settled }" in код, "строка перестала спрашивать лестницу")
        assertTrue(
            "var visible by remember { mutableStateOf(!plays) }" in код,
            "строка без лестницы снова начинает невидимой — на прокрутке текст пропадёт",
        )
        assertTrue("if (!plays) return@LaunchedEffect" in код, "строка снова ждёт задержку после прокрутки")
    }

    /**
     * Шаг лестницы — тот же, что у секций разбора. Второе число рядом с первым разошлось бы
     * молча: списки никогда не стоят на одном экране, и сравнить их можно только по памяти.
     */
    @Test
    fun `шаг лестницы взят у разбора ночи`() {
        assertEquals(0, enterDelayMs(0), "первая строка ждать не должна")
        assertEquals(MafiaMotionSteps.DEBRIEF_STEP_MS, enterDelayMs(1))
        assertEquals(MafiaMotionSteps.DEBRIEF_STEP_MS * 3, enterDelayMs(3))
    }

    /**
     * **Потолок обязателен.** Без него список в двадцать четыре места въезжал бы почти
     * секунду, и хвост появлялся бы уже после того, как ведущий начал читать голову.
     *
     * Проверяется по самому большому столу, какой приложение собирает: если предел мест
     * вырастет, а потолок останется, проверка это переживёт — она смотрит на потолок,
     * а не на конкретный индекс.
     */
    @Test
    fun `задержка упирается в потолок, а не растёт со списком`() {
        val ceiling = enterDelayMs(8)
        for (index in 8..64) {
            assertEquals(ceiling, enterDelayMs(index), "строка $index ждёт дольше потолка")
        }
        assertTrue(ceiling <= 400, "хвост списка ждёт $ceiling мс — это уже заметная пауза")
    }

    /**
     * **Все списки приложения въезжают, и ни один не забыт.**
     *
     * Реестром, а не на глаз: экран, забывший приём, отличается от соседа только тем,
     * что появляется разом, — и увидеть это можно, лишь положив два экрана рядом.
     */
    @Test
    fun `списки приложения въезжают по очереди`() {
        val screens = mapOf(
            "club/ClubScreen.kt" to "клуб",
            "roles/RoleListScreen.kt" to "библиотека ролей",
            "archive/ArchiveScreen.kt" to "архив",
            "stats/StatsScreen.kt" to "статистика",
        )

        for ((path, name) in screens) {
            val text = AppSourceTree.file("app/src/main/kotlin/me/strlnkv/mafia/app/$path").readText()
            assertTrue("EnteringRow(index, entrance)" in text, "список «$name» появляется разом, а не по очереди")
            assertTrue(
                "rememberListEntrance()" in text,
                "у списка «$name» лестница снова живёт внутри строки — она заиграет на каждой прокрутке",
            )
        }
    }

    /**
     * **Движение заведено там, где экран меняется, и не заведено там, где §4 просит ноль.**
     *
     * Плитка места — единственный компонент приложения, которому направление назначает
     * мгновенную инверсию: её трогают пальцем, и подтверждать надо попадание, а не перемену.
     * Реестр держит обе половины правила: движение у ленты фаз, кнопки и карточки — есть,
     * у плитки — нет.
     */
    @Test
    fun `движение стоит там, где меняется экран, и не стоит на плитке`() {
        fun code(path: String) =
            AppSourceTree.file("app/src/main/kotlin/me/strlnkv/mafia/app/$path").readText()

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

        val tile = code("common/SeatGrid.kt")
        assertTrue(
            "animateColorAsState" !in tile,
            "плитке места завели переход цвета — §4 требует от неё мгновенной инверсии",
        )
    }

    /**
     * Строка въезда обязана быть столбцом.
     *
     * Содержимое `AnimatedVisibility` живёт в `Box`: два ребёнка в нём накладываются,
     * а строку списка все четыре экрана зовут вместе с разделителем. Разделитель тогда
     * ложился на верх своей же строки — под шапкой клуба появлялась лишняя линейка,
     * под последней строкой не было никакой, а между строками всё выглядело правильно.
     * Разница видна только в вызове.
     */
    @Test
    fun `въезжающая строка складывает содержимое столбцом`() {
        val source = AppSourceTree.file("app/src/main/kotlin/me/strlnkv/mafia/app/common/EnteringRow.kt").readText()
        val body = source.substringAfter("AnimatedVisibility(")

        assertTrue("Column { content() }" in body, "содержимое строки снова кладут в Box поверх самого себя")
    }
}
