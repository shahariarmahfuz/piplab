package com.example.ui.editor

/**
 * Safe, 100% offline 1-tap Python code formatter.
 * - Normalizes CRLF/CR line endings to LF
 * - Converts indentation tabs to spaces ([tabSize], default 4)
 * - Trims trailing whitespace on every line
 * - Normalizes basic binary operator spacing (`==`, `!=`, `<=`, `>=`, `+=`, `-=`, `*=`, `/=`, `=`, `,`)
 *   while strictly preserving string literals (single, double, triple, f-strings), comments,
 *   and keyword-argument defaults inside parentheses.
 */
object PythonCodeFormatter {

    fun format(code: String, tabSize: Int = 4): String {
        if (code.isEmpty()) return code
        val normalized = code.replace("\r\n", "\n").replace("\r", "\n")
        val indentUnit = " ".repeat(tabSize.coerceIn(2, 4))
        val lines = normalized.split("\n")
        val formattedLines = ArrayList<String>(lines.size)

        var inTripleQuote: Char? = null

        for (rawLine in lines) {
            if (inTripleQuote != null) {
                // Inside a multiline triple-quoted string: keep contents untouched
                formattedLines.add(rawLine)
                inTripleQuote = updateTripleQuoteState(rawLine, inTripleQuote)
                continue
            }

            val trimmedRight = rawLine.trimEnd(' ', '\t')
            if (trimmedRight.isEmpty()) {
                formattedLines.add("")
                continue
            }

            // Convert leading tabs to spaces
            var idx = 0
            val indentBuilder = StringBuilder()
            while (idx < trimmedRight.length && (trimmedRight[idx] == ' ' || trimmedRight[idx] == '\t')) {
                if (trimmedRight[idx] == '\t') indentBuilder.append(indentUnit)
                else indentBuilder.append(' ')
                idx++
            }

            val body = trimmedRight.substring(idx)
            val (formattedBody, nextTriple) = formatCodeLineBody(body, indentUnit)
            inTripleQuote = nextTriple
            formattedLines.add(indentBuilder.toString() + formattedBody.trimEnd(' ', '\t'))
        }

        // Collapse excessive trailing blank lines to at most 1 trailing newline
        while (formattedLines.size > 1 && formattedLines.last().isEmpty() && formattedLines[formattedLines.lastIndex - 1].isEmpty()) {
            formattedLines.removeAt(formattedLines.lastIndex)
        }

        return formattedLines.joinToString("\n")
    }

    private fun updateTripleQuoteState(line: String, activeQuote: Char): Char? {
        var i = 0
        var active: Char? = activeQuote
        while (i < line.length) {
            if (line[i] == '\\') {
                i += 2
                continue
            }
            if (active != null &&
                i + 2 < line.length &&
                line[i] == active &&
                line[i + 1] == active &&
                line[i + 2] == active
            ) {
                active = null
                i += 3
                continue
            }
            i++
        }
        return active
    }

    private fun formatCodeLineBody(body: String, tabSpaces: String): Pair<String, Char?> {
        val out = StringBuilder(body.length + 12)
        val n = body.length
        var i = 0
        var parenDepth = 0
        var inString: Char? = null
        var inTriple: Char? = null

        while (i < n) {
            val ch = body[i]

            // Handle triple-quoted string
            if (inTriple != null) {
                out.append(ch)
                if (ch == '\\' && i + 1 < n) {
                    out.append(body[i + 1])
                    i += 2
                    continue
                }
                if (i + 2 < n && ch == inTriple && body[i + 1] == inTriple && body[i + 2] == inTriple) {
                    out.append(body[i + 1]).append(body[i + 2])
                    inTriple = null
                    i += 3
                    continue
                }
                i++
                continue
            }

            // Handle single/double quoted string
            if (inString != null) {
                out.append(ch)
                if (ch == '\\' && i + 1 < n) {
                    out.append(body[i + 1])
                    i += 2
                    continue
                }
                if (ch == inString) {
                    inString = null
                }
                i++
                continue
            }

            // Start of comment -> copy rest of line verbatim (preserving spacing before #)
            if (ch == '#') {
                out.append(body, i, n)
                break
            }

            // Start of triple-quoted string
            if ((ch == '"' || ch == '\'') && i + 2 < n && body[i + 1] == ch && body[i + 2] == ch) {
                inTriple = ch
                out.append(ch).append(ch).append(ch)
                i += 3
                continue
            }

            // Start of single/double quoted string
            if (ch == '"' || ch == '\'') {
                inString = ch
                out.append(ch)
                i++
                continue
            }

            // Inline tab inside code -> space
            if (ch == '\t') {
                out.append(tabSpaces)
                i++
                continue
            }

            if (ch == '(' || ch == '[' || ch == '{') {
                parenDepth++
                out.append(ch)
                i++
                continue
            }
            if (ch == ')' || ch == ']' || ch == '}') {
                if (parenDepth > 0) parenDepth--
                out.append(ch)
                i++
                continue
            }

            // Comma spacing: ensure single space after comma when followed by non-space/non-closer
            if (ch == ',') {
                out.append(',')
                val next = body.getOrNull(i + 1)
                if (next != null && next != ' ' && next != '\t' && next != ')' && next != ']' && next != '}') {
                    out.append(' ')
                }
                i++
                continue
            }

            // Two-char comparison / augmented assignment operators: ==, !=, <=, >=, +=, -=, *=, /=, %=
            if (i + 1 < n) {
                val two = body.substring(i, i + 2)
                if (two in TWO_CHAR_SPACED_OPS) {
                    ensureSingleSpaceBefore(out)
                    out.append(two)
                    i += 2
                    while (i < n && body[i] == ' ') i++
                    if (i < n) out.append(' ')
                    continue
                }
            }

            // Single '=' assignment at top-level (parenDepth == 0) — leave keyword args inside () untouched
            if (ch == '=' && parenDepth == 0) {
                val prevNonSpace = lastNonSpaceChar(out)
                val next = body.getOrNull(i + 1)
                if (prevNonSpace != '=' && prevNonSpace != '!' && prevNonSpace != '<' && prevNonSpace != '>' &&
                    prevNonSpace != ':' && next != '='
                ) {
                    ensureSingleSpaceBefore(out)
                    out.append('=')
                    i++
                    while (i < n && body[i] == ' ') i++
                    if (i < n) out.append(' ')
                    continue
                }
            }

            out.append(ch)
            i++
        }

        return out.toString() to inTriple
    }

    private fun ensureSingleSpaceBefore(sb: StringBuilder) {
        while (sb.isNotEmpty() && sb[sb.length - 1] == ' ') {
            sb.deleteCharAt(sb.length - 1)
        }
        if (sb.isNotEmpty()) {
            sb.append(' ')
        }
    }

    private fun lastNonSpaceChar(sb: StringBuilder): Char? {
        for (i in sb.length - 1 downTo 0) {
            if (sb[i] != ' ') return sb[i]
        }
        return null
    }

    private val TWO_CHAR_SPACED_OPS = setOf("==", "!=", "<=", ">=", "+=", "-=", "*=", "/=", "%=")
}
