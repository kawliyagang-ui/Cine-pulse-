package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.BackendConfigDoc
import com.example.data.model.ContentConfigDoc
import com.example.data.model.ContinueWatchingDoc
import com.example.data.model.SettingsConfigDoc
import com.example.data.model.WatchlistDoc
import com.example.data.repository.ProxyNotConfiguredException
import com.example.data.repository.StreamingRepository
import com.example.data.repository.UserDataRepository
import com.example.di.ThemePreferencesStore
import com.example.domain.model.CategoryChip
import com.example.domain.model.HomeFeed
import com.example.domain.model.MediaItem
import com.example.domain.model.MediaType
import com.example.domain.model.UiState
import com.example.ui.theme.AccentOption
import com.example.ui.theme.ThemeModeOption
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(
    private val userDataRepository: UserDataRepository,
    private val streamingRepository: StreamingRepository,
    private val themeStore: ThemePreferencesStore
) : ViewModel() {

    val viewerName: StateFlow<String> = themeStore.viewerNameFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), "Scarlet Cinema")

    val watchlist: StateFlow<List<WatchlistDoc>> = userDataRepository.observeWatchlist()
        .catch { handleStreamError("watchlist", it); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val continueWatching: StateFlow<List<ContinueWatchingDoc>> = userDataRepository.observeContinueWatching()
        .catch { handleStreamError("continueWatching", it); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val backendConfig: StateFlow<BackendConfigDoc?> = userDataRepository.observeBackendConfig()
        .catch { handleStreamError("backendConfig", it); emit(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val contentConfig: StateFlow<ContentConfigDoc?> = userDataRepository.observeContentConfig()
        .catch { handleStreamError("contentConfig", it); emit(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val settingsConfig: StateFlow<SettingsConfigDoc?> = userDataRepository.observeSettingsConfig()
        .catch { handleStreamError("settingsConfig", it); emit(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val themeMode: StateFlow<ThemeModeOption> = combine(
        themeStore.themeModeFlow,
        settingsConfig
    ) { local, remoteSettings ->
        val raw = local ?: remoteSettings?.defaultThemeMode ?: "dark"
        ThemeModeOption.fromId(raw)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), ThemeModeOption.DARK)

    val accentOption: StateFlow<AccentOption> = combine(
        themeStore.accentIdFlow,
        settingsConfig
    ) { local, remoteSettings ->
        val raw = local ?: remoteSettings?.defaultAccentId ?: "scarlet"
        AccentOption.fromId(raw)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), AccentOption.SCARLET)

    private val _homeState = MutableStateFlow<UiState<HomeFeed>>(UiState.Loading)
    val homeState: StateFlow<UiState<HomeFeed>> = _homeState.asStateFlow()

    private val _moviesState = MutableStateFlow<UiState<List<MediaItem>>>(UiState.Loading)
    val moviesState: StateFlow<UiState<List<MediaItem>>> = _moviesState.asStateFlow()

    private val _tvShowsState = MutableStateFlow<UiState<List<MediaItem>>>(UiState.Loading)
    val tvShowsState: StateFlow<UiState<List<MediaItem>>> = _tvShowsState.asStateFlow()

    private val _categoriesState = MutableStateFlow<List<CategoryChip>>(emptyList())
    val categoriesState: StateFlow<List<CategoryChip>> = _categoriesState.asStateFlow()

    private val _selectedCategoryPath = MutableStateFlow("/")
    val selectedCategoryPath: StateFlow<String> = _selectedCategoryPath.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchState = MutableStateFlow<UiState<List<MediaItem>>>(UiState.Success(emptyList()))
    val searchState: StateFlow<UiState<List<MediaItem>>> = _searchState.asStateFlow()

    private var searchJob: Job? = null
    private var lastLoadedProxyUrl: String? = null

    init {
        viewModelScope.launch {
            combine(backendConfig, contentConfig) { backend, content ->
                backend to content
            }.collect { (backend, content) ->
                val proxyUrl = backend?.proxyBaseUrl?.trim().orEmpty()
                if (proxyUrl.isBlank()) {
                    _homeState.value = UiState.Error(
                        message = "Backend proxy is not configured yet. Set up the Cloudflare Worker URL in Scarlet Admin.",
                        code = "PROXY_UNCONFIGURED"
                    )
                    _moviesState.value = UiState.Error("Backend proxy not configured.", "PROXY_UNCONFIGURED")
                    _tvShowsState.value = UiState.Error("Backend proxy not configured.", "PROXY_UNCONFIGURED")
                } else if (proxyUrl != lastLoadedProxyUrl || _homeState.value !is UiState.Success) {
                    lastLoadedProxyUrl = proxyUrl
                    refreshHome(proxyUrl, content)
                    loadCatalogs(proxyUrl, content)
                }
            }
        }
    }

    fun refreshAll() {
        val proxyUrl = backendConfig.value?.proxyBaseUrl?.trim().orEmpty()
        val content = contentConfig.value
        if (proxyUrl.isBlank()) {
            _homeState.value = UiState.Error(
                message = "Backend proxy is not configured yet.",
                code = "PROXY_UNCONFIGURED"
            )
            return
        }
        viewModelScope.launch {
            refreshHome(proxyUrl, content)
            loadCatalogs(proxyUrl, content)
        }
    }

    private suspend fun refreshHome(proxyUrl: String, content: ContentConfigDoc?) {
        _homeState.value = UiState.Loading
        val result = streamingRepository.fetchHomeFeed(proxyUrl, content)
        result.fold(
            onSuccess = { feed ->
                _homeState.value = UiState.Success(feed)
                if (feed.categories.isNotEmpty()) {
                    _categoriesState.value = feed.categories
                }
            },
            onFailure = { err ->
                val code = if (err is ProxyNotConfiguredException) "PROXY_UNCONFIGURED" else "API_ERROR"
                _homeState.value = UiState.Error(err.message ?: "Unable to load Home feed.", code)
            }
        )
    }

    private suspend fun loadCatalogs(proxyUrl: String, content: ContentConfigDoc?) {
        val hidden = content?.hiddenMediaIds?.toSet().orEmpty()
        if (_categoriesState.value.isEmpty()) {
            streamingRepository.fetchCategories(proxyUrl).onSuccess { cats ->
                if (cats.isNotEmpty()) _categoriesState.value = cats
            }
        }

        _moviesState.value = UiState.Loading
        val path = _selectedCategoryPath.value.ifBlank { "/" }
        streamingRepository.fetchCatalog(
            proxyBaseUrl = proxyUrl,
            path = path,
            page = 1,
            mediaTypeFilter = MediaType.MOVIE,
            hiddenIds = hidden
        ).fold(
            onSuccess = { _moviesState.value = UiState.Success(it) },
            onFailure = { _moviesState.value = UiState.Error(it.message ?: "Failed to load movies") }
        )

        _tvShowsState.value = UiState.Loading
        streamingRepository.fetchCatalog(
            proxyBaseUrl = proxyUrl,
            path = "/series",
            page = 1,
            mediaTypeFilter = MediaType.TV,
            hiddenIds = hidden
        ).fold(
            onSuccess = { items ->
                if (items.isNotEmpty()) {
                    _tvShowsState.value = UiState.Success(items)
                } else {
                    val homeTv = (_homeState.value as? UiState.Success)?.data?.sections
                        ?.flatMap { it.items }
                        ?.filter { it.mediaType == MediaType.TV }
                        .orEmpty()
                    _tvShowsState.value = UiState.Success(homeTv)
                }
            },
            onFailure = { err ->
                val homeTv = (_homeState.value as? UiState.Success)?.data?.sections
                    ?.flatMap { it.items }
                    ?.filter { it.mediaType == MediaType.TV }
                    .orEmpty()
                if (homeTv.isNotEmpty()) {
                    _tvShowsState.value = UiState.Success(homeTv)
                } else {
                    _tvShowsState.value = UiState.Error(err.message ?: "Failed to load TV shows")
                }
            }
        )
    }

    fun selectCategory(categoryPath: String) {
        _selectedCategoryPath.value = categoryPath
        val proxyUrl = backendConfig.value?.proxyBaseUrl?.trim().orEmpty()
        if (proxyUrl.isBlank()) return
        val hidden = contentConfig.value?.hiddenMediaIds?.toSet().orEmpty()
        viewModelScope.launch {
            _moviesState.value = UiState.Loading
            streamingRepository.fetchCatalog(
                proxyBaseUrl = proxyUrl,
                path = categoryPath,
                page = 1,
                hiddenIds = hidden
            ).fold(
                onSuccess = { _moviesState.value = UiState.Success(it) },
                onFailure = { _moviesState.value = UiState.Error(it.message ?: "Failed to filter category") }
            )
        }
    }

    fun onSearchQueryChanged(newQuery: String) {
        _searchQuery.value = newQuery
        searchJob?.cancel()
        if (newQuery.isBlank()) {
            _searchState.value = UiState.Success(emptyList())
            return
        }
        val proxyUrl = backendConfig.value?.proxyBaseUrl?.trim().orEmpty()
        if (proxyUrl.isBlank()) {
            _searchState.value = UiState.Error("Backend proxy is not configured yet.")
            return
        }
        val hidden = contentConfig.value?.hiddenMediaIds?.toSet().orEmpty()
        searchJob = viewModelScope.launch {
            delay(350L)
            _searchState.value = UiState.Loading
            streamingRepository.searchTitles(proxyUrl, newQuery, hidden).fold(
                onSuccess = { _searchState.value = UiState.Success(it) },
                onFailure = { _searchState.value = UiState.Error(it.message ?: "Search failed") }
            )
        }
    }

    fun toggleWatchlist(item: MediaItem) {
        val inList = watchlist.value.any { it.mediaId == item.id }
        viewModelScope.launch {
            if (inList) {
                userDataRepository.removeFromWatchlist(item.id)
            } else {
                userDataRepository.addToWatchlist(item)
            }
        }
    }

    fun removeWatchlistByMediaId(mediaId: String) {
        viewModelScope.launch {
            userDataRepository.removeFromWatchlist(mediaId)
        }
    }

    fun updateThemeAndAccent(themeMode: ThemeModeOption, accent: AccentOption) {
        viewModelScope.launch {
            themeStore.savePreferences(themeMode.id, accent.id)
        }
    }

    private fun handleStreamError(tag: String, error: Throwable) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        Log.w("MainViewModel", "Error observing $tag", firestoreError ?: error)
    }
}
