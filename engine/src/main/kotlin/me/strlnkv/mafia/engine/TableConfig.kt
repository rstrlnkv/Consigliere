package me.strlnkv.mafia.engine

import kotlinx.serialization.Serializable

@Serializable
enum class DealMode { MANUAL, APP_DEALS }

@Serializable
data class TableConfig(
    val roster: Map<RoleId, Int>,
    val dealMode: DealMode = DealMode.MANUAL,
    val firstNightIsIntro: Boolean = false,
    val firstDayNoVote: Boolean = false,
    val raiseAllOnTie: Boolean = true,
    /**
     * Город может отказаться голосовать (спека §6). Значение по умолчанию обязательно:
     * без него старые архивы, записанные до появления поля, перестанут разбираться.
     */
    val skipVoteOnMajority: Boolean = false,
    /**
     * Команда может стрелять в своих. Выключено — коллективная атака своих не берёт вовсе:
     * их живые места недоступны как цель, и фасад такую заявку не примет.
     *
     * Умолчание — «нельзя», потому что владелец нашёл разрешённый выстрел как дефект.
     * Переключатель есть потому, что клубы играют по-разному: где-то это фол, где-то просто
     * глупость, а записать случившееся ведущий обязан в обоих случаях.
     *
     * Правило принадлежит **столу, а не настройкам**: оно едет внутри `TableSet`, и партия,
     * собранная вчера с разрешённым выстрелом, доигрывается по нему, даже если сегодня
     * ведущий правило выключил.
     *
     * Значение по умолчанию обязательно, как и у соседа выше: без него старые архивы,
     * записанные до появления поля, перестанут разбираться.
     */
    val factionMayShootItsOwn: Boolean = false,
)
