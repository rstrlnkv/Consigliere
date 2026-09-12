package me.strlnkv.mafia.app

import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * **English and Russian ship the same keys, in both source sets — a key that only one locale
 * has is a phone the other locale cannot start.**
 *
 * Not named `*CoverageTest` — [AppStringsCoverageTest] already carries that word for a
 * different fact (that the `AppStrings` scanner sees every Russian string), and a second file
 * about "coverage" next to it would be the one a reader opens by mistake. This one is about the
 * two locale packs agreeing with each other, main and debug alike.
 *
 * A `<string>` present in one locale and missing from the other is a build a resource
 * merger can still produce (the default locale supplies a missing translation at runtime), so
 * nothing forces the mismatch to fail loudly on its own — this guard is the only place that
 * reads both files and compares their key sets. The same holds for `<plurals>` names, and for
 * the quantities each one carries: a `<plurals>` present in both locales but missing an item a
 * count can actually select shows the wrong form on the phone that reaches it, silently, because
 * `Resources.getQuantityString` falls back to `other` rather than refusing.
 *
 * The quantity a `<plurals>` must carry is not written here as a list: it is
 * [AppSourceTree.russianQuantity]/[AppSourceTree.englishQuantity] applied to every count from 0
 * to 200, the same rule production resolves an item by. Russian's own `other` item — the
 * deliberate copy of `many` [RussianPluralsMirrorTest] holds — never lands in the *required* set
 * built this way, because no `Int` ever selects it; this guard only asks that every quantity a
 * count *can* select is present, so it does not step on that rule.
 */
class LocaleParityTest {

    /**
     * The canary of the pack scan itself, which since Task 19, Stage 5, part B-1 reads the
     * `values…` directories rather than naming them: a root that yields nothing fails inside
     * [AppSourceTree.RESOURCE_PACKS] itself, and here the derived directories are held against
     * the two the fixtures still name by hand, so a scan that found *other* directories than the
     * packs every check below reads is not merely non-empty but wrong, and says so. Which pack
     * *files* each directory is supposed to hold is [ResourcePackTest]'s question, not this
     * file's.
     */
    @Test
    fun `every resource pack exists and holds entries`() {
        for (pack in AppSourceTree.RESOURCE_PACKS) {
            assertTrue(AppSourceTree.file(pack.dir).isDirectory, "no directory at ${pack.dir}")
            assertTrue(AppSourceTree.entriesOf(pack).isNotEmpty(), "no entry read from ${pack.dir}")
        }
        val found = AppSourceTree.RESOURCE_PACKS.map { it.dir }
        for (named in listOf(AppSourceTree.ENGLISH_PACK_DIR, AppSourceTree.RUSSIAN_PACK_DIR)) {
            assertTrue(named in found, "the pack scan found $found, which does not include $named")
        }
    }

    @Test
    fun `main and debug string keys agree between locales`() {
        val mismatches = SOURCE_SETS.flatMap { sourceSet -> stringKeyMismatches(sourceSet) }
        assertTrue(mismatches.isEmpty(), mismatches.joinToString("\n"))
    }

    @Test
    fun `main and debug plurals keys agree between locales`() {
        val mismatches = SOURCE_SETS.flatMap { sourceSet -> pluralsKeyMismatches(sourceSet) }
        assertTrue(mismatches.isEmpty(), mismatches.joinToString("\n"))
    }

    @Test
    fun `every plurals carries every quantity a count can select`() {
        val mismatches = SOURCE_SETS.flatMap { sourceSet -> quantityMismatches(sourceSet) }
        assertTrue(mismatches.isEmpty(), mismatches.joinToString("\n"))
    }

    private fun stringKeyMismatches(sourceSet: String): List<String> {
        val (en, ru) = packsOf(sourceSet)
        val enKeys = keysOf(en, quantity = null)
        val ruKeys = keysOf(ru, quantity = null)
        return (enKeys - ruKeys).map { "$sourceSet: \"$it\" is in ${en.dir} and not in ${ru.dir}" } +
            (ruKeys - enKeys).map { "$sourceSet: \"$it\" is in ${ru.dir} and not in ${en.dir}" }
    }

    private fun pluralsKeyMismatches(sourceSet: String): List<String> {
        val (en, ru) = packsOf(sourceSet)
        val enKeys = pluralsKeysOf(en)
        val ruKeys = pluralsKeysOf(ru)
        return (enKeys - ruKeys).map { "$sourceSet: <plurals name=\"$it\"> is in ${en.dir} and not in ${ru.dir}" } +
            (ruKeys - enKeys).map { "$sourceSet: <plurals name=\"$it\"> is in ${ru.dir} and not in ${en.dir}" }
    }

    private fun quantityMismatches(sourceSet: String): List<String> {
        val (en, ru) = packsOf(sourceSet)
        val requiredEn = (0..200).map { AppSourceTree.englishQuantity(it) }.toSet()
        val requiredRu = (0..200).map { AppSourceTree.russianQuantity(it) }.toSet()
        val commonKeys = pluralsKeysOf(en).intersect(pluralsKeysOf(ru))
        return commonKeys.flatMap { key ->
            val enQuantities = quantitiesOf(en, key)
            val ruQuantities = quantitiesOf(ru, key)
            (requiredEn - enQuantities).map { "$sourceSet: <plurals name=\"$key\"> of ${en.dir} has no quantity=\"$it\"" } +
                (requiredRu - ruQuantities).map { "$sourceSet: <plurals name=\"$key\"> of ${ru.dir} has no quantity=\"$it\"" }
        }
    }

    private fun packsOf(sourceSet: String): Pair<AppSourceTree.ResourcePack, AppSourceTree.ResourcePack> {
        val packs = AppSourceTree.RESOURCE_PACKS.filter { it.sourceSet == sourceSet }
        val en = packs.first { it.locale == "en" }
        val ru = packs.first { it.locale == "ru" }
        return en to ru
    }

    private fun keysOf(pack: AppSourceTree.ResourcePack, quantity: String?): Set<String> =
        AppSourceTree.entriesOf(pack).filter { it.quantity == quantity }.map { it.key }.toSet()

    private fun pluralsKeysOf(pack: AppSourceTree.ResourcePack): Set<String> =
        AppSourceTree.entriesOf(pack).filter { it.quantity != null }.map { it.key }.toSet()

    private fun quantitiesOf(pack: AppSourceTree.ResourcePack, key: String): Set<String> =
        AppSourceTree.entriesOf(pack).filter { it.key == key && it.quantity != null }.mapNotNull { it.quantity }.toSet()

    private companion object {
        val SOURCE_SETS = listOf("main", "debug")
    }
}
