package com.example.ui.editor

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import com.example.model.SyntaxDiagnostic
import com.example.ui.theme.OneDarkSyntaxPalette
import com.example.ui.theme.SyntaxPalette

object PythonSyntaxHighlighter {

    private val KEYWORDS = setOf(
        "and", "as", "assert", "async", "await", "break", "case", "class",
        "continue", "def", "del", "elif", "else", "except", "finally", "for",
        "from", "global", "if", "import", "in", "is", "lambda", "match",
        "nonlocal", "not", "or", "pass", "raise", "return", "try", "while",
        "with", "yield"
    )

    private val CONSTANTS = setOf("True", "False", "None")

    private val BUILTINS = setOf(
        "abs", "all", "any", "bin", "bool", "bytes", "callable", "chr",
        "classmethod", "dict", "dir", "divmod", "enumerate", "eval", "exec",
        "filter", "float", "format", "frozenset", "getattr", "globals",
        "hasattr", "hash", "help", "hex", "id", "input", "int", "isinstance",
        "issubclass", "iter", "len", "list", "locals", "map", "max", "min",
        "next", "object", "oct", "open", "ord", "pow", "print", "property",
        "range", "repr", "reversed", "round", "set", "setattr", "slice",
        "sorted", "staticmethod", "str", "sum", "super", "tuple", "type",
        "vars", "zip", "Exception", "ValueError", "TypeError", "KeyError",
        "IndexError", "RuntimeError", "ZeroDivisionError", "ImportError",
        "ModuleNotFoundError", "SyntaxError", "IndentationError", "NameError"
    )

    private val OPERATORS = setOf(
        '+', '-', '*', '/', '%', '=', '<', '>', '!', '&', '|', '^', '~',
        ':', '(', ')', '[', ']', '{', '}'
    )

    /**
     * Highlights Python code using the active theme's [palette].
     * When [viewportCharRange] is provided, restricts tokenization strictly to the visible
     * viewport character slice (expanded to full line boundaries) to save CPU and battery on large files.
     */
    fun highlight(
        code: String,
        palette: SyntaxPalette = OneDarkSyntaxPalette,
        viewportCharRange: IntRange? = null,
        errorLine: Int? = null,
        errorColor: Color? = null
    ): AnnotatedString = try {
        if (code.isEmpty()) return AnnotatedString("")

        val keywordStyle = SpanStyle(color = palette.keyword, fontWeight = FontWeight.SemiBold)
        val builtinStyle = SpanStyle(color = palette.builtin)
        val functionStyle = SpanStyle(color = palette.function)
        val stringStyle = SpanStyle(color = palette.string)
        val numberStyle = SpanStyle(color = palette.number)
        val commentStyle = SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic)
        val decoratorStyle = SpanStyle(color = palette.decorator, fontWeight = FontWeight.Medium)
        val operatorStyle = SpanStyle(color = palette.operator)

        val builder = AnnotatedString.Builder(code)
        val n = code.length

        // Compute bounded scan window (expanded to whole line boundaries)
        val scanStart = if (viewportCharRange != null) {
            val raw = viewportCharRange.first.coerceIn(0, n)
            if (raw <= 0) 0 else {
                val nl = code.lastIndexOf('\n', startIndex = (raw - 1).coerceAtLeast(0))
                if (nl < 0) 0 else (nl + 1).coerceAtMost(n)
            }
        } else {
            0
        }

        val scanEnd = if (viewportCharRange != null) {
            val raw = viewportCharRange.last.coerceIn(scanStart, n)
            val nl = if (raw < n) code.indexOf('\n', startIndex = raw) else -1
            if (nl < 0) n else nl.coerceIn(scanStart, n)
        } else {
            n
        }

        var i = scanStart
        var prevKeyword = ""

