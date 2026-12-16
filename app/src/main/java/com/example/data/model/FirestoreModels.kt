package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfileDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val photoUrl: String? = null,
    val preferredTheme: String = "dark",
    val accentId: String = "scarlet",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WatchlistDoc(
    @DocumentId val id: String = "",
    val mediaId: String = "",
    val title: String = "",
    val mediaType: String = "movie",
    val posterUrl: String = "",
    val backdropUrl: String? = null,
    val rating: Double = 0.0,
    val releaseYear: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ContinueWatchingDoc(
    @DocumentId val id: String = "",
    val mediaId: String = "",
    val title: String = "",
    val mediaType: String = "movie",
    val posterUrl: String = "",
    val backdropUrl: String? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val seasonNumber: Long? = null,
    val episodeNumber: Long? = null,
    val episodeTitle: String? = null,
    val streamPath: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BackendConfigDoc(
    @DocumentId val id: String = "",
    val configType: String = "backend",
    val proxyBaseUrl: String = "",
    val apiStatus: String = "unconfigured",
    val keyHint: String? = null,
    val lastLatencyMs: Long? = null,
    val lastError: String? = null,
    val updatedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ContentConfigDoc(
    @DocumentId val id: String = "",
    val configType: String = "content",
    val featuredOverrideId: String? = null,
    val featuredOverrideTitle: String? = null,
    val announcementBanner: String? = null,
    val disabledSectionIds: List<String> = emptyList(),
    val hiddenMediaIds: List<String> = emptyList(),
    val updatedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SettingsConfigDoc(
    @DocumentId val id: String = "",
    val configType: String = "settings",
    val defaultThemeMode: String = "dark",
    val defaultAccentId: String = "scarlet",
    val downloadsEnabled: Boolean = true,
    val maintenanceMode: Boolean = false,
    val maintenanceMessage: String? = null,
    val updatedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
