package me.strlnkv.mafia.data

import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

/**
 * 1 → 2: у игрока клуба появляются короткое имя за столом, вторая форма имени (винительный падеж)
 * и род.
 *
 * Таблица пересоздаётся, а не расширяется через `ALTER TABLE ADD COLUMN`: у добавленной колонки
 * `NOT NULL` обязан быть `DEFAULT`, и он остался бы в схеме навсегда — мигрированная база
 * перестала бы совпадать с новой.
 *
 * Чем заполняются старые записи:
 * - короткое имя — самим именем; настоящее короткое имя знает только ведущий;
 * - вторая форма — правилом по последней букве (‑а → ‑у, ‑я → ‑ю, иначе +а). Правило грубое
 *   и правится руками: «Пётр» оно превратит в «Пётра», а верно «Петра»;
 * - род — `NULL`, то есть «не спрошено». Проставить всем мужской или женский значило бы
 *   выдумать данные о людях, которых миграция в глаза не видела.
 */
internal val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `players_v2` (" +
                "`id` TEXT NOT NULL, `name` TEXT NOT NULL, `shortName` TEXT NOT NULL, " +
                "`accusative` TEXT NOT NULL, `gender` TEXT, `active` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))",
        )
        connection.execSQL(
            "INSERT INTO `players_v2` (`id`, `name`, `shortName`, `accusative`, `gender`, `active`) " +
                "SELECT `id`, `name`, `name`, " +
                "CASE " +
                "WHEN substr(`name`, -1) = 'а' THEN substr(`name`, 1, length(`name`) - 1) || 'у' " +
                "WHEN substr(`name`, -1) = 'я' THEN substr(`name`, 1, length(`name`) - 1) || 'ю' " +
                "ELSE `name` || 'а' " +
                "END, " +
                "NULL, `active` " +
                "FROM `players`",
        )
        connection.execSQL("DROP TABLE `players`")
        connection.execSQL("ALTER TABLE `players_v2` RENAME TO `players`")
    }
}

/**
 * 2 → 3: чинится вторая форма имени, испорченная правилом падежа на нерусском имени.
 *
 * Правило смотрело на последнюю букву и молча считало её кириллической. На латинском имени это
 * давало «Anna» → «Annaа»: русская «а», приписанная к латинскому слову. Нашлось приёмкой
 * на настоящем клубе владельца — во всех макетах и тестах имена были русские. Правило починено
 * (см. `club/Accusative.kt`), а записанные им раньше данные остались испорченными: вторая форма
 * берётся из карточки **готовой**, ради этого поле и заведено, — и разбор ночи произносил бы
 * «Мафия стреляет в Annaа».
 *
 * Схема здесь не меняется, меняются данные. Версия базы всё равно растёт: миграция запускается
 * по номеру версии, и без нового номера починка не доехала бы ни до одного телефона.
 *
 * **Чинится ровно испорченное.** Запись переписывается, только когда сходятся оба условия:
 * - в имени нет ни одной кириллической буквы — [nonCyrillic];
 * - вторая форма дословно равна тому, что дала бы для этого имени старая ошибочная
 *   формула — [accusativeByTheOldRule].
 *
 * Второе условие защищает ручную правку: ведущий, поставивший «Ева» второй формой к «Eve»,
 * получит своё, потому что «Ева» ≠ «Eveа». Первое защищает русские имена при любом раскладе:
 * ни «Лену» у «Лены», ни «Петра» у «Пётра», ни даже «Пётра» — грубую догадку правила — миграция
 * не тронет, потому что для кириллицы правило право и трогать там нечего.
 */
internal val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(connection: SQLiteConnection) {
        // Сначала прочитать всё, потом писать. Условие починки — сравнение с правилом,
        // а не с константой, и выразить его в `UPDATE ... WHERE` значило бы написать старую
        // ошибку второй раз, теперь на SQL: две копии одной формулы разъезжаются молча.
        val spoiled = mutableListOf<Pair<String, String>>()
        connection.prepare("SELECT `id`, `name`, `accusative` FROM `players`").use { rows ->
            while (rows.step()) {
                val id = rows.getText(0)
                val name = rows.getText(1)
                val accusative = rows.getText(2)
                if (nonCyrillic(name) && accusative == accusativeByTheOldRule(name)) spoiled += id to name
            }
        }

        connection.prepare("UPDATE `players` SET `accusative` = ? WHERE `id` = ?").use { update ->
            for ((id, name) in spoiled) {
                update.bindText(1, name)
                update.bindText(2, id)
                update.step()
                update.reset()
            }
        }
    }
}

