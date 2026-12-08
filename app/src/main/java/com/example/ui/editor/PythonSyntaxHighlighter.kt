package com.example.ui.editor

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import com.example.ui.theme.SyntaxColors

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
        "IndexError", "RuntimeError", "ZeroDivisionError", "ImportError"
    )

    private val OPERATORS = setOf(
        '+', '-', '*', '/', '%', '=', '<', '>', '!', '&', '|', '^', '~',
        ':', '(', ')', '[', ']', '{', '}'
    )

    private val keywordStyle = SpanStyle(color = SyntaxColors.Keyword, fontWeight = FontWeight.SemiBold)
    private val builtinStyle = SpanStyle(color = SyntaxColors.Builtin)
    private val functionStyle = SpanStyle(color = SyntaxColors.Function)
    private val stringStyle = SpanStyle(color = SyntaxColors.String)
    private val numberStyle = SpanStyle(color = SyntaxColors.Number)
    private val commentStyle = SpanStyle(color = SyntaxColors.Comment, fontStyle = FontStyle.Italic)
    private val decoratorStyle = SpanStyle(color = SyntaxColors.Decorator, fontWeight = FontWeight.Medium)
    private val operatorStyle = SpanStyle(color = SyntaxColors.Operator)

    fun highlight(code: String): AnnotatedString {
        if (code.isEmpty()) return AnnotatedString("")
        val builder = AnnotatedString.Builder(code)
        val n = code.length
        var i = 0
        var prevKeyword = ""

        while (i < n) {
            val ch = code[i]

            // 1. Line Comment
            if (ch == '#') {
                val start = i
                while (i < n && code[i] != '\n') i++
                builder.addStyle(commentStyle, start, i)
                continue
            }

            // 2. String prefix (f, r, b, u, fr, rf, br, rb) followed by quote
            if ((ch == 'f' || ch == 'F' || ch == 'r' || ch == 'R' || ch == 'b' || ch == 'B' || ch == 'u' || ch == 'U') &&
                i + 1 < n
            ) {
                val next = code[i + 1]
                val prefixLen = when {
                    next == '"' || next == '\'' -> 1
                    (next == 'f' || next == 'F' || next == 'r' || next == 'R' || next == 'b' || next == 'B') &&
                        i + 2 < n && (code[i + 2] == '"' || code[i + 2] == '\'') -> 2
                    else -> 0
                }
                if (prefixLen > 0) {
                    val start = i
                    i += prefixLen
                    i = scanString(code, i)
                    builder.addStyle(stringStyle, start, i)
                    prevKeyword = ""
                    continue
                }
            }

            // 3. String literal (single, double, or triple quoted)
            if (ch == '"' || ch == '\'') {
                val start = i
                i = scanString(code, i)
                builder.addStyle(stringStyle, start, i)
                prevKeyword = ""
                continue
            }

            // 4. Decorator (@name)
            if (ch == '@') {
                val start = i
                i++
                while (i < n && (code[i].isLetterOrDigit() || code[i] == '_' || code[i] == '.')) i++
                builder.addStyle(decoratorStyle, start, i)
                prevKeyword = ""
                continue
            }

            // 5. Numeric literal
            if (ch.isDigit() || (ch == '.' && i + 1 < n && code[i + 1].isDigit())) {
                val start = i
                if (ch == '0' && i + 1 < n && (code[i + 1] == 'x' || code[i + 1] == 'X' || code[i + 1] == 'b' || code[i + 1] == 'B' || code[i + 1] == 'o' || code[i + 1] == 'O')) {
                    i += 2
                    while (i < n && (code[i].isLetterOrDigit() || code[i] == '_')) i++
                } else {
                    while (i < n && (code[i].isDigit() || code[i] == '_' || code[i] == '.')) i++
                    if (i < n && (code[i] == 'e' || code[i] == 'E')) {
                        i++
                        if (i < n && (code[i] == '+' || code[i] == '-')) i++
                        while (i < n && (code[i].isDigit() || code[i] == '_')) i++
                    }
                }
                builder.addStyle(numberStyle, start, i)
                prevKeyword = ""
                continue
            }

            // 6. Identifiers, Keywords, Builtins, Functions, Classes
            if (ch.isLetter() || ch == '_') {
                val start = i
                while (i < n && (code[i].isLetterOrDigit() || code[i] == '_')) i++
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
                        while (look < n && code[look] == ' ') look++
                        if (look < n && code[look] == '(') {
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

        return builder.toAnnotatedString()
    }

    private fun scanString(code: String, startIndex: Int): Int {
        val n = code.length
        val quote = code[startIndex]
        val isTriple = startIndex + 2 < n && code[startIndex + 1] == quote && code[startIndex + 2] == quote
        if (isTriple) {
            var i = startIndex + 3
            while (i < n) {
                if (code[i] == '\\') {
                    i += 2
                    continue
                }
                if (i + 2 < n && code[i] == quote && code[i + 1] == quote && code[i + 2] == quote) {
                    return i + 3
                }
                i++
            }
            return n
        } else {
            var i = startIndex + 1
            while (i < n) {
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
            return n
        }
    }
}

class PythonVisualTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        return TransformedText(
            text = PythonSyntaxHighlighter.highlight(text.text),
            offsetMapping = OffsetMapping.Identity
        )
    }
}
