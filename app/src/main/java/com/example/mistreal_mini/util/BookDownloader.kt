package com.example.mistreal_mini.util

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream

/**
 * Streams a book PDF directly to disk — deliberately NOT a base64 round
 * trip like MediaEditorUtil's other save functions, since these files run
 * 10-100+MB (confirmed against real Archive.org items) and loading one
 * fully into memory as a base64 string first would be wasteful at best,
 * an OOM risk at worst. [onProgress] reports bytes so a caller can show a
 * real download bar for something this size, not just a spinner.
 */
object BookDownloader {
    private val client = OkHttpClient.Builder().build()

    /**
     * Downloads into this app's own permanent storage (filesDir, not
     * cacheDir — same reasoning as every other "referenced from a
     * persisted row" file in this app: cacheDir is OS-reclaimable at any
     * time) for in-app reading via PdfViewerScreen. Returns the local File
     * (PdfRenderer needs a real file descriptor, not a content:// Uri).
     */
    suspend fun downloadForReading(
        context: Context,
        url: String,
        fileName: String,
        onProgress: (downloaded: Long, total: Long) -> Unit = { _, _ -> }
    ): File? = withContext(Dispatchers.IO) {
        try {
            val dir = File(context.filesDir, "books").apply { mkdirs() }
            val target = File(dir, fileName.ifBlank { "book_${System.currentTimeMillis()}.pdf" })
            // Already downloaded (e.g. reopening a book) — skip re-fetching
            // a potentially 100MB+ file for no reason.
            if (target.exists() && target.length() > 0) return@withContext target

            streamToFile(url, target, onProgress)
            target
        } catch (e: Exception) {
            Timber.e(e, "BookDownloader.downloadForReading failed for $url")
            null
        }
    }

    /**
     * Saves a book PDF into the public Downloads folder — same MediaStore.
     * Downloads + pre-API-29 filesDir/FileProvider split MediaEditorUtil.
     * saveBase64File already draws for AI-generated files, just streaming
     * instead of writing a decoded byte array in one shot.
     */
    suspend fun saveToDownloads(
        context: Context,
        url: String,
        fileName: String,
        onProgress: (downloaded: Long, total: Long) -> Unit = { _, _ -> }
    ): Uri? = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                    put(MediaStore.Downloads.RELATIVE_PATH, "Download/Mistreal")
                }
                val destUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return@withContext null
                resolver.openOutputStream(destUri)?.use { out -> streamToStream(url, out, onProgress) }
                destUri
            } else {
                val file = File(context.cacheDir, fileName)
                streamToFile(url, file, onProgress)
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            }
        } catch (e: Exception) {
            Timber.e(e, "BookDownloader.saveToDownloads failed for $url")
            null
        }
    }

    private fun streamToFile(url: String, target: File, onProgress: (Long, Long) -> Unit) {
        FileOutputStream(target).use { out -> streamToStream(url, out, onProgress) }
    }

    private fun streamToStream(url: String, out: java.io.OutputStream, onProgress: (Long, Long) -> Unit) {
        val request = Request.Builder().url(url).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw java.io.IOException("HTTP ${response.code} downloading $url")
            val body = response.body ?: throw java.io.IOException("Empty response body for $url")
            val total = body.contentLength()
            var downloaded = 0L
            body.byteStream().use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    out.write(buffer, 0, read)
                    downloaded += read
                    onProgress(downloaded, total)
                }
            }
        }
    }
}
