package com.example.ui.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.example.model.ImportHint
import com.example.model.SymbolKind
import com.example.model.SyntaxDiagnostic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineIntelligenceTest {

    @Test
    fun errorDoctorParsesTracebackAndExplainsCommonErrors() {
        val traceback = """
            Traceback (most recent call last):
              File "/home/pyodide/main.py", line 14, in <module>
                print(total_score)
            NameError: name 'total_score' is not defined
        """.trimIndent()

        val diagnosis = PythonErrorDoctor.analyzeTraceback(traceback, activeFileName = "main.py")
        assertNotNull(diagnosis)
        assertEquals("NameError", diagnosis!!.errorType)
        assertEquals(14, diagnosis.failingLine)
        assertTrue(diagnosis.friendlyExplanation.contains("total_score"))
        assertNull(diagnosis.installablePackage)
    }

    @Test
    fun errorDoctorMapsMissingModuleToPipPackageName() {
        val traceback = """
            Traceback (most recent call last):
              File "/home/pyodide/app.py", line 2, in <module>
                import bs4
            ModuleNotFoundError: No module named 'bs4'
        """.trimIndent()

        val diagnosis = PythonErrorDoctor.analyzeTraceback(traceback, activeFileName = "app.py")
        assertNotNull(diagnosis)
        assertEquals("ModuleNotFoundError", diagnosis!!.errorType)
        assertEquals(2, diagnosis.failingLine)
        assertEquals("bs4", diagnosis.missingModule)
        assertEquals("beautifulsoup4", diagnosis.installablePackage)
    }

    @Test
    fun errorDoctorIgnoresUserStopKeyboardInterrupt() {
        val traceback = "KeyboardInterrupt: Execution stopped"
        assertNull(PythonErrorDoctor.analyzeTraceback(traceback, "main.py"))
    }

    @Test
    fun codeFormatterNormalizesSpacingTabsAndPreservesStrings() {
        val messy = "x=1+2   \n\tif x==3:\n\t\tmsg = \"a=b,c==d\"  # keep=comment\n\t\tprint(msg,sep='=')"
        val formatted = PythonCodeFormatter.format(messy, tabSize = 4)
        val expected = "x = 1+2\n    if x == 3:\n        msg = \"a=b,c==d\"  # keep=comment\n        print(msg, sep='=')"
        assertEquals(expected, formatted)
    }

    @Test
    fun importAdvisorDetectsMissingStdlibAndThirdPartyPackages() {
        val code = """
            import requests
            val = math.sqrt(16)
            pick = random.randint(1, 5)
            # os.listdir() inside comment should be ignored
            text = "json.dumps()"
        """.trimIndent()

        val hints = PythonImportAdvisor.analyze(
            code = code,
            workspaceFileNames = setOf("main.py"),
            installedPackageNames = setOf("micropip", "numpy")
        )

        assertTrue(hints.any { it is ImportHint.AddStdlibImport && it.moduleName == "math" })
        assertTrue(hints.any { it is ImportHint.AddStdlibImport && it.moduleName == "random" })
        assertFalse(hints.any { it is ImportHint.AddStdlibImport && it.moduleName == "os" })
        assertFalse(hints.any { it is ImportHint.AddStdlibImport && it.moduleName == "json" })
        assertTrue(hints.any { it is ImportHint.InstallThirdPartyPackage && it.pipPackageName == "requests" })

        val withImport = PythonImportAdvisor.insertImportAtTop("x = math.pi\n", "math")
        assertTrue(withImport.startsWith("import math\n"))
    }

    @Test
    fun intelliSenseSuggestsLocalSymbolsKeywordsBuiltinsAndStdlibMembers() {
        val code = """
            import math
            def compute_area(radius):
                return math.pi * radius * radius
            comp
        """.trimIndent()

        val (ctx, items) = PythonIntelliSenseEngine.getCompletions(code, code.length)
        assertNotNull(ctx)
        assertTrue(items.any { it.label == "compute_area()" })

        val dotCode = "import math\nmath.sq"
        val (dotCtx, dotItems) = PythonIntelliSenseEngine.getCompletions(dotCode, dotCode.length)
        assertNotNull(dotCtx)
        assertTrue(dotItems.any { it.label == "sqrt()" })

        val applied = PythonIntelliSenseEngine.applyCompletion(
            current = TextFieldValue(dotCode, TextRange(dotCode.length)),
            context = dotCtx!!,
            item = dotItems.first { it.label == "sqrt()" }
        )
        assertEquals("import math\nmath.sqrt()", applied.text)
        assertEquals(TextRange("import math\nmath.sqrt(".length), applied.selection)
    }

    @Test
    fun undoRedoManagerGroupsTypingAndSupportsForcedSnapshots() {
        val manager = EditorUndoRedoManager(groupWindowMs = 650L)
        val v0 = TextFieldValue("", TextRange(0))
        val v1 = TextFieldValue("a", TextRange(1))
        val v2 = TextFieldValue("ab", TextRange(2))
        val v3 = TextFieldValue("ab = 1", TextRange(6))

        manager.reset(v0)
        assertFalse(manager.canUndo)

        manager.recordChange(v0, v1, nowMs = 1000L)
        manager.recordChange(v1, v2, nowMs = 1100L) // grouped with v0->v1
        manager.recordChange(v2, v3, forceNewGroup = true, nowMs = 1200L)

        assertTrue(manager.canUndo)
        val afterFirstUndo = manager.undo(v3)
        assertEquals("ab", afterFirstUndo?.text)
        assertTrue(manager.canRedo)

        val afterSecondUndo = manager.undo(afterFirstUndo!!)
        assertEquals("", afterSecondUndo?.text)

        val afterRedo = manager.redo(afterSecondUndo!!)
        assertEquals("ab", afterRedo?.text)
    }

    @Test
    fun quickDocsLookupAndCodeOutlineExtractionWorkOffline() {
        val doc = PythonQuickDocs.lookup("enumerate")
        assertNotNull(doc)
        assertTrue(doc!!.signature.contains("enumerate"))

        val sym = PythonQuickDocs.extractSymbolAtCursor("for x in range(10):", 11)
        assertEquals("range", sym)

        val script = """
            class Player:
                def __init__(self, name):
                    self.name = name
                def greet(self):
                    return self.name

            def helper(a, b):
                return a + b
        """.trimIndent()
        val outline = PythonQuickDocs.extractCodeOutline(script)
        assertEquals(4, outline.size)
        assertEquals(SymbolKind.CLASS, outline[0].kind)
        assertEquals("Player", outline[0].name)
        assertEquals(1, outline[0].lineNumber)
        assertEquals(SymbolKind.METHOD, outline[1].kind)
        assertEquals("__init__", outline[1].name)
        assertEquals(SymbolKind.FUNCTION, outline[3].kind)
        assertEquals("helper", outline[3].name)
        assertEquals(7, outline[3].lineNumber)
    }

    @Test
    fun snippetsInsertWithCurrentLineIndentation() {
        val snippet = PythonSnippets.all.first { it.id == "for_loop" }
        val base = TextFieldValue("def run():\n    ", TextRange(15))
        val result = PythonSnippets.insertWithIndent(base, snippet, tabSize = 4)
        assertEquals("def run():\n    for i in range(10):\n        print(i)", result.text)
    }

    @Test
    fun smartIndentAutoInsertsColonAndSupportsFourSpaceSmartBackspace() {
        // Auto-colon on forgotten ':' for simple block header
        val prev = TextFieldValue("if x > 5", TextRange(8))
        val rawEnter = TextFieldValue("if x > 5\n", TextRange(9))
        val afterEnter = SmartIndentHelper.applySmartIndentIfEnter(prev, rawEnter, tabSize = 4)
        assertEquals("if x > 5:\n    ", afterEnter.text)
        assertEquals(TextRange(afterEnter.text.length), afterEnter.selection)

        // 4-space smart Backspace inside leading indentation
        val indented = TextFieldValue("if x > 5:\n        ", TextRange(18))
        val rawBackspace = TextFieldValue("if x > 5:\n       ", TextRange(17))
        val afterBackspace = SmartIndentHelper.applySmartIndentBackspace(indented, rawBackspace, tabSize = 4)
        assertNotNull(afterBackspace)
        assertEquals("if x > 5:\n    ", afterBackspace!!.text)
        assertEquals(TextRange(14), afterBackspace.selection)
    }

    @Test
    fun enterAtIndexZeroBeforeTryDoesNotCrashAndInsertsCleanBlankLine() {
        val before = TextFieldValue("try:\n    print('ok')", TextRange(0))
        val rawEnter = TextFieldValue("\ntry:\n    print('ok')", TextRange(1))

        val processed = SmartAutoPairEngine.processImeChange(
            previous = before,
            current = rawEnter,
            tabSize = 4,
            autoCloseEnabled = true
        )

        assertEquals("\ntry:\n    print('ok')", processed.text)
        assertEquals(TextRange(1), processed.selection)
    }

    @Test
    fun enterAtIndexZeroOnEmptyDocumentIsSafe() {
        val empty = TextFieldValue("", TextRange(0))
        val rawEnter = TextFieldValue("\n", TextRange(1))

        val processed = SmartAutoPairEngine.processImeChange(
            previous = empty,
            current = rawEnter,
            tabSize = 4,
            autoCloseEnabled = true
        )

        assertEquals("\n", processed.text)
        assertEquals(TextRange(1), processed.selection)
    }

    @Test
    fun enterAtEndOfTryStillAutoIndentsAndAutoColons() {
        val withColon = TextFieldValue("try:", TextRange(4))
        val rawEnter1 = TextFieldValue("try:\n", TextRange(5))
        val res1 = SmartAutoPairEngine.processImeChange(withColon, rawEnter1, tabSize = 4, autoCloseEnabled = true)
        assertEquals("try:\n    ", res1.text)
        assertEquals(TextRange(9), res1.selection)

        val withoutColon = TextFieldValue("try", TextRange(3))
        val rawEnter2 = TextFieldValue("try\n", TextRange(4))
        val res2 = SmartAutoPairEngine.processImeChange(withoutColon, rawEnter2, tabSize = 4, autoCloseEnabled = true)
        assertEquals("try:\n    ", res2.text)
        assertEquals(TextRange(9), res2.selection)
    }

    @Test
    fun boundaryEditsAtStartAndEndOfDocumentNeverCrash() {
        // Backspace at index 0 (no-op change from IME)
        val atStart = TextFieldValue("try:", TextRange(0))
        val sameAtStart = SmartAutoPairEngine.processImeChange(atStart, atStart, tabSize = 4, autoCloseEnabled = true)
        assertEquals("try:", sameAtStart.text)
        assertEquals(TextRange(0), sameAtStart.selection)

        // Backspace on empty document
        val empty = TextFieldValue("", TextRange(0))
        val stillEmpty = SmartAutoPairEngine.processImeChange(empty, empty, tabSize = 4, autoCloseEnabled = true)
        assertEquals("", stillEmpty.text)
        assertEquals(TextRange(0), stillEmpty.selection)

        // Select All + Delete
        val allSelected = TextFieldValue("try:\n    pass", TextRange(0, 13))
        val deletedAll = SmartAutoPairEngine.processImeChange(allSelected, empty, tabSize = 4, autoCloseEnabled = true)
        assertEquals("", deletedAll.text)
        assertEquals(TextRange(0), deletedAll.selection)

        // Tab & bracket at index 0 and EOF
        val tabAtZero = SmartAutoPairEngine.insertSymbol(atStart, "    ", autoCloseEnabled = true)
        assertEquals("    try:", tabAtZero.text)
        assertEquals(TextRange(4), tabAtZero.selection)

        val parenAtEof = SmartAutoPairEngine.insertSymbol(TextFieldValue("x", TextRange(1)), "(", autoCloseEnabled = true)
        assertEquals("x()", parenAtEof.text)
        assertEquals(TextRange(2), parenAtEof.selection)

        // Undo right after line-1 Enter at index 0
        val undoManager = EditorUndoRedoManager()
        undoManager.reset(atStart)
        val afterEnter = SmartAutoPairEngine.processImeChange(atStart, TextFieldValue("\ntry:", TextRange(1)), 4, true)
        undoManager.recordChange(atStart, afterEnter, nowMs = 1000L)
        val undone = undoManager.undo(afterEnter)
        assertNotNull(undone)
        assertEquals("try:", undone!!.text)
        assertEquals(TextRange(0), undone.selection)

        // Syntax highlighter & IntelliSense on empty, single newline, and cursor=0
        assertEquals("", PythonSyntaxHighlighter.highlight("", viewportCharRange = 0..0).text)
        assertEquals("\ntry:", PythonSyntaxHighlighter.highlight("\ntry:", viewportCharRange = 0..5).text)
        assertEquals(null to emptyList<Any>(), PythonIntelliSenseEngine.getCompletions("try:", 0))
        assertEquals(null to emptyList<Any>(), PythonIntelliSenseEngine.getCompletions("", 0))
    }

    @Test
    fun errorTokenRangeNeverHighlightsBlankLinesOrIncompleteBlocks() {
        // 1. Blank/whitespace-only line never highlighted
        val blankCode = "x = 1\n    \ny = 2"
        val blankDiag = SyntaxDiagnostic(line = 2, column = 1, message = "invalid syntax")
        assertNull(
            PythonSyntaxHighlighter.resolveErrorTokenRange(
                code = blankCode,
                diagnostic = blankDiag,
                activeLineIndex0 = 0,
                enabled = true
            )
        )

        // 2. Incomplete block after `try:` / `if ...:` / `def ...:` suppressed while editing empty body line
        val incompleteTry = "try:\n    "
        val tryDiag = SyntaxDiagnostic(
            line = 1,
            column = 1,
            message = "expected an indented block after 'try' statement on line 1",
            errorType = "IndentationError"
        )
        assertNull(
            PythonSyntaxHighlighter.resolveErrorTokenRange(
                code = incompleteTry,
                diagnostic = tryDiag,
                activeLineIndex0 = 1,
                enabled = true
            )
        )

        // 3. Real syntax error highlights only the offending token, not the entire line
        val badCode = "result = 10 + unknown_tok =="
        val realDiag = SyntaxDiagnostic(line = 1, column = 15, message = "invalid syntax")
        val tokenRange = PythonSyntaxHighlighter.resolveErrorTokenRange(
            code = badCode,
            diagnostic = realDiag,
            activeLineIndex0 = 0,
            enabled = true
        )
        assertNotNull(tokenRange)
        assertEquals("unknown_tok", badCode.substring(tokenRange!!.first, tokenRange.last + 1))

        // 4. Disabled via Settings toggle returns null
        assertNull(
            PythonSyntaxHighlighter.resolveErrorTokenRange(
                code = badCode,
                diagnostic = realDiag,
                activeLineIndex0 = 0,
                enabled = false
            )
        )
    }
}
