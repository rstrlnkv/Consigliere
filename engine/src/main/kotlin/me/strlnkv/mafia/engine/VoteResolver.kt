package me.strlnkv.mafia.engine

object VoteResolver {

    /**
     * Голосование пошаговое: на вход уже сыгранные круги, на выход — что делать дальше.
     *
     * Строгость направлена по назначению. Нарушение протокола вызывающим — громкая ошибка:
     * кругов бывает один или два, третьего не существует, потому что «поднимать всех» —
     * это не круг, а ответ да/нет, и его принимает `afterRaiseAll`. А кривые числа от
     * ведущего просто отбрасываются: голос за мертвеца или за место не с этого стола
     * не должен уводить из игры никого.
     */
    fun next(state: GameState, rounds: List<VoteRound>): VoteStep {
        require(rounds.size in 1..2) { "Кругов голосования бывает один или два, пришло ${rounds.size}" }

        val alive = state.alivePlayers.map { it.seat }.toSet()
        // Пустой список кандидатов означает «выставлены все» — так голосуют в первом круге.
        // В перестрелке кандидаты — только вчерашние лидеры: тап мимо них движок не уводит.
        val standing = rounds.last().candidates.toSet()
        val votes = rounds.last().votes
            .filterKeys { it in alive }
            .filterKeys { standing.isEmpty() || it in standing }
        val best = votes.values.maxOrNull() ?: 0

        // Круг, в котором не поднялась ни одна рука, никого не уводит. Иначе перестрелка
        // шла бы между теми, за кого не проголосовал ни один человек.
        if (best <= 0) return VoteStep.Decided(emptyList(), VoteEnd.NOBODY_VOTED)

        val leaders = votes.filterValues { it == best }.keys.sorted()

        if (leaders.size == 1) {
            val eliminated = unprotected(state, leaders)
            val reason = if (eliminated.isEmpty()) VoteEnd.PROTECTED else VoteEnd.ELIMINATED
            return VoteStep.Decided(eliminated, reason)
        }

        return when {
            rounds.size == 1 -> VoteStep.Runoff(leaders)
            state.config.raiseAllOnTie -> VoteStep.RaiseAll(leaders)
            else -> VoteStep.Decided(emptyList(), VoteEnd.TIE_UNRESOLVED)
        }
    }

    /**
     * Ответ города на «поднимать всех» — **итог дня целиком, а не голый список**.
     *
     * Прежняя редакция отдавала `List<SeatNo>` с доводом «это уже итог, а не вопрос „что
     * дальше“, и обещать здесь `Runoff` было бы враньём». Довод верен наполовину: `Runoff`
     * здесь и правда невозможен, но у `VoteStep` есть подтип, который не врёт, — `Decided`.
     * Пока его тут не было, **причину исхода достраивало приложение**: пустой список при
     * ответе «да» — это `PROTECTED`, при «нет» — `TIE_UNRESOLVED`. Правило игры жило
     * в модуле, который по §14 будет переписан заново при переносе на другую платформу.
     *
     * Защиту адвоката ответ города не отменяет — иначе она обходится одним равенством,
     * и тогда `PROTECTED` как раз и означает «город поднял руки, а защита удержала».
     */
    fun afterRaiseAll(state: GameState, candidates: List<SeatNo>, raiseAll: Boolean): VoteStep.Decided {
        val eliminated = if (raiseAll) unprotected(state, candidates.sorted()) else emptyList()
        val reason = when {
            eliminated.isNotEmpty() -> VoteEnd.ELIMINATED
            raiseAll -> VoteEnd.PROTECTED
            else -> VoteEnd.TIE_UNRESOLVED
        }
        return VoteStep.Decided(eliminated, reason)
    }

    /**
     * Отказ города голосовать. Порог — строго больше половины **голов**: вес мэра здесь
     * не применяется намеренно, это вопрос процедуры, а не выбор жертвы (спека §6).
     * В обычном круге тот же человек по-прежнему даёт два голоса — см. `weightOf`.
     *
     * Сравнение через умножение, а не через половину: половина нечётного стола —
     * не целое число, и любая её запись целыми требует решить, куда девать остаток.
     * Здесь решать нечего — «строго больше половины» переписано без деления.
     */
    fun skipCarries(state: GameState, votesFor: Int): Boolean =
        votesFor * 2 > state.alivePlayers.size

    /** Вес голоса: мэр голосует за двоих. Место без роли весит как обычное. */
    fun weightOf(state: GameState, catalog: RoleCatalog, seat: SeatNo): Int {
        val passive = state.player(seat).roleId?.let { catalog.role(it).passive }
        return if (passive == Passive.DOUBLE_VOTE) 2 else 1
    }

    /**
     * Потолок считается по весам, а не по головам: за столом с мэром пятеро живых
     * законно дают шесть голосов, и сравнение с числом живых ругалось бы зря.
     *
     * **Сегодня этот запрос не зовёт ни один клиент, и это записано, а не забыто.**
     * Android-пульт собирает голоса поимённо: `castVote` отказывает месту не среди живых
     * и месту, уже голосовавшему, — сумма весов поданных не превосходит суммы весов живых
     * по построению (перебор всех раскладок в `VoteControllerTest`). Строка предупреждения
     * с экрана снята вместе со слотом, который держал её высоту зря.
     *
     * Запрос остаётся здесь потому, что **движок не знает, как его клиент собирает голоса**.
     * Веб-клиент, считающий поднятые руки, снова сделает перебор голосов достижимым, и
     * тогда ответ на «не подали ли больше, чем стол несёт» должен считаться там же, где
     * веса, а не заново.
     */
    fun warnings(state: GameState, catalog: RoleCatalog, round: VoteRound): List<VoteWarning> {
        val ceiling = state.alivePlayers.sumOf { weightOf(state, catalog, it.seat) }
        return if (round.votes.values.sum() > ceiling) listOf(VoteWarning.MoreVotesThanPlayers)
        else emptyList()
    }

    private fun unprotected(state: GameState, leaders: List<SeatNo>): List<SeatNo> =
        leaders.filterNot { it in state.voteProtected }
}
