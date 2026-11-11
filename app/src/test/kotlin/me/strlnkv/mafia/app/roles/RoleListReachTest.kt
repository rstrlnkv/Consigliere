package me.strlnkv.mafia.app.roles

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.test.assertEquals
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.Role
import me.strlnkv.mafia.engine.RoleCatalog

/**
 * **Действие библиотеки ролей стоит внизу экрана, а не под заголовком.**
 *
 * Владелец сказал это словами: «постарайся все кнопки и органы управления переносить
 * в нижнюю часть; например кнопка добавить игрока у нас внизу, а кнопка завести роль
 * у нас вверху». Довод не про вкус: телефон держат одной рукой, низ экрана достаётся
 * большим пальцем, верх приходится доставать перехватом.
 *
 * Правило — про **действия**, а не про всё, что нажимается. «Править» / «Готово» в шапке
 * остаётся наверху и проверяется здесь именно на это: он не действие, а переключатель вида,
 * и власть его кончается на всём списке — значит стоять ему у заголовка списка (то же
 * правило, что у переключателя формы на рассадке).
 *
 * Проверяется исходный текст: разница между кнопкой под заголовком и кнопкой под списком
 * живёт в порядке двух вызовов, и на скриншоте телефона, где библиотека влезла целиком,
 * её не видно вовсе.
 */
class RoleListReachTest {

    /**
     * **Действие стоит в нижнем углу и не в потоке списка.**
     *
     * Прежде это была полноширинная кнопка под списком, и проверка сравнивала порядок двух
     * вызовов. Теперь это плавающая кнопка — приём всех экранов-списков (решение владельца,
     * `ButtonRegistryTest`), — и порядок в теле уже ничего не значит: она выровнена
     * по `BottomEnd` поверх списка. Проверяется поэтому выравнивание, а не позиция в тексте.
     *
     * Довод про досягаемость от смены приёма не изменился ни на dp: обе кнопки живут
     * в нижней трети, докуда большой палец достаёт не перехватывая телефон.
     */
    @Test
    fun `«Завести роль» стоит в нижнем углу, а не под заголовком`() {
        val body = screenBody()
        val fab = body.indexOf("MafiaFab(")

        assertTrue(fab >= 0, "в RoleListScreen пропала кнопка «Завести роль»")
        // Task 19, Stage 3: the caption moved to a resource (`roles_create_action`) — the
        // source assertion follows the call to `words.createAction` rather than a literal
        // that no longer lives in this file (a Kotlin-literal check loses its
        // subject silently when the literal moves).
        assertTrue(
            "label = words.createAction" in body,
            "плавающая кнопка ролей потеряла подпись — для TalkBack она станет безымянной",
        )
        assertTrue(
            ".align(Alignment.BottomEnd)" in body,
            "действие уехало из нижнего угла: до верха экрана одной рукой не дотянуться",
        )
        // Кнопка, в отличие от списка, под полосу не уходит: нажимать её пришлось бы
        // сквозь системный жест.
        assertTrue(
            ".windowInsetsPadding(WindowInsets.navigationBars)" in body,
            "кнопка ушла под полосу навигации — по ней нельзя попасть, не задев жест",
        )
    }

    /**
     * **Под кнопкой зарезервировано место.** Плавающая кнопка стоит поверх списка, и без
     * запаса снизу последняя строка библиотеки оказывается под ней навсегда: прокрутить
     * дальше нечего. Видно это только на списке, доросшем до прокрутки, — то есть там же,
     * где раньше кнопку выталкивало за край.
     */
    @Test
    fun `под плавающей кнопкой оставлено место списку`() {
        val body = screenBody()
        assertTrue(
            "MafiaFabSize.SIDE + MafiaFabSize.INSET" in body,
            "запас под кнопкой считается не её размером — последняя строка уедет под неё",
        )
    }

    /**
     * **Список держит `weight(1f)`.** Пока действие стояло полноширинной кнопкой под ним,
     * без этого кнопку выталкивало за нижний край ровно на той библиотеке, что доросла
     * до прокрутки. С плавающей кнопкой выталкивать больше нечего, но `weight` остаётся
     * нужен: без него список берёт высоту по содержимому и перестаёт прокручиваться.
     */
    @Test
    fun `список занимает всю высоту под шапкой`() {
        val body = screenBody()
        // Список забирает остаток высоты и **уходит под полосу навигации** ([[the-system-bars#A list runs under the gesture indicator and stops above three buttons]]): высота
        // полосы отдана ему внутрь, `contentPadding`. Снаружи она обрезала бы прокрутку
        // так же, как отступ окна, и полоса читалась бы сплошным фоном.
        assertTrue(
            "modifier = Modifier.weight(1f)" in body && "LazyColumn(" in body,
            "список перестал забирать остаток высоты:\n$body",
        )
        assertTrue(
            "bottom.underBar" in body,
            "список снова упирается в полосу навигации вместо того, чтобы уходить под неё",
        )
        // Поле экрана снизу тоже внутри списка: положенное снаружи, оно обрезало бы
        // прокрутку ровно так же, как отступ окна.
        assertTrue(
            "padding(start = 24.dp, end = 24.dp, top = 24.dp)" in body,
            "поле экрана вернулось на низ — под списком снова встанет полоса пустого фона",
        )
        // Два режима навигации разводятся вставкой, а не догадкой: под кнопки содержимое
        // не заходит, под жестовый индикатор — заходит ([[the-system-bars#A list runs under the gesture indicator and stops above three buttons]]).
        // Расчёт вставок один на приложение (`common/MafiaWindow.bottomInsets`): повторённый
        // в каждом из семи экранов, он разошёлся бы молча.
        assertTrue(
            "bottomInsets()" in body && "bottom.outer" in body,
            "экран перестал различать жесты и кнопки: строки лягут под кнопки навигации",
        )
    }

