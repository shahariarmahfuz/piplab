package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.engine.RuntimeStatus
import com.example.model.ActiveScreen
import com.example.model.AppThemeMode
import com.example.model.CompletionItem
import com.example.model.PyFile
import com.example.ui.drawer.FileDrawerContent
import com.example.ui.drawer.FileNameDialog
import com.example.ui.editor.CodeEditorView
import com.example.ui.editor.CodeOutlineBottomSheet
import com.example.ui.editor.EditorUndoRedoManager
import com.example.ui.editor.PythonCodeFormatter
import com.example.ui.editor.PythonIntelliSenseEngine
import com.example.ui.editor.PythonQuickDocs
import com.example.ui.editor.PythonSnippets
import com.example.ui.editor.QuickDocsBottomSheet
import com.example.ui.editor.SmartAutoPairEngine
import com.example.ui.editor.SnippetsBottomSheet
import com.example.ui.editor.SymbolBar
import com.example.ui.interpreter.InterpreterScreen
import com.example.ui.packages.PipManagerScreen
import com.example.ui.settings.EditorSettingsDialog
import com.example.ui.shell.WorkspaceShellScreen
import com.example.ui.terminal.TerminalView
import com.example.ui.theme.CodeFontFamily
import com.example.ui.theme.LocalIdeColors
import com.example.viewmodel.IdeViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Suppress("DEPRECATION")
@Composable
fun PyCraftIdeScreen(viewModel: IdeViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val focusManager = LocalFocusManager.current
    val clipboardManager = LocalClipboardManager.current

    var showSettingsDialog by remember { mutableStateOf(false) }
    var showQuickNewFileDialog by remember { mutableStateOf(false) }
    var showOutlineSheet by remember { mutableStateOf(false) }
    var showQuickDocsSheet by remember { mutableStateOf(false) }
    var showSnippetsSheet by remember { mutableStateOf(false) }
    var isFindBarVisible by remember { mutableStateOf(false) }

    // Ensure the hidden code editor releases focus when opening the terminal overlay or another screen
    LaunchedEffect(state.isTerminalOverlayOpen, state.activeScreen) {
        if (state.isTerminalOverlayOpen || state.activeScreen != ActiveScreen.EDITOR) {
            focusManager.clearFocus(force = true)
        }
    }

    val activeFile = state.activeFile
    var editorTextFieldValue by remember(activeFile?.id) {
        val text = activeFile?.content.orEmpty()
        mutableStateOf(TextFieldValue(text = text, selection = TextRange(text.length)))
    }

    // Per-file grouped Undo/Redo history stack
    val undoRedoManager = remember(activeFile?.id) {
        EditorUndoRedoManager().apply { reset(editorTextFieldValue) }
    }
    var undoRedoVersion by remember(activeFile?.id) { mutableIntStateOf(0) }

    fun applyEditorChange(updated: TextFieldValue, forceNewUndoGroup: Boolean = false) {
        val len = updated.text.length
        val safeUpdated = updated.copy(
            selection = TextRange(
                updated.selection.start.coerceIn(0, len),
                updated.selection.end.coerceIn(0, len)
            )
        )
        val previous = editorTextFieldValue
        if (previous.text != safeUpdated.text) {
            undoRedoManager.recordChange(
                previous = previous,
                next = safeUpdated,
                forceNewGroup = forceNewUndoGroup
            )
            undoRedoVersion++
        }
        editorTextFieldValue = safeUpdated
        if (previous.text != safeUpdated.text) {
            viewModel.updateActiveFileContent(safeUpdated.text)
        }
    }

    // Keep TextFieldValue synced if active file content changes externally (e.g. Auto-Import, template, or shell sync)
    LaunchedEffect(activeFile?.id, activeFile?.content) {
        val latest = activeFile?.content.orEmpty()
        if (latest != editorTextFieldValue.text) {
            val previous = editorTextFieldValue
            val delta = latest.length - previous.text.length
            val shiftedCursor = (previous.selection.start + delta).coerceIn(0, latest.length)
            val updated = TextFieldValue(text = latest, selection = TextRange(shiftedCursor))
            undoRedoManager.recordChange(previous = previous, next = updated, forceNewGroup = true)
            undoRedoVersion++
            editorTextFieldValue = updated
        }
    }

    // Lightweight offline IntelliSense computed asynchronously on Dispatchers.Default
    var completionContext by remember { mutableStateOf<PythonIntelliSenseEngine.CompletionContext?>(null) }
    var completionItems by remember { mutableStateOf<List<CompletionItem>>(emptyList()) }
    LaunchedEffect(editorTextFieldValue.text, editorTextFieldValue.selection, state.activeScreen, state.isTerminalOverlayOpen) {
        if (state.activeScreen != ActiveScreen.EDITOR || state.isTerminalOverlayOpen || !editorTextFieldValue.selection.collapsed) {
            completionContext = null
            completionItems = emptyList()
            return@LaunchedEffect
        }
        delay(55L)
        val snapshotText = editorTextFieldValue.text
        val snapshotCursor = editorTextFieldValue.selection.start
        val (ctx, items) = withContext(Dispatchers.Default) {
            runCatching {
                PythonIntelliSenseEngine.getCompletions(snapshotText, snapshotCursor)
            }.getOrElse { null to emptyList() }
        }
        completionContext = ctx
        completionItems = items
    }

    // Compute live cursor metrics for Pydroid-style drawer header
    val cursorMetrics = remember(editorTextFieldValue.text, editorTextFieldValue.selection.start) {
        val text = editorTextFieldValue.text
        val cursor = editorTextFieldValue.selection.start.coerceIn(0, text.length)
        val totalLines = text.count { it == '\n' } + 1
        var currentLine = 1
        var lastNewLine = -1
        for (i in 0 until cursor) {
            if (text[i] == '\n') {
                currentLine++
                lastNewLine = i
            }
        }
        val lineOffset = cursor - (lastNewLine + 1)
        Triple(currentLine, totalLines, lineOffset)
    }

    LaunchedEffect(state.snackbarMessage) {
        val msg = state.snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    val importFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importPyFile(uri)
        }
    }

    val exportFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/x-python")
    ) { uri ->
        if (uri != null) {
            viewModel.exportActiveFile(uri)
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = state.activeScreen == ActiveScreen.EDITOR && !state.isTerminalOverlayOpen,
        drawerContent = {
            FileDrawerContent(
                activeScreen = state.activeScreen,
                activeFileName = activeFile?.name ?: "main.py",
                currentLine = cursorMetrics.first,
                totalLines = cursorMetrics.second,
                lineOffset = cursorMetrics.third,
                files = state.files,
                activeFileId = state.activeFileId,
                onOpenInterpreter = {
                    scope.launch { drawerState.close() }
                    viewModel.navigateTo(ActiveScreen.INTERPRETER)
                },
                onOpenShellTerminal = {
                    scope.launch { drawerState.close() }
                    viewModel.navigateTo(ActiveScreen.SHELL)
                },
                onOpenPip = {
                    scope.launch { drawerState.close() }
                    viewModel.navigateTo(ActiveScreen.PIP)
                },
                onOpenSettings = {
                    scope.launch { drawerState.close() }
                    showSettingsDialog = true
                },
                onSelectFile = { fileId ->
                    viewModel.selectFile(fileId)
                    scope.launch { drawerState.close() }
                },
                onCreateFile = { fileName ->
                    viewModel.createFile(fileName)
                    scope.launch { drawerState.close() }
                },
                onRenameFile = { fileId, newName ->
                    viewModel.renameFile(fileId, newName)
                },
                onDeleteFile = { fileId ->
                    viewModel.deleteFile(fileId)
                },
                onImportFile = {
                    scope.launch { drawerState.close() }
                    importFileLauncher.launch(arrayOf("text/*", "application/octet-stream", "*/*"))
                },
                onExportFile = {
                    scope.launch { drawerState.close() }
                    val fileName = activeFile?.name ?: "script.py"
                    exportFileLauncher.launch(fileName)
                },
                onSelectTemplate = { template ->
                    viewModel.openStarterTemplate(template)
                    scope.launch { drawerState.close() }
                }
            )
        }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            BackHandler(enabled = drawerState.isOpen) {
                scope.launch { drawerState.close() }
            }

            when (state.activeScreen) {
                ActiveScreen.EDITOR -> {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val isSplitScreen = maxWidth >= 760.dp

                        BackHandler(enabled = !isSplitScreen && state.isTerminalOverlayOpen) {
                            viewModel.setTerminalOverlayOpen(false)
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .statusBarsPadding()
                        ) {
                            // Clean Material 3 Top App Bar — primary Run/Stop lives here, zero overlapping FAB
                            IdeHeaderBar(
                                runtimeStatus = state.runtimeStatus,
                                runtimeStatusMessage = state.runtimeStatusMessage,
                                themeMode = state.settings.themeMode,
                                isRunning = state.isRunning,
                                isSplitScreen = isSplitScreen,
                                isInstallingPackage = state.installingPackage != null,
                                onOpenDrawer = { scope.launch { drawerState.open() } },
                                onRetryRuntime = { viewModel.retryRuntimeInit() },
                                onRunOrStop = {
                                    if (state.isRunning) {
                                        viewModel.stopExecution()
                                    } else {
                                        viewModel.runActiveFile(openMobileOverlay = !isSplitScreen)
                                    }
                                },
                                onOpenOutline = { showOutlineSheet = true },
                                onCycleTheme = { viewModel.cycleThemeMode() },
                                onOpenTerminal = { viewModel.setTerminalOverlayOpen(true) },
                                onOpenPackages = { viewModel.navigateTo(ActiveScreen.PIP) },
                                onOpenSettings = { showSettingsDialog = true },
                                onResetRuntime = { viewModel.stopAndResetRuntime() }
                            )

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp)

                            FileTabBar(
                                files = state.files,
                                activeFileId = state.activeFileId,
                                onSelectFile = { viewModel.selectFile(it) },
                                onCloseFile = { viewModel.deleteFile(it) },
                                onNewFile = { showQuickNewFileDialog = true }
                            )

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp)

                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(if (isSplitScreen) 0.58f else 1f)
                                        .fillMaxHeight()
                                ) {
                                    CodeEditorView(
                                        value = editorTextFieldValue,
                                        onValueChange = { updated ->
                                            applyEditorChange(updated, forceNewUndoGroup = false)
                                        },
                                        settings = state.settings,
                                        syntaxDiagnostic = state.syntaxDiagnostic,
                                        jumpToLineRequest = state.jumpToLineRequest,
                                        isFindBarVisible = isFindBarVisible,
                                        onCloseFindBar = { isFindBarVisible = false },
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxWidth()
                                    )

                                    // Force recomposition dependency on undoRedoVersion for Undo/Redo enablement
                                    val canUndo = remember(undoRedoVersion) { undoRedoManager.canUndo }
                                    val canRedo = remember(undoRedoVersion) { undoRedoManager.canRedo }

                                    SymbolBar(
                                        tabSize = state.settings.tabSize,
                                        canUndo = canUndo,
                                        canRedo = canRedo,
                                        completions = completionItems,
                                        importHints = state.importHints,
                                        onInsertSymbol = { symbol ->
                                            val updated = SmartAutoPairEngine.insertSymbol(
                                                current = editorTextFieldValue,
                                                symbol = symbol,
                                                autoCloseEnabled = state.settings.autoClosePairs
                                            )
                                            applyEditorChange(updated, forceNewUndoGroup = false)
                                        },
                                        onSelectCompletion = { item ->
                                            val ctx = completionContext ?: return@SymbolBar
                                            val updated = PythonIntelliSenseEngine.applyCompletion(
                                                current = editorTextFieldValue,
                                                context = ctx,
                                                item = item
                                            )
                                            applyEditorChange(updated, forceNewUndoGroup = true)
                                        },
                                        onApplyImportHint = { hint ->
                                            viewModel.applyImportHint(hint)
                                        },
                                        onDismissImportHint = { hintId ->
                                            viewModel.dismissImportHint(hintId)
                                        },
                                        onUndo = {
                                            undoRedoManager.undo(editorTextFieldValue)?.let { prev ->
                                                undoRedoVersion++
                                                editorTextFieldValue = prev
                                                viewModel.updateActiveFileContent(prev.text)
                                            }
                                        },
                                        onRedo = {
                                            undoRedoManager.redo(editorTextFieldValue)?.let { next ->
                                                undoRedoVersion++
                                                editorTextFieldValue = next
                                                viewModel.updateActiveFileContent(next.text)
                                            }
                                        },
                                        onSelectAll = {
                                            editorTextFieldValue = editorTextFieldValue.copy(
                                                selection = TextRange(0, editorTextFieldValue.text.length)
                                            )
                                        },
                                        onCopy = {
                                            val text = editorTextFieldValue.text
                                            val sel = editorTextFieldValue.selection
                                            val start = sel.min.coerceIn(0, text.length)
                                            val end = sel.max.coerceIn(start, text.length)
                                            val toCopy = if (!sel.collapsed && end > start) {
                                                text.substring(start, end)
                                            } else {
                                                text
                                            }
                                            if (toCopy.isNotEmpty()) {
                                                clipboardManager.setText(AnnotatedString(toCopy))
                                                viewModel.showTransientMessage(
                                                    if (sel.collapsed) "Copied entire file" else "Copied selection"
                                                )
                                            }
                                        },
                                        onPaste = {
                                            val clipText = clipboardManager.getText()?.text
                                            if (!clipText.isNullOrEmpty()) {
                                                val sel = editorTextFieldValue.selection
                                                val start = sel.min.coerceIn(0, editorTextFieldValue.text.length)
                                                val end = sel.max.coerceIn(start, editorTextFieldValue.text.length)
                                                val updatedText = buildString {
                                                    append(editorTextFieldValue.text, 0, start)
                                                    append(clipText)
                                                    append(editorTextFieldValue.text, end, editorTextFieldValue.text.length)
                                                }
                                                val newCursor = (start + clipText.length).coerceIn(0, updatedText.length)
                                                applyEditorChange(
                                                    TextFieldValue(text = updatedText, selection = TextRange(newCursor)),
                                                    forceNewUndoGroup = true
                                                )
                                            }
                                        },
                                        onCut = {
                                            val sel = editorTextFieldValue.selection
                                            if (!sel.collapsed) {
                                                val start = sel.min.coerceIn(0, editorTextFieldValue.text.length)
                                                val end = sel.max.coerceIn(start, editorTextFieldValue.text.length)
                                                val cutText = editorTextFieldValue.text.substring(start, end)
                                                clipboardManager.setText(AnnotatedString(cutText))
                                                val updatedText = editorTextFieldValue.text.removeRange(start, end)
                                                applyEditorChange(
                                                    TextFieldValue(text = updatedText, selection = TextRange(start)),
                                                    forceNewUndoGroup = true
                                                )
                                            } else {
                                                viewModel.showTransientMessage("Select text first to cut")
                                            }
                                        },
                                        onToggleFind = {
                                            isFindBarVisible = !isFindBarVisible
                                        },
                                        onFormatCode = {
                                            val formatted = PythonCodeFormatter.format(
                                                code = editorTextFieldValue.text,
                                                tabSize = state.settings.tabSize
                                            )
                                            if (formatted == editorTextFieldValue.text) {
                                                viewModel.showTransientMessage("Code is already cleanly formatted")
                                            } else {
                                                val safeCursor = editorTextFieldValue.selection.start.coerceIn(0, formatted.length)
                                                applyEditorChange(
                                                    TextFieldValue(text = formatted, selection = TextRange(safeCursor)),
                                                    forceNewUndoGroup = true
                                                )
                                                viewModel.showTransientMessage("Formatted Python code")
                                            }
                                        },
                                        onOpenSnippets = { showSnippetsSheet = true },
                                        onOpenQuickDocs = { showQuickDocsSheet = true }
                                    )
                                }

                                if (isSplitScreen) {
                                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp)
                                    TerminalView(
                                        entries = state.terminalEntries,
                                        runtimeStatus = state.runtimeStatus,
                                        pendingInputPrompt = state.pendingInputPrompt,
                                        lastExecutionMs = state.lastExecutionMs,
                                        lastRunSuccess = state.lastRunSuccess,
                                        errorDiagnosis = state.errorDiagnosis,
                                        installingPackage = state.installingPackage,
                                        isOverlayMode = false,
                                        fontSizeSp = state.settings.fontSizeSp,
                                        onBackToEditor = {},
                                        onClear = { viewModel.clearTerminal() },
                                        onRunAgain = { viewModel.runActiveFile(openMobileOverlay = false) },
                                        onStopExecution = { viewModel.stopExecution() },
                                        onResetRuntime = { viewModel.stopAndResetRuntime() },
                                        onSubmitInput = { viewModel.submitTerminalInput(it) },
                                        onJumpToLine = { viewModel.jumpToLine(it) },
                                        onInstallMissingPackage = { viewModel.installMissingPackageFromErrorDoctor(it) },
                                        modifier = Modifier
                                            .weight(0.42f)
                                            .fillMaxHeight()
                                    )
                                }
                            }
                        }

                        AnimatedVisibility(
                            visible = !isSplitScreen && state.isTerminalOverlayOpen,
                            enter = slideInVertically(initialOffsetY = { it / 3 }) + fadeIn(),
                            exit = slideOutVertically(targetOffsetY = { it / 3 }) + fadeOut(),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            TerminalView(
                                entries = state.terminalEntries,
                                runtimeStatus = state.runtimeStatus,
                                pendingInputPrompt = state.pendingInputPrompt,
                                lastExecutionMs = state.lastExecutionMs,
                                lastRunSuccess = state.lastRunSuccess,
                                errorDiagnosis = state.errorDiagnosis,
                                installingPackage = state.installingPackage,
                                isOverlayMode = true,
                                fontSizeSp = state.settings.fontSizeSp,
                                onBackToEditor = { viewModel.setTerminalOverlayOpen(false) },
                                onClear = { viewModel.clearTerminal() },
                                onRunAgain = { viewModel.runActiveFile(openMobileOverlay = true) },
                                onStopExecution = { viewModel.stopExecution() },
                                onResetRuntime = { viewModel.stopAndResetRuntime() },
                                onSubmitInput = { viewModel.submitTerminalInput(it) },
                                onJumpToLine = { viewModel.jumpToLine(it) },
                                onInstallMissingPackage = { viewModel.installMissingPackageFromErrorDoctor(it) },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }

                ActiveScreen.INTERPRETER -> {
                    InterpreterScreen(
                        entries = state.replEntries,
                        runtimeStatus = state.runtimeStatus,
                        needsMoreInput = state.replNeedsMoreInput,
                        isEvaluating = state.replIsEvaluating,
                        pendingInputPrompt = state.replPendingInputPrompt,
                        history = state.replHistory,
                        fontSizeSp = state.settings.fontSizeSp,
                        onBack = { viewModel.navigateTo(ActiveScreen.EDITOR) },
                        onSubmitLine = { viewModel.submitReplLine(it) },
                        onSubmitInput = { viewModel.submitReplInput(it) },
                        onClearOutput = { viewModel.clearReplOutput() },
                        onResetSession = { viewModel.resetReplSession() }
                    )
                }

                ActiveScreen.SHELL -> {
                    WorkspaceShellScreen(
                        entries = state.shellEntries,
                        cwd = state.shellCwd,
                        runtimeStatus = state.runtimeStatus,
                        isRunning = state.shellIsRunning,
                        pendingInputPrompt = state.shellPendingInputPrompt,
                        history = state.shellHistory,
                        fontSizeSp = state.settings.fontSizeSp,
                        onBack = { viewModel.navigateTo(ActiveScreen.EDITOR) },
                        onSubmitCommand = { viewModel.submitShellCommand(it) },
                        onSubmitInput = { viewModel.submitShellInput(it) },
                        onClearOutput = { viewModel.clearShellOutput() },
                        onStopExecution = { viewModel.stopExecution() },
                        onResetRuntime = { viewModel.stopAndResetRuntime() }
                    )
                }

                ActiveScreen.PIP -> {
                    PipManagerScreen(
                        runtimeStatus = state.runtimeStatus,
                        installedPackages = state.installedPackages,
                        savedUserPackages = state.savedUserPackages,
                        installingPackage = state.installingPackage,
                        packageLogs = state.packageLogs,
                        onBack = { viewModel.navigateTo(ActiveScreen.EDITOR) },
                        onInstallPackage = { viewModel.installPackage(it) },
                        onUninstallPackage = { viewModel.uninstallPackage(it) },
                        onRefreshLibraries = { viewModel.refreshInstalledPackages() },
                        onClearLogs = { viewModel.clearPackageLogs() }
                    )
                }
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 84.dp, start = 12.dp, end = 12.dp)
            )
        }
    }

    if (showSettingsDialog) {
        EditorSettingsDialog(
            settings = state.settings,
            cacheSizeFormatted = state.cacheSizeFormatted,
            isClearingCache = state.isClearingCache,
            onRefreshCacheSize = { viewModel.refreshCacheSize() },
            onClearCache = { viewModel.clearCacheAndTempFiles() },
            onThemeModeChange = { viewModel.updateThemeMode(it) },
            onFontSizeChange = { viewModel.updateFontSize(it) },
            onTabSizeChange = { viewModel.updateTabSize(it) },
            onWordWrapChange = { viewModel.updateWordWrap(it) },
            onAmoledBlackChange = { viewModel.updateAmoledBlack(it) },
            onAutoClosePairsChange = { viewModel.updateAutoClosePairs(it) },
            onLiveSyntaxErrorsChange = { viewModel.updateLiveSyntaxErrors(it) },
            onDismiss = { showSettingsDialog = false }
        )
    }

    if (showQuickNewFileDialog) {
        FileNameDialog(
            title = stringResource(R.string.dialog_new_file_title),
            initialName = "script.py",
            confirmLabel = stringResource(R.string.action_create),
            onDismiss = { showQuickNewFileDialog = false },
            onConfirm = { name ->
                showQuickNewFileDialog = false
                viewModel.createFile(name)
            }
        )
    }

    if (showOutlineSheet) {
        val outlineSymbols = remember(editorTextFieldValue.text) {
            PythonQuickDocs.extractCodeOutline(editorTextFieldValue.text)
        }
        CodeOutlineBottomSheet(
            fileName = activeFile?.name ?: "main.py",
            symbols = outlineSymbols,
            onJumpToLine = { line ->
                showOutlineSheet = false
                viewModel.jumpToLine(line)
            },
            onDismiss = { showOutlineSheet = false }
        )
    }

    if (showQuickDocsSheet) {
        val symbolAtCursor = remember(editorTextFieldValue.text, editorTextFieldValue.selection.start) {
            PythonQuickDocs.extractSymbolAtCursor(
                editorTextFieldValue.text,
                editorTextFieldValue.selection.start
            )
        }
        QuickDocsBottomSheet(
            initialSymbol = symbolAtCursor,
            onInsertExample = { example ->
                val sel = editorTextFieldValue.selection
                val start = sel.min.coerceIn(0, editorTextFieldValue.text.length)
                val end = sel.max.coerceIn(start, editorTextFieldValue.text.length)
                val prefix = if (start > 0 && editorTextFieldValue.text[start - 1] != '\n') "\n" else ""
                val inserted = "$prefix$example\n"
                val updatedText = buildString {
                    append(editorTextFieldValue.text, 0, start)
                    append(inserted)
                    append(editorTextFieldValue.text, end, editorTextFieldValue.text.length)
                }
                val newCursor = (start + inserted.length).coerceIn(0, updatedText.length)
                applyEditorChange(
                    TextFieldValue(text = updatedText, selection = TextRange(newCursor)),
                    forceNewUndoGroup = true
                )
                viewModel.showTransientMessage("Inserted example code")
            },
            onDismiss = { showQuickDocsSheet = false }
        )
    }

    if (showSnippetsSheet) {
        SnippetsBottomSheet(
            onSelectSnippet = { snippet ->
                showSnippetsSheet = false
                val updated = PythonSnippets.insertWithIndent(
                    current = editorTextFieldValue,
                    snippet = snippet,
                    tabSize = state.settings.tabSize
                )
                applyEditorChange(updated, forceNewUndoGroup = true)
                viewModel.showTransientMessage("Inserted ${snippet.title}")
            },
            onDismiss = { showSnippetsSheet = false }
        )
    }
}

