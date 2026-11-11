package me.strlnkv.mafia.app.archive

import me.strlnkv.mafia.app.common.FactionWords
import me.strlnkv.mafia.app.common.gendersBySeat
import me.strlnkv.mafia.app.common.SeatNames
import me.strlnkv.mafia.app.night.NightWords
import me.strlnkv.mafia.app.night.Section
import me.strlnkv.mafia.app.night.buildSections
import me.strlnkv.mafia.app.night.claimText
import me.strlnkv.mafia.app.over.SeatFate
import me.strlnkv.mafia.app.over.SeatFateWords
import me.strlnkv.mafia.app.over.seatFates
import me.strlnkv.mafia.data.ClubPlayer
import me.strlnkv.mafia.data.Gender
import me.strlnkv.mafia.engine.Game
import me.strlnkv.mafia.engine.GameEvent
import me.strlnkv.mafia.engine.PlayerState
import me.strlnkv.mafia.engine.RemovalReason
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.TableConfig
import me.strlnkv.mafia.engine.VoteRound

/**
 * Партия, развёрнутая по фазам, — то, ради чего архив хранит события, а не итог.
 *
 * Ничего своего карточка не выводит. Ночь ей разбирает `night/NightBreakdown.kt` — тот же
 * разбор, который ведущий читал вслух в ту ночь; роли раскрывает `over/Reveal.kt` — то же
 * раскрытие, что было на экране конца партии; причину конца называет [outcomeLine] — та же
 * фраза, что стоит второй строкой в списке архива. Копия любого из трёх разошлась бы
 * с оригиналом на первой правке, и разошлась бы молча: карточку открывают месяц спустя,
 * и сверять её будет не с чем.
 */

/**
 * Одна фаза партии — один пункт спины с точками.
 *
 * [gone] — кто выбыл со стола в этой фазе. Пусто — точка на спине пустая: фаза прошла
 * без выбывших, и это факт, а не отсутствие данных.
 */
data class CardPhase(
    val title: String,
    val lines: List<String> = emptyList(),
    val sections: List<Section> = emptyList(),
    val gone: List<SeatNo> = emptyList(),
)

data class GameCard(
    /** Кто победил — или null у незакрытой партии: победителя у неё нет и выдумывать нечего. */
    val winner: String?,
    /** Чем кончилась, теми же словами, что во второй строке архива. */
    val outcome: String,
    /** «10 мест · 4 ночи · 31 событие» — счётчики отдельной строкой, чтобы не теснить причину. */
    val counters: String,
    val phases: List<CardPhase>,
    val fates: List<SeatFate>,
    val finished: Boolean,
)

/**
 * Карточка по событиям партии. Каталог ролей берётся из `TableSet` той же записи, а не
 * снаружи: роли могли с тех пор поменяться, а архив читается как записан.
 *
 * [club] — наоборот, сегодняшний: род игрока в событиях не записан и записан быть не должен.
 * Карточку открывают месяц спустя, и за этот месяц ведущий мог дозаполнить карточку игрока —
 * партия от этого не меняется, а фраза про неё становится верной.
 *
 * Бросает `IllegalArgumentException` на записи, которую нельзя переиграть, — ровно тем же
 * образом, что `Game.from`; ловит это вью-модель, для которой нечитаемая запись
 * не исключение, а состояние строки.
 */
internal fun gameCard(
    events: List<GameEvent>,
    outcome: ArchiveOutcome,
    club: List<ClubPlayer> = emptyList(),
    words: ArchiveWords,
    /**
     * `seatFates`'s words, borrowed back from `over/Reveal.kt` where they were first written
     * (`ArchitectureTest.kt`: a word lives where it was first written) — the game-over screen's own
     * "alive"/"gone"/"killed on night N" phrases, unchanged.
     */
    fateWords: SeatFateWords,
    /** `claimText`/`buildSections`'s own words (Task 19, Stage 3, part A), borrowed back from
     * `night/NightWords.kt` where they were first written — the same dictionary the night's
     * own screens read from. */
    nightWords: NightWords,
    /** `factionLabel`/`checkVerdict`/`factionActorNoun`'s own words (Task 19, Stage 3), borrowed
     * back from `common/FactionText.kt` — shared by night's own claims and checks, and by the
     * winner's own colour on a seat with no known name. */
    factionWords: FactionWords,
): GameCard {
    val game = Game.from(events)
    val table = events.filterIsInstance<GameEvent.TableSet>().first()
    val catalog = RoleCatalog.of(table.roles)
    val players = game.state.players
    // Имена берутся из рассадки той же записи, а вторая форма — из карточек клуба:
    // партия читается как записана, но человека, которого ведущий с тех пор переименовал
    // или отправил в отставку, карточка всё равно назовёт по имени, а не номером.
    val names = SeatNames.of(table.seats, club, unnamedTemplate = words.seatUnnamedTemplate)
    // Род читается из сегодняшнего клуба — тем же вызовом, что и раскрытие внизу карточки:
    // две карты рода на одну карточку разошлись бы молча.
    val genders = gendersBySeat(events, club)

    val phases = events.mapNotNull { event ->
        phaseOf(event, table.config, players, catalog, names, genders, words, nightWords, factionWords)
    }
    val ended = outcome as? ArchiveOutcome.Ended

    return GameCard(
        winner = ended?.let { winnerText(it.ending.winner, words) },
        outcome = outcomeLine(outcome, words),
        counters = cardCounters(
            seats = players.size,
            nights = events.count { it is GameEvent.NightResolved },
            events = events.size,
            words = words,
        ),
        phases = phases,
        fates = seatFates(players, events, catalog, genders, fateWords),
        finished = ended != null,
    )
}

