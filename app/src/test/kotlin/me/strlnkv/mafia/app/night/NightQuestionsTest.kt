package me.strlnkv.mafia.app.night

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.engine.ActionKind
import me.strlnkv.mafia.engine.BuiltInRoles

/**
 * Ночной вопрос: откуда берётся разнообразие и почему оно повторяемо.
 *
 * Утверждений четыре, и второе — главное. Первая ночь говорит просто. Дальше фраза
 * меняется, но **одна и та же ночь одной партии всегда даёт ту же фразу**: ночь
 * переигрывают, и несеянная случайность показала бы ведущему не откат, а поломку.
 */
class NightQuestionsTest {

    private val id = "партия-1"

    // The banks moved into NightWords.questionBanks — read from
    // values-ru/ by key, the same shape testRoleWords already draws.
    private val words = testNightWords()

    @Test
    fun `первая ночь говорит просто`() {
        assertEquals(
            AppSourceTree.russianString("night_bank_doctor_01"),
            nightQuestion(BuiltInRoles.DOCTOR, ActionKind.PROTECT_NIGHT, night = 1, gameId = id, seat = 3, words = words),
        )
    }

    /** Ночь переигрывают — и текст обязан вернуться тем же. */
    @Test
    fun `та же ночь той же партии даёт ту же фразу`() {
        val once = nightQuestion(BuiltInRoles.SHERIFF, ActionKind.CHECK, night = 3, gameId = id, seat = 5, words = words)
        val twice = nightQuestion(BuiltInRoles.SHERIFF, ActionKind.CHECK, night = 3, gameId = id, seat = 5, words = words)
        assertEquals(once, twice, "переигранная ночь сменила текст — ведущий увидит поломку, а не откат")
    }

    /** Иначе за вечер из трёх партий ведущий услышит один и тот же порядок. */
    @Test
    fun `разные партии звучат по-разному`() {
        val a = nightQuestion(BuiltInRoles.SHERIFF, ActionKind.CHECK, 3, "партия-1", seat = 5, words = words)
        val b = nightQuestion(BuiltInRoles.SHERIFF, ActionKind.CHECK, 3, "партия-2", seat = 5, words = words)
        assertNotEquals(a, b, "две партии одного вечера дали одну фразу на той же ночи")
    }

    /** Вчерашняя фраза из выбора исключается. */
    @Test
    fun `вчерашняя фраза не повторяется`() {
        val bank = words.questionBanks.getValue(BuiltInRoles.DOCTOR)
        bank.forEach { yesterday ->
            assertNotEquals(
                yesterday,
                nightQuestion(BuiltInRoles.DOCTOR, ActionKind.PROTECT_NIGHT, 5, id, 3, words, yesterday),
                "фраза повторилась две ночи подряд",
            )
        }
    }

    /** Роль без банка — и своя роль ведущего — отвечает простым вопросом по действию. */
    @Test
    fun `роль без банка отвечает простым вопросом`() {
        assertEquals(
            questionFor(ActionKind.CHECK, words),
            nightQuestion(BuiltInRoles.DON, ActionKind.CHECK, night = 4, gameId = id, seat = 2, words = words),
        )
    }

    /**
     * Порог длины держится словником, а не аккуратностью: фраза длиннее 27 знаков уходит
     * во второй ряд и стоит 26 dp высоты сетке **на всю ночь** — слот меряется по самой
     * длинной фразе ночи.
     */
    @Test
    fun `все фразы укладываются в слот`() {
        words.questionBanks.forEach { (role, bank) ->
            bank.forEach { phrase ->
                assertTrue(
                    phrase.length <= NIGHT_QUESTION_LIMIT,
                    "у ${role.value} фраза «$phrase» длиной ${phrase.length} — слот держит $NIGHT_QUESTION_LIMIT",
                )
            }
        }
    }

    /** Нулевая фраза банка — тот самый простой вопрос, что стоял до банков. */
    @Test
    fun `нулевая фраза каждого банка — простой вопрос`() {
        assertEquals(
            AppSourceTree.russianString("night_bank_doctor_01"),
            words.questionBanks.getValue(BuiltInRoles.DOCTOR).first(),
        )
        assertEquals(
            AppSourceTree.russianString("night_bank_sheriff_01"),
            words.questionBanks.getValue(BuiltInRoles.SHERIFF).first(),
        )
        assertEquals(
            AppSourceTree.russianString("night_bank_courtesan_01"),
            words.questionBanks.getValue(BuiltInRoles.COURTESAN).first(),
        )
    }

    @Test
    fun `банков пятнадцать и фраз сто пятьдесят две`() {
        assertEquals(15, words.questionBanks.size)
        assertEquals(152, words.questionBanks.values.sumOf { it.size })
    }

    /**
     * The banks are written to need no gender: the player is addressed, and the player may be
     * of either. A question that ends in a past-tense verb («Кого выбрал?») has a gender ending
     * (-л / -ла / -ло) and is wrong for half the table. Present tense or a noun phrase
     * («Кто твоя цель?») needs none. A word that is a real noun or an impersonal verb ending that way goes on
     * [GENDER_FREE_WORDS] with the reason named. The second exemption is the question that opens
     * with `Кто|Чья|Чей|Чьё|Чьи`: its verb agrees with a third-person subject the question
     * names, not with the player.
     */
    @Test
    fun `no night question ends in a past-tense verb that carries a gender`() {
        val entries = Regex("""<string name="(night_bank_[a-z_0-9]+)">([^<]*)</string>""")
            .findAll(AppSourceTree.packText(AppSourceTree.MAIN_RUSSIAN_PACK))
            .map { it.groupValues[1] to it.groupValues[2] }
            .toList()
        assertEquals(152, entries.size, "the scan must read every night_bank_* value")
        val gendered = Regex("""(\p{L}+(?:л|ла|ло))\?\s*$""")
        // «Кто заслужил?» / «Чья ночь пропала?»: the verb agrees with a third-person subject
        // the question names, not with the player, so it carries no gender of the player.
        val thirdPersonSubject = Regex("""^(Кто|Чья|Чей|Чьё|Чьи)\s""")
        val hits = entries.filter { (_, v) ->
            val text = v.trim()
            val last = gendered.find(text)?.groupValues?.get(1)?.lowercase()
            last != null && last !in GENDER_FREE_WORDS && !thirdPersonSubject.containsMatchIn(text)
        }.map { (k, v) -> "$k = «$v»" }
        assertEquals(
            emptyList(),
            hits,
            "a night question ends in a gendered past-tense verb; word it without gender (e.g. «Кто твоя цель?»)",
        )
    }

    private companion object {
        /** Words that end in л/ла/ло before «?» without being the player's past-tense verb. */
        val GENDER_FREE_WORDS = mapOf(
            "прицел" to "noun («берёшь на прицел»)",
            "выстрел" to "noun («Тратишь свой выстрел?»)",
            "повезло" to "impersonal neuter («Кому не повезло?»), no addressee",
        ).keys
    }
}
