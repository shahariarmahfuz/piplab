package com.example.ui.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

object SmartIndentHelper {

    /**
     * Detects a single newline insertion (Enter key press) and automatically carries forward
     * the previous line's indentation, adding an extra indent block if the previous line
     * logically ends with ':'.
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

        // Extract the previous line before '\n'
        val lineStart = newText.lastIndexOf('\n', startIndex = (cursor - 2).coerceAtLeast(0))
            .let { if (it < 0) 0 else it + 1 }
        val prevLine = newText.substring(lineStart, cursor - 1)

        val baseIndent = prevLine.takeWhile { it == ' ' || it == '\t' }
        val codeWithoutComment = stripInlineComment(prevLine).trimEnd()
        val extraIndent = if (codeWithoutComment.endsWith(":")) {
            " ".repeat(tabSize)
        } else {
            ""
        }

        val insertion = baseIndent + extraIndent
        if (insertion.isEmpty()) return current

        val updatedText = buildString(newText.length + insertion.length) {
            append(newText, 0, cursor)
            append(insertion)
            append(newText, cursor, newText.length)
        }
        val newCursor = cursor + insertion.length
        return current.copy(
            text = updatedText,
            selection = TextRange(newCursor)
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
            selection = TextRange(newCursor)
        )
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
