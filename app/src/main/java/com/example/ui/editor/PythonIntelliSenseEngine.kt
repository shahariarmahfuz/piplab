package com.example.ui.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.example.model.CompletionItem
import com.example.model.CompletionKind

/**
 * Fast, 100% offline, low-overhead Python IntelliSense engine.
 * Suggests Python keywords, built-in functions, common stdlib attributes (after `mod.`),
 * and local symbols dynamically parsed from the active script.
 */
object PythonIntelliSenseEngine {

    private val KEYWORDS = listOf(
        "def", "class", "return", "import", "from", "as", "if", "elif", "else",
        "for", "while", "break", "continue", "pass", "try", "except", "finally",
        "with", "raise", "yield", "lambda", "async", "await", "global", "nonlocal",
        "assert", "del", "in", "is", "not", "and", "or", "True", "False", "None",
        "match", "case"
    )

    private val BUILTIN_FUNCTIONS = listOf(
        "print" to "print(*values, sep=' ', end='\\n')",
        "input" to "input(prompt='') -> str",
        "len" to "len(obj) -> int",
        "range" to "range(start, stop[, step])",
        "int" to "int(x=0, base=10) -> int",
        "float" to "float(x=0.0) -> float",
        "str" to "str(obj='') -> str",
        "bool" to "bool(x=False) -> bool",
        "list" to "list(iterable=()) -> list",
        "dict" to "dict(**kwargs) -> dict",
        "set" to "set(iterable=()) -> set",
        "tuple" to "tuple(iterable=()) -> tuple",
        "enumerate" to "enumerate(iterable, start=0)",
        "zip" to "zip(*iterables)",
        "sorted" to "sorted(iterable, key=None, reverse=False)",
        "reversed" to "reversed(seq)",
        "sum" to "sum(iterable, start=0)",
        "min" to "min(iterable, *[, key])",
        "max" to "max(iterable, *[, key])",
        "abs" to "abs(x)",
        "round" to "round(number[, ndigits])",
        "pow" to "pow(base, exp[, mod])",
        "open" to "open(file, mode='r', encoding='utf-8')",
        "type" to "type(obj)",
        "isinstance" to "isinstance(obj, classinfo) -> bool",
        "map" to "map(func, *iterables)",
        "filter" to "filter(func, iterable)",
        "any" to "any(iterable) -> bool",
        "all" to "all(iterable) -> bool",
        "dir" to "dir([obj])",
        "help" to "help([obj])",
        "format" to "format(value[, spec])",
        "chr" to "chr(i) -> str",
        "ord" to "ord(c) -> int",
        "hex" to "hex(x) -> str",
        "bin" to "bin(x) -> str"
    )

    private val STDLIB_MEMBERS: Map<String, List<Pair<String, String>>> = mapOf(
        "math" to listOf(
            "sqrt()" to "Square root",
            "pi" to "3.14159...",
            "e" to "Euler's number",
            "floor()" to "Floor integer",
            "ceil()" to "Ceiling integer",
            "sin()" to "Sine (radians)",
            "cos()" to "Cosine (radians)",
            "tan()" to "Tangent (radians)",
            "log()" to "Natural log",
            "pow()" to "Power x**y",
            "factorial()" to "n!",
            "gcd()" to "Greatest common divisor"
        ),
        "random" to listOf(
            "randint()" to "Random int in [a, b]",
            "choice()" to "Random item from seq",
            "shuffle()" to "Shuffle list in place",
            "random()" to "Float in [0.0, 1.0)",
            "uniform()" to "Float in [a, b]",
            "sample()" to "k unique items",
            "seed()" to "Set RNG seed"
        ),
        "json" to listOf(
            "loads()" to "Parse JSON string",
            "dumps()" to "Serialize to JSON string",
            "load()" to "Read JSON from file",
            "dump()" to "Write JSON to file"
        ),
        "os" to listOf(
            "listdir()" to "List directory entries",
            "getcwd()" to "Current working dir",
            "makedirs()" to "Create directories",
            "remove()" to "Delete file",
            "path" to "os.path submodule",
            "environ" to "Environment variables"
        ),
        "sys" to listOf(
            "version" to "Python version string",
            "argv" to "Command-line arguments",
            "exit()" to "Exit script",
            "path" to "Module search path",
            "stdout" to "Standard output stream"
        ),
        "time" to listOf(
            "sleep()" to "Pause execution (sec)",
            "time()" to "Unix epoch seconds",
            "perf_counter()" to "High-res timer"
        ),
        "datetime" to listOf(
            "datetime" to "Date & time class",
            "date" to "Calendar date class",
            "timedelta" to "Duration difference"
        ),
        "re" to listOf(
            "search()" to "Search pattern anywhere",
            "match()" to "Match at start",
            "findall()" to "All matches as list",
            "sub()" to "Replace pattern matches"
        )
    )

