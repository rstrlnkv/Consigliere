package me.strlnkv.mafia.app.common

import me.strlnkv.mafia.app.club.accusativeOf
import me.strlnkv.mafia.data.ClubPlayer
import me.strlnkv.mafia.engine.Seat
import me.strlnkv.mafia.engine.SeatNo

/**
 * Чем экран называет место: именем, если оно известно, и номером, если нет (спека §9г).
 *
 * Номер — координата, и её сетка уже сообщает позицией. «Шериф проверил место 7» заставляет
 * ведущего перевести номер в человека, хотя человек и есть ответ. Номер остаётся там, где
 * имени нет, и там, где место и есть предмет разговора: рассадка, ссылка на пустой стул,
 * сообщение об ошибке, в котором место — это идентификатор, а не собеседник.
 *
 * **Две формы, а не одна.** Русский глагол требует падежа: «потерял Лену», «проверил Глеба».
 * Вторая форма имени — поле карточки игрока (`ClubPlayer.accusative`): она подставляется
 * правилом при заведении и правится руками один раз за всю жизнь игрока в клубе, потому что
 * правило намеренно грубое и «Пётр» превращает в «Пётра» (см. `club/Accusative.kt`).
 * Здесь эта форма **берётся готовой**, а не выводится заново — иначе ручная правка,
 * ради которой поле и заведено, не доехала бы ни до одной строки.
 *
 * У гостя карточки нет, и править ему нечего: его вторая форма считается тем же правилом —
 * но **один раз здесь**, а не в каждой строке. Одно место на приложение, где грубость правила
 * может проявиться, — это место, которое можно назвать в отчёте.
 *
 * Короткого имени тут нет намеренно. Оно живёт под фишкой на виде «Стол», где на колонку
 * отведено 52 dp; строки ночи и голосования ведущий произносит вслух, и сокращать имя
 * в них значит просить его самого догадаться, кого он назвал.
 */
class SeatNames private constructor(private val forms: Map<SeatNo, Forms>) {

    private data class Forms(val nominative: String, val accusative: String)

    /** Известно ли имя за этим местом. Пустой стул и место вне стола — `false`. */
    fun named(seat: SeatNo): Boolean = seat in forms

    /** «Глеб» — или «место 7», если имени нет. */
    fun nominative(seat: SeatNo): String = forms[seat]?.nominative ?: unnamed(seat)

    /** «Глеба» — или «место 7», если имени нет: у «места» винительный совпадает с именительным. */
    fun accusative(seat: SeatNo): String = forms[seat]?.accusative ?: unnamed(seat)

    private fun unnamed(seat: SeatNo) = "место ${seat.value}"

    companion object {

        /** Стол, о котором ничего не известно: все места назовутся номерами. */
        val NONE = SeatNames(emptyMap())

        /**
         * Имена стола. [club] — весь клуб, а не только действующие игроки: человек,
         * ушедший в отставку после партии, в этой партии всё равно сидел, и карточка
         * партии обязана называть его именем.
         *
         * Место без имени в карту не попадает вовсе — тогда его назовут номером,
         * и это не ошибка, а единственное честное имя пустого стула.
         */
        fun of(seats: List<Seat>, club: List<ClubPlayer> = emptyList()): SeatNames {
            val cards = club.associateBy { it.id }
            return SeatNames(
                seats
                    .filter { it.name.isNotBlank() }
                    .associate { seat ->
                        val card = seat.playerId?.let(cards::get)
                        seat.no to Forms(
                            nominative = seat.name,
                            accusative = card?.accusative?.takeIf { it.isNotBlank() }
                                ?: accusativeOf(seat.name),
                        )
                    },
            )
        }
    }
}
