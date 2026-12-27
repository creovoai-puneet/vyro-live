package com.example.ui.components

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import com.example.data.ResolvedPlaybackMedia

/**
 * Builds a Media3 [MediaSource] supporting both local `content://` URIs and HTTPS streams
 * with HTTP Range (206 Partial Content) seeking and optional Authorization headers.
 */
@OptIn(UnstableApi::class)
fun buildVyroMediaSource(context: Context, resolved: ResolvedPlaybackMedia): MediaSource {
    val httpFactory = DefaultHttpDataSource.Factory()
        .setUserAgent("VYRO-Android/1.0")
        .setConnectTimeoutMs(20_000)
        .setReadTimeoutMs(30_000)
        .setAllowCrossProtocolRedirects(false)
    if (resolved.headers.isNotEmpty()) {
        httpFactory.setDefaultRequestProperties(resolved.headers)
    }
    val dataSourceFactory = DefaultDataSource.Factory(context, httpFactory)
    return DefaultMediaSourceFactory(dataSourceFactory)
        .createMediaSource(MediaItem.fromUri(Uri.parse(resolved.url)))
}

/**
 * Returns true when ExoPlayer received an HTTP 401/403 response, indicating an expired
 * short-lived signed R2 playback URL or refreshed Firebase ID token is needed.
 */
@OptIn(UnstableApi::class)
fun isPlaybackAuthError(error: PlaybackException): Boolean {
    var cause: Throwable? = error.cause
    var depth = 0
    while (cause != null && depth < 5) {
        if (cause is HttpDataSource.InvalidResponseCodeException) {
            return cause.responseCode == 401 || cause.responseCode == 403
        }
        cause = cause.cause
        depth += 1
    }
    return false
}