    private val DEF_REGEX = Regex("""^\s*(?:async\s+)?def\s+([A-Za-z_][A-Za-z0-9_]*)\s*\(([^)]*)\)""")
    private val CLASS_REGEX = Regex("""^\s*class\s+([A-Za-z_][A-Za-z0-9_]*)""")
    private val IMPORT_REGEX = Regex("""^\s*import\s+([A-Za-z0-9_.,\s]+)""")
    private val FROM_IMPORT_REGEX = Regex("""^\s*from\s+([A-Za-z0-9_.]+)\s+import\s+([A-Za-z0-9_.,\s*]+)""")
    private val ASSIGN_REGEX = Regex("""^\s*([A-Za-z_][A-Za-z0-9_]*(?:\s*,\s*[A-Za-z_][A-Za-z0-9_]*)*)\s*(?::[^=]+)?=(?!=)""")
    private val FOR_VAR_REGEX = Regex("""^\s*(?:async\s+)?for\s+([A-Za-z_][A-Za-z0-9_]*(?:\s*,\s*[A-Za-z_][A-Za-z0-9_]*)*)\s+in\b""")

    data class CompletionContext(
        val prefix: String,
        val replaceStart: Int,
        val replaceEnd: Int,
        val ownerObject: String? = null
    )

    /**
     * Computes autocomplete suggestions for [code] at [cursor].
     * Pure CPU function designed to run on Dispatchers.Default.
     */
    fun getCompletions(
        code: String,
        cursor: Int,
        maxResults: Int = 14
    ): Pair<CompletionContext?, List<CompletionItem>> {
        val safeCursor = cursor.coerceIn(0, code.length)
        if (safeCursor == 0) return null to emptyList()

        // Skip autocomplete inside strings or comments
        val lineCtx = SmartAutoPairEngine.analyzeLineContext(code, safeCursor)
        if (lineCtx.state != SmartAutoPairEngine.LineLexState.CODE) {
            return null to emptyList()
        }

        // Walk backward to find identifier prefix
        var start = safeCursor
        while (start > 0 && isIdentChar(code[start - 1])) {
            start--
        }
        val prefix = code.substring(start, safeCursor)

        // Check for dot-member completion (e.g., math.sq| or math.|)
        if (start > 0 && code[start - 1] == '.') {
            var ownerStart = start - 1
            while (ownerStart > 0 && isIdentChar(code[ownerStart - 1])) {
                ownerStart--
            }
            val owner = code.substring(ownerStart, start - 1)
            if (owner.isNotEmpty()) {
                val members = STDLIB_MEMBERS[owner]
                if (members != null) {
                    val lower = prefix.lowercase()
                    val filtered = members
                        .filter { lower.isEmpty() || it.first.lowercase().startsWith(lower) }
                        .take(maxResults)
                        .map { (member, detail) ->
                            val isCall = member.endsWith("()")
                            CompletionItem(
                                label = member,
                                insertText = member,
                                kind = if (isCall) CompletionKind.FUNCTION else CompletionKind.VARIABLE,
                                detail = "$owner · $detail",
                                cursorBackOffset = if (isCall) 1 else 0
                            )
                        }
                    if (filtered.isNotEmpty()) {
                        return CompletionContext(prefix, start, safeCursor, owner) to filtered
                    }
                }
            }
            return null to emptyList()
        }

        // Require at least 1 character (and not purely digits) for general completion
        if (prefix.isEmpty() || prefix[0].isDigit()) {
            return null to emptyList()
        }

        val lowerPrefix = prefix.lowercase()
        val results = LinkedHashMap<String, CompletionItem>()

        // 1. Parse local script symbols (highest relevance)
        parseLocalSymbols(code).forEach { item ->
            val nameLower = item.label.removeSuffix("()").lowercase()
            if (nameLower != lowerPrefix && nameLower.startsWith(lowerPrefix)) {
                results.putIfAbsent(item.label, item)
            }
        }

        // 2. Python Keywords
        KEYWORDS.forEach { kw ->
            val kwLower = kw.lowercase()
            if (kwLower != lowerPrefix && kwLower.startsWith(lowerPrefix)) {
                val trailingSpace = if (kw in setOf("def", "class", "import", "from", "return", "if", "elif", "for", "while", "with", "raise", "assert", "del", "as", "in", "is", "not", "and", "or")) " " else ""
                results.putIfAbsent(
                    kw,
                    CompletionItem(
                        label = kw,
                        insertText = kw + trailingSpace,
                        kind = CompletionKind.KEYWORD,
                        detail = "keyword"
                    )
                )
            }
        }

        // 3. Built-in functions
        BUILTIN_FUNCTIONS.forEach { (fn, sig) ->
            val fnLower = fn.lowercase()
            if (fnLower != lowerPrefix && fnLower.startsWith(lowerPrefix)) {
                results.putIfAbsent(
                    "$fn()",
                    CompletionItem(
                        label = "$fn()",
                        insertText = "$fn()",
                        kind = CompletionKind.BUILTIN,
                        detail = sig,
                        cursorBackOffset = 1
                    )
                )
            }
        }

        // 4. Substring fallback if prefix >= 2 and few startsWith hits
        if (prefix.length >= 2 && results.size < 6) {
            BUILTIN_FUNCTIONS.forEach { (fn, sig) ->
                val fnLower = fn.lowercase()
                if (fnLower.contains(lowerPrefix) && !fnLower.startsWith(lowerPrefix)) {
                    results.putIfAbsent(
                        "$fn()",
                        CompletionItem(
                            label = "$fn()",
                            insertText = "$fn()",
                            kind = CompletionKind.BUILTIN,
                            detail = sig,
                            cursorBackOffset = 1
                        )
                    )
                }
            }
        }

        val list = results.values.take(maxResults)
        return if (list.isEmpty()) {
            null to emptyList()
        } else {
            CompletionContext(prefix, start, safeCursor) to list
        }
    }

