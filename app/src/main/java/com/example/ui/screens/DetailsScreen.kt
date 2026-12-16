package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.ContinueWatchingDoc
import com.example.domain.model.EpisodeItem
import com.example.domain.model.MediaDetails
import com.example.domain.model.MediaItem
import com.example.domain.model.StreamSource
import com.example.domain.model.SubtitleTrack
import com.example.domain.model.UiState
import com.example.ui.components.GlassCard
import com.example.ui.components.LuxuryBackdropContainer
import com.example.ui.viewmodel.DetailsViewModel
import java.util.Locale

data class PlaybackRequest(
    val mediaId: String,
    val title: String,
    val mediaType: String,
    val posterUrl: String,
    val backdropUrl: String?,
    val initialSourceIndex: Int,
    val sources: List<StreamSource>,
    val subtitles: List<SubtitleTrack>,
    val resumePositionMs: Long,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val episodeTitle: String? = null
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DetailsScreen(
    viewModel: DetailsViewModel,
    isInWatchlist: Boolean,
    resumeRecord: ContinueWatchingDoc?,
    downloadsEnabled: Boolean,
    onBack: () -> Unit,
    onPlay: (PlaybackRequest) -> Unit,
    onOpenSimilar: (MediaItem) -> Unit
) {
    val state by viewModel.detailsState.collectAsStateWithLifecycle()
    val selectedSeasonIdx by viewModel.selectedSeasonIndex.collectAsStateWithLifecycle()
    val downloadMsg by viewModel.downloadStatusMessage.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(downloadMsg) {
        if (!downloadMsg.isNullOrBlank()) {
            Toast.makeText(context, downloadMsg, Toast.LENGTH_SHORT).show()
            viewModel.clearDownloadStatus()
        }
    }

    LuxuryBackdropContainer {
        when (val current = state) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }

            is UiState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .safeDrawingPadding()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    GlassCard(elevated = true, accentBorder = true) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = current.message,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(onClick = onBack) { Text("Back") }
                                Button(onClick = { viewModel.loadDetails() }) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.retry))
                                }
                            }
                        }
                    }
                }
            }

            is UiState.Success -> {
                val details = current.data
                var selectedSourceIdx by remember(details.id) { mutableIntStateOf(0) }
                val activeSeason = details.seasons.getOrNull(selectedSeasonIdx)
                val activeSources = if (details.seasons.isNotEmpty()) {
                    activeSeason?.episodes?.firstOrNull()?.sources?.ifEmpty { details.sources } ?: details.sources
                } else {
                    details.sources
                }
                val safeSourceIdx = selectedSourceIdx.coerceIn(0, (activeSources.size - 1).coerceAtLeast(0))
                val activeSource = activeSources.getOrNull(safeSourceIdx)

                Box(modifier = Modifier.fillMaxSize()) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 40.dp)
                    ) {
                        // Backdrop + Poster Header
                        item(key = "hero_header") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(340.dp)
                            ) {
                                AsyncImage(
                                    model = details.backdropUrl ?: details.posterUrl,
                                    contentDescription = details.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(
                                                colors = listOf(
                                                    Color(0x55090709),
                                                    Color.Transparent,
                                                    MaterialTheme.colorScheme.background
                                                )
                                            )
                                        )
                                )
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.Bottom
                                ) {
                                    AsyncImage(
                                        model = details.posterUrl,
                                        contentDescription = details.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(width = 104.dp, height = 152.dp)
                                            .clip(RoundedCornerShape(16.dp))
                                    )
                                    Spacer(modifier = Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = details.title,
                                            style = MaterialTheme.typography.headlineMedium,
                                            color = MaterialTheme.colorScheme.onBackground,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (details.rating > 0.0) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Icon(
                                                        Icons.Rounded.Star,
                                                        contentDescription = null,
                                                        tint = Color(0xFFFFC107),
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(
                                                        text = String.format(Locale.US, "%.1f", details.rating),
                                                        style = MaterialTheme.typography.labelMedium
                                                    )
                                                }
                                            }
                                            val dateLabel = details.releaseDate.ifBlank { details.releaseYear }
                                            if (dateLabel.isNotBlank()) {
                                                Text(
                                                    text = dateLabel,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            if (details.upcoming) {
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                                                ) {
                                                    Text(
                                                        text = "UPCOMING",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Action Buttons (Play, Watchlist, Trailer, Authorized Download)
                        item(key = "actions") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                val canPlay = activeSources.isNotEmpty()
                                val hasResume = resumeRecord != null && resumeRecord.positionMs > 5000L
                                Button(
                                    onClick = {
                                        if (canPlay) {
                                            val firstEp = activeSeason?.episodes?.firstOrNull()
                                            onPlay(
                                                PlaybackRequest(
                                                    mediaId = details.id,
                                                    title = details.title,
                                                    mediaType = details.mediaType.raw,
                                                    posterUrl = details.posterUrl,
                                                    backdropUrl = details.backdropUrl,
                                                    initialSourceIndex = safeSourceIdx,
                                                    sources = activeSources,
                                                    subtitles = firstEp?.subtitles ?: details.subtitles,
                                                    resumePositionMs = resumeRecord?.positionMs ?: 0L,
                                                    seasonNumber = firstEp?.seasonNumber,
                                                    episodeNumber = firstEp?.episodeNumber,
                                                    episodeTitle = firstEp?.title
                                                )
                                            )
                                        }
                                    },
                                    enabled = canPlay,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .testTag("details_play_button"),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary
                                    )
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = when {
                                            !canPlay && details.upcoming -> "Releases ${details.releaseDate.ifBlank { "Soon" }}"
                                            !canPlay -> "No Stream Available"
                                            hasResume -> stringResource(R.string.resume_playing)
                                            else -> stringResource(R.string.play_now)
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { viewModel.toggleWatchlist(details, isInWatchlist) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("details_watchlist_button"),
                                        shape = RoundedCornerShape(14.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isInWatchlist) Icons.Rounded.Bookmark else Icons.Rounded.Add,
                                            contentDescription = null
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            if (isInWatchlist) stringResource(R.string.in_watchlist)
                                            else stringResource(R.string.add_to_watchlist)
                                        )
                                    }

                                    if (!details.trailerUrl.isNullOrBlank()) {
                                        OutlinedButton(
                                            onClick = {
                                                onPlay(
                                                    PlaybackRequest(
                                                        mediaId = "${details.id}_trailer",
                                                        title = "${details.title} (Trailer)",
                                                        mediaType = details.mediaType.raw,
                                                        posterUrl = details.posterUrl,
                                                        backdropUrl = details.backdropUrl,
                                                        initialSourceIndex = 0,
                                                        sources = listOf(
                                                            StreamSource(
                                                                id = "trailer",
                                                                label = "Official Trailer",
                                                                quality = "HD",
                                                                streamUrl = details.trailerUrl
                                                            )
                                                        ),
                                                        subtitles = emptyList(),
                                                        resumePositionMs = 0L
                                                    )
                                                )
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("details_trailer_button"),
                                            shape = RoundedCornerShape(14.dp)
                                        ) {
                                            Icon(Icons.Rounded.Movie, contentDescription = null)
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(stringResource(R.string.watch_trailer))
                                        }
                                    }

                                    // Download button ONLY when legitimate download source exists & enabled
                                    if (downloadsEnabled && activeSource?.downloadUrl != null) {
                                        OutlinedButton(
                                            onClick = {
                                                viewModel.enqueueAuthorizedDownload(context, details.title, activeSource)
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("details_download_button"),
                                            shape = RoundedCornerShape(14.dp)
                                        ) {
                                            Icon(Icons.Rounded.Download, contentDescription = null)
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(stringResource(R.string.download))
                                        }
                                    }
                                }
                            }
                        }

                        // Genres & Overview
                        item(key = "overview") {
                            GlassCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    if (details.genres.isNotEmpty()) {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            details.genres.forEach { genre ->
                                                Surface(
                                                    shape = RoundedCornerShape(10.dp),
                                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                                                ) {
                                                    Text(
                                                        text = genre,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(12.dp))
                                    }
                                    if (details.overview.isNotBlank()) {
                                        Text(
                                            text = details.overview,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }

                        // Available Streaming Sources
                        if (activeSources.isNotEmpty()) {
                            item(key = "sources") {
                                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                                    Text(
                                        text = "Streaming Sources",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        itemsIndexed(activeSources) { index, src ->
                                            FilterChip(
                                                selected = safeSourceIdx == index,
                                                onClick = { selectedSourceIdx = index },
                                                label = {
                                                    Text("${src.label} · ${src.quality}")
                                                },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                                    selectedLabelColor = Color.White
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // TV Series Seasons & Episodes
                        if (details.seasons.isNotEmpty()) {
                            item(key = "seasons_selector") {
                                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                                    Text(
                                        text = "Episodes",
                                        style = MaterialTheme.typography.titleLarge
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        itemsIndexed(details.seasons) { index, season ->
                                            FilterChip(
                                                selected = selectedSeasonIdx == index,
                                                onClick = { viewModel.selectSeason(index) },
                                                label = { Text(season.title) },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                                    selectedLabelColor = Color.White
                                                )
                                            )
                                        }
                                    }
                                }
                            }

                            val episodes = activeSeason?.episodes.orEmpty()
                            itemsIndexed(episodes, key = { idx, ep -> "s${ep.seasonNumber}_e${ep.episodeNumber}_$idx" }) { _, ep ->
                                EpisodeRowCard(
                                    episode = ep,
                                    downloadsEnabled = downloadsEnabled,
                                    onPlayEpisode = {
                                        val sources = ep.sources.ifEmpty { details.sources }
                                        if (sources.isNotEmpty()) {
                                            onPlay(
                                                PlaybackRequest(
                                                    mediaId = details.id,
                                                    title = details.title,
                                                    mediaType = details.mediaType.raw,
                                                    posterUrl = details.posterUrl,
                                                    backdropUrl = details.backdropUrl,
                                                    initialSourceIndex = 0,
                                                    sources = sources,
                                                    subtitles = ep.subtitles.ifEmpty { details.subtitles },
                                                    resumePositionMs = 0L,
                                                    seasonNumber = ep.seasonNumber,
                                                    episodeNumber = ep.episodeNumber,
                                                    episodeTitle = ep.title
                                                )
                                            )
                                        }
                                    },
                                    onDownloadEpisode = { src ->
                                        viewModel.enqueueAuthorizedDownload(
                                            context,
                                            "${details.title}_S${ep.seasonNumber}E${ep.episodeNumber}",
                                            src
                                        )
                                    }
                                )
                            }
                        }

                        // Cast
                        if (details.cast.isNotEmpty()) {
                            item(key = "cast") {
                                Column(modifier = Modifier.padding(top = 16.dp)) {
                                    Text(
                                        text = "Cast",
                                        style = MaterialTheme.typography.titleLarge,
                                        modifier = Modifier.padding(horizontal = 16.dp)
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        items(details.cast) { member ->
                                            GlassCard(modifier = Modifier.width(116.dp)) {
                                                Column(
                                                    modifier = Modifier.padding(10.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally
                                                ) {
                                                    if (!member.avatarUrl.isNullOrBlank()) {
                                                        AsyncImage(
                                                            model = member.avatarUrl,
                                                            contentDescription = member.name,
                                                            contentScale = ContentScale.Crop,
                                                            modifier = Modifier
                                                                .size(58.dp)
                                                                .clip(CircleShape)
                                                        )
                                                    } else {
                                                        Surface(
                                                            shape = CircleShape,
                                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                                                            modifier = Modifier.size(58.dp)
                                                        ) {
                                                            Box(contentAlignment = Alignment.Center) {
                                                                Icon(Icons.Rounded.Person, contentDescription = null)
                                                            }
                                                        }
                                                    }
                                                    Spacer(modifier = Modifier.height(6.dp))
                                                    Text(
                                                        text = member.name,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    if (member.role.isNotBlank()) {
                                                        Text(
                                                            text = member.role,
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
                            }
                        }

                        // Similar Content
                        if (details.similar.isNotEmpty()) {
                            item(key = "similar") {
                                Column(modifier = Modifier.padding(top = 18.dp)) {
                                    Text(
                                        text = "Similar Titles",
                                        style = MaterialTheme.typography.titleLarge,
                                        modifier = Modifier.padding(horizontal = 16.dp)
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        itemsIndexed(details.similar, key = { idx, item -> "sim_${item.id}_$idx" }) { _, item ->
                                            PosterCard(
                                                item = item,
                                                onClick = { onOpenSimilar(item) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Floating Glass Back Button
                    Surface(
                        shape = CircleShape,
                        color = Color(0x99090709),
                        modifier = Modifier
                            .safeDrawingPadding()
                            .padding(14.dp)
                            .size(48.dp)
                            .clickable(onClick = onBack)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                                tint = Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EpisodeRowCard(
    episode: EpisodeItem,
    downloadsEnabled: Boolean,
    onPlayEpisode: () -> Unit,
    onDownloadEpisode: (StreamSource) -> Unit
) {
    val downloadable = episode.sources.firstOrNull { !it.downloadUrl.isNullOrBlank() }
    GlassCard(
        onClick = onPlayEpisode,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "${episode.episodeNumber}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = episode.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (episode.overview.isNotBlank()) {
                    Text(
                        text = episode.overview,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (downloadsEnabled && downloadable != null) {
                IconButton(onClick = { onDownloadEpisode(downloadable) }) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = stringResource(R.string.download),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
            IconButton(onClick = onPlayEpisode) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(R.string.play_now),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
