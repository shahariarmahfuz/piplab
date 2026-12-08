package com.example.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.WorkspaceRepository
import com.example.engine.PyodideRuntimeEngine
import com.example.engine.RuntimeEvent
import com.example.engine.RuntimeStatus
import com.example.model.ActiveScreen
import com.example.model.EditorSettings
import com.example.model.InstalledPackage
import com.example.model.PyFile
import com.example.model.StarterTemplate
import com.example.model.TerminalEntry
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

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

    val snackbarMessage: String? = null
) {
    val activeFile: PyFile?
        get() = files.firstOrNull { it.id == activeFileId } ?: files.firstOrNull()

    val isRunning: Boolean
        get() = runtimeStatus == RuntimeStatus.RUNNING || runtimeStatus == RuntimeStatus.WAITING_INPUT
}

class IdeViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = WorkspaceRepository(application.applicationContext)

    private val _uiState = MutableStateFlow(IdeUiState())
    val uiState: StateFlow<IdeUiState> = _uiState.asStateFlow()

    private val runtimeEngine = PyodideRuntimeEngine(
        context = application.applicationContext,
        onEvent = ::handleRuntimeEvent
    )

    private var autoSaveJob: Job? = null
    private var hasRestoredPackagesForBoot = false

    init {
        viewModelScope.launch {
            val snapshot = repository.loadWorkspace()
            _uiState.update {
                it.copy(
                    files = snapshot.files,
                    activeFileId = snapshot.activeFileId
                )
            }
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
                if (event.status == RuntimeStatus.READY && !hasRestoredPackagesForBoot) {
                    val saved = _uiState.value.savedUserPackages
                    if (saved.isNotEmpty()) {
                        hasRestoredPackagesForBoot = true
                        runtimeEngine.restoreSavedPackages(saved)
                    }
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
                        terminalEntries = state.terminalEntries + statusBanner
                    )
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
        } else if (action == "delete") {
            _uiState.update { state ->
                if (state.files.size <= 1) return@update state
                val remaining = state.files.filterNot { it.name == fileName }
                if (remaining.isEmpty()) return@update state
                val newActive = if (remaining.any { it.id == state.activeFileId }) state.activeFileId else remaining.first().id
                state.copy(files = remaining, activeFileId = newActive)
            }
            saveImmediately()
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
    }

    fun selectFile(fileId: String) {
        _uiState.update { it.copy(activeFileId = fileId, activeScreen = ActiveScreen.EDITOR) }
        saveImmediately()
    }

    fun createFile(rawName: String, initialContent: String = "# PyCraft IDE\n\n") {
        val cleanName = normalizeFileName(rawName, _uiState.value.files.map { it.name })
        val newFile = PyFile(name = cleanName, content = initialContent)
        _uiState.update { state ->
            state.copy(
                files = state.files + newFile,
                activeFileId = newFile.id,
                activeScreen = ActiveScreen.EDITOR,
                snackbarMessage = "Created $cleanName"
            )
        }
        saveImmediately()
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
                snackbarMessage = "Deleted $deletedName"
            )
        }
        saveImmediately()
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
                snackbarMessage = "Loaded sample: ${template.title}"
            )
        }
        saveImmediately()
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
            (state.replHistory + line).takeLast(100)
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
            stopAndResetRuntime()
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
            (state.shellHistory + trimmed).takeLast(100)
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

    // Runtime Control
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
                lastRunSuccess = null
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

    // Editor Settings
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

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    private fun scheduleAutoSave() {
        autoSaveJob?.cancel()
        autoSaveJob = viewModelScope.launch {
            delay(300)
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
