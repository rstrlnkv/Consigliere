package me.strlnkv.mafia.engine

import kotlin.random.Random

/**
 * **Стол из всего каталога, а не из подсказки.**
 *
 * Весь перебор в этом модуле строил столы через `RosterSuggester.suggest`, и это оказалось
 * дырой в покрытии, а не удобством: подсказчик знает **восемь** ролей из двадцати одной.
 * Тринадцать не играли никогда — среди них все разовые способности (стрелок, ясновидящий,
 * шериф-стрелок), все пассивы (крёстный, тихушник, бессмертный, мэр), адвокат, судья
 * и красотка с общей целью.
 *
 * Нашлось это не рассуждением: инвариант «потраченная способность не возвращается» прошёл
 * мутацию **зелёным**, потому что в переборе не было ни одной разовой способности —
 * проверять было нечего. Пустой инвариант выглядит точно так же, как выполненный.
 *
 * Стол собирается так: обязательно хотя бы один чёрный и один нечёрный (иначе партия
 * решена до первой ночи), остальное — случайные роли каталога. Смысл не в правдоподобии
 * состава, а в том, чтобы каждая механика движка когда-нибудь оказалась за столом.
 */
object RandomRoster {

    fun of(playerCount: Int, random: Random, catalog: RoleCatalog = RoleCatalog.builtIn()): Map<RoleId, Int> {
        require(playerCount >= 4) { "минимум четыре места, запрошено $playerCount" }
        val black = catalog.all.filter { it.faction == Faction.BLACK }
        val other = catalog.all.filter { it.faction != Faction.BLACK }

        val roles = mutableListOf<Role>()
        // Чёрных примерно треть — как в подсказчике: иначе половина партий решается
        // паритетом на первой же ночи и до механик дело не доходит.
        val blackCount = (playerCount / 3).coerceAtLeast(1)
        repeat(blackCount) { roles += black.random(random) }
        repeat(playerCount - blackCount) { roles += other.random(random) }

        return roles.groupingBy { it.id }.eachCount()
    }

    /** Тот же стол, но уже разложенный по местам. */
    fun seats(playerCount: Int, random: Random): Pair<Map<RoleId, Int>, List<RoleId>> {
        val roster = of(playerCount, random)
        return roster to roster.flatMap { (id, n) -> List(n) { id } }.shuffled(random)
    }
}
