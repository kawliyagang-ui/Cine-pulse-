package com.example.data.repository

import android.net.Uri
import com.example.data.model.ContentConfigDoc
import com.example.data.remote.ApiResponseParser
import com.example.data.remote.ScarletProxyApi
import com.example.domain.model.CategoryChip
import com.example.domain.model.HomeFeed
import com.example.domain.model.MediaDetails
import com.example.domain.model.MediaItem
import com.example.domain.model.MediaType
import kotlinx.coroutines.CancellationException
import org.json.JSONObject

class ProxyNotConfiguredException(message: String) : IllegalStateException(message)

class StreamingRepository(
    private val api: ScarletProxyApi,
    private val parser: ApiResponseParser,
    private val userDataRepository: UserDataRepository
) {

    suspend fun fetchHomeFeed(
        proxyBaseUrl: String,
        contentConfig: ContentConfigDoc?
    ): Result<HomeFeed> {
        val base = proxyBaseUrl.trim().trimEnd('/')
        if (base.isBlank() || (!base.startsWith("https://", ignoreCase = true) && !base.startsWith("http://", ignoreCase = true))) {
            return Result.failure(ProxyNotConfiguredException("Backend proxy URL is not configured yet."))
        }
        val endpoint = "$base/proxy/v1/home?source=all&lang=en"
        return executeGet(endpoint) { body ->
            val rawFeed = parser.parseHomeFeed(body)
            applyAdminContentConfig(rawFeed, contentConfig)
        }
    }

    suspend fun fetchCatalog(
        proxyBaseUrl: String,
        path: String,
        page: Int = 1,
        query: String = "",
        mediaTypeFilter: MediaType? = null,
        hiddenIds: Set<String> = emptySet()
    ): Result<List<MediaItem>> {
        val base = proxyBaseUrl.trim().trimEnd('/')
        if (base.isBlank()) {
            return Result.failure(ProxyNotConfiguredException("Backend proxy URL is not configured yet."))
        }
        val params = buildString {
            append("?path=").append(Uri.encode(path))
            append("&page=").append(page)
            if (query.isNotBlank()) {
                append("&q=").append(Uri.encode(query))
            }
        }
        val endpoint = "$base/proxy/catalog$params"
        return executeGet(endpoint) { body ->
            parser.parseCatalogItems(body)
                .filter { it.id !in hiddenIds && !it.upcoming }
                .let { items ->
                    if (mediaTypeFilter != null) items.filter { it.mediaType == mediaTypeFilter } else items
                }
        }
    }

    suspend fun fetchCategories(proxyBaseUrl: String): Result<List<CategoryChip>> {
        val base = proxyBaseUrl.trim().trimEnd('/')
        if (base.isBlank()) {
            return Result.failure(ProxyNotConfiguredException("Backend proxy URL is not configured yet."))
        }
        val endpoint = "$base/proxy/categories"
        return executeGet(endpoint) { body ->
            parser.parseCategories(body)
        }
    }

    suspend fun searchTitles(
        proxyBaseUrl: String,
        query: String,
        hiddenIds: Set<String> = emptySet()
    ): Result<List<MediaItem>> {
        val base = proxyBaseUrl.trim().trimEnd('/')
        if (base.isBlank()) {
            return Result.failure(ProxyNotConfiguredException("Backend proxy URL is not configured yet."))
        }
        val trimmed = query.trim()
        if (trimmed.isBlank()) return Result.success(emptyList())

        val endpoint = "$base/proxy/catalog?path=/&page=1&q=${Uri.encode(trimmed)}"
        return executeGet(endpoint) { body ->
            parser.parseCatalogItems(body)
                .filter { it.id !in hiddenIds }
        }
    }

    suspend fun fetchMediaDetails(
        proxyBaseUrl: String,
        mediaId: String,
        titleHint: String = ""
    ): Result<MediaDetails> {
        val base = proxyBaseUrl.trim().trimEnd('/')
        if (base.isBlank()) {
            return Result.failure(ProxyNotConfiguredException("Backend proxy URL is not configured yet."))
        }
        val endpoint = "$base/proxy/details?path=${Uri.encode(mediaId)}&title=${Uri.encode(titleHint)}"
        return executeGet(endpoint) { body ->
            parser.parseDetails(body, base, mediaId)
        }
    }

    private suspend fun <T> executeGet(
        fullUrl: String,
        transform: (String) -> T
    ): Result<T> {
        if (!fullUrl.startsWith("https://", ignoreCase = true) && !fullUrl.startsWith("http://", ignoreCase = true)) {
            return Result.failure(ProxyNotConfiguredException("Invalid backend proxy URL."))
        }
        return try {
            val response = api.getRaw(fullUrl)
            val bodyStr = response.body()?.string() ?: response.errorBody()?.string().orEmpty()
            if (!response.isSuccessful) {
                val parsedError = try {
                    JSONObject(bodyStr).optString("error", "")
                } catch (_: Exception) {
                    ""
                }.ifBlank { "Service returned HTTP ${response.code()}" }
                userDataRepository.logClientError(
                    endpoint = fullUrl.substringAfter(".workers.dev", fullUrl),
                    httpStatus = response.code(),
                    message = parsedError
                )
                return Result.failure(IllegalStateException(parsedError))
            }
            Result.success(transform(bodyStr))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val friendlyMsg = when (e) {
                is java.net.UnknownHostException,
                is java.net.ConnectException -> "No internet connection or streaming proxy is unreachable."
                is java.net.SocketTimeoutException -> "Connection timed out. Please try again."
                is javax.net.ssl.SSLException -> "Secure connection failed. Check device date/time or network."
                is org.json.JSONException -> "Streaming service returned invalid data."
                else -> e.message ?: "Network error"
            }
            userDataRepository.logClientError(
                endpoint = fullUrl.substringAfter(".workers.dev", fullUrl),
                httpStatus = 0,
                message = friendlyMsg
            )
            Result.failure(IllegalStateException(friendlyMsg, e))
        }
    }

    private fun applyAdminContentConfig(
        feed: HomeFeed,
        contentConfig: ContentConfigDoc?
    ): HomeFeed {
        if (contentConfig == null) return feed
        val disabled = contentConfig.disabledSectionIds.toSet()
        val hidden = contentConfig.hiddenMediaIds.toSet()

        val filteredSections = feed.sections
            .filter { it.type.id !in disabled }
            .map { sec -> sec.copy(items = sec.items.filter { it.id !in hidden }) }
            .filter { it.items.isNotEmpty() }

        val filteredHero = feed.heroBanners
            .filter { it.id !in hidden }
            .let { list ->
                val overrideId = contentConfig.featuredOverrideId?.takeIf { it.isNotBlank() }
                if (overrideId != null) {
                    val pinned = list.firstOrNull { it.id == overrideId }
                        ?: filteredSections.flatMap { it.items }.firstOrNull { it.id == overrideId }
                    if (pinned != null) listOf(pinned) + list.filter { it.id != overrideId } else list
                } else list
            }

        return feed.copy(
            heroBanners = filteredHero,
            sections = filteredSections
        )
    }
}
