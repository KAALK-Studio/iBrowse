package com.example.download

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.URLUtil
import androidx.core.content.FileProvider
import com.example.model.DownloadItem
import com.example.model.DownloadStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URL
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Concurrent Download Manager supporting Pause / Resume (HTTP Range), Cancel, Retry,
 * suspicious file detection, and automatic routing through the active SOCKS5/SSH bridge.
 */
class BrowserDownloadManager(
    private val context: Context,
    private val proxyPortProvider: () -> Int?
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val tempDir = File(context.cacheDir, "ibrowse_downloads").apply { mkdirs() }

    private val _downloads = MutableStateFlow<List<DownloadItem>>(emptyList())
    val downloads: StateFlow<List<DownloadItem>> = _downloads.asStateFlow()

    fun inspectDownloadRisk(
        url: String,
        contentDisposition: String?,
        mimeType: String?
    ): Triple<String, String, String?> {
        val fileName = URLUtil.guessFileName(url, contentDisposition, mimeType).ifBlank { "download.bin" }
        val resolvedMime = mimeType?.takeIf { it.isNotBlank() } ?: guessMimeFromFileName(fileName)
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
        val lowerMime = resolvedMime.lowercase(Locale.US)

        val reason = when {
            ext in DANGEROUS_EXTENSIONS ->
                "Executable or package file (.$ext) could harm your device if untrusted."
            lowerMime in DANGEROUS_MIME_TYPES ->
                "Potentially risky binary/package MIME type ($resolvedMime)."
            else -> null
        }
        return Triple(fileName, resolvedMime, reason)
    }

    fun enqueueDownload(
        url: String,
        fileName: String,
        mimeType: String,
        isSuspicious: Boolean,
        suspiciousReason: String?,
        userAgent: String? = null
    ): DownloadItem {
        val item = DownloadItem(
            url = url,
            fileName = fileName,
            mimeType = mimeType,
            status = DownloadStatus.QUEUED,
            isSuspicious = isSuspicious,
            suspiciousReason = suspiciousReason
        )
        _downloads.update { listOf(item) + it }
        launchDownloadJob(item, userAgent)
        return item
    }

    fun pauseDownload(id: String) {
        activeJobs.remove(id)?.cancel()
        updateItem(id) { item ->
            if (item.status == DownloadStatus.DOWNLOADING || item.status == DownloadStatus.QUEUED) {
                item.copy(status = DownloadStatus.PAUSED)
            } else item
        }
    }

    fun resumeDownload(id: String) {
        val item = _downloads.value.firstOrNull { it.id == id } ?: return
        if (item.status == DownloadStatus.PAUSED || item.status == DownloadStatus.FAILED) {
            launchDownloadJob(item, null)
        }
    }

    fun cancelDownload(id: String) {
        activeJobs.remove(id)?.cancel()
        partFileFor(id).delete()
        updateItem(id) { it.copy(status = DownloadStatus.CANCELED, errorMessage = null) }
    }

    fun removeDownload(id: String) {
        activeJobs.remove(id)?.cancel()
        partFileFor(id).delete()
        _downloads.update { list -> list.filterNot { it.id == id } }
    }

    fun openDownloadedFile(item: DownloadItem): Boolean {
        val uriStr = item.localUriString ?: return false
        return runCatching {
            val uri = Uri.parse(uriStr)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, item.mimeType.ifBlank { "*/*" })
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    private fun launchDownloadJob(item: DownloadItem, userAgent: String?) {
        activeJobs.remove(item.id)?.cancel()
        val job = scope.launch {
            val partFile = partFileFor(item.id)
            var existingBytes = if (partFile.exists()) partFile.length() else 0L
            updateItem(item.id) {
                it.copy(status = DownloadStatus.DOWNLOADING, errorMessage = null, bytesDownloaded = existingBytes)
            }

            var conn: HttpURLConnection? = null
            try {
                val urlObj = URL(item.url)
                val proxyPort = proxyPortProvider()
                val proxy = if (proxyPort != null) {
                    Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", proxyPort))
                } else {
                    Proxy.NO_PROXY
                }

                conn = (urlObj.openConnection(proxy) as HttpURLConnection).apply {
                    connectTimeout = 15_000
                    readTimeout = 30_000
                    instanceFollowRedirects = true
                    if (!userAgent.isNullOrBlank()) {
                        setRequestProperty("User-Agent", userAgent)
                    }
                    if (existingBytes > 0L) {
                        setRequestProperty("Range", "bytes=$existingBytes-")
                    }
                }

                val code = conn.responseCode
                val appendMode = existingBytes > 0L && code == HttpURLConnection.HTTP_PARTIAL
                if (!appendMode) {
                    existingBytes = 0L
                }
                if (code !in 200..299) {
                    throw IOException("HTTP $code")
                }

                val contentLen = conn.contentLengthLong
                val totalBytes = if (contentLen > 0L) {
                    if (appendMode) existingBytes + contentLen else contentLen
                } else -1L

                updateItem(item.id) { it.copy(totalBytes = totalBytes, bytesDownloaded = existingBytes) }

                var downloaded = existingBytes
                var lastUiEmitMs = 0L

                conn.inputStream.use { input ->
                    FileOutputStream(partFile, appendMode).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (isActive) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read

                            val now = System.currentTimeMillis()
                            if (now - lastUiEmitMs >= 160L) {
                                lastUiEmitMs = now
                                updateItem(item.id) {
                                    it.copy(bytesDownloaded = downloaded, totalBytes = totalBytes)
                                }
                            }
                        }
                    }
                }

                if (!isActive) return@launch

                val savedUri = commitToDownloads(partFile, item.fileName, item.mimeType)
                partFile.delete()
                updateItem(item.id) {
                    it.copy(
                        bytesDownloaded = downloaded,
                        totalBytes = if (totalBytes > 0) totalBytes else downloaded,
                        status = DownloadStatus.COMPLETED,
                        localUriString = savedUri?.toString(),
                        errorMessage = null
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                updateItem(item.id) {
                    it.copy(
                        status = DownloadStatus.FAILED,
                        errorMessage = e.message ?: "Download failed"
                    )
                }
            } finally {
                runCatching { conn?.disconnect() }
                activeJobs.remove(item.id)
            }
        }
        activeJobs[item.id] = job
    }

    private fun commitToDownloads(sourceFile: File, fileName: String, mimeType: String): Uri? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType.ifBlank { "application/octet-stream" })
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/iBrowse")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(sourceFile).use { input ->
                    input.copyTo(out)
                }
            }
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return uri
        } else {
            val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
            if (!dir.exists()) dir.mkdirs()
            val dest = File(dir, uniqueFileName(dir, fileName))
            FileInputStream(sourceFile).use { input ->
                FileOutputStream(dest).use { out -> input.copyTo(out) }
            }
            return runCatching {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", dest)
            }.getOrElse { Uri.fromFile(dest) }
        }
    }

    private fun uniqueFileName(dir: File, fileName: String): String {
        var candidate = fileName
        var idx = 1
        val base = fileName.substringBeforeLast('.', fileName)
        val ext = fileName.substringAfterLast('.', "")
        while (File(dir, candidate).exists()) {
            candidate = if (ext.isNotEmpty()) "${base}_$idx.$ext" else "${base}_$idx"
            idx++
        }
        return candidate
    }

    private fun partFileFor(id: String): File = File(tempDir, "$id.part")

    private fun updateItem(id: String, transform: (DownloadItem) -> DownloadItem) {
        _downloads.update { list -> list.map { if (it.id == id) transform(it) else it } }
    }

    fun shutdown() {
        activeJobs.values.forEach { it.cancel() }
        activeJobs.clear()
    }

    companion object {
        private val DANGEROUS_EXTENSIONS = setOf(
            "apk", "xapk", "apks", "exe", "msi", "bat", "cmd", "sh", "vbs", "jar", "scr", "dmg", "deb", "rpm"
        )
        private val DANGEROUS_MIME_TYPES = setOf(
            "application/vnd.android.package-archive",
            "application/x-msdownload",
            "application/x-msdos-program",
            "application/x-sh",
            "application/java-archive"
        )

        private fun guessMimeFromFileName(fileName: String): String {
            return when (fileName.substringAfterLast('.', "").lowercase(Locale.US)) {
                "pdf" -> "application/pdf"
                "apk" -> "application/vnd.android.package-archive"
                "zip" -> "application/zip"
                "png" -> "image/png"
                "jpg", "jpeg" -> "image/jpeg"
                "webp" -> "image/webp"
                "mp4" -> "video/mp4"
                "mp3" -> "audio/mpeg"
                "txt" -> "text/plain"
                else -> "application/octet-stream"
            }
        }
    }
}
