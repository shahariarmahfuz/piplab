package com.example.ui.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.junit.Assert.assertEquals
import org.junit.Test

class SmartAutoPairEngineTest {

    private fun simulateImeType(
        initial: TextFieldValue,
        typed: Char,
        tabSize: Int = 4,
        autoClose: Boolean = true
    ): TextFieldValue {
        val start = initial.selection.min
        val end = initial.selection.max
        val rawText = initial.text.substring(0, start) + typed + initial.text.substring(end)
        val rawValue = TextFieldValue(text = rawText, selection = TextRange(start + 1))
        return SmartAutoPairEngine.processImeChange(initial, rawValue, tabSize, autoClose)
    }

    private fun simulateImeBackspace(
        initial: TextFieldValue,
        tabSize: Int = 4,
        autoClose: Boolean = true
    ): TextFieldValue {
        val cursor = initial.selection.start
        val rawText = initial.text.removeRange(cursor - 1, cursor)
        val rawValue = TextFieldValue(text = rawText, selection = TextRange(cursor - 1))
        return SmartAutoPairEngine.processImeChange(initial, rawValue, tabSize, autoClose)
    }

    @Test
    fun autoClosesAllOpeningPairsAndPlacesCursorInside() {
        val pairs = listOf(
            '(' to "()",
            '[' to "[]",
            '{' to "{}",
            '"' to "\"\"",
            '\'' to "''"
        )
        for ((open, expected) in pairs) {
            val imeResult = simulateImeType(TextFieldValue("", TextRange(0)), open)
            assertEquals(expected, imeResult.text)
            assertEquals(TextRange(1), imeResult.selection)

            val symResult = SmartAutoPairEngine.insertSymbol(
                TextFieldValue("", TextRange(0)),
                open.toString(),
                autoCloseEnabled = true
            )
            assertEquals(expected, symResult.text)
            assertEquals(TextRange(1), symResult.selection)
        }
    }

    @Test
    fun neverAutoClosesInsideComments() {
        val base = TextFieldValue("# note ", TextRange(7))
        assertEquals("# note (", simulateImeType(base, '(').text)
        assertEquals("# note \"", simulateImeType(base, '"').text)
        assertEquals("# note '", simulateImeType(base, '\'').text)
        assertEquals("# note [", simulateImeType(base, '[').text)
    }

    @Test
    fun smartQuoteRulesPreventBreakingContractionsAndExistingWords() {
        // Contraction: don| + ' -> don'|
        val contraction = simulateImeType(TextFieldValue("don", TextRange(3)), '\'')
        assertEquals("don'", contraction.text)
        assertEquals(TextRange(4), contraction.selection)

        // Existing word before quote: hello| + " -> hello"|
        val afterWord = simulateImeType(TextFieldValue("hello", TextRange(5)), '"')
        assertEquals("hello\"", afterWord.text)

        // Word immediately after cursor: |hello + " -> "|hello
        val beforeWord = simulateImeType(TextFieldValue("hello", TextRange(0)), '"')
        assertEquals("\"hello", beforeWord.text)
        assertEquals(TextRange(1), beforeWord.selection)

        // Opening bracket immediately after cursor: |(x) + " -> "|(x)
        val beforeBracket = simulateImeType(TextFieldValue("(x)", TextRange(0)), '"')
        assertEquals("\"(x)", beforeBracket.text)

        // Inside string of same quote type: "hello | -> "hello "| (no double "")
        val insideSame = simulateImeType(TextFieldValue("\"hello ", TextRange(7)), '"')
        assertEquals("\"hello \"", insideSame.text)

        // Escaped quote inside string: "hello \| + " -> "hello \"| (stays inside string)
        val escapedQuote = simulateImeType(TextFieldValue("\"hello \\", TextRange(8)), '"')
        assertEquals("\"hello \\\"", escapedQuote.text)
        assertEquals(
            SmartAutoPairEngine.LineLexState.DOUBLE_STRING,
            SmartAutoPairEngine.analyzeLineContext("\"hello \\\" ", 10).state
        )
    }

    @Test
    fun banglaAndUnicodeTextInsideStringsAndIdentifiers() {
        // Inside Bangla string literal, bracket must NOT auto-close
        val banglaString = TextFieldValue("\"বাংলা ", TextRange(7))
        val bracketInBangla = simulateImeType(banglaString, '(')
        assertEquals("\"বাংলা (", bracketInBangla.text)

        // After Bangla word ending in combining vowel mark (আমি), apostrophe must NOT auto-close
        val banglaWord = TextFieldValue("আমি", TextRange(3))
        val quoteAfterBangla = simulateImeType(banglaWord, '\'')
        assertEquals("আমি'", quoteAfterBangla.text)
    }

    @Test
    fun smartBracketRulesRespectFollowingCharacterAndStrings() {
        // Allowed after: EOL, whitespace, comma, colon, closing brackets
        assertEquals("print()", simulateImeType(TextFieldValue("print", TextRange(5)), '(').text)
        assertEquals("f((), x)", simulateImeType(TextFieldValue("f(, x)", TextRange(2)), '(').text)
        assertEquals("if ():", simulateImeType(TextFieldValue("if :", TextRange(3)), '(').text)
        assertEquals("print([])", simulateImeType(TextFieldValue("print()", TextRange(6)), '[').text)

        // Disallowed right before alphanumeric identifier
        val beforeIdent = simulateImeType(TextFieldValue("hello", TextRange(0)), '(')
        assertEquals("(hello", beforeIdent.text)
        assertEquals(TextRange(1), beforeIdent.selection)

        // Disallowed inside strings
        val inString = simulateImeType(TextFieldValue("\"hello \"", TextRange(7)), '(')
        assertEquals("\"hello (\"", inString.text)
    }

