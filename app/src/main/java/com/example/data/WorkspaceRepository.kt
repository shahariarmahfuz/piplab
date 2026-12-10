package com.example.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import com.example.model.AppThemeMode
import com.example.model.EditorSettings
import com.example.model.PyFile
import com.example.model.StarterTemplates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "pycraft_editor_settings"
)

data class WorkspaceSnapshot(
    val files: List<PyFile>,
    val activeFileId: String
)

class WorkspaceRepository(private val context: Context) {

    private val workspaceFile: File
        get() = File(context.filesDir, "pycraft_workspace.json")

    private object Keys {
        val FONT_SIZE = intPreferencesKey("font_size_sp")
        val TAB_SIZE = intPreferencesKey("tab_size")
        val WORD_WRAP = booleanPreferencesKey("word_wrap")
        val AMOLED_BLACK = booleanPreferencesKey("amoled_black")
        val AUTO_CLOSE_PAIRS = booleanPreferencesKey("auto_close_pairs")
        val LIVE_SYNTAX_ERRORS = booleanPreferencesKey("live_syntax_errors")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val SAVED_PACKAGES = stringSetPreferencesKey("saved_user_packages")
        val SHELL_HISTORY_JSON = stringPreferencesKey("shell_history_json")
        val REPL_HISTORY_JSON = stringPreferencesKey("repl_history_json")
        val RUNTIME_VERSION_MARKER = stringPreferencesKey("runtime_version_marker")
    }

    val savedPackagesFlow: Flow<List<String>> = context.settingsDataStore.data.map { prefs ->
        (prefs[Keys.SAVED_PACKAGES] ?: emptySet()).sorted()
    }

    val shellHistoryFlow: Flow<List<String>> = context.settingsDataStore.data.map { prefs ->
        parseStringList(prefs[Keys.SHELL_HISTORY_JSON])
    }

    val replHistoryFlow: Flow<List<String>> = context.settingsDataStore.data.map { prefs ->
        parseStringList(prefs[Keys.REPL_HISTORY_JSON])
    }

