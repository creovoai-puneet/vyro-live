package com.example.data

import android.net.Uri
import kotlinx.coroutines.flow.Flow

/**
 * Resolved playback target returned by a media storage provider.
 * For private or unlisted Cloudflare R2 objects, [url] is a short-lived signed HTTPS URL
 * (supporting HTTP Range / 206 Partial Content seeking directly from R2) or an authenticated
 * Worker streaming endpoint with [headers] carrying the runtime Firebase ID token.
 */
data class ResolvedPlaybackMedia(
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val isShortLived: Boolean = false,
)

/**
 * Shared validation constants and object key helpers matching both
 * `cloudflare_r2_worker/src/index.js` and `/storage.rules`.
 */
object VyroMediaLimits {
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

    private val SAFE_SEGMENT_RE = Regex("^[a-zA-Z0-9_-]{1,128}$")
    private val VIDEO_KEY_RE =
        Regex("^(public|private|unlisted)/videos/[a-zA-Z0-9_-]{1,128}/[a-zA-Z0-9_-]{1,128}/video\\.(mp4|webm|mov|mkv|3gp|mpg)$")
    private val THUMB_KEY_RE =
        Regex("^(public|private|unlisted)/thumbnails/[a-zA-Z0-9_-]{1,128}/[a-zA-Z0-9_-]{1,128}/thumb\\.(jpg|png|webp|gif|heic|heif)$")
    private val CHANNEL_KEY_RE =
        Regex("^channels/[a-zA-Z0-9_-]{1,128}/media/(avatar|banner)_[a-zA-Z0-9_-]{1,64}\\.(jpg|png|webp|gif|heic|heif)$")

    fun isAllowedVideoMime(mime: String?): Boolean =
        mime == null || mime.lowercase() in ALLOWED_VIDEO_MIMES

    fun isAllowedImageMime(mime: String?): Boolean =
        mime == null || mime.lowercase() in ALLOWED_IMAGE_MIMES

    fun visibilityFolder(visibility: String): String = when (visibility.uppercase()) {
        "PUBLIC" -> "public"
        "UNLISTED" -> "unlisted"
        else -> "private"
    }

    fun guessExtension(mimeType: String?, fallback: String): String = when {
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

    fun buildVideoObjectKey(visibility: String, ownerId: String, videoId: String, mimeType: String?): String {
        val folder = visibilityFolder(visibility)
        val ext = guessExtension(mimeType?.lowercase(), "mp4")
        return "$folder/videos/$ownerId/$videoId/video.$ext"
    }

    fun buildThumbnailObjectKey(visibility: String, ownerId: String, videoId: String, mimeType: String?): String {
        val folder = visibilityFolder(visibility)
        val ext = guessExtension(mimeType?.lowercase(), "jpg")
        return "$folder/thumbnails/$ownerId/$videoId/thumb.$ext"
    }

    fun buildChannelObjectKey(ownerId: String, prefix: String, uniqueId: String, mimeType: String?): String {
        val safePrefix = if (prefix.lowercase() == "banner") "banner" else "avatar"
        val cleanId = uniqueId.replace("-", "")
        val ext = guessExtension(mimeType?.lowercase(), "jpg")
        return "channels/$ownerId/media/${safePrefix}_$cleanId.$ext"
    }

    fun isValidSegment(value: String): Boolean = SAFE_SEGMENT_RE.matches(value)

    fun isValidObjectKey(key: String?): Boolean {
        if (key.isNullOrBlank() || key.length > 400) return false
        if (key.contains("..") || key.contains("\\") || key.startsWith("/") || key.contains('\u0000')) {
            return false
        }
        return VIDEO_KEY_RE.matches(key) || THUMB_KEY_RE.matches(key) || CHANNEL_KEY_RE.matches(key)
    }
}

/**
 * Storage provider abstraction allowing VYRO to run Cloudflare R2 via a secure Worker
 * while retaining [VyroStorageUploader] as an intact fallback until R2 is fully tested.
 */
interface VyroMediaUploader {
    val providerName: String

    fun uploadVideoAndThumbnail(
        ownerId: String,
        videoId: String,
        visibility: String,
        videoUri: Uri,
        thumbnailUri: Uri?,
    ): Flow<MediaUploadState>

    suspend fun uploadChannelImage(ownerId: String, imageUri: Uri, prefix: String): Result<String>

    suspend fun deleteStoragePath(path: String?)

    suspend fun resolvePlaybackMedia(video: VideoItem): Result<ResolvedPlaybackMedia> {
        val uri = video.playableUri ?: return Result.failure(IllegalStateException("No playable media attached."))
        return Result.success(ResolvedPlaybackMedia(url = uri))
    }
}
