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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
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
import com.example.model.PyFile
import com.example.ui.drawer.FileDrawerContent
import com.example.ui.drawer.FileNameDialog
import com.example.ui.editor.CodeEditorView
import com.example.ui.editor.SmartAutoPairEngine
import com.example.ui.editor.SymbolBar
import com.example.ui.interpreter.InterpreterScreen
import com.example.ui.packages.PipManagerScreen
import com.example.ui.settings.EditorSettingsDialog
import com.example.ui.shell.WorkspaceShellScreen
import com.example.ui.terminal.TerminalView
import com.example.ui.theme.CodeFontFamily
import com.example.ui.theme.LocalIdeColors
import com.example.viewmodel.IdeViewModel
import kotlinx.coroutines.launch

@Composable
fun PyCraftIdeScreen(viewModel: IdeViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val focusManager = LocalFocusManager.current

    var showSettingsDialog by remember { mutableStateOf(false) }
    var showQuickNewFileDialog by remember { mutableStateOf(false) }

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

    // Keep TextFieldValue synced if active file content changes externally (e.g. template or shell sync)
    LaunchedEffect(activeFile?.id, activeFile?.content) {
        val latest = activeFile?.content.orEmpty()
        if (latest != editorTextFieldValue.text) {
            val safeCursor = editorTextFieldValue.selection.start.coerceIn(0, latest.length)
            editorTextFieldValue = TextFieldValue(text = latest, selection = TextRange(safeCursor))
        }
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
                            IdeHeaderBar(
                                runtimeStatus = state.runtimeStatus,
                                runtimeStatusMessage = state.runtimeStatusMessage,
                                isSplitScreen = isSplitScreen,
                                isInstallingPackage = state.installingPackage != null,
                                onOpenDrawer = { scope.launch { drawerState.open() } },
                                onRetryRuntime = { viewModel.retryRuntimeInit() },
                                onOpenTerminal = { viewModel.setTerminalOverlayOpen(true) },
                                onOpenPackages = { viewModel.navigateTo(ActiveScreen.PIP) },
                                onOpenSettings = { showSettingsDialog = true }
                            )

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
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxWidth()
                                    ) {
                                        CodeEditorView(
                                            value = editorTextFieldValue,
                                            onValueChange = { updated ->
                                                editorTextFieldValue = updated
                                                viewModel.updateActiveFileContent(updated.text)
                                            },
                                            settings = state.settings,
                                            modifier = Modifier.fillMaxSize()
                                        )

                                        val ideColors = LocalIdeColors.current
                                        FloatingActionButton(
                                            onClick = {
                                                if (state.isRunning) {
                                                    viewModel.stopAndResetRuntime()
                                                } else {
                                                    viewModel.runActiveFile(openMobileOverlay = !isSplitScreen)
                                                }
                                            },
                                            shape = CircleShape,
                                            containerColor = if (state.isRunning) {
                                                MaterialTheme.colorScheme.error
                                            } else {
                                                ideColors.runAmber
                                            },
                                            contentColor = if (state.isRunning) {
                                                MaterialTheme.colorScheme.onError
                                            } else {
                                                ideColors.onRunAmber
                                            },
                                            elevation = FloatingActionButtonDefaults.elevation(
                                                defaultElevation = 6.dp,
                                                pressedElevation = 10.dp
                                            ),
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .padding(end = 16.dp, bottom = 14.dp)
                                                .size(58.dp)
                                                .testTag("run_code_fab")
                                        ) {
                                            if (state.runtimeStatus == RuntimeStatus.LOADING || state.runtimeStatus == RuntimeStatus.RESETTING) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(24.dp),
                                                    strokeWidth = 2.5.dp,
                                                    color = ideColors.onRunAmber
                                                )
                                            } else if (state.isRunning) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Stop,
                                                    contentDescription = stringResource(R.string.cd_stop_runtime),
                                                    modifier = Modifier.size(30.dp)
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = Icons.Rounded.PlayArrow,
                                                    contentDescription = stringResource(R.string.cd_run_code),
                                                    modifier = Modifier.size(32.dp)
                                                )
                                            }
                                        }
                                    }

                                    SymbolBar(
                                        tabSize = state.settings.tabSize,
                                        onInsertSymbol = { symbol ->
                                            val updated = SmartAutoPairEngine.insertSymbol(
                                                current = editorTextFieldValue,
                                                symbol = symbol,
                                                autoCloseEnabled = state.settings.autoClosePairs
                                            )
                                            editorTextFieldValue = updated
                                            viewModel.updateActiveFileContent(updated.text)
                                        }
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
                                        isOverlayMode = false,
                                        fontSizeSp = state.settings.fontSizeSp,
                                        onBackToEditor = {},
                                        onClear = { viewModel.clearTerminal() },
                                        onRunAgain = { viewModel.runActiveFile(openMobileOverlay = false) },
                                        onStopResetRuntime = { viewModel.stopAndResetRuntime() },
                                        onSubmitInput = { viewModel.submitTerminalInput(it) },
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
                                isOverlayMode = true,
                                fontSizeSp = state.settings.fontSizeSp,
                                onBackToEditor = { viewModel.setTerminalOverlayOpen(false) },
                                onClear = { viewModel.clearTerminal() },
                                onRunAgain = { viewModel.runActiveFile(openMobileOverlay = true) },
                                onStopResetRuntime = { viewModel.stopAndResetRuntime() },
                                onSubmitInput = { viewModel.submitTerminalInput(it) },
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
                        onStopResetRuntime = { viewModel.stopAndResetRuntime() }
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
                    .padding(bottom = 64.dp, start = 12.dp, end = 12.dp)
            )
        }
    }

    if (showSettingsDialog) {
        EditorSettingsDialog(
            settings = state.settings,
            onFontSizeChange = { viewModel.updateFontSize(it) },
            onTabSizeChange = { viewModel.updateTabSize(it) },
            onWordWrapChange = { viewModel.updateWordWrap(it) },
            onAmoledBlackChange = { viewModel.updateAmoledBlack(it) },
            onAutoClosePairsChange = { viewModel.updateAutoClosePairs(it) },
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
}

@Composable
private fun IdeHeaderBar(
    runtimeStatus: RuntimeStatus,
    runtimeStatusMessage: String,
    isSplitScreen: Boolean,
    isInstallingPackage: Boolean,
    onOpenDrawer: () -> Unit,
    onRetryRuntime: () -> Unit,
    onOpenTerminal: () -> Unit,
    onOpenPackages: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val ideColors = LocalIdeColors.current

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

            if (!isSplitScreen) {
                IconButton(
                    onClick = onOpenTerminal,
                    modifier = Modifier.testTag("open_terminal_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Terminal,
                        contentDescription = stringResource(R.string.cd_terminal),
                        tint = ideColors.cyanAccent
                    )
                }
            }

            IconButton(
                onClick = onOpenPackages,
                modifier = Modifier.testTag("open_packages_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Extension,
                        contentDescription = stringResource(R.string.cd_packages),
                        tint = if (isInstallingPackage) ideColors.runAmber else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (isInstallingPackage) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(ideColors.runAmber)
                        )
                    }
                }
            }

            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier.testTag("open_settings_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = stringResource(R.string.cd_settings),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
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
                        MaterialTheme.colorScheme.surfaceVariant
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    border = if (isActive) {
                        BorderStroke(1.dp, ideColors.runAmber.copy(alpha = 0.6f))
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
