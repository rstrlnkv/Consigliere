package me.strlnkv.mafia.app.night

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.common.SeatNames
import me.strlnkv.mafia.app.common.testFactionWords
import me.strlnkv.mafia.engine.ActionKind
import me.strlnkv.mafia.engine.Actor
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.GameState
import me.strlnkv.mafia.engine.NightPlanner
import me.strlnkv.mafia.engine.Phase
import me.strlnkv.mafia.engine.PlayerState
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.Seat
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.TableConfig

/**
 * Найдено приёмкой на устройстве, не юнит-тестами: у дона в одну и ту же ночь два
 * разных действия — общий выстрел (FACTION) и личная проверка (SOLO) — и первая версия
 * доски останавливалась на первом совпавшем шаге, теряя вторую заявку молча.
 * Ни один из существующих тестов этого не поймал, потому что ни один не сажал одного
 * игрока в два шага одной ночи — этот делает именно это.
 *
 * Доска с тех пор стала конвейером ([[what-computes-what]]), и заявки дона разъехались по двум стадиям —
 * ровно поэтому проверка и осталась: потерять одну из них теперь можно по-новому.
 */
class NightBoardTest {

    private val catalog = RoleCatalog.builtIn()
    private val words = testNightWords()
    private val factionWords = testFactionWords()

    @Test
    fun `a seat acting in two different steps the same night shows both claims`() {
        val players = listOf(
            PlayerState(SeatNo(1), "Дон", roleId = BuiltInRoles.DON),
            PlayerState(SeatNo(2), "Мафия", roleId = BuiltInRoles.MAFIA),
            PlayerState(SeatNo(3), "Мирный1", roleId = BuiltInRoles.CIVILIAN),
            PlayerState(SeatNo(4), "Мирный2", roleId = BuiltInRoles.CIVILIAN),
        )
        val roster = mapOf(BuiltInRoles.DON to 1, BuiltInRoles.MAFIA to 1, BuiltInRoles.CIVILIAN to 2)
        val state = GameState(config = TableConfig(roster), players = players, phase = Phase.Night(2))

        // Шаги как их строит NightPlanner: коллективный выстрел (дон входит в состав
        // фракции) и отдельный шаг проверки дона — тот самый порядок, что и в игре.
        val steps = NightPlanner.plan(state, catalog)
        val shot = steps.first { it.actor == Actor.FACTION }
        val check = steps.first { it.roleId == BuiltInRoles.DON && it.actor == Actor.SOLO }

        val draft = NightDraft(steps)
            .choose(shot, SeatNo(1), target = SeatNo(3))
            .choose(check, SeatNo(1), target = SeatNo(4))

        val names = SeatNames.of(
            players.map { Seat(it.seat, it.name) },
            unnamedTemplate = AppSourceTree.russianString("common_seat_unnamed"),
        )
        val stages = boardStages(players, steps, draft, catalog, names, words, factionWords)

        // Обе заявки на доске, и каждая — на своей стадии конвейера: проверка дона
        // считается раньше выстрела, и доска обязана показывать её раньше.
        val checkClaims = stages.single { it.action == ActionKind.CHECK }.claims
        val attackClaims = stages.single { it.action == ActionKind.ATTACK }.claims

        assertEquals(1, checkClaims.size, "личная проверка дона обязана быть видна на доске")
        assertTrue(
            checkClaims.single().text.contains("Don") && checkClaims.single().text.contains("Мирный2"),
            "проверка дона потеряла роль или цель: $checkClaims",
        )
        // Цель названа именем, а не номером ([[how-the-words-are-chosen#A name stands where a seat number would]]): «Мирный2» на месте 4, «Мирный1» на месте 3.
        assertEquals(1, attackClaims.size, "коллективный выстрел обязан остаться рядом с проверкой")
        assertTrue(
            attackClaims.single().text.contains("Мафия") && attackClaims.single().text.contains("Мирный1"),
            "коллективный выстрел потерял фракцию или цель: $attackClaims",
        )
        assertEquals(SeatNo(1), checkClaims.single().actorSeat, "личная заявка называет своё место")
    }

    /**
     * **Доски эта кнопка больше не касается.**
     *
     * Прежде «Закончить ночь» жила здесь, и проверок про неё было три: где стоит,
     * когда гаснет, в каком сегменте. Все три сняты одним решением владельца — «это же
     * просто журнал действий игроков», — и на их месте стоит одна: журнал не заканчивает
     * ночь. Ночь заканчивают на мастере, и это проверяет `NightControlsTest`.
     *
     * Проверка держится за `onFinishNight`, а не за подпись: подпись можно переписать,
     * и переписанная она пройдёт мимо поиска молча. Обработчика у доски нет вовсе —
     * значит нечему и сработать.
     */
    @Test
    fun `доска не заканчивает ночь`() {
        val text = board.readText()

        assertTrue("onFinishNight" !in text, "на доску вернулось действие, которое ей не принадлежит")
        assertTrue("MafiaButton(" !in text, "у журнала завелась кнопка — журнал только показывает")
    }

