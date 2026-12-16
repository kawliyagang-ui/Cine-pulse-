package com.scarlet.admin.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class AdminRecordDoc(
    @DocumentId val id: String = "",
    val uid: String = "",
    val email: String = "",
    val displayName: String = "",
    val active: Boolean = true,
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

@Keep
@IgnoreExtraProperties
data class ErrorLogDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val source: String = "main_app",
    val endpoint: String = "",
    val httpStatus: Long = 0L,
    val message: String = "",
    val resolved: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class ApiTestResult(
    val ok: Boolean,
    val upstreamStatus: Int,
    val latencyMs: Long,
    val sectionsCount: Int,
    val keyHint: String?,
    val storageMode: String? = null,
    val error: String? = null
)

data class WorkerStatusResult(
    val ok: Boolean,
    val configured: Boolean,
    val storageMode: String,
    val keyHint: String?,
    val error: String? = null
)
