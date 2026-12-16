package com.example.data.repository

import com.example.data.local.ContinueWatchingEntity
import com.example.data.local.ScarletDao
import com.example.data.local.WatchlistEntity
import com.example.data.model.BackendConfigDoc
import com.example.data.model.ContentConfigDoc
import com.example.data.model.ContinueWatchingDoc
import com.example.data.model.SettingsConfigDoc
import com.example.data.model.WatchlistDoc
import com.example.domain.model.MediaItem
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest
import java.util.Date

class UserDataRepository(
    private val db: FirebaseFirestore,
    private val dao: ScarletDao,
    private val deviceId: String
) {

    fun sanitizeDocId(rawId: String): String {
        val cleaned = rawId.replace(Regex("[^a-zA-Z0-9_-]"), "_").trim('_')
        if (cleaned.length in 1..96) return cleaned
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rawId.toByteArray())
            .joinToString("") { "%02x".format(it) }
            .take(32)
        return "item_$digest"
    }

    // ---- Device-Local Watchlist (Zero Login Required) ----

    fun observeWatchlist(): Flow<List<WatchlistDoc>> =
        dao.observeWatchlist().map { entities ->
            entities.map { entity ->
                WatchlistDoc(
                    id = entity.docId,
                    mediaId = entity.mediaId,
                    title = entity.title,
                    mediaType = entity.mediaType,
                    posterUrl = entity.posterUrl,
                    backdropUrl = entity.backdropUrl,
                    rating = entity.rating,
                    releaseYear = entity.releaseYear,
                    createdAt = Timestamp(Date(entity.updatedAtMs)),
                    updatedAt = Timestamp(Date(entity.updatedAtMs))
                )
            }
        }

    suspend fun addToWatchlist(item: MediaItem): Result<Unit> {
        return try {
            val docId = sanitizeDocId(item.id)
            dao.upsertWatchlist(
                WatchlistEntity(
                    docId = docId,
                    mediaId = item.id.take(256),
                    title = item.title.take(200),
                    mediaType = item.mediaType.raw,
                    posterUrl = item.posterUrl.take(1000),
                    backdropUrl = item.backdropUrl?.take(1000),
                    rating = item.rating.coerceIn(0.0, 10.0),
                    releaseYear = item.releaseYear.take(32),
                    updatedAtMs = System.currentTimeMillis()
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun removeFromWatchlist(mediaId: String): Result<Unit> {
        return try {
            dao.deleteWatchlist(sanitizeDocId(mediaId))
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // ---- Device-Local Continue Watching (Zero Login Required) ----

    fun observeContinueWatching(): Flow<List<ContinueWatchingDoc>> =
        dao.observeContinueWatching().map { entities ->
            entities.map { entity ->
                ContinueWatchingDoc(
                    id = entity.docId,
                    mediaId = entity.mediaId,
                    title = entity.title,
                    mediaType = entity.mediaType,
                    posterUrl = entity.posterUrl,
                    backdropUrl = entity.backdropUrl,
                    positionMs = entity.positionMs,
                    durationMs = entity.durationMs,
                    seasonNumber = entity.seasonNumber?.toLong(),
                    episodeNumber = entity.episodeNumber?.toLong(),
                    episodeTitle = entity.episodeTitle,
                    streamPath = entity.streamPath,
                    createdAt = Timestamp(Date(entity.updatedAtMs)),
                    updatedAt = Timestamp(Date(entity.updatedAtMs))
                )
            }
        }

    suspend fun savePlaybackProgress(
        mediaId: String,
        title: String,
        mediaType: String,
        posterUrl: String,
        backdropUrl: String?,
        positionMs: Long,
        durationMs: Long,
        seasonNumber: Int?,
        episodeNumber: Int?,
        episodeTitle: String?,
        streamPath: String?
    ): Result<Unit> {
        return try {
            val docId = sanitizeDocId(mediaId)
            dao.upsertContinueWatching(
                ContinueWatchingEntity(
                    docId = docId,
                    mediaId = mediaId.take(256),
                    title = title.take(200),
                    mediaType = mediaType,
                    posterUrl = posterUrl.take(1000),
                    backdropUrl = backdropUrl?.take(1000),
                    positionMs = positionMs.coerceAtLeast(0L),
                    durationMs = durationMs.coerceAtLeast(0L),
                    seasonNumber = seasonNumber,
                    episodeNumber = episodeNumber,
                    episodeTitle = episodeTitle?.take(200),
                    streamPath = streamPath?.take(500),
                    updatedAtMs = System.currentTimeMillis()
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // ---- Platform Config (Admin-managed, read-only for Main App) ----

    fun observeBackendConfig(): Flow<BackendConfigDoc?> = flow {
        emitAll(
            db.collection("app_config").document("backend")
                .snapshots()
                .map { it.toObject(BackendConfigDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    handleFlowError(error, OperationType.GET, "app_config/backend")
                }
        )
    }

    fun observeContentConfig(): Flow<ContentConfigDoc?> = flow {
        emitAll(
            db.collection("app_config").document("content")
                .snapshots()
                .map { it.toObject(ContentConfigDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    handleFlowError(error, OperationType.GET, "app_config/content")
                }
        )
    }

    fun observeSettingsConfig(): Flow<SettingsConfigDoc?> = flow {
        emitAll(
            db.collection("app_config").document("settings")
                .snapshots()
                .map { it.toObject(SettingsConfigDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    handleFlowError(error, OperationType.GET, "app_config/settings")
                }
        )
    }

    // ---- Error Monitoring Telemetry ----

    suspend fun logClientError(
        endpoint: String,
        httpStatus: Int,
        message: String
    ) {
        val logId = "err_${System.currentTimeMillis()}_${deviceId.take(6)}"
        val path = "error_logs/$logId"
        try {
            val payload = mapOf(
                "userId" to deviceId.take(128),
                "source" to "main_app",
                "endpoint" to endpoint.take(300).ifBlank { "/unknown" },
                "httpStatus" to httpStatus.coerceIn(0, 999),
                "message" to message.take(500).ifBlank { "Unknown client error" },
                "resolved" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("error_logs").document(logId).set(payload).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
        }
    }

    private fun handleFlowError(
        error: Throwable,
        operationType: OperationType,
        path: String
    ): Nothing {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
        throw error
    }
}
