package com.example.data.remote

import android.net.Uri
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageMetadata
import com.google.firebase.storage.storage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

data class VaultStorageUploadResult(
    val downloadUrl: String,
    val storagePath: String,
    val fileName: String,
    val sizeBytes: Long
)

/**
 * Direct streaming uploader/downloader using Firebase Storage (zero Base64 in Firestore,
 * no 1MB / 6MB / 10MB file size cap) with real-time 0%–100% progress callbacks.
 * Gracefully returns null when offline or Storage is unavailable so files stay safe locally
 * and automatically sync later.
 */
object VaultStorageUploader {
    private const val TAG = "VaultStorageUploader"
    private const val ROOT_FOLDER = "khodiyarroundfieldapp/vault"

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(120, TimeUnit.SECONDS)
            .build()
    }

    private fun storageInstanceOrNull(): FirebaseStorage? {
        return runCatching {
            val authUser = Firebase.auth.currentUser ?: return null
            if (authUser.uid.isBlank()) return null
            Firebase.storage
        }.onFailure {
            Log.w(TAG, "Firebase Storage unavailable: ${it.message}")
        }.getOrNull()
    }

    fun isCloudUploadAvailable(): Boolean = storageInstanceOrNull() != null

    suspend fun uploadFile(
        localFile: File,
        docId: String,
        displayName: String,
        mimeType: String,
        assetKind: String,
        ownerUid: String,
        onProgress: ((Int) -> Unit)? = null
    ): VaultStorageUploadResult? = withContext(Dispatchers.IO) {
        if (!localFile.exists() || localFile.length() <= 0L) return@withContext null
        val storage = storageInstanceOrNull() ?: return@withContext null
        val uid = ownerUid.ifBlank { runCatching { Firebase.auth.currentUser?.uid }.getOrNull().orEmpty() }
        if (uid.isBlank()) return@withContext null

        val safeName = displayName
            .replace(Regex("[^a-zA-Z0-9._\\- ]"), "_")
            .trim()
            .ifBlank { localFile.name }
            .take(120)
        val safeDocId = docId.ifBlank { "doc_${System.currentTimeMillis()}" }
            .replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        val fileSegment = if (assetKind.equals("PDF", ignoreCase = true)) {
            safeName
        } else {
            "${assetKind.lowercase()}_${System.currentTimeMillis()}_$safeName"
        }
        val storagePath = "$ROOT_FOLDER/$safeDocId/$fileSegment"

        return@withContext try {
            val ref = storage.reference.child(storagePath)
            val metadata = StorageMetadata.Builder()
                .setContentType(mimeType)
                .setCustomMetadata("docId", safeDocId)
                .setCustomMetadata("assetKind", assetKind)
                .setCustomMetadata("originalName", displayName.take(200))
                .build()

            val uploadTask = ref.putFile(Uri.fromFile(localFile), metadata)
            onProgress?.invoke(0)
            uploadTask.addOnProgressListener { snap ->
                val total = snap.totalByteCount
                if (total > 0L) {
                    val pct = ((snap.bytesTransferred * 100L) / total).toInt().coerceIn(0, 100)
                    onProgress?.invoke(pct)
                }
            }
            uploadTask.await()
            val downloadUrl = ref.downloadUrl.await().toString()
            onProgress?.invoke(100)
            VaultStorageUploadResult(
                downloadUrl = downloadUrl,
                storagePath = storagePath,
                fileName = displayName.ifBlank { localFile.name },
                sizeBytes = localFile.length()
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Direct Storage upload failed for ${localFile.name}: ${e.message}")
            null
        }
    }

    suspend fun downloadFileFromUrl(
        downloadUrl: String,
        targetFile: File,
        onProgress: ((Int) -> Unit)? = null
    ): Boolean = withContext(Dispatchers.IO) {
        if (downloadUrl.isBlank()) return@withContext false
        if (targetFile.exists() && targetFile.length() > 0L) {
            onProgress?.invoke(100)
            return@withContext true
        }
        targetFile.parentFile?.mkdirs()

        // First try streaming via Firebase Storage SDK if it's a Firebase Storage URL
        val sdkDownloaded = runCatching {
            val storage = Firebase.storage
            val ref = storage.getReferenceFromUrl(downloadUrl)
            val task = ref.getFile(targetFile)
            task.addOnProgressListener { snap ->
                val total = snap.totalByteCount
                if (total > 0L) {
                    val pct = ((snap.bytesTransferred * 100L) / total).toInt().coerceIn(0, 100)
                    onProgress?.invoke(pct)
                }
            }
            task.await()
            targetFile.exists() && targetFile.length() > 0L
        }.getOrDefault(false)
        if (sdkDownloaded) {
            onProgress?.invoke(100)
            return@withContext true
        }

        // Fallback: streaming OkHttp download directly to disk (zero RAM bloat)
        return@withContext try {
            val req = Request.Builder().url(downloadUrl).build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext false
                val body = resp.body ?: return@withContext false
                val total = body.contentLength()
                val tmpFile = File(targetFile.parentFile, "${targetFile.name}.part")
                body.byteStream().use { input ->
                    FileOutputStream(tmpFile).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var bytesRead = 0L
                        var count: Int
                        while (input.read(buffer).also { count = it } != -1) {
                            output.write(buffer, 0, count)
                            bytesRead += count
                            if (total > 0L) {
                                val pct = ((bytesRead * 100L) / total).toInt().coerceIn(0, 100)
                                onProgress?.invoke(pct)
                            }
                        }
                        output.flush()
                    }
                }
                if (targetFile.exists()) runCatching { targetFile.delete() }
                tmpFile.renameTo(targetFile) && targetFile.exists() && targetFile.length() > 0L
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Streaming download failed: ${e.message}")
            runCatching { targetFile.delete() }
            false
        }
    }

    suspend fun deleteRemoteFile(storagePath: String, downloadUrl: String) = withContext(Dispatchers.IO) {
        val storage = storageInstanceOrNull() ?: return@withContext
        runCatching {
            when {
                storagePath.isNotBlank() -> storage.reference.child(storagePath).delete().await()
                downloadUrl.isNotBlank() -> storage.getReferenceFromUrl(downloadUrl).delete().await()
            }
        }
    }
}
