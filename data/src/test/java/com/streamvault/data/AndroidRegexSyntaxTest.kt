package com.streamvault.data

import com.google.common.truth.Truth.assertWithMessage
import java.io.File
import org.junit.Test

/**
 * Desktop Java accepts a bare `}` in a regex, but Android's ICU engine throws
 * PatternSyntaxException, which crashed the subtitle search on devices while every JVM test
 * passed. This scans every module's raw-string Regex literals for that mistake.
 */
class AndroidRegexSyntaxTest {
    private val literal = Regex("Regex\\(\\s*\"\"\"(.*?)\"\"\"", RegexOption.DOT_MATCHES_ALL)

    @Test
    fun `regex literals escape closing brackets and braces`() {
        // Every module, not only this one: the player crashed in 2.1.23 from a pattern in
        // feature/playback that this test did not see.
        val root = File("..").canonicalFile
        val sources = root.walkTopDown()
            .onEnter { dir -> dir.name != "build" && dir.name != ".gradle" && !dir.name.startsWith(".") || dir == root }
            .filter { it.extension == "kt" && it.invariantSeparatorsPath.contains("/src/main/java/") }
            .toList()
        assertWithMessage("no sources found from ${File(".").absolutePath}").that(sources).isNotEmpty()
        val problems = sources.flatMap { file ->
            literal.findAll(file.readText()).mapNotNull { match ->
                val pattern = match.groupValues[1]
                bareClosingIndex(pattern)?.let { "${file.relativeTo(root)}: $pattern (index $it)" }
            }.toList()
        }
        assertWithMessage("Unescaped } would crash on Android").that(problems).isEmpty()
    }

    /** Index of a `}` that closes no quantifier, or null when the pattern is fine for ICU. */
    private fun bareClosingIndex(pattern: String): Int? {
        var inClass = false
        var classStart = -1
        var inQuantifier = false
        var i = 0
        while (i < pattern.length) {
            val c = pattern[i]
            when {
                c == '\\' && i + 2 < pattern.length && pattern[i + 1] in "pP" && pattern[i + 2] == '{' -> {
                    // A Unicode property such as \p{L}: its braces are valid syntax.
                    i = pattern.indexOf('}', i).takeIf { it >= 0 } ?: pattern.length
                }
                c == '\\' -> i++
                c == '$' && i + 1 < pattern.length && pattern[i + 1] == '{' -> {
                    // A Kotlin string template, not regex syntax.
                    i = pattern.indexOf('}', i).takeIf { it >= 0 } ?: pattern.length
                }
                inClass -> if (c == ']' && i > classStart + 1 && !(i == classStart + 2 && pattern[classStart + 1] == '^')) inClass = false
                c == '[' -> { inClass = true; classStart = i }
                c == '{' && i + 1 < pattern.length && pattern[i + 1].isDigit() -> inQuantifier = true
                c == '}' && inQuantifier -> inQuantifier = false
                c == '}' -> return i
            }
            i++
        }
        return null
    }
}
