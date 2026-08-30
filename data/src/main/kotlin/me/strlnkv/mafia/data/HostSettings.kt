package me.strlnkv.mafia.data

import me.strlnkv.mafia.engine.DealMode
import me.strlnkv.mafia.engine.RoleId

/** То, что ведущий не должен вводить заново каждую партию. */
data class HostSettings(
    val lastPlayerCount: Int = 10,
    val dealMode: DealMode = DealMode.MANUAL,
    val firstNightIsIntro: Boolean = true,
    val firstDayNoVote: Boolean = false,
    val raiseAllOnTie: Boolean = true,
    val skipVoteOnMajority: Boolean = false,
    /** Команда может стрелять в своих. Как и у стола, умолчание — «нельзя». */
    val factionMayShootItsOwn: Boolean = false,
    val keepScreenOn: Boolean = true,
    /**
     * Разрешает мастеру ночи, раздаче и голосованию игнорировать системный масштаб шрифта.
     *
     * Закреплённые слоты игровых экранов заданы в dp, а текст в них — в sp: реплика 34 sp
     * требует 76 dp при масштабе 1.0 и 98 при 1.3. Приложение объявляет этот предел вслух
     * одним переключателем вместо того, чтобы молча резать строку.
     */
    val ignoreSystemFontScaleInGame: Boolean = false,
    /** Последний собранный состав стола — самое утомительное, что вбивают заново каждую партию. */
    val lastRoster: Map<RoleId, Int> = emptyMap(),
)