    @Test
    fun pythonTripleQuotesWorkSmoothlyWithoutStrayQuotes() {
        // Step 1: type " -> "|"
        val s1 = simulateImeType(TextFieldValue("", TextRange(0)), '"')
        assertEquals("\"\"", s1.text)
        assertEquals(TextRange(1), s1.selection)

        // Step 2: type " -> ""| (skip-over)
        val s2 = simulateImeType(s1, '"')
        assertEquals("\"\"", s2.text)
        assertEquals(TextRange(2), s2.selection)

        // Step 3: type " -> """|""" (auto-close triple quote)
        val s3 = simulateImeType(s2, '"')
        assertEquals("\"\"\"\"\"\"", s3.text)
        assertEquals(TextRange(3), s3.selection)

        // Step 4: skip over all 3 closing quotes cleanly
        val s4 = simulateImeType(s3, '"')
        assertEquals("\"\"\"\"\"\"", s4.text)
        assertEquals(TextRange(4), s4.selection)

        val s5 = simulateImeType(s4, '"')
        val s6 = simulateImeType(s5, '"')
        assertEquals("\"\"\"\"\"\"", s6.text)
        assertEquals(TextRange(6), s6.selection)

        // Single triple quotes '''|'''
        val q1 = simulateImeType(TextFieldValue("x = ", TextRange(4)), '\'')
        val q2 = simulateImeType(q1, '\'')
        val q3 = simulateImeType(q2, '\'')
        assertEquals("x = ''''''", q3.text)
        assertEquals(TextRange(7), q3.selection)
    }

    @Test
    fun skipOverClosingCharactersAdvancesCursorWithoutDuplicating() {
        val cases = listOf(
            Triple("print()", 6, ')'),
            Triple("arr[]", 4, ']'),
            Triple("d = {}", 5, '}'),
            Triple("\"hello\"", 6, '"'),
            Triple("'hi'", 3, '\'')
        )
        for ((text, pos, ch) in cases) {
            val res = simulateImeType(TextFieldValue(text, TextRange(pos)), ch)
            assertEquals(text, res.text)
            assertEquals(TextRange(pos + 1), res.selection)
        }
    }

    @Test
    fun smartBackspaceDeletesBothCharsOfEmptyPair() {
        val emptyPairs = listOf("()", "[]", "{}", "\"\"", "''")
        for (pair in emptyPairs) {
            val res = simulateImeBackspace(TextFieldValue(pair, TextRange(1)))
            assertEquals("", res.text)
            assertEquals(TextRange(0), res.selection)
        }

        // Empty triple-quote undo: """|""" + Backspace -> ""|
        val tripleUndo = simulateImeBackspace(TextFieldValue("\"\"\"\"\"\"", TextRange(3)))
        assertEquals("\"\"", tripleUndo.text)
        assertEquals(TextRange(2), tripleUndo.selection)

        // Non-empty pair deletes only the single character before cursor
        val nonEmpty = simulateImeBackspace(TextFieldValue("(a)", TextRange(2)))
        assertEquals("()", nonEmpty.text)
        assertEquals(TextRange(1), nonEmpty.selection)
    }

    @Test
    fun wrapSelectionWorksForBothImeAndQuickSymbolBar() {
        val selected = TextFieldValue("print(hello)", TextRange(6, 11))

        // Quick-Symbol bar wrap with "
        val symWrapped = SmartAutoPairEngine.insertSymbol(selected, "\"", autoCloseEnabled = true)
        assertEquals("print(\"hello\")", symWrapped.text)
        assertEquals(TextRange(7, 12), symWrapped.selection)

        // IME wrap with (
        val imeWrapped = simulateImeType(selected, '(')
        assertEquals("print((hello))", imeWrapped.text)
        assertEquals(TextRange(7, 12), imeWrapped.selection)
    }

    @Test
    fun respectsDisabledSettingAndImeCompositionSafety() {
        // Setting disabled -> plain single char insertion
        val disabled = simulateImeType(TextFieldValue("print", TextRange(5)), '(', autoClose = false)
        assertEquals("print(", disabled.text)
        assertEquals(TextRange(6), disabled.selection)

        // Active IME composition -> never rewritten
        val prev = TextFieldValue("pri", TextRange(3))
        val composing = TextFieldValue("pri(", TextRange(4), composition = TextRange(0, 4))
        val result = SmartAutoPairEngine.processImeChange(prev, composing, tabSize = 4, autoCloseEnabled = true)
        assertEquals(composing, result)
    }

    @Test
    fun preservesPythonAutoIndentationAfterColonAndEnter() {
        val prev = TextFieldValue("if x > 0:", TextRange(9))
        val afterEnter = simulateImeType(prev, '\n', tabSize = 4, autoClose = true)
        assertEquals("if x > 0:\n    ", afterEnter.text)
        assertEquals(TextRange(14), afterEnter.selection)
    }
}
