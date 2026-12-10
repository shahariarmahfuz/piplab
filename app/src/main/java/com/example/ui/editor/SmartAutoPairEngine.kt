package com.example.ui.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

/**
 * Pure, context-aware Auto-Closing Brackets & Quotes engine for PyCraft IDE.
 *
 * Unifies Android soft keyboard (IME) edits and bottom Quick-Symbol toolbar taps with:
 * - Context-aware line lexing (handles strings, escaped quotes, triple quotes, comments, Unicode/Bangla)
 * - Auto-closing pairs: (), [], {}, "", ''
 * - Smooth Python triple-quote typing ("""|""" and '''|''') without stray quotes
 * - Skip-over closing characters (), ], }, ", '
 * - Smart Backspace empty-pair deletion
 * - Wrap-selection support for both IME and Quick-Symbol bar
 * - Smart Python auto-indentation after ':' + Enter
 * - Safe Android IME composition handling
 */
object SmartAutoPairEngine {

    private val OPEN_TO_CLOSE: Map<Char, Char> = mapOf(
        '(' to ')',
        '[' to ']',
        '{' to '}',
        '"' to '"',
        '\'' to '\''
    )

    private val CLOSING_BRACKETS: Set<Char> = setOf(')', ']', '}')
    private val QUOTES: Set<Char> = setOf('"', '\'')

    enum class LineLexState {
        CODE,
        SINGLE_STRING,
        DOUBLE_STRING,
        TRIPLE_SINGLE,
        TRIPLE_DOUBLE,
        COMMENT
    }

    data class LineContext(
        val state: LineLexState,
        val trailingEscape: Boolean
    )

    /**
     * Unified handler for Android IME text changes inside BasicTextField.onValueChange.
     * Safely bypasses active IME compositions so Gboard/SwiftKey never glitch or loop.
     */
    fun processImeChange(
        previous: TextFieldValue,
        current: TextFieldValue,
        tabSize: Int,
        autoCloseEnabled: Boolean
    ): TextFieldValue = try {
        // Never rewrite while Android IME has an active composing span
        if (current.composition != null) {
            return clampSelection(current)
        }

        val oldText = previous.text
        val newText = current.text

        // Case 1: User had text selected and typed a single opening bracket/quote -> Wrap Selection
        if (autoCloseEnabled && !previous.selection.collapsed && current.selection.collapsed) {
            val selStart = previous.selection.min.coerceIn(0, oldText.length)
            val selEnd = previous.selection.max.coerceIn(selStart, oldText.length)
            val replacedLen = selEnd - selStart
            if (newText.length == oldText.length - replacedLen + 1 &&
                current.selection.start == selStart + 1 &&
                selStart in newText.indices
            ) {
                val insertedChar = newText[selStart]
                val expectedPrefix = oldText.substring(0, selStart)
                val expectedSuffix = oldText.substring(selEnd)
                if (insertedChar in OPEN_TO_CLOSE &&
                    newText.startsWith(expectedPrefix) &&
                    newText.endsWith(expectedSuffix)
                ) {
                    return wrapSelection(previous, insertedChar)
                }
            }
        }

        // Case 2: Pure single-character insertion at collapsed cursor
        if (previous.selection.collapsed && current.selection.collapsed && newText.length == oldText.length + 1) {
            val cursorAfterInsert = current.selection.start
            if (cursorAfterInsert in 1..newText.length) {
                val insertPos = cursorAfterInsert - 1
                val insertedChar = newText[insertPos]
                val matchesOld = oldText.regionMatches(0, newText, 0, insertPos) &&
                    oldText.regionMatches(insertPos, newText, cursorAfterInsert, oldText.length - insertPos)

                if (matchesOld) {
                    // 2a. Enter key -> Smart Python auto-indentation
                    if (insertedChar == '\n') {
                        return SmartIndentHelper.applySmartIndentIfEnter(
                            previous = previous,
                            current = current,
                            tabSize = tabSize
                        )
                    }

                    // 2b. Opening/closing bracket or quote -> Context-aware Auto-Pair / Skip-Over
                    if (autoCloseEnabled && (insertedChar in OPEN_TO_CLOSE || insertedChar in CLOSING_BRACKETS)) {
                        return applyCharInput(
                            base = previous.copy(
                                selection = TextRange(insertPos.coerceIn(0, oldText.length)),
                                composition = null
                            ),
                            ch = insertedChar,
                            autoCloseEnabled = true
                        )
                    }
                }
            }
        }

        // Case 3: Pure single-character Backspace at collapsed cursor -> Smart Pair Deletion & Smart Indent Dedent
        if (previous.selection.collapsed && current.selection.collapsed && oldText.isNotEmpty() && newText.length == oldText.length - 1) {
            val oldCursor = previous.selection.start
            if (oldCursor in 1..oldText.length && current.selection.start == oldCursor - 1) {
                val matchesBackspace = oldText.regionMatches(0, newText, 0, oldCursor - 1) &&
                    oldText.regionMatches(oldCursor, newText, oldCursor - 1, oldText.length - oldCursor)
                if (matchesBackspace) {
                    // 3a. Delete full tab-stop indent when backspacing inside leading spaces
                    SmartIndentHelper.applySmartIndentBackspace(previous, current, tabSize)?.let {
                        return it
                    }
                    // 3b. Empty bracket/quote pair deletion
                    if (autoCloseEnabled && oldCursor < oldText.length) {
                        return applySmartBackspace(previous, current, oldCursor)
                    }
                }
            }
        }

        clampSelection(current)
    } catch (_: Exception) {
        clampSelection(current)
    }

