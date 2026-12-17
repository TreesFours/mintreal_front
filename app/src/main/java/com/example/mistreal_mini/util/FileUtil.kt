package com.example.mistreal_mini.util

import android.content.Context
import android.net.Uri
import android.util.Base64
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream

object FileUtil {
    // Was a plain blocking function called straight from a main-dispatcher
    // coroutine (no Dispatchers.IO switch), and silently swallowed every
    // exception with zero logging -- a revoked content:// read permission,
    // a transient I/O error, anything at all just produced a quiet null
    // with no trace. Callers that only checked "is a Uri attached" (not
    // "did the encode actually succeed") would then post with no media at
    // all, surfacing as Zernio's own "media required" rejection with no
    // indication the attachment had silently dropped out on-device.
    suspend fun uriToBase64(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            val inputStream: InputStream? = context.contentResolver.openInputStream(uri)
            val bytes = inputStream?.readBytes()
            inputStream?.close()
            if (bytes != null) {
                Base64.encodeToString(bytes, Base64.NO_WRAP)
            } else null
        } catch (e: Exception) {
            timber.log.Timber.w(e, "FileUtil.uriToBase64 failed for $uri")
            null
        }
    }

    fun getMimeType(context: Context, uri: Uri): String? {
        return context.contentResolver.getType(uri)
    }

    /**
     * Copies [uri]'s bytes into this app's own filesDir and returns a
     * FileProvider content:// Uri over that copy. A picked gallery/file-
     * picker Uri's one-time read-permission grant is NOT guaranteed to
     * survive process death (confirmed: GetMultipleContents/GetContent
     * launchers never call takePersistableUriPermission anywhere in this
     * codebase) -- so a chat attachment referencing the ORIGINAL Uri would
     * silently fail to load the next time the app cold-starts, even though
     * its row is still in Room. Returns the original [uri] unchanged if the
     * copy fails, so a transient I/O error degrades to "today's session
     * still works" rather than losing the attachment outright.
     */
    suspend fun persistUri(context: Context, uri: Uri): Uri = withContext(Dispatchers.IO) {
        try {
            val mimeType = context.contentResolver.getType(uri)
            val extension = android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType) ?: "bin"
            val mediaDir = File(context.filesDir, "chat_attachments").apply { mkdirs() }
            val file = File(mediaDir, "${System.currentTimeMillis()}_${(0..9999).random()}.$extension")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(file).use { output -> input.copyTo(output) }
            } ?: return@withContext uri
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        } catch (e: Exception) {
            timber.log.Timber.w(e, "FileUtil.persistUri failed for $uri — keeping original Uri")
            uri
        }
    }

    // 🛡️ Zero-Defect Fix #2: Multi-threaded File Handling
    suspend fun uriToMultipart(context: Context, uri: Uri, partName: String): MultipartBody.Part? = withContext(Dispatchers.IO) {
        return@withContext try {
            val contentResolver = context.contentResolver
            val mimeType = contentResolver.getType(uri) ?: "application/octet-stream"
            val inputStream = contentResolver.openInputStream(uri) ?: return@withContext null
            
            val tempFile = File(context.cacheDir, "upload_${System.currentTimeMillis()}")
            val outputStream = FileOutputStream(tempFile)
            
            // Professional Byte-Level Streaming
            inputStream.use { input ->
                outputStream.use { output ->
                    input.copyTo(output)
                }
            }

            val requestFile = tempFile.asRequestBody(mimeType.toMediaTypeOrNull())
            MultipartBody.Part.createFormData(partName, tempFile.name, requestFile)
        } catch (e: Exception) {
            null
        }
    }
}
