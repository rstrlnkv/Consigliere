package me.strlnkv.mafia.app.common

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.club.clubCardDeletable
import me.strlnkv.mafia.app.club.clubRowSign
import me.strlnkv.mafia.app.club.guestRowSign
import me.strlnkv.mafia.app.roles.RoleDraft
import me.strlnkv.mafia.app.roles.RolesUiState
import me.strlnkv.mafia.app.roles.roleCardCopyable
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.roles.roleListEditable
import me.strlnkv.mafia.app.roles.roleRowSigns
import me.strlnkv.mafia.data.ClubPlayer
import me.strlnkv.mafia.engine.BuiltInRoles

/**
 * Утверждение одно: **строка списка не носит управления, пока его не позвали.**
 *
 * Списки разведены не по типу экрана, а по тому, читают их или правят. Клуб и библиотеку
 * ролей читают чаще, чем правят: спокойный вид показывает только данные, «Править» в шапке
 * достаёт знак в каждую строку. Состав стола и рассадка держат управление всегда — там оно
 * и есть содержание, и проверять там нечего.
 *
 * **У правила есть граница, и проходит она не по экрану, а по тому, зачем список открыли.**
 * Секция «Играли гостями сегодня» стоит в том же клубе и знак держит всегда: строк в ней
 * две-три, живёт она один вечер, и показывают её ровно затем, чтобы по ней нажать. Спрятать
 * её единственное действие за «Править» значило бы завести секцию, чьё назначение по
 * умолчанию невидимо.
 *
 * Вторая половина утверждения — про высоту: **список не имеет права поехать под пальцем**
 * оттого, что ведущий позвал управление. Держится это не аккуратностью вёрстки, а двумя
 * числами: пол строки не ниже цели касания знака, а тексты строки стоят в одну строку каждый
 * (за второе отвечает `ListRowTest`).
 */
class ListModeTest {

    private val active = ClubPlayer(id = "1", name = "Глеб", active = true)
    private val retired = ClubPlayer(id = "2", name = "Лена", active = false)

    // Task 19, Stage 3: words read from values-ru/ by key — the same shape
    // ClubRecordTest already draws, never a second, hand-typed copy of the words.
    private val doneLabel = AppSourceTree.russianString("common_list_mode_done")
    private val editLabel = AppSourceTree.russianString("common_list_mode_edit")

    private fun ListRow.modeLabel(editing: Boolean) = modeLabel(editing, doneLabel, editLabel)

    // ── Управление приходит по зову ──────────────────────────────────────────────

    @Test
    fun `спокойный вид показывает только данные`() {
        assertEquals(null, clubRowSign(active, editing = false), "в клубе появился знак без зова")
        assertEquals(null, clubRowSign(retired, editing = false), "у отставленного появился знак без зова")
        assertEquals(
            emptyList(),
            roleRowSigns(editing = false, deletable = true),
            "в библиотеке ролей появился знак без зова",
        )
        assertEquals(emptyList(), roleRowSigns(editing = false, deletable = false))
    }

    @Test
    fun `«Править» достаёт управление в каждую строку`() {
        assertEquals(RowSign.REMOVE, clubRowSign(active, editing = true))
        assertEquals(RowSign.ADD, clubRowSign(retired, editing = true))
        assertEquals(listOf(RowSign.REMOVE), roleRowSigns(editing = true, deletable = true))
    }

    /**
     * **Удаление игрока не завело третьего знака.** Набор закрыт и состоит из двух: «+»
     * прибавляет строку в список, «−» убирает. Третий знак пришлось бы заучивать, а промах
     * пальцем по нему стоил бы человека вместе с его статистикой.
     */
    // ── Вход показывается, выход называется ──────────────────────────────────────

