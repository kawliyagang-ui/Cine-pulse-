package com.example.data.remote

import android.net.Uri
import com.example.domain.model.CastMember
import com.example.domain.model.CategoryChip
import com.example.domain.model.EpisodeItem
import com.example.domain.model.HomeFeed
import com.example.domain.model.HomeSection
import com.example.domain.model.HomeSectionType
import com.example.domain.model.MediaDetails
import com.example.domain.model.MediaItem
import com.example.domain.model.MediaType
import com.example.domain.model.SeasonGroup
import com.example.domain.model.StreamSource
import com.example.domain.model.SubtitleTrack
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ApiResponseParser {

    fun parseHomeFeed(rawJson: String): HomeFeed {
        val root = JSONObject(rawJson)
        val dataObj = root.optJSONObject("data") ?: root

        val heroRaw = parseMediaArray(
            dataObj.optJSONArray("hero")
                ?: dataObj.optJSONArray("banners")
                ?: dataObj.optJSONArray("heroBanners")
                ?: dataObj.optJSONArray("featured")
                ?: root.optJSONArray("banners")
        )

        val categories = parseCategoriesArray(
            dataObj.optJSONArray("categories")
                ?: dataObj.optJSONArray("quickCategories")
                ?: root.optJSONArray("categories")
                ?: root.optJSONArray("quickCategories")
        )

        val sectionBuckets = linkedMapOf<HomeSectionType, MutableList<MediaItem>>()
        HomeSectionType.entries.forEach { sectionBuckets[it] = mutableListOf() }

        // 1. Check structured `sections` array if API returns sections[]
        val sectionsArray = dataObj.optJSONArray("sections") ?: root.optJSONArray("sections")
        if (sectionsArray != null) {
            for (i in 0 until sectionsArray.length()) {
                val sec = sectionsArray.optJSONObject(i) ?: continue
                val key = sec.optString("id", sec.optString("key", sec.optString("slug", "")))
                val title = sec.optString("title", sec.optString("name", ""))
                val targetType = matchSectionType(key, title) ?: continue
                val itemsArr = sec.optJSONArray("items")
                    ?: sec.optJSONArray("results")
                    ?: sec.optJSONArray("list")
                    ?: continue
                val parsed = parseMediaArray(itemsArr)
                sectionBuckets[targetType]?.addAll(parsed)
            }
        }

        // 2. Check named keys on dataObj / root
        val keyMappings: List<Pair<List<String>, HomeSectionType>> = listOf(
            listOf("latestMovies", "latest_movies", "latest", "newUploads") to HomeSectionType.LATEST_MOVIES,
            listOf("popularMovies", "popular_movies", "popular") to HomeSectionType.POPULAR_MOVIES,
            listOf("trendingMovies", "trending_movies", "trending") to HomeSectionType.TRENDING_MOVIES,
            listOf("top10Movies", "top_10_movies", "top10_movies", "topMovies") to HomeSectionType.TOP_10_MOVIES,
            listOf("popularTvSeries", "popular_tv_series", "popularTv", "popularSeries", "tvSeries") to HomeSectionType.POPULAR_TV_SERIES,
            listOf("top10TvSeries", "top_10_tv_series", "top10Tv", "top10Series", "topTv") to HomeSectionType.TOP_10_TV_SERIES,
            listOf("hindiMovies", "hindi_movies", "hindi", "bollywood") to HomeSectionType.HINDI_MOVIES,
            listOf("banglaMovies", "bangla_movies", "bangla", "bengali") to HomeSectionType.BANGLA_MOVIES,
            listOf("englishMovies", "english_movies", "english", "hollywood") to HomeSectionType.ENGLISH_MOVIES,
            listOf("upcomingMovies", "upcoming_movies", "upcoming", "comingSoon") to HomeSectionType.UPCOMING_MOVIES
        )

        for ((keys, sectionType) in keyMappings) {
            for (k in keys) {
                val arr = dataObj.optJSONArray(k) ?: root.optJSONArray(k)
                if (arr != null && arr.length() > 0) {
                    sectionBuckets[sectionType]?.addAll(parseMediaArray(arr))
                    break
                }
            }
        }

        // Collect any unreleased items discovered anywhere into UPCOMING_MOVIES
        val discoveredUpcoming = mutableListOf<MediaItem>()
        (heroRaw + sectionBuckets.values.flatten()).forEach { item ->
            if (item.upcoming) {
                discoveredUpcoming.add(item)
            }
        }

        // Enforce strict release gating:
        // - Unreleased content appears ONLY in Upcoming Movies
        // - Released content appears ONLY in regular sections (never in Upcoming Movies)
        val heroReleased = heroRaw.filter { !it.upcoming }.distinctBy { it.id }

        val finalSections = mutableListOf<HomeSection>()
        for (sectionType in HomeSectionType.entries) {
            val rawItems = sectionBuckets[sectionType].orEmpty()
            val filtered = if (sectionType == HomeSectionType.UPCOMING_MOVIES) {
                (rawItems + discoveredUpcoming)
                    .filter { it.upcoming }
                    .distinctBy { it.id }
            } else {
                rawItems
                    .filter { !it.upcoming }
                    .distinctBy { it.id }
                    .let { list ->
                        if (sectionType == HomeSectionType.TOP_10_MOVIES || sectionType == HomeSectionType.TOP_10_TV_SERIES) {
                            list.take(10).mapIndexed { index, item ->
                                item.copy(rank = item.rank ?: (index + 1))
                            }
                        } else {
                            list
                        }
                    }
            }
            if (filtered.isNotEmpty()) {
                finalSections.add(HomeSection(type = sectionType, items = filtered))
            }
        }

        val effectiveHero = if (heroReleased.isNotEmpty()) {
            heroReleased
        } else {
            finalSections
                .firstOrNull { it.type != HomeSectionType.UPCOMING_MOVIES }
                ?.items
                ?.take(6)
                .orEmpty()
        }

        return HomeFeed(
            heroBanners = effectiveHero,
            categories = categories,
            sections = finalSections
        )
    }

    fun parseCatalogItems(rawJson: String): List<MediaItem> {
        val root = JSONObject(rawJson)
        val data = root.optJSONObject("data") ?: root
        val arr = data.optJSONArray("items")
            ?: data.optJSONArray("results")
            ?: data.optJSONArray("suggestions")
            ?: data.optJSONArray("catalog")
            ?: JSONArray()
        return parseMediaArray(arr)
    }

    fun parseCategories(rawJson: String): List<CategoryChip> {
        val root = JSONObject(rawJson)
        val data = root.optJSONObject("data") ?: root
        val arr = data.optJSONArray("categories")
            ?: data.optJSONArray("quickCategories")
            ?: data.optJSONArray("items")
            ?: JSONArray()
        return parseCategoriesArray(arr)
    }

    fun parseDetails(rawJson: String, proxyBaseUrl: String, fallbackId: String): MediaDetails {
        val root = JSONObject(rawJson)
        val detail = root.optJSONObject("detail")
            ?: root.optJSONObject("data")?.optJSONObject("detail")
            ?: root.optJSONObject("data")
            ?: root

        val id = detail.optString("path", detail.optString("url", detail.optString("id", fallbackId)))
            .ifBlank { fallbackId }
        val title = detail.optString("title", detail.optString("name", "Untitled"))
        val mediaType = inferMediaType(detail)
        val poster = detail.optString("poster", detail.optString("posterUrl", detail.optString("image", "")))
        val backdrop = detail.optString("backdrop", detail.optString("backdropUrl", detail.optString("cover", "")))
            .ifBlank { null }
        val overview = detail.optString("overview", detail.optString("description", detail.optString("synopsis", "")))
        val rating = parseRating(detail)
        val releaseDate = detail.optString("releaseDate", detail.optString("release_date", ""))
        val releaseYear = detail.optString("year", extractYear(releaseDate))
        val upcoming = isUnreleased(detail, releaseDate)
        val genres = parseStringList(detail.optJSONArray("genres"))
        val cast = parseCast(detail.optJSONArray("cast"))
        val trailerUrl = detail.optString("trailer", detail.optString("trailerUrl", ""))
            .ifBlank { null }
            ?.let { rewriteProxyUrl(it, proxyBaseUrl, isSubtitle = false) }

        val topSources = parseSources(detail.optJSONArray("sources"), proxyBaseUrl)
        val topSubtitles = parseSubtitles(detail.optJSONArray("subtitles"), proxyBaseUrl)

        val seasons = mutableListOf<SeasonGroup>()
        val seasonsArr = detail.optJSONArray("seasons") ?: detail.optJSONArray("relatedSeasons")
        val episodesArr = detail.optJSONArray("episodes")

        if (seasonsArr != null && seasonsArr.length() > 0) {
            for (i in 0 until seasonsArr.length()) {
                val sObj = seasonsArr.optJSONObject(i) ?: continue
                val sNum = sObj.optInt("seasonNumber", sObj.optInt("season", i + 1))
                val sTitle = sObj.optString("title", "Season $sNum")
                val eps = parseEpisodes(sObj.optJSONArray("episodes"), sNum, proxyBaseUrl)
                if (eps.isNotEmpty()) {
                    seasons.add(SeasonGroup(seasonNumber = sNum, title = sTitle, episodes = eps))
                }
            }
        }

        var resolvedMovieSources = topSources
        var resolvedMovieSubtitles = topSubtitles

        if (episodesArr != null && episodesArr.length() > 0) {
            val parsedEps = parseEpisodes(episodesArr, 1, proxyBaseUrl)
            if (mediaType == MediaType.TV || parsedEps.size > 1) {
                val grouped = parsedEps.groupBy { it.seasonNumber }
                grouped.toSortedMap().forEach { (sNum, eps) ->
                    if (seasons.none { it.seasonNumber == sNum }) {
                        seasons.add(SeasonGroup(seasonNumber = sNum, title = "Season $sNum", episodes = eps))
                    }
                }
            }
            if (resolvedMovieSources.isEmpty() && parsedEps.isNotEmpty()) {
                resolvedMovieSources = parsedEps.first().sources
            }
            if (resolvedMovieSubtitles.isEmpty() && parsedEps.isNotEmpty()) {
                resolvedMovieSubtitles = parsedEps.first().subtitles
            }
        }

        val similar = parseMediaArray(
            detail.optJSONArray("similar")
                ?: detail.optJSONArray("related")
                ?: detail.optJSONArray("recommendations")
        ).filter { !it.upcoming }

        return MediaDetails(
            id = id,
            title = title,
            mediaType = if (seasons.isNotEmpty()) MediaType.TV else mediaType,
            posterUrl = poster,
            backdropUrl = backdrop ?: poster.ifBlank { null },
            overview = overview,
            rating = rating,
            releaseDate = releaseDate,
            releaseYear = releaseYear,
            upcoming = upcoming,
            genres = genres,
            cast = cast,
            trailerUrl = trailerUrl,
            sources = resolvedMovieSources,
            subtitles = resolvedMovieSubtitles,
            seasons = seasons,
            similar = similar
        )
    }

    private fun parseMediaArray(arr: JSONArray?): List<MediaItem> {
        if (arr == null) return emptyList()
        val items = mutableListOf<MediaItem>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optString("path", obj.optString("url", obj.optString("id", ""))).trim()
            val title = obj.optString("title", obj.optString("name", "")).trim()
            if (id.isBlank() || title.isBlank()) continue
            val releaseDate = obj.optString("releaseDate", obj.optString("release_date", ""))
            val releaseYear = obj.optString("year", extractYear(releaseDate))
            val poster = obj.optString("poster", obj.optString("posterUrl", obj.optString("image", obj.optString("thumb", ""))))
            val backdrop = obj.optString("backdrop", obj.optString("backdropUrl", obj.optString("cover", "")))
                .ifBlank { null }
            val rankVal = obj.optInt("rank", 0).takeIf { it > 0 }
            items.add(
                MediaItem(
                    id = id,
                    title = title,
                    mediaType = inferMediaType(obj),
                    posterUrl = poster,
                    backdropUrl = backdrop,
                    overview = obj.optString("overview", obj.optString("description", "")),
                    rating = parseRating(obj),
                    releaseDate = releaseDate,
                    releaseYear = releaseYear,
                    language = obj.optString("language", obj.optString("lang", "")),
                    genres = parseStringList(obj.optJSONArray("genres")),
                    upcoming = isUnreleased(obj, releaseDate),
                    rank = rankVal,
                    badgeText = obj.optString("quality", obj.optString("badge", "")).ifBlank { null }
                )
            )
        }
        return items
    }

    private fun parseCategoriesArray(arr: JSONArray?): List<CategoryChip> {
        if (arr == null) return emptyList()
        val list = mutableListOf<CategoryChip>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val title = obj.optString("title", obj.optString("name", "")).trim()
            val path = obj.optString("path", obj.optString("slug", obj.optString("id", ""))).trim()
            if (title.isBlank() || path.isBlank()) continue
            list.add(
                CategoryChip(
                    id = obj.optString("id", path),
                    title = title,
                    path = path,
                    imageUrl = obj.optString("image", obj.optString("icon", "")).ifBlank { null }
                )
            )
        }
        return list
    }

    private fun parseEpisodes(arr: JSONArray?, defaultSeason: Int, proxyBaseUrl: String): List<EpisodeItem> {
        if (arr == null) return emptyList()
        val result = mutableListOf<EpisodeItem>()
        for (i in 0 until arr.length()) {
            val ep = arr.optJSONObject(i) ?: continue
            val sNum = ep.optInt("season", ep.optInt("seasonNumber", defaultSeason))
            val eNum = ep.optInt("episode", ep.optInt("episodeNumber", i + 1))
            val title = ep.optString("title", ep.optString("name", "Episode $eNum"))
            result.add(
                EpisodeItem(
                    seasonNumber = sNum,
                    episodeNumber = eNum,
                    title = title,
                    overview = ep.optString("overview", ep.optString("description", "")),
                    thumbnailUrl = ep.optString("thumbnail", ep.optString("image", "")).ifBlank { null },
                    sources = parseSources(ep.optJSONArray("sources"), proxyBaseUrl),
                    subtitles = parseSubtitles(ep.optJSONArray("subtitles"), proxyBaseUrl)
                )
            )
        }
        return result
    }

    private fun parseSources(arr: JSONArray?, proxyBaseUrl: String): List<StreamSource> {
        if (arr == null) return emptyList()
        val list = mutableListOf<StreamSource>()
        for (i in 0 until arr.length()) {
            val src = arr.optJSONObject(i) ?: continue
            val rawStream = src.optString("url", src.optString("streamUrl", src.optString("file", ""))).trim()
            if (rawStream.isBlank()) continue
            val rewrittenStream = rewriteProxyUrl(rawStream, proxyBaseUrl, isSubtitle = false)
            val rawDownload = src.optString("downloadUrl", src.optString("download_url", "")).trim()
            val rewrittenDownload = if (rawDownload.isNotBlank()) {
                rewriteProxyUrl(rawDownload, proxyBaseUrl, isSubtitle = false)
            } else null

            val label = src.optString("name", src.optString("label", "Server ${i + 1}"))
            val quality = src.optString("quality", src.optString("resolution", extractQualityFromLabel(label)))
            list.add(
                StreamSource(
                    id = src.optString("id", "src_$i"),
                    label = label,
                    quality = quality,
                    streamUrl = rewrittenStream,
                    downloadUrl = rewrittenDownload,
                    sizeLabel = src.optString("size", "").ifBlank { null }
                )
            )
        }
        return list
    }

    private fun parseSubtitles(arr: JSONArray?, proxyBaseUrl: String): List<SubtitleTrack> {
        if (arr == null) return emptyList()
        val list = mutableListOf<SubtitleTrack>()
        for (i in 0 until arr.length()) {
            val sub = arr.optJSONObject(i) ?: continue
            val rawUrl = sub.optString("url", sub.optString("file", "")).trim()
            if (rawUrl.isBlank()) continue
            val lang = sub.optString("lang", sub.optString("language", "en"))
            val label = sub.optString("label", sub.optString("name", lang.uppercase(Locale.US)))
            list.add(
                SubtitleTrack(
                    id = sub.optString("id", "sub_$i"),
                    language = lang,
                    label = label,
                    url = rewriteProxyUrl(rawUrl, proxyBaseUrl, isSubtitle = true)
                )
            )
        }
        return list
    }

    private fun parseCast(arr: JSONArray?): List<CastMember> {
        if (arr == null) return emptyList()
        val list = mutableListOf<CastMember>()
        for (i in 0 until arr.length()) {
            when (val entry = arr.opt(i)) {
                is JSONObject -> {
                    val name = entry.optString("name", entry.optString("actor", "")).trim()
                    if (name.isNotBlank()) {
                        list.add(
                            CastMember(
                                name = name,
                                role = entry.optString("character", entry.optString("role", "")),
                                avatarUrl = entry.optString("avatar", entry.optString("profileUrl", entry.optString("image", "")))
                                    .ifBlank { null }
                            )
                        )
                    }
                }
                is String -> {
                    if (entry.isNotBlank()) list.add(CastMember(name = entry.trim()))
                }
            }
        }
        return list
    }

    private fun parseStringList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        val list = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            when (val item = arr.opt(i)) {
                is String -> if (item.isNotBlank()) list.add(item.trim())
                is JSONObject -> {
                    val name = item.optString("name", item.optString("title", "")).trim()
                    if (name.isNotBlank()) list.add(name)
                }
            }
        }
        return list
    }

    private fun rewriteProxyUrl(rawUrl: String, proxyBaseUrl: String, isSubtitle: Boolean): String {
        val base = proxyBaseUrl.trimEnd('/')
        if (rawUrl.startsWith("/api/mb-ep-stream")) {
            val query = rawUrl.substringAfter("?", "")
            return "$base/proxy/stream?target=episode" + if (query.isNotBlank()) "&$query" else ""
        }
        if (rawUrl.startsWith("/api/mb-stream")) {
            val query = rawUrl.substringAfter("?", "")
            return "$base/proxy/stream?target=movie" + if (query.isNotBlank()) "&$query" else ""
        }
        if (rawUrl.startsWith("/api/mb-subtitle-srt") || isSubtitle && rawUrl.startsWith("/api/")) {
            val query = rawUrl.substringAfter("?", "")
            return "$base/proxy/subtitle" + if (query.isNotBlank()) "?$query" else ""
        }
        if (rawUrl.startsWith("/")) {
            return "$base/proxy/stream?path=${Uri.encode(rawUrl)}"
        }
        return rawUrl
    }

    private fun matchSectionType(key: String, title: String): HomeSectionType? {
        val combined = "${key.lowercase(Locale.US)} ${title.lowercase(Locale.US)}"
        return when {
            "upcoming" in combined || "coming soon" in combined -> HomeSectionType.UPCOMING_MOVIES
            "top 10 tv" in combined || "top10_tv" in combined || "top 10 series" in combined || "top10_series" in combined -> HomeSectionType.TOP_10_TV_SERIES
            "top 10" in combined || "top10" in combined -> HomeSectionType.TOP_10_MOVIES
            "popular tv" in combined || "tv series" in combined || "popular series" in combined -> HomeSectionType.POPULAR_TV_SERIES
            "hindi" in combined || "bollywood" in combined -> HomeSectionType.HINDI_MOVIES
            "bangla" in combined || "bengali" in combined -> HomeSectionType.BANGLA_MOVIES
            "english" in combined || "hollywood" in combined -> HomeSectionType.ENGLISH_MOVIES
            "trending" in combined -> HomeSectionType.TRENDING_MOVIES
            "popular" in combined -> HomeSectionType.POPULAR_MOVIES
            "latest" in combined || "new" in combined -> HomeSectionType.LATEST_MOVIES
            else -> null
        }
    }

    private fun inferMediaType(obj: JSONObject): MediaType {
        val rawType = obj.optString("type", obj.optString("mediaType", obj.optString("kind", "")))
        if (rawType.isNotBlank()) return MediaType.fromRaw(rawType)
        val path = obj.optString("path", obj.optString("url", "")).lowercase(Locale.US)
        if ("/tv/" in path || "/series/" in path || "season" in path) return MediaType.TV
        return MediaType.MOVIE
    }

    private fun parseRating(obj: JSONObject): Double {
        val raw = obj.optDouble("rating", obj.optDouble("imdb", obj.optDouble("vote_average", 0.0)))
        return if (raw.isNaN()) 0.0 else raw.coerceIn(0.0, 10.0)
    }

    private fun extractQualityFromLabel(label: String): String {
        val regex = Regex("(4K|2160p|1080p|720p|480p|360p|HD)", RegexOption.IGNORE_CASE)
        return regex.find(label)?.value?.uppercase(Locale.US) ?: "Auto"
    }

    private fun extractYear(releaseDate: String): String {
        val match = Regex("(19|20)\\d{2}").find(releaseDate)
        return match?.value ?: ""
    }

    private fun isUnreleased(obj: JSONObject, releaseDate: String): Boolean {
        if (obj.optBoolean("upcoming", false) || obj.optBoolean("unreleased", false)) {
            return true
        }
        val status = obj.optString("status", "").lowercase(Locale.US)
        if (status in setOf("upcoming", "unreleased", "coming soon", "announced", "planned", "in production", "post production")) {
            return true
        }
        val parsed = parseReleaseTimestamp(releaseDate) ?: return false
        return parsed.after(Date())
    }

    private fun parseReleaseTimestamp(raw: String): Date? {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return null
        val patterns = listOf("yyyy-MM-dd", "yyyy-MM", "yyyy/MM/dd")
        for (pattern in patterns) {
            try {
                val fmt = SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }
                return fmt.parse(trimmed)
            } catch (_: Exception) {
            }
        }
        return null
    }
}