    /**
     * Unified handler for bottom Quick-Symbol toolbar taps (Tab, brackets, quotes, operators).
     */
    fun insertSymbol(
        current: TextFieldValue,
        symbol: String,
        autoCloseEnabled: Boolean
    ): TextFieldValue = try {
        if (symbol.length == 1 && autoCloseEnabled) {
            val ch = symbol[0]
            if (!current.selection.collapsed && ch in OPEN_TO_CLOSE) {
                return wrapSelection(current, ch)
            }
            if (current.selection.collapsed && (ch in OPEN_TO_CLOSE || ch in CLOSING_BRACKETS)) {
                return applyCharInput(current, ch, autoCloseEnabled = true)
            }
        }
        clampSelection(SmartIndentHelper.insertAtCursor(current, symbol).copy(composition = null))
    } catch (_: Exception) {
        clampSelection(current)
    }

    /**
     * Wraps the currently selected range with the matching opening/closing pair,
     * preserving the inner selection so nested wrapping (e.g. "hello" -> ("hello")) works smoothly.
     */
    private fun wrapSelection(current: TextFieldValue, openChar: Char): TextFieldValue {
        val closeChar = OPEN_TO_CLOSE[openChar] ?: return current
        val text = current.text
        val start = current.selection.min.coerceIn(0, text.length)
        val end = current.selection.max.coerceIn(start, text.length)
        val selected = text.substring(start, end)
        val updatedText = buildString(text.length + 2) {
            append(text, 0, start)
            append(openChar)
            append(selected)
            append(closeChar)
            append(text, end, text.length)
        }
        return TextFieldValue(
            text = updatedText,
            selection = TextRange(start + 1, end + 1),
            composition = null
        )
    }

    /**
     * Handles single-character bracket/quote insertion at a collapsed cursor with
     * full context-aware lexing, skip-over, and Python triple-quote support.
     */
    internal fun applyCharInput(
        base: TextFieldValue,
        ch: Char,
        autoCloseEnabled: Boolean
    ): TextFieldValue {
        val text = base.text
        val cursor = base.selection.start.coerceIn(0, text.length)
        if (!autoCloseEnabled) {
            return insertRaw(text, cursor, ch.toString(), cursorOffset = 1)
        }

        val ctx = analyzeLineContext(text, cursor)
        val before = if (cursor > 0) text[cursor - 1] else null
        val after = if (cursor < text.length) text[cursor] else null

        // Never auto-close or skip-over inside a '#' comment
        if (ctx.state == LineLexState.COMMENT) {
            return insertRaw(text, cursor, ch.toString(), cursorOffset = 1)
        }

        // If cursor is immediately after an unescaped backslash inside a string (e.g. "hi \"),
        // insert the literal character without skip-over or auto-closing
        if (ctx.trailingEscape) {
            return insertRaw(text, cursor, ch.toString(), cursorOffset = 1)
        }

        // Handle closing brackets: ), ], } -> Skip-over if exact char is right after cursor
        if (ch in CLOSING_BRACKETS) {
            return if (after == ch) {
                TextFieldValue(
                    text = text,
                    selection = TextRange((cursor + 1).coerceIn(0, text.length)),
                    composition = null
                )
            } else {
                insertRaw(text, cursor, ch.toString(), cursorOffset = 1)
            }
        }

        // Handle Quotes: " and '
        if (ch in QUOTES) {
            // 1. Skip-over if the exact same quote is immediately to the right of cursor
            if (after == ch) {
                return TextFieldValue(
                    text = text,
                    selection = TextRange((cursor + 1).coerceIn(0, text.length)),
                    composition = null
                )
            }

            // 2. Python Triple-Quote trigger: typing 3rd quote right after "" or '' in CODE state
            if (ctx.state == LineLexState.CODE &&
                cursor >= 2 &&
                text[cursor - 1] == ch &&
                text[cursor - 2] == ch &&
                (cursor < 3 || text[cursor - 3] != ch) &&
                !isDisallowedAfterQuote(after)
            ) {
                // Turns ""| into """|""" (adds 1 opening + 3 closing quotes, cursor after opening 3)
                val insertion = "$ch$ch$ch$ch"
                return insertRaw(text, cursor, insertion, cursorOffset = 1)
            }

            // 3. Do NOT auto-close inside a string of the SAME quote type
            val inSameQuoteString = when (ch) {
                '"' -> ctx.state == LineLexState.DOUBLE_STRING || ctx.state == LineLexState.TRIPLE_DOUBLE
                '\'' -> ctx.state == LineLexState.SINGLE_STRING || ctx.state == LineLexState.TRIPLE_SINGLE
                else -> false
            }
            if (inSameQuoteString) {
                return insertRaw(text, cursor, ch.toString(), cursorOffset = 1)
            }

            // 4. Do NOT auto-close if char before cursor is a word/alphanumeric char or same quote
            if (before != null && (isWordChar(before) || before == ch)) {
                return insertRaw(text, cursor, ch.toString(), cursorOffset = 1)
            }

            // 5. Do NOT auto-close if char after cursor is word/alphanumeric or an opening bracket
            if (isDisallowedAfterQuote(after)) {
                return insertRaw(text, cursor, ch.toString(), cursorOffset = 1)
            }

            // Auto-close quote pair and place cursor inside ("|")
            return insertRaw(text, cursor, "$ch$ch", cursorOffset = 1)
        }

        // Handle Opening Brackets: (, [, {
        val closeBracket = OPEN_TO_CLOSE[ch]
        if (closeBracket != null) {
            // Do NOT auto-close brackets inside any string literal
            if (ctx.state != LineLexState.CODE) {
                return insertRaw(text, cursor, ch.toString(), cursorOffset = 1)
            }

            // Auto-close only when after cursor is whitespace, EOL, ',', ':', or a closing bracket
            if (isAllowedAfterOpeningBracket(after)) {
                return insertRaw(text, cursor, "$ch$closeBracket", cursorOffset = 1)
            }

            return insertRaw(text, cursor, ch.toString(), cursorOffset = 1)
        }

        return insertRaw(text, cursor, ch.toString(), cursorOffset = 1)
    }