    /**
     * Переключатель вида вниз **не уезжает**, и это не исключение из правила владельца,
     * а его граница: правило про действия. «Править» ничего не делает с ролями — он меняет
     * вид всего списка, и стоит там, где власть его кончается, у заголовка.
     */
    @Test
    fun `переключатель вида остаётся в шапке, у заголовка списка`() {
        val body = screenBody()
        // Task 19, Stage 3: the title moved to a resource (`roles_title`) — followed here by
        // the call to `words.title` rather than the literal that used to name it.
        val title = body.indexOf("text = words.title")
        val mode = body.indexOf("ListModeButton(")
        val list = body.indexOf("LazyColumn(")

        assertTrue(title >= 0 && mode >= 0 && list >= 0, "шапка библиотеки разобрана не целиком")
        assertTrue(
            mode > title && mode < list,
            "«Править» — переключатель вида, а не действие: он стоит у заголовка, " +
                "власть которого кончается на всём списке",
        )
    }

    /** Тело `RoleListScreen` — от объявления до парной закрывающей скобки. */
    private fun screenBody(): String {
        val source = sourceFile().readText()
        val start = source.indexOf("fun RoleListScreen(")
        require(start >= 0) { "в RoleListScreen.kt нет функции RoleListScreen" }
        val open = source.indexOf('{', source.indexOf("modifier: Modifier = Modifier,", start))
        var depth = 0
        var i = open
        while (i < source.length) {
            when (source[i]) {
                '{' -> depth++
                '}' -> if (--depth == 0) return source.substring(open, i + 1)
            }
            i++
        }
        error("не найден конец функции RoleListScreen")
    }

    private fun sourceFile(): File =
        File(sourceRoot, "me/strlnkv/mafia/app/roles/RoleListScreen.kt").also {
            assertTrue(it.isFile, "не найден ${it.path} — проверка смотрит в пустоту")
        }

    private val sourceRoot: File = AppSourceTree.root(SOURCE_PATH)

    private companion object {
        const val SOURCE_PATH = "app/src/main/kotlin"
    }

    /**
     * **Удаление своей роли спрашивает, как в клубе и архиве.**
     *
     * До сих пор знак «−» стирал роль сразу: три списка приложения, одно необратимое
     * действие и три разных ответа. Их сводит к диалогу одного вида [[what-computes-what#The role catalogue]].
     */
    @Test
    fun `удаление своей роли спрашивает`() {
        val экран = AppSourceTree
            .file("app/src/main/kotlin/me/strlnkv/mafia/app/roles/RoleListScreen.kt")
            .readText()

        assertTrue("AlertDialog(" in экран, "удаление роли снова стирает без вопроса")
        assertTrue("onDelete = { deleting = role }" in экран, "знак «−» снова зовёт удаление напрямую")
        // Task 19, Stage 3: the warning moved to a resource (`roles_delete_dialog_warning`) —
        // the source assertion follows `words.deleteDialogWarning` instead of the literal that
        // used to carry the words, and the resource itself still says the main thing.
        assertTrue(
            "text = words.deleteDialogWarning" in экран,
            "the delete dialog lost its warning",
        )
        assertTrue(
            "Сыгранные партии её сохранят" in AppSourceTree.russianString("roles_delete_dialog_warning"),
            "диалог перестал говорить главное: история не переписывается",
        )
    }

    /**
     * **Библиотека идёт по фракциям, а не по порядку пробуждения.**
     *
     * Каталог отдаёт роли в порядке ночи, и список шёл вперемешку: чёрная, красная,
     * две чёрных. Читают библиотеку, чтобы найти роль, а ищут по стороне — так же, как
     * собирают стол, где роли и стоят группами.
     */
    @Test
    fun `встроенные роли идут по фракциям`() {
        val экран = AppSourceTree
            .file("app/src/main/kotlin/me/strlnkv/mafia/app/roles/RoleListScreen.kt")
            .readText()

        assertTrue("Faction.entries.indexOf(it.faction)" in экран, "порядок ролей снова не по фракциям")
        assertTrue("thenBy { it.wakeOrder }" in экран, "внутри фракции потерялась очередь ночи")

        // Порядок проверяется и на самом каталоге: сортировка обязана давать группы,
        // а не чередование — иначе довод за неё держится на чтении кода, а не на данных.
        val order = RoleCatalog.builtIn().all.filter { it.builtIn }
            .sortedWith(compareBy<Role> { Faction.entries.indexOf(it.faction) }.thenBy { it.wakeOrder })
            .map { it.faction }
        assertEquals(order.distinct().size, order.zipWithNext().count { it.first != it.second } + 1,
            "фракции в списке чередуются: $order")
    }

}