package com.example

import com.example.data.VyroR2Uploader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VyroR2RobolectricTest {

    @Test
    fun parsePresignResponse_acceptsValidHttpsAndContentType() {
        val json = """
            {
              "objectKey": "private/videos/u1/vid1/video.mp4",
              "uploadUrl": "https://acct.r2.cloudflarestorage.com/vyro-media/private/videos/u1/vid1/video.mp4?X-Amz-Signature=abc",
              "requiredHeaders": { "Content-Type": "video/mp4" },
              "canonicalMediaUrl": "https://vyro-r2.workers.dev/media/private/videos/u1/vid1/video.mp4"
            }
        """.trimIndent()
        val parsed = VyroR2Uploader.parsePresignResponse(json)
        assertEquals("private/videos/u1/vid1/video.mp4", parsed.objectKey)
        assertEquals("video/mp4", parsed.requiredContentType)
        assertTrue(parsed.uploadUrl.startsWith("https://"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun parsePresignResponse_rejectsPathTraversalKey() {
        val json = """
            {
              "objectKey": "../private/videos/u1/vid1/video.mp4",
              "uploadUrl": "https://acct.r2.cloudflarestorage.com/v.mp4",
              "canonicalMediaUrl": "https://vyro-r2.workers.dev/media/v.mp4"
            }
        """.trimIndent()
        VyroR2Uploader.parsePresignResponse(json)
    }

    @Test(expected = IllegalArgumentException::class)
    fun parsePresignResponse_rejectsInsecureHttpUploadUrl() {
        val json = """
            {
              "objectKey": "public/videos/u1/vid1/video.mp4",
              "uploadUrl": "http://insecure.example.com/v.mp4",
              "canonicalMediaUrl": "https://vyro-r2.workers.dev/media/public/videos/u1/vid1/video.mp4"
            }
        """.trimIndent()
        VyroR2Uploader.parsePresignResponse(json)
    }

    @Test
    fun parseCompleteAndPlaybackResponses_handleOptionalShareTokenAndExpiry() {
        val completeJson = """
            {
              "verified": true,
              "objectKey": "unlisted/videos/u1/vid2/video.mp4",
              "sizeBytes": 1048576,
              "canonicalMediaUrl": "https://vyro-r2.workers.dev/media/unlisted/videos/u1/vid2/video.mp4?shareToken=tok123",
              "shareToken": "tok123"
            }
        """.trimIndent()
        val complete = VyroR2Uploader.parseCompleteResponse(completeJson)
        assertEquals(1048576L, complete.sizeBytes)
        assertEquals("tok123", complete.shareToken)

        val publicComplete = VyroR2Uploader.parseCompleteResponse(
            """
            {
              "verified": true,
              "objectKey": "public/videos/u1/vid3/video.mp4",
              "sizeBytes": 2048,
              "canonicalMediaUrl": "https://vyro-r2.workers.dev/media/public/videos/u1/vid3/video.mp4",
              "shareToken": null
            }
            """.trimIndent()
        )
        assertNull(publicComplete.shareToken)

        val playback = VyroR2Uploader.parseSignedPlaybackResponse(
            """
            {
              "playbackUrl": "https://acct.r2.cloudflarestorage.com/vyro-media/private/videos/u1/vid1/video.mp4?X-Amz-Expires=1800",
              "expiresInSec": 1800,
              "isShortLived": true
            }
            """.trimIndent()
        )
        assertTrue(playback.isShortLived)
        assertEquals(1800, playback.expiresInSec)
    }
}
