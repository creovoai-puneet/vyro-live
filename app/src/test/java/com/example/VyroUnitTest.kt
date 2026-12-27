package com.example

import com.example.data.MediaUploadState
import com.example.data.UploadedMediaResult
import com.example.data.VideoItem
import com.example.data.VideoUploadRequest
import com.example.data.VyroB2Uploader
import com.example.data.VyroConstants
import com.example.data.VyroMediaLimits
import com.example.data.VyroR2Uploader
import com.example.data.VyroStorageUploader
import com.example.ui.components.formatCompactCount
import com.example.ui.components.formatDuration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VyroUnitTest {

    @Test
    fun formatCompactCount_formatsExpectedRanges() {
        assertEquals("0", formatCompactCount(-5))
        assertEquals("42", formatCompactCount(42))
        assertEquals("1.5K", formatCompactCount(1_500))
        assertEquals("2.4M", formatCompactCount(2_400_000))
        assertEquals("1.1B", formatCompactCount(1_100_000_000))
    }

    @Test
    fun formatDuration_formatsMinutesAndHours() {
        assertEquals("0:00", formatDuration(0))
        assertEquals("1:05", formatDuration(65))
        assertEquals("1:01:01", formatDuration(3661))
    }

    @Test
    fun videoItem_playableUri_enforcesHttpsForRemoteStreams() {
        val insecure = VideoItem(videoUrl = "http://example.com/v.mp4", localVideoUri = null)
        assertNull(insecure.playableUri)

        val secure = VideoItem(videoUrl = "https://firebasestorage.googleapis.com/v0/b/demo/o/public.mp4?alt=media&token=abc")
        assertEquals("https://firebasestorage.googleapis.com/v0/b/demo/o/public.mp4?alt=media&token=abc", secure.playableUri)

        val local = VideoItem(localVideoUri = "content://media/picker/123")
        assertEquals("content://media/picker/123", local.playableUri)
    }

    @Test
    fun videoItem_displayThumbnail_prefersHttpsOverLocal() {
        val insecureThumb = VideoItem(thumbnailUrl = "http://example.com/t.jpg", localThumbnailUri = null)
        assertNull(insecureThumb.displayThumbnail)

        val both = VideoItem(
            thumbnailUrl = "https://firebasestorage.googleapis.com/v0/b/demo/o/thumb.jpg?alt=media&token=xyz",
            localThumbnailUri = "content://media/picker/456",
        )
        assertEquals("https://firebasestorage.googleapis.com/v0/b/demo/o/thumb.jpg?alt=media&token=xyz", both.displayThumbnail)

        val localOnly = VideoItem(localThumbnailUri = "content://media/picker/456")
        assertEquals("content://media/picker/456", localOnly.displayThumbnail)
    }

    @Test
    fun storageUploadModels_preservePathsAndErrorFlags() {
        val result = UploadedMediaResult(
            videoId = "vid_123",
            videoDownloadUrl = "https://firebasestorage.googleapis.com/v0/b/bucket/o/video.mp4?alt=media",
            storageVideoPath = "public/videos/u1/vid_123/video.mp4",
            thumbnailDownloadUrl = null,
            storageThumbPath = null,
            fileSizeBytes = 2_048_000L,
        )
        val req = VideoUploadRequest(
            title = "Demo",
            description = "Desc",
            category = "Technology",
            visibility = "PUBLIC",
            videoFormat = "LONG",
            tags = listOf("vyro"),
            videoUrl = result.videoDownloadUrl,
            thumbnailUrl = null,
            storageVideoPath = result.storageVideoPath,
            storageThumbPath = result.storageThumbPath,
            fileSizeBytes = result.fileSizeBytes,
            localVideoUri = null,
            localThumbnailUri = null,
            captionText = null,
            durationSec = 60L,
            language = "en",
            preAssignedVideoId = result.videoId,
        )
        assertEquals("vid_123", req.preAssignedVideoId)
        assertEquals("public/videos/u1/vid_123/video.mp4", req.storageVideoPath)
        assertEquals(2_048_000L, req.fileSizeBytes)

        val genericErr = MediaUploadState.Error("Network timeout")
        assertFalse(genericErr.bucketMissing)
        val bucketErr = MediaUploadState.Error("Bucket missing", bucketMissing = true)
        assertTrue(bucketErr.bucketMissing)
    }

    @Test
    fun storageUploader_enforcesExpectedBucketAndSafeMimeTypes() {
        assertEquals("gen-lang-client-0516669493.firebasestorage.app", VyroStorageUploader.EXPECTED_BUCKET)
        assertTrue(VyroStorageUploader.isAllowedVideoMime("video/mp4"))
        assertTrue(VyroStorageUploader.isAllowedVideoMime("video/webm"))
        assertTrue(VyroStorageUploader.isAllowedVideoMime("video/quicktime"))
        assertFalse(VyroStorageUploader.isAllowedVideoMime("application/octet-stream"))
        assertFalse(VyroStorageUploader.isAllowedVideoMime("text/html"))

        assertTrue(VyroStorageUploader.isAllowedImageMime("image/jpeg"))
        assertTrue(VyroStorageUploader.isAllowedImageMime("image/png"))
        assertTrue(VyroStorageUploader.isAllowedImageMime("image/webp"))
        assertTrue(VyroStorageUploader.isAllowedImageMime("image/heic"))
        assertFalse(VyroStorageUploader.isAllowedImageMime("image/svg+xml"))
        assertFalse(VyroStorageUploader.isAllowedImageMime("application/javascript"))
    }

    @Test
    fun platformConstants_matchProductSpec() {
        assertEquals("Puneet Takkar", VyroConstants.DEVELOPER_NAME)
        assertEquals(70, VyroConstants.CREATOR_SHARE_PERCENT)
        assertEquals(30, VyroConstants.PLATFORM_SHARE_PERCENT)
        assertEquals(11, VyroConstants.CATEGORIES.size)
        assertEquals(6, VyroConstants.LANGUAGES.size)
        assertTrue(VyroConstants.TEST_BANNER_AD_UNIT.startsWith("ca-app-pub-3940256099942544/"))
    }

    @Test
    fun vyroMediaLimits_validatesAllSevenObjectPathsAndBlocksTraversal() {
        assertEquals(250L * 1024L * 1024L, VyroMediaLimits.MAX_VIDEO_BYTES)
        assertEquals(10L * 1024L * 1024L, VyroMediaLimits.MAX_IMAGE_BYTES)

        val validKeys = listOf(
            VyroMediaLimits.buildVideoObjectKey("PUBLIC", "u1", "vid1", "video/mp4"),
            VyroMediaLimits.buildThumbnailObjectKey("PUBLIC", "u1", "vid1", "image/jpeg"),
            VyroMediaLimits.buildVideoObjectKey("PRIVATE", "u1", "vid1", "video/webm"),
            VyroMediaLimits.buildThumbnailObjectKey("PRIVATE", "u1", "vid1", "image/png"),
            VyroMediaLimits.buildVideoObjectKey("UNLISTED", "u1", "vid1", "video/quicktime"),
            VyroMediaLimits.buildThumbnailObjectKey("UNLISTED", "u1", "vid1", "image/webp"),
            VyroMediaLimits.buildChannelObjectKey("u1", "avatar", "abc-123", "image/jpeg"),
            VyroMediaLimits.buildChannelObjectKey("u1", "banner", "def-456", "image/png"),
        )
        validKeys.forEach { key ->
            assertTrue("Expected valid object key: $key", VyroMediaLimits.isValidObjectKey(key))
        }

        val invalidKeys = listOf(
            "../private/videos/u1/vid1/video.mp4",
            "/public/videos/u1/vid1/video.mp4",
            "public/videos/u1/../vid1/video.mp4",
            "public/videos/u1/vid1/video.svg",
            "public/thumbnails/u1/vid1/thumb.svg",
            "admin/videos/u1/vid1/video.mp4",
            "public\\videos\\u1\\vid1\\video.mp4",
            "",
        )
        invalidKeys.forEach { key ->
            assertFalse("Expected rejected object key: $key", VyroMediaLimits.isValidObjectKey(key))
        }
    }

    @Test
    fun vyroR2Uploader_enforcesHttpsWorkerUrlAndMapsHttpErrors() {
        assertFalse(VyroR2Uploader.isValidWorkerBaseUrl(""))
        assertFalse(VyroR2Uploader.isValidWorkerBaseUrl("http://vyro-r2.workers.dev"))
        assertFalse(VyroR2Uploader.isValidWorkerBaseUrl("not-a-url"))
        assertTrue(VyroR2Uploader.isValidWorkerBaseUrl("https://vyro-r2-media.example.workers.dev"))
        assertTrue(VyroR2Uploader.isValidWorkerBaseUrl("https://vyro-r2-media.example.workers.dev/"))
        assertEquals(
            "https://vyro-r2-media.example.workers.dev",
            VyroR2Uploader.normalizeBaseUrl("  https://vyro-r2-media.example.workers.dev/// "),
        )

        assertEquals(
            "tok_123_abc",
            VyroR2Uploader.extractShareToken("https://vyro-r2.workers.dev/media/unlisted/videos/u1/v1/video.mp4?shareToken=tok_123_abc"),
        )
        assertNull(VyroR2Uploader.extractShareToken("https://vyro-r2.workers.dev/media/public/videos/u1/v1/video.mp4"))

        assertTrue(VyroR2Uploader.mapHttpErrorMessage(401).contains("sign in", ignoreCase = true))
        assertTrue(VyroR2Uploader.mapHttpErrorMessage(413).contains("250 MB", ignoreCase = true))
        assertTrue(VyroR2Uploader.mapHttpErrorMessage(429).contains("Too many", ignoreCase = true))
        assertTrue(VyroR2Uploader.mapHttpErrorMessage(503).contains("not fully configured", ignoreCase = true))
        assertTrue(VyroR2Uploader.mapHttpErrorMessage(503, providerName = "Backblaze B2").contains("Backblaze B2 Worker", ignoreCase = true))
        assertTrue(VyroB2Uploader.isValidWorkerBaseUrl("https://vyro-b2-media.example.workers.dev"))
        assertFalse(VyroB2Uploader.isValidWorkerBaseUrl("http://vyro-b2-media.example.workers.dev"))
    }

    @Test
    fun vyroConstants_livePaymentEnabledAndTestModeOff() {
        assertFalse(VyroConstants.TEST_MODE)
        assertFalse(VyroConstants.USE_TEST_AD_UNITS)
        assertTrue(VyroConstants.LIVE_PAYMENTS_ENABLED)
        assertEquals("vyro_premium_monthly", VyroConstants.PREMIUM_PRODUCT_ID)
        assertTrue(VyroConstants.PRIVACY_POLICY_URL.startsWith("https://"))
    }
}
