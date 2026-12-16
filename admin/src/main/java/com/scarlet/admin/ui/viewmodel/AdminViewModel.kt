package com.scarlet.admin.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.scarlet.admin.data.AdminRecordDoc
import com.scarlet.admin.data.AdminRepository
import com.scarlet.admin.data.ApiTestResult
import com.scarlet.admin.data.BackendConfigDoc
import com.scarlet.admin.data.ContentConfigDoc
import com.scarlet.admin.data.ErrorLogDoc
import com.scarlet.admin.data.SettingsConfigDoc
import com.scarlet.admin.data.WorkerStatusResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AdminTab(val label: String) {
    API_CONFIG("API Config"),
    CONTENT("Content"),
    APP_CONFIG("App Config"),
    ERRORS("Errors"),
    FIREBASE("Firebase")
}

data class AdminBannerMessage(
    val text: String,
    val isError: Boolean = false
)

data class ApiConfigUiState(
    val proxyBaseUrl: String = "",
    val apiKeyInput: String = "",
    val isTesting: Boolean = false,
    val isSavingKey: Boolean = false,
    val isSyncingStatus: Boolean = false,
    val lastTestResult: ApiTestResult? = null,
    val testedForKey: String = "",
    val testedForProxyUrl: String = "",
    val workerStatus: WorkerStatusResult? = null,
    val workerStatusError: String? = null
)

data class AdminIdentityInfo(
    val uid: String,
    val email: String,
    val displayName: String,
    val projectId: String,
    val firestoreDatabaseId: String
)

