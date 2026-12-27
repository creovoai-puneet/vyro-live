package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class VyroRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val estimate = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE

    private fun requireUserId(): String =
        auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Please sign in with Google to continue.")

    private fun nonNullMap(vararg pairs: Pair<String, Any?>): Map<String, Any> =
        pairs.mapNotNull { (k, v) -> if (v != null) k to v else null }.toMap()

    private fun <T> Flow<T>.logAndRethrow(uid: String, op: OperationType, path: String): Flow<T> =
        catch { error ->
            val root = extractFirestoreRootError(error) ?: throw error
            if (auth.currentUser?.uid == uid) {
                handleFirestoreError(root, op, path)
            }
            throw error
        }

    // --- User Profile ---

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId).snapshots()
                .map { snap -> if (snap.exists()) snap.toObject(UserProfile::class.java, estimate) else null }
                .logAndRethrow(userId, OperationType.GET, path)
        )
    }

    suspend fun ensureUserProfile(
        displayName: String,
        photoUrl: String?,
        languageCode: String,
        darkTheme: Boolean,
        restrictedMode: Boolean,
    ): Result<Unit> {
        var path = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid)
            path = ref.path
            val existing = ref.get().await()
            if (!existing.exists()) {
                val safeName = displayName.trim().ifEmpty { "VYRO Creator" }.take(80)
                val safeLang = languageCode.takeIf { l -> VyroConstants.LANGUAGES.any { it.code == l } } ?: "en"
                val payload = nonNullMap(
                    "userId" to uid,
                    "displayName" to safeName,
                    "photoUrl" to photoUrl?.take(1000),
                    "preferredLanguage" to safeLang,
                    "restrictedMode" to restrictedMode,
                    "darkTheme" to darkTheme,
                    "premiumActive" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                ref.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateUserPreferences(
        preferredLanguage: String? = null,
        restrictedMode: Boolean? = null,
        darkTheme: Boolean? = null,
        displayName: String? = null,
    ): Result<Unit> {
        var path = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid)
            path = ref.path
            val updates = nonNullMap(
                "preferredLanguage" to preferredLanguage,
                "restrictedMode" to restrictedMode,
                "darkTheme" to darkTheme,
                "displayName" to displayName?.trim()?.take(80),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            ref.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Admin Role Verification (enforced server-side by Firestore Security Rules) ---

    suspend fun checkIsAdmin(): Boolean {
        return try {
            val user = auth.currentUser ?: return false
            val tokenClaims = user.getIdToken(false).await().claims
            val verifiedEmail = tokenClaims["email"] as? String
            val emailVerified = tokenClaims["email_verified"] as? Boolean == true
            if (verifiedEmail == "ghaintyaar5@gmail.com" && emailVerified) return true
            val doc = db.collection("admins").document(user.uid).get().await()
            doc.exists()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "admins/${auth.currentUser?.uid}")
            false
        }
    }

    // --- Public Video & Shorts Catalog ---

    fun observePublicVideos(userId: String): Flow<List<VideoItem>> = flow {
        val path = "videos"
        emitAll(
            db.collection("videos")
                .whereEqualTo("visibility", "PUBLIC")
                .snapshots()
                .map { snap -> snap.toObjects(VideoItem::class.java, estimate) }
                .logAndRethrow(userId, OperationType.LIST, path)
        )
    }

    fun observeMyVideos(userId: String): Flow<List<VideoItem>> = flow {
        val path = "videos"
        emitAll(
            db.collection("videos")
                .whereEqualTo("ownerId", userId)
                .snapshots()
                .map { snap -> snap.toObjects(VideoItem::class.java, estimate) }
                .logAndRethrow(userId, OperationType.LIST, path)
        )
    }

    fun observeVideo(userId: String, videoId: String): Flow<VideoItem?> = flow {
        val path = "videos/$videoId"
        emitAll(
            db.collection("videos").document(videoId).snapshots()
                .map { snap -> if (snap.exists()) snap.toObject(VideoItem::class.java, estimate) else null }
                .logAndRethrow(userId, OperationType.GET, path)
        )
    }

    fun allocateVideoId(): String = db.collection("videos").document().id

    suspend fun createVideoMetadata(
        request: VideoUploadRequest,
        channelName: String,
        channelAvatarUrl: String?,
    ): Result<String> {
        var path = "videos"
        return try {
            val uid = requireUserId()
            val cleanTitle = request.title.trim()
            require(cleanTitle.length in 2..120) { "Title must be between 2 and 120 characters." }
            require(request.description.length <= 2000) { "Description must be 2000 characters or fewer." }
            require(VyroConstants.CATEGORIES.contains(request.category)) { "Please choose a valid category." }
            require(request.visibility in listOf("PUBLIC", "PRIVATE", "UNLISTED")) { "Invalid visibility setting." }
            require(request.videoFormat in listOf("LONG", "SHORT")) { "Invalid video format." }

            val httpsUrl = request.videoUrl?.trim()?.takeIf { it.isNotEmpty() }
            if (httpsUrl != null) {
                require(httpsUrl.startsWith("https://")) { "Stream URL must use secure https://." }
            }
            val localUri = request.localVideoUri?.trim()?.takeIf { it.isNotEmpty() }
            require(httpsUrl != null || localUri != null) {
                "Pick a video file or provide an HTTPS streaming URL."
            }

            // Honest status: PUBLISHED and chosen visibility ONLY after verified remote HTTPS URL
            // (from Firebase Storage upload or explicit HTTPS stream URL). Otherwise LOCAL_DRAFT + PRIVATE.
            val processingStatus = if (httpsUrl != null) "PUBLISHED" else "LOCAL_DRAFT"
            val effectiveVisibility = if (httpsUrl != null) request.visibility else "PRIVATE"
            val cleanTags = request.tags.map { it.trim().take(30) }.filter { it.isNotEmpty() }.take(10)
            val safeLang = request.language.takeIf { l -> VyroConstants.LANGUAGES.any { it.code == l } } ?: "en"

            val preAssignedId = request.preAssignedVideoId?.trim()?.takeIf {
                it.matches(Regex("^[a-zA-Z0-9_\\-]{1,128}$"))
            }
            val docRef = if (preAssignedId != null) {
                db.collection("videos").document(preAssignedId)
            } else {
                db.collection("videos").document()
            }
            path = docRef.path
            val payload = nonNullMap(
                "ownerId" to uid,
                "channelName" to channelName.trim().ifEmpty { "VYRO Creator" }.take(80),
                "channelAvatarUrl" to channelAvatarUrl?.take(1000),
                "title" to cleanTitle,
                "description" to request.description.trim().take(2000),
                "category" to request.category,
                "visibility" to effectiveVisibility,
                "videoFormat" to request.videoFormat,
                "processingStatus" to processingStatus,
                "tags" to cleanTags,
                "videoUrl" to httpsUrl?.take(2000),
                "thumbnailUrl" to request.thumbnailUrl?.trim()?.takeIf { it.startsWith("https://") }?.take(2000),
                "storageVideoPath" to request.storageVideoPath?.trim()?.takeIf { it.isNotEmpty() }?.take(500),
                "storageThumbPath" to request.storageThumbPath?.trim()?.takeIf { it.isNotEmpty() }?.take(500),
                "fileSizeBytes" to request.fileSizeBytes.coerceIn(0L, VyroMediaLimits.MAX_VIDEO_BYTES),
                "localVideoUri" to localUri?.take(1000),
                "localThumbnailUri" to request.localThumbnailUri?.trim()?.takeIf { it.isNotEmpty() }?.take(1000),
                "captionText" to request.captionText?.trim()?.takeIf { it.isNotEmpty() }?.take(5000),
                "durationSec" to request.durationSec.coerceIn(0L, 43200L),
                "language" to safeLang,
                "viewCount" to 0L,
                "likeCount" to 0L,
                "dislikeCount" to 0L,
                "commentCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteVideo(videoId: String): Result<Unit> {
        val path = "videos/$videoId"
        return try {
            requireUserId()
            require(videoId.isNotBlank())
            db.collection("videos").document(videoId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun recordVideoView(video: VideoItem): Result<Unit> {
        val path = "videos/${video.id}"
        return try {
            val uid = requireUserId()
            if (video.id.isBlank()) return Result.success(Unit)
            db.collection("videos").document(video.id).update(
                mapOf(
                    "viewCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            // Save to Watch History
            val histRef = db.collection("users").document(uid)
                .collection("watchHistory").document(video.id)
            histRef.set(
                nonNullMap(
                    "userId" to uid,
                    "videoId" to video.id,
                    "title" to video.title.take(120),
                    "channelName" to video.channelName.take(80),
                    "thumbnailUrl" to video.displayThumbnail?.take(1000),
                    "videoFormat" to video.videoFormat,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Channels ---

    fun observePublicChannels(userId: String): Flow<List<Channel>> = flow {
        val path = "channels"
        emitAll(
            db.collection("channels")
                .whereEqualTo("publicChannel", true)
                .snapshots()
                .map { snap -> snap.toObjects(Channel::class.java, estimate) }
                .logAndRethrow(userId, OperationType.LIST, path)
        )
    }

    fun observeChannel(userId: String, channelId: String): Flow<Channel?> = flow {
        val path = "channels/$channelId"
        emitAll(
            db.collection("channels").document(channelId).snapshots()
                .map { snap -> if (snap.exists()) snap.toObject(Channel::class.java, estimate) else null }
                .logAndRethrow(userId, OperationType.GET, path)
        )
    }

    suspend fun saveChannel(
        name: String,
        handle: String,
        description: String,
        avatarUrl: String?,
        bannerUrl: String?,
        language: String,
        publicChannel: Boolean,
    ): Result<Unit> {
        var path = "channels/unauthenticated"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim()
            val cleanHandle = handle.trim().let { if (it.startsWith("@")) it else "@$it" }.lowercase()
            require(cleanName.length in 2..60) { "Channel name must be 2-60 characters." }
            require(cleanHandle.length in 3..40) { "Handle must be 3-40 characters." }
            require(description.length <= 600) { "Description must be 600 characters or fewer." }
            val safeLang = language.takeIf { l -> VyroConstants.LANGUAGES.any { it.code == l } } ?: "en"

            val ref = db.collection("channels").document(uid)
            path = ref.path
            val snap = ref.get().await()
            if (snap.exists()) {
                val updates = nonNullMap(
                    "name" to cleanName,
                    "handle" to cleanHandle,
                    "description" to description.trim(),
                    "avatarUrl" to avatarUrl?.take(1000),
                    "bannerUrl" to bannerUrl?.take(1000),
                    "language" to safeLang,
                    "publicChannel" to publicChannel,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                ref.update(updates).await()
            } else {
                val payload = nonNullMap(
                    "ownerId" to uid,
                    "name" to cleanName,
                    "handle" to cleanHandle,
                    "description" to description.trim(),
                    "avatarUrl" to avatarUrl?.take(1000),
                    "bannerUrl" to bannerUrl?.take(1000),
                    "language" to safeLang,
                    "publicChannel" to publicChannel,
                    "verified" to false,
                    "monetizationStatus" to "NOT_APPLIED",
                    "subscriberCount" to 0L,
                    "totalViews" to 0L,
                    "totalWatchMinutes" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                ref.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- Comments & Replies ---

    fun observeComments(userId: String, video: VideoItem): Flow<List<VideoComment>> = flow {
        val path = "videos/${video.id}/comments"
        val base = db.collection("videos").document(video.id).collection("comments")
        val query: Query = if (video.visibility == "PUBLIC") {
            base.whereEqualTo("videoVisibility", "PUBLIC")
        } else {
            base.whereEqualTo("videoOwnerId", video.ownerId)
        }
        emitAll(
            query.snapshots()
                .map { snap -> snap.toObjects(VideoComment::class.java, estimate) }
                .logAndRethrow(userId, OperationType.LIST, path)
        )
    }

    suspend fun addComment(
        video: VideoItem,
        authorName: String,
        authorAvatarUrl: String?,
        text: String,
        parentCommentId: String? = null,
    ): Result<Unit> {
        val path = "videos/${video.id}/comments"
        return try {
            val uid = requireUserId()
            val cleanText = text.trim()
            require(cleanText.length in 1..1000) { "Comment must be 1-1000 characters." }
            val commentRef = db.collection("videos").document(video.id).collection("comments").document()
            val payload = nonNullMap(
                "authorId" to uid,
                "authorName" to authorName.trim().ifEmpty { "VYRO Viewer" }.take(80),
                "authorAvatarUrl" to authorAvatarUrl?.take(1000),
                "videoOwnerId" to video.ownerId,
                "videoVisibility" to video.visibility,
                "parentCommentId" to parentCommentId?.take(128),
                "text" to cleanText,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            commentRef.set(payload).await()
            db.collection("videos").document(video.id).update(
                mapOf(
                    "commentCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteComment(
        videoId: String,
        commentId: String,
        currentCommentCount: Long = 0L,
    ): Result<Unit> {
        val path = "videos/$videoId/comments/$commentId"
        return try {
            requireUserId()
            val videoRef = db.collection("videos").document(videoId)
            videoRef.collection("comments").document(commentId).delete().await()
            if (currentCommentCount > 0L) {
                videoRef.update(
                    mapOf(
                        "commentCount" to FieldValue.increment(-1L),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Reactions (Like / Dislike) ---

    fun observeReactions(userId: String): Flow<Map<String, String>> = flow {
        val path = "users/$userId/reactions"
        emitAll(
            db.collection("users").document(userId).collection("reactions").snapshots()
                .map { snap ->
                    snap.documents.mapNotNull { doc ->
                        val r = doc.getString("reaction")
                        if (r != null) doc.id to r else null
                    }.toMap()
                }
                .logAndRethrow(userId, OperationType.LIST, path)
        )
    }

    suspend fun toggleReaction(video: VideoItem, reaction: String, currentReaction: String?): Result<Unit> {
        val path = "videos/${video.id}"
        return try {
            val uid = requireUserId()
            require(reaction in listOf("LIKE", "DISLIKE"))
            val reactRef = db.collection("users").document(uid).collection("reactions").document(video.id)
            val videoRef = db.collection("videos").document(video.id)
            when {
                currentReaction == reaction -> {
                    reactRef.delete().await()
                    val field = if (reaction == "LIKE") "likeCount" else "dislikeCount"
                    if ((if (reaction == "LIKE") video.likeCount else video.dislikeCount) > 0L) {
                        videoRef.update(
                            mapOf(field to FieldValue.increment(-1L), "updatedAt" to FieldValue.serverTimestamp())
                        ).await()
                    }
                }
                currentReaction == null -> {
                    reactRef.set(
                        mapOf(
                            "userId" to uid,
                            "reaction" to reaction,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
                    val field = if (reaction == "LIKE") "likeCount" else "dislikeCount"
                    videoRef.update(
                        mapOf(field to FieldValue.increment(1L), "updatedAt" to FieldValue.serverTimestamp())
                    ).await()
                }
                else -> {
                    reactRef.set(
                        mapOf(
                            "userId" to uid,
                            "reaction" to reaction,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
                    val addField = if (reaction == "LIKE") "likeCount" else "dislikeCount"
                    val subField = if (reaction == "LIKE") "dislikeCount" else "likeCount"
                    val oldSub = if (reaction == "LIKE") video.dislikeCount else video.likeCount
                    val updates = mutableMapOf<String, Any>(
                        addField to FieldValue.increment(1L),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                    if (oldSub > 0L) updates[subField] = FieldValue.increment(-1L)
                    videoRef.update(updates).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Subscriptions ---

    fun observeSubscriptions(userId: String): Flow<List<SubscriptionEntry>> = flow {
        val path = "users/$userId/subscriptions"
        emitAll(
            db.collection("users").document(userId).collection("subscriptions").snapshots()
                .map { snap -> snap.toObjects(SubscriptionEntry::class.java, estimate) }
                .logAndRethrow(userId, OperationType.LIST, path)
        )
    }

    suspend fun toggleSubscription(channel: Channel, currentlySubscribed: Boolean): Result<Unit> {
        val path = "channels/${channel.id}"
        return try {
            val uid = requireUserId()
            val subRef = db.collection("users").document(uid).collection("subscriptions").document(channel.id)
            val chanRef = db.collection("channels").document(channel.id)
            if (currentlySubscribed) {
                subRef.delete().await()
                if (channel.subscriberCount > 0L) {
                    chanRef.update(
                        mapOf(
                            "subscriberCount" to FieldValue.increment(-1L),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
                }
            } else {
                subRef.set(
                    nonNullMap(
                        "userId" to uid,
                        "channelId" to channel.id,
                        "channelName" to channel.name.take(60),
                        "channelHandle" to channel.handle.take(40),
                        "channelAvatarUrl" to channel.avatarUrl?.take(1000),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
                chanRef.update(
                    mapOf(
                        "subscriberCount" to FieldValue.increment(1L),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- Watch History & Watch Later ---

    fun observeWatchHistory(userId: String): Flow<List<SavedVideoRef>> = flow {
        val path = "users/$userId/watchHistory"
        emitAll(
            db.collection("users").document(userId).collection("watchHistory").snapshots()
                .map { snap -> snap.toObjects(SavedVideoRef::class.java, estimate) }
                .logAndRethrow(userId, OperationType.LIST, path)
        )
    }

    fun observeWatchLater(userId: String): Flow<List<SavedVideoRef>> = flow {
        val path = "users/$userId/watchLater"
        emitAll(
            db.collection("users").document(userId).collection("watchLater").snapshots()
                .map { snap -> snap.toObjects(SavedVideoRef::class.java, estimate) }
                .logAndRethrow(userId, OperationType.LIST, path)
        )
    }

    suspend fun toggleWatchLater(video: VideoItem, currentlySaved: Boolean): Result<Unit> {
        var path = "users/unauthenticated/watchLater"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("watchLater").document(video.id)
            path = ref.path
            if (currentlySaved) {
                ref.delete().await()
            } else {
                ref.set(
                    nonNullMap(
                        "userId" to uid,
                        "videoId" to video.id,
                        "title" to video.title.take(120),
                        "channelName" to video.channelName.take(80),
                        "thumbnailUrl" to video.displayThumbnail?.take(1000),
                        "videoFormat" to video.videoFormat,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun clearWatchHistory(): Result<Unit> {
        var path = "users/unauthenticated/watchHistory"
        return try {
            val uid = requireUserId()
            val col = db.collection("users").document(uid).collection("watchHistory")
            path = col.path
            val docs = col.get().await().documents
            val batch = db.batch()
            docs.forEach { batch.delete(it.reference) }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Playlists ---

    fun observePlaylists(userId: String): Flow<List<Playlist>> = flow {
        val path = "users/$userId/playlists"
        emitAll(
            db.collection("users").document(userId).collection("playlists").snapshots()
                .map { snap -> snap.toObjects(Playlist::class.java, estimate) }
                .logAndRethrow(userId, OperationType.LIST, path)
        )
    }

    suspend fun createPlaylist(title: String, description: String): Result<String> {
        var path = "users/unauthenticated/playlists"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim()
            require(cleanTitle.length in 1..80) { "Playlist title must be 1-80 characters." }
            val ref = db.collection("users").document(uid).collection("playlists").document()
            path = ref.path
            ref.set(
                mapOf(
                    "userId" to uid,
                    "title" to cleanTitle,
                    "description" to description.trim().take(400),
                    "videoCount" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun addVideoToPlaylist(playlistId: String, video: VideoItem): Result<Unit> {
        var path = "users/unauthenticated/playlists/$playlistId/items/${video.id}"
        return try {
            val uid = requireUserId()
            val plRef = db.collection("users").document(uid).collection("playlists").document(playlistId)
            val itemRef = plRef.collection("items").document(video.id)
            path = itemRef.path
            val already = itemRef.get().await().exists()
            itemRef.set(
                nonNullMap(
                    "userId" to uid,
                    "videoId" to video.id,
                    "title" to video.title.take(120),
                    "channelName" to video.channelName.take(80),
                    "thumbnailUrl" to video.displayThumbnail?.take(1000),
                    "videoFormat" to video.videoFormat,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            if (!already) {
                plRef.update(
                    mapOf(
                        "videoCount" to FieldValue.increment(1L),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- Search History ---

    fun observeSearchHistory(userId: String): Flow<List<SearchHistoryEntry>> = flow {
        val path = "users/$userId/searchHistory"
        emitAll(
            db.collection("users").document(userId).collection("searchHistory").snapshots()
                .map { snap -> snap.toObjects(SearchHistoryEntry::class.java, estimate) }
                .logAndRethrow(userId, OperationType.LIST, path)
        )
    }

    suspend fun saveSearchQuery(queryText: String): Result<Unit> {
        var path = "users/unauthenticated/searchHistory"
        return try {
            val uid = requireUserId()
            val clean = queryText.trim().take(100)
            if (clean.isEmpty()) return Result.success(Unit)
            val safeId = clean.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').take(60).ifEmpty { "q" }
            val ref = db.collection("users").document(uid).collection("searchHistory").document(safeId)
            path = ref.path
            ref.set(
                mapOf(
                    "userId" to uid,
                    "query" to clean,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun clearSearchHistory(): Result<Unit> {
        var path = "users/unauthenticated/searchHistory"
        return try {
            val uid = requireUserId()
            val col = db.collection("users").document(uid).collection("searchHistory")
            path = col.path
            val docs = col.get().await().documents
            val batch = db.batch()
            docs.forEach { batch.delete(it.reference) }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Notifications & Blocked Users ---

    fun observeNotifications(userId: String): Flow<List<NotificationEntry>> = flow {
        val path = "users/$userId/notifications"
        emitAll(
            db.collection("users").document(userId).collection("notifications").snapshots()
                .map { snap -> snap.toObjects(NotificationEntry::class.java, estimate) }
                .logAndRethrow(userId, OperationType.LIST, path)
        )
    }

    fun observeBlockedUsers(userId: String): Flow<List<BlockedUserEntry>> = flow {
        val path = "users/$userId/blockedUsers"
        emitAll(
            db.collection("users").document(userId).collection("blockedUsers").snapshots()
                .map { snap -> snap.toObjects(BlockedUserEntry::class.java, estimate) }
                .logAndRethrow(userId, OperationType.LIST, path)
        )
    }

    suspend fun blockUser(blockedUid: String, blockedName: String): Result<Unit> {
        var path = "users/unauthenticated/blockedUsers"
        return try {
            val uid = requireUserId()
            require(blockedUid.isNotBlank() && blockedUid != uid)
            val ref = db.collection("users").document(uid).collection("blockedUsers").document(blockedUid)
            path = ref.path
            ref.set(
                mapOf(
                    "userId" to uid,
                    "blockedUid" to blockedUid,
                    "blockedName" to blockedName.trim().take(80),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun unblockUser(blockedUid: String): Result<Unit> {
        var path = "users/unauthenticated/blockedUsers/$blockedUid"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("blockedUsers").document(blockedUid)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Reports & Copyright Complaints ---

    fun observeMyReports(userId: String): Flow<List<ContentReport>> = flow {
        val path = "reports"
        emitAll(
            db.collection("reports")
                .whereEqualTo("reporterId", userId)
                .snapshots()
                .map { snap -> snap.toObjects(ContentReport::class.java, estimate) }
                .logAndRethrow(userId, OperationType.LIST, path)
        )
    }

    suspend fun submitReport(
        targetType: String,
        targetId: String,
        reason: String,
        details: String,
    ): Result<Unit> {
        var path = "reports"
        return try {
            val uid = requireUserId()
            require(targetType in listOf("VIDEO", "CHANNEL", "COMMENT", "COPYRIGHT"))
            require(targetId.isNotBlank() && reason.trim().length in 2..120) {
                "Please provide a target ID and reason."
            }
            val ref = db.collection("reports").document()
            path = ref.path
            ref.set(
                mapOf(
                    "reporterId" to uid,
                    "targetType" to targetType,
                    "targetId" to targetId.trim().take(128),
                    "reason" to reason.trim().take(120),
                    "details" to details.trim().take(1500),
                    "status" to "OPEN",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- Monetization & Private Payout Profile ---

    fun observeMonetizationApplication(userId: String): Flow<MonetizationApplication?> = flow {
        val path = "monetizationApplications/$userId"
        emitAll(
            db.collection("monetizationApplications").document(userId).snapshots()
                .map { snap ->
                    if (snap.exists()) snap.toObject(MonetizationApplication::class.java, estimate) else null
                }
                .logAndRethrow(userId, OperationType.GET, path)
        )
    }

    fun observePayoutProfile(userId: String): Flow<PayoutProfile?> = flow {
        val path = "users/$userId/payoutProfile/default"
        emitAll(
            db.collection("users").document(userId).collection("payoutProfile").document("default").snapshots()
                .map { snap -> if (snap.exists()) snap.toObject(PayoutProfile::class.java, estimate) else null }
                .logAndRethrow(userId, OperationType.GET, path)
        )
    }

    suspend fun savePayoutAndApplyMonetization(
        channelName: String,
        payoutType: String,
        accountHolderName: String,
        upiId: String?,
        bankName: String?,
        accountLast4: String?,
        ifscOrSwift: String?,
        country: String,
        subscriberSnapshot: Long,
        watchHoursSnapshot: Long,
    ): Result<Unit> {
        var path = "monetizationApplications/unauthenticated"
        return try {
            val uid = requireUserId()
            require(payoutType in listOf("BANK", "UPI"))
            require(accountHolderName.trim().length in 2..80) { "Account holder name is required." }
            require(country.trim().length in 2..60) { "Country is required." }
            val safeChannelName = channelName.trim().ifEmpty { "VYRO Channel" }.take(60)

            val payoutRef = db.collection("users").document(uid)
                .collection("payoutProfile").document("default")
            path = payoutRef.path
            val payoutSnap = payoutRef.get().await()
            val payoutPayload = nonNullMap(
                "userId" to uid,
                "payoutType" to payoutType,
                "accountHolderName" to accountHolderName.trim().take(80),
                "upiId" to upiId?.trim()?.takeIf { it.isNotEmpty() }?.take(120),
                "bankName" to bankName?.trim()?.takeIf { it.isNotEmpty() }?.take(100),
                "accountLast4" to accountLast4?.filter { it.isDigit() }?.takeLast(4)?.takeIf { it.isNotEmpty() },
                "ifscOrSwift" to ifscOrSwift?.trim()?.takeIf { it.isNotEmpty() }?.take(30),
                "country" to country.trim().take(60),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (payoutSnap.exists()) {
                payoutRef.update(payoutPayload).await()
            } else {
                payoutRef.set(payoutPayload + ("createdAt" to FieldValue.serverTimestamp())).await()
            }

            val appRef = db.collection("monetizationApplications").document(uid)
            path = appRef.path
            val appSnap = appRef.get().await()
            val appPayload = nonNullMap(
                "userId" to uid,
                "channelName" to safeChannelName,
                "payoutType" to payoutType,
                "status" to "PENDING_REVIEW",
                "revenueSharePercent" to 70L,
                "platformSharePercent" to 30L,
                "subscriberSnapshot" to subscriberSnapshot.coerceAtLeast(0L),
                "watchHoursSnapshot" to watchHoursSnapshot.coerceAtLeast(0L),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (!appSnap.exists()) {
                appRef.set(appPayload + ("createdAt" to FieldValue.serverTimestamp())).await()
            } else if (appSnap.getString("status") == "REJECTED") {
                appRef.update(appPayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- Account Deletion (deletes user profile & channel metadata; Auth deletion note shown in UI) ---

    suspend fun deleteAccountData(): Result<Unit> {
        var path = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            try {
                db.collection("channels").document(uid).delete().await()
            } catch (_: Exception) {
                // Channel may not exist yet
            }
            db.collection("users").document(uid).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
