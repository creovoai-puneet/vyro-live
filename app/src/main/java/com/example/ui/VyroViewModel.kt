package com.example.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BlockedUserEntry
import com.example.data.Channel
import com.example.data.ContentReport
import com.example.data.MediaUploadState
import com.example.data.MonetizationApplication
import com.example.data.NotificationEntry
import com.example.data.PayoutProfile
import com.example.data.Playlist
import com.example.data.SavedVideoRef
import com.example.data.SearchHistoryEntry
import com.example.data.SubscriptionEntry
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.VideoComment
import com.example.data.VideoItem
import com.example.data.VideoUploadRequest
import com.example.data.ResolvedPlaybackMedia
import com.example.data.VyroMediaUploader
import com.example.data.VyroRepository
import com.example.data.extractFirestoreRootError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class VyroViewModel(
    private val repository: VyroRepository,
    private val storageUploader: VyroMediaUploader,
    val currentUserId: String,
    val currentUserEmail: String?,
    val currentUserDisplayName: String?,
    val currentUserPhotoUrl: String?,
) : ViewModel() {

    private fun <T> Flow<T>.asUiState(fallbackMsg: String): StateFlow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val root = extractFirestoreRootError(error) ?: throw error
                emit(UiState.Error(root.message ?: fallbackMsg))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading,
            )

    val userProfile: StateFlow<UiState<UserProfile?>> =
        repository.observeUserProfile(currentUserId).asUiState("Unable to load profile")

    val publicVideos: StateFlow<UiState<List<VideoItem>>> =
        repository.observePublicVideos(currentUserId).asUiState("Unable to load video feed")

    val myVideos: StateFlow<UiState<List<VideoItem>>> =
        repository.observeMyVideos(currentUserId).asUiState("Unable to load your videos")

    val publicChannels: StateFlow<UiState<List<Channel>>> =
        repository.observePublicChannels(currentUserId).asUiState("Unable to load channels")

    val myChannel: StateFlow<UiState<Channel?>> =
        repository.observeChannel(currentUserId, currentUserId).asUiState("Unable to load your channel")

    val reactions: StateFlow<Map<String, String>> =
        repository.observeReactions(currentUserId)
            .catch { error -> if (extractFirestoreRootError(error) == null) throw error; emit(emptyMap()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyMap())

    val subscriptions: StateFlow<List<SubscriptionEntry>> =
        repository.observeSubscriptions(currentUserId)
            .catch { error -> if (extractFirestoreRootError(error) == null) throw error; emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val watchHistory: StateFlow<List<SavedVideoRef>> =
        repository.observeWatchHistory(currentUserId)
            .catch { error -> if (extractFirestoreRootError(error) == null) throw error; emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val watchLater: StateFlow<List<SavedVideoRef>> =
        repository.observeWatchLater(currentUserId)
            .catch { error -> if (extractFirestoreRootError(error) == null) throw error; emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val playlists: StateFlow<List<Playlist>> =
        repository.observePlaylists(currentUserId)
            .catch { error -> if (extractFirestoreRootError(error) == null) throw error; emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val searchHistory: StateFlow<List<SearchHistoryEntry>> =
        repository.observeSearchHistory(currentUserId)
            .catch { error -> if (extractFirestoreRootError(error) == null) throw error; emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val notifications: StateFlow<List<NotificationEntry>> =
        repository.observeNotifications(currentUserId)
            .catch { error -> if (extractFirestoreRootError(error) == null) throw error; emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val blockedUsers: StateFlow<List<BlockedUserEntry>> =
        repository.observeBlockedUsers(currentUserId)
            .catch { error -> if (extractFirestoreRootError(error) == null) throw error; emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val myReports: StateFlow<List<ContentReport>> =
        repository.observeMyReports(currentUserId)
            .catch { error -> if (extractFirestoreRootError(error) == null) throw error; emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val monetizationApp: StateFlow<MonetizationApplication?> =
        repository.observeMonetizationApplication(currentUserId)
            .catch { error -> if (extractFirestoreRootError(error) == null) throw error; emit(null) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val payoutProfile: StateFlow<PayoutProfile?> =
        repository.observePayoutProfile(currentUserId)
            .catch { error -> if (extractFirestoreRootError(error) == null) throw error; emit(null) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    private val _isAdmin = MutableStateFlow(false)
    val isAdmin: StateFlow<Boolean> = _isAdmin.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _uploadState = MutableStateFlow<MediaUploadState>(MediaUploadState.Idle)
    val uploadState: StateFlow<MediaUploadState> = _uploadState.asStateFlow()

    private var uploadJob: Job? = null
    private val viewedVideoIds = mutableSetOf<String>()

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(
                displayName = currentUserDisplayName ?: "VYRO Creator",
                photoUrl = currentUserPhotoUrl,
                languageCode = "en",
                darkTheme = true,
                restrictedMode = false,
            )
            _isAdmin.value = repository.checkIsAdmin()
        }
    }

    fun consumeBanner() {
        _statusBanner.value = null
    }

    fun resetUploadState() {
        if (uploadJob?.isActive != true) {
            _uploadState.value = MediaUploadState.Idle
        }
    }

    fun cancelUpload() {
        uploadJob?.cancel()
        uploadJob = null
        _uploadState.value = MediaUploadState.Idle
        _statusBanner.value = "Upload cancelled."
    }

    fun observeCommentsFor(video: VideoItem): Flow<List<VideoComment>> =
        repository.observeComments(currentUserId, video)
            .catch { error -> if (extractFirestoreRootError(error) == null) throw error; emit(emptyList()) }

    suspend fun resolvePlaybackMedia(video: VideoItem): Result<ResolvedPlaybackMedia> =
        storageUploader.resolvePlaybackMedia(video)

    fun observeChannelById(channelId: String): Flow<Channel?> =
        repository.observeChannel(currentUserId, channelId)
            .catch { error -> if (extractFirestoreRootError(error) == null) throw error; emit(null) }

    fun onVideoWatched(video: VideoItem) {
        if (video.id.isBlank() || !viewedVideoIds.add(video.id)) return
        viewModelScope.launch {
            repository.recordVideoView(video)
        }
    }

    fun startUploadAndPublish(request: VideoUploadRequest, onPublished: (String) -> Unit) {
        uploadJob?.cancel()
        uploadJob = viewModelScope.launch {
            val channel = (myChannel.value as? UiState.Success)?.data
            val name = channel?.name ?: currentUserDisplayName ?: "VYRO Creator"
            val avatar = channel?.avatarUrl ?: currentUserPhotoUrl

            val explicitHttps = request.videoUrl?.trim()?.takeIf { it.startsWith("https://") }
            val localVideoStr = request.localVideoUri?.trim()?.takeIf { it.isNotEmpty() }

            if (explicitHttps == null && localVideoStr != null) {
                val videoId = repository.allocateVideoId()
                val videoUri = Uri.parse(localVideoStr)
                val thumbUri = request.localThumbnailUri?.trim()?.takeIf { it.isNotEmpty() }?.let { Uri.parse(it) }

                try {
                    storageUploader.uploadVideoAndThumbnail(
                        ownerId = currentUserId,
                        videoId = videoId,
                        visibility = request.visibility,
                        videoUri = videoUri,
                        thumbnailUri = thumbUri,
                    ).collect { state ->
                        when (state) {
                            is MediaUploadState.Idle -> _uploadState.value = state
                            is MediaUploadState.Uploading -> _uploadState.value = state
                            is MediaUploadState.Error -> {
                                _uploadState.value = state
                                _statusBanner.value = state.message
                            }
                            is MediaUploadState.Success -> {
                                val res = state.result
                                _uploadState.value = MediaUploadState.Uploading(
                                    stage = "Saving video metadata...",
                                    bytesTransferred = res.fileSizeBytes,
                                    totalBytes = res.fileSizeBytes,
                                    percent = 99,
                                )
                                val saveReq = request.copy(
                                    preAssignedVideoId = videoId,
                                    videoUrl = res.videoDownloadUrl,
                                    thumbnailUrl = res.thumbnailDownloadUrl ?: request.thumbnailUrl,
                                    storageVideoPath = res.storageVideoPath,
                                    storageThumbPath = res.storageThumbPath,
                                    fileSizeBytes = res.fileSizeBytes,
                                )
                                val saved = repository.createVideoMetadata(saveReq, name, avatar)
                                saved.onSuccess { id ->
                                    _uploadState.value = MediaUploadState.Idle
                                    _statusBanner.value = when (request.visibility) {
                                        "PUBLIC" -> "Video uploaded and published publicly to VYRO."
                                        "UNLISTED" -> "Video uploaded as unlisted (accessible only via direct link)."
                                        else -> "Video uploaded privately to your account."
                                    }
                                    onPublished(id)
                                }.onFailure { err ->
                                    // Best-effort cleanup so retries don't leave orphaned Storage objects
                                    storageUploader.deleteStoragePath(res.storageVideoPath)
                                    storageUploader.deleteStoragePath(res.storageThumbPath)
                                    val msg = "Media uploaded, but saving metadata failed: ${err.message ?: "Unknown error"}."
                                    _uploadState.value = MediaUploadState.Error(msg)
                                    _statusBanner.value = msg
                                }
                            }
                        }
                    }
                } catch (e: CancellationException) {
                    _uploadState.value = MediaUploadState.Idle
                    throw e
                }
            } else {
                _uploadState.value = MediaUploadState.Uploading("Publishing stream metadata...", 0L, 0L, 50)
                val res = repository.createVideoMetadata(request, name, avatar)
                res.onSuccess { id ->
                    _uploadState.value = MediaUploadState.Idle
                    _statusBanner.value = "Stream published to VYRO."
                    onPublished(id)
                }.onFailure { err ->
                    val msg = err.message ?: "Publish failed. Tap Retry to try again."
                    _uploadState.value = MediaUploadState.Error(msg)
                    _statusBanner.value = msg
                }
            }
        }
    }

    fun saveAsLocalDraft(request: VideoUploadRequest, onResult: (Result<String>) -> Unit) {
        viewModelScope.launch {
            val channel = (myChannel.value as? UiState.Success)?.data
            val name = channel?.name ?: currentUserDisplayName ?: "VYRO Creator"
            val avatar = channel?.avatarUrl ?: currentUserPhotoUrl
            val draftRequest = request.copy(
                videoUrl = null,
                visibility = "PRIVATE",
                storageVideoPath = null,
                storageThumbPath = null,
                fileSizeBytes = 0L,
            )
            val res = repository.createVideoMetadata(draftRequest, name, avatar)
            res.onSuccess {
                _uploadState.value = MediaUploadState.Idle
                _statusBanner.value = "Saved as private local draft (not visible to other users)."
            }.onFailure { err ->
                _statusBanner.value = err.message ?: "Could not save draft."
            }
            onResult(res)
        }
    }

    fun deleteVideo(video: VideoItem) {
        viewModelScope.launch {
            storageUploader.deleteStoragePath(video.storageVideoPath)
            storageUploader.deleteStoragePath(video.storageThumbPath)
            repository.deleteVideo(video.id)
                .onSuccess { _statusBanner.value = "Video deleted." }
                .onFailure { _statusBanner.value = it.message ?: "Could not delete video." }
        }
    }

    fun saveChannel(
        name: String,
        handle: String,
        description: String,
        avatarUrl: String?,
        bannerUrl: String?,
        language: String,
        publicChannel: Boolean,
        onDone: (Result<Unit>) -> Unit = {},
    ) {
        viewModelScope.launch {
            var finalAvatar = avatarUrl
            var finalBanner = bannerUrl

            if (avatarUrl != null && avatarUrl.startsWith("content://")) {
                val up = storageUploader.uploadChannelImage(currentUserId, Uri.parse(avatarUrl), "avatar")
                up.onSuccess { finalAvatar = it }
                    .onFailure { err ->
                        val msg = "Channel avatar upload failed: ${err.message ?: "Check ${storageUploader.providerName} setup."}"
                        _statusBanner.value = msg
                        onDone(Result.failure(err))
                        return@launch
                    }
            }

            if (bannerUrl != null && bannerUrl.startsWith("content://")) {
                val up = storageUploader.uploadChannelImage(currentUserId, Uri.parse(bannerUrl), "banner")
                up.onSuccess { finalBanner = it }
                    .onFailure { err ->
                        val msg = "Channel banner upload failed: ${err.message ?: "Check ${storageUploader.providerName} setup."}"
                        _statusBanner.value = msg
                        onDone(Result.failure(err))
                        return@launch
                    }
            }

            val res = repository.saveChannel(name, handle, description, finalAvatar, finalBanner, language, publicChannel)
            res.onSuccess { _statusBanner.value = "Channel saved." }
                .onFailure { _statusBanner.value = it.message ?: "Could not save channel." }
            onDone(res)
        }
    }

    fun toggleReaction(video: VideoItem, reaction: String) {
        val current = reactions.value[video.id]
        viewModelScope.launch {
            repository.toggleReaction(video, reaction, current)
                .onFailure { _statusBanner.value = it.message ?: "Reaction update failed." }
        }
    }

    fun toggleSubscribe(channel: Channel) {
        val isSubbed = subscriptions.value.any { it.channelId == channel.id }
        viewModelScope.launch {
            repository.toggleSubscription(channel, isSubbed)
                .onFailure { _statusBanner.value = it.message ?: "Subscription update failed." }
        }
    }

    fun toggleWatchLater(video: VideoItem) {
        val isSaved = watchLater.value.any { it.videoId == video.id || it.id == video.id }
        viewModelScope.launch {
            repository.toggleWatchLater(video, isSaved)
                .onSuccess {
                    _statusBanner.value = if (isSaved) "Removed from Watch Later." else "Saved to Watch Later."
                }
                .onFailure { _statusBanner.value = it.message ?: "Could not update Watch Later." }
        }
    }

    fun clearWatchHistory() {
        viewModelScope.launch {
            repository.clearWatchHistory()
                .onSuccess { _statusBanner.value = "Watch history cleared." }
        }
    }

    fun addComment(video: VideoItem, text: String, parentCommentId: String? = null, onDone: (Result<Unit>) -> Unit = {}) {
        viewModelScope.launch {
            val res = repository.addComment(
                video = video,
                authorName = currentUserDisplayName ?: "VYRO Viewer",
                authorAvatarUrl = currentUserPhotoUrl,
                text = text,
                parentCommentId = parentCommentId,
            )
            res.onFailure { _statusBanner.value = it.message ?: "Could not post comment." }
            onDone(res)
        }
    }

    fun deleteComment(video: VideoItem, commentId: String) {
        viewModelScope.launch {
            repository.deleteComment(video.id, commentId, video.commentCount)
                .onFailure { _statusBanner.value = it.message ?: "Could not delete comment." }
        }
    }

    fun createPlaylist(title: String, description: String, onDone: (Result<String>) -> Unit = {}) {
        viewModelScope.launch {
            val res = repository.createPlaylist(title, description)
            res.onSuccess { _statusBanner.value = "Playlist created." }
                .onFailure { _statusBanner.value = it.message ?: "Could not create playlist." }
            onDone(res)
        }
    }

    fun addVideoToPlaylist(playlistId: String, video: VideoItem) {
        viewModelScope.launch {
            repository.addVideoToPlaylist(playlistId, video)
                .onSuccess { _statusBanner.value = "Added to playlist." }
                .onFailure { _statusBanner.value = it.message ?: "Could not add to playlist." }
        }
    }

    fun saveSearchQuery(query: String) {
        viewModelScope.launch {
            repository.saveSearchQuery(query)
        }
    }

    fun clearSearchHistory() {
        viewModelScope.launch {
            repository.clearSearchHistory()
        }
    }

    fun blockUser(blockedUid: String, blockedName: String) {
        viewModelScope.launch {
            repository.blockUser(blockedUid, blockedName)
                .onSuccess { _statusBanner.value = "User blocked." }
                .onFailure { _statusBanner.value = it.message ?: "Could not block user." }
        }
    }

    fun unblockUser(blockedUid: String) {
        viewModelScope.launch {
            repository.unblockUser(blockedUid)
                .onSuccess { _statusBanner.value = "User unblocked." }
        }
    }

    fun submitReport(targetType: String, targetId: String, reason: String, details: String, onDone: (Result<Unit>) -> Unit = {}) {
        viewModelScope.launch {
            val res = repository.submitReport(targetType, targetId, reason, details)
            res.onSuccess { _statusBanner.value = "Report submitted for moderation review." }
                .onFailure { _statusBanner.value = it.message ?: "Could not submit report." }
            onDone(res)
        }
    }

    fun submitMonetizationApplication(
        payoutType: String,
        accountHolderName: String,
        upiId: String?,
        bankName: String?,
        accountLast4: String?,
        ifscOrSwift: String?,
        country: String,
        onDone: (Result<Unit>) -> Unit = {},
    ) {
        viewModelScope.launch {
            val channel = (myChannel.value as? UiState.Success)?.data
            val subs = channel?.subscriberCount ?: 0L
            val watchHours = (channel?.totalWatchMinutes ?: 0L) / 60L
            val res = repository.savePayoutAndApplyMonetization(
                channelName = channel?.name ?: currentUserDisplayName ?: "VYRO Channel",
                payoutType = payoutType,
                accountHolderName = accountHolderName,
                upiId = upiId,
                bankName = bankName,
                accountLast4 = accountLast4,
                ifscOrSwift = ifscOrSwift,
                country = country,
                subscriberSnapshot = subs,
                watchHoursSnapshot = watchHours,
            )
            res.onSuccess { _statusBanner.value = "Monetization application submitted for review." }
                .onFailure { _statusBanner.value = it.message ?: "Could not submit application." }
            onDone(res)
        }
    }

    fun syncPreferences(darkTheme: Boolean, languageCode: String, restrictedMode: Boolean) {
        viewModelScope.launch {
            repository.updateUserPreferences(
                preferredLanguage = languageCode,
                restrictedMode = restrictedMode,
                darkTheme = darkTheme,
            )
        }
    }

    fun deleteAccountData(onComplete: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            onComplete(repository.deleteAccountData())
        }
    }
}