    suspend fun saveShellHistory(history: List<String>) {
        val trimmed = history.takeLast(60)
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.SHELL_HISTORY_JSON] = encodeStringList(trimmed)
        }
    }

    suspend fun saveReplHistory(history: List<String>) {
        val trimmed = history.takeLast(60)
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.REPL_HISTORY_JSON] = encodeStringList(trimmed)
        }
    }

    /**
     * Checks once per app version whether runtime bootstrap/cache assets have been verified.
     * Avoids redundant asset checks/extraction on every script execution.
     */
    suspend fun isRuntimeVersionCached(): Boolean {
        val expected = currentRuntimeVersionMarker()
        val stored = context.settingsDataStore.data.map { it[Keys.RUNTIME_VERSION_MARKER] }.first()
        return stored == expected
    }

    suspend fun markRuntimeVersionCached() {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.RUNTIME_VERSION_MARKER] = currentRuntimeVersionMarker()
        }
    }

    private fun currentRuntimeVersionMarker(): String =
        "${BuildConfig.VERSION_NAME}_${BuildConfig.VERSION_CODE}_pyodide_0.26.4"

    suspend fun addSavedPackage(packageName: String) {
        val clean = packageName.trim().lowercase()
        if (clean.isEmpty() || clean == "micropip") return
        context.settingsDataStore.edit { prefs ->
            val current = prefs[Keys.SAVED_PACKAGES] ?: emptySet()
            prefs[Keys.SAVED_PACKAGES] = current + clean
        }
    }

    suspend fun removeSavedPackage(packageName: String) {
        val clean = packageName.trim().lowercase()
        if (clean.isEmpty()) return
        context.settingsDataStore.edit { prefs ->
            val current = prefs[Keys.SAVED_PACKAGES] ?: emptySet()
            prefs[Keys.SAVED_PACKAGES] = current.filterNot { it.equals(clean, ignoreCase = true) }.toSet()
        }
    }

    val settingsFlow: Flow<EditorSettings> = context.settingsDataStore.data.map { prefs ->
        EditorSettings(
            fontSizeSp = (prefs[Keys.FONT_SIZE] ?: 14).coerceIn(12, 22),
            tabSize = if (prefs[Keys.TAB_SIZE] == 2) 2 else 4,
            wordWrap = prefs[Keys.WORD_WRAP] ?: false,
            amoledBlack = prefs[Keys.AMOLED_BLACK] ?: false,
            autoClosePairs = prefs[Keys.AUTO_CLOSE_PAIRS] ?: true,
            liveSyntaxErrors = prefs[Keys.LIVE_SYNTAX_ERRORS] ?: true,
            themeMode = parseThemeMode(prefs[Keys.THEME_MODE])
        )
    }

    suspend fun updateSettings(transform: (EditorSettings) -> EditorSettings) {
        context.settingsDataStore.edit { prefs ->
            val current = EditorSettings(
                fontSizeSp = (prefs[Keys.FONT_SIZE] ?: 14).coerceIn(12, 22),
                tabSize = if (prefs[Keys.TAB_SIZE] == 2) 2 else 4,
                wordWrap = prefs[Keys.WORD_WRAP] ?: false,
                amoledBlack = prefs[Keys.AMOLED_BLACK] ?: false,
                autoClosePairs = prefs[Keys.AUTO_CLOSE_PAIRS] ?: true,
                liveSyntaxErrors = prefs[Keys.LIVE_SYNTAX_ERRORS] ?: true,
                themeMode = parseThemeMode(prefs[Keys.THEME_MODE])
            )
            val updated = transform(current)
            prefs[Keys.FONT_SIZE] = updated.fontSizeSp.coerceIn(12, 22)
            prefs[Keys.TAB_SIZE] = if (updated.tabSize == 2) 2 else 4
            prefs[Keys.WORD_WRAP] = updated.wordWrap
            prefs[Keys.AMOLED_BLACK] = updated.amoledBlack
            prefs[Keys.AUTO_CLOSE_PAIRS] = updated.autoClosePairs
            prefs[Keys.LIVE_SYNTAX_ERRORS] = updated.liveSyntaxErrors
            prefs[Keys.THEME_MODE] = updated.themeMode.name
        }
    }

    suspend fun loadWorkspace(): WorkspaceSnapshot = withContext(Dispatchers.IO) {
        val file = workspaceFile
        if (!file.exists()) {
            return@withContext createDefaultWorkspace()
        }
        try {
            val raw = file.readText(Charsets.UTF_8)
            val root = JSONObject(raw)
            val filesArray = root.optJSONArray("files") ?: JSONArray()
            val files = mutableListOf<PyFile>()
            for (i in 0 until filesArray.length()) {
                val obj = filesArray.getJSONObject(i)
                val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                val name = obj.optString("name").takeIf { it.isNotBlank() } ?: "untitled.py"
                val content = obj.optString("content", "")
                val lastModified = obj.optLong("lastModified", System.currentTimeMillis())
                files.add(PyFile(id = id, name = name, content = content, lastModified = lastModified))
            }
            if (files.isEmpty()) {
                return@withContext createDefaultWorkspace()
            }
            val savedActive = root.optString("activeFileId")
            val activeId = if (files.any { it.id == savedActive }) savedActive else files.first().id
            WorkspaceSnapshot(files = files, activeFileId = activeId)
        } catch (_: Exception) {
            createDefaultWorkspace()
        }
    }

    suspend fun saveWorkspace(files: List<PyFile>, activeFileId: String) = withContext(Dispatchers.IO) {
        try {
            val root = JSONObject().apply {
                put("activeFileId", activeFileId)
                put(
                    "files",
                    JSONArray().apply {
                        files.forEach { f ->
                            put(
                                JSONObject().apply {
                                    put("id", f.id)
                                    put("name", f.name)
                                    put("content", f.content)
                                    put("lastModified", f.lastModified)
                                }
                            )
                        }
                    }
                )
            }
            val tmpFile = File(context.filesDir, "pycraft_workspace.json.tmp")
            tmpFile.writeText(root.toString(), Charsets.UTF_8)
            if (!tmpFile.renameTo(workspaceFile)) {
                workspaceFile.writeText(root.toString(), Charsets.UTF_8)
                tmpFile.delete()
            }
        } catch (_: Exception) {
        }
    }

    suspend fun importFileFromUri(uri: Uri): Pair<String, String>? = withContext(Dispatchers.IO) {
        try {
            val content = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use {
                it.readText()
            } ?: return@withContext null

            var displayName: String? = null
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) displayName = cursor.getString(idx)
                    }
                }
            val rawName = displayName?.trim().takeIf { !it.isNullOrBlank() } ?: "imported.py"
            val pyName = if (rawName.endsWith(".py", ignoreCase = true)) rawName else "$rawName.py"
            pyName to content
        } catch (_: Exception) {
            null
        }
    }

    suspend fun exportFileToUri(uri: Uri, content: String): Boolean = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.openOutputStream(uri, "wt")?.bufferedWriter()?.use {
                it.write(content)
            } != null
        } catch (_: Exception) {
            false
        }
    }

    private fun parseThemeMode(raw: String?): AppThemeMode = when (raw) {
        AppThemeMode.LIGHT.name -> AppThemeMode.LIGHT
        AppThemeMode.SYSTEM.name -> AppThemeMode.SYSTEM
        else -> AppThemeMode.DARK
    }

    private fun parseStringList(json: String?): List<String> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(json)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val item = arr.optString(i)
                    if (item.isNotBlank()) add(item)
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun encodeStringList(items: List<String>): String {
        val arr = JSONArray()
        items.forEach { arr.put(it) }
        return arr.toString()
    }

    private fun createDefaultWorkspace(): WorkspaceSnapshot {
        val defaultTemplate = StarterTemplates.all.first()
        val mainFile = PyFile(
            id = "default_main_py",
            name = defaultTemplate.fileName,
            content = defaultTemplate.code
        )
        return WorkspaceSnapshot(files = listOf(mainFile), activeFileId = mainFile.id)
    }
}
