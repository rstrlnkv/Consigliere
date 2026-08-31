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
            assertTrue("EnteringRow(index)" in text, "список «$name» появляется разом, а не по очереди")
        }
    }
}
