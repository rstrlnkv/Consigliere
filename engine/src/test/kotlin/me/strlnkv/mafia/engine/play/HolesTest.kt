package me.strlnkv.mafia.engine.play

import me.strlnkv.mafia.engine.BuiltInRoles
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * **Что фасад пропускает — показано партиями, а не рассуждением.**
 *
 * Разбор движка нашёл, что `Game.commitNight` проверяет ровно две вещи: что ночь не пустая
 * и что нет запрещённого выстрела в своего. Всё остальное держит `NightPlanner.allowedTargets`
 * — то есть **подсказка экрану**, а не отказ движка. Собственное правило проекта говорит
 * обратное: «умирает подсказка пользователю, а не проверка фасада… невозможное состояние
 * в архив попадать не должно».
 *
 * Тесты ниже не утверждают, что так правильно. Они **фиксируют, как есть сейчас**, каждой
 * партией по строке, — чтобы правка фасада была видна как смена ответа, а не как молчаливое
 * изменение поведения. Когда фасад научится отказывать, эти тесты покраснеют все разом,
 * и каждый скажет, какую именно дыру он сторожил.
 *
 * Стенд для того и заведён: вопрос «а что будет, если доктор вылечит себя» стоит одной
 * строки, а не тридцати строк подготовки.
 */
class HolesTest {

    /**
     * **Одна одиночная способность, две заявки, два трупа.**
     *
     * `NightResolver` дедуплицирует по паре «кто и куда», а не по «кто и чем». Стрелок,
     * подавший две заявки с разными целями, убивает двоих: движок видит два разных ключа.
     */
    @Test
    fun `одиночная способность бьёт дважды за одну ночь`() {
        val t = Table.of(
            1 to BuiltInRoles.GUNMAN,
            2 to BuiltInRoles.MAFIA,
            3 to BuiltInRoles.CIVILIAN,
            4 to BuiltInRoles.CIVILIAN,
            5 to BuiltInRoles.CIVILIAN,
        )
        val night = t.nightRaw(
            t.claimRaw(by = 1, ability = 0, at = 3),
            t.claimRaw(by = 1, ability = 0, at = 4),
        )

        assertEquals(
            listOf(3, 4),
            night.deaths.map { it.seat.value }.sorted(),
            "фасад научился отказывать — перепиши этот тест на ожидаемый отказ",
        )
    }

    /**
     * **Доктор лечит себя, хотя `TargetRule.NOT_SELF` это запрещает.**
     *
     * Правило живёт в `allowedTargets`, то есть в подсказке экрану. Заявка, пришедшая мимо
     * экрана, проходит.
     */
    @Test
    fun `правило цели не проверяется фасадом`() {
        val t = Table.classicTen()
        val night = t.night(t.shoots(by = 1, at = 5), t.heals(by = 5, at = 5))

        assertTrue(
            night.deaths.isEmpty(),
            "доктор вылечил себя и выжил — если фасад научился отказывать, тест краснеет здесь",
        )
    }

    /**
     * **Заявка от места, у которого этой роли нет.**
     *
     * Резолвер верит `action.roleId`, а не тому, что записано у места. Мирный, подавший
     * заявку от имени мафии, стреляет.
     */
    @Test
    fun `заявка верит себе, а не столу`() {
        val t = Table.classicTen()
        val night = t.nightRaw(
            me.strlnkv.mafia.engine.NightAction(
                actorSeat = me.strlnkv.mafia.engine.SeatNo(6),   // мирный
                roleId = BuiltInRoles.MAFIA,
                abilityIndex = 0,
                target = me.strlnkv.mafia.engine.SeatNo(7),
            ),
        )

        assertEquals(
            listOf(7),
            night.deaths.map { it.seat.value },
            "фасад начал сверять роль заявки с ролью места — перепиши тест на отказ",
        )
    }

    /**
     * **Кривой номер способности роняет ночь голым `IndexOutOfBoundsException`.**
     *
     * Свёртка на том же входе возвращает `null` и живёт дальше — три позиции по ошибкам
     * разведены, а здесь протекло: фасад не отказал, и упал резолвер.
     */
    @Test
    fun `кривой номер способности роняет ночь, а не отказывает`() {
        val t = Table.classicTen()

        val thrown = runCatching { t.nightRaw(t.claimRaw(by = 4, ability = 7, at = 1)) }.exceptionOrNull()

        assertTrue(
            thrown is IndexOutOfBoundsException,
            "ночь перестала падать на кривом номере — проверь, отказом это стало или тишиной: $thrown",
        )
    }

    /** А запрет выстрела в своего фасад держит — и это единственная ночная проверка, которая есть. */
    @Test
    fun `выстрел в своего фасад не пропускает`() {
        val t = Table.classicTen()

        val thrown = runCatching { t.night(t.shoots(by = 1, at = 2)) }.exceptionOrNull()

        assertTrue(thrown is IllegalArgumentException, "исчезла единственная ночная проверка фасада")
    }
}
