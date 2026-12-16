package com.scarlet.admin.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.MovieFilter
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.scarlet.admin.R
import com.scarlet.admin.data.AdminRecordDoc
import com.scarlet.admin.data.BackendConfigDoc
import com.scarlet.admin.data.ContentConfigDoc
import com.scarlet.admin.data.ErrorLogDoc
import com.scarlet.admin.data.SettingsConfigDoc
import com.scarlet.admin.ui.theme.AdminBackdropContainer
import com.scarlet.admin.ui.theme.AdminGlassCard
import com.scarlet.admin.ui.viewmodel.AdminBannerMessage
import com.scarlet.admin.ui.viewmodel.AdminIdentityInfo
import com.scarlet.admin.ui.viewmodel.AdminTab
import com.scarlet.admin.ui.viewmodel.AdminViewModel
import com.scarlet.admin.ui.viewmodel.ApiConfigUiState
import java.text.SimpleDateFormat
import java.util.Locale

private val HOME_SECTION_OPTIONS = listOf(
    "latest_movies" to "Latest Movies",
    "popular_movies" to "Popular Movies",
    "trending_movies" to "Trending Movies",
    "top_10_movies" to "Top 10 Movies",
    "popular_tv_series" to "Popular TV Series",
    "top_10_tv_series" to "Top 10 TV Series",
    "hindi_movies" to "Hindi Movies",
    "bangla_movies" to "Bangla Movies",
    "english_movies" to "English Movies",
    "upcoming_movies" to "Upcoming Movies"
)

