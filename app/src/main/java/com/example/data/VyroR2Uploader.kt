package com.example.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import org.json.JSONObject
import java.io.IOException
import java.net.URI
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

data class PresignedUploadInfo(
    val objectKey: String,
    val uploadUrl: String,
    val requiredContentType: String,
    val canonicalMediaUrl: String,
)

data class CompletedUploadInfo(
    val objectKey: String,
    val sizeBytes: Long,
    val canonicalMediaUrl: String,
    val shareToken: String?,
)

data class SignedPlaybackInfo(
    val playbackUrl: String,
    val expiresInSec: Int,
    val isShortLived: Boolean,
)

/**
 * Cloudflare R2 media uploader communicating exclusively with VYRO's HTTPS Cloudflare Worker.
 * Contains ZERO Cloudflare R2 credentials — authenticates with short-lived Firebase ID tokens
 * and streams videos up to 250 MB directly to R2 via SigV4 presigned PUT URLs.
 */
class VyroR2Uploader(
    private val context: Context,
    rawApiBaseUrl: String,
    private val auth: FirebaseAuth = Firebase.auth,
    private val httpClient: OkHttpClient = defaultHttpClient(),
    override val providerName: String = "Cloudflare R2",
) : VyroMediaUploader {

    private val apiBaseUrl: String = normalizeBaseUrl(rawApiBaseUrl)

    companion object {
        private const val TAG = "VyroR2Uploader"
        private const val STREAM_CHUNK_BYTES = 64 * 1024
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.MINUTES)
            .retryOnConnectionFailure(true)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()

        fun normalizeBaseUrl(raw: String?): String =
            raw.orEmpty().trim().trimEnd('/')

        fun isValidWorkerBaseUrl(raw: String?): Boolean {
            val cleaned = normalizeBaseUrl(raw)
            if (!cleaned.startsWith("https://")) return false
            return try {
                val uri = URI(cleaned)
                !uri.host.isNullOrBlank() && uri.scheme.equals("https", ignoreCase = true)
            } catch (_: Exception) {
                false
            }
        }

        fun parsePresignResponse(json: String): PresignedUploadInfo {
            val obj = JSONObject(json)
            val objectKey = obj.getString("objectKey")
            val uploadUrl = obj.getString("uploadUrl")
            val canonicalUrl = obj.getString("canonicalMediaUrl")
            val reqHeaders = obj.optJSONObject("requiredHeaders")
            val contentType = reqHeaders?.optString("Content-Type").orEmpty().ifBlank { "application/octet-stream" }
            require(VyroMediaLimits.isValidObjectKey(objectKey)) { "Server returned an invalid object key." }
            require(uploadUrl.startsWith("https://")) { "Presigned upload URL must use HTTPS." }
            require(canonicalUrl.startsWith("https://")) { "Canonical media URL must use HTTPS." }
            return PresignedUploadInfo(
                objectKey = objectKey,
                uploadUrl = uploadUrl,
                requiredContentType = contentType,
                canonicalMediaUrl = canonicalUrl,
            )
        }

        fun parseCompleteResponse(json: String): CompletedUploadInfo {
            val obj = JSONObject(json)
            val objectKey = obj.getString("objectKey")
            val sizeBytes = obj.optLong("sizeBytes", 0L)
            val canonicalUrl = obj.getString("canonicalMediaUrl")
            val shareToken = obj.optString("shareToken").takeIf { it.isNotBlank() && it != "null" }
            require(VyroMediaLimits.isValidObjectKey(objectKey)) { "Server returned an invalid object key." }
            require(canonicalUrl.startsWith("https://")) { "Canonical media URL must use HTTPS." }
            return CompletedUploadInfo(
                objectKey = objectKey,
                sizeBytes = sizeBytes,
                canonicalMediaUrl = canonicalUrl,
                shareToken = shareToken,
            )
        }

        fun parseSignedPlaybackResponse(json: String): SignedPlaybackInfo {
            val obj = JSONObject(json)
            val playbackUrl = obj.getString("playbackUrl")
            val expiresInSec = obj.optInt("expiresInSec", 0)
            val isShortLived = obj.optBoolean("isShortLived", false)
            require(playbackUrl.startsWith("https://")) { "Playback URL must use HTTPS." }
            return SignedPlaybackInfo(
                playbackUrl = playbackUrl,
                expiresInSec = expiresInSec,
                isShortLived = isShortLived,
            )
        }

        fun extractShareToken(url: String?): String? {
            if (url.isNullOrBlank()) return null
            return try {
                val query = URI(url).rawQuery ?: return null
                query.split("&")
                    .map { it.split("=", limit = 2) }
                    .firstOrNull { it.size == 2 && it[0] == "shareToken" }
                    ?.get(1)
                    ?.let { java.net.URLDecoder.decode(it, "UTF-8") }
                    ?.takeIf { it.isNotBlank() }
            } catch (_: Exception) {
                null
            }
        }

        fun mapHttpErrorMessage(statusCode: Int, serverMessage: String? = null, providerName: String = "Media"): String {
            val cleanServer = serverMessage?.trim()?.take(180).orEmpty()
            return when (statusCode) {
                401 -> "Please sign in with Google again before continuing."
                403 -> cleanServer.ifBlank { "Access denied by media server security policy." }
                404 -> cleanServer.ifBlank { "Media endpoint or object not found. Verify Cloudflare Worker setup." }
                413 -> "File exceeds the maximum allowed upload size (250 MB video / 10 MB image)."
                429 -> "Too many upload requests. Please wait a minute and tap Retry."
                503 -> "$providerName Worker is not fully configured yet. Finish setting Worker secrets and retry."
                else -> cleanServer.ifBlank { "Media server returned HTTP $statusCode. Please retry." }
            }
        }
    }

    private suspend fun getFirebaseIdToken(forceRefresh: Boolean = false): String {
        val user = auth.currentUser
            ?: throw IllegalStateException("Please sign in with Google before uploading.")
        return user.getIdToken(forceRefresh).await()?.token
            ?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Unable to verify Firebase session token.")
    }

    private fun readFileSize(uri: Uri): Long {
        val queried = try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else -1L
            } ?: -1L
        } catch (_: Exception) {
            -1L
        }
        if (queried > 0L) return queried

        return try {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                if (afd.length > 0L) afd.length else 0L
            } ?: 0L
        } catch (_: Exception) {
            0L
        }
    }

    private fun extractServerError(body: String?): String? {
        if (body.isNullOrBlank()) return null
        return try {
            JSONObject(body).optString("error").takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun postJsonAuthed(
        path: String,
        payload: JSONObject,
        activeCallRef: AtomicReference<Call?>? = null,
    ): String = withContext(Dispatchers.IO) {
        val token = getFirebaseIdToken()
        val request = Request.Builder()
            .url("$apiBaseUrl$path")
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/json")
            .post(payload.toString().toRequestBodyWithLength(JSON_MEDIA_TYPE))
            .build()

        val call = httpClient.newCall(request)
        activeCallRef?.set(call)
        try {
            call.execute().use { resp ->
                val respBody = resp.body?.string()
                if (!resp.isSuccessful) {
                    throw HttpStatusException(resp.code, mapHttpErrorMessage(resp.code, extractServerError(respBody), providerName))
                }
                respBody ?: throw IOException("Empty response from media server.")
            }
        } finally {
            activeCallRef?.compareAndSet(call, null)
        }
    }

    private suspend fun putStreamToPresignedUrl(
        uri: Uri,
        uploadUrl: String,
        contentType: String,
        totalBytes: Long,
        activeCallRef: AtomicReference<Call?>,
        onProgress: (bytesWritten: Long, total: Long) -> Unit,
    ) = withContext(Dispatchers.IO) {
        val mediaType = contentType.toMediaTypeOrNull() ?: "application/octet-stream".toMediaType()
        val streamingBody = object : RequestBody() {
            override fun contentType(): MediaType = mediaType
            override fun contentLength(): Long = totalBytes
            override fun writeTo(sink: BufferedSink) {
                val input = context.contentResolver.openInputStream(uri)
                    ?: throw IOException("Could not open selected file for upload.")
                input.use { stream ->
                    val buffer = ByteArray(STREAM_CHUNK_BYTES)
                    var uploaded = 0L
                    var lastReported = 0L
                    while (true) {
                        val read = stream.read(buffer)
                        if (read == -1) break
                        sink.write(buffer, 0, read)
                        uploaded += read
                        // Throttle UI state updates to ~1% or 256 KB increments
                        if (uploaded - lastReported >= 256 * 1024 || uploaded >= totalBytes) {
                            lastReported = uploaded
                            onProgress(uploaded, totalBytes)
                        }
                    }
                    onProgress(uploaded, totalBytes)
                }
            }
        }

        val request = Request.Builder()
            .url(uploadUrl)
            .header("Content-Type", contentType)
            .put(streamingBody)
            .build()

        val call = httpClient.newCall(request)
        activeCallRef.set(call)
        try {
            call.execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw HttpStatusException(resp.code, mapHttpErrorMessage(resp.code, providerName = providerName))
                }
            }
        } finally {
            activeCallRef.compareAndSet(call, null)
        }
    }

    private fun String.toRequestBodyWithLength(mediaType: MediaType): RequestBody {
        val bytes = toByteArray(Charsets.UTF_8)
        return object : RequestBody() {
            override fun contentType(): MediaType = mediaType
            override fun contentLength(): Long = bytes.size.toLong()
            override fun writeTo(sink: BufferedSink) {
                sink.write(bytes)
            }
        }
    }

    override fun uploadVideoAndThumbnail(
        ownerId: String,
        videoId: String,
        visibility: String,
        videoUri: Uri,
        thumbnailUri: Uri?,
    ): Flow<MediaUploadState> = callbackFlow {
        val activeCallRef = AtomicReference<Call?>(null)
        var uploadedVideoKey: String? = null
        var uploadedThumbKey: String? = null

        if (!isValidWorkerBaseUrl(apiBaseUrl)) {
            trySend(
                MediaUploadState.Error(
                    "$providerName Worker URL is not configured yet. Set the HTTPS Worker URL and retry.",
                    bucketMissing = true,
                )
            )
            close()
            return@callbackFlow
        }

        if (!VyroMediaLimits.isValidSegment(ownerId) || !VyroMediaLimits.isValidSegment(videoId)) {
            trySend(MediaUploadState.Error("Missing or invalid authenticated user or video ID."))
            close()
            return@callbackFlow
        }

        val resolver = context.contentResolver
        val rawVideoMime = resolver.getType(videoUri)?.lowercase()
        if (!VyroMediaLimits.isAllowedVideoMime(rawVideoMime)) {
            trySend(MediaUploadState.Error("Unsupported video format ($rawVideoMime). Use MP4, WebM, MOV, MKV, 3GP, or MPEG."))
            close()
            return@callbackFlow
        }
        val videoMime = rawVideoMime ?: "video/mp4"
        val videoSize = readFileSize(videoUri)
        if (videoSize <= 0L) {
            trySend(MediaUploadState.Error("Could not determine video file size. Please re-select the video."))
            close()
            return@callbackFlow
        }
        if (videoSize > VyroMediaLimits.MAX_VIDEO_BYTES) {
            trySend(MediaUploadState.Error("Video exceeds the 250 MB upload limit."))
            close()
            return@callbackFlow
        }

        var thumbMime: String? = null
        var thumbSize = 0L
        if (thumbnailUri != null) {
            val rawThumbMime = resolver.getType(thumbnailUri)?.lowercase()
            if (!VyroMediaLimits.isAllowedImageMime(rawThumbMime)) {
                trySend(MediaUploadState.Error("Unsupported thumbnail format ($rawThumbMime). Use JPG, PNG, WebP, GIF, HEIC, or HEIF."))
                close()
                return@callbackFlow
            }
            thumbMime = rawThumbMime ?: "image/jpeg"
            thumbSize = readFileSize(thumbnailUri)
            if (thumbSize <= 0L) {
                trySend(MediaUploadState.Error("Could not determine thumbnail file size."))
                close()
                return@callbackFlow
            }
            if (thumbSize > VyroMediaLimits.MAX_IMAGE_BYTES) {
                trySend(MediaUploadState.Error("Thumbnail exceeds the 10 MB limit."))
                close()
                return@callbackFlow
            }
        }

        try {
            trySend(MediaUploadState.Uploading("Preparing secure upload...", 0L, videoSize, 0))
            val presignVideoJson = postJsonAuthed(
                path = "/uploads/presign",
                payload = JSONObject()
                    .put("kind", "video")
                    .put("visibility", visibility.uppercase())
                    .put("videoId", videoId)
                    .put("contentType", videoMime)
                    .put("sizeBytes", videoSize),
                activeCallRef = activeCallRef,
            )
            val videoPresign = parsePresignResponse(presignVideoJson)

            trySend(MediaUploadState.Uploading("Uploading video to $providerName...", 0L, videoSize, 1))
            putStreamToPresignedUrl(
                uri = videoUri,
                uploadUrl = videoPresign.uploadUrl,
                contentType = videoPresign.requiredContentType,
                totalBytes = videoSize,
                activeCallRef = activeCallRef,
            ) { written, total ->
                val pct = if (total > 0L) ((written * 90L) / total).toInt().coerceIn(1, 90) else 1
                trySend(
                    MediaUploadState.Uploading(
                        stage = "Uploading video to $providerName...",
                        bytesTransferred = written,
                        totalBytes = total,
                        percent = pct,
                    )
                )
            }
            uploadedVideoKey = videoPresign.objectKey

            trySend(MediaUploadState.Uploading("Verifying video upload...", videoSize, videoSize, 91))
            val videoCompleteJson = postJsonAuthed(
                path = "/uploads/complete",
                payload = JSONObject().put("objectKey", videoPresign.objectKey),
                activeCallRef = activeCallRef,
            )
            val videoCompleted = parseCompleteResponse(videoCompleteJson)

            var thumbCanonicalUrl: String? = null
            var thumbObjectKey: String? = null

            if (thumbnailUri != null && thumbMime != null) {
                trySend(MediaUploadState.Uploading("Uploading thumbnail...", videoSize, videoSize, 92))
                val presignThumbJson = postJsonAuthed(
                    path = "/uploads/presign",
                    payload = JSONObject()
                        .put("kind", "thumbnail")
                        .put("visibility", visibility.uppercase())
                        .put("videoId", videoId)
                        .put("contentType", thumbMime)
                        .put("sizeBytes", thumbSize),
                    activeCallRef = activeCallRef,
                )
                val thumbPresign = parsePresignResponse(presignThumbJson)

                putStreamToPresignedUrl(
                    uri = thumbnailUri,
                    uploadUrl = thumbPresign.uploadUrl,
                    contentType = thumbPresign.requiredContentType,
                    totalBytes = thumbSize,
                    activeCallRef = activeCallRef,
                ) { written, total ->
                    val extra = if (total > 0L) ((written * 6L) / total).toInt().coerceIn(0, 6) else 0
                    trySend(MediaUploadState.Uploading("Uploading thumbnail...", videoSize, videoSize, 92 + extra))
                }
                uploadedThumbKey = thumbPresign.objectKey

                val thumbCompleteJson = postJsonAuthed(
                    path = "/uploads/complete",
                    payload = JSONObject().put("objectKey", thumbPresign.objectKey),
                    activeCallRef = activeCallRef,
                )
                val thumbCompleted = parseCompleteResponse(thumbCompleteJson)
                thumbCanonicalUrl = thumbCompleted.canonicalMediaUrl
                thumbObjectKey = thumbCompleted.objectKey
            }

            trySend(
                MediaUploadState.Success(
                    UploadedMediaResult(
                        videoId = videoId,
                        videoDownloadUrl = videoCompleted.canonicalMediaUrl,
                        storageVideoPath = videoCompleted.objectKey,
                        thumbnailDownloadUrl = thumbCanonicalUrl,
                        storageThumbPath = thumbObjectKey,
                        fileSizeBytes = videoCompleted.sizeBytes.coerceAtLeast(videoSize),
                    )
                )
            )
        } catch (e: CancellationException) {
            activeCallRef.get()?.cancel()
            withContext(NonCancellable) {
                if (uploadedVideoKey != null) deleteStoragePath(uploadedVideoKey)
                if (uploadedThumbKey != null) deleteStoragePath(uploadedThumbKey)
            }
            throw e
        } catch (e: Exception) {
            withContext(NonCancellable) {
                if (uploadedVideoKey != null) deleteStoragePath(uploadedVideoKey)
                if (uploadedThumbKey != null) deleteStoragePath(uploadedThumbKey)
            }
            val httpErr = e as? HttpStatusException
            val isNotConfigured = httpErr?.statusCode == 503 || httpErr?.statusCode == 404
            val friendly = when {
                httpErr != null -> httpErr.message ?: mapHttpErrorMessage(httpErr.statusCode, providerName = providerName)
                e is IOException && activeCallRef.get()?.isCanceled() == true -> "Upload cancelled."
                else -> e.localizedMessage ?: "$providerName upload failed. Check your connection and tap Retry."
            }
            // Log only status and non-sensitive error text — never signed URLs or tokens.
            Log.e(TAG, "$providerName upload failed: status=${httpErr?.statusCode ?: "io"}")
            trySend(MediaUploadState.Error(friendly, bucketMissing = isNotConfigured))
        } finally {
            close()
        }

        awaitClose {
            activeCallRef.get()?.cancel()
        }
    }

    override suspend fun uploadChannelImage(ownerId: String, imageUri: Uri, prefix: String): Result<String> {
        return try {
            require(isValidWorkerBaseUrl(apiBaseUrl)) {
                "$providerName Worker URL is not configured."
            }
            require(VyroMediaLimits.isValidSegment(ownerId)) { "Please sign in with Google before uploading." }
            val safePrefix = if (prefix.lowercase() == "banner") "banner" else "avatar"
            val resolver = context.contentResolver
            val rawMime = resolver.getType(imageUri)?.lowercase()
            require(VyroMediaLimits.isAllowedImageMime(rawMime)) {
                "Unsupported image format ($rawMime). Use JPG, PNG, WebP, GIF, HEIC, or HEIF."
            }
            val mime = rawMime ?: "image/jpeg"
            val size = readFileSize(imageUri)
            require(size in 1..VyroMediaLimits.MAX_IMAGE_BYTES) { "Image must be between 1 byte and 10 MB." }

            val presignJson = postJsonAuthed(
                path = "/uploads/presign",
                payload = JSONObject()
                    .put("kind", "channel")
                    .put("prefix", safePrefix)
                    .put("contentType", mime)
                    .put("sizeBytes", size),
            )
            val presign = parsePresignResponse(presignJson)
            val callRef = AtomicReference<Call?>(null)
            putStreamToPresignedUrl(
                uri = imageUri,
                uploadUrl = presign.uploadUrl,
                contentType = presign.requiredContentType,
                totalBytes = size,
                activeCallRef = callRef,
            ) { _, _ -> }

            val completeJson = postJsonAuthed(
                path = "/uploads/complete",
                payload = JSONObject().put("objectKey", presign.objectKey),
            )
            val completed = parseCompleteResponse(completeJson)
            Result.success(completed.canonicalMediaUrl)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Channel R2 image upload failed: ${e::class.simpleName}")
            Result.failure(e)
        }
    }

    override suspend fun deleteStoragePath(path: String?) {
        if (path.isNullOrBlank() || !isValidWorkerBaseUrl(apiBaseUrl)) return
        if (!VyroMediaLimits.isValidObjectKey(path)) return
        withContext(Dispatchers.IO) {
            try {
                val token = getFirebaseIdToken()
                val encodedKey = URLEncoder.encode(path, "UTF-8")
                val request = Request.Builder()
                    .url("$apiBaseUrl/media?key=$encodedKey")
                    .header("Authorization", "Bearer $token")
                    .delete()
                    .build()
                httpClient.newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful && resp.code != 404) {
                        Log.w(TAG, "R2 delete returned HTTP ${resp.code} for $path")
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Best-effort R2 delete skipped for $path: ${e::class.simpleName}")
            }
        }
    }

    override suspend fun resolvePlaybackMedia(video: VideoItem): Result<ResolvedPlaybackMedia> {
        val rawUri = video.playableUri ?: return Result.failure(IllegalStateException("No playable media attached."))
        if (rawUri.startsWith("content://")) {
            return Result.success(ResolvedPlaybackMedia(url = rawUri))
        }
        val key = video.storageVideoPath?.takeIf { VyroMediaLimits.isValidObjectKey(it) }
        val isWorkerUrl = isValidWorkerBaseUrl(apiBaseUrl) && rawUri.startsWith(apiBaseUrl)
        if (!isValidWorkerBaseUrl(apiBaseUrl) || (key == null && !isWorkerUrl)) {
            return Result.success(ResolvedPlaybackMedia(url = rawUri))
        }
        // Public videos can play directly via their canonical URL (supports HTTP Range).
        if (video.visibility.equals("PUBLIC", ignoreCase = true) && !rawUri.contains("/private/")) {
            return Result.success(ResolvedPlaybackMedia(url = rawUri))
        }

        val targetKey = key ?: return Result.success(ResolvedPlaybackMedia(url = rawUri))
        return withContext(Dispatchers.IO) {
            try {
                val encodedKey = URLEncoder.encode(targetKey, "UTF-8")
                val shareToken = extractShareToken(video.videoUrl)
                val query = buildString {
                    append("key=").append(encodedKey)
                    if (!shareToken.isNullOrBlank()) {
                        append("&shareToken=").append(URLEncoder.encode(shareToken, "UTF-8"))
                    }
                }
                val reqBuilder = Request.Builder()
                    .url("$apiBaseUrl/media/url?$query")
                    .header("Accept", "application/json")
                    .get()

                // Attach Firebase ID token when signed in (mandatory for PRIVATE and owner UNLISTED access).
                val token = runCatching { getFirebaseIdToken() }.getOrNull()
                if (!token.isNullOrBlank()) {
                    reqBuilder.header("Authorization", "Bearer $token")
                }

                httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                    val respBody = resp.body?.string()
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(
                            HttpStatusException(resp.code, mapHttpErrorMessage(resp.code, extractServerError(respBody), providerName))
                        )
                    }
                    val parsed = parseSignedPlaybackResponse(respBody ?: "")
                    Result.success(
                        ResolvedPlaybackMedia(
                            url = parsed.playbackUrl,
                            headers = emptyMap(), // Signed R2 URL already authorizes Range requests directly
                            isShortLived = parsed.isShortLived,
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Graceful fallback to Worker streaming endpoint with Bearer header if presign lookup failed transiently
                val token = runCatching { getFirebaseIdToken() }.getOrNull()
                if (!token.isNullOrBlank() && rawUri.startsWith(apiBaseUrl)) {
                    Result.success(
                        ResolvedPlaybackMedia(
                            url = rawUri,
                            headers = mapOf("Authorization" to "Bearer $token"),
                            isShortLived = false,
                        )
                    )
                } else {
                    Result.failure(e)
                }
            }
        }
    }

    private class HttpStatusException(val statusCode: Int, message: String) : IOException(message)
}
