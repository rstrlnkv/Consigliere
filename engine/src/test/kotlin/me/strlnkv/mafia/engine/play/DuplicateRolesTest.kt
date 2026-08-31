package me.strlnkv.mafia.engine.play

import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.RevealedInfo
import me.strlnkv.mafia.engine.WinState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * **Одну роль может носить несколько мест — и движок это считает.**
 *
 * Канонического запрета на дубли нет ни в одном своде: спортивная «Мафия» ФИИМ фиксирует
 * ровно десять игроков и четыре роли (дон, две мафии, шериф, шесть мирных), а клубная
 * и ролевая расширяются свободно — ведущий вправе объявить, что докторов двое или трое.
 * То есть дубль — это **решение ведущего**, а не поломка правил, и движок обязан его уметь.
 *
 * Тесты ниже отвечают на вопрос владельца двумя сыгранными партиями и заодно проверяют
 * то, что при дублях расходится: одиночная способность у каждого носителя **своя**,
 * а нейтралы друг друга не побеждают.
 */
class DuplicateRolesTest {

    /**
     * **Два доктора — две независимые защиты.**
     *
     * Каждый носитель ходит своим шагом: `NightPlanner` группирует коллективные способности
     * по фракции, а одиночные — по паре «роль и номер способности», и места внутри такого
     * шага перечислены отдельно. Значит две защиты за ночь, и поглощают они две атаки.
     */
    @Test
    fun `два доктора защищают порознь`() {
        val t = Table.of(
            1 to BuiltInRoles.MAFIA,
            2 to BuiltInRoles.MAFIA,
            3 to BuiltInRoles.DOCTOR,
            4 to BuiltInRoles.DOCTOR,
            5 to BuiltInRoles.CIVILIAN,
            6 to BuiltInRoles.CIVILIAN,
        )

        // Мафия стреляет в пятого, оба доктора его же и лечат — атака одна, защит две.
        val night = t.night(
            t.shoots(by = 1, at = 5),
            t.heals(by = 3, at = 5),
            t.heals(by = 4, at = 5),
        )

        assertTrue(night.deaths.isEmpty(), "выстрел прошёл сквозь две защиты")
        assertEquals(1, night.absorbed.size, "одна атака — одно поглощение, даже если защит две")
    }

    /**
     * **Две защиты — не то же, что одна: они держат две разные атаки.**
     *
     * Это и есть смысл второго доктора за большим столом, где стреляют дважды за ночь.
     */
    @Test
    fun `две защиты держат две атаки`() {
        val t = Table.of(
            1 to BuiltInRoles.MAFIA,
            2 to BuiltInRoles.GUNMAN,
            3 to BuiltInRoles.DOCTOR,
            4 to BuiltInRoles.DOCTOR,
            5 to BuiltInRoles.CIVILIAN,
            6 to BuiltInRoles.CIVILIAN,
        )

        val night = t.night(
            t.shoots(by = 1, at = 5),
            t.shoots(by = 2, at = 6),
            t.heals(by = 3, at = 5),
            t.heals(by = 4, at = 6),
        )

        assertTrue(night.deaths.isEmpty(), "две защиты не удержали две атаки")
        assertEquals(2, night.absorbed.size)
    }

    /**
     * **Два маньяка стреляют порознь — у каждого своя способность.**
     *
     * Маньяк ходит `SOLO`, и шаг у него один на роль, но мест в этом шаге двое. Коллективным
     * выстрелом это не становится: два маньяка — не команда, а два нейтрала, каждый сам за себя.
     */
    @Test
    fun `два маньяка убивают двоих за ночь`() {
        val t = Table.of(
            1 to BuiltInRoles.MANIAC,
            2 to BuiltInRoles.MANIAC,
            3 to BuiltInRoles.MAFIA,
            4 to BuiltInRoles.CIVILIAN,
            5 to BuiltInRoles.CIVILIAN,
            6 to BuiltInRoles.CIVILIAN,
        )

        val night = t.night(t.shoots(by = 1, at = 4), t.shoots(by = 2, at = 5))

        assertEquals(listOf(4, 5), night.deaths.map { it.seat.value }.sorted())
    }