/**
 * 3 → 4: у игрока клуба появляется фамилия.
 *
 * Таблица пересоздаётся, а не расширяется через `ALTER TABLE ADD COLUMN`, — по той же
 * причине, что и в [MIGRATION_1_2]: у добавленной колонки `NOT NULL` обязан быть `DEFAULT`,
 * и он остался бы в схеме навсегда. Мигрированная база перестала бы совпадать с новой,
 * а проверка «мигрированная неотличима от новой» — единственное, чем эта дорога держится.
 *
 * Колонку можно было бы завести и `NULL`-евой, и тогда `ALTER TABLE` хватило бы. Но тогда
 * «фамилии нет» получило бы **два разных написания** — `NULL` у старых записей и пустая
 * строка у новых, — и каждое место, которое фамилию читает, обязано было бы знать про оба.
 * Пустая строка одна, и означает она ровно то же, что означала бы `NULL`: не спрашивали.
 *
 * Чем заполняются старые записи: пустой строкой, и это не заглушка, а ответ. Фамилии
 * у заведённых до сегодня взяться неоткуда — ни из имени, ни из архива, — и вывести её
 * правилом значило бы выдумать данные о людях. Ровно так же поступила [MIGRATION_1_2]
 * с родом.
 *
 * **Правило падежа сюда не заходит.** Оно однажды уже испортило семь записей из девяти
 * (см. [MIGRATION_2_3]), и фамилия — первое, что напрашивалось бы просклонять. Вторая форма
 * имени остаётся тем, чем была: формой **имени**. Фамилию за столом не произносят вовсе.
 */
internal val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `players_v4` (" +
                "`id` TEXT NOT NULL, `name` TEXT NOT NULL, `shortName` TEXT NOT NULL, " +
                "`accusative` TEXT NOT NULL, `surname` TEXT NOT NULL, `gender` TEXT, " +
                "`active` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        )
        connection.execSQL(
            "INSERT INTO `players_v4` " +
                "(`id`, `name`, `shortName`, `accusative`, `surname`, `gender`, `active`) " +
                "SELECT `id`, `name`, `shortName`, `accusative`, '', `gender`, `active` " +
                "FROM `players`",
        )
        connection.execSQL("DROP TABLE `players`")
        connection.execSQL("ALTER TABLE `players_v4` RENAME TO `players`")
    }
}

/**
 * Старая ошибочная формула, воспроизведённая дословно: `‑а → ‑у`, `‑я → ‑ю`, иначе `+а`.
 * Ровно так её писали `club/Accusative.kt` и [MIGRATION_1_2] — обрезая пробелы и глядя только
 * на последнюю букву.
 *
 * Копия здесь намеренная, и звать сегодняшнее правило нельзя. Миграция чинит записи, сделанные
 * той формулой; правило с тех пор изменилось и изменится ещё, а миграция — прошлое и меняться
 * не может. Позови она живое правило, назавтра она чинила бы не то, что испортили.
 */
private fun accusativeByTheOldRule(name: String): String {
    val trimmed = name.trim()
    if (trimmed.isEmpty()) return trimmed

    return when (trimmed.last()) {
        'а' -> trimmed.dropLast(1) + "у"
        'я' -> trimmed.dropLast(1) + "ю"
        else -> trimmed + "а"
    }
}

/**
 * Имя без единой кириллической буквы. Смотрится основной блок Юникода `U+0400..U+04FF` — там
 * лежит и «ё», и украинская «і», и белорусская «ў»: алфавит у соседей шире русского, а падеж
 * тот же.
 *
 * Смешанное имя («Anna Петрова», «Лена-Anna») считается русским и починке не подлежит. Ошибиться
 * тут можно в две стороны, и цены у них разные. Не тронуть испорченную латиницу — ведущий
 * поправит карточку руками, ровно как он правит «Пётра». Тронуть русское имя — молча стереть
 * верную форму у человека, который ни о чём не просил, и узнать об этом вслух за столом.
 */
private fun nonCyrillic(name: String): Boolean = name.none { it in '\u0400'..'\u04FF' }
