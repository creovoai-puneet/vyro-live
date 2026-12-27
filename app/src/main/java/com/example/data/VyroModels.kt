package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

object VyroConstants {
    const val DEVELOPER_NAME = "Puneet Takkar"
    const val APP_NAME = "VYRO"
    const val CREATOR_SHARE_PERCENT = 70
    const val PLATFORM_SHARE_PERCENT = 30
    const val ELIGIBILITY_SUBSCRIBERS = 1_000L
    const val ELIGIBILITY_WATCH_HOURS = 4_000L
    const val MIN_WITHDRAWAL_USD = 50.0

    val CATEGORIES = listOf(
        "Entertainment",
        "Music",
        "Gaming",
        "Education",
        "Technology",
        "Sports",
        "Comedy",
        "News",
        "Lifestyle",
        "Cooking",
        "Travel",
    )

    val LANGUAGES = listOf(
        LanguageOption("en", "English", "English"),
        LanguageOption("hi", "Hindi", "हिन्दी"),
        LanguageOption("pa", "Punjabi", "ਪੰਜਾਬੀ"),
        LanguageOption("es", "Spanish", "Español"),
        LanguageOption("ar", "Arabic", "العربية"),
        LanguageOption("fr", "French", "Français"),
    )

    // Production Payment & Policy Flags (LIVE MODE ON, TEST MODE OFF)
    const val TEST_MODE = false
    const val LIVE_PAYMENTS_ENABLED = true
    const val USE_TEST_AD_UNITS = false
    const val PREMIUM_PRODUCT_ID = "vyro_premium_monthly"
    const val SUPPORT_EMAIL = "Ghaintyaar5@gmail.com"
    const val PRIVACY_POLICY_URL = "https://creovoai-puneet.github.io/vyro-live/privacy.html"
    const val TERMS_URL = "https://creovoai-puneet.github.io/vyro-live/terms.html"

    // Legacy reference IDs only (NEVER served when USE_TEST_AD_UNITS = false)
    const val TEST_BANNER_AD_UNIT = "ca-app-pub-3940256099942544/6300978111"
    const val TEST_INTERSTITIAL_AD_UNIT = "ca-app-pub-3940256099942544/1033173712"
    const val TEST_REWARDED_AD_UNIT = "ca-app-pub-3940256099942544/5224354917"
}

data class LanguageOption(
    val code: String,
    val englishName: String,
    val nativeName: String,
)

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val photoUrl: String? = null,
    val preferredLanguage: String = "en",
    val restrictedMode: Boolean = false,
    val darkTheme: Boolean = true,
    val premiumActive: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Channel(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val name: String = "",
    val handle: String = "",
    val description: String = "",
    val avatarUrl: String? = null,
    val bannerUrl: String? = null,
    val language: String = "en",
    val publicChannel: Boolean = true,
    val verified: Boolean = false,
    val monetizationStatus: String = "NOT_APPLIED",
    val subscriberCount: Long = 0L,
    val totalViews: Long = 0L,
    val totalWatchMinutes: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class VideoItem(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val channelName: String = "",
    val channelAvatarUrl: String? = null,
    val title: String = "",
    val description: String = "",
    val category: String = "Entertainment",
    val visibility: String = "PUBLIC",
    val videoFormat: String = "LONG",
    val processingStatus: String = "LOCAL_DRAFT",
    val tags: List<String> = emptyList(),
    val videoUrl: String? = null,
    val thumbnailUrl: String? = null,
    val storageVideoPath: String? = null,
    val storageThumbPath: String? = null,
    val fileSizeBytes: Long = 0L,
    val localVideoUri: String? = null,
    val localThumbnailUri: String? = null,
    val captionText: String? = null,
    val durationSec: Long = 0L,
    val language: String = "en",
    val viewCount: Long = 0L,
    val likeCount: Long = 0L,
    val dislikeCount: Long = 0L,
    val commentCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val playableUri: String?
        get() = videoUrl?.takeIf { it.startsWith("https://") }
            ?: localVideoUri?.takeIf { it.isNotBlank() }

    val displayThumbnail: String?
        get() = thumbnailUrl?.takeIf { it.startsWith("https://") }
            ?: localThumbnailUri?.takeIf { it.isNotBlank() }
}

@Keep
@IgnoreExtraProperties
data class VideoComment(
    @DocumentId val id: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorAvatarUrl: String? = null,
    val videoOwnerId: String = "",
    val videoVisibility: String = "PUBLIC",
    val parentCommentId: String? = null,
    val text: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Playlist(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val description: String = "",
    val videoCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class SavedVideoRef(
    @DocumentId val id: String = "",
    val userId: String = "",
    val videoId: String = "",
    val title: String = "",
    val channelName: String = "",
    val thumbnailUrl: String? = null,
    val videoFormat: String = "LONG",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class SubscriptionEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val channelId: String = "",
    val channelName: String = "",
    val channelHandle: String = "",
    val channelAvatarUrl: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class SearchHistoryEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val query: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class NotificationEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val body: String = "",
    val targetType: String = "SYSTEM",
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class BlockedUserEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val blockedUid: String = "",
    val blockedName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ReactionEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val reaction: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ContentReport(
    @DocumentId val id: String = "",
    val reporterId: String = "",
    val targetType: String = "VIDEO",
    val targetId: String = "",
    val reason: String = "",
    val details: String = "",
    val status: String = "OPEN",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class MonetizationApplication(
    @DocumentId val id: String = "",
    val userId: String = "",
    val channelName: String = "",
    val payoutType: String = "UPI",
    val status: String = "PENDING_REVIEW",
    val revenueSharePercent: Long = 70L,
    val platformSharePercent: Long = 30L,
    val subscriberSnapshot: Long = 0L,
    val watchHoursSnapshot: Long = 0L,
    val reviewNote: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class PayoutProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val payoutType: String = "UPI",
    val accountHolderName: String = "",
    val upiId: String? = null,
    val bankName: String? = null,
    val accountLast4: String? = null,
    val ifscOrSwift: String? = null,
    val country: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

data class VideoUploadRequest(
    val title: String,
    val description: String,
    val category: String,
    val visibility: String,
    val videoFormat: String,
    val tags: List<String>,
    val videoUrl: String?,
    val thumbnailUrl: String?,
    val storageVideoPath: String? = null,
    val storageThumbPath: String? = null,
    val fileSizeBytes: Long = 0L,
    val localVideoUri: String?,
    val localThumbnailUri: String?,
    val captionText: String?,
    val durationSec: Long,
    val language: String,
    val preAssignedVideoId: String? = null,
)