    /**
     * В покое переключатель — карандаш, в правке — слово. Разведены они не для красоты:
     * войти в правку ведущий может наугад и без потерь, а **выйти обязан найти наверняка**,
     * и слово находится быстрее силуэта.
     */
    @Test
    fun `в покое карандаш, в правке слово`() {
        assertTrue(ListRow.modeShowsGlyph(editing = false), "в покое переключатель не карандаш")
        assertFalse(ListRow.modeShowsGlyph(editing = true), "в правке переключатель не слово")
    }

    /**
     * Подпись для TalkBack есть в обоих видах: знак экономит место на экране,
     * а не смысл ([[signs-and-glyphs#Words name an action and a sign repeats it]]).
     */
    @Test
    fun `подпись есть в обоих видах`() {
        assertEquals("Править", ListRow.modeLabel(editing = false))
        assertEquals("Готово", ListRow.modeLabel(editing = true))
    }

    /**
     * **Набор знаков закрыт, и третий в нём — по решению владельца.**
     *
     * «+» и «−» меняют список: прибавляют строку или убирают. «i» не меняет ничего,
     * и потому он единственный, кому позволено стоять в спокойном виде: правило
     * ([[signs-and-glyphs#Words name an action and a sign repeats it]]) гонит из спокойной строки **управление**, а не справку.
     *
     * Четвёртому знаку места нет. Проверка держит набор списком, а не размером: список
     * ловит и подмену — знак, переименованный из «+» в «↑», прошёл бы счёт по длине.
     */
    @Test
    fun `набор знаков остался закрытым`() {
        assertEquals(
            listOf(RowSign.ADD, RowSign.REMOVE, RowSign.INFO),
            RowSign.entries.toList(),
            "в строке списка завёлся ещё один знак — набор знаков закрыт ([[signs-and-glyphs#Words name an action and a sign repeats it]])",
        )
    }

    /**
     * Удаление живёт в карточке и **только в режиме правки**. Правило ([[signs-and-glyphs#Words name an action and a sign repeats it]])
     * проведено по тому, зачем список открыли: строку в спокойном виде трогают, чтобы посмотреть, и кнопка,
     * стирающая человека, в открытой посмотреть карточке — то же нарушение, что знак
     * в спокойной строке, только этажом ниже.
     */
    @Test
    fun `удаление приходит вместе с правкой, а не с карточкой`() {
        assertFalse(clubCardDeletable(editing = false), "в спокойном виде клуба нашлось удаление")
        assertTrue(clubCardDeletable(editing = true), "«Править» до удаления не дотянулся")
    }

    /**
     * Отставка и удаление — **два действия, а не одно с разной силой**. Знак в строке остался
     * отставкой: он говорит про список, обратим и потому не спрашивает подтверждения.
     */
    @Test
    fun `знак в строке клуба остался отставкой`() {
        assertEquals(RowSign.REMOVE, clubRowSign(active, editing = true), "знак отставки подменили удалением")
        assertEquals(RowSign.ADD, clubRowSign(retired, editing = true), "возврат из отставки пропал")
    }

    /**
     * Копия роли живёт в её карточке, а не в строке списка.
     *
     * «+» на строке говорит «прибавить строку в этот список», но в библиотеке ролей его
     * читают и как «добавить роль за стол», а в правке он вырастает в колонку из двадцати
     * одинаковых знаков. Действие называют один раз — там, где роль уже открыта.
     */
    @Test
    fun `строка роли не носит «+» ни в каком виде`() {
        listOf(true, false).forEach { editing ->
            listOf(true, false).forEach { deletable ->
                assertTrue(
                    RowSign.ADD !in roleRowSigns(editing, deletable),
                    "копия вернулась в строку при editing=$editing, deletable=$deletable",
                )
            }
        }
    }

