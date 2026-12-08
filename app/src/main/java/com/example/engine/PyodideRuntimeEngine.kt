package com.example.engine

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.JsPromptResult
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.model.InstalledPackage
import com.example.model.PyFile
import org.json.JSONArray
import org.json.JSONObject

sealed interface RuntimeEvent {
    data class StatusChanged(val status: RuntimeStatus, val message: String) : RuntimeEvent
    data class Stdout(val text: String) : RuntimeEvent
    data class Stderr(val text: String) : RuntimeEvent
    data class ImageOutput(val base64Png: String) : RuntimeEvent
    data class InputRequested(val prompt: String) : RuntimeEvent
    data class RunFinished(val success: Boolean, val elapsedMs: Long) : RuntimeEvent

    // Interactive Python Interpreter (REPL) events
    data class ReplBanner(val banner: String) : RuntimeEvent
    data class ReplStdout(val text: String) : RuntimeEvent
    data class ReplStderr(val text: String) : RuntimeEvent
    data class ReplImageOutput(val base64Png: String) : RuntimeEvent
    data class ReplInputRequested(val prompt: String) : RuntimeEvent
    data class ReplEvalFinished(val needsMoreInput: Boolean) : RuntimeEvent

    // Workspace Shell Terminal events
    data class ShellStdout(val text: String) : RuntimeEvent
    data class ShellStderr(val text: String) : RuntimeEvent
    data class ShellImageOutput(val base64Png: String) : RuntimeEvent
    data class ShellInputRequested(val prompt: String) : RuntimeEvent
    data object ShellClear : RuntimeEvent
    data class ShellCommandFinished(val cwd: String, val success: Boolean) : RuntimeEvent
    data class WorkspaceFileSynced(val action: String, val fileName: String, val content: String) : RuntimeEvent

    // Pip Package Manager events
    data class PackageEvent(val packageName: String, val state: String, val message: String) : RuntimeEvent
    data class PackagePersistedChange(val packageName: String, val action: String) : RuntimeEvent
    data class InstalledPackagesUpdated(val packages: List<InstalledPackage>) : RuntimeEvent
}

enum class RuntimeStatus {
    LOADING,
    READY,
    RUNNING,
    WAITING_INPUT,
    ERROR,
    RESETTING
}

/**
 * Manages the headless Android WebView hosting the Pyodide WebAssembly Python 3.12 runtime.
 * Supports script execution, persistent REPL interpreter, workspace Emscripten FS shell,
 * non-blocking interactive input() across all modes, micropip package management, and clean reset.
 */