    /**
     * Deletes the matching right delimiter when pressing Backspace inside an empty pair:
     * (|), [|], {|}, "|", '|', and also handles empty triple-quote pairs ("""|""" -> ""|).
     */
    private fun applySmartBackspace(
        previous: TextFieldValue,
        current: TextFieldValue,
        oldCursor: Int
    ): TextFieldValue {
        val oldText = previous.text
        val deletedChar = oldText[oldCursor - 1]
        val charAfter = oldText[oldCursor]

        // Empty triple-quote undo: """|""" + Backspace -> ""|
        if (deletedChar in QUOTES &&
            oldCursor >= 3 &&
            oldCursor + 3 <= oldText.length &&
            oldText[oldCursor - 2] == deletedChar &&
            oldText[oldCursor - 3] == deletedChar &&
            oldText[oldCursor] == deletedChar &&
            oldText[oldCursor + 1] == deletedChar &&
            oldText[oldCursor + 2] == deletedChar
        ) {
            val newCursor = oldCursor - 1
            val cleaned = current.text.removeRange(newCursor, (newCursor + 3).coerceAtMost(current.text.length))
            return TextFieldValue(
                text = cleaned,
                selection = TextRange(newCursor),
                composition = null
            )
        }

        // Standard empty pair: (|), [|], {|}, "|", '|'
        val expectedClose = OPEN_TO_CLOSE[deletedChar]
        if (expectedClose != null && charAfter == expectedClose) {
            if (deletedChar in QUOTES) {
                val stateBeforeDeleted = analyzeLineContext(oldText, oldCursor - 1).state
                val wasClosingQuote = (deletedChar == '"' && stateBeforeDeleted == LineLexState.DOUBLE_STRING) ||
                    (deletedChar == '\'' && stateBeforeDeleted == LineLexState.SINGLE_STRING)
                if (wasClosingQuote) return current
            }
            val newCursor = oldCursor - 1
            if (newCursor !in current.text.indices) return clampSelection(current)
            val cleaned = current.text.removeRange(newCursor, newCursor + 1)
            return TextFieldValue(
                text = cleaned,
                selection = TextRange(newCursor.coerceIn(0, cleaned.length)),
                composition = null
            )
        }

        return clampSelection(current)
    }

