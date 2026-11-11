package me.strlnkv.mafia.app.night

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.common.testFactionWords
import me.strlnkv.mafia.app.theme.MafiaPalette
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.RevealedInfo
import me.strlnkv.mafia.engine.RoleCatalog

/**
 * Ответ проверки — самое опасное чтение приложения ([[what-the-room-decides#The answer to a check is set in one voice for both outcomes]]). Проверяется здесь не то, как он
 * выглядит, а то, **чем два исхода отличаются друг от друга**: за столом игроки читают
 * ведущего по экрану, и любая разница между «нашёл» и «не нашёл», кроме двух слов и формы
 * значка, — это подсказка десяти людям.
 */
class CheckAnswerTest {

    private val colors = MafiaPalette
    private val catalog = RoleCatalog.builtIn()
    private val words = testNightWords()
    private val factionWords = testFactionWords()

    private fun answer(faction: Faction) = CheckAnswer(
        text = checkVerdict(RevealedInfo.OfFaction(faction), catalog, words, factionWords),
        faction = faction,
    )

    /**
     * **Оба исхода — один голос.** Кегль один (`MafiaType.question` не ветвится вовсе),
     * а вес и светлота считаются из единственного признака «ответ есть», а не из фракции.
     */
    @Test
    fun `оба исхода одинаковы по весу и цвету`() {
        val red = questionInk(answer(Faction.RED), colors)
        val black = questionInk(answer(Faction.BLACK), colors)
        val neutral = questionInk(answer(Faction.NEUTRAL), colors)

        assertEquals(red, black, "исходы проверки различаются яркостью — ведущего прочтут по экрану")
        assertEquals(red, neutral)
    }

    /**
     * И всё же ответ отличим от вопроса: смену состояния несут переход `textDim` → `text`
     * и появившийся знак, а не размер.
     */
    @Test
    fun `ответ отличается от вопроса светлотой, а не размером`() {
        val asking = questionInk(null, colors)
        val answered = questionInk(answer(Faction.RED), colors)

        assertNotEquals(asking, answered)
        assertEquals(colors.textDim, asking.color)
        assertEquals(colors.text, answered.color)
    }

    /**
     * **Формулировка — выводом, а не цветом** ([[how-the-words-are-chosen#One fact has one name, and a verdict is not a colour]]): ведущему не приходится переводить цвет
     * в смысл при десяти смотрящих.
     */
    @Test
    fun `ответ не называет цвет`() {
        assertEquals(
            AppSourceTree.russianString("common_faction_verdict_red"),
            checkVerdict(RevealedInfo.OfFaction(Faction.RED), catalog, words, factionWords),
        )
        assertEquals(
            AppSourceTree.russianString("common_faction_verdict_black"),
            checkVerdict(RevealedInfo.OfFaction(Faction.BLACK), catalog, words, factionWords),
        )

        for (faction in Faction.entries) {
            val said = checkVerdict(RevealedInfo.OfFaction(faction), catalog, words, factionWords)
            assertTrue(
                listOf("Красн", "Чёрн", "Черн").none { it in said },
                "ответ «$said» назвал цвет вместо вывода",
            )
        }
    }

    /**
     * У проверок на точную роль знака нет вовсе — ни на успехе, ни на промахе ([[what-the-room-decides#The answer to a check is set in one voice for both outcomes]]): иначе
     * разница между «нашёл» и «не нашёл» видна по площади светлого пятна ещё до того,
     * как прочтено слово.
     */
    @Test
    fun `у проверки на точную роль знака нет`() {
        val role = catalog.all.first()
        val prompt = RevealedInfo.OfRole(role.id)

        assertEquals(role.name, checkVerdict(prompt, catalog, words, factionWords))
        assertNull((prompt as? RevealedInfo.OfFaction)?.faction)
    }
}