@Composable
fun AdminDashboardScreen(
    viewModel: AdminViewModel,
    onSignOut: () -> Unit
) {
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val backendConfig by viewModel.backendConfig.collectAsStateWithLifecycle()
    val contentConfig by viewModel.contentConfig.collectAsStateWithLifecycle()
    val settingsConfig by viewModel.settingsConfig.collectAsStateWithLifecycle()
    val admins by viewModel.admins.collectAsStateWithLifecycle()
    val errorLogs by viewModel.errorLogs.collectAsStateWithLifecycle()
    val apiUi by viewModel.apiUi.collectAsStateWithLifecycle()
    val banner by viewModel.banner.collectAsStateWithLifecycle()
    val isBusyAction by viewModel.isBusyAction.collectAsStateWithLifecycle()

    val openErrorsCount = remember(errorLogs) { errorLogs.count { !it.resolved } }

    AdminBackdropContainer {
        Scaffold(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                AdminTopHeader(
                    identity = viewModel.identity,
                    apiStatus = backendConfig?.apiStatus ?: "unconfigured",
                    onSignOut = onSignOut
                )
            },
            bottomBar = {
                NavigationBar(
                    containerColor = Color(0xEB120A0E),
                    tonalElevation = 0.dp
                ) {
                    AdminTab.entries.forEach { tab ->
                        val icon = when (tab) {
                            AdminTab.API_CONFIG -> Icons.Filled.Key
                            AdminTab.CONTENT -> Icons.Filled.MovieFilter
                            AdminTab.APP_CONFIG -> Icons.Filled.Settings
                            AdminTab.ERRORS -> Icons.Filled.ErrorOutline
                            AdminTab.FIREBASE -> Icons.Filled.Storage
                        }
                        val labelText = if (tab == AdminTab.ERRORS && openErrorsCount > 0) {
                            "${tab.label} ($openErrorsCount)"
                        } else {
                            tab.label
                        }
                        NavigationBarItem(
                            selected = selectedTab == tab,
                            onClick = { viewModel.selectTab(tab) },
                            icon = { Icon(imageVector = icon, contentDescription = tab.label) },
                            label = {
                                Text(
                                    text = labelText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = Color(0x33E50914),
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            modifier = Modifier.testTag("admin_tab_${tab.name.lowercase()}")
                        )
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 760.dp)
                ) {
                    AnimatedVisibility(visible = banner != null) {
                        banner?.let { msg ->
                            BannerStrip(
                                message = msg,
                                onDismiss = viewModel::clearBanner,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                            )
                        }
                    }

                    when (selectedTab) {
                        AdminTab.API_CONFIG -> ApiConfigTab(
                            apiUi = apiUi,
                            backendConfig = backendConfig,
                            onProxyUrlChange = viewModel::onProxyBaseUrlChanged,
                            onApiKeyChange = viewModel::onApiKeyChanged,
                            onTestConnection = viewModel::testConnection,
                            onSaveApiKey = viewModel::saveApiKey,
                            onSaveProxyUrlOnly = viewModel::saveProxyUrlMetadataOnly,
                            onResetProxyUrl = viewModel::resetStoredProxyUrl,
                            onRefreshStatus = { viewModel.refreshWorkerStatus() },
                            onShowBanner = viewModel::showBanner
                        )
                        AdminTab.CONTENT -> ContentManagementTab(
                            config = contentConfig,
                            isBusy = isBusyAction,
                            onSave = viewModel::saveContentConfig
                        )
                        AdminTab.APP_CONFIG -> AppConfigTab(
                            config = settingsConfig,
                            isBusy = isBusyAction,
                            onSave = viewModel::saveAppSettings
                        )
                        AdminTab.ERRORS -> ErrorMonitoringTab(
                            logs = errorLogs,
                            onToggleResolved = viewModel::toggleErrorResolved,
                            onDelete = viewModel::deleteErrorLog
                        )
                        AdminTab.FIREBASE -> FirebaseAdminsTab(
                            identity = viewModel.identity,
                            admins = admins,
                            isBusy = isBusyAction,
                            onAddAdmin = viewModel::addAdmin
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminTopHeader(
    identity: AdminIdentityInfo,
    apiStatus: String,
    onSignOut: () -> Unit
) {
    AdminGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(18.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_admin_logo),
                contentDescription = stringResource(R.string.app_name),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = identity.email.ifBlank { identity.displayName },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            StatusPill(status = apiStatus)
            Spacer(modifier = Modifier.width(4.dp))
            IconButton(
                onClick = onSignOut,
                modifier = Modifier.testTag("admin_sign_out_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Logout,
                    contentDescription = stringResource(R.string.sign_out),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun StatusPill(status: String) {
    val (bg, fg, label) = when (status.lowercase()) {
        "connected" -> Triple(Color(0x2E22C55E), Color(0xFF4ADE80), "CONNECTED")
        "invalid" -> Triple(Color(0x2EEF4444), Color(0xFFF87171), "INVALID KEY")
        "error" -> Triple(Color(0x2EF59E0B), Color(0xFFFBBF24), "ERROR")
        else -> Triple(Color(0x2E9CA3AF), Color(0xFFD1D5DB), "UNCONFIGURED")
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(1.dp, fg.copy(alpha = 0.45f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun BannerStrip(
    message: AdminBannerMessage,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AdminGlassCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        accentBorder = message.isError
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (message.isError) Icons.Filled.WarningAmber else Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = if (message.isError) MaterialTheme.colorScheme.error else Color(0xFF4ADE80)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = message.text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Dismiss notification",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ApiConfigTab(
    apiUi: ApiConfigUiState,
    backendConfig: BackendConfigDoc?,
    onProxyUrlChange: (String) -> Unit,
    onApiKeyChange: (String) -> Unit,
    onTestConnection: () -> Unit,
    onSaveApiKey: () -> Unit,
    onSaveProxyUrlOnly: () -> Unit,
    onResetProxyUrl: () -> Unit,
    onRefreshStatus: () -> Unit,
    onShowBanner: (String, Boolean) -> Unit
) {
    val context = LocalContext.current
    var keyVisible by remember { mutableStateOf(false) }
    var setupExpanded by remember(backendConfig?.apiStatus) {
        mutableStateOf(backendConfig?.apiStatus != "connected")
    }

    val isTestedAndReady = apiUi.lastTestResult?.ok == true &&
        apiUi.apiKeyInput.trim().isNotEmpty() &&
        apiUi.apiKeyInput.trim() == apiUi.testedForKey &&
        apiUi.proxyBaseUrl.trim() == apiUi.testedForProxyUrl

    val hasInvalidStoredUrl = backendConfig?.apiStatus == "error" ||
        backendConfig?.proxyBaseUrl?.contains("inepulse-edge", ignoreCase = true) == true

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            AdminGlassCard(modifier = Modifier.fillMaxWidth(), accentBorder = true) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (backendConfig?.apiStatus == "connected") {
                                Icons.Filled.CloudDone
                            } else {
                                Icons.Filled.CloudOff
                            },
                            contentDescription = null,
                            tint = if (backendConfig?.apiStatus == "connected") {
                                Color(0xFF4ADE80)
                            } else {
                                MaterialTheme.colorScheme.primary
                            }
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "API Connection Status",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "Main App fetches streams via Cloudflare Worker proxy without holding the secret key.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = onRefreshStatus,
                            enabled = !apiUi.isSyncingStatus && apiUi.proxyBaseUrl.isNotBlank(),
                            modifier = Modifier.testTag("refresh_worker_status_button")
                        ) {
                            if (apiUi.isSyncingStatus) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Filled.Refresh, contentDescription = "Refresh status")
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                    val statusText = when (backendConfig?.apiStatus) {
                        "connected" -> "Connected & Ready"
                        "invalid" -> "Invalid API Key"
                        "error" -> "Connection Error"
                        else -> "Not Configured"
                    }
                    KeyValueRow("Firestore Status", statusText)
                    KeyValueRow("Active Key Hint", backendConfig?.keyHint ?: apiUi.workerStatus?.keyHint ?: "None")
                    KeyValueRow(
                        "Worker Storage",
                        apiUi.workerStatus?.storageMode ?: "Pending worker check"
                    )
                    backendConfig?.lastLatencyMs?.let { ms ->
                        if (ms > 0) KeyValueRow("Last Verified Latency", "$ms ms")
                    }
                    val activeError = apiUi.workerStatusError ?: backendConfig?.lastError
                    if (!activeError.isNullOrBlank()) {
                        Text(
                            text = "Last Error: $activeError",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    if (hasInvalidStoredUrl) {
                        TextButton(
                            onClick = onResetProxyUrl,
                            modifier = Modifier.testTag("reset_proxy_url_button")
                        ) {
                            Text(
                                text = "Clear Saved Invalid URL",
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }

        item {
            AdminGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Secure Backend & API Key Setup",
                            style = MaterialTheme.typography.titleLarge
                        )
                    }

                    OutlinedTextField(
                        value = apiUi.proxyBaseUrl,
                        onValueChange = onProxyUrlChange,
                        label = { Text("Scarlet Proxy Worker URL") },
                        placeholder = { Text("https://scarlet-secure-proxy.your-subdomain.workers.dev") },
                        supportingText = {
                            Text(
                                text = "Enter your Scarlet Proxy Worker URL (not the CinePulse origin edge unless it exposes /admin/* and /proxy/*).",
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        trailingIcon = {
                            if (apiUi.proxyBaseUrl.isNotEmpty()) {
                                IconButton(onClick = { onProxyUrlChange("") }) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Clear Proxy URL"
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("proxy_base_url_input")
                    )

                    OutlinedButton(
                        onClick = onSaveProxyUrlOnly,
                        enabled = !apiUi.isSyncingStatus && apiUi.proxyBaseUrl.trim().startsWith("https://"),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("save_proxy_url_button")
                    ) {
                        Text("Sync & Save Proxy URL")
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                    OutlinedTextField(
                        value = apiUi.apiKeyInput,
                        onValueChange = onApiKeyChange,
                        label = { Text("Upstream Movie API Key (x-api-key)") },
                        placeholder = { Text("Enter your inepulse-edge x-api-key") },
                        singleLine = true,
                        visualTransformation = if (keyVisible) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            IconButton(onClick = { keyVisible = !keyVisible }) {
                                Icon(
                                    imageVector = if (keyVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (keyVisible) "Hide API Key" else "Show API Key"
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("api_key_input")
                    )

                    apiUi.lastTestResult?.let { testRes ->
                        AdminGlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            accentBorder = !testRes.ok
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = if (testRes.ok) {
                                        "Test Passed • HTTP ${testRes.upstreamStatus} • ${testRes.latencyMs} ms"
                                    } else {
                                        "Test Failed • ${testRes.error ?: "Invalid response"}"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (testRes.ok) Color(0xFF4ADE80) else MaterialTheme.colorScheme.error
                                )
                                if (testRes.ok) {
                                    Text(
                                        text = "Verified ${testRes.sectionsCount} home sections (key ${testRes.keyHint.orEmpty()}).",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = onTestConnection,
                            enabled = !apiUi.isTesting &&
                                !apiUi.isSavingKey &&
                                apiUi.proxyBaseUrl.trim().startsWith("https://") &&
                                apiUi.apiKeyInput.isNotBlank(),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.onSurface
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("test_connection_button")
                        ) {
                            if (apiUi.isTesting) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Filled.NetworkCheck, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.test_connection))
                            }
                        }

                        Button(
                            onClick = onSaveApiKey,
                            enabled = !apiUi.isTesting && !apiUi.isSavingKey && isTestedAndReady,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("save_api_key_button")
                        ) {
                            if (apiUi.isSavingKey) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Icon(Icons.Filled.Save, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.save_api_key))
                            }
                        }
                    }

                    if (!isTestedAndReady && apiUi.apiKeyInput.isNotBlank()) {
                        Text(
                            text = "Step 1: Press Test Connection to validate the API key against the upstream API before saving.",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item {
            var useExistingWorkerMode by remember { mutableStateOf(true) }
            AdminGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { setupExpanded = !setupExpanded },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Worker Setup Guide (On Phone)",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Keep x-api-key hidden from Main App using your existing Worker or a new one",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { setupExpanded = !setupExpanded }) {
                            Icon(
                                imageVector = if (setupExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = if (setupExpanded) "Collapse setup guide" else "Expand setup guide"
                            )
                        }
                    }

                    AnimatedVisibility(visible = setupExpanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = useExistingWorkerMode,
                                    onClick = { useExistingWorkerMode = true },
                                    label = { Text("Existing Worker") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = Color(0x44E50914),
                                        selectedLabelColor = Color.White
                                    )
                                )
                                FilterChip(
                                    selected = !useExistingWorkerMode,
                                    onClick = { useExistingWorkerMode = false },
                                    label = { Text("New Separate Worker") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = Color(0x44E50914),
                                        selectedLabelColor = Color.White
                                    )
                                )
                            }

                            if (useExistingWorkerMode) {
                                Text(
                                    text = "Add Scarlet /admin/* and /proxy/* directly into your existing inepulse-edge Worker (no 2nd Worker needed):",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "1. Tap Copy Add-on Code below.\n" +
                                        "2. Open Cloudflare Dashboard → Workers & Pages → your existing Worker → Edit code.\n" +
                                        "3. Change `export default {` to `const cinepulseHandler = {` (keep all existing code intact).\n" +
                                        "4. Paste the copied Add-on code at the VERY BOTTOM and click Deploy.\n" +
                                        "5. In Settings → Variables and Secrets: add Secret `UPSTREAM_API_KEY` = your x-api-key (fastest), or bind KV `SCARLET_SECRETS_KV` + Secret `VAULT_ENCRYPTION_KEY` to edit keys from this app.\n" +
                                        "6. Enter your Worker URL above and tap Sync & Save Proxy URL.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            } else {
                                Text(
                                    text = "Deploy a dedicated Proxy Worker in front of inepulse-edge without editing your existing Worker:",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "1. Tap Copy Worker Code below.\n" +
                                        "2. Open Cloudflare Dashboard → Workers & Pages → Create Worker (e.g. scarlet-secure-proxy), paste the code, and Deploy.\n" +
                                        "3. In Settings → Variables and Secrets: add Secret `UPSTREAM_API_KEY` = your x-api-key (fastest), or bind KV `SCARLET_SECRETS_KV` + Secret `VAULT_ENCRYPTION_KEY`.\n" +
                                        "4. Paste your new `https://scarlet-secure-proxy.<subdomain>.workers.dev` URL above and tap Sync & Save Proxy URL.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = {
                                        val assetName = if (useExistingWorkerMode) {
                                            "scarlet-existing-worker-addon.js"
                                        } else {
                                            "scarlet-proxy-worker.js"
                                        }
                                        runCatching {
                                            val code = context.assets.open(assetName)
                                                .bufferedReader().use { it.readText() }
                                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            clipboard.setPrimaryClip(ClipData.newPlainText("Scarlet Worker Code", code))
                                        }.fold(
                                            onSuccess = {
                                                val msg = if (useExistingWorkerMode) {
                                                    "Add-on code copied! Rename `export default {` to `const cinepulseHandler = {` and paste at the bottom."
                                                } else {
                                                    "Proxy Worker code copied! Paste it into a new Cloudflare Worker."
                                                }
                                                onShowBanner(msg, false)
                                            },
                                            onFailure = { err ->
                                                onShowBanner("Could not copy code: ${err.localizedMessage ?: "error"}", true)
                                            }
                                        )
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("copy_worker_code_button")
                                ) {
                                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (useExistingWorkerMode) "Copy Add-on Code" else "Copy Worker Code",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                OutlinedButton(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(
                                                Intent(Intent.ACTION_VIEW, Uri.parse("https://dash.cloudflare.com"))
                                            )
                                        }
                                    },
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = MaterialTheme.colorScheme.onSurface
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("open_cloudflare_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Cloudflare", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ContentManagementTab(
    config: ContentConfigDoc?,
    isBusy: Boolean,
    onSave: (String, String, String, List<String>, List<String>) -> Unit
) {
    var featuredId by remember { mutableStateOf("") }
    var featuredTitle by remember { mutableStateOf("") }
    var bannerText by remember { mutableStateOf("") }
    var disabledSections by remember { mutableStateOf<List<String>>(emptyList()) }
    var hiddenIds by remember { mutableStateOf<List<String>>(emptyList()) }
    var newHiddenId by remember { mutableStateOf("") }
    var synced by remember { mutableStateOf(false) }

    LaunchedEffect(config) {
        if (config != null && !synced) {
            synced = true
            featuredId = config.featuredOverrideId.orEmpty()
            featuredTitle = config.featuredOverrideTitle.orEmpty()
            bannerText = config.announcementBanner.orEmpty()
            disabledSections = config.disabledSectionIds
            hiddenIds = config.hiddenMediaIds
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            AdminGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Hero & Announcement Overrides", style = MaterialTheme.typography.titleLarge)
                    OutlinedTextField(
                        value = featuredId,
                        onValueChange = { featuredId = it },
                        label = { Text("Featured Hero Media ID (Optional)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("featured_id_input")
                    )
                    OutlinedTextField(
                        value = featuredTitle,
                        onValueChange = { featuredTitle = it },
                        label = { Text("Featured Hero Title Override (Optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = bannerText,
                        onValueChange = { bannerText = it },
                        label = { Text("Home Announcement Banner (Optional)") },
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("announcement_banner_input")
                    )
                }
            }
        }

        item {
            AdminGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Home Section Visibility", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "Toggle which API-backed sections are visible on the Main App Home screen.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    HOME_SECTION_OPTIONS.forEach { (id, title) ->
                        val enabled = id !in disabledSections
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    disabledSections = if (enabled) {
                                        disabledSections + id
                                    } else {
                                        disabledSections - id
                                    }
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = enabled,
                                onCheckedChange = { checked ->
                                    disabledSections = if (checked) {
                                        disabledSections - id
                                    } else {
                                        (disabledSections + id).distinct()
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }

        item {
            AdminGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Hidden Media IDs", style = MaterialTheme.typography.titleLarge)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = newHiddenId,
                            onValueChange = { newHiddenId = it },
                            label = { Text("Media ID to hide") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                val clean = newHiddenId.trim()
                                if (clean.isNotBlank() && clean !in hiddenIds) {
                                    hiddenIds = hiddenIds + clean
                                    newHiddenId = ""
                                }
                            },
                            modifier = Modifier.height(52.dp)
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "Add hidden ID")
                        }
                    }
                    if (hiddenIds.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            hiddenIds.forEach { id ->
                                InputChip(
                                    selected = false,
                                    onClick = { hiddenIds = hiddenIds - id },
                                    label = { Text(id) },
                                    trailingIcon = {
                                        Icon(
                                            Icons.Filled.Close,
                                            contentDescription = "Remove $id",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Button(
                onClick = {
                    onSave(featuredId, featuredTitle, bannerText, disabledSections, hiddenIds)
                },
                enabled = !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_content_config_button")
            ) {
                Icon(Icons.Filled.Save, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Publish Content Rules")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppConfigTab(
    config: SettingsConfigDoc?,
    isBusy: Boolean,
    onSave: (String, String, Boolean, Boolean, String) -> Unit
) {
    var themeMode by remember { mutableStateOf("dark") }
    var accentId by remember { mutableStateOf("scarlet") }
    var downloadsEnabled by remember { mutableStateOf(true) }
    var maintenanceMode by remember { mutableStateOf(false) }
    var maintenanceMessage by remember { mutableStateOf("") }
    var synced by remember { mutableStateOf(false) }

    LaunchedEffect(config) {
        if (config != null && !synced) {
            synced = true
            themeMode = config.defaultThemeMode
            accentId = config.defaultAccentId
            downloadsEnabled = config.downloadsEnabled
            maintenanceMode = config.maintenanceMode
            maintenanceMessage = config.maintenanceMessage.orEmpty()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            AdminGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Default Theme & Accent", style = MaterialTheme.typography.titleLarge)
                    Text("Default Theme Mode", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("dark" to "Dark", "light" to "Light", "system" to "System").forEach { (id, label) ->
                            FilterChip(
                                selected = themeMode == id,
                                onClick = { themeMode = id },
                                label = { Text(label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Color(0x44E50914),
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }

                    Text("Default Accent Palette", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "scarlet" to "Scarlet",
                            "crimson" to "Ruby",
                            "rose" to "Velvet Rose",
                            "amber" to "Amber Gold",
                            "violet" to "Amethyst"
                        ).forEach { (id, label) ->
                            FilterChip(
                                selected = accentId == id,
                                onClick = { accentId = id },
                                label = { Text(label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Color(0x44E50914),
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }
                }
            }
        }

        item {
            AdminGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Platform Controls", style = MaterialTheme.typography.titleLarge)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Enable Authorized Downloads", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                text = "Allows Main App download button when legitimate download URLs exist.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = downloadsEnabled,
                            onCheckedChange = { downloadsEnabled = it }
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Maintenance Mode", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                text = "Displays maintenance notice across the Main App.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = maintenanceMode,
                            onCheckedChange = { maintenanceMode = it }
                        )
                    }

                    OutlinedTextField(
                        value = maintenanceMessage,
                        onValueChange = { maintenanceMessage = it },
                        label = { Text("Maintenance Banner Message") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        item {
            Button(
                onClick = {
                    onSave(themeMode, accentId, downloadsEnabled, maintenanceMode, maintenanceMessage)
                },
                enabled = !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_app_config_button")
            ) {
                Icon(Icons.Filled.Save, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Save App Configuration")
            }
        }
    }
}

@Composable
private fun ErrorMonitoringTab(
    logs: List<ErrorLogDoc>,
    onToggleResolved: (String, Boolean) -> Unit,
    onDelete: (String) -> Unit
) {
    var filter by remember { mutableStateOf("open") }
    val filtered = remember(logs, filter) {
        when (filter) {
            "open" -> logs.filter { !it.resolved }
            "resolved" -> logs.filter { it.resolved }
            else -> logs
        }
    }
    val formatter = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = filter == "open",
                    onClick = { filter = "open" },
                    label = { Text("Open (${logs.count { !it.resolved }})") }
                )
                FilterChip(
                    selected = filter == "resolved",
                    onClick = { filter = "resolved" },
                    label = { Text("Resolved (${logs.count { it.resolved }})") }
                )
                FilterChip(
                    selected = filter == "all",
                    onClick = { filter = "all" },
                    label = { Text("All (${logs.size})") }
                )
            }
        }

        if (filtered.isEmpty()) {
            item {
                AdminGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = Color(0xFF4ADE80),
                            modifier = Modifier.size(36.dp)
                        )
                        Text("No matching error reports", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Proxy, API, and Firestore anomalies reported by clients appear here.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            itemsIndexed(filtered, key = { idx, log -> "err_${log.id}_$idx" }) { _, log ->
                AdminGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    accentBorder = !log.resolved
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${log.source.uppercase()} • HTTP ${log.httpStatus}",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (log.resolved) Color(0xFF4ADE80) else MaterialTheme.colorScheme.error,
                                modifier = Modifier.weight(1f)
                            )
                            log.createdAt?.toDate()?.let { date ->
                                Text(
                                    text = formatter.format(date),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (log.endpoint.isNotBlank()) {
                            Text(
                                text = log.endpoint,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = log.message.ifBlank { "Unknown error" },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = { onToggleResolved(log.id, !log.resolved) }) {
                                Text(if (log.resolved) "Reopen" else "Mark Resolved")
                            }
                            IconButton(onClick = { onDelete(log.id) }) {
                                Icon(
                                    imageVector = Icons.Filled.Delete,
                                    contentDescription = "Delete error log"
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FirebaseAdminsTab(
    identity: AdminIdentityInfo,
    admins: List<AdminRecordDoc>,
    isBusy: Boolean,
    onAddAdmin: (String, String, String) -> Unit
) {
    var uidInput by remember { mutableStateOf("") }
    var emailInput by remember { mutableStateOf("") }
    var nameInput by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            AdminGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Firebase Configuration", style = MaterialTheme.typography.titleLarge)
                    KeyValueRow("Firebase Project ID", identity.projectId)
                    KeyValueRow("Firestore Database ID", identity.firestoreDatabaseId)
                    KeyValueRow("Main App Package", "com.aistudio.scarletstream.vqmrkz")
                    KeyValueRow("Admin App Package", "com.aistudio.scarletstream.admin.vqmrkz")
                    KeyValueRow("Signed-In UID", identity.uid)
                }
            }
        }

        item {
            AdminGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Authorized Administrators (${admins.size})", style = MaterialTheme.typography.titleLarge)
                    admins.forEach { admin ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color(0x33E50914)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AdminPanelSettings,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = admin.displayName.ifBlank { "Administrator" },
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "${admin.email} • ${admin.uid}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            AdminGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Add Administrator", style = MaterialTheme.typography.titleLarge)
                    OutlinedTextField(
                        value = uidInput,
                        onValueChange = { uidInput = it },
                        label = { Text("Firebase Auth UID") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = emailInput,
                        onValueChange = { emailInput = it },
                        label = { Text("Google Email Address") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text("Display Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            onAddAdmin(uidInput, emailInput, nameInput)
                            uidInput = ""
                            emailInput = ""
                            nameInput = ""
                        },
                        enabled = !isBusy && uidInput.isNotBlank() && emailInput.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("add_admin_button")
                    ) {
                        Text("Grant Admin Access")
                    }
                }
            }
        }
    }
}

@Composable
private fun KeyValueRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