    /**
     * Scans the current line up to [cursor] (respecting escaped quotes and triple quotes)
     * to determine whether the cursor is in normal code, inside a string, or inside a comment.
     */
    internal fun analyzeLineContext(text: String, cursor: Int): LineContext {
        val safeCursor = cursor.coerceIn(0, text.length)
        val lineStart = if (safeCursor == 0) 0 else {
            val nl = text.lastIndexOf('\n', startIndex = safeCursor - 1)
            if (nl < 0) 0 else nl + 1
        }

        var state = LineLexState.CODE
        var trailingEscape = false
        var i = lineStart

        while (i < safeCursor) {
            val c = text[i]
            when (state) {
                LineLexState.COMMENT -> {
                    return LineContext(LineLexState.COMMENT, trailingEscape = false)
                }

                LineLexState.CODE -> {
                    when {
                        c == '#' -> return LineContext(LineLexState.COMMENT, trailingEscape = false)
                        c == '"' && i + 2 < safeCursor && text[i + 1] == '"' && text[i + 2] == '"' -> {
                            state = LineLexState.TRIPLE_DOUBLE
                            i += 3
                        }
                        c == '\'' && i + 2 < safeCursor && text[i + 1] == '\'' && text[i + 2] == '\'' -> {
                            state = LineLexState.TRIPLE_SINGLE
                            i += 3
                        }
                        c == '"' -> {
                            state = LineLexState.DOUBLE_STRING
                            i++
                        }
                        c == '\'' -> {
                            state = LineLexState.SINGLE_STRING
                            i++
                        }
                        else -> i++
                    }
                }

                LineLexState.DOUBLE_STRING -> {
                    if (c == '\\') {
                        if (i + 1 < safeCursor) {
                            i += 2
                        } else {
                            trailingEscape = true
                            i++
                        }
                    } else if (c == '"') {
                        state = LineLexState.CODE
                        i++
                    } else {
                        i++
                    }
                }

                LineLexState.SINGLE_STRING -> {
                    if (c == '\\') {
                        if (i + 1 < safeCursor) {
                            i += 2
                        } else {
                            trailingEscape = true
                            i++
                        }
                    } else if (c == '\'') {
                        state = LineLexState.CODE
                        i++
                    } else {
                        i++
                    }
                }

                LineLexState.TRIPLE_DOUBLE -> {
                    if (c == '\\') {
                        if (i + 1 < safeCursor) {
                            i += 2
                        } else {
                            trailingEscape = true
                            i++
                        }
                    } else if (c == '"' && i + 2 < safeCursor && text[i + 1] == '"' && text[i + 2] == '"') {
                        state = LineLexState.CODE
                        i += 3
                    } else {
                        i++
                    }
                }

                LineLexState.TRIPLE_SINGLE -> {
                    if (c == '\\') {
                        if (i + 1 < safeCursor) {
                            i += 2
                        } else {
                            trailingEscape = true
                            i++
                        }
                    } else if (c == '\'' && i + 2 < safeCursor && text[i + 1] == '\'' && text[i + 2] == '\'') {
                        state = LineLexState.CODE
                        i += 3
                    } else {
                        i++
                    }
                }
            }
        }

        return LineContext(state = state, trailingEscape = trailingEscape)
    }

    private fun isAllowedAfterOpeningBracket(after: Char?): Boolean {
        if (after == null) return true
        return after == ' ' ||
            after == '\t' ||
            after == '\n' ||
            after == '\r' ||
            after == ',' ||
            after == ':' ||
            after == ')' ||
            after == ']' ||
            after == '}'
    }

    private fun isDisallowedAfterQuote(after: Char?): Boolean {
        if (after == null) return false
        return isWordChar(after) || after == '(' || after == '[' || after == '{'
    }

    /**
     * Recognizes ASCII, digits, underscore, and Unicode letters/combining marks
     * (including Bangla/Devanagari vowel signs) so contractions and non-Latin words never break.
     */
    private fun isWordChar(ch: Char): Boolean {
        return ch.isLetterOrDigit() ||
            ch == '_' ||
            ch.category == CharCategory.NON_SPACING_MARK ||
            ch.category == CharCategory.COMBINING_SPACING_MARK
    }

    private fun insertRaw(
        text: String,
        cursor: Int,
        insertion: String,
        cursorOffset: Int
    ): TextFieldValue {
        val safeCursor = cursor.coerceIn(0, text.length)
        val updated = buildString(text.length + insertion.length) {
            append(text, 0, safeCursor)
            append(insertion)
            append(text, safeCursor, text.length)
        }
        val nextCursor = (safeCursor + cursorOffset).coerceIn(0, updated.length)
        return TextFieldValue(
            text = updated,
            selection = TextRange(nextCursor),
            composition = null
        )
    }

    private fun clampSelection(value: TextFieldValue): TextFieldValue {
        val len = value.text.length
        val start = value.selection.start.coerceIn(0, len)
        val end = value.selection.end.coerceIn(0, len)
        return if (start == value.selection.start && end == value.selection.end) {
            value
        } else {
            value.copy(selection = TextRange(start, end))
        }
    }
}