        while (i < scanEnd) {
            val ch = code[i]

            // 1. Line Comment
            if (ch == '#') {
                val start = i
                while (i < scanEnd && code[i] != '\n') i++
                builder.addStyle(commentStyle, start, i)
                continue
            }

            // 2. String prefix (f, r, b, u, fr, rf, br, rb) followed by quote
            if ((ch == 'f' || ch == 'F' || ch == 'r' || ch == 'R' || ch == 'b' || ch == 'B' || ch == 'u' || ch == 'U') &&
                i + 1 < scanEnd
            ) {
                val next = code[i + 1]
                val prefixLen = when {
                    next == '"' || next == '\'' -> 1
                    (next == 'f' || next == 'F' || next == 'r' || next == 'R' || next == 'b' || next == 'B') &&
                        i + 2 < scanEnd && (code[i + 2] == '"' || code[i + 2] == '\'') -> 2
                    else -> 0
                }
                if (prefixLen > 0) {
                    val start = i
                    i += prefixLen
                    i = scanString(code, i, scanEnd)
                    builder.addStyle(stringStyle, start, i)
                    prevKeyword = ""
                    continue
                }
            }

            // 3. String literal (single, double, or triple quoted)
            if (ch == '"' || ch == '\'') {
                val start = i
                i = scanString(code, i, scanEnd)
                builder.addStyle(stringStyle, start, i)
                prevKeyword = ""
                continue
            }

            // 4. Decorator (@name)
            if (ch == '@') {
                val start = i
                i++
                while (i < scanEnd && (code[i].isLetterOrDigit() || code[i] == '_' || code[i] == '.')) i++
                builder.addStyle(decoratorStyle, start, i)
                prevKeyword = ""
                continue
            }

            // 5. Numeric literal
            if (ch.isDigit() || (ch == '.' && i + 1 < scanEnd && code[i + 1].isDigit())) {
                val start = i
                if (ch == '0' && i + 1 < scanEnd && (code[i + 1] == 'x' || code[i + 1] == 'X' || code[i + 1] == 'b' || code[i + 1] == 'B' || code[i + 1] == 'o' || code[i + 1] == 'O')) {
                    i += 2
                    while (i < scanEnd && (code[i].isLetterOrDigit() || code[i] == '_')) i++
                } else {
                    while (i < scanEnd && (code[i].isDigit() || code[i] == '_' || code[i] == '.')) i++
                    if (i < scanEnd && (code[i] == 'e' || code[i] == 'E')) {
                        i++
                        if (i < scanEnd && (code[i] == '+' || code[i] == '-')) i++
                        while (i < scanEnd && (code[i].isDigit() || code[i] == '_')) i++
                    }
                }
                builder.addStyle(numberStyle, start, i)
                prevKeyword = ""
                continue
            }

            // 6. Identifiers, Keywords, Builtins, Functions, Classes
            if (ch.isLetter() || ch == '_') {
                val start = i
                while (i < scanEnd && (code[i].isLetterOrDigit() || code[i] == '_')) i++
                val word = code.substring(start, i)

                when {
                    prevKeyword == "def" -> {
                        builder.addStyle(functionStyle, start, i)
                        prevKeyword = ""
                    }
                    prevKeyword == "class" -> {
                        builder.addStyle(decoratorStyle, start, i)
                        prevKeyword = ""
                    }
                    word in KEYWORDS -> {
                        builder.addStyle(keywordStyle, start, i)
                        prevKeyword = word
                    }
                    word in CONSTANTS -> {
                        builder.addStyle(numberStyle, start, i)
                        prevKeyword = ""
                    }
                    word in BUILTINS -> {
                        builder.addStyle(builtinStyle, start, i)
                        prevKeyword = ""
                    }
                    else -> {
                        var look = i
                        while (look < scanEnd && code[look] == ' ') look++
                        if (look < scanEnd && code[look] == '(') {
                            builder.addStyle(functionStyle, start, i)
                        }
                        prevKeyword = ""
                    }
                }
                continue
            }

            // 7. Operators & punctuation
            if (ch in OPERATORS) {
                builder.addStyle(operatorStyle, i, i + 1)
                prevKeyword = ""
                i++
                continue
            }

            if (!ch.isWhitespace()) {
                prevKeyword = ""
            }
            i++
        }

