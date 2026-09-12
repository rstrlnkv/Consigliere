package me.strlnkv.mafia.app

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * **Every declared `<string>`/`<plurals>` key is read by something** — the neighbour of
 * [OrphanDocTest], the same word about the same kind of gap: a declaration nothing reads is a
 * trap for the next author, who finds it and assumes an existing reader they must now go find.
 *
 * A key is read one of two ways: `R.string.<name>`/`R.plurals.<name>` from Kotlin source (both
 * source sets — the debug tools borrow several main titles back rather than redeclare them, see
 * `app/src/debug/res/values/strings.xml:1-12`), or `@string/<name>`/`@plurals/<name>` from
 * another resource or a manifest (an English alias naming its masculine sibling, an icon naming
 * `android:label`). The Kotlin half is read from [SourceLexer.Scan.codeView] and filtered
 * through [SourceLexer.isInsideLiteralText] — a key spelled inside a KDoc sentence or a log
 * string is prose, not a reader, exactly as [LiteralLanguageTest]'s comment-stripping keeps a
 * literal separate from a comment. The pattern anchors on the call shape (`R.` `.`), not on the
 * bare key — a substring inside a longer key (`club_title` heading `club_title_short`) does not
 * pass, because of `\b`, and a key merely named in a sentence does not pass, because there is no
 * `R.string.` before it.
 *
 * No exception list: a key genuinely read only by a mechanism this scan cannot see is a
 * conversation with product, not a widened regex.
 */
class OrphanStringTest {

    @Test
    fun `the scan reads real sources and real resources`() {
        assertTrue(sourceFiles.isNotEmpty(), "no Kotlin source found under either app source set")
        assertTrue(resourceFiles.isNotEmpty(), "no resource or manifest file found under either app source set")
        assertTrue(declaredKeys.isNotEmpty(), "no <string>/<plurals> key read from any resource pack")
    }

    @Test
    fun `references outnumber sources, or the scan is silent`() {
        assertTrue(
            codeReferences.size >= sourceFiles.size,
            "found ${codeReferences.size} R.string/R.plurals reference(s) over ${sourceFiles.size} " +
                "source file(s) — fewer references than files reads as a scan that is not running",
        )
    }

    @Test
    fun `no declared string or plurals key is read by nothing`() {
        val referenced = codeReferences + resourceReferences
        val orphans = declaredKeys.filter { it !in referenced }.sorted()
        assertTrue(orphans.isEmpty(), "declared but never read: $orphans")
    }

    private val sourceFiles: List<File> by lazy { AppSourceTree.appFiles() }

    private val resourceFiles: List<File> by lazy {
        listOf(
            AppSourceTree.root("app/src/main/res"),
            AppSourceTree.root("app/src/debug/res"),
        ).flatMap { it.walkTopDown().filter { f -> f.isFile && f.extension == "xml" } } +
            listOf(
                AppSourceTree.file("app/src/main/AndroidManifest.xml"),
                AppSourceTree.file("app/src/debug/AndroidManifest.xml"),
            ).filter { it.isFile }
    }

    private val declaredKeys: Set<String> by lazy {
        AppSourceTree.RESOURCE_PACKS.flatMap { AppSourceTree.entriesOf(it) }.map { it.key }.toSet()
    }

    /** `R.string.<name>` / `R.plurals.<name>` — a call shape, read from code and not from prose. */
    private val codeReferences: List<String> by lazy {
        sourceFiles.flatMap { file ->
            val scan = SourceLexer.scan(file.readText())
            CODE_REFERENCE.findAll(scan.codeView)
                .filterNot { SourceLexer.isInsideLiteralText(it.range.first, scan.literalTextSpans) }
                .map { it.groupValues[2] }
        }
    }

    /** `@string/<name>` / `@plurals/<name>` — an alias value, a manifest attribute, an icon. */
    private val resourceReferences: Set<String> by lazy {
        resourceFiles.flatMap { file ->
            RESOURCE_REFERENCE.findAll(AppSourceTree.withoutXmlComments(file.readText())).map { it.groupValues[2] }
        }.toSet()
    }

    private companion object {
        val CODE_REFERENCE = Regex("""\bR\.(string|plurals)\.(\w+)\b""")
        val RESOURCE_REFERENCE = Regex("""@(string|plurals)/(\w+)""")
    }
}