    /**
     * **Пока нейтралов двое, партия не кончается — и это правило, а не пропуск.**
     *
     * `WinChecker` объявляет победу нейтрала, когда живым остался **ровно один**: два маньяка
     * за столом вдвоём ещё не победили — им предстоит разобраться между собой. За столом это
     * ровно так и играется, и здесь движок совпадает с правилом.
     */
    @Test
    fun `два маньяка вдвоём ещё не победили`() {
        val t = Table.of(
            1 to BuiltInRoles.MANIAC,
            2 to BuiltInRoles.MANIAC,
            3 to BuiltInRoles.CIVILIAN,
            4 to BuiltInRoles.CIVILIAN,
        )
        t.night(t.shoots(by = 1, at = 3), t.shoots(by = 2, at = 4))

        assertEquals(listOf(1, 2), t.alive)
        assertEquals(WinState.Continue, t.winner, "двое нейтралов объявлены победителями")
    }

    /**
     * **Два шерифа — две проверки за ночь, и обе попадают в разбор.**
     *
     * Дубль проверяющей роли — самый частый на большом столе: город получает два ответа
     * за ночь. Движок различает их местом проверяющего.
     */
    @Test
    fun `два шерифа приносят два ответа`() {
        val t = Table.of(
            1 to BuiltInRoles.MAFIA,
            2 to BuiltInRoles.SHERIFF,
            3 to BuiltInRoles.SHERIFF,
            4 to BuiltInRoles.CIVILIAN,
            5 to BuiltInRoles.CIVILIAN,
        )

        val night = t.night(t.shoots(by = 1, at = 4), t.checks(by = 2, at = 1), t.checks(by = 3, at = 5))

        assertEquals(2, night.checks.size, "два шерифа принесли не два ответа")
        assertEquals(
            listOf(2, 3),
            night.checks.map { it.checkerSeat.value }.sorted(),
            "ответы перепутаны местами проверяющих",
        )
    }

    /**
     * **Разовая способность тратится у каждого носителя своя.**
     *
     * `usedAbilities` живёт у игрока, а не у роли, — и это уже записано в `RoleValidator`
     * доводом, по которому запрещена коллективная `ONCE_PER_GAME`. Два стрелка стреляют
     * по разу каждый: второй не наследует потраченное первым.
     */
    @Test
    fun `два стрелка тратят по своему выстрелу`() {
        val t = Table.of(
            1 to BuiltInRoles.GUNMAN,
            2 to BuiltInRoles.GUNMAN,
            3 to BuiltInRoles.MAFIA,
            4 to BuiltInRoles.CIVILIAN,
            5 to BuiltInRoles.CIVILIAN,
            6 to BuiltInRoles.CIVILIAN,
        )

        val night = t.night(t.shoots(by = 1, at = 4), t.shoots(by = 2, at = 5))
        assertEquals(listOf(4, 5), night.deaths.map { it.seat.value }.sorted())

        // Обе разовые потрачены — второй ночью этим шагом уже не ходят.
        t.vote(6 to 3)
        val refusal = runCatching { t.nightRaw(t.claimRaw(by = 1, ability = 0, at = 6)) }.exceptionOrNull()
        assertTrue(refusal is IllegalArgumentException, "потраченный выстрел сработал второй раз")
    }

    /**
     * **Два дона ищут шерифа порознь, и каждый получает свой ответ.**
     *
     * Проверка дона теперь отвечает «да или нет» об одной роли, и дубль этой роли —
     * тот же случай, что дубль шерифа: шаг один, мест в нём двое, ответов два.
     */
    @Test
    fun `два дона получают по своему ответу про шерифа`() {
        val t = Table.of(
            1 to BuiltInRoles.DON,
            2 to BuiltInRoles.DON,
            3 to BuiltInRoles.SHERIFF,
            4 to BuiltInRoles.CIVILIAN,
            5 to BuiltInRoles.CIVILIAN,
        )

        val night = t.night(
            t.shoots(by = 1, at = 5),
            t.checks(by = 1, at = 3),
            t.checks(by = 2, at = 4),
        )

        assertEquals(2, night.checks.size, "два дона принесли не два ответа")
        assertEquals(
            RevealedInfo.Match(BuiltInRoles.SHERIFF, matched = true),
            night.checks.first { it.checkerSeat.value == 1 }.revealed,
        )
        assertEquals(
            RevealedInfo.Match(BuiltInRoles.SHERIFF, matched = false),
            night.checks.first { it.checkerSeat.value == 2 }.revealed,
            "мирный обязан читаться как «не шериф», а не как «мирный»",
        )
    }
}
