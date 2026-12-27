package com.example.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.storage.StorageException
import com.google.firebase.storage.StorageMetadata
import com.google.firebase.storage.storage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.UUID

sealed interface MediaUploadState {
    data object Idle : MediaUploadState
    data class Uploading(
        val stage: String,
        val bytesTransferred: Long,
        val totalBytes: Long,
        val percent: Int,
    ) : MediaUploadState
    data class Success(val result: UploadedMediaResult) : MediaUploadState
    data class Error(val message: String, val bucketMissing: Boolean = false) : MediaUploadState
}

data class UploadedMediaResult(
    val videoId: String,
    val videoDownloadUrl: String,
    val storageVideoPath: String,
    val thumbnailDownloadUrl: String?,
    val storageThumbPath: String?,
    val fileSizeBytes: Long,
)

class VyroStorageUploader(private val context: Context) : VyroMediaUploader {

    override val providerName: String = "Firebase Storage"

    private val storage by lazy { Firebase.storage }

    companion object {
        private const val TAG = "VyroStorageUploader"
        const val EXPECTED_BUCKET = "gen-lang-client-0516669493.firebasestorage.app"
        const val MAX_VIDEO_BYTES = 250L * 1024L * 1024L
        const val MAX_IMAGE_BYTES = 10L * 1024L * 1024L

        val ALLOWED_VIDEO_MIMES = setOf(
            "video/mp4",
            "video/webm",
            "video/quicktime",
            "video/x-matroska",
            "video/mkv",
            "video/3gpp",
            "video/mpeg",
        )

        val ALLOWED_IMAGE_MIMES = setOf(
            "image/jpeg",
            "image/jpg",
            "image/png",
            "image/webp",
            "image/gif",
            "image/heic",
            "image/heif",
        )

        fun isAllowedVideoMime(mime: String?): Boolean =
            mime == null || mime.lowercase() in ALLOWED_VIDEO_MIMES

        fun isAllowedImageMime(mime: String?): Boolean =
            mime == null || mime.lowercase() in ALLOWED_IMAGE_MIMES
    }

    private fun visibilityFolder(visibility: String): String = when (visibility.uppercase()) {
        "PUBLIC" -> "public"
        "UNLISTED" -> "unlisted"
        else -> "private"
    }

