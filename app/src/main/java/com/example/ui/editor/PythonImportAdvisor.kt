package com.example.ui.editor

import com.example.model.ImportHint

/**
 * 100% offline, fast background analyzer for:
 * 1. Missing standard library imports when calling `math.`, `random.`, `json.`, `os.`, `sys.`,
 *    `datetime.`, `time.`, `re.`, etc.
 * 2. Missing third-party packages imported via `import <pkg>` or `from <pkg> import ...`
 *    that aren't in Python stdlib, local workspace files, or installed micropip packages.
 */
object PythonImportAdvisor {

    val AUTO_DETECT_STDLIB_MODULES: Set<String> = setOf(
        "math", "random", "json", "os", "sys", "datetime", "time", "re",
        "collections", "itertools", "functools", "pathlib", "statistics",
        "string", "csv", "hashlib", "base64", "uuid", "urllib"
    )

    // Core Python 3.12 standard library modules so we never prompt to pip-install stdlib modules
    private val PYTHON_STDLIB_MODULES: Set<String> = AUTO_DETECT_STDLIB_MODULES + setOf(
        "abc", "argparse", "array", "ast", "asyncio", "bisect", "builtins", "calendar",
        "cmath", "code", "codecs", "codeop", "colorsys", "concurrent", "configparser",
        "contextlib", "copy", "ctypes", "dataclasses", "decimal", "difflib", "dis",
        "email", "enum", "errno", "faulthandler", "fileinput", "fnmatch", "fractions",
        "ftplib", "gc", "getopt", "getpass", "gettext", "glob", "gzip", "heapq", "hmac",
        "html", "http", "imaplib", "importlib", "inspect", "io", "ipaddress", "keyword",
        "linecache", "locale", "logging", "lzma", "mailbox", "mimetypes", "mmap",
        "multiprocessing", "numbers", "operator", "optparse", "pdb", "pickle", "pkgutil",
        "platform", "plistlib", "pprint", "profile", "pstats", "queue", "quopri", "reprlib",
        "runpy", "sched", "secrets", "select", "selectors", "shelve", "shlex", "shutil",
        "signal", "site", "smtplib", "socket", "socketserver", "sqlite3", "ssl", "stat",
        "struct", "subprocess", "sysconfig", "tarfile", "tempfile", "textwrap", "threading",
        "timeit", "tkinter", "token", "tokenize", "tomllib", "trace", "traceback", "tracemalloc",
        "turtle", "types", "typing", "unicodedata", "unittest", "venv", "warnings", "wave",
        "weakref", "webbrowser", "xml", "xmlrpc", "zipfile", "zipimport", "zlib",
        "__future__", "js", "pyodide", "micropip"
    )

    private val IMPORT_STMT_REGEX = Regex("""^\s*import\s+([A-Za-z0-9_.,\s]+)""")
    private val FROM_IMPORT_REGEX = Regex("""^\s*from\s+([A-Za-z_][A-Za-z0-9_.]*)\s+import\b""")
    private val ASSIGNED_VAR_REGEX = Regex("""^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=""")
    private val MODULE_CALL_REGEX = Regex("""(?<![A-Za-z0-9_.])([A-Za-z_][A-Za-z0-9_]*)\s*\.""")

    fun analyze(
        code: String,
        workspaceFileNames: Set<String>,
        installedPackageNames: Set<String>
    ): List<ImportHint> {
        if (code.isBlank()) return emptyList()

        val importedModules = HashSet<String>()
        val localDefinedNames = HashSet<String>()
        val importedThirdParty = LinkedHashSet<String>()

        val localModuleStems = workspaceFileNames
            .map { it.removeSuffix(".py").lowercase() }
            .toSet()

        val installedLower = installedPackageNames
            .map { normalizePkgName(it) }
            .toSet()

        val cleanedLines = stripStringsAndCommentsByLine(code)

        for (line in cleanedLines) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue

            FROM_IMPORT_REGEX.find(trimmed)?.let { match ->
                val rootMod = match.groupValues[1].substringBefore(".")
                importedModules.add(rootMod)
                if (!isStdlibOrLocal(rootMod, localModuleStems)) {
                    importedThirdParty.add(rootMod)
                }
                continue
            }

            IMPORT_STMT_REGEX.find(trimmed)?.let { match ->
                match.groupValues[1].split(",").forEach { part ->
                    val tokens = part.trim().split(Regex("""\s+as\s+"""))
                    val rootMod = tokens[0].trim().substringBefore(".")
                    val alias = if (tokens.size == 2) tokens[1].trim() else rootMod
                    if (rootMod.isNotEmpty()) {
                        importedModules.add(rootMod)
                        importedModules.add(alias)
                        if (!isStdlibOrLocal(rootMod, localModuleStems)) {
                            importedThirdParty.add(rootMod)
                        }
                    }
                }
                continue
            }

            ASSIGNED_VAR_REGEX.find(trimmed)?.let { match ->
                localDefinedNames.add(match.groupValues[1])
            }
        }