    /**
     * Переключатель вида — такая же кнопка, как «Вернуть исходную» у нетронутой встроенной
     * роли, и врёт он так же, если ничего не достаёт. Правило записано в этом же экране
     * этажом ниже: кнопка, ничего не делающая, врёт о состоянии. Здесь она врала бы
     * о состоянии всего списка.
     *
     * **Скрытие правило не отменило, а насытило.** Пока встроенную роль нельзя было ни
     * удалить, ни спрятать, в свежем приложении правке было нечего доставать, и кнопка
     * не рисовалась. Теперь достаёт: любая встроенная роль прячется от состава стола,
     * и клубу, играющему без ясновидящего, заводить ради этого свою роль не нужно.
     *
     * Найдено приёмкой на телефоне: скрытие завели, а войти в правку в свежем приложении
     * оказалось нечем — единственный вход в него был закрыт этой самой проверкой.
     */
    @Test
    fun `«Править» в библиотеке ролей появляется, только когда есть что править`() {
        assertFalse(
            roleListEditable(RolesUiState()),
            "непрочитанная библиотека — правке нечего доставать",
        )
        assertTrue(
            roleListEditable(RolesUiState(builtIn = listOf(RoleDraft().toRole()))),
            "встроенную роль можно спрятать — режим правки осмыслен и в свежем приложении",
        )
        assertTrue(
            roleListEditable(RolesUiState(custom = listOf(RoleDraft().toRole()))),
            "своя роль получает «−» — режим правки осмыслен",
        )
        assertTrue(
            roleListEditable(RolesUiState(overridden = setOf(BuiltInRoles.SHERIFF))),
            "изменённая встроенная получает «Вернуть исходную» — режим правки осмыслен",
        )
    }

    /**
     * Оборотная сторона того же правила: раз копии нет в строке, она обязана быть в карточке,
     * и ровно у той роли, которую есть с чего копировать. У новой роли и у самой копии
     * оригинала на диске ещё нет.
     */
    @Test
    fun `копия предлагается только у сохранённой роли`() {
        assertTrue(
            roleCardCopyable(RoleDraft(editing = BuiltInRoles.SHERIFF)),
            "у открытой сохранённой роли нечего копировать",
        )
        assertFalse(roleCardCopyable(RoleDraft()), "новой роли предложили копию себя")
    }

    /**
     * Список, который показывают ради одного нажатия, — другой случай, и знак в нём стоит
     * в обоих видах. «Править» над клубом до этой секции не дотягивается: он про клуб,
     * а не про экран.
     */
    @Test
    fun `секция гостей держит знак в обоих видах списка`() {
        listOf(true, false).forEach { editing ->
            assertEquals(
                RowSign.ADD,
                guestRowSign(clubEditing = editing),
                "секцию гостей показывают затем, чтобы по ней нажать — при editing=$editing знак пропал",
            )
        }
    }

    /**
     * Встроенную роль удалить нельзя ([[what-computes-what#The role catalogue]]). Обещание держится раскладом строки,
     * а не отказом после нажатия, — и ни один вид списка его не отменяет.
     */
    @Test
    fun `встроенной роли знак «−» не достаётся ни в каком виде`() {
        listOf(true, false).forEach { editing ->
            assertTrue(
                RowSign.REMOVE !in roleRowSigns(editing, deletable = false),
                "встроенной роли достался знак удаления при editing=$editing",
            )
        }
    }

    /**
     * Подпись переключателя называет вид, **в который он ведёт**. «Готово», а не «Отмена»:
     * правка в списке применяется сразу, и выход из вида ничего не отменяет.
     */
    @Test
    fun `подпись переключателя называет вид, в который он ведёт`() {
        assertEquals("Править", ListRow.modeLabel(editing = false))
        assertEquals("Готово", ListRow.modeLabel(editing = true))
    }

    // ── Высота строки от вида не зависит ─────────────────────────────────────────

    /**
     * Замерщик тот же, что у закреплённых слотов игровых экранов: числа не нужны, нужно
     * поведение — ряд растёт вместе с системным масштабом. Строка списка занимает два ряда:
     * `body` 24 и `micro` 14, и оба стоят в одну строку.
     */
    private fun textHeight(scale: Float): Dp =
        FakeTextLayout(ROW_WIDTH, scale, rowHeight = 24.dp).height(SHORT) +
            FakeTextLayout(ROW_WIDTH, scale, rowHeight = 14.dp).height(SHORT)