        builder.toAnnotatedString()
    } catch (_: Exception) {
        AnnotatedString(code)
    }

    /**
     * Resolves the exact offending token character range (start inclusive, end exclusive)
     * for a [SyntaxDiagnostic], applying VS Code-style distraction-free rules:
     * - Returns null when [enabled] is false or [diagnostic] is null.
     * - Never highlights blank or whitespace-only lines.
     * - Suppresses false-alarm errors while the user is actively editing an incomplete
     *   block immediately after a block header (`try:`, `except ...:`, `if ...:`, `for ...:`, `def ...:`, etc.).
     */
    fun resolveErrorTokenRange(
        code: String,
        diagnostic: SyntaxDiagnostic?,
        activeLineIndex0: Int,
        enabled: Boolean = true
    ): IntRange? = try {
        if (!enabled || diagnostic == null || code.isEmpty() || diagnostic.line < 1) return null

        val lines = code.split("\n")
        val targetLineIdx = (diagnostic.line - 1).coerceIn(0, lines.lastIndex)

        // 1. Suppress false-alarm errors while actively editing an incomplete block after a block header
        if (shouldSuppressIncompleteBlock(lines, targetLineIdx, activeLineIndex0, diagnostic)) {
            return null
        }

        // 2. Never highlight blank or whitespace-only lines
        val lineRange = findLineCharRange(code, diagnostic.line) ?: return null
        val lineStart = lineRange.first.coerceIn(0, code.length)
        val lineEnd = lineRange.last.coerceIn(lineStart, code.length)
        if (lineStart >= lineEnd) return null

        var firstNonWs = lineStart
        while (firstNonWs < lineEnd && code[firstNonWs].isWhitespace()) firstNonWs++
        if (firstNonWs >= lineEnd) return null // whitespace-only line

        var lastNonWs = lineEnd - 1
        while (lastNonWs > firstNonWs && code[lastNonWs].isWhitespace()) lastNonWs--

        // 3. Locate the offending token around the 1-based column reported by ast.parse()
        val rawColOffset = lineStart + (diagnostic.column - 1).coerceAtLeast(0)
        var anchor = rawColOffset.coerceIn(firstNonWs, lastNonWs)

        if (code[anchor].isWhitespace()) {
            // Prefer nearest non-whitespace token on the same line
            var right = anchor
            while (right <= lastNonWs && code[right].isWhitespace()) right++
            anchor = if (right <= lastNonWs) {
                right
            } else {
                var left = anchor
                while (left >= firstNonWs && code[left].isWhitespace()) left--
                left.coerceAtLeast(firstNonWs)
            }
        }

        val ch = code[anchor]
        val tokenStart: Int
        val tokenEndExclusive: Int
        if (ch.isLetterOrDigit() || ch == '_') {
            var s = anchor
            while (s > firstNonWs && (code[s - 1].isLetterOrDigit() || code[s - 1] == '_')) s--
            var e = anchor + 1
            while (e <= lastNonWs && (code[e].isLetterOrDigit() || code[e] == '_')) e++
            tokenStart = s
            tokenEndExclusive = e
        } else {
            // Compact non-word token (punctuation/operator), max 2 chars
            tokenStart = anchor
            tokenEndExclusive = (anchor + 1).coerceAtMost(lastNonWs + 1)
        }

        if (tokenStart in 0 until tokenEndExclusive && tokenEndExclusive <= code.length) {
            tokenStart until tokenEndExclusive
        } else {
            null
        }
    } catch (_: Exception) {
        null
    }

    private val BLOCK_HEADER_REGEX = Regex(
        """^\s*(?:(?:async\s+)?(?:def|for|with)\b.*|(?:if|elif|while|class)\b.+|else|try|finally|except(?:\b.*)?):\s*(?:#.*)?$"""
    )

    private fun shouldSuppressIncompleteBlock(
        lines: List<String>,
        targetLineIdx: Int,
        activeLineIndex0: Int,
        diagnostic: SyntaxDiagnostic
    ): Boolean {
        val safeActive = activeLineIndex0.coerceIn(0, lines.lastIndex)
        val activeLine = lines[safeActive]
        val msgLower = diagnostic.message.lowercase()
        val isIncompleteBlockMsg = msgLower.contains("expected an indented block") ||
            msgLower.contains("unexpected eof") ||
            msgLower.contains("incomplete input") ||
            msgLower.contains("expected 'except' or 'finally'")

        // Case A: Cursor is on a blank/whitespace line immediately following a block header
        if (activeLine.isBlank()) {
            var prevNonBlank = safeActive - 1
            while (prevNonBlank >= 0 && lines[prevNonBlank].isBlank()) prevNonBlank--
            if (prevNonBlank >= 0 && BLOCK_HEADER_REGEX.matches(lines[prevNonBlank])) {
                // Suppress when error points to that block header, the empty editing line, or right below it
                if (targetLineIdx in prevNonBlank..(safeActive + 1)) {
                    return true
                }
            }
        }

        // Case B: Cursor is directly on a block header line that was just typed (no body yet)
        if (isIncompleteBlockMsg && BLOCK_HEADER_REGEX.matches(activeLine) && targetLineIdx in safeActive..(safeActive + 1)) {
            return true
        }

        return false
    }

    private fun findLineCharRange(code: String, targetLine1Based: Int): IntRange? {
        var currentLine = 1
        var lineStart = 0
        for (idx in code.indices) {
            if (currentLine == targetLine1Based) {
                val nl = code.indexOf('\n', startIndex = lineStart)
                val lineEnd = if (nl < 0) code.length else nl
                return lineStart..lineEnd
            }
            if (code[idx] == '\n') {
                currentLine++
                lineStart = idx + 1
            }
        }
        if (currentLine == targetLine1Based && lineStart <= code.length) {
            return lineStart..code.length
        }
        return null
    }

    private fun scanString(code: String, startIndex: Int, limit: Int): Int {
        val quote = code[startIndex]
        val isTriple = startIndex + 2 < limit && code[startIndex + 1] == quote && code[startIndex + 2] == quote
        if (isTriple) {
            var i = startIndex + 3
            while (i < limit) {
                if (code[i] == '\\') {
                    i += 2
                    continue
                }
                if (i + 2 < limit && code[i] == quote && code[i + 1] == quote && code[i + 2] == quote) {
                    return i + 3
                }
                i++
            }
            return limit
        } else {
            var i = startIndex + 1
            while (i < limit) {
                if (code[i] == '\\') {
                    i += 2
                    continue
                }
                if (code[i] == quote) {
                    return i + 1
                }
                if (code[i] == '\n') {
                    return i
                }
                i++
            }
            return limit
        }
    }
}

/**
 * Zero-recomputation VisualTransformation backed by asynchronously debounced,
 * viewport-restricted highlighted text computed off the main UI thread.
 */
class CachedPythonVisualTransformation(
    private val getCachedHighlight: () -> AnnotatedString?
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val cached = getCachedHighlight()
        val output = if (cached != null && cached.text == text.text) {
            cached
        } else {
            text
        }
        return TransformedText(
            text = output,
            offsetMapping = OffsetMapping.Identity
        )
    }
}
