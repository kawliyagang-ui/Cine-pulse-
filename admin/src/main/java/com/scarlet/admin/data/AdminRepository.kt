package com.scarlet.admin.data

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.logging.HttpLoggingInterceptor
import org.json.JSONArray
import org.json.JSONObject
import retrofit2.Retrofit
import java.util.concurrent.TimeUnit

class AdminRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {

    private val okHttp = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .addInterceptor(
            HttpLoggingInterceptor().apply {
                redactHeader("Authorization")
                redactHeader("x-api-key")
                level = HttpLoggingInterceptor.Level.NONE
            }
        )
        .build()

    private val proxyApi: AdminProxyApi = Retrofit.Builder()
        .baseUrl("https://localhost/")
        .client(okHttp)
        .build()
        .create(AdminProxyApi::class.java)

    private fun requireUid(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Administrator must sign in with Google.")
    }

    private suspend fun getBearerToken(): String {
        val user = auth.currentUser ?: throw IllegalStateException("Not signed in.")
        val token = user.getIdToken(false).await().token
            ?: throw IllegalStateException("Unable to acquire Firebase ID token.")
        return "Bearer $token"
    }

    suspend fun verifyOrBootstrapAdmin(
        uid: String,
        email: String?,
        displayName: String?
    ): Result<Boolean> {
        if (uid.isBlank()) {
            return Result.failure(IllegalArgumentException("Missing authenticated user UID."))
        }
        return try {
            val docRef = db.collection("admins").document(uid)
            val snap = docRef.get().await()
            if (snap.exists()) {
                val active = snap.getBoolean("active") == true
                return Result.success(active)
            }
            // Bootstrapped primary admin email check
            val user = auth.currentUser
            val resolvedEmail = (email ?: user?.email)?.trim()
            if (user != null && user.isEmailVerified && resolvedEmail.equals("patsatbro@gmail.com", ignoreCase = true)) {
                val payload = mapOf(
                    "uid" to uid,
                    "email" to (resolvedEmail ?: "patsatbro@gmail.com"),
                    "displayName" to (displayName?.takeIf { it.isNotBlank() } ?: "Platform Admin").take(100),
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
                return Result.success(true)
            }
            if (user != null && !user.isEmailVerified) {
                return Result.failure(IllegalStateException("Google account email is not verified."))
            }
            Result.success(false)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logStructuredError(e, "get", "admins/$uid")
            val message = when ((e as? FirebaseFirestoreException)?.code) {
                FirebaseFirestoreException.Code.UNAVAILABLE ->
                    "Unable to reach Firebase Firestore. Check your internet connection and retry."
                FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                    "Permission denied verifying administrator record in Firestore."
                else -> e.localizedMessage ?: "Unable to verify administrator role."
            }
            Result.failure(IllegalStateException(message, e))
        }
    }

    fun observeAdmins(onError: (String) -> Unit = {}): Flow<List<AdminRecordDoc>> =
        db.collection("admins")
            .snapshots()
            .map { it.toObjects(AdminRecordDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { handleFlow("admins", it, onError) }

    fun observeBackendConfig(onError: (String) -> Unit = {}): Flow<BackendConfigDoc?> =
        db.collection("app_config").document("backend")
            .snapshots()
            .map { it.toObject(BackendConfigDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { handleFlow("app_config/backend", it, onError) }

    fun observeContentConfig(onError: (String) -> Unit = {}): Flow<ContentConfigDoc?> =
        db.collection("app_config").document("content")
            .snapshots()
            .map { it.toObject(ContentConfigDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { handleFlow("app_config/content", it, onError) }

    fun observeSettingsConfig(onError: (String) -> Unit = {}): Flow<SettingsConfigDoc?> =
        db.collection("app_config").document("settings")
            .snapshots()
            .map { it.toObject(SettingsConfigDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { handleFlow("app_config/settings", it, onError) }

    fun observeErrorLogs(onError: (String) -> Unit = {}): Flow<List<ErrorLogDoc>> =
        db.collection("error_logs")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .snapshots()
            .map { it.toObjects(ErrorLogDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { handleFlow("error_logs", it, onError) }

    // ---- Cloudflare Worker Proxy API Management ----

    private fun validateProxyWorkerUrl(base: String): String? {
        if (!base.startsWith("https://")) {
            return "Proxy Base URL must start with https://"
        }
        return null
    }

    private fun nonProxyResponseMessage(
        base: String,
        httpCode: Int,
        hasCinePulseHeader: Boolean,
        body: String,
        jsonError: String?
    ): String {
        if (!jsonError.isNullOrBlank()) return jsonError
        val looksLikeCinePulseOrigin = hasCinePulseHeader ||
            base.contains("inepulse-edge", ignoreCase = true) ||
            body.contains("CinePulse", ignoreCase = true) ||
            body.trimStart().startsWith("<")
        return if (looksLikeCinePulseOrigin) {
            "This Worker does not have Scarlet /admin/* routes yet (/admin/status returned HTML). Add the Scarlet Add-on code below to your existing Worker (or deploy a separate Proxy Worker), then retry."
        } else {
            "URL did not respond as a Scarlet Proxy Worker (HTTP $httpCode). Add the Scarlet Add-on code to your Worker and retry."
        }
    }

    suspend fun fetchWorkerStatus(proxyBaseUrl: String): Result<WorkerStatusResult> {
        val base = proxyBaseUrl.trim().trimEnd('/')
        if (base.isBlank()) return Result.failure(IllegalArgumentException("Enter Proxy Base URL first."))
        validateProxyWorkerUrl(base)?.let { return Result.failure(IllegalArgumentException(it)) }
        return try {
            val resp = proxyApi.getStatus("$base/admin/status", getBearerToken())
            val body = resp.body()?.string() ?: resp.errorBody()?.string().orEmpty()
            val json = runCatching { JSONObject(body) }.getOrNull()
            if (!resp.isSuccessful || json == null || !json.has("configured") || !json.has("storageMode")) {
                val msg = nonProxyResponseMessage(
                    base = base,
                    httpCode = resp.code(),
                    hasCinePulseHeader = resp.headers()["X-CinePulse-Edge"] != null,
                    body = body,
                    jsonError = json?.optString("error")?.ifBlank { null }
                )
                return Result.failure(IllegalStateException(msg))
            }
            Result.success(
                WorkerStatusResult(
                    ok = json.optBoolean("ok", false),
                    configured = json.optBoolean("configured", false),
                    storageMode = json.optString("storageMode", "unknown"),
                    keyHint = json.optString("keyHint", "").ifBlank { null }
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun testApiConnection(proxyBaseUrl: String, apiKey: String): ApiTestResult {
        val base = proxyBaseUrl.trim().trimEnd('/')
        validateProxyWorkerUrl(base)?.let { err ->
            return ApiTestResult(
                ok = false,
                upstreamStatus = 0,
                latencyMs = 0L,
                sectionsCount = 0,
                keyHint = null,
                error = err
            )
        }
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            return ApiTestResult(
                ok = false,
                upstreamStatus = 0,
                latencyMs = 0L,
                sectionsCount = 0,
                keyHint = null,
                error = "Enter an API key to test."
            )
        }

        return try {
            val payload = JSONObject().put("apiKey", cleanKey).toString()
                .toRequestBody("application/json; charset=utf-8".toMediaType())
            val resp = proxyApi.postTestConnection("$base/admin/test-connection", getBearerToken(), payload)
            val bodyStr = resp.body()?.string() ?: resp.errorBody()?.string().orEmpty()
            val json = runCatching { JSONObject(bodyStr) }.getOrNull()
            val isProxyJson = json != null && (json.has("upstreamStatus") || json.has("ok"))
            val ok = resp.isSuccessful && isProxyJson && json.optBoolean("ok", false)
            ApiTestResult(
                ok = ok,
                upstreamStatus = json?.optInt("upstreamStatus", resp.code()) ?: resp.code(),
                latencyMs = json?.optLong("latencyMs", 0L) ?: 0L,
                sectionsCount = json?.optInt("sectionsCount", 0) ?: 0,
                keyHint = json?.optString("keyHint", "")?.ifBlank { null },
                error = if (ok) null else nonProxyResponseMessage(
                    base = base,
                    httpCode = resp.code(),
                    hasCinePulseHeader = resp.headers()["X-CinePulse-Edge"] != null,
                    body = bodyStr,
                    jsonError = json?.optString("error")?.ifBlank { null }
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ApiTestResult(
                ok = false,
                upstreamStatus = 0,
                latencyMs = 0L,
                sectionsCount = 0,
                keyHint = null,
                error = "Cannot reach proxy worker: ${e.localizedMessage ?: "Network error"}"
            )
        }
    }

    suspend fun saveApiKeySecurely(proxyBaseUrl: String, apiKey: String): Result<ApiTestResult> {
        val base = proxyBaseUrl.trim().trimEnd('/')
        validateProxyWorkerUrl(base)?.let { return Result.failure(IllegalArgumentException(it)) }
        val cleanKey = apiKey.trim()
        if (cleanKey.length < 8) {
            return Result.failure(IllegalArgumentException("API key is too short."))
        }

        return try {
            val payload = JSONObject().put("apiKey", cleanKey).toString()
                .toRequestBody("application/json; charset=utf-8".toMediaType())
            val resp = proxyApi.putApiKey("$base/admin/api-key", getBearerToken(), payload)
            val bodyStr = resp.body()?.string() ?: resp.errorBody()?.string().orEmpty()
            val json = runCatching { JSONObject(bodyStr) }.getOrNull()
            val ok = resp.isSuccessful && json != null && json.optBoolean("ok", false)

            if (!ok) {
                val errMsg = nonProxyResponseMessage(
                    base = base,
                    httpCode = resp.code(),
                    hasCinePulseHeader = resp.headers()["X-CinePulse-Edge"] != null,
                    body = bodyStr,
                    jsonError = json?.optString("error")?.ifBlank { null }
                )
                return Result.failure(IllegalStateException(errMsg))
            }

            val hint = json.optString("keyHint", "").ifBlank { null }
            val latency = json.optLong("latencyMs", 0L)
            val sections = json.optInt("sectionsCount", 0)
            val storageMode = json.optString("storageMode", "cloudflare-worker-secret")

            // Persist ONLY non-secret status metadata to Firestore (NEVER the raw API key)
            persistBackendMetadata(
                proxyBaseUrl = base,
                apiStatus = "connected",
                keyHint = hint,
                lastLatencyMs = latency,
                lastError = null
            )

            Result.success(
                ApiTestResult(
                    ok = true,
                    upstreamStatus = 200,
                    latencyMs = latency,
                    sectionsCount = sections,
                    keyHint = hint,
                    storageMode = storageMode
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun clearBackendProxyMetadata(): Result<Unit> {
        val path = "app_config/backend"
        return try {
            val uid = requireUid()
            val ref = db.collection("app_config").document("backend")
            if (!ref.get().await().exists()) {
                return Result.success(Unit)
            }
            ref.update(
                mapOf(
                    "proxyBaseUrl" to "",
                    "apiStatus" to "unconfigured",
                    "keyHint" to FieldValue.delete(),
                    "lastLatencyMs" to FieldValue.delete(),
                    "lastError" to FieldValue.delete(),
                    "updatedBy" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logStructuredError(e, "write", path)
            Result.failure(e)
        }
    }

    suspend fun persistBackendMetadata(
        proxyBaseUrl: String,
        apiStatus: String,
        keyHint: String?,
        lastLatencyMs: Long?,
        lastError: String?
    ): Result<Unit> {
        val path = "app_config/backend"
        return try {
            val uid = requireUid()
            val ref = db.collection("app_config").document("backend")
            val exists = ref.get().await().exists()
            val baseMap = mutableMapOf<String, Any?>(
                "proxyBaseUrl" to proxyBaseUrl.trim().trimEnd('/').take(500),
                "apiStatus" to apiStatus,
                "keyHint" to keyHint?.take(16),
                "lastLatencyMs" to lastLatencyMs?.coerceAtLeast(0L),
                "lastError" to lastError?.take(500),
                "updatedBy" to uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (exists) {
                val updateMap = mutableMapOf<String, Any>(
                    "proxyBaseUrl" to proxyBaseUrl.trim().trimEnd('/').take(500),
                    "apiStatus" to apiStatus,
                    "updatedBy" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                keyHint?.take(16)?.let { updateMap["keyHint"] = it }
                lastLatencyMs?.coerceAtLeast(0L)?.let { updateMap["lastLatencyMs"] = it }
                val cleanErr = lastError?.trim()?.take(500)?.takeIf { it.isNotBlank() }
                updateMap["lastError"] = cleanErr ?: FieldValue.delete()
                ref.update(updateMap).await()
            } else {
                baseMap["configType"] = "backend"
                baseMap["createdAt"] = FieldValue.serverTimestamp()
                ref.set(baseMap.filterValues { it != null }).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logStructuredError(e, "write", path)
            Result.failure(e)
        }
    }

    suspend fun saveContentConfig(
        featuredOverrideId: String,
        featuredOverrideTitle: String,
        announcementBanner: String,
        disabledSectionIds: List<String>,
        hiddenMediaIds: List<String>
    ): Result<Unit> {
        val path = "app_config/content"
        return try {
            val uid = requireUid()
            val ref = db.collection("app_config").document("content")
            val exists = ref.get().await().exists()
            val map = mutableMapOf<String, Any?>(
                "featuredOverrideId" to featuredOverrideId.trim().take(256),
                "featuredOverrideTitle" to featuredOverrideTitle.trim().take(200),
                "announcementBanner" to announcementBanner.trim().take(300),
                "disabledSectionIds" to disabledSectionIds.take(20),
                "hiddenMediaIds" to hiddenMediaIds.take(100),
                "updatedBy" to uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (exists) {
                ref.update(map.filterValues { it != null }).await()
            } else {
                map["configType"] = "content"
                map["createdAt"] = FieldValue.serverTimestamp()
                ref.set(map.filterValues { it != null }).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logStructuredError(e, "write", path)
            Result.failure(e)
        }
    }

    suspend fun saveSettingsConfig(
        defaultThemeMode: String,
        defaultAccentId: String,
        downloadsEnabled: Boolean,
        maintenanceMode: Boolean,
        maintenanceMessage: String
    ): Result<Unit> {
        val path = "app_config/settings"
        return try {
            val uid = requireUid()
            val ref = db.collection("app_config").document("settings")
            val exists = ref.get().await().exists()
            val map = mutableMapOf<String, Any?>(
                "defaultThemeMode" to defaultThemeMode,
                "defaultAccentId" to defaultAccentId,
                "downloadsEnabled" to downloadsEnabled,
                "maintenanceMode" to maintenanceMode,
                "maintenanceMessage" to maintenanceMessage.trim().take(300),
                "updatedBy" to uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (exists) {
                ref.update(map.filterValues { it != null }).await()
            } else {
                map["configType"] = "settings"
                map["createdAt"] = FieldValue.serverTimestamp()
                ref.set(map.filterValues { it != null }).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logStructuredError(e, "write", path)
            Result.failure(e)
        }
    }

    suspend fun addAdmin(uidToAdd: String, email: String, displayName: String): Result<Unit> {
        val cleanUid = uidToAdd.trim()
        val path = "admins/$cleanUid"
        return try {
            requireUid()
            require(cleanUid.matches(Regex("^[a-zA-Z0-9_-]{1,128}$"))) {
                "Invalid Firebase UID format."
            }
            val payload = mapOf(
                "uid" to cleanUid,
                "email" to email.trim().take(200),
                "displayName" to displayName.trim().ifBlank { "Administrator" }.take(100),
                "active" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("admins").document(cleanUid).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logStructuredError(e, "create", path)
            Result.failure(e)
        }
    }

    suspend fun resolveErrorLog(logId: String, resolved: Boolean): Result<Unit> {
        val path = "error_logs/$logId"
        return try {
            requireUid()
            db.collection("error_logs").document(logId)
                .update(
                    mapOf(
                        "resolved" to resolved,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logStructuredError(e, "update", path)
            Result.failure(e)
        }
    }

    suspend fun deleteErrorLog(logId: String): Result<Unit> {
        val path = "error_logs/$logId"
        return try {
            requireUid()
            db.collection("error_logs").document(logId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logStructuredError(e, "delete", path)
            Result.failure(e)
        }
    }

    private fun handleFlow(path: String, error: Throwable, onError: (String) -> Unit) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val actual = firestoreError ?: error
        logStructuredError(actual, "list", path)
        onError("Firestore ($path): ${actual.localizedMessage ?: "Read failed"}")
    }

    private fun logStructuredError(exception: Throwable, op: String, path: String) {
        val user = auth.currentUser
        val json = JSONObject().apply {
            put("error", exception.message ?: exception.toString())
            put("operationType", op)
            put("path", path)
            put("authInfo", JSONObject().apply {
                put("userId", user?.uid)
                put("email", user?.email)
                put("emailVerified", user?.isEmailVerified)
                put("providerInfo", JSONArray())
            })
        }
        Log.e("FirestoreError", "Firestore Error: $json")
    }
}
