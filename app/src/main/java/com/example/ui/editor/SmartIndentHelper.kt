package com.example.ui.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

object SmartIndentHelper {

    private val BLOCK_STARTER_REGEX = Regex(
        """^(?:(?:async\s+)?(?:def|for|with)\b.*|(?:if|elif|while|class)\b.+|else|try|finally|except(?:\b.*)?)$"""
    )

    private val DEDENT_KEYWORDS = setOf("return", "pass", "break", "continue", "raise")

    /**
     * Detects a single newline insertion (Enter key press) and:
     * 1. Carries forward the previous line's indentation.
     * 2. If the previous line is a simple block header (`if`, `elif`, `else`, `for`, `while`,
     *    `def`, `class`, `try`, `except`, `finally`, `with`) and the user forgot the trailing `:`,
     *    gently inserts `:` before the newline and indents by [tabSize] spaces.
     * 3. If the previous line ends with `:`, adds [tabSize] spaces of indentation.
     */
    fun applySmartIndentIfEnter(
        previous: TextFieldValue,
        current: TextFieldValue,
        tabSize: Int
    ): TextFieldValue {
        val oldText = previous.text
        val newText = current.text
        if (newText.length != oldText.length + 1) return current
        if (!current.selection.collapsed) return current

        val cursor = current.selection.start
        if (cursor <= 0 || cursor > newText.length || newText[cursor - 1] != '\n') {
            return current
        }

        // Verify this was a pure single '\n' insertion at cursor - 1
        val expectedOld = newText.substring(0, cursor - 1) + newText.substring(cursor)
        if (expectedOld != oldText) return current

        val lineStart = newText.lastIndexOf('\n', startIndex = (cursor - 2).coerceAtLeast(0))
            .let { if (it < 0) 0 else it + 1 }
        val prevLine = newText.substring(lineStart, cursor - 1)

        val baseIndent = prevLine.takeWhile { it == ' ' || it == '\t' }
        val codeWithoutComment = stripInlineComment(prevLine).trimEnd()
        val trimmedCode = codeWithoutComment.trim()

        val endsWithColon = codeWithoutComment.endsWith(":")
        val shouldAutoInsertColon = !endsWithColon &&
            trimmedCode.isNotEmpty() &&
            !prevLine.substring(codeWithoutComment.length).contains('#') &&
            hasBalancedDelimiters(trimmedCode) &&
            BLOCK_STARTER_REGEX.matches(trimmedCode)

        val extraIndent = if (endsWithColon || shouldAutoInsertColon) {
            " ".repeat(tabSize)
        } else {
            ""
        }

        // Gently dedent after standalone return/break/continue/pass/raise if indented
        val finalIndent = if (extraIndent.isEmpty() &&
            baseIndent.length >= tabSize &&
            trimmedCode.split(Regex("\\s+")).firstOrNull() in DEDENT_KEYWORDS &&
            !trimmedCode.endsWith("\\")
        ) {
            baseIndent.dropLast(tabSize)
        } else {
            baseIndent + extraIndent
        }

        if (!shouldAutoInsertColon && finalIndent.isEmpty()) return current

        val colonPrefix = if (shouldAutoInsertColon) ":" else ""
        val newlinePos = cursor - 1

        val updatedText = buildString(newText.length + colonPrefix.length + finalIndent.length) {
            append(newText, 0, newlinePos)
            append(colonPrefix)
            append('\n')
            append(finalIndent)
            append(newText, cursor, newText.length)
        }
        val newCursor = newlinePos + colonPrefix.length + 1 + finalIndent.length
        return current.copy(
            text = updatedText,
            selection = TextRange(newCursor),
            composition = null
        )
    }

    /**
     * When pressing Backspace inside leading indentation (only spaces before cursor on current line),
     * deletes back to the previous [tabSize] indent stop cleanly instead of 1 space at a time.
     * Returns null if normal single-character Backspace should proceed.
     */
    fun applySmartIndentBackspace(
        previous: TextFieldValue,
        current: TextFieldValue,
        tabSize: Int
    ): TextFieldValue? {
        if (!previous.selection.collapsed || !current.selection.collapsed) return null
        val oldText = previous.text
        val newText = current.text
        if (newText.length != oldText.length - 1) return null

        val oldCursor = previous.selection.start
        if (oldCursor <= 1 || oldCursor > oldText.length || current.selection.start != oldCursor - 1) return null
        if (oldText[oldCursor - 1] != ' ') return null

        val lineStart = oldText.lastIndexOf('\n', startIndex = oldCursor - 1)
            .let { if (it < 0) 0 else it + 1 }
        val leadingSlice = oldText.substring(lineStart, oldCursor)
        if (leadingSlice.length <= 1 || !leadingSlice.all { it == ' ' }) return null

        // Calculate how many spaces to delete to reach the previous tab stop (e.g. 4 -> 0, 8 -> 4, 6 -> 4)
        val remainder = leadingSlice.length % tabSize
        val totalSpacesToDelete = if (remainder == 0) tabSize else remainder
        if (totalSpacesToDelete <= 1) return null

        val deleteStart = (oldCursor - totalSpacesToDelete).coerceAtLeast(lineStart)
        val updated = buildString(oldText.length - (oldCursor - deleteStart)) {
            append(oldText, 0, deleteStart)
            append(oldText, oldCursor, oldText.length)
        }
        return TextFieldValue(
            text = updated,
            selection = TextRange(deleteStart),
            composition = null
        )
    }

    fun insertAtCursor(
        current: TextFieldValue,
        insertion: String
    ): TextFieldValue {
        val text = current.text
        val start = current.selection.min.coerceIn(0, text.length)
        val end = current.selection.max.coerceIn(start, text.length)
        val updatedText = buildString(text.length - (end - start) + insertion.length) {
            append(text, 0, start)
            append(insertion)
            append(text, end, text.length)
        }
        val newCursor = start + insertion.length
        return current.copy(
            text = updatedText,
            selection = TextRange(newCursor),
            composition = null
        )
    }

    private fun hasBalancedDelimiters(line: String): Boolean {
        var parens = 0
        var brackets = 0
        var braces = 0
        var inSingle = false
        var inDouble = false
        var escaped = false
        for (c in line) {
            if (escaped) {
                escaped = false
                continue
            }
            if (c == '\\') {
                escaped = true
                continue
            }
            if (c == '\'' && !inDouble) {
                inSingle = !inSingle
            } else if (c == '"' && !inSingle) {
                inDouble = !inDouble
            } else if (!inSingle && !inDouble) {
                when (c) {
                    '(' -> parens++
                    ')' -> parens--
                    '[' -> brackets++
                    ']' -> brackets--
                    '{' -> braces++
                    '}' -> braces--
                }
            }
        }
        return !inSingle && !inDouble && parens == 0 && brackets == 0 && braces == 0
    }

    private fun stripInlineComment(line: String): String {
        var inSingle = false
        var inDouble = false
        var escaped = false
        for (idx in line.indices) {
            val c = line[idx]
            if (escaped) {
                escaped = false
                continue
            }
            if (c == '\\') {
                escaped = true
                continue
            }
            if (c == '\'' && !inDouble) {
                inSingle = !inSingle
            } else if (c == '"' && !inSingle) {
                inDouble = !inDouble
            } else if (c == '#' && !inSingle && !inDouble) {
                return line.substring(0, idx)
            }
        }
        return line
    }
}