    private fun readFileSize(uri: Uri): Long {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getLong(0) else 0L
            } ?: 0L
        } catch (_: Exception) {
            0L
        }
    }

    private fun guessExtension(mimeType: String?, fallback: String): String = when {
        mimeType == null -> fallback
        mimeType.contains("webm") -> "webm"
        mimeType.contains("quicktime") || mimeType.contains("mov") -> "mov"
        mimeType.contains("matroska") || mimeType.contains("mkv") -> "mkv"
        mimeType.contains("3gpp") -> "3gp"
        mimeType.contains("mpeg") -> "mpg"
        mimeType.contains("mp4") -> "mp4"
        mimeType.contains("png") -> "png"
        mimeType.contains("webp") -> "webp"
        mimeType.contains("gif") -> "gif"
        mimeType.contains("heic") -> "heic"
        mimeType.contains("heif") -> "heif"
        mimeType.contains("jpeg") || mimeType.contains("jpg") -> "jpg"
        else -> fallback
    }

    override fun uploadVideoAndThumbnail(
        ownerId: String,
        videoId: String,
        visibility: String,
        videoUri: Uri,
        thumbnailUri: Uri?,
    ): Flow<MediaUploadState> = callbackFlow {
        if (ownerId.isBlank() || videoId.isBlank()) {
            trySend(MediaUploadState.Error("Missing authenticated user or video ID."))
            close()
            return@callbackFlow
        }

        val configuredBucket = storage.reference.bucket
        if (configuredBucket.isNotBlank() && configuredBucket != EXPECTED_BUCKET) {
            trySend(
                MediaUploadState.Error(
                    "Storage bucket mismatch ($configuredBucket). Expected $EXPECTED_BUCKET — check app/google-services.json."
                )
            )
            close()
            return@callbackFlow
        }

        val folder = visibilityFolder(visibility)
        val resolver = context.contentResolver
        val rawVideoMime = resolver.getType(videoUri)?.lowercase()
        if (!isAllowedVideoMime(rawVideoMime)) {
            trySend(MediaUploadState.Error("Unsupported video format ($rawVideoMime). Use MP4, WebM, MOV, MKV, 3GP, or MPEG."))
            close()
            return@callbackFlow
        }
        val videoMime = rawVideoMime ?: "video/mp4"
        val videoSize = readFileSize(videoUri)

        if (videoSize > MAX_VIDEO_BYTES) {
            trySend(MediaUploadState.Error("Video exceeds the 250 MB upload limit."))
            close()
            return@callbackFlow
        }

        if (thumbnailUri != null) {
            val rawThumbMime = resolver.getType(thumbnailUri)?.lowercase()
            if (!isAllowedImageMime(rawThumbMime)) {
                trySend(MediaUploadState.Error("Unsupported thumbnail format ($rawThumbMime). Use JPG, PNG, WebP, GIF, HEIC, or HEIF."))
                close()
                return@callbackFlow
            }
            val thumbSize = readFileSize(thumbnailUri)
            if (thumbSize > MAX_IMAGE_BYTES) {
                trySend(MediaUploadState.Error("Thumbnail exceeds the 10 MB limit."))
                close()
                return@callbackFlow
            }
        }

        val videoExt = guessExtension(videoMime, "mp4")
        val storageVideoPath = "$folder/videos/$ownerId/$videoId/video.$videoExt"
        val videoRef = storage.reference.child(storageVideoPath)
        val videoMeta = StorageMetadata.Builder()
            .setContentType(videoMime)
            .setCustomMetadata("ownerId", ownerId)
            .setCustomMetadata("visibility", visibility)
            .build()

        var activeTask = videoRef.putFile(videoUri, videoMeta)
        var videoUploaded = false

        trySend(MediaUploadState.Uploading("Uploading video...", 0L, videoSize, 0))

        activeTask.addOnProgressListener { snap ->
            val total = if (snap.totalByteCount > 0) snap.totalByteCount else videoSize
            val pct = if (total > 0) ((snap.bytesTransferred * 100L) / total).toInt().coerceIn(0, 99) else 0
            trySend(
                MediaUploadState.Uploading(
                    stage = "Uploading video...",
                    bytesTransferred = snap.bytesTransferred,
                    totalBytes = total,
                    percent = pct,
                )
            )
        }

        try {
            val videoSnap = activeTask.await()
            videoUploaded = true
            val uploadedBytes = videoSnap.totalByteCount.coerceAtLeast(videoSize)
            val videoDownloadUrl = videoRef.downloadUrl.await().toString()

            var thumbUrl: String? = null
            var storageThumbPath: String? = null

            if (thumbnailUri != null) {
                val thumbMime = resolver.getType(thumbnailUri)?.lowercase() ?: "image/jpeg"
                val thumbExt = guessExtension(thumbMime, "jpg")
                storageThumbPath = "$folder/thumbnails/$ownerId/$videoId/thumb.$thumbExt"
                val thumbRef = storage.reference.child(storageThumbPath)
                val thumbMeta = StorageMetadata.Builder()
                    .setContentType(thumbMime)
                    .setCustomMetadata("ownerId", ownerId)
                    .setCustomMetadata("visibility", visibility)
                    .build()
                trySend(MediaUploadState.Uploading("Uploading thumbnail...", uploadedBytes, uploadedBytes, 95))
                val thumbTask = thumbRef.putFile(thumbnailUri, thumbMeta)
                activeTask = thumbTask
                thumbTask.addOnProgressListener { snap ->
                    val pct = if (snap.totalByteCount > 0) {
                        95 + ((snap.bytesTransferred * 4L) / snap.totalByteCount).toInt().coerceIn(0, 4)
                    } else 95
                    trySend(MediaUploadState.Uploading("Uploading thumbnail...", uploadedBytes, uploadedBytes, pct))
                }
                thumbTask.await()
                thumbUrl = thumbRef.downloadUrl.await().toString()
            }

            trySend(
                MediaUploadState.Success(
                    UploadedMediaResult(
                        videoId = videoId,
                        videoDownloadUrl = videoDownloadUrl,
                        storageVideoPath = storageVideoPath,
                        thumbnailDownloadUrl = thumbUrl,
                        storageThumbPath = storageThumbPath,
                        fileSizeBytes = uploadedBytes,
                    )
                )
            )
        } catch (e: CancellationException) {
            activeTask.cancel()
            if (videoUploaded) {
                withContext(NonCancellable) {
                    deleteStoragePath(storageVideoPath)
                }
            }
            throw e
        } catch (e: Exception) {
            if (videoUploaded) deleteStoragePath(storageVideoPath)
            val storageErr = e as? StorageException
            val isBucketMissing = storageErr?.errorCode == StorageException.ERROR_BUCKET_NOT_FOUND ||
                (e.message?.contains("404", ignoreCase = true) == true) ||
                (e.message?.contains("does not exist", ignoreCase = true) == true)
            val friendly = when {
                isBucketMissing ->
                    "Firebase Storage bucket ($EXPECTED_BUCKET) is not activated yet. Open Firebase Console → Build → Storage → Get Started for project gen-lang-client-0516669493, publish storage.rules, and retry."
                storageErr?.errorCode == StorageException.ERROR_NOT_AUTHENTICATED ->
                    "Please sign in with Google before uploading."
                storageErr?.errorCode == StorageException.ERROR_NOT_AUTHORIZED ->
                    "Upload denied by Storage security rules. Publish storage.rules in Firebase Console for gen-lang-client-0516669493 and verify sign-in."
                storageErr?.errorCode == StorageException.ERROR_RETRY_LIMIT_EXCEEDED ->
                    "Upload timed out after multiple retries. Check your connection and tap Retry."
                storageErr?.errorCode == StorageException.ERROR_CANCELED ->
                    "Upload cancelled."
                else -> e.localizedMessage ?: "Video upload failed. Check your connection and retry."
            }
            Log.e(TAG, "Storage upload failed: code=${storageErr?.errorCode} msg=${e.message}", e)
            trySend(MediaUploadState.Error(friendly, bucketMissing = isBucketMissing))
        } finally {
            close()
        }

        awaitClose {
            if (activeTask.isInProgress) activeTask.cancel()
        }
    }

    override suspend fun uploadChannelImage(ownerId: String, imageUri: Uri, prefix: String): Result<String> {
        return try {
            require(ownerId.isNotBlank()) { "Please sign in with Google before uploading." }
            val configuredBucket = storage.reference.bucket
            if (configuredBucket.isNotBlank() && configuredBucket != EXPECTED_BUCKET) {
                throw IllegalStateException("Storage bucket mismatch ($configuredBucket). Expected $EXPECTED_BUCKET.")
            }
            val resolver = context.contentResolver
            val rawMime = resolver.getType(imageUri)?.lowercase()
            require(isAllowedImageMime(rawMime)) {
                "Unsupported image format ($rawMime). Use JPG, PNG, WebP, GIF, HEIC, or HEIF."
            }
            val mime = rawMime ?: "image/jpeg"
            val size = readFileSize(imageUri)
            require(size <= MAX_IMAGE_BYTES) { "Image exceeds the 10 MB limit." }
            val ext = guessExtension(mime, "jpg")
            val ref = storage.reference.child("channels/$ownerId/media/${prefix}_${UUID.randomUUID()}.$ext")
            val meta = StorageMetadata.Builder()
                .setContentType(mime)
                .setCustomMetadata("ownerId", ownerId)
                .build()
            ref.putFile(imageUri, meta).await()
            Result.success(ref.downloadUrl.await().toString())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Channel media upload failed", e)
            Result.failure(e)
        }
    }

    override suspend fun deleteStoragePath(path: String?) {
        if (path.isNullOrBlank()) return
        try {
            storage.reference.child(path).delete().await()
        } catch (e: Exception) {
            Log.w(TAG, "Best-effort Storage delete skipped for $path: ${e.message}")
        }
    }
}