        val hints = mutableListOf<ImportHint>()

        // 1. Detect unimported common stdlib calls (e.g. math.sqrt, random.randint, json.dumps)
        val missingStdlib = LinkedHashSet<String>()
        for (line in cleanedLines) {
            if (line.trimStart().startsWith("import ") || line.trimStart().startsWith("from ")) continue
            MODULE_CALL_REGEX.findAll(line).forEach { match ->
                val candidate = match.groupValues[1]
                if (candidate in AUTO_DETECT_STDLIB_MODULES &&
                    candidate !in importedModules &&
                    candidate !in localDefinedNames
                ) {
                    missingStdlib.add(candidate)
                }
            }
        }
        missingStdlib.take(3).forEach { mod ->
            hints.add(ImportHint.AddStdlibImport(moduleName = mod))
        }

        // 2. Detect imported third-party packages not currently installed
        if (installedPackageNames.isNotEmpty()) {
            importedThirdParty.forEach { mod ->
                val pipName = PythonErrorDoctor.resolvePipPackageName(mod)
                val normalizedMod = normalizePkgName(mod)
                val normalizedPip = normalizePkgName(pipName)
                if (normalizedMod !in installedLower && normalizedPip !in installedLower) {
                    hints.add(
                        ImportHint.InstallThirdPartyPackage(
                            moduleName = mod,
                            pipPackageName = pipName
                        )
                    )
                }
            }
        }

        return hints
    }

    /**
     * Inserts `import <module>` cleanly near the top of the file (after shebang / encoding
     * comments or `__future__` imports).
     */
    fun insertImportAtTop(code: String, moduleName: String): String {
        val importLine = "import $moduleName"
        val lines = code.split("\n").toMutableList()
        // Avoid duplicates
        if (lines.any { it.trim() == importLine }) return code

        var insertIndex = 0
        while (insertIndex < lines.size) {
            val t = lines[insertIndex].trim()
            if (t.startsWith("#!") ||
                t.startsWith("# -*-") ||
                t.startsWith("from __future__ import")
            ) {
                insertIndex++
            } else {
                break
            }
        }

        lines.add(insertIndex, importLine)
        // Add a clean blank line if the next line isn't already blank or another import
        val next = lines.getOrNull(insertIndex + 1)?.trim()
        if (next != null && next.isNotEmpty() && !next.startsWith("import ") && !next.startsWith("from ")) {
            lines.add(insertIndex + 1, "")
        }
        return lines.joinToString("\n")
    }

    private fun isStdlibOrLocal(moduleName: String, localModuleStems: Set<String>): Boolean {
        val lower = moduleName.lowercase()
        return moduleName in PYTHON_STDLIB_MODULES ||
            lower in PYTHON_STDLIB_MODULES ||
            lower in localModuleStems
    }

    private fun normalizePkgName(name: String): String =
        name.trim().lowercase().replace('_', '-')

    /**
     * Replaces string literals and comments with spaces while preserving line structure
     * so regex scans never trigger on text inside strings or comments.
     */
    private fun stripStringsAndCommentsByLine(code: String): List<String> {
        val sb = StringBuilder(code.length)
        val n = code.length
        var i = 0
        var inTriple: Char? = null
        var inSingleLineString: Char? = null

        while (i < n) {
            val c = code[i]
            if (inTriple != null) {
                if (c == '\n') {
                    sb.append('\n')
                    i++
                } else if (c == '\\') {
                    sb.append("  ")
                    i += 2
                } else if (i + 2 < n && c == inTriple && code[i + 1] == inTriple && code[i + 2] == inTriple) {
                    inTriple = null
                    sb.append("   ")
                    i += 3
                } else {
                    sb.append(' ')
                    i++
                }
                continue
            }
            if (inSingleLineString != null) {
                if (c == '\n') {
                    inSingleLineString = null
                    sb.append('\n')
                    i++
                } else if (c == '\\') {
                    sb.append("  ")
                    i += 2
                } else if (c == inSingleLineString) {
                    inSingleLineString = null
                    sb.append(' ')
                    i++
                } else {
                    sb.append(' ')
                    i++
                }
                continue
            }

            if (c == '#') {
                while (i < n && code[i] != '\n') i++
                continue
            }
            if ((c == '"' || c == '\'') && i + 2 < n && code[i + 1] == c && code[i + 2] == c) {
                inTriple = c
                sb.append("   ")
                i += 3
                continue
            }
            if (c == '"' || c == '\'') {
                inSingleLineString = c
                sb.append(' ')
                i++
                continue
            }
            sb.append(c)
            i++
        }
        return sb.toString().split("\n")
    }
}
