package com.example.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

data class CacheClearResult(
    val freedBytes: Long,
    val remainingBytes: Long
)

/**
 * Calculates and cleans temporary files & WebView/runtime caches without touching
 * user-saved Python scripts (`pycraft_workspace.json`) or DataStore settings/packages.
 */
class StorageCacheManager(private val context: Context) {

    suspend fun calculateCacheSizeBytes(): Long = withContext(Dispatchers.IO) {
        var total = 0L
        cacheDirectories().forEach { dir ->
            total += folderSize(dir)
        }
        // Include any stray .tmp files inside filesDir (never pycraft_workspace.json)
        context.filesDir.listFiles()?.forEach { file ->
            if (file.isFile && (file.name.endsWith(".tmp") || file.name.endsWith(".pyc"))) {
                total += file.length()
            }
        }
        total
    }

    suspend fun clearCacheAndTempFiles(): CacheClearResult = withContext(Dispatchers.IO) {
        val before = calculateCacheSizeBytes()
        cacheDirectories().forEach { dir ->
            deleteChildrenSafely(dir)
        }
        context.filesDir.listFiles()?.forEach { file ->
            if (file.isFile && (file.name.endsWith(".tmp") || file.name.endsWith(".pyc"))) {
                runCatching { file.delete() }
            }
        }
        val after = calculateCacheSizeBytes()
        CacheClearResult(
            freedBytes = (before - after).coerceAtLeast(0L),
            remainingBytes = after
        )
    }

    private fun cacheDirectories(): List<File> {
        val dirs = mutableListOf<File>()
        context.cacheDir?.let { dirs.add(it) }
        context.codeCacheDir?.let { dirs.add(it) }
        context.externalCacheDir?.let { dirs.add(it) }
        // WebView HTTP/shader cache inside app_webview (safe to clean; never touches workspace json)
        val appWebView = File(context.dataDir, "app_webview")
        if (appWebView.exists()) {
            listOf("Cache", "Code Cache", "GPUCache", "Default/Cache", "Default/Code Cache", "Default/GPUCache")
                .map { File(appWebView, it) }
                .filter { it.exists() && it.isDirectory }
                .forEach { dirs.add(it) }
        }
        return dirs.distinctBy { it.absolutePath }
    }

    private fun folderSize(file: File): Long {
        if (!file.exists()) return 0L
        if (file.isFile) return file.length()
        var sum = 0L
        file.listFiles()?.forEach { child ->
            sum += folderSize(child)
        }
        return sum
    }

    private fun deleteChildrenSafely(dir: File) {
        if (!dir.exists() || !dir.isDirectory) return
        dir.listFiles()?.forEach { child ->
            runCatching {
                if (child.isDirectory) {
                    child.deleteRecursively()
                } else {
                    child.delete()
                }
            }
        }
    }

    companion object {
        fun formatBytes(bytes: Long): String {
            if (bytes < 1024L) return "$bytes B"
            val kb = bytes / 1024.0
            if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
            val mb = kb / 1024.0
            if (mb < 1024.0) return String.format(Locale.US, "%.2f MB", mb)
            val gb = mb / 1024.0
            return String.format(Locale.US, "%.2f GB", gb)
        }
    }
}
