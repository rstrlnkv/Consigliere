package me.strlnkv.mafia.app.roles

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.engine.Role
import me.strlnkv.mafia.engine.RoleCatalog

/**
 * Пустой блок своих ролей отвечает словами, а не пропадает.
 *
 * До сих пор его не было вовсе: заголовок «Твои роли» не печатался, и библиотека свежего
 * приложения начиналась со «Встроенных» — то есть на вопрос «а свои я вообще могу?» экран
 * не отвечал ничего. У клуба, статистики и архива пустые состояния нарисованы; это то же
 * самое место, и язык у него тот же.
 *
 * Проверяется здесь и **когда** заметка стоит, и **что** в ней сказано: пустое состояние,
 * появившееся на первом кадре, врёт ровно так же, как неверные слова.
 */
class RoleLibraryNoteTest {

    // Task 19, Stage 3: the note's text moved to a resource; the expected value comes from
    // `values-ru/strings.xml` by key rather than a second, hand-typed copy (the former
    // `emptyCustomNote` constant is gone with it).
    private val emptyCustomNote = AppSourceTree.russianString("roles_empty_custom_note")

    private val builtIn = RoleCatalog.builtIn().all

    private fun state(custom: List<Role> = emptyList(), read: Boolean = true) =
        RolesUiState(custom = custom, builtIn = if (read) builtIn else emptyList())

    // ── Когда заметка стоит ──────────────────────────────────────────────────────

    @Test
    fun `в свежем приложении на месте своих ролей стоит заметка`() {
        assertTrue(roleListCustomEmpty(state()), "блок «Твои роли» снова исчез без замены")
    }

    @Test
    fun `у заведённой роли заметка уступает списку`() {
        assertFalse(roleListCustomEmpty(state(custom = listOf(builtIn.first()))))
    }

    /**
     * Библиотека, которую ещё не прочитали, выглядит как библиотека без своих ролей — а
     * отвечать на это надо молчанием. Встроенных два десятка, и пустой их список значит
     * ровно одно: список не пришёл.
     */
    @Test
    fun `непрочитанная библиотека молчит, а не сообщает о пустоте`() {
        assertFalse(
            roleListCustomEmpty(state(read = false)),
            "заметка мигнула бы на первом кадре каждого открытия экрана",
        )
    }

    // ── Что в ней сказано ────────────────────────────────────────────────────────

    /** Одно предложение: причина и следующий шаг, и ничего сверх них. */
    @Test
    fun `заметка укладывается в одно предложение`() {
        assertEquals(
            1,
            emptyCustomNote.count { it == '.' },
            "«$emptyCustomNote» — пустому состоянию отпущено одно предложение",
        )
    }

    /**
     * **Следующий шаг важнее причины.** «Пока ни одной» само по себе оставляет человека
     * гадать, нужны ли свои роли вообще, — и заметка без глагола была бы ровно этим.
     */
    @Test
    fun `заметка называет следующий шаг, а не только пустоту`() {
        assertTrue(
            "заведи" in emptyCustomNote,
            "«$emptyCustomNote» сообщает пустоту и не говорит, что с ней делать",
        )
    }

    /** Тот же язык, что у клуба и статистики: спокойно и без зова. */
    @Test
    fun `заметка не восклицает`() {
        assertFalse('!' in emptyCustomNote, "пустое состояние не зовёт, а объясняет")
    }
}