/**
 * Событие в фазу. `RolesAssigned` фазы не заводит: роздать роли — не ход партии, а её
 * начало, и раскрыты они внизу карточки целиком.
 */
private fun phaseOf(
    event: GameEvent,
    config: TableConfig,
    players: List<PlayerState>,
    catalog: RoleCatalog,
    names: SeatNames,
    genders: Map<SeatNo, Gender>,
    words: ArchiveWords,
    nightWords: NightWords,
    factionWords: FactionWords,
): CardPhase? = when (event) {

    is GameEvent.TableSet -> CardPhase(
        title = words.phaseTitleSeating,
        lines = event.seats.map { words.seatLineTemplate.format(it.no.value, it.name) },
    )

    is GameEvent.RolesAssigned -> null

    is GameEvent.NightResolved -> CardPhase(
        // Ночь знакомства подписана: заявок в ней не бывает по определению, и пустая
        // ночь без подписи читалась бы как потерянная запись.
        title = if (event.night == 1 && config.firstNightIsIntro) {
            words.phaseTitleIntroNight
        } else {
            words.phaseTitleNightTemplate.format(event.night)
        },
        sections = buildList {
            if (event.actions.isNotEmpty()) {
                add(
                    Section(
                        words.sectionClaims,
                        // distinct: коллективный выстрел — одна заявка, сколько бы рук
                        // её ни подало. Три строки «Мафия стреляет в место 5» сказали бы
                        // о трёх выстрелах, которых не было.
                        event.actions
                            .map { claimText(it.roleId, it.abilityIndex, it.target, catalog, names, nightWords, factionWords) }
                            .distinct(),
                    ),
                )
            }
            addAll(buildSections(event.outcome, event.actions, players, catalog, names, genders, nightWords, factionWords))
        },
        gone = event.outcome.deaths.map { it.seat },
    )

    // Три события дня разбирает одна функция — та же, что показывает день на доске ночи
    // (`NightBoard`, сегмент «Голоса»). Вторая копия этих строк разошлась бы с первой молча:
    // доску ведущий читает в ту же ночь, а карточку открывает месяц спустя.
    is GameEvent.VoteResolved,
    is GameEvent.VoteSkipped,
    is GameEvent.DayEnded,
    -> voteDayPhase(event, config, names, words)

    /**
     * Фол — своя строка карточки, и это главное, зачем он записан событием.
     *
     * «За что сняли четвёртого» спрашивают вслух через месяц, и счётчик на экране на этот
     * вопрос не отвечает — он к тому времени не существует. Строка называет причину теми же
     * словами, которыми ведущий выбрал её за столом.
     *
     * Выбывание по порогу карточка **выводит из счёта**, а не ищет вторым событием: событий
     * на одно нажатие ведущего ровно одно, и порог лежит в столе этой же партии.
     */
    is GameEvent.FoulGiven -> CardPhase(
        title = if (event.reason.disqualifying) words.phaseTitleRemoval else words.phaseTitleFoul,
        lines = listOf(
            "${names.nominative(event.seat)} · " +
                words.foulReasonLabels.getValue(event.reason).replaceFirstChar(Char::lowercase),
        ),
        gone = if (players.firstOrNull { it.seat == event.seat }?.alive == false) listOf(event.seat) else emptyList(),
    )

    is GameEvent.PlayerRemoved -> CardPhase(
        title = when (event.reason) {
            RemovalReason.HOST_DECISION -> words.phaseTitleHostRemoved
            RemovalReason.LEFT_TABLE -> words.phaseTitleLeftTable
        },
        lines = listOf(names.nominative(event.seat)),
        gone = listOf(event.seat),
    )

    // Причину конца карточка не пересказывает: она стоит в шапке теми же словами,
    // что во второй строке архива. Здесь спина просто кончается.
    is GameEvent.GameFinished -> CardPhase(title = words.phaseTitleGameFinished)
}

