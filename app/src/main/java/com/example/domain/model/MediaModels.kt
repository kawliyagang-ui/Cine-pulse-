package com.example.domain.model

enum class MediaType(val raw: String) {
    MOVIE("movie"),
    TV("tv");

    companion object {
        fun fromRaw(value: String?): MediaType {
            val normalized = value?.trim()?.lowercase().orEmpty()
            return if (normalized in setOf("tv", "series", "show", "tv_series", "anime")) TV else MOVIE
        }
    }
}

enum class HomeSectionType(val id: String, val title: String) {
    LATEST_MOVIES("latest_movies", "Latest Movies"),
    POPULAR_MOVIES("popular_movies", "Popular Movies"),
    TRENDING_MOVIES("trending_movies", "Trending Movies"),
    TOP_10_MOVIES("top_10_movies", "Top 10 Movies"),
    POPULAR_TV_SERIES("popular_tv_series", "Popular TV Series"),
    TOP_10_TV_SERIES("top_10_tv_series", "Top 10 TV Series"),
    HINDI_MOVIES("hindi_movies", "Hindi Movies"),
    BANGLA_MOVIES("bangla_movies", "Bangla Movies"),
    ENGLISH_MOVIES("english_movies", "English Movies"),
    UPCOMING_MOVIES("upcoming_movies", "Upcoming Movies")
}

data class MediaItem(
    val id: String,
    val title: String,
    val mediaType: MediaType,
    val posterUrl: String,
    val backdropUrl: String? = null,
    val overview: String = "",
    val rating: Double = 0.0,
    val releaseDate: String = "",
    val releaseYear: String = "",
    val language: String = "",
    val genres: List<String> = emptyList(),
    val upcoming: Boolean = false,
    val rank: Int? = null,
    val badgeText: String? = null
)

data class CategoryChip(
    val id: String,
    val title: String,
    val path: String,
    val imageUrl: String? = null
)

data class HomeSection(
    val type: HomeSectionType,
    val items: List<MediaItem>
)

data class HomeFeed(
    val heroBanners: List<MediaItem>,
    val categories: List<CategoryChip>,
    val sections: List<HomeSection>
)

data class CastMember(
    val name: String,
    val role: String = "",
    val avatarUrl: String? = null
)

data class StreamSource(
    val id: String,
    val label: String,
    val quality: String,
    val streamUrl: String,
    val downloadUrl: String? = null,
    val sizeLabel: String? = null
)

data class SubtitleTrack(
    val id: String,
    val language: String,
    val label: String,
    val url: String
)

data class EpisodeItem(
    val seasonNumber: Int,
    val episodeNumber: Int,
    val title: String,
    val overview: String = "",
    val thumbnailUrl: String? = null,
    val sources: List<StreamSource> = emptyList(),
    val subtitles: List<SubtitleTrack> = emptyList()
)

data class SeasonGroup(
    val seasonNumber: Int,
    val title: String,
    val episodes: List<EpisodeItem>
)

data class MediaDetails(
    val id: String,
    val title: String,
    val mediaType: MediaType,
    val posterUrl: String,
    val backdropUrl: String? = null,
    val overview: String = "",
    val rating: Double = 0.0,
    val releaseDate: String = "",
    val releaseYear: String = "",
    val upcoming: Boolean = false,
    val genres: List<String> = emptyList(),
    val cast: List<CastMember> = emptyList(),
    val trailerUrl: String? = null,
    val sources: List<StreamSource> = emptyList(),
    val subtitles: List<SubtitleTrack> = emptyList(),
    val seasons: List<SeasonGroup> = emptyList(),
    val similar: List<MediaItem> = emptyList()
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String, val code: String? = null) : UiState<Nothing>
}