class PyodideRuntimeEngine(
    private val context: Context,
    private val onEvent: (RuntimeEvent) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var webView: WebView? = null
    private var pendingJsPromptResult: JsPromptResult? = null
    private var isDestroyed = false

    fun initialize() {
        mainHandler.post {
            if (isDestroyed) return@post
            createAndLoadWebView()
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createAndLoadWebView() {
        destroyWebViewInternal()

        onEvent(RuntimeEvent.StatusChanged(RuntimeStatus.LOADING, "Loading Python 3.12..."))

        val wv = WebView(context.applicationContext)
        wv.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            cacheMode = WebSettings.LOAD_DEFAULT
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        }

        wv.addJavascriptInterface(BridgeInterface(), "AndroidBridge")

        wv.webChromeClient = object : WebChromeClient() {
            override fun onJsPrompt(
                view: WebView?,
                url: String?,
                message: String?,
                defaultValue: String?,
                result: JsPromptResult?
            ): Boolean {
                pendingJsPromptResult?.cancel()
                pendingJsPromptResult = result
                val raw = message.orEmpty()
                val sepIdx = raw.indexOf("::")
                val channel = if (sepIdx > 0) raw.substring(0, sepIdx) else "runner"
                val promptText = if (sepIdx > 0) raw.substring(sepIdx + 2) else raw
                when (channel) {
                    "repl" -> onEvent(RuntimeEvent.ReplInputRequested(promptText))
                    "shell" -> onEvent(RuntimeEvent.ShellInputRequested(promptText))
                    else -> onEvent(RuntimeEvent.InputRequested(promptText))
                }
                return true
            }

            override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean = true
        }

        wv.webViewClient = object : WebViewClient() {}

        val html = try {
            context.assets.open("pyodide_runtime.html").bufferedReader().use { it.readText() }
        } catch (e: Exception) {
            onEvent(RuntimeEvent.StatusChanged(RuntimeStatus.ERROR, "Missing runtime asset: ${e.message}"))
            return
        }

        webView = wv
        wv.loadDataWithBaseURL(
            "https://pycraft.local/",
            html,
            "text/html",
            "UTF-8",
            null
        )
    }

    private fun buildFilesJsonArray(allFiles: List<PyFile>): JSONArray = JSONArray().apply {
        allFiles.forEach { file ->
            put(
                JSONObject().apply {
                    put("name", file.name)
                    put("content", file.content)
                }
            )
        }
    }

    fun runCode(activeFile: PyFile, allFiles: List<PyFile>) {
        mainHandler.post {
            val wv = webView ?: return@post
            val payload = JSONObject().apply {
                put("activeFile", activeFile.name)
                put("code", activeFile.content)
                put("files", buildFilesJsonArray(allFiles))
            }
            val quoted = JSONObject.quote(payload.toString())
            wv.evaluateJavascript("window.runPythonCode($quoted);", null)
        }
    }

    fun runReplLine(line: String, allFiles: List<PyFile>) {
        mainHandler.post {
            val wv = webView ?: return@post
            val payload = JSONObject().apply {
                put("line", line)
                put("files", buildFilesJsonArray(allFiles))
            }
            val quoted = JSONObject.quote(payload.toString())
            wv.evaluateJavascript("window.runReplLine($quoted);", null)
        }
    }

    fun resetReplSession() {
        mainHandler.post {
            webView?.evaluateJavascript("window.resetReplSession();", null)
        }
    }

    fun runShellCommand(command: String, allFiles: List<PyFile>) {
        mainHandler.post {
            val wv = webView ?: return@post
            val payload = JSONObject().apply {
                put("command", command)
                put("files", buildFilesJsonArray(allFiles))
            }
            val quoted = JSONObject.quote(payload.toString())
            wv.evaluateJavascript("window.runShellCommand($quoted);", null)
        }
    }

    fun submitInput(inputText: String) {
        mainHandler.post {
            val syncPrompt = pendingJsPromptResult
            if (syncPrompt != null) {
                pendingJsPromptResult = null
                syncPrompt.confirm(inputText)
            } else {
                val quoted = JSONObject.quote(inputText)
                webView?.evaluateJavascript("window.__resolveInput($quoted);", null)
            }
        }
    }

    fun installPackage(packageName: String) {
        mainHandler.post {
            val quoted = JSONObject.quote(packageName.trim())
            webView?.evaluateJavascript("window.installPackage($quoted);", null)
        }
    }

    fun uninstallPackage(packageName: String) {
        mainHandler.post {
            val quoted = JSONObject.quote(packageName.trim())
            webView?.evaluateJavascript("window.uninstallPackage($quoted);", null)
        }
    }

    fun restoreSavedPackages(packages: List<String>) {
        if (packages.isEmpty()) return
        mainHandler.post {
            val arr = JSONArray()
            packages.forEach { arr.put(it) }
            val quoted = JSONObject.quote(arr.toString())
            webView?.evaluateJavascript("window.restoreSavedPackages($quoted);", null)
        }
    }

    fun refreshInstalledPackages() {
        mainHandler.post {
            webView?.evaluateJavascript("window.refreshInstalledPackages();", null)
        }
    }

    fun resetRuntime() {
        mainHandler.post {
            if (isDestroyed) return@post
            onEvent(RuntimeEvent.StatusChanged(RuntimeStatus.RESETTING, "Resetting runtime..."))
            pendingJsPromptResult?.cancel()
            pendingJsPromptResult = null
            createAndLoadWebView()
        }
    }

    fun destroy() {
        isDestroyed = true
        mainHandler.post {
            destroyWebViewInternal()
        }
    }

    private fun destroyWebViewInternal() {
        pendingJsPromptResult?.cancel()
        pendingJsPromptResult = null
        webView?.let { wv ->
            try {
                wv.stopLoading()
                wv.removeJavascriptInterface("AndroidBridge")
                wv.loadUrl("about:blank")
                wv.clearHistory()
                wv.destroy()
            } catch (_: Exception) {
            }
        }
        webView = null
    }

    private inner class BridgeInterface {
        @JavascriptInterface
        fun onStatus(state: String, message: String) {
            mainHandler.post {
                val status = when (state) {
                    "loading" -> RuntimeStatus.LOADING
                    "ready" -> RuntimeStatus.READY
                    "error" -> RuntimeStatus.ERROR
                    else -> RuntimeStatus.LOADING
                }
                onEvent(RuntimeEvent.StatusChanged(status, message))
            }
        }

        @JavascriptInterface
        fun onStdout(text: String) {
            mainHandler.post { onEvent(RuntimeEvent.Stdout(text)) }
        }

        @JavascriptInterface
        fun onStderr(text: String) {
            mainHandler.post { onEvent(RuntimeEvent.Stderr(text)) }
        }

        @JavascriptInterface
        fun onImageOutput(base64Png: String) {
            mainHandler.post { onEvent(RuntimeEvent.ImageOutput(base64Png)) }
        }

        @JavascriptInterface
        fun onInputRequested(prompt: String) {
            mainHandler.post { onEvent(RuntimeEvent.InputRequested(prompt)) }
        }

        @JavascriptInterface
        fun onRunFinished(success: Boolean, elapsedMs: Long) {
            mainHandler.post { onEvent(RuntimeEvent.RunFinished(success, elapsedMs)) }
        }

        @JavascriptInterface
        fun onReplBanner(banner: String) {
            mainHandler.post { onEvent(RuntimeEvent.ReplBanner(banner)) }
        }

        @JavascriptInterface
        fun onReplStdout(text: String) {
            mainHandler.post { onEvent(RuntimeEvent.ReplStdout(text)) }
        }

        @JavascriptInterface
        fun onReplStderr(text: String) {
            mainHandler.post { onEvent(RuntimeEvent.ReplStderr(text)) }
        }

        @JavascriptInterface
        fun onReplImageOutput(base64Png: String) {
            mainHandler.post { onEvent(RuntimeEvent.ReplImageOutput(base64Png)) }
        }

        @JavascriptInterface
        fun onReplInputRequested(prompt: String) {
            mainHandler.post { onEvent(RuntimeEvent.ReplInputRequested(prompt)) }
        }

        @JavascriptInterface
        fun onReplEvalFinished(needsMoreInput: Boolean) {
            mainHandler.post { onEvent(RuntimeEvent.ReplEvalFinished(needsMoreInput)) }
        }

        @JavascriptInterface
        fun onShellStdout(text: String) {
            mainHandler.post { onEvent(RuntimeEvent.ShellStdout(text)) }
        }

        @JavascriptInterface
        fun onShellStderr(text: String) {
            mainHandler.post { onEvent(RuntimeEvent.ShellStderr(text)) }
        }

        @JavascriptInterface
        fun onShellImageOutput(base64Png: String) {
            mainHandler.post { onEvent(RuntimeEvent.ShellImageOutput(base64Png)) }
        }

        @JavascriptInterface
        fun onShellInputRequested(prompt: String) {
            mainHandler.post { onEvent(RuntimeEvent.ShellInputRequested(prompt)) }
        }

        @JavascriptInterface
        fun onShellClear() {
            mainHandler.post { onEvent(RuntimeEvent.ShellClear) }
        }

        @JavascriptInterface
        fun onShellCommandFinished(cwd: String, success: Boolean) {
            mainHandler.post { onEvent(RuntimeEvent.ShellCommandFinished(cwd, success)) }
        }

        @JavascriptInterface
        fun onWorkspaceFileSynced(action: String, fileName: String, content: String) {
            mainHandler.post {
                onEvent(RuntimeEvent.WorkspaceFileSynced(action, fileName, content))
            }
        }

        @JavascriptInterface
        fun onPackageEvent(packageName: String, state: String, message: String) {
            mainHandler.post {
                onEvent(RuntimeEvent.PackageEvent(packageName, state, message))
            }
        }

        @JavascriptInterface
        fun onPackagePersistedChange(packageName: String, action: String) {
            mainHandler.post {
                onEvent(RuntimeEvent.PackagePersistedChange(packageName, action))
            }
        }

        @JavascriptInterface
        fun onInstalledPackages(packagesJson: String) {
            mainHandler.post {
                val parsed = mutableListOf<InstalledPackage>()
                try {
                    val arr = JSONArray(packagesJson)
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        parsed.add(
                            InstalledPackage(
                                name = obj.optString("name"),
                                version = obj.optString("version")
                            )
                        )
                    }
                } catch (_: Exception) {
                }
                onEvent(RuntimeEvent.InstalledPackagesUpdated(parsed))
            }
        }
    }
}
