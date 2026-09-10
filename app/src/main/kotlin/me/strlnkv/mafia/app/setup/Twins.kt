package me.strlnkv.mafia.app.setup

/**
 * **За столом двух одинаковых имён не бывает.**
 *
 * Клуб различает тёзок фамилией, а за столом человека зовут коротким именем — и двое Никит
 * на соседних местах звались «Никита» оба. Ведущий произносит это вслух: «Никита, твоя
 * минута», — и минута уходит не тому. Прозвище на партию для этого и заведено, но требовать
 * его с ведущего там, где приложение может ответить само, значит просить работу за то,
 * что оно знает.
 *
 * Правило в два шага и ровно в этом порядке:
 *
 * 1. **Фамилия, и не вся, а сколько нужно.** Совпали имена — к каждому дописывается
 *    кратчайшее начало фамилии, которое разводит именно эту пару: «Никита К.» и «Никита В.»,
 *    а на Кожине с Кругловым — «Никита Ко.» и «Никита Кр.». Длиннее нужного не берётся:
 *    имя произносят вслух, и лишняя буква в нём — лишний слог.
 * 2. **Если фамилия не разводит — не разводит ничто, и это вопрос к ведущему.** Полные
 *    тёзки, гости без карточек, двое с одним прозвищем: приложение молчать не может и
 *    выдумать не вправе, поэтому рассадка дальше не идёт, пока ведущий не даст прозвище
 *    ([unresolvedTwins]).
 *
 * Прозвище участвует в правиле наравне с именем: за столом зовут им (`Seat.spokenName`),
 * и два «Шума» — та же беда, что два Никиты.
 */
fun tableMarks(slots: List<SeatSlot>): List<String> {
    val spoken = slots.map { it.spokenName }
    return slots.mapIndexed { index, slot ->
        val name = spoken[index]
        if (name.isBlank()) return@mapIndexed ""
        val twins = slots.indices.filter { it != index && spoken[it] == name }
        if (twins.isEmpty()) return@mapIndexed ""

        // Прозвище правилу не подчиняется: его дал ведущий, и дописывать к выдуманному
        // слову чужую фамилию значило бы поправить его выбор.
        if (slot.nickname.isNotBlank()) return@mapIndexed ""

        val prefix = distinguishingPrefix(slot.surname, twins.map { slots[it].surname })
        if (prefix == null) "" else "$prefix."
    }
}

/**
 * Имена стола целиком — имя вместе с припиской. То, что ведущий читает под фишкой
 * и слышит от себя вслух.
 *
 * **Приписка отдельно от имени живёт не здесь, а в `Seat.mark`**: склонять полагается имя,
 * а «К.» остаётся «К.», и фраза, которой досталось «Никита К.» одной строкой, выдавала
 * «Никита К.а». Здесь формы уже собраны — этим списком пользуются те, кому падеж не нужен:
 * схема рассадки и заметка про тёзок.
 */
fun tableNames(slots: List<SeatSlot>): List<String> {
    val marks = tableMarks(slots)
    return slots.mapIndexed { index, slot ->
        val name = slot.spokenName
        val mark = marks[index]
        if (name.isBlank() || mark.isEmpty()) name else "$name $mark"
    }
}

/**
 * Места, которые правило развести не смогло, — по возрастанию. Пусто — за столом каждого
 * зовут своим именем, и партию можно начинать.
 */
fun unresolvedTwins(slots: List<SeatSlot>): List<Int> {
    val names = tableNames(slots)
    return slots.indices.filter { index ->
        val name = names[index]
        name.isNotBlank() && slots.indices.any { it != index && names[it] == name }
    }
}

/**
 * Кратчайшее начало [surname], которого нет ни у одной из [others]. `null` — фамилии нет
 * вовсе или она начинается так же, как чужая: тогда различать нечем.
 *
 * Пустая чужая фамилия помехой не считается: тот тёзка остаётся просто «Никитой», и первая
 * же буква моей фамилии нас разводит.
 *
 * Сравнение без регистра: «кожин» и «Кожин» — одна фамилия, написанная по-разному, и
 * приложению незачем знать, какой из двух ведущий торопился.
 */
private fun distinguishingPrefix(surname: String, others: List<String>): String? {
    val mine = surname.trim()
    if (mine.isEmpty()) return null
    val theirs = others.map { it.trim() }.filter { it.isNotEmpty() }
    for (length in 1..mine.length) {
        val prefix = mine.take(length)
        if (theirs.none { it.startsWith(prefix, ignoreCase = true) }) return prefix
    }
    return null
}

/**
 * Что сказать ведущему про неразведённых тёзок. `null` — говорить нечего.
 *
 * Имя названо, а место — нет: место ведущий найдёт по имени сам, а номер в этой фразе
 * стоял бы вместо ответа на вопрос «кому давать прозвище» — их всё равно двое.
 *
 * Просьба одна на всё сообщение, даже когда пар несколько: «дай прозвище» относится
 * к каждой из них, и повторять её по разу на пару значит удлинять строку ровно там,
 * где ведущий уже понял.
 *
 * **Task 19, Stage 3.** [quotedName] and [noteTemplate] are the two `String.format` templates
 * `R.string.setup_twins_name_quoted`/`R.string.setup_twins_note` resolve to — a plain function
 * with no `Context`, so the caller ([me.strlnkv.mafia.app.setup.SeatingScreen], itself a
 * composable) resolves them and hands them in, the same shape `ClubWords` already draws.
 */
fun twinsNote(slots: List<SeatSlot>, quotedName: String, noteTemplate: String): String? {
    val names = tableNames(slots)
    val clashing = unresolvedTwins(slots).map { names[it] }.distinct()
    if (clashing.isEmpty()) return null

    val list = clashing.joinToString(", ") { String.format(quotedName, it) }
    return String.format(noteTemplate, list)
}
