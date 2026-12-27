package com.example.data

import android.content.Context
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import okhttp3.OkHttpClient

/**
 * Backblaze B2 media uploader backed by `cloudflare_b2_worker/` (card-free S3-compatible
 * private bucket). Reuses [VyroR2Uploader]'s streaming presigned-PUT, cancellation, retry,
 * owner-only delete, and signed playback URL engine without duplicating networking code.
 */
class VyroB2Uploader(
    context: Context,
    rawApiBaseUrl: String,
    auth: FirebaseAuth = Firebase.auth,
    httpClient: OkHttpClient = VyroR2Uploader.defaultHttpClient(),
) : VyroMediaUploader by VyroR2Uploader(
    context = context,
    rawApiBaseUrl = rawApiBaseUrl,
    auth = auth,
    httpClient = httpClient,
    providerName = "Backblaze B2",
) {
    companion object {
        fun isValidWorkerBaseUrl(raw: String?): Boolean =
            VyroR2Uploader.isValidWorkerBaseUrl(raw)
    }
}