    /**
     * **Высота — по содержимому.** Замер на телефоне владельца (428 × 932 dp): журнал
     * кончался на 546.6 dp, а лист стоял в рост экрана, и 373 dp пустоты под последней
     * строкой читались как «дальше что-то есть, но не прогружается».
     *
     * Проверяется отсутствие `weight(1f)` у списков: вес — это и есть «займи всё, что
     * осталось», то самое, от чего ушли. Потолок и прокрутку внутри него держит сам лист
     * (`RisingSheet(hugContent = true)`), и за него отвечает своя проверка.
     */
    @Test
    fun `журнал встаёт по содержимому, а не в рост экрана`() {
        val text = board.readText()
        val списки = text.split("LazyColumn(").drop(1).map { it.substringBefore(")") }

        assertTrue(списки.isNotEmpty(), "доска перестала быть списком — проверка смотрит в пустоту")
        for (список in списки) {
            assertTrue("weight(1f)" !in список, "список доски снова тянется в рост экрана: $список")
        }
        assertTrue("hugContent = true" in AppSourceTree.stripComments(appFile.readText()), "лист доски перестал прилегать по содержимому")
    }

    /** Спина с точками — та же, что в карточке партии, и на доске она наконец зовётся. */
    @Test
    fun `доска рисует стадии спиной, а не отступом`() {
        assertTrue("SpineItem(" in board.readText(), "конвейер без спины — снова список")
    }

    /**
     * Рода игрока доска не знает: он приходит из клуба, у гостя его нет вовсе, а у старой
     * записи он не спрошен ([[how-the-words-are-chosen#A phrase that needs data the application may lack is rewritten]]). Поэтому про пустое место говорится конструкцией без рода,
     * а не мужской формой на всякий случай и не скобкой «мёртв(а)».
     */
    @Test
    fun `про выбывшее место сказано без рода`() {
        val text = board.readText()

        // Same word as the pipeline's idle stage (night_out_of_game), read from values-ru
        // rather than typed a second time here. Anchored on the call, not the bare property
        // name ([[how-the-checking-is-arranged#What makes a check]]): the bare name also matches the comment line above the real call, so
        // the real call replaced by a hand-typed literal would have left this green.
        assertTrue(
            "text = words.outOfGame" in text,
            "the line about an idle seat vanished from the board entirely",
        )
        assertTrue("\"мёртв" !in text, "на доске снова зашитый мужской род")
    }

    /**
     * **Пятая стадия стоит блоком, а не пятым звеном спины.**
     *
     * KDoc `boardStages` обещал это с самого начала — «стадия стоит **под** конвейером,
     * отдельным блоком», — а доска ставила её пятой точкой на той же нитке. Комментарий
     * обещал одно, экран делал другое, и заметить это можно было только за столом: точка
     * после «Выстрелов» обещает пятый расчёт, а `PROTECT_VOTE` ночью не разрешается вовсе —
     * её читает `VoteResolver` назавтра.
     */
    @Test
    fun `защита от изгнания стоит блоком, а не звеном спины`() {
        val text = board.readText()

        assertTrue("stages.onPipeline()" in text, "спина рисуется снова по всем стадиям")
        assertTrue("stages.underPipeline()" in text, "блок под конвейером с доски пропал")
        assertTrue(
            "last = index == pipeline.lastIndex" in text,
            "нитка кончается не на последней стадии конвейера — она уходит под блок",
        )

        val aside = text.substringAfter("private fun BoardAsideStage(").substringBefore("\nprivate fun ")
        assertTrue(aside.isNotEmpty(), "не нашёлся блок под конвейером — проверка смотрит в пустоту")
        assertTrue("SpineItem(" !in aside, "блок под конвейером снова встал на нитку")
    }

    /**
     * **Журнал отвечает на «всё ли я ввёл».** Кнопка ушла на мастер ([[what-the-room-decides#The board is a journal, and the night is ended from its last step]]), а вместе с ней
     * пропала и строка под ней — `waitingFor` приходил в доску и не печатался нигде.
     * Найдено на телефоне: параметр был, ответа не было.
     */
    @Test
    fun `журнал говорит, сколько шагов осталось`() {
        val text = board.readText()

        // Anchored on the fallback expression itself, not the bare property name ([[how-the-checking-is-arranged#What makes a check]]):
        // "words.boardAllStepsDone" alone would still match a KDoc mentioning it after the real
        // fallback was rewired to a different word or dropped.
        assertTrue(
            "waitingFor ?: words.boardAllStepsDone" in text,
            "the journal no longer falls back to the fully-answered word when nothing is waiting",
        )
    }

    /**
     * **Хвост журнала один на все три сегмента.**
     *
     * Группы внутри сегментов несли свой нижний отступ, и последняя складывала его с хвостом
     * листа: «Голоса» кончались на 60 dp пустоты, «Ночь» и «Все места» — на 40. Разница
     * читалась не полем, а недоездом списка. Найдено владельцем на виртуалке.
     *
     * Правило то же, по которому список не рисует разделитель после последней строки:
     * отступ между группами существует, чтобы отделять, а под последней отделять нечего.
     */
    @Test
    fun `последняя группа журнала не несёт своего хвоста`() {
        val text = board.readText()

        assertTrue(
            "val tail = if (index == days.lastIndex) 0.dp else 20.dp" in text,
            "последний день снова добавляет свои dp к хвосту листа",
        )
        assertTrue("private val JOURNAL_TAIL = 32.dp" in text, "хвост журнала перестал быть полем экрана")
    }


    private val board = source("night/NightBoard.kt")
    private val appFile = source("MafiaApp.kt")

    private fun source(path: String): File {
        val file = AppSourceTree.file(MAIN + path)
        assertTrue(file.isFile, "не найден $path — тест смотрит в пустоту")
        return file
    }

    private companion object {
        const val MAIN = "app/src/main/kotlin/me/strlnkv/mafia/app/"
    }
}