@Composable
private fun IdeHeaderBar(
    runtimeStatus: RuntimeStatus,
    runtimeStatusMessage: String,
    themeMode: AppThemeMode,
    isRunning: Boolean,
    isSplitScreen: Boolean,
    isInstallingPackage: Boolean,
    onOpenDrawer: () -> Unit,
    onRetryRuntime: () -> Unit,
    onRunOrStop: () -> Unit,
    onOpenOutline: () -> Unit,
    onCycleTheme: () -> Unit,
    onOpenTerminal: () -> Unit,
    onOpenPackages: () -> Unit,
    onOpenSettings: () -> Unit,
    onResetRuntime: () -> Unit
) {
    val ideColors = LocalIdeColors.current
    var showOverflowMenu by remember { mutableStateOf(false) }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onOpenDrawer,
                modifier = Modifier.testTag("open_drawer_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Menu,
                    contentDescription = stringResource(R.string.cd_open_drawer),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                val isClickableError = runtimeStatus == RuntimeStatus.ERROR
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .then(if (isClickableError) Modifier.clickable { onRetryRuntime() } else Modifier)
                        .testTag("runtime_status_pill")
                ) {
                    when (runtimeStatus) {
                        RuntimeStatus.LOADING, RuntimeStatus.RESETTING -> {
                            CircularProgressIndicator(
                                modifier = Modifier.size(10.dp),
                                strokeWidth = 1.6.dp,
                                color = ideColors.runAmber
                            )
                        }

                        RuntimeStatus.READY -> {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(ideColors.readyGreen)
                            )
                        }

                        RuntimeStatus.RUNNING, RuntimeStatus.WAITING_INPUT -> {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(ideColors.runAmber)
                            )
                        }

                        RuntimeStatus.ERROR -> {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.error)
                            )
                        }
                    }

                    Text(
                        text = if (isClickableError) "Tap to retry Python" else runtimeStatusMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = when (runtimeStatus) {
                            RuntimeStatus.READY -> ideColors.readyGreen
                            RuntimeStatus.ERROR -> MaterialTheme.colorScheme.error
                            RuntimeStatus.RUNNING, RuntimeStatus.WAITING_INPUT -> ideColors.runAmber
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Primary Run (Green Play) / Stop (Red Stop) button cleanly placed in Top App Bar
            val isBusyBooting = runtimeStatus == RuntimeStatus.LOADING || runtimeStatus == RuntimeStatus.RESETTING
            FilledIconButton(
                onClick = onRunOrStop,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = when {
                        isRunning -> ideColors.stopRed
                        isBusyBooting -> MaterialTheme.colorScheme.surfaceVariant
                        else -> ideColors.playGreen
                    },
                    contentColor = if (isBusyBooting) MaterialTheme.colorScheme.onSurfaceVariant else Color.White
                ),
                modifier = Modifier
                    .padding(end = 2.dp)
                    .size(40.dp)
                    .testTag("run_code_button")
            ) {
                when {
                    isBusyBooting -> {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    isRunning -> {
                        Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = stringResource(R.string.cd_stop_runtime),
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    else -> {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(R.string.cd_run_code),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }

            IconButton(
                onClick = onOpenOutline,
                modifier = Modifier.testTag("open_outline_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.AccountTree,
                    contentDescription = stringResource(R.string.cd_outline),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            IconButton(
                onClick = onCycleTheme,
                modifier = Modifier.testTag("toggle_theme_button")
            ) {
                Icon(
                    imageVector = when (themeMode) {
                        AppThemeMode.LIGHT -> Icons.Rounded.LightMode
                        AppThemeMode.DARK -> Icons.Rounded.DarkMode
                        AppThemeMode.SYSTEM -> Icons.Rounded.BrightnessAuto
                    },
                    contentDescription = stringResource(R.string.cd_theme_toggle),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Box {
                IconButton(
                    onClick = { showOverflowMenu = true },
                    modifier = Modifier.testTag("open_more_menu_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = stringResource(R.string.cd_more_actions),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (isInstallingPackage) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(ideColors.runAmber)
                            )
                        }
                    }
                }

                DropdownMenu(
                    expanded = showOverflowMenu,
                    onDismissRequest = { showOverflowMenu = false }
                ) {
                    if (!isSplitScreen) {
                        DropdownMenuItem(
                            text = { Text("Terminal Output") },
                            leadingIcon = {
                                Icon(Icons.Rounded.Terminal, contentDescription = null, tint = ideColors.cyanAccent)
                            },
                            onClick = {
                                showOverflowMenu = false
                                onOpenTerminal()
                            },
                            modifier = Modifier.testTag("menu_open_terminal")
                        )
                    }
                    DropdownMenuItem(
                        text = {
                            Text(if (isInstallingPackage) "Pip Packages (Installing...)" else "Pip Packages")
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.Extension,
                                contentDescription = null,
                                tint = if (isInstallingPackage) ideColors.runAmber else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        onClick = {
                            showOverflowMenu = false
                            onOpenPackages()
                        },
                        modifier = Modifier.testTag("menu_open_packages")
                    )
                    DropdownMenuItem(
                        text = { Text("Settings") },
                        leadingIcon = {
                            Icon(Icons.Rounded.Settings, contentDescription = null)
                        },
                        onClick = {
                            showOverflowMenu = false
                            onOpenSettings()
                        },
                        modifier = Modifier.testTag("menu_open_settings")
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    DropdownMenuItem(
                        text = { Text("Reset Python Runtime") },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.RestartAlt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                        },
                        onClick = {
                            showOverflowMenu = false
                            onResetRuntime()
                        },
                        modifier = Modifier.testTag("menu_reset_runtime")
                    )
                }
            }
        }
    }
}

@Composable
private fun FileTabBar(
    files: List<PyFile>,
    activeFileId: String,
    onSelectFile: (String) -> Unit,
    onCloseFile: (String) -> Unit,
    onNewFile: () -> Unit
) {
    val ideColors = LocalIdeColors.current

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items(files, key = { it.id }) { file ->
                val isActive = file.id == activeFileId
                Surface(
                    onClick = { onSelectFile(file.id) },
                    shape = RoundedCornerShape(8.dp),
                    color = if (isActive) {
                        MaterialTheme.colorScheme.surface
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    border = if (isActive) {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f))
                    } else {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    },
                    modifier = Modifier
                        .height(34.dp)
                        .testTag("file_tab_${file.name}")
                ) {
                    Row(
                        modifier = Modifier.padding(
                            start = 10.dp,
                            end = if (files.size > 1) 4.dp else 10.dp
                        ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = file.name,
                            fontFamily = CodeFontFamily,
                            fontSize = 12.sp,
                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                            color = if (isActive) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1
                        )
                        if (files.size > 1) {
                            Spacer(modifier = Modifier.width(4.dp))
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .clickable { onCloseFile(file.id) }
                                    .testTag("close_tab_${file.name}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.cd_close_tab),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            }

            item {
                Surface(
                    onClick = onNewFile,
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier
                        .size(34.dp)
                        .testTag("tab_new_file_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = stringResource(R.string.cd_new_file),
                            tint = ideColors.runAmber,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
