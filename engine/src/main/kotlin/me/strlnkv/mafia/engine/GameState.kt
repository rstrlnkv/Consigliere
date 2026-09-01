package me.strlnkv.mafia.engine

import kotlinx.serialization.Serializable

/**
 * `playerId` связывает место с игроком клуба. Без него склейка архива с ростером
 * идёт по имени, а это ломается на переименовании и на двух тёзках за одним столом.
 * Старые архивы прочитаются с `null` — обогатить их уже нечем.
 *
 * [nickname] — **прозвище на эту партию**, и живёт оно здесь, а не в клубе, потому что
 * оно и есть свойство партии: один и тот же человек бывает «Доктором» вчера и «Шумом»
 * сегодня. Место едет в событие `TableSet`, поэтому прозвище попадает в архив вместе
 * с рассадкой, и карточка **той** партии зовёт человека так, как его звали в тот вечер.
 *
 * Пустая строка — прозвища не брали, и это обычное состояние: большинство партий играют
 * именами. Поле со значением по умолчанию версию формата не поднимает (`Engine.SCHEMA_VERSION`):
 * старая запись читается, прозвище приходит пустым.
 */
@Serializable
data class Seat(
    val no: SeatNo,
    val name: String,
    val playerId: String? = null,
    val nickname: String = "",
    /**
     * Приписка, которой стол различает тёзок: «К.» у одного Никиты, «В.» у другого.
     * Считает её рассадка по всему столу сразу (`app/setup/Twins.kt`), движок только несёт.
     *
     * **Хранится отдельно от имени, и это не аккуратность, а падеж.** Пока приписка стояла
     * внутри `name`, правило винительного склоняло её вместе с именем и выдавало «Шериф
     * проверяет Никита К.а». Склонять полагается имя, а приписка остаётся как есть —
     * значит фраза обязана уметь их разделить, а разделить она может только то, что
     * пришло порознь.
     *
     * Пусто у всех, кроме тёзок, и пусто во всех старых записях: поле со значением
     * по умолчанию читается из архива, написанного до него.
     */
    val mark: String = "",
) {
    /**
     * Как это место зовут за столом: прозвищем, если его взяли на партию, иначе именем.
     *
     * Правило живёт **здесь**, а не на экранах, потому что читателей у него двое и они
     * в разных модулях: `SeatNames` называет места идущей партии и партии из архива,
     * а рассадка рисует то же самое под фишкой стола ещё до того, как партия началась.
     * Две копии одной строки `ifBlank` разошлись бы молча — и разошлись бы ровно на том
     * столе, где прозвище кому-то взяли.
     *
     * Форма одна, и она именительная. Второй формы у прозвища нет: приложение её
     * не спрашивает, а вывести её правилом — это «Annaа» во второй раз
     * (см. `app/club/Accusative.kt`). Что с этим делают фразы, знает `SeatNames`.
     */
    val spokenName: String get() = withMark(nickname.ifBlank { name })

    /**
     * То же имя, но именительным без приписки — то, что склоняют. Прозвище приписки
     * не получает: его дал ведущий, и различать им и так нечего.
     */
    val baseName: String get() = nickname.ifBlank { name }

    /** Дописать приписку к форме имени: «Никиту» → «Никиту К.». */
    fun withMark(form: String): String = if (mark.isBlank() || nickname.isNotBlank()) form else "$form $mark"
}

sealed interface Phase {
    data object Setup : Phase
    data object RoleAssignment : Phase
    data class Night(val n: Int) : Phase
    data class Day(val n: Int) : Phase
    data class Vote(val n: Int) : Phase
    data object Finished : Phase
}

data class PlayerState(
    val seat: SeatNo,
    val name: String,
    val roleId: RoleId? = null,
    val alive: Boolean = true,
    val death: Death? = null,
    val usedAbilities: Set<Int> = emptySet(),
    val immortalityUsed: Boolean = false,
)

data class GameState(
    val config: TableConfig,
    /**
     * Места стола **в порядке номеров**, от первого к последнему.
     *
     * Порядок обещан `Game.start` и держится всю партию: свёртка список только `map`-ит,
     * а мест в партии не прибавляется и не убавляется — умерший остаётся на своём месте.
     * Читателю сортировать не нужно и **не следует**: сортировка у читателя — это второе
     * место, где записано одно правило, и разойтись они могут только молча.
     */
    val players: List<PlayerState>,
    val phase: Phase,
    val lastNightTargets: Map<SeatNo, SeatNo> = emptyMap(),
    val voteProtected: Set<SeatNo> = emptySet(),
    /**
     * Сколько фолов у каждого места. Мест без фолов в карте нет — пустая запись и
     * отсутствие записи это одно и то же, и держать оба значило бы иметь два способа
     * сказать «фолов нет».
     *
     * Счёт живёт **всю партию** и между кругами не сбрасывается: так говорит регламент,
     * и так это работает за столом — фол помнят до конца игры, а не до утра.
     *
     * Мёртвые из карты не вычищаются: место, снятое за фолы, обязано в разборе показать,
     * сколько их было.
     */
    val fouls: Map<SeatNo, Int> = emptyMap(),
    val winner: Faction? = null,
) {
    fun player(seat: SeatNo): PlayerState =
        players.firstOrNull { it.seat == seat }
            ?: throw IllegalArgumentException("Нет места ${seat.value}")

    val alivePlayers: List<PlayerState> get() = players.filter { it.alive }

    /** Сколько фолов у места. Ноль — и когда их не давали, и когда карта пуста. */
    fun foulsOf(seat: SeatNo): Int = fouls[seat] ?: 0

    fun roleOf(seat: SeatNo, catalog: RoleCatalog): Role =
        catalog.role(player(seat).roleId ?: throw IllegalStateException("Роль не назначена: ${seat.value}"))
}
