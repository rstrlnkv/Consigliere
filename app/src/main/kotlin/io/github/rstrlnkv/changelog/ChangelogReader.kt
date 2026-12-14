// CoreModules / Changelog Android 0.1.0
package io.github.rstrlnkv.changelog

import java.time.LocalDate

/** Text stays in the language and order of the bundled document. */
data class ChangeGroup(val title: String, val paragraphs: List<String>, val items: List<String>)

data class ChangelogRelease(
    val version: String,
    val date: LocalDate?,
    val groups: List<ChangeGroup>,
    val yanked: Boolean,
) {
    val items: List<String> get() = groups.flatMap { it.items }
}

/** A matching installed version wins over the newest section, regardless of the update feed. */
fun List<ChangelogRelease>.initialVersion(installed: String): String? =
    firstOrNull { it.version == installed }?.version ?: firstOrNull()?.version

private val heading = Regex("""^## \[([^\]]+)](?: - (\d{4}-\d{2}-\d{2}))?( \[YANKED])?\s*$""")
private val reference = Regex("""^\[[^]]+]:.*""")

/** Read the Keep a Changelog subset used by the apps, without interpreting Markdown as HTML. */
fun readChangelog(text: String): List<ChangelogRelease> {
    val releases = mutableListOf<ChangelogRelease>()
    var version: String? = null
    var date: LocalDate? = null
    var yanked = false
    var title = ""
    var groups = mutableListOf<ChangeGroup>()
    var paragraphs = mutableListOf<String>()
    var items = mutableListOf<String>()
    var inParagraph = false
    fun finishGroup() {
        if (paragraphs.isNotEmpty() || items.isNotEmpty()) groups += ChangeGroup(title, paragraphs, items)
        title = ""
        paragraphs = mutableListOf()
        items = mutableListOf()
        inParagraph = false
    }
    fun finishRelease() {
        finishGroup()
        version?.let { releases += ChangelogRelease(it, date, groups, yanked) }
        groups = mutableListOf()
    }
    for (line in text.lineSequence()) {
        when {
            line.startsWith("## ") -> {
                finishRelease()
                val section = heading.matchEntire(line)
                version = section?.groupValues?.get(1)?.takeUnless { it.equals("Unreleased", ignoreCase = true) }
                date = section?.groups?.get(2)?.value?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                yanked = section?.groups?.get(3) != null
            }
            version == null -> continue
            line.startsWith("### ") -> {
                finishGroup()
                title = line.removePrefix("### ").trim()
            }
            line.isBlank() || reference.matches(line) -> inParagraph = false
            line.startsWith("- ") -> {
                items += line.removePrefix("- ").trim()
                inParagraph = false
            }
            line.startsWith("  ") -> {
                if (items.isNotEmpty()) items[items.lastIndex] += " " + line.trim()
            }
            inParagraph -> paragraphs[paragraphs.lastIndex] += " " + line.trim()
            else -> {
                // A paragraph following bullets must keep its place in the document.
                if (items.isNotEmpty()) finishGroup()
                paragraphs += line.trim()
                inParagraph = true
            }
        }
    }
    finishRelease()
    return releases
}

/** Only same-repository README anchors are actionable. Other Markdown stays plain text. */
data class HistoryText(val text: String, val readmeAnchor: String? = null)

private val readmeLink = Regex("""\[([^\]]+)]\(README\.md#([a-z0-9-]+)\)""")

fun historyText(line: String): List<HistoryText> = buildList {
    var start = 0
    for (match in readmeLink.findAll(line)) {
        if (match.range.first > start) add(HistoryText(line.substring(start, match.range.first)))
        add(HistoryText(match.groupValues[1], match.groupValues[2]))
        start = match.range.last + 1
    }
    if (start < line.length) add(HistoryText(line.substring(start)))
}