class AdminViewModel(
    private val repository: AdminRepository,
    val identity: AdminIdentityInfo
) : ViewModel() {

    private val _selectedTab = MutableStateFlow(AdminTab.API_CONFIG)
    val selectedTab: StateFlow<AdminTab> = _selectedTab.asStateFlow()

    private val _apiUi = MutableStateFlow(ApiConfigUiState())
    val apiUi: StateFlow<ApiConfigUiState> = _apiUi.asStateFlow()

    private val _banner = MutableStateFlow<AdminBannerMessage?>(null)
    val banner: StateFlow<AdminBannerMessage?> = _banner.asStateFlow()

    private val onFirestoreStreamError: (String) -> Unit = { msg ->
        _banner.value = AdminBannerMessage(msg, isError = true)
    }

    val backendConfig: StateFlow<BackendConfigDoc?> = repository.observeBackendConfig(onFirestoreStreamError)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val contentConfig: StateFlow<ContentConfigDoc?> = repository.observeContentConfig(onFirestoreStreamError)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val settingsConfig: StateFlow<SettingsConfigDoc?> = repository.observeSettingsConfig(onFirestoreStreamError)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val admins: StateFlow<List<AdminRecordDoc>> = repository.observeAdmins(onFirestoreStreamError)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val errorLogs: StateFlow<List<ErrorLogDoc>> = repository.observeErrorLogs(onFirestoreStreamError)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _isBusyAction = MutableStateFlow(false)
    val isBusyAction: StateFlow<Boolean> = _isBusyAction.asStateFlow()

    private var proxyInitialized = false

    init {
        viewModelScope.launch {
            backendConfig.collect { cfg ->
                if (cfg != null && !proxyInitialized && cfg.proxyBaseUrl.isNotBlank()) {
                    proxyInitialized = true
                    _apiUi.update { it.copy(proxyBaseUrl = cfg.proxyBaseUrl) }
                    refreshWorkerStatus(cfg.proxyBaseUrl)
                }
            }
        }
    }

    fun selectTab(tab: AdminTab) {
        _selectedTab.value = tab
    }

    fun clearBanner() {
        _banner.value = null
    }

    fun showBanner(text: String, isError: Boolean = false) {
        _banner.value = AdminBannerMessage(text = text, isError = isError)
    }

    fun onProxyBaseUrlChanged(url: String) {
        proxyInitialized = true
        _apiUi.update {
            it.copy(
                proxyBaseUrl = url,
                lastTestResult = if (url.trim() != it.testedForProxyUrl) null else it.lastTestResult
            )
        }
    }

    fun onApiKeyChanged(key: String) {
        _apiUi.update {
            it.copy(
                apiKeyInput = key,
                lastTestResult = if (key.trim() != it.testedForKey) null else it.lastTestResult
            )
        }
    }

    fun refreshWorkerStatus(overrideUrl: String? = null) {
        val targetUrl = (overrideUrl ?: _apiUi.value.proxyBaseUrl).trim()
        if (targetUrl.isBlank()) return
        viewModelScope.launch {
            _apiUi.update { it.copy(isSyncingStatus = true, workerStatusError = null) }
            val result = repository.fetchWorkerStatus(targetUrl)
            result.fold(
                onSuccess = { status ->
                    _apiUi.update {
                        it.copy(
                            isSyncingStatus = false,
                            workerStatus = status,
                            workerStatusError = null
                        )
                    }
                },
                onFailure = { err ->
                    _apiUi.update {
                        it.copy(
                            isSyncingStatus = false,
                            workerStatus = null,
                            workerStatusError = err.localizedMessage ?: "Unable to reach proxy worker."
                        )
                    }
                }
            )
        }
    }

    fun testConnection() {
        val current = _apiUi.value
        val url = current.proxyBaseUrl.trim()
        val key = current.apiKeyInput.trim()
        viewModelScope.launch {
            _apiUi.update { it.copy(isTesting = true, lastTestResult = null) }
            val res = repository.testApiConnection(url, key)
            _apiUi.update {
                it.copy(
                    isTesting = false,
                    lastTestResult = res,
                    testedForKey = if (res.ok) key else "",
                    testedForProxyUrl = if (res.ok) url else ""
                )
            }
            _banner.value = if (res.ok) {
                AdminBannerMessage("Connection verified (${res.latencyMs} ms, ${res.sectionsCount} home sections). Ready to save.")
            } else {
                AdminBannerMessage(res.error ?: "API connection test failed.", isError = true)
            }
        }
    }

    fun saveApiKey() {
        val current = _apiUi.value
        val url = current.proxyBaseUrl.trim()
        val key = current.apiKeyInput.trim()
        viewModelScope.launch {
            _apiUi.update { it.copy(isSavingKey = true) }
            val res = repository.saveApiKeySecurely(url, key)
            res.fold(
                onSuccess = { testInfo ->
                    _apiUi.update {
                        it.copy(
                            isSavingKey = false,
                            apiKeyInput = "",
                            testedForKey = "",
                            testedForProxyUrl = "",
                            lastTestResult = testInfo
                        )
                    }
                    _banner.value = AdminBannerMessage(
                        "API Key validated & stored securely on backend (${testInfo.storageMode ?: "Cloudflare Secret"})."
                    )
                    refreshWorkerStatus(url)
                },
                onFailure = { err ->
                    _apiUi.update { it.copy(isSavingKey = false) }
                    _banner.value = AdminBannerMessage(
                        err.localizedMessage ?: "Failed to save API Key.",
                        isError = true
                    )
                }
            )
        }
    }

    fun resetStoredProxyUrl() {
        viewModelScope.launch {
            _apiUi.update {
                it.copy(
                    proxyBaseUrl = "",
                    workerStatus = null,
                    workerStatusError = null,
                    lastTestResult = null,
                    testedForProxyUrl = ""
                )
            }
            proxyInitialized = true
            repository.clearBackendProxyMetadata().fold(
                onSuccess = {
                    _banner.value = AdminBannerMessage("Cleared invalid proxy URL from Firestore. Enter your Scarlet Proxy Worker URL below.")
                },
                onFailure = { e ->
                    _banner.value = AdminBannerMessage(e.localizedMessage ?: "Failed to clear proxy URL.", isError = true)
                }
            )
        }
    }

    fun saveProxyUrlMetadataOnly() {
        val url = _apiUi.value.proxyBaseUrl.trim().trimEnd('/')
        if (!url.startsWith("https://")) {
            _banner.value = AdminBannerMessage("Proxy URL must start with https://", isError = true)
            return
        }
        viewModelScope.launch {
            _apiUi.update { it.copy(isSyncingStatus = true, workerStatusError = null) }
            val statusResult = repository.fetchWorkerStatus(url)
            statusResult.fold(
                onSuccess = { status ->
                    val currentCfg = backendConfig.value
                    val apiStatus = if (status.configured) "connected" else "unconfigured"
                    val keyHint = status.keyHint ?: currentCfg?.keyHint
                    val persistRes = repository.persistBackendMetadata(
                        proxyBaseUrl = url,
                        apiStatus = apiStatus,
                        keyHint = keyHint,
                        lastLatencyMs = currentCfg?.lastLatencyMs,
                        lastError = null
                    )
                    _apiUi.update {
                        it.copy(
                            isSyncingStatus = false,
                            workerStatus = status,
                            workerStatusError = null
                        )
                    }
                    persistRes.fold(
                        onSuccess = {
                            _banner.value = AdminBannerMessage("Proxy Worker connected & saved ($apiStatus).")
                        },
                        onFailure = { e ->
                            _banner.value = AdminBannerMessage(e.localizedMessage ?: "Failed to save proxy URL.", isError = true)
                        }
                    )
                },
                onFailure = { err ->
                    val msg = err.localizedMessage ?: "Proxy worker check failed."
                    _apiUi.update {
                        it.copy(
                            isSyncingStatus = false,
                            workerStatus = null,
                            workerStatusError = msg
                        )
                    }
                    _banner.value = AdminBannerMessage(msg, isError = true)
                }
            )
        }
    }

    fun saveContentConfig(
        featuredOverrideId: String,
        featuredOverrideTitle: String,
        announcementBanner: String,
        disabledSectionIds: List<String>,
        hiddenMediaIds: List<String>
    ) {
        viewModelScope.launch {
            _isBusyAction.value = true
            val res = repository.saveContentConfig(
                featuredOverrideId = featuredOverrideId,
                featuredOverrideTitle = featuredOverrideTitle,
                announcementBanner = announcementBanner,
                disabledSectionIds = disabledSectionIds,
                hiddenMediaIds = hiddenMediaIds
            )
            _isBusyAction.value = false
            res.fold(
                onSuccess = { _banner.value = AdminBannerMessage("Content configuration published to Main App.") },
                onFailure = { _banner.value = AdminBannerMessage(it.localizedMessage ?: "Failed to update content config.", isError = true) }
            )
        }
    }

    fun saveAppSettings(
        defaultThemeMode: String,
        defaultAccentId: String,
        downloadsEnabled: Boolean,
        maintenanceMode: Boolean,
        maintenanceMessage: String
    ) {
        viewModelScope.launch {
            _isBusyAction.value = true
            val res = repository.saveSettingsConfig(
                defaultThemeMode = defaultThemeMode,
                defaultAccentId = defaultAccentId,
                downloadsEnabled = downloadsEnabled,
                maintenanceMode = maintenanceMode,
                maintenanceMessage = maintenanceMessage
            )
            _isBusyAction.value = false
            res.fold(
                onSuccess = { _banner.value = AdminBannerMessage("App configuration saved.") },
                onFailure = { _banner.value = AdminBannerMessage(it.localizedMessage ?: "Failed to save settings.", isError = true) }
            )
        }
    }

    fun addAdmin(uid: String, email: String, displayName: String) {
        viewModelScope.launch {
            _isBusyAction.value = true
            val res = repository.addAdmin(uid, email, displayName)
            _isBusyAction.value = false
            res.fold(
                onSuccess = { _banner.value = AdminBannerMessage("Administrator added.") },
                onFailure = { _banner.value = AdminBannerMessage(it.localizedMessage ?: "Failed to add administrator.", isError = true) }
            )
        }
    }

    fun toggleErrorResolved(logId: String, resolved: Boolean) {
        viewModelScope.launch {
            repository.resolveErrorLog(logId, resolved).onFailure {
                _banner.value = AdminBannerMessage(it.localizedMessage ?: "Failed to update error log.", isError = true)
            }
        }
    }

    fun deleteErrorLog(logId: String) {
        viewModelScope.launch {
            repository.deleteErrorLog(logId).onFailure {
                _banner.value = AdminBannerMessage(it.localizedMessage ?: "Failed to delete error log.", isError = true)
            }
        }
    }

    class Factory(
        private val repository: AdminRepository,
        private val identity: AdminIdentityInfo
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AdminViewModel(repository, identity) as T
        }
    }
}
