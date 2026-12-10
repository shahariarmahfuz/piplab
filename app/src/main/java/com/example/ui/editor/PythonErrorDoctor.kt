package com.example.ui.editor

import com.example.model.ErrorDiagnosis

/**
 * 100% offline Smart Error Doctor: parses Python tracebacks from stderr,
 * extracts the failing line/file, generates a plain 1-sentence beginner explanation,
 * and identifies missing pip packages for 1-tap installation.
 */
object PythonErrorDoctor {

    private val FILE_LINE_REGEX = Regex("""File "([^"]+)", line (\d+)""")
    private val EXCEPTION_LINE_REGEX = Regex("""^([A-Za-z_][A-Za-z0-9_]*(?:Error|Exception|Warning|Interrupt)):\s*(.*)$""")
    private val MODULE_NOT_FOUND_REGEX = Regex("""No module named ['"]([^'"]+)['"]""")
    private val NAME_NOT_DEFINED_REGEX = Regex("""name ['"]([^'"]+)['"] is not defined""")

    private val IMPORT_TO_PIP_NAME: Map<String, String> = mapOf(
        "pil" to "pillow",
        "cv2" to "opencv-python",
        "bs4" to "beautifulsoup4",
        "yaml" to "pyyaml",
        "sklearn" to "scikit-learn",
        "dateutil" to "python-dateutil",
        "dotenv" to "python-dotenv",
        "crypto" to "pycryptodome",
        "jwt" to "pyjwt",
        "attr" to "attrs",
        "docx" to "python-docx",
        "lxml" to "lxml"
    )

    fun analyzeTraceback(stderrText: String, activeFileName: String? = null): ErrorDiagnosis? {
        if (stderrText.isBlank()) return null

        val lines = stderrText.lines().map { it.trimEnd() }.filter { it.isNotBlank() }
        if (lines.isEmpty()) return null

        // Find the last exception line (e.g. "NameError: name 'x' is not defined")
        var errorType: String? = null
        var rawMessage = ""
        for (idx in lines.lastIndex downTo 0) {
            val trimmed = lines[idx].trim()
            val match = EXCEPTION_LINE_REGEX.find(trimmed)
            if (match != null) {
                errorType = match.groupValues[1]
                rawMessage = match.groupValues[2].trim()
                break
            }
            if (trimmed in STANDALONE_ERROR_NAMES) {
                errorType = trimmed
                rawMessage = ""
                break
            }
        }
        if (errorType == null) return null

        // Ignore user-initiated KeyboardInterrupt from Stop button
        if (errorType == "KeyboardInterrupt") return null

        // Prefer the last frame matching the active file, otherwise last frame overall
        val frames = FILE_LINE_REGEX.findAll(stderrText).toList()
        val chosenFrame = if (!activeFileName.isNullOrBlank()) {
            frames.lastOrNull { it.groupValues[1].endsWith(activeFileName) } ?: frames.lastOrNull()
        } else {
            frames.lastOrNull()
        }

        val failingFile = chosenFrame?.groupValues?.get(1)
        val failingLine = chosenFrame?.groupValues?.get(2)?.toIntOrNull()

        var missingModule: String? = null
        var installablePkg: String? = null
        if (errorType == "ModuleNotFoundError" || (errorType == "ImportError" && rawMessage.contains("No module named"))) {
            val rawMod = MODULE_NOT_FOUND_REGEX.find(rawMessage)?.groupValues?.get(1)
            if (!rawMod.isNullOrBlank()) {
                val rootMod = rawMod.substringBefore(".")
                missingModule = rootMod
                installablePkg = resolvePipPackageName(rootMod)
            }
        }

        val explanation = buildFriendlyExplanation(errorType, rawMessage, missingModule)

        return ErrorDiagnosis(
            errorType = errorType,
            rawMessage = rawMessage,
            friendlyExplanation = explanation,
            failingLine = failingLine,
            failingFile = failingFile,
            missingModule = missingModule,
            installablePackage = installablePkg
        )
    }

    fun resolvePipPackageName(moduleName: String): String {
        val root = moduleName.trim().substringBefore(".")
        return IMPORT_TO_PIP_NAME[root.lowercase()] ?: root
    }

    private fun buildFriendlyExplanation(
        errorType: String,
        rawMessage: String,
        missingModule: String?
    ): String {
        val lower = rawMessage.lowercase()
        return when (errorType) {
            "SyntaxError" -> when {
                lower.contains("expected ':'") ->
                    "You missed a colon ':' at the end of a block statement like if, for, while, def, or class."
                lower.contains("unterminated string") || lower.contains("eol while scanning") ->
                    "A quote around a string is missing its matching closing quote on this line."
                lower.contains("was never closed") || lower.contains("unexpected eof") ->
                    "An opening bracket or parenthesis ( [ { is missing its matching closing character."
                else ->
                    "Python couldn't read this line's grammar—check for a missing colon, bracket, comma, or quote."
            }

            "IndentationError", "TabError" ->
                "Code inside a block (after ':') must be indented consistently with 4 spaces; tap Format Code to align it."

            "NameError" -> {
                val missingName = NAME_NOT_DEFINED_REGEX.find(rawMessage)?.groupValues?.get(1)
                if (missingName != null) {
                    "'$missingName' isn't defined yet—check its spelling, capitalization, or assign/import it before use."
                } else {
                    "You used a variable or function name before defining or importing it—check for typos."
                }
            }

            "TypeError" -> when {
                lower.contains("not callable") ->
                    "You used parentheses '()' on a value that isn't a function (or overwrote a built-in name)."
                lower.contains("unsupported operand") || lower.contains("can only concatenate") ->
                    "You combined incompatible types (like adding a string and a number)—convert with str() or int()."
                lower.contains("positional argument") ->
                    "This function received the wrong number of arguments—check its parameter list."
                else ->
                    "An operation was applied to a value of the wrong type—verify types using str(), int(), or float()."
            }

            "IndexError" ->
                "You tried to access a list or string position that doesn't exist—remember Python indexes start at 0."

            "KeyError" ->
                "The key ${rawMessage.ifEmpty { "requested" }} isn't in that dictionary—use dict.get(key) for a safe lookup."

            "ZeroDivisionError" ->
                "You attempted to divide or take modulo by zero—check that the denominator is not 0 first."

            "ValueError" ->
                "A function received the right type but an invalid value (for example, int('abc') on non-numeric text)."

            "ModuleNotFoundError", "ImportError" ->
                if (missingModule != null) {
                    "The package '$missingModule' isn't installed yet—tap Install below to add it via pip."
                } else {
                    "Python couldn't find the imported module—check the module name or install it via Pip."
                }

            "AttributeError" ->
                "That object doesn't have the method or property you called—check the variable's type and spelling."

            "FileNotFoundError" ->
                "The requested file doesn't exist in your workspace—check the filename and path."

            "RecursionError" ->
                "A function called itself too many times without reaching a base case—add a stopping condition."

            else ->
                if (rawMessage.isNotBlank()) "$errorType: $rawMessage" else "Python stopped with a $errorType."
        }
    }

    private val STANDALONE_ERROR_NAMES = setOf(
        "SyntaxError", "IndentationError", "NameError", "TypeError",
        "IndexError", "KeyError", "ZeroDivisionError", "ValueError",
        "ModuleNotFoundError", "ImportError", "AttributeError", "EOFError"
    )
}
