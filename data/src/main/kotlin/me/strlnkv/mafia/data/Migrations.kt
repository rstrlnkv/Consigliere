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
