package me.strlnkv.mafia.app.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.R
import me.strlnkv.mafia.app.common.countingResources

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
    /** "role"/"roles" — the caption agrees with the numeral in the plate's own value cell,
     * carrying no digit of its own. Read a category at a time from a `<plurals>` resource
     * ([android.content.res.Resources.getQuantityString]), so the device's own plural rule
     * picks the form. */
    val roleWord: (Int) -> String,
)

@Composable
fun aboutFigureWords(): AboutFigureWords {
    // Resources.getQuantityString needs a Context the plain aboutFigures() does not have;
    // grabbed once here and closed over, the same shape archive/ArchiveWords.kt's
    // archiveWords() already draws (Task 19, Stage 4, part B).
    // `countingResources()`, not `LocalContext.current.resources`: `getQuantityText` picks
    // the `<item quantity="…">` by the configuration's own locale, which on a phone matching
    // neither pack is a language none of these words is written in (common/ResourceLanguage.kt).
    val resources = countingResources()
    return AboutFigureWords(
        version = stringResource(R.string.settings_about_figure_version),
        build = stringResource(R.string.settings_about_figure_build),
        roleWord = { n -> resources.getQuantityString(R.plurals.settings_about_figure_role, n) },
    )
}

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
    // The caption agrees with the number above it. A fixed label was a compromise to keep the
    // caption independent of the value — and on a catalogue of twenty-one roles it read the
    // Russian genitive-plural form beside a number that wants the nominative singular, a
    // mistake visible at a glance. The app's own agreement rule (`words.roleWord`) already
    // covers this — nothing left to compute here.
    //
    // While the catalogue is still unread, the value is empty and the caption stays in its
    // genitive-plural (Russian "many") form: the label holds the value's place and disagrees
    // with nothing. UNKNOWN_ROLE_COUNT picks that same category deliberately — no real count
    // names it, this one is only ever read for its plural bucket.
    AboutFigure(
        roles?.toString().orEmpty(),
        words.roleWord(roles ?: UNKNOWN_ROLE_COUNT),
    ),
)

/** Russian: `i % 10 == 0` reads the genitive-plural "many" category; English: reads "other" —
 * the bucket [aboutFigures] shows while [roles] is still unread, chosen for its category and
 * never displayed as a count itself. */
private const val UNKNOWN_ROLE_COUNT = 0

/**
 * Встанет ли ряд из [parts] в ширину [available].
 *
 * Нужно затем, что **ширина этого ряда не задана экраном, она задана строками**: длина имени
 * версии — свойство сборки, а не макета, и системный масштаб шрифта растит все три числа
 * разом. Замер по сегодняшней версии был бы оценкой: «0.1.0» встаёт в плиту с запасом, а
 * «0.11.10-dev.35» на том же телефоне не встаёт вовсе, и обрезанная версия была бы худшим
 * из возможных ответов на вопрос «какая у меня сборка».
 *
 * Не влезло — ряд рассыпается в столбец. Резать запрещено ([[the-game-screens-on-any-phone#Nothing is clipped in silence]]), а ужимать здесь нечего:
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