/**
 * День партии, как он записан, — фаза карточки и она же блок сегмента «Голоса» на доске ночи.
 *
 * Читателей у дня два, и видят они его в разное время: доска — в ту же ночь, пока ошибку
 * в подсчёте ещё можно отменить, карточка — месяц спустя. Копия этих строк разошлась бы
 * с оригиналом на первой правке и разошлась бы **молча**: сверять их между собой некому,
 * их читают поодиночке и с разницей в месяц.
 *
 * `null` — событие не про день. Ночь, рассадка и конец партии сюда не приходят.
 */
internal fun voteDayPhase(event: GameEvent, config: TableConfig, names: SeatNames, words: ArchiveWords): CardPhase? =
    when (event) {

        is GameEvent.VoteResolved -> CardPhase(
            title = words.dayPhaseTitleTemplate.format(event.day),
            sections = buildList {
                add(
                    Section(
                        words.sectionVoting,
                        roundLines(event.rounds, names, words) + raiseAllLines(event.raiseAllAnswer, words),
                    ),
                )
                add(
                    Section(
                        words.sectionDayOutcome,
                        if (event.eliminated.isEmpty()) {
                            listOf(words.nobodyEliminated)
                        } else {
                            // «Увели», а не «Изгнан 6 — Лена»: имя вместо номера
                            // ([[how-the-words-are-chosen#A name stands where a seat number would]]), и глагол
                            // тот же, что в соседней строке «Никого не увели», — а заодно без рода,
                            // которого строка не знает.
                            //
                            // У места, названного прозвищем, второй формы нет, и строка переходит
                            // на перечисление: «Увели: Шум». Двоеточие обещает перечисление —
                            // и после него стоит именно оно, в именительном падеже.
                            event.eliminated.map { seat ->
                                val nominative = names.nominative(seat)
                                names.accusative(seat)
                                    ?.let { words.eliminatedTemplate.format(nominative, it) }
                                    ?: words.eliminatedNominalTemplate.format(nominative)
                            }
                        },
                    ),
                )
            },
            gone = event.eliminated,
        )

        /**
         * Отказ города — не голосование с пустым исходом, и в карточке он выглядит иначе:
         * ради этого различия и заведено отдельное событие. Круги, сыгранные до отказа,
         * остаются на месте — они были.
         */
        is GameEvent.VoteSkipped -> CardPhase(
            title = words.dayPhaseTitleTemplate.format(event.day),
            sections = buildList {
                if (event.rounds.isNotEmpty()) {
                    add(Section(words.sectionVoting, roundLines(event.rounds, names, words)))
                }
                add(
                    Section(
                        words.cityRefusedVote,
                        listOf(words.refusalVotesTemplate.format(votesText(event.votesFor, words))),
                    ),
                )
            },
        )

        is GameEvent.DayEnded -> CardPhase(
            title = words.dayPhaseTitleTemplate.format(event.day),
            lines = listOf(
                if (event.day == 1 && config.firstDayNoVote) {
                    words.firstDayNoVoteNote
                } else {
                    words.noVoteNote
                },
            ),
        )

        else -> null
    }

/**
 * Круги голосования как они шли. В первом круге `candidates` пуст — так движок записывает
 * «выставлены все», — и порядок тогда берётся по номерам мест, за которые голосовали.
 * Кандидат без единого голоса печатается нулём: он стоял, и это часть расклада.
 */
private fun roundLines(rounds: List<VoteRound>, names: SeatNames, words: ArchiveWords): List<String> =
    rounds.mapIndexed { index, round ->
        val standing = round.candidates.ifEmpty { round.votes.keys.sortedBy { it.value } }
        val counts = standing.joinToString(", ") { seat ->
            words.seatVotesTemplate.format(names.nominative(seat), votesText(round.votes[seat] ?: 0, words))
        }
        words.roundTemplate.format(index + 1, counts.ifEmpty { words.noHandsRaised })
    }

/** Ответ города на «поднимать всех» — только если до вопроса дошло. */
private fun raiseAllLines(answer: Boolean?, words: ArchiveWords): List<String> = when (answer) {
    null -> emptyList()
    true -> listOf(words.raisedAll)
    false -> listOf(words.didNotRaiseAll)
}