    /**
     * Applies a selected [CompletionItem] to [current] TextFieldValue cleanly,
     * avoiding duplicate parentheses if `(` already follows the cursor.
     */
    fun applyCompletion(
        current: TextFieldValue,
        context: CompletionContext,
        item: CompletionItem
    ): TextFieldValue {
        val text = current.text
        val start = context.replaceStart.coerceIn(0, text.length)
        val end = context.replaceEnd.coerceIn(start, text.length)
        val afterChar = text.getOrNull(end)

        var insertText = item.insertText
        var backOffset = item.cursorBackOffset

        // Don't double-insert () if user already has '(' right after cursor
        if (insertText.endsWith("()") && afterChar == '(') {
            insertText = insertText.removeSuffix("()")
            backOffset = 0
        }

        val updated = buildString(text.length - (end - start) + insertText.length) {
            append(text, 0, start)
            append(insertText)
            append(text, end, text.length)
        }
        val newCursor = (start + insertText.length - backOffset).coerceIn(0, updated.length)
        return TextFieldValue(
            text = updated,
            selection = TextRange(newCursor),
            composition = null
        )
    }

    private fun parseLocalSymbols(code: String): List<CompletionItem> {
        val items = mutableListOf<CompletionItem>()
        val seen = HashSet<String>()

        code.lineSequence().forEach { line ->
            val trimmed = line.trimStart()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) return@forEach

            DEF_REGEX.find(line)?.let { match ->
                val name = match.groupValues[1]
                val params = match.groupValues[2].trim()
                if (seen.add("fn:$name")) {
                    items.add(
                        CompletionItem(
                            label = "$name()",
                            insertText = "$name()",
                            kind = CompletionKind.FUNCTION,
                            detail = "def $name($params)",
                            cursorBackOffset = if (params.isEmpty()) 0 else 1
                        )
                    )
                }
                // Also extract function parameter names as local variables
                params.split(",").forEach { rawParam ->
                    val clean = rawParam.trim()
                        .removePrefix("*")
                        .removePrefix("*")
                        .substringBefore(":")
                        .substringBefore("=")
                        .trim()
                    if (clean.isNotEmpty() && clean != "self" && clean != "cls" && isValidIdent(clean)) {
                        if (seen.add("var:$clean")) {
                            items.add(CompletionItem(clean, clean, CompletionKind.VARIABLE, "param"))
                        }
                    }
                }
                return@forEach
            }

            CLASS_REGEX.find(line)?.let { match ->
                val name = match.groupValues[1]
                if (seen.add("cls:$name")) {
                    items.add(
                        CompletionItem(
                            label = name,
                            insertText = name,
                            kind = CompletionKind.CLASS,
                            detail = "class $name"
                        )
                    )
                }
                return@forEach
            }

            FROM_IMPORT_REGEX.find(line)?.let { match ->
                val mod = match.groupValues[1]
                val namesPart = match.groupValues[2]
                namesPart.split(",").forEach { chunk ->
                    val parts = chunk.trim().split(Regex("""\s+as\s+"""))
                    val symbol = (if (parts.size == 2) parts[1] else parts[0]).trim()
                    if (symbol != "*" && isValidIdent(symbol) && seen.add("mod:$symbol")) {
                        items.add(CompletionItem(symbol, symbol, CompletionKind.MODULE, "from $mod"))
                    }
                }
                return@forEach
            }

            IMPORT_REGEX.find(line)?.let { match ->
                match.groupValues[1].split(",").forEach { chunk ->
                    val parts = chunk.trim().split(Regex("""\s+as\s+"""))
                    val alias = (if (parts.size == 2) parts[1] else parts[0].substringBefore(".")).trim()
                    if (isValidIdent(alias) && seen.add("mod:$alias")) {
                        items.add(CompletionItem(alias, alias, CompletionKind.MODULE, "module"))
                    }
                }
                return@forEach
            }

            FOR_VAR_REGEX.find(line)?.let { match ->
                match.groupValues[1].split(",").forEach { raw ->
                    val v = raw.trim()
                    if (isValidIdent(v) && seen.add("var:$v")) {
                        items.add(CompletionItem(v, v, CompletionKind.VARIABLE, "loop var"))
                    }
                }
                return@forEach
            }

            ASSIGN_REGEX.find(line)?.let { match ->
                match.groupValues[1].split(",").forEach { raw ->
                    val v = raw.trim()
                    if (isValidIdent(v) && seen.add("var:$v")) {
                        items.add(CompletionItem(v, v, CompletionKind.VARIABLE, "local var"))
                    }
                }
            }
        }

        return items
    }

    private fun isIdentChar(ch: Char): Boolean = ch.isLetterOrDigit() || ch == '_'

    private fun isValidIdent(s: String): Boolean =
        s.isNotEmpty() && (s[0].isLetter() || s[0] == '_') && s.all { isIdentChar(it) }
}
