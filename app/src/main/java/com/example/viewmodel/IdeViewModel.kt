package com.example.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.StorageCacheManager
import com.example.data.WorkspaceRepository
import com.example.engine.PyodideRuntimeEngine
import com.example.engine.RuntimeEvent
import com.example.engine.RuntimeStatus
import com.example.model.ActiveScreen
import com.example.model.AppThemeMode
import com.example.model.EditorSettings
import com.example.model.ErrorDiagnosis
import com.example.model.ImportHint
import com.example.model.InstalledPackage
import com.example.model.PyFile
import com.example.model.StarterTemplate
import com.example.model.SyntaxDiagnostic
import com.example.model.TerminalEntry
import com.example.ui.editor.PythonErrorDoctor
import com.example.ui.editor.PythonImportAdvisor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong

data class IdeUiState(
    val activeScreen: ActiveScreen = ActiveScreen.EDITOR,
    val files: List<PyFile> = emptyList(),
    val activeFileId: String = "",
    val settings: EditorSettings = EditorSettings(),
    val runtimeStatus: RuntimeStatus = RuntimeStatus.LOADING,
    val runtimeStatusMessage: String = "Loading Python 3.12...",

    // Script Runner Terminal
    val terminalEntries: List<TerminalEntry> = emptyList(),
    val pendingInputPrompt: String? = null,
    val lastExecutionMs: Long? = null,
    val lastRunSuccess: Boolean? = null,
    val isTerminalOverlayOpen: Boolean = false,

    // Offline Intelligence: Syntax Diagnostics, Error Doctor, Auto-Import & Jump-to-Line
    val syntaxDiagnostic: SyntaxDiagnostic? = null,
    val errorDiagnosis: ErrorDiagnosis? = null,
    val importHints: List<ImportHint> = emptyList(),
    val dismissedImportHintIds: Set<String> = emptySet(),
    val jumpToLineRequest: Pair<Int, Long>? = null,

    // Interactive Python Interpreter (REPL)
    val replEntries: List<TerminalEntry> = listOf(
        TerminalEntry.SystemNotice(text = "Initializing Python 3.12 Interactive Interpreter...")
    ),
    val replNeedsMoreInput: Boolean = false,
    val replIsEvaluating: Boolean = false,
    val replPendingInputPrompt: String? = null,
    val replHistory: List<String> = emptyList(),

    // Workspace Shell Terminal
    val shellEntries: List<TerminalEntry> = listOf(
        TerminalEntry.SystemNotice(
            text = "PyCraft Workspace Shell — connected to /home/pyodide\nType 'help' to see commands, 'ls' to list files, or 'python main.py' to run."
        )
    ),
    val shellCwd: String = "~",
    val shellIsRunning: Boolean = false,
    val shellPendingInputPrompt: String? = null,
    val shellHistory: List<String> = emptyList(),

    // Pip Package Manager
    val installedPackages: List<InstalledPackage> = emptyList(),
    val savedUserPackages: List<String> = emptyList(),
    val installingPackage: String? = null,
    val packageLogs: List<String> = emptyList(),

    // Storage & Cache Management
    val cacheSizeFormatted: String = "0 B",
    val isClearingCache: Boolean = false,

    val snackbarMessage: String? = null
) {
    val activeFile: PyFile?
        get() = files.firstOrNull { it.id == activeFileId } ?: files.firstOrNull()

    val isRunning: Boolean
        get() = runtimeStatus == RuntimeStatus.RUNNING || runtimeStatus == RuntimeStatus.WAITING_INPUT
}

class IdeViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = WorkspaceRepository(application.applicationContext)
    private val cacheManager = StorageCacheManager(application.applicationContext)

    private val _uiState = MutableStateFlow(IdeUiState())
    val uiState: StateFlow<IdeUiState> = _uiState.asStateFlow()

    private val runtimeEngine = PyodideRuntimeEngine(
        context = application.applicationContext,
        onEvent = ::handleRuntimeEvent
    )

    private var autoSaveJob: Job? = null
    private var backgroundAnalysisJob: Job? = null
    private var syntaxCheckJob: Job? = null
    private val syntaxRequestCounter = AtomicLong(0L)
    private var hasRestoredPackagesForBoot = false
    private var hasVerifiedRuntimeVersionMarker = false

    init {
        viewModelScope.launch {
            val snapshot = repository.loadWorkspace()
            _uiState.update {
                it.copy(
                    files = snapshot.files,
                    activeFileId = snapshot.activeFileId
                )
            }
            scheduleBackgroundCodeAnalysis(immediate = true)
        }

        viewModelScope.launch {
            repository.settingsFlow.collect { settings ->
                _uiState.update { it.copy(settings = settings) }
            }
        }

        viewModelScope.launch {
            repository.savedPackagesFlow.collect { saved ->
                _uiState.update { it.copy(savedUserPackages = saved) }
                if (_uiState.value.runtimeStatus == RuntimeStatus.READY && !hasRestoredPackagesForBoot && saved.isNotEmpty()) {
                    hasRestoredPackagesForBoot = true
                    runtimeEngine.restoreSavedPackages(saved)
                }
            }
        }

        viewModelScope.launch {
            repository.shellHistoryFlow.collect { persistedHistory ->
                _uiState.update { state ->
                    if (state.shellHistory.isEmpty() && persistedHistory.isNotEmpty()) {
                        state.copy(shellHistory = persistedHistory)
                    } else {
                        state
                    }
                }
            }
        }

        viewModelScope.launch {
            repository.replHistoryFlow.collect { persistedHistory ->
                _uiState.update { state ->
                    if (state.replHistory.isEmpty() && persistedHistory.isNotEmpty()) {
                        state.copy(replHistory = persistedHistory)
                    } else {
                        state
                    }
                }
            }
        }

        refreshCacheSize()
        runtimeEngine.initialize()
    }

    private fun handleRuntimeEvent(event: RuntimeEvent) {
        when (event) {
            is RuntimeEvent.StatusChanged -> {
                if (event.status == RuntimeStatus.LOADING || event.status == RuntimeStatus.RESETTING) {
                    hasRestoredPackagesForBoot = false
                }
                _uiState.update { state ->
                    state.copy(
                        runtimeStatus = event.status,
                        runtimeStatusMessage = event.message,
                        pendingInputPrompt = if (event.status == RuntimeStatus.READY || event.status == RuntimeStatus.ERROR) null else state.pendingInputPrompt,
                        replIsEvaluating = if (event.status == RuntimeStatus.READY || event.status == RuntimeStatus.ERROR) false else state.replIsEvaluating,
                        replPendingInputPrompt = if (event.status == RuntimeStatus.READY || event.status == RuntimeStatus.ERROR) null else state.replPendingInputPrompt,
                        shellIsRunning = if (event.status == RuntimeStatus.READY || event.status == RuntimeStatus.ERROR) false else state.shellIsRunning,
                        shellPendingInputPrompt = if (event.status == RuntimeStatus.READY || event.status == RuntimeStatus.ERROR) null else state.shellPendingInputPrompt
                    )
                }
                if (event.status == RuntimeStatus.READY) {
                    if (!hasVerifiedRuntimeVersionMarker) {
                        hasVerifiedRuntimeVersionMarker = true
                        viewModelScope.launch {
                            if (!repository.isRuntimeVersionCached()) {
                                repository.markRuntimeVersionCached()
                            }
                        }
                    }
                    if (!hasRestoredPackagesForBoot) {
                        val saved = _uiState.value.savedUserPackages
                        if (saved.isNotEmpty()) {
                            hasRestoredPackagesForBoot = true
                            runtimeEngine.restoreSavedPackages(saved)
                        }
                    }
                    scheduleBackgroundCodeAnalysis(immediate = true)
                }
            }

            is RuntimeEvent.ExecutionStoppedFast -> {
                _uiState.update { state ->
                    val notice = TerminalEntry.SystemNotice(text = "[Execution stopped]", isError = true)
                    val updatedTerminal = if (state.isRunning || state.pendingInputPrompt != null) {
                        state.terminalEntries + notice
                    } else {
                        state.terminalEntries
                    }
                    val updatedShell = if (state.shellIsRunning || state.shellPendingInputPrompt != null) {
                        state.shellEntries + notice
                    } else {
                        state.shellEntries
                    }
                    state.copy(
                        runtimeStatus = RuntimeStatus.READY,
                        runtimeStatusMessage = "Python Ready",
                        pendingInputPrompt = null,
                        replIsEvaluating = false,
                        replPendingInputPrompt = null,
                        shellIsRunning = false,
                        shellPendingInputPrompt = null,
                        terminalEntries = updatedTerminal,
                        shellEntries = updatedShell
                    )
                }
            }

            is RuntimeEvent.SyntaxCheckResult -> {
                if (event.requestId == syntaxRequestCounter.get()) {
                    _uiState.update { it.copy(syntaxDiagnostic = event.diagnostic) }
                }
            }

            is RuntimeEvent.Stdout -> appendRunnerText(isError = false, text = event.text)
            is RuntimeEvent.Stderr -> appendRunnerText(isError = true, text = event.text)
            is RuntimeEvent.ImageOutput -> {
                _uiState.update { it.copy(terminalEntries = it.terminalEntries + TerminalEntry.ChartImage(base64Png = event.base64Png)) }
            }

            is RuntimeEvent.InputRequested -> {
                _uiState.update {
                    it.copy(
                        runtimeStatus = RuntimeStatus.WAITING_INPUT,
                        runtimeStatusMessage = "Waiting for input",
                        pendingInputPrompt = event.prompt
                    )
                }
            }

            is RuntimeEvent.RunFinished -> {
                _uiState.update { state ->
                    val statusBanner = if (event.success) {
                        TerminalEntry.SystemNotice(text = "[Program finished in ${event.elapsedMs} ms]", isError = false)
                    } else {
                        TerminalEntry.SystemNotice(text = "[Exited with error after ${event.elapsedMs} ms]", isError = true)
                    }
                    state.copy(
                        runtimeStatus = if (state.runtimeStatus == RuntimeStatus.RESETTING) RuntimeStatus.LOADING else RuntimeStatus.READY,
                        runtimeStatusMessage = "Python Ready",
                        pendingInputPrompt = null,
                        lastExecutionMs = event.elapsedMs,
                        lastRunSuccess = event.success,
                        errorDiagnosis = if (event.success) null else state.errorDiagnosis,
                        terminalEntries = state.terminalEntries + statusBanner
                    )
                }
                if (!event.success) {
                    val snapshot = _uiState.value
                    val stderrText = snapshot.terminalEntries
                        .filterIsInstance<TerminalEntry.Stderr>()
                        .joinToString("\n") { it.text }
                    val activeName = snapshot.activeFile?.name
                    viewModelScope.launch {
                        val diagnosis = withContext(Dispatchers.Default) {
                            PythonErrorDoctor.analyzeTraceback(stderrText, activeName)
                        }
                        _uiState.update { it.copy(errorDiagnosis = diagnosis) }
                    }
                }
            }

            // REPL events
            is RuntimeEvent.ReplBanner -> {
                _uiState.update { state ->
                    state.copy(
                        replEntries = listOf(TerminalEntry.SystemNotice(text = event.banner)),
                        replNeedsMoreInput = false,
                        replIsEvaluating = false,
                        replPendingInputPrompt = null
                    )
                }
            }

            is RuntimeEvent.ReplStdout -> appendReplText(isError = false, text = event.text)
            is RuntimeEvent.ReplStderr -> appendReplText(isError = true, text = event.text)
            is RuntimeEvent.ReplImageOutput -> {
                _uiState.update { it.copy(replEntries = it.replEntries + TerminalEntry.ChartImage(base64Png = event.base64Png)) }
            }

            is RuntimeEvent.ReplInputRequested -> {
                _uiState.update {
                    it.copy(
                        runtimeStatus = RuntimeStatus.WAITING_INPUT,
                        replPendingInputPrompt = event.prompt
                    )
                }
            }

            is RuntimeEvent.ReplEvalFinished -> {
                _uiState.update { state ->
                    state.copy(
                        runtimeStatus = if (state.runtimeStatus == RuntimeStatus.RESETTING) RuntimeStatus.LOADING else RuntimeStatus.READY,
                        runtimeStatusMessage = "Python Ready",
                        replIsEvaluating = false,
                        replPendingInputPrompt = null,
                        replNeedsMoreInput = event.needsMoreInput
                    )
                }
            }

            // Shell Terminal events
            is RuntimeEvent.ShellStdout -> appendShellText(isError = false, text = event.text)
            is RuntimeEvent.ShellStderr -> appendShellText(isError = true, text = event.text)
            is RuntimeEvent.ShellImageOutput -> {
                _uiState.update { it.copy(shellEntries = it.shellEntries + TerminalEntry.ChartImage(base64Png = event.base64Png)) }
            }

            is RuntimeEvent.ShellInputRequested -> {
                _uiState.update {
                    it.copy(
                        runtimeStatus = RuntimeStatus.WAITING_INPUT,
                        shellPendingInputPrompt = event.prompt
                    )
                }
            }

            is RuntimeEvent.ShellClear -> {
                _uiState.update { it.copy(shellEntries = emptyList()) }
            }

            is RuntimeEvent.ShellCommandFinished -> {
                _uiState.update { state ->
                    state.copy(
                        runtimeStatus = if (state.runtimeStatus == RuntimeStatus.RESETTING) RuntimeStatus.LOADING else RuntimeStatus.READY,
                        runtimeStatusMessage = "Python Ready",
                        shellCwd = event.cwd,
                        shellIsRunning = false,
                        shellPendingInputPrompt = null
                    )
                }
            }

            is RuntimeEvent.WorkspaceFileSynced -> {
                handleShellWorkspaceSync(event.action, event.fileName, event.content)
            }

            // Package Manager events
            is RuntimeEvent.PackageEvent -> {
                _uiState.update { state ->
                    val stillInstalling = if (event.state == "installing") event.packageName else null
                    val prefix = when (event.state) {
                        "installed", "uninstalled" -> "✓ "
                        "error" -> "✗ "
                        else -> "→ "
                    }
                    state.copy(
                        installingPackage = stillInstalling,
                        packageLogs = (state.packageLogs + (prefix + event.message)).takeLast(40),
                        snackbarMessage = if (event.state == "installed" || event.state == "uninstalled" || event.state == "error") {
                            event.message
                        } else {
                            state.snackbarMessage
                        }
                    )
                }
                if (event.state == "installed" || event.state == "uninstalled") {
                    scheduleBackgroundCodeAnalysis(immediate = true)
                }
            }

            is RuntimeEvent.PackagePersistedChange -> {
                viewModelScope.launch {
                    if (event.action == "add") {
                        repository.addSavedPackage(event.packageName)
                    } else if (event.action == "remove") {
                        repository.removeSavedPackage(event.packageName)
                    }
                }
            }

            is RuntimeEvent.InstalledPackagesUpdated -> {
                _uiState.update { it.copy(installedPackages = event.packages) }
                scheduleBackgroundCodeAnalysis(immediate = true)
            }
        }
    }

    private fun handleShellWorkspaceSync(action: String, fileName: String, content: String) {
        if (fileName.isBlank()) return
        if (action == "upsert") {
            _uiState.update { state ->
                val existing = state.files.firstOrNull { it.name == fileName }
                val updatedFiles = if (existing != null) {
                    state.files.map { if (it.id == existing.id) it.copy(content = content, lastModified = System.currentTimeMillis()) else it }
                } else {
                    state.files + PyFile(name = fileName, content = content)
                }
                state.copy(files = updatedFiles)
            }
            saveImmediately()
            scheduleBackgroundCodeAnalysis()
        } else if (action == "delete") {
            _uiState.update { state ->
                if (state.files.size <= 1) return@update state
                val remaining = state.files.filterNot { it.name == fileName }
                if (remaining.isEmpty()) return@update state
                val newActive = if (remaining.any { it.id == state.activeFileId }) state.activeFileId else remaining.first().id
                state.copy(files = remaining, activeFileId = newActive)
            }
            saveImmediately()
            scheduleBackgroundCodeAnalysis()
        }
    }

    private fun appendStreamEntry(
        current: List<TerminalEntry>,
        isError: Boolean,
        text: String
    ): List<TerminalEntry> {
        if (text.isEmpty()) return current
        val entries = current.toMutableList()
        val last = entries.lastOrNull()
        if (!isError && last is TerminalEntry.Stdout && last.text.length < 4000) {
            entries[entries.lastIndex] = last.copy(text = last.text + text)
        } else if (isError && last is TerminalEntry.Stderr && last.text.length < 4000) {
            entries[entries.lastIndex] = last.copy(text = last.text + text)
        } else {
            entries.add(if (isError) TerminalEntry.Stderr(text = text) else TerminalEntry.Stdout(text = text))
        }
        return entries.takeLast(300)
    }

    private fun appendRunnerText(isError: Boolean, text: String) {
        _uiState.update { it.copy(terminalEntries = appendStreamEntry(it.terminalEntries, isError, text)) }
    }

    private fun appendReplText(isError: Boolean, text: String) {
        _uiState.update { it.copy(replEntries = appendStreamEntry(it.replEntries, isError, text)) }
    }

    private fun appendShellText(isError: Boolean, text: String) {
        _uiState.update { it.copy(shellEntries = appendStreamEntry(it.shellEntries, isError, text)) }
    }

    // Lifecycle hooks for battery optimization (called from MainActivity)
    fun onAppForegrounded() {
        runtimeEngine.onAppForegrounded()
    }

    fun onAppPaused() {
        saveImmediately()
    }

    fun onAppBackgrounded() {
        saveImmediately()
        val state = _uiState.value
        val activeRun = state.isRunning || state.shellIsRunning || state.replIsEvaluating
        runtimeEngine.onAppBackgrounded(isCurrentlyRunning = activeRun)
    }

    // Navigation
    fun navigateTo(screen: ActiveScreen) {
        _uiState.update {
            it.copy(
                activeScreen = screen,
                isTerminalOverlayOpen = if (screen != ActiveScreen.EDITOR) false else it.isTerminalOverlayOpen
            )
        }
        if (screen == ActiveScreen.PIP && _uiState.value.runtimeStatus == RuntimeStatus.READY) {
            runtimeEngine.refreshInstalledPackages()
        }
    }

    // Editor & Workspace File Actions
    fun updateActiveFileContent(newContent: String) {
        val activeId = _uiState.value.activeFileId
        _uiState.update { state ->
            val updatedFiles = state.files.map { file ->
                if (file.id == activeId) file.copy(content = newContent, lastModified = System.currentTimeMillis())
                else file
            }
            state.copy(files = updatedFiles)
        }
        scheduleAutoSave()
        scheduleBackgroundCodeAnalysis()
    }

    fun selectFile(fileId: String) {
        _uiState.update {
            it.copy(
                activeFileId = fileId,
                activeScreen = ActiveScreen.EDITOR,
                syntaxDiagnostic = null,
                dismissedImportHintIds = emptySet()
            )
        }
        saveImmediately()
        scheduleBackgroundCodeAnalysis(immediate = true)
    }

    fun createFile(rawName: String, initialContent: String = "# PyCraft IDE\n\n") {
        val cleanName = normalizeFileName(rawName, _uiState.value.files.map { it.name })
        val newFile = PyFile(name = cleanName, content = initialContent)
        _uiState.update { state ->
            state.copy(
                files = state.files + newFile,
                activeFileId = newFile.id,
                activeScreen = ActiveScreen.EDITOR,
                syntaxDiagnostic = null,
                dismissedImportHintIds = emptySet(),
                snackbarMessage = "Created $cleanName"
            )
        }
        saveImmediately()
        scheduleBackgroundCodeAnalysis(immediate = true)
    }

    fun renameFile(fileId: String, rawNewName: String) {
        val otherNames = _uiState.value.files.filter { it.id != fileId }.map { it.name }
        val cleanName = normalizeFileName(rawNewName, otherNames)
        _uiState.update { state ->
            state.copy(
                files = state.files.map { f ->
                    if (f.id == fileId) f.copy(name = cleanName, lastModified = System.currentTimeMillis())
                    else f
                },
                snackbarMessage = "Renamed to $cleanName"
            )
        }
        saveImmediately()
        scheduleBackgroundCodeAnalysis()
    }

    fun deleteFile(fileId: String) {
        val currentFiles = _uiState.value.files
        if (currentFiles.size <= 1) {
            _uiState.update { it.copy(snackbarMessage = "Workspace must keep at least one file.") }
            return
        }
        val deletedName = currentFiles.firstOrNull { it.id == fileId }?.name.orEmpty()
        val remaining = currentFiles.filterNot { it.id == fileId }
        val newActiveId = if (_uiState.value.activeFileId == fileId) remaining.first().id else _uiState.value.activeFileId
        _uiState.update {
            it.copy(
                files = remaining,
                activeFileId = newActiveId,
                syntaxDiagnostic = null,
                snackbarMessage = "Deleted $deletedName"
            )
        }
        saveImmediately()
        scheduleBackgroundCodeAnalysis(immediate = true)
    }

    fun openStarterTemplate(template: StarterTemplate) {
        val existing = _uiState.value.files.firstOrNull { it.name == template.fileName }
        if (existing != null && existing.content == template.code) {
            selectFile(existing.id)
            return
        }
        val uniqueName = normalizeFileName(template.fileName, _uiState.value.files.map { it.name })
        val created = PyFile(name = uniqueName, content = template.code)
        _uiState.update { state ->
            state.copy(
                files = state.files + created,
                activeFileId = created.id,
                activeScreen = ActiveScreen.EDITOR,
                syntaxDiagnostic = null,
                dismissedImportHintIds = emptySet(),
                snackbarMessage = "Loaded sample: ${template.title}"
            )
        }
        saveImmediately()
        scheduleBackgroundCodeAnalysis(immediate = true)
    }

    fun importPyFile(uri: Uri) {
        viewModelScope.launch {
            val imported = repository.importFileFromUri(uri)
            if (imported == null) {
                _uiState.update { it.copy(snackbarMessage = "Could not read selected file.") }
                return@launch
            }
            createFile(imported.first, imported.second)
        }
    }

    fun exportActiveFile(uri: Uri) {
        val active = _uiState.value.activeFile ?: return
        viewModelScope.launch {
            val ok = repository.exportFileToUri(uri, active.content)
            _uiState.update {
                it.copy(snackbarMessage = if (ok) "Exported ${active.name}" else "Failed to export ${active.name}")
            }
        }
    }

    // Offline Intelligence Actions
    fun dismissImportHint(hintId: String) {
        _uiState.update { state ->
            state.copy(
                dismissedImportHintIds = state.dismissedImportHintIds + hintId,
                importHints = state.importHints.filterNot { it.id == hintId }
            )
        }
    }

    fun applyImportHint(hint: ImportHint) {
        when (hint) {
            is ImportHint.AddStdlibImport -> {
                val active = _uiState.value.activeFile ?: return
                val updated = PythonImportAdvisor.insertImportAtTop(active.content, hint.moduleName)
                if (updated != active.content) {
                    updateActiveFileContent(updated)
                    _uiState.update {
                        it.copy(snackbarMessage = "Added: import ${hint.moduleName}")
                    }
                }
            }

            is ImportHint.InstallThirdPartyPackage -> {
                installPackage(hint.pipPackageName)
                dismissImportHint(hint.id)
            }
        }
    }

    fun jumpToLine(lineNumber: Int) {
        _uiState.update {
            it.copy(
                activeScreen = ActiveScreen.EDITOR,
                isTerminalOverlayOpen = false,
                jumpToLineRequest = lineNumber.coerceAtLeast(1) to System.currentTimeMillis()
            )
        }
    }

    fun installMissingPackageFromErrorDoctor(packageName: String) {
        val clean = packageName.trim()
        if (clean.isEmpty()) return
        installPackage(clean)
        _uiState.update {
            it.copy(
                terminalEntries = it.terminalEntries + TerminalEntry.SystemNotice(
                    text = "[Pip] Installing '$clean' — tap Run once complete..."
                )
            )
        }
    }

    fun showTransientMessage(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    // Script Runner Actions
    fun runActiveFile(openMobileOverlay: Boolean) {
        val state = _uiState.value
        val active = state.activeFile ?: return
        if (state.runtimeStatus == RuntimeStatus.LOADING || state.runtimeStatus == RuntimeStatus.RESETTING) {
            _uiState.update {
                it.copy(
                    isTerminalOverlayOpen = if (openMobileOverlay) true else it.isTerminalOverlayOpen,
                    snackbarMessage = "Python 3.12 is still initializing..."
                )
            }
            return
        }
        if (state.runtimeStatus == RuntimeStatus.ERROR) {
            retryRuntimeInit()
            return
        }

        saveImmediately()

        val banner = TerminalEntry.SystemNotice(text = ">>> Running ${active.name}", isError = false)
        _uiState.update {
            it.copy(
                runtimeStatus = RuntimeStatus.RUNNING,
                runtimeStatusMessage = "Running...",
                pendingInputPrompt = null,
                lastExecutionMs = null,
                lastRunSuccess = null,
                errorDiagnosis = null,
                isTerminalOverlayOpen = if (openMobileOverlay) true else it.isTerminalOverlayOpen,
                terminalEntries = listOf(banner)
            )
        }
        runtimeEngine.runCode(active, state.files)
    }

    fun submitTerminalInput(inputText: String) {
        _uiState.update {
            it.copy(
                runtimeStatus = RuntimeStatus.RUNNING,
                runtimeStatusMessage = "Running...",
                pendingInputPrompt = null
            )
        }
        runtimeEngine.submitInput(inputText)
    }

    // Interactive Python Interpreter (REPL) Actions
    fun submitReplLine(line: String) {
        val state = _uiState.value
        if (state.runtimeStatus == RuntimeStatus.LOADING || state.runtimeStatus == RuntimeStatus.RESETTING) {
            _uiState.update { it.copy(snackbarMessage = "Python 3.12 is still initializing...") }
            return
        }
        if (state.runtimeStatus == RuntimeStatus.ERROR) {
            retryRuntimeInit()
            return
        }
        if (state.replIsEvaluating) return

        val prompt = if (state.replNeedsMoreInput) "... " else ">>> "
        val updatedHistory = if (line.isNotBlank() && state.replHistory.lastOrNull() != line) {
            (state.replHistory + line).takeLast(60)
        } else {
            state.replHistory
        }

        _uiState.update {
            it.copy(
                runtimeStatus = RuntimeStatus.RUNNING,
                runtimeStatusMessage = "Evaluating...",
                replIsEvaluating = true,
                replEntries = (it.replEntries + TerminalEntry.Command(prompt = prompt, command = line)).takeLast(300),
                replHistory = updatedHistory
            )
        }
        if (updatedHistory !== state.replHistory) {
            viewModelScope.launch { repository.saveReplHistory(updatedHistory) }
        }
        runtimeEngine.runReplLine(line, state.files)
    }

    fun submitReplInput(inputText: String) {
        _uiState.update {
            it.copy(
                runtimeStatus = RuntimeStatus.RUNNING,
                replPendingInputPrompt = null
            )
        }
        runtimeEngine.submitInput(inputText)
    }

    fun clearReplOutput() {
        _uiState.update { it.copy(replEntries = emptyList()) }
    }

    fun resetReplSession() {
        if (_uiState.value.replIsEvaluating || _uiState.value.replPendingInputPrompt != null) {
            stopExecution()
            return
        }
        _uiState.update {
            it.copy(
                replNeedsMoreInput = false,
                replIsEvaluating = false,
                replPendingInputPrompt = null
            )
        }
        runtimeEngine.resetReplSession()
    }

    // Workspace Shell Terminal Actions
    fun submitShellCommand(command: String) {
        val state = _uiState.value
        val trimmed = command.trim()
        if (state.runtimeStatus == RuntimeStatus.LOADING || state.runtimeStatus == RuntimeStatus.RESETTING) {
            _uiState.update { it.copy(snackbarMessage = "Python 3.12 is still initializing...") }
            return
        }
        if (state.runtimeStatus == RuntimeStatus.ERROR) {
            retryRuntimeInit()
            return
        }
        if (state.shellIsRunning) return

        val prompt = "pycraft:${state.shellCwd}$ "
        if (trimmed.isEmpty()) {
            _uiState.update {
                it.copy(shellEntries = (it.shellEntries + TerminalEntry.Command(prompt = prompt, command = "")).takeLast(300))
            }
            return
        }

        val updatedHistory = if (state.shellHistory.lastOrNull() != trimmed) {
            (state.shellHistory + trimmed).takeLast(60)
        } else {
            state.shellHistory
        }

        _uiState.update {
            it.copy(
                runtimeStatus = RuntimeStatus.RUNNING,
                runtimeStatusMessage = "Running...",
                shellIsRunning = true,
                shellEntries = (it.shellEntries + TerminalEntry.Command(prompt = prompt, command = trimmed)).takeLast(300),
                shellHistory = updatedHistory
            )
        }
        if (updatedHistory !== state.shellHistory) {
            viewModelScope.launch { repository.saveShellHistory(updatedHistory) }
        }
        runtimeEngine.runShellCommand(trimmed, state.files)
    }

    fun submitShellInput(inputText: String) {
        _uiState.update {
            it.copy(
                runtimeStatus = RuntimeStatus.RUNNING,
                shellPendingInputPrompt = null
            )
        }
        runtimeEngine.submitInput(inputText)
    }

    fun clearShellOutput() {
        _uiState.update { it.copy(shellEntries = emptyList()) }
    }

    // Runtime Control: Instant Stop (<300ms) vs Hard Reset
    fun stopExecution() {
        runtimeEngine.stopExecutionFast()
    }

    fun stopAndResetRuntime() {
        hasRestoredPackagesForBoot = false
        _uiState.update {
            it.copy(
                runtimeStatus = RuntimeStatus.RESETTING,
                runtimeStatusMessage = "Resetting runtime...",
                pendingInputPrompt = null,
                replIsEvaluating = false,
                replPendingInputPrompt = null,
                replNeedsMoreInput = false,
                shellIsRunning = false,
                shellPendingInputPrompt = null,
                installingPackage = null,
                errorDiagnosis = null,
                terminalEntries = it.terminalEntries + TerminalEntry.SystemNotice(
                    text = "[Runtime stopped & resetting Python 3.12...]",
                    isError = true
                ),
                shellEntries = it.shellEntries + TerminalEntry.SystemNotice(
                    text = "[Runtime stopped & resetting Python 3.12...]",
                    isError = true
                )
            )
        }
        runtimeEngine.resetRuntime()
    }

    fun retryRuntimeInit() {
        hasRestoredPackagesForBoot = false
        runtimeEngine.resetRuntime()
    }

    fun clearTerminal() {
        _uiState.update {
            it.copy(
                terminalEntries = emptyList(),
                lastExecutionMs = null,
                lastRunSuccess = null,
                errorDiagnosis = null
            )
        }
    }

    fun setTerminalOverlayOpen(open: Boolean) {
        _uiState.update { it.copy(isTerminalOverlayOpen = open) }
    }

    // Pip Package Manager Actions
    fun installPackage(packageName: String) {
        val clean = packageName.trim()
        if (clean.isEmpty()) return
        if (_uiState.value.runtimeStatus != RuntimeStatus.READY) {
            _uiState.update { it.copy(snackbarMessage = "Wait for Python runtime to be ready first.") }
            return
        }
        if (_uiState.value.installingPackage != null) {
            _uiState.update { it.copy(snackbarMessage = "Another package operation is in progress.") }
            return
        }
        _uiState.update { it.copy(installingPackage = clean) }
        runtimeEngine.installPackage(clean)
    }

    fun uninstallPackage(packageName: String) {
        val clean = packageName.trim()
        if (clean.isEmpty()) return
        if (_uiState.value.runtimeStatus != RuntimeStatus.READY || _uiState.value.installingPackage != null) {
            _uiState.update { it.copy(snackbarMessage = "Wait for current Python operation to finish.") }
            return
        }
        _uiState.update { it.copy(installingPackage = clean) }
        runtimeEngine.uninstallPackage(clean)
    }

    fun refreshInstalledPackages() {
        if (_uiState.value.runtimeStatus == RuntimeStatus.READY) {
            runtimeEngine.refreshInstalledPackages()
        }
    }

    fun clearPackageLogs() {
        _uiState.update { it.copy(packageLogs = emptyList()) }
    }

    // Storage & Cache Management
    fun refreshCacheSize() {
        viewModelScope.launch {
            val bytes = cacheManager.calculateCacheSizeBytes()
            _uiState.update { it.copy(cacheSizeFormatted = StorageCacheManager.formatBytes(bytes)) }
        }
    }

    fun clearCacheAndTempFiles() {
        if (_uiState.value.isClearingCache) return
        viewModelScope.launch {
            _uiState.update { it.copy(isClearingCache = true) }
            runtimeEngine.cleanRuntimeTempFiles()
            val result = cacheManager.clearCacheAndTempFiles()
            val freed = StorageCacheManager.formatBytes(result.freedBytes)
            _uiState.update {
                it.copy(
                    isClearingCache = false,
                    cacheSizeFormatted = StorageCacheManager.formatBytes(result.remainingBytes),
                    snackbarMessage = "Cleared $freed of cache & temp files (scripts preserved)."
                )
            }
        }
    }

    // Editor Settings & Theme
    fun updateThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { repository.updateSettings { it.copy(themeMode = mode) } }
    }

    fun cycleThemeMode() {
        val current = _uiState.value.settings.themeMode
        val next = when (current) {
            AppThemeMode.DARK -> AppThemeMode.LIGHT
            AppThemeMode.LIGHT -> AppThemeMode.SYSTEM
            AppThemeMode.SYSTEM -> AppThemeMode.DARK
        }
        updateThemeMode(next)
        _uiState.update {
            it.copy(
                snackbarMessage = when (next) {
                    AppThemeMode.LIGHT -> "Theme: Light Mode"
                    AppThemeMode.DARK -> "Theme: Dark Mode"
                    AppThemeMode.SYSTEM -> "Theme: Follow System"
                }
            )
        }
    }

    fun updateFontSize(sizeSp: Int) {
        viewModelScope.launch { repository.updateSettings { it.copy(fontSizeSp = sizeSp.coerceIn(12, 22)) } }
    }

    fun updateTabSize(tabSize: Int) {
        viewModelScope.launch { repository.updateSettings { it.copy(tabSize = if (tabSize == 2) 2 else 4) } }
    }

    fun updateWordWrap(enabled: Boolean) {
        viewModelScope.launch { repository.updateSettings { it.copy(wordWrap = enabled) } }
    }

    fun updateAmoledBlack(enabled: Boolean) {
        viewModelScope.launch { repository.updateSettings { it.copy(amoledBlack = enabled) } }
    }

    fun updateAutoClosePairs(enabled: Boolean) {
        viewModelScope.launch { repository.updateSettings { it.copy(autoClosePairs = enabled) } }
    }

    fun updateLiveSyntaxErrors(enabled: Boolean) {
        viewModelScope.launch { repository.updateSettings { it.copy(liveSyntaxErrors = enabled) } }
        if (!enabled) {
            syntaxCheckJob?.cancel()
            syntaxRequestCounter.incrementAndGet()
            _uiState.update { it.copy(syntaxDiagnostic = null) }
        } else {
            scheduleSyntaxCheck(immediate = true)
        }
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    // Background auto-import advisor (300ms) + calm live syntax check (1100ms debounce so errors don't flash while typing)
    private fun scheduleBackgroundCodeAnalysis(immediate: Boolean = false) {
        backgroundAnalysisJob?.cancel()
        backgroundAnalysisJob = viewModelScope.launch {
            if (!immediate) {
                delay(300L)
            }
            val snapshot = _uiState.value
            val active = snapshot.activeFile ?: return@launch
            val workspaceNames = snapshot.files.map { it.name }.toSet()
            val installedNames = (snapshot.installedPackages.map { it.name } + snapshot.savedUserPackages).toSet()
            val dismissed = snapshot.dismissedImportHintIds

            val hints = withContext(Dispatchers.Default) {
                PythonImportAdvisor.analyze(
                    code = active.content,
                    workspaceFileNames = workspaceNames,
                    installedPackageNames = installedNames
                ).filterNot { it.id in dismissed }
            }
            _uiState.update { it.copy(importHints = hints) }
        }
        scheduleSyntaxCheck(immediate = immediate)
    }

    private fun scheduleSyntaxCheck(immediate: Boolean = false) {
        syntaxCheckJob?.cancel()
        if (!_uiState.value.settings.liveSyntaxErrors) {
            if (_uiState.value.syntaxDiagnostic != null) {
                _uiState.update { it.copy(syntaxDiagnostic = null) }
            }
            return
        }
        syntaxCheckJob = viewModelScope.launch {
            if (!immediate) {
                delay(1100L)
            }
            val snapshot = _uiState.value
            if (!snapshot.settings.liveSyntaxErrors) return@launch
            val active = snapshot.activeFile ?: return@launch
            if (snapshot.runtimeStatus == RuntimeStatus.READY && !snapshot.isRunning) {
                val reqId = syntaxRequestCounter.incrementAndGet()
                runtimeEngine.checkSyntax(reqId, active.content)
            }
        }
    }

    private fun scheduleAutoSave() {
        autoSaveJob?.cancel()
        autoSaveJob = viewModelScope.launch {
            delay(300L)
            val state = _uiState.value
            repository.saveWorkspace(state.files, state.activeFileId)
        }
    }

    private fun saveImmediately() {
        autoSaveJob?.cancel()
        val state = _uiState.value
        viewModelScope.launch {
            repository.saveWorkspace(state.files, state.activeFileId)
        }
    }

    private fun normalizeFileName(raw: String, existingNames: List<String>): String {
        val trimmed = raw.trim().replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val baseWithExt = when {
            trimmed.isBlank() -> "script.py"
            trimmed.endsWith(".py", ignoreCase = true) -> trimmed
            else -> "$trimmed.py"
        }
        if (baseWithExt !in existingNames) return baseWithExt
        val stem = baseWithExt.removeSuffix(".py")
        var counter = 2
        while ("${stem}_$counter.py" in existingNames) {
            counter++
        }
        return "${stem}_$counter.py"
    }

    override fun onCleared() {
        super.onCleared()
        runtimeEngine.destroy()
    }
}
