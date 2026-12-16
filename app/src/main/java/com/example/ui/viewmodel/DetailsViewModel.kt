package com.example.ui.viewmodel

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.StreamingRepository
import com.example.data.repository.UserDataRepository
import com.example.domain.model.MediaDetails
import com.example.domain.model.MediaItem
import com.example.domain.model.StreamSource
import com.example.domain.model.UiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch

class DetailsViewModel(
    private val streamingRepository: StreamingRepository,
    private val userDataRepository: UserDataRepository,
    private val mediaId: String,
    private val titleHint: String
) : ViewModel() {

    private val _detailsState = MutableStateFlow<UiState<MediaDetails>>(UiState.Loading)
    val detailsState: StateFlow<UiState<MediaDetails>> = _detailsState.asStateFlow()

    private val _selectedSeasonIndex = MutableStateFlow(0)
    val selectedSeasonIndex: StateFlow<Int> = _selectedSeasonIndex.asStateFlow()

    private val _downloadStatusMessage = MutableStateFlow<String?>(null)
    val downloadStatusMessage: StateFlow<String?> = _downloadStatusMessage.asStateFlow()

    private var activeProxyUrl: String = ""

    init {
        loadDetails()
    }

    fun loadDetails() {
        if (mediaId.isBlank()) {
            _detailsState.value = UiState.Error("Invalid title identifier.")
            return
        }
        viewModelScope.launch {
            _detailsState.value = UiState.Loading
            val backend = try {
                userDataRepository.observeBackendConfig().firstOrNull()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _detailsState.value = UiState.Error(
                    e.localizedMessage ?: "Unable to connect to configuration service. Check your internet connection."
                )
                return@launch
            }
            val proxyUrl = backend?.proxyBaseUrl?.trim().orEmpty()
            activeProxyUrl = proxyUrl
            if (proxyUrl.isBlank()) {
                _detailsState.value = UiState.Error("Backend proxy URL is not configured yet.")
                return@launch
            }
            streamingRepository.fetchMediaDetails(proxyUrl, mediaId, titleHint).fold(
                onSuccess = { _detailsState.value = UiState.Success(it) },
                onFailure = { _detailsState.value = UiState.Error(it.message ?: "Unable to load details") }
            )
        }
    }

    fun selectSeason(index: Int) {
        _selectedSeasonIndex.value = index
    }

    fun toggleWatchlist(details: MediaDetails, currentlyInWatchlist: Boolean) {
        viewModelScope.launch {
            if (currentlyInWatchlist) {
                userDataRepository.removeFromWatchlist(details.id)
            } else {
                userDataRepository.addToWatchlist(
                    MediaItem(
                        id = details.id,
                        title = details.title,
                        mediaType = details.mediaType,
                        posterUrl = details.posterUrl,
                        backdropUrl = details.backdropUrl,
                        overview = details.overview,
                        rating = details.rating,
                        releaseDate = details.releaseDate,
                        releaseYear = details.releaseYear,
                        genres = details.genres,
                        upcoming = details.upcoming
                    )
                )
            }
        }
    }

    fun enqueueAuthorizedDownload(context: Context, title: String, source: StreamSource) {
        val downloadUrl = source.downloadUrl?.trim()?.takeIf {
            it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true)
        } ?: run {
            _downloadStatusMessage.value = "No valid download URL available for this source."
            return
        }
        viewModelScope.launch {
            try {
                val safeName = title.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "scarlet_video" }.take(48)
                val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
                    ?: throw IllegalStateException("Download service unavailable on this device.")
                val request = DownloadManager.Request(Uri.parse(downloadUrl))
                    .setTitle("$title (${source.quality})")
                    .setDescription("Downloading via Scarlet")
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    .setDestinationInExternalFilesDir(
                        context,
                        Environment.DIRECTORY_MOVIES,
                        "${safeName}_${source.quality}.mp4"
                    )

                if (activeProxyUrl.isNotBlank() && downloadUrl.startsWith(activeProxyUrl.trimEnd('/'))) {
                    request.addRequestHeader("X-Scarlet-Client", "scarlet-android-main")
                }

                dm.enqueue(request)
                _downloadStatusMessage.value = "Download queued: $title (${source.quality})"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _downloadStatusMessage.value = e.localizedMessage ?: "Unable to start download"
            }
        }
    }

    fun clearDownloadStatus() {
        _downloadStatusMessage.value = null
    }
}
