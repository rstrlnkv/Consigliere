package me.strlnkv.mafia.app.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.R
import me.strlnkv.mafia.app.common.plural

/**
 * Что приложение знает про себя — и ничего сверх того.
 *
 * Правило проекта здесь главное: **число, которого приложение не знает, выдумывать нельзя.**
 * Поэтому здесь нет ни канала обновлений, ни модулей, ни года в копирайте: у Android-сборки
 * нет ни того, ни другого, ни третьего, а год пришлось бы взять с часов телефона, то есть
 * сочинить.
 *
 * Числа выбраны так: первые два отвечают на вопрос, ради которого этот экран открывают, —
 * «какая у меня сборка», — а третье говорит, из чего эта сборка состоит.
 *
 * - **Версия** — человеческое имя сборки. Ровно то, что раньше стояло строкой в настройках.
 * - **Сборка** — её точное имя. Одно имя версии могут носить несколько сборок, и как только
 *   владелец начнёт выкладывать их по одной, версия сама по себе перестанет что-либо
 *   определять.
 * - **Роли** — каталог, которым эта копия приложения умеет играть: встроенные плюс заведённые
 *   ведущим. Единственное число здесь, которое у двух телефонов разное.
 *
 * Партий сыграно и игроков в клубе тут нет намеренно. Это числа **клуба**, а не приложения,
 * и у них есть свой экран: статистика печатает «в счёт: N партий из M» первой же строкой.
 * Экран «О приложении», повторяющий статистику вполголоса, — это второй экран статистики.
 */
data class AboutFigure(val value: String, val caption: String)

/**
 * Captions [aboutFigures] needs but has no `Context` of its own to resolve — Task 19, Stage 3:
 * resolved once by the composable caller ([aboutFigureWords]) and handed down, the same shape
 * `StatsWords`/`ArchiveWords` already draw for a plain function with no scope of its own.
 */
data class AboutFigureWords(
    val version: String,
    val build: String,
    val roleOne: String,
    val roleFew: String,
    val roleMany: String,
)

@Composable
fun aboutFigureWords(): AboutFigureWords = AboutFigureWords(
    version = stringResource(R.string.settings_about_figure_version),
    build = stringResource(R.string.settings_about_figure_build),
    roleOne = stringResource(R.string.settings_about_figure_role_one),
    roleFew = stringResource(R.string.settings_about_figure_role_few),
    roleMany = stringResource(R.string.settings_about_figure_role_many),
)

/**
 * Три числа плиты.
 *
 * [roles] — `null`, пока каталог не прочитан с диска. Значение тогда пустое, а подпись
 * и место под него остаются: так плита не переезжает, когда число приедет. Подставить сюда
 * количество встроенных ролей «пока считаем» значило бы показать ведущему число, которое
 * через кадр сменится другим.
 */
fun aboutFigures(version: String, build: Int, roles: Int?, words: AboutFigureWords): List<AboutFigure> = listOf(
    AboutFigure(version, words.version),
    AboutFigure(build.toString(), words.build),
    // Подпись склоняется по числу над ней. Неподвижная метка «ролей» была компромиссом
    // ради того, чтобы подпись не зависела от значения, — и на каталоге из двадцати одной
    // роли давала «21 ролей»: ошибку, которую видно с первого взгляда. Склонение у
    // приложения уже своё (`plural`), считать нечего.
    //
    // Пока каталог не прочитан, число пусто, а подпись остаётся родительным множественным:
    // метка держит место под значение и ни с чем не спорит.
    AboutFigure(
        roles?.toString().orEmpty(),
        roles?.let { plural(it, words.roleOne, words.roleFew, words.roleMany) } ?: words.roleMany,
    ),
)

/**
 * Встанет ли ряд из [parts] в ширину [available].
 *
 * Нужно затем, что **ширина этого ряда не задана экраном, она задана строками**: длина имени
 * версии — свойство сборки, а не макета, и системный масштаб шрифта растит все три числа
 * разом. Замер по сегодняшней версии был бы оценкой: «0.1.0» встаёт в плиту с запасом, а
 * «0.11.10-dev.35» на том же телефоне не встаёт вовсе, и обрезанная версия была бы худшим
 * из возможных ответов на вопрос «какая у меня сборка».
 *
 * Не влезло — ряд рассыпается в столбец. Резать §7 запрещает, а ужимать здесь нечего:
 * число не сокращается.
 */
fun rowFits(parts: List<Dp>, gap: Dp, padding: Dp, available: Dp): Boolean {
    if (parts.isEmpty()) return true
    val gaps = gap * (parts.size - 1)
    return parts.fold(0.dp) { sum, part -> sum + part } + gaps + padding * 2 <= available
}

/** Размеры плиты «О приложении». Живут рядом с замером, потому что замер их и складывает. */
object AboutPlate {
    /** Поле внутри рамки. */
    val PAD: Dp = 16.dp

    /** Воздух между соседями в ряду. Волосяных линий между числами нет: хватает воздуха. */
    val GAP: Dp = 16.dp

    /** Скругление рамки — то же, что у полей формы роли. */
    val RADIUS: Dp = 12.dp
}
