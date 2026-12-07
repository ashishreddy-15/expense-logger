package dev.expenselogger.probe.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PlainLanguageTest {

    private val retiredTerms = listOf(
        "even pace",
        "daily share",
        "the tick",
        "Day-to-day",
        "day-to-day",
        "Uncategorised",
        "to sort",
        "Vs last mo",
        "Scan period",
        "Own transfers & ignored",
        "set aside",
    )

    @Test
    fun noRetiredJargonInUiStrings() {
        val uiDir = File("src/main/java/dev/expenselogger/probe/ui")
        assertTrue("Expected UI directory at ${uiDir.absolutePath}", uiDir.isDirectory)

        val stringLiteral = Regex("\"((?:[^\"\\\\]|\\\\.)*)\"")
        val violations = mutableListOf<String>()

        uiDir.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                file.readLines().forEachIndexed { idx, line ->
                    val trimmed = line.trim()
                    if (trimmed.startsWith("//") || trimmed.startsWith("*") || trimmed.startsWith("/*")) return@forEachIndexed
                    val codeOnly = line.substringBefore("//")
                    stringLiteral.findAll(codeOnly).forEach { match ->
                        val literal = match.groupValues[1]
                        retiredTerms.forEach { term ->
                            val pattern = Regex("\\b${Regex.escape(term)}\\b")
                            if (pattern.containsMatchIn(literal)) {
                                violations += "${file.path}:${idx + 1} contains \"$term\" in \"$literal\""
                            }
                        }
                    }
                }
            }

        assertTrue("Found retired jargon in UI strings:\n${violations.joinToString("\n")}", violations.isEmpty())
    }
}