    @Test
    fun `знак в строке не меняет её высоту`() {
        val offenders = SCALES.mapNotNull { scale ->
            val text = textHeight(scale)
            val calm = ListRow.height(text, sign = false)
            val editing = ListRow.height(text, sign = true)
            if (calm == editing) null else "масштаб $scale: спокойный $calm, правка $editing"
        }

        assertEquals(
            emptyList(),
            offenders,
            "список поедет под пальцем ведущего в тот момент, когда он нажмёт «Править»: $offenders",
        )
    }

    /**
     * **Канарейка.** Утверждение выше держится ровно на одном: пол строки не ниже цели
     * касания знака. Стоит полу опуститься — и появление знака начинает двигать строку.
     * Тест обязан это увидеть, иначе он проверяет не правило, а два случайно совпавших числа.
     */
    @Test
    fun `опущенный пол строки ломает равенство высот`() {
        val lowFloor = ListRow.SLOT - 8.dp
        fun height(text: Dp, sign: Boolean): Dp = maxOf(lowFloor, text, if (sign) ListRow.SLOT else 0.dp)

        val moved = SCALES.filter { scale ->
            val text = textHeight(scale)
            height(text, sign = false) != height(text, sign = true)
        }

        assertTrue(
            moved.isNotEmpty(),
            "с полом ниже цели касания высоты обязаны разойтись хотя бы на одном масштабе — " +
                "проверка выше ничего не проверяет",
        )
        assertTrue(
            ListRow.FLOOR >= ListRow.SLOT,
            "пол строки ${ListRow.FLOOR} ниже цели касания ${ListRow.SLOT} — знак начнёт двигать строку",
        )
    }

    private companion object {
        /** Ширина контента на нарисованных 360 dp: поля 24 с каждой стороны. */
        val ROW_WIDTH = 360.dp - 48.dp

        /** Те же масштабы, что в приёмке спеки ([[2026-08-30-visual-system]]), плюс двойной — предел системы. */
        val SCALES = listOf(1f, 1.15f, 1.3f, 1.5f, 2f)

        /** Короткое слово: строка списка не переносится, и мерить надо ровно один ряд. */
        const val SHORT = "Аня"
    }

    /**
     * **Слово берёт себе ширину, а высоту оставляет слоту.**
     *
     * Закреплённые 48 dp ломали «Готово» на две строки — «Готов» и «о». Это то же, против
     * чего написан [[the-game-screens-on-any-phone#Nothing is clipped in silence]], только переносом вместо обрезки: подпись перестаёт читаться как
     * подпись, а шапка вырастает вдвое и двигает список под ней.
     *
     * Найдено приёмкой на телефоне: юнит-тесту разницы между `size` и `height` не видно
     * ни в одном числе — она видна только в кадре. Проверка поэтому стоит на программном
     * тексте, как и все проверки этого рода в проекте.
     */
    @Test
    fun `слово переключателя не зажато в ширину слота`() {
        val знак = AppSourceTree
            .file("app/src/main/kotlin/me/strlnkv/mafia/app/common/RowSign.kt")
            .readText()
        val кнопка = знак.substringAfter("fun ListModeButton(").substringBefore("\n}")

        assertTrue("Text(" in кнопка, "не нашлась кнопка вида — проверка смотрит в пустоту")
        assertTrue(".size(ListRow.SLOT)" !in кнопка, "слот снова зажат в квадрат, и слово переносится")
        assertTrue(".height(ListRow.SLOT)" in кнопка, "высота слота перестала держаться")
        assertTrue(".widthIn(min = ListRow.SLOT)" in кнопка, "знак перестал держать цель касания в ширину")
    }

}