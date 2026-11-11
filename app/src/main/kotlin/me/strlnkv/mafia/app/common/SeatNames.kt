package me.strlnkv.mafia.app.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import me.strlnkv.mafia.app.R
import me.strlnkv.mafia.data.ClubPlayer
import me.strlnkv.mafia.engine.Seat
import me.strlnkv.mafia.engine.SeatNo

/**
 * The unnamed-seat placeholder — the only place in this file with `stringResource` in scope
 * (Task 19, Stage 3). A composable that already has one calls it directly; where [SeatNames] is
 * built with no composition of its own (`DealViewModel`, `archive/GameCard.kt`), the template
 * arrives through that screen's own words object ([me.strlnkv.mafia.app.deal.DealWords],
 * [me.strlnkv.mafia.app.archive.ArchiveWords]), under the same key.
 */
@Composable
fun seatUnnamedTemplate(): String = stringResource(R.string.common_seat_unnamed)

/**
 * Чем экран называет место: именем, если оно известно, и номером, если нет ([[how-the-words-are-chosen#A name stands where a seat number would]]).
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
 * Нерусское имя не склоняется вовсе — это забота самого правила, а не этого места: держать
 * здесь вторую проверку на алфавит значило бы завести второе определение кириллицы, которое
 * однажды разъедется с первым. Правленую руками форму это не трогает: ведущий, поставивший
 * «Ева» второй формой к «Eve», получит «Еву» — карточка отличается от догадки, и тогда права она.
 *
 * Короткого имени тут нет намеренно. Оно живёт под фишкой на виде «Стол», где на колонку
 * отведено 52 dp; строки ночи и голосования ведущий произносит вслух, и сокращать имя
 * в них значит просить его самого догадаться, кого он назвал.
 *
 * **Прозвище на партию — это первая форма и только она.** Взятое на рассадке
 * (`Seat.nickname`), оно вытесняет имя везде, где приложение говорит именительным: за столом
 * человека зовут «Шум», и плитка места, мастер ночи, доска, голосование, разбор и карточка
 * партии обязаны звать его так же. Второй формы у прозвища нет вовсе — карточки, в которой
 * её правят руками, у прозвища не существует, а вывести её правилом значит повторить «Annaа»
 * на слове, которое ведущий придумал сам.
 *
 * Поэтому [accusative] возвращает **`String?`**, а не строку. `null` — это не сбой и не
 * «имени нет»: это «второй формы у этого имени не бывает, перепиши фразу». Тип выбран
 * так, чтобы забыть про это было **нельзя**: пропущенная ветка не компилируется, а не
 * всплывает потом вслух за столом — ровно тот же довод, по которому у `GenderedPhrase`
 * три поля, а не два. Как именно фраза переписывается, знает сама фраза: приём один
 * и тот же — глагол уступает место назывной конструкции (`Gendered.kt`,
 * `night/NightBreakdown.kt`).
 */
class SeatNames private constructor(
    private val forms: Map<SeatNo, Forms>,
    /**
     * The "seat %1$d" template in the caller's own language (Task 19, Stage 3) — required, with
     * no default: a defaulted English template let a caller that forgot the argument through
     * silently, on a Russian phone as much as an English one, and neither `test lint` nor
     * `SeatNameTest` said so, because the pinned "seat 2" reads the same whether the caller's
     * own template arrived or the fallback did. A real call names it explicitly
     * ([seatUnnamedTemplate], or the screen's own words object), the same reason `roleBriefing`
     * no longer defaults its catalogue (the caller decides the language, not this
     * function).
     */
    private val unnamedTemplate: String,
) {

    private data class Forms(val nominative: String, val accusative: String?)

    /** Известно ли имя за этим местом. Пустой стул и место вне стола — `false`. */
    fun named(seat: SeatNo): Boolean = seat in forms

    /** «Глеб», «Шум» — или «место 7», если звать место нечем. */
    fun nominative(seat: SeatNo): String = forms[seat]?.nominative ?: unnamed(seat)

    /**
     * «Глеба» — или `null`, если второй формы у этого имени не бывает: место названо
     * прозвищем, а прозвище приложение спрашивало один раз и в одной форме.
     *
     * Безымянное место второй формой владеет: «место 7» в винительном совпадает
     * с именительным, и переписывать фразу ради него не нужно.
     */
    fun accusative(seat: SeatNo): String? {
        // `?:` тут было бы ошибкой: у известного места вторая форма бывает пустой по делу,
        // и элвис вернул бы на неё «место 7» — номер вместо человека, которого зовут «Шум».
        val known = forms[seat] ?: return unnamed(seat)
        return known.accusative
    }

    /**
     * Есть ли у имени этого места вторая форма. То же самое, что `accusative(seat) != null`,
     * — но словом: фраза, которая выбирает конструкцию заранее, спрашивает не строку,
     * а признак.
     */
    fun declinable(seat: SeatNo): Boolean = accusative(seat) != null

    private fun unnamed(seat: SeatNo): String = String.format(unnamedTemplate, seat.value)

    companion object {

        /** Стол, о котором ничего не известно: все места назовутся номерами. */
        fun none(unnamedTemplate: String): SeatNames =
            SeatNames(emptyMap(), unnamedTemplate)

        /**
         * Имена стола. [club] — весь клуб, а не только действующие игроки: человек,
         * ушедший в отставку после партии, в этой партии всё равно сидел, и карточка
         * партии обязана называть его именем.
         *
         * Место без имени в карту не попадает вовсе — тогда его назовут номером,
         * и это не ошибка, а единственное честное имя пустого стула.
         */
        fun of(
            seats: List<Seat>,
            club: List<ClubPlayer> = emptyList(),
            unnamedTemplate: String,
        ): SeatNames {
            val cards = club.associateBy { it.id }
            return SeatNames(
                seats
                    .filter { it.spokenName.isNotBlank() }
                    .associate { seat ->
                        val card = seat.playerId?.let(cards::get)
                        seat.no to Forms(
                            nominative = seat.spokenName,
                            // Прозвище склонять нечем, и подставить сюда имя тоже нельзя:
                            // заголовок сказал бы «Погиб Шум», а фраза под ним — «город
                            // потерял Лену», и стол услышал бы про двоих.
                            //
                            // Приписка тёзки склонению не подлежит и дописывается после
                            // него: склоняют имя, а «К.» остаётся «К.». Внутри имени она
                            // давала «Никита К.а» — правило винительного не умеет отличить
                            // фамилию от последнего слога.
                            accusative = if (seat.nickname.isNotBlank()) {
                                null
                            } else {
                                seat.withMark(accusativeFor(seat, card))
                            },
                        )
                    },
                unnamedTemplate,
            )
        }

        /**
         * Карточка права там, где её правили руками. «Правили» значит «не совпадает
         * с догадкой»: догадку карточке подставляет то же правило при заведении игрока,
         * и повторить её здесь — не выбор ведущего, а тот же промах во второй раз.
         */
        private fun accusativeFor(seat: Seat, card: ClubPlayer?): String {
            val byHand = card?.accusative?.takeIf { it.isNotBlank() && it != accusativeOf(card.name) }
            return byHand ?: accusativeOf(seat.baseName)
        }
    }
}
