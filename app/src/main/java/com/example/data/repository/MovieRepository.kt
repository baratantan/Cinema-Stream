package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.example.data.local.MovieDao
import com.example.data.local.WatchHistoryEntity
import com.example.data.model.CastMember
import com.example.data.model.EpisodeItem
import com.example.data.model.MovieItem
import com.example.data.model.TrailerVideo
import com.example.data.remote.TmdbApiService
import com.example.data.remote.TmdbMovieResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext

data class HomeRailsData(
    val featured: List<MovieItem>,
    val trending: List<MovieItem>,
    val arabicMovies: List<MovieItem>,
    val foreignMovies: List<MovieItem>,
    val arabicSeries: List<MovieItem>,
    val foreignSeries: List<MovieItem>,
    val anime: List<MovieItem>,
    val isOfflineFallback: Boolean
)

class MovieRepository(
    private val movieDao: MovieDao,
    private val context: Context,
    private val apiService: TmdbApiService = TmdbApiService.create()
) {
    private val prefs = context.getSharedPreferences("cinema_stream_prefs", Context.MODE_PRIVATE)

    private fun getApiKey(): String {
        val override = prefs.getString("override_tmdb_api_key", "") ?: ""
        if (override.isNotBlank()) return override.trim()
        return decryptKey(BuildConfig.TMDB_API_KEY)
    }

    fun isApiKeyAvailable(): Boolean {
        val key = getApiKey()
        return key.isNotBlank() &&
            !key.contains("YOUR_TMDB_API_KEY") &&
            !key.contains("TMDB")
    }

    private fun getPreferredLanguage(): String {
        val lang = prefs.getString("content_language", "ar") ?: "ar"
        return if (lang == "en") "en-US" else "ar"
    }

    val watchHistory: Flow<List<WatchHistoryEntity>> = movieDao.getAllWatchHistory()
    val watchlist: Flow<List<WatchHistoryEntity>> = movieDao.getWatchlist()

    fun observeWatchHistoryById(id: String): Flow<WatchHistoryEntity?> =
        movieDao.observeWatchHistoryById(id)

    suspend fun saveWatchProgress(
        tmdbId: Int,
        title: String,
        posterPath: String,
        category: String,
        isTvShow: Boolean,
        season: Int = 1,
        episode: Int = 1,
        isWatchlist: Boolean = false
    ) = withContext(Dispatchers.IO) {
        val id = if (isTvShow) "${tmdbId}_tv" else tmdbId.toString()
        val existing = movieDao.getWatchHistoryById(id)
        val updated = WatchHistoryEntity(
            id = id,
            tmdbId = tmdbId,
            title = title,
            posterPath = posterPath,
            category = category,
            isTvShow = isTvShow,
            isWatchlist = existing?.isWatchlist ?: isWatchlist,
            lastWatchedSeason = season,
            lastWatchedEpisode = episode,
            lastWatchedTimestamp = System.currentTimeMillis()
        )
        movieDao.insertOrUpdate(updated)
    }

    suspend fun toggleWatchlist(movie: MovieItem) = withContext(Dispatchers.IO) {
        val id = if (movie.isTvShow) "${movie.tmdbId}_tv" else movie.tmdbId.toString()
        val existing = movieDao.getWatchHistoryById(id)
        if (existing != null) {
            val newWatchlist = !existing.isWatchlist
            if (!newWatchlist && existing.lastWatchedTimestamp == 0L) {
                movieDao.delete(id)
            } else {
                movieDao.insertOrUpdate(existing.copy(isWatchlist = newWatchlist))
            }
        } else {
            val newItem = WatchHistoryEntity(
                id = id,
                tmdbId = movie.tmdbId,
                title = movie.title,
                posterPath = movie.posterPath,
                category = movie.category,
                isTvShow = movie.isTvShow,
                isWatchlist = true,
                lastWatchedTimestamp = 0L
            )
            movieDao.insertOrUpdate(newItem)
        }
    }

    suspend fun removeFromWatchlistOnly(id: String) = withContext(Dispatchers.IO) {
        val existing = movieDao.getWatchHistoryById(id)
        if (existing != null && existing.lastWatchedTimestamp == 0L) {
            movieDao.delete(id)
        } else {
            movieDao.updateWatchlistStatus(id, false)
        }
    }

    suspend fun removeWatchHistory(id: String) = withContext(Dispatchers.IO) {
        val existing = movieDao.getWatchHistoryById(id)
        if (existing?.isWatchlist == true) {
            movieDao.clearTimestamp(id)
        } else {
            movieDao.delete(id)
        }
    }

    suspend fun clearAllHistory() = withContext(Dispatchers.IO) {
        movieDao.clearNonWatchlistHistory()
        movieDao.clearTimestampsForWatchlist()
    }

    fun getGenreId(genre: String, isTvShow: Boolean): Int? {
        return when (genre.lowercase()) {
            "action" -> if (isTvShow) 10759 else 28
            "romance" -> if (isTvShow) 18 else 10749
            "history" -> if (isTvShow) 10768 else 36
            "comedy" -> 35
            "sci-fi" -> if (isTvShow) 10765 else 878
            "drama" -> 18
            "mystery" -> 9648
            else -> null
        }
    }

    suspend fun fetchHomeRails(): HomeRailsData = withContext(Dispatchers.IO) {
        if (!isApiKeyAvailable()) {
            return@withContext buildOfflineHomeRails(isOffline = false)
        }

        return@withContext try {
            supervisorScope {
                val trendingDeferred = async { fetchTrendingItems() }
                val arMoviesDeferred = async { fetchCategoryItems("Arabic Movies") }
                val enMoviesDeferred = async { fetchCategoryItems("Foreign Movies") }
                val arSeriesDeferred = async { fetchCategoryItems("Arabic Series") }
                val enSeriesDeferred = async { fetchCategoryItems("Foreign Series") }
                val animeDeferred = async { fetchCategoryItems("Anime") }

                val trending = trendingDeferred.await()
                val arMovies = arMoviesDeferred.await()
                val enMovies = enMoviesDeferred.await()
                val arSeries = arSeriesDeferred.await()
                val enSeries = enSeriesDeferred.await()
                val anime = animeDeferred.await()

                val featuredPool = (trending.take(3) + arMovies.take(2) + enMovies.take(2))
                    .distinctBy { it.id }
                    .take(5)
                    .ifEmpty { OfflineCatalog.items.take(5) }

                HomeRailsData(
                    featured = featuredPool,
                    trending = trending.take(10),
                    arabicMovies = arMovies,
                    foreignMovies = enMovies,
                    arabicSeries = arSeries,
                    foreignSeries = enSeries,
                    anime = anime,
                    isOfflineFallback = false
                )
            }
        } catch (e: Exception) {
            Log.e("MovieRepository", "Home rails failed, using offline catalog", e)
            buildOfflineHomeRails(isOffline = true)
        }
    }

    private fun buildOfflineHomeRails(isOffline: Boolean): HomeRailsData {
        val all = OfflineCatalog.items
        val trending = all.sortedByDescending { it.rating }.take(10)
        return HomeRailsData(
            featured = all.take(5),
            trending = trending,
            arabicMovies = all.filter { it.category == "Arabic Movies" },
            foreignMovies = all.filter { it.category == "Foreign Movies" },
            arabicSeries = all.filter { it.category == "Arabic Series" },
            foreignSeries = all.filter { it.category == "Foreign Series" },
            anime = all.filter { it.category == "Anime" },
            isOfflineFallback = isOffline
        )
    }

    suspend fun fetchTrendingItems(): List<MovieItem> = withContext(Dispatchers.IO) {
        if (isApiKeyAvailable()) {
            try {
                val response = apiService.getTrendingAll(getApiKey(), language = getPreferredLanguage())
                val mapped = response.results
                    .filter { it.mediaType != "person" }
                    .mapNotNull { result ->
                        val isTv = result.mediaType == "tv" || (result.title == null && result.name != null)
                        val inferredCategory = when {
                            isTv && result.originalLanguage == "ar" -> "Arabic Series"
                            isTv && result.originalLanguage == "ja" -> "Anime"
                            isTv -> "Foreign Series"
                            result.originalLanguage == "ar" -> "Arabic Movies"
                            else -> "Foreign Movies"
                        }
                        mapTmdbResultToMovieItem(result, inferredCategory)
                    }
                if (mapped.isNotEmpty()) return@withContext mapped
            } catch (e: Exception) {
                Log.e("MovieRepository", "Trending fetch failed: ${e.message}")
            }
        }
        return@withContext OfflineCatalog.items.sortedByDescending { it.rating }
    }

    suspend fun fetchCategoryItems(
        category: String,
        selectedGenre: String? = null,
        searchQuery: String? = null,
        sortBy: String = "popularity.desc",
        year: Int? = null,
        minRating: Double? = null,
        page: Int = 1
    ): List<MovieItem> = withContext(Dispatchers.IO) {
        val lang = getPreferredLanguage()
        if (!searchQuery.isNullOrBlank()) {
            if (isApiKeyAvailable()) {
                try {
                    val response = apiService.searchMulti(getApiKey(), searchQuery, language = lang, page = page)
                    val items = response.results
                        .filter { it.mediaType != "person" }
                        .mapNotNull { result ->
                            val isTv = result.mediaType == "tv" || (result.title == null && result.name != null)
                            val inferredCat = when {
                                isTv && result.originalLanguage == "ar" -> "Arabic Series"
                                isTv && result.originalLanguage == "ja" -> "Anime"
                                isTv -> "Foreign Series"
                                result.originalLanguage == "ar" -> "Arabic Movies"
                                else -> "Foreign Movies"
                            }
                            mapTmdbResultToMovieItem(result, inferredCat)
                        }
                        .let { list ->
                            if (minRating != null) list.filter { it.rating >= minRating } else list
                        }
                    if (items.isNotEmpty()) return@withContext items
                } catch (e: Exception) {
                    Log.e("MovieRepository", "Search failed: ${e.message}", e)
                }
            }
            return@withContext if (page == 1) {
                OfflineCatalog.items.filter {
                    (it.title.contains(searchQuery, ignoreCase = true) ||
                        it.originalTitle.contains(searchQuery, ignoreCase = true) ||
                        it.overview.contains(searchQuery, ignoreCase = true)) &&
                        (minRating == null || it.rating >= minRating)
                }
            } else {
                emptyList()
            }
        }

        if (category == "All") {
            if (isApiKeyAvailable()) {
                try {
                    val genreId = selectedGenre?.let { getGenreId(it, false) }
                    val response = apiService.discoverMovies(
                        apiKey = getApiKey(),
                        originalLanguage = null,
                        withGenres = genreId?.toString(),
                        sortBy = sortBy,
                        year = year,
                        minRating = minRating,
                        language = lang,
                        page = page
                    )
                    return@withContext response.results.mapNotNull {
                        val cat = if (it.originalLanguage == "ar") "Arabic Movies" else "Foreign Movies"
                        mapTmdbResultToMovieItem(it, cat)
                    }
                } catch (e: Exception) {
                    Log.e("MovieRepository", "All category discover failed: ${e.message}")
                }
            }
            return@withContext if (page == 1) {
                filterOffline(OfflineCatalog.items, null, selectedGenre, sortBy, year, minRating)
            } else {
                emptyList()
            }
        }

        if (isApiKeyAvailable()) {
            try {
                val isTv = category.contains("Series") || category.contains("Anime")
                val genreId = selectedGenre?.let { getGenreId(it, isTv) }
                val genreQueryString = genreId?.toString()

                if (isTv) {
                    val originalLanguage = when (category) {
                        "Arabic Series" -> "ar"
                        "Anime" -> "ja"
                        else -> "en"
                    }
                    val finalGenreQuery = if (category == "Anime") {
                        if (genreQueryString != null) "16,$genreQueryString" else "16"
                    } else {
                        genreQueryString
                    }

                    val response = apiService.discoverTvShows(
                        apiKey = getApiKey(),
                        originalLanguage = originalLanguage,
                        withGenres = finalGenreQuery,
                        sortBy = sortBy,
                        year = year,
                        minRating = minRating,
                        language = lang,
                        page = page
                    )
                    return@withContext response.results.mapNotNull {
                        mapTmdbResultToMovieItem(it, category)
                    }
                } else {
                    val originalLanguage = if (category == "Arabic Movies") "ar" else "en"
                    val response = apiService.discoverMovies(
                        apiKey = getApiKey(),
                        originalLanguage = originalLanguage,
                        withGenres = genreQueryString,
                        sortBy = sortBy,
                        year = year,
                        minRating = minRating,
                        language = lang,
                        page = page
                    )
                    return@withContext response.results.mapNotNull {
                        mapTmdbResultToMovieItem(it, category)
                    }
                }
            } catch (e: Exception) {
                Log.e("MovieRepository", "TMDB API request failed, falling back: ${e.message}", e)
            }
        }

        return@withContext if (page == 1) {
            filterOffline(OfflineCatalog.items, category, selectedGenre, sortBy, year, minRating)
        } else {
            emptyList()
        }
    }

    private fun filterOffline(
        source: List<MovieItem>,
        category: String?,
        genre: String?,
        sortBy: String,
        year: Int?,
        minRating: Double?
    ): List<MovieItem> {
        var result = if (category != null) source.filter { it.category == category } else source
        if (genre != null) {
            result = result.filter { item -> item.genres.any { it.equals(genre, ignoreCase = true) } }
        }
        if (year != null) {
            result = result.filter { it.releaseDate.startsWith(year.toString()) }
        }
        if (minRating != null) {
            result = result.filter { it.rating >= minRating }
        }
        return when (sortBy) {
            "vote_average.desc" -> result.sortedByDescending { it.rating }
            "primary_release_date.desc" -> result.sortedByDescending { it.releaseDate }
            else -> result
        }
    }

    suspend fun getShowDetails(tmdbId: Int): Pair<Int, List<Int>> = withContext(Dispatchers.IO) {
        if (isApiKeyAvailable()) {
            try {
                val details = apiService.getTvDetails(tmdbId, getApiKey())
                val validSeasons = details.seasons?.filter { it.seasonNumber > 0 } ?: emptyList()
                val totalSeasons = validSeasons.size.coerceAtLeast(details.numberOfSeasons ?: 1)
                val episodes = if (validSeasons.isNotEmpty()) {
                    validSeasons.map { it.episodeCount.coerceAtLeast(1) }
                } else {
                    listOf(10)
                }
                return@withContext Pair(totalSeasons, episodes)
            } catch (e: Exception) {
                Log.e("MovieRepository", "Failed to fetch TV details", e)
            }
        }
        val offlineItem = OfflineCatalog.items.find { it.tmdbId == tmdbId }
        val seasons = offlineItem?.totalSeasons ?: 1
        val eps = offlineItem?.episodesPerSeason ?: listOf(10)
        Pair(seasons, eps)
    }

    suspend fun fetchSeasonEpisodes(
        tmdbId: Int,
        seasonNumber: Int,
        fallbackCount: Int
    ): List<EpisodeItem> = withContext(Dispatchers.IO) {
        if (isApiKeyAvailable()) {
            try {
                val lang = getPreferredLanguage()
                val response = apiService.getTvSeasonDetails(tmdbId, seasonNumber, getApiKey(), language = lang)
                val episodes = response.episodes.orEmpty().map {
                    EpisodeItem(
                        episodeNumber = it.episodeNumber,
                        name = it.name?.takeIf { n -> n.isNotBlank() } ?: "الحلقة ${it.episodeNumber}",
                        overview = it.overview?.takeIf { o -> o.isNotBlank() } ?: "مشاهدة الحلقة ${it.episodeNumber} من الموسم $seasonNumber.",
                        stillPath = it.stillPath ?: "",
                        runtime = it.runtime
                    )
                }
                if (episodes.isNotEmpty()) return@withContext episodes
            } catch (e: Exception) {
                Log.e("MovieRepository", "Failed to fetch season episodes", e)
            }
        }
        return@withContext (1..fallbackCount.coerceAtLeast(1)).map { ep ->
            EpisodeItem(
                episodeNumber = ep,
                name = "الحلقة $ep",
                overview = "مشاهدة الحلقة $ep من الموسم $seasonNumber بجودة عالية.",
                stillPath = "",
                runtime = null
            )
        }
    }

    suspend fun fetchSimilarItems(movie: MovieItem): List<MovieItem> = withContext(Dispatchers.IO) {
        if (isApiKeyAvailable()) {
            try {
                val lang = getPreferredLanguage()
                val response = if (movie.isTvShow) {
                    apiService.getSimilarTv(movie.tmdbId, getApiKey(), language = lang)
                } else {
                    apiService.getSimilarMovies(movie.tmdbId, getApiKey(), language = lang)
                }
                val mapped = response.results.mapNotNull {
                    mapTmdbResultToMovieItem(it, movie.category)
                }.take(10)
                if (mapped.isNotEmpty()) return@withContext mapped
            } catch (e: Exception) {
                Log.e("MovieRepository", "Failed to fetch similar items", e)
            }
        }
        return@withContext OfflineCatalog.items
            .filter { it.tmdbId != movie.tmdbId && (it.category == movie.category || it.genres.any { g -> movie.genres.contains(g) }) }
            .take(8)
    }

    suspend fun fetchCastMembers(tmdbId: Int, isTvShow: Boolean): List<CastMember> = withContext(Dispatchers.IO) {
        if (!isApiKeyAvailable()) return@withContext emptyList()
        return@withContext try {
            val lang = getPreferredLanguage()
            val response = if (isTvShow) {
                apiService.getTvCredits(tmdbId, getApiKey(), language = lang)
            } else {
                apiService.getMovieCredits(tmdbId, getApiKey(), language = lang)
            }
            response.cast.orEmpty()
                .sortedBy { it.order ?: Int.MAX_VALUE }
                .take(15)
                .mapNotNull { item ->
                    val actorName = item.name?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    CastMember(
                        id = item.id,
                        name = actorName,
                        character = item.character?.takeIf { it.isNotBlank() } ?: "ممثل",
                        profilePath = item.profilePath ?: ""
                    )
                }
        } catch (e: Exception) {
            Log.e("MovieRepository", "Failed to fetch cast members", e)
            emptyList()
        }
    }

    suspend fun fetchTrailerVideo(tmdbId: Int, isTvShow: Boolean): TrailerVideo? = withContext(Dispatchers.IO) {
        if (!isApiKeyAvailable()) return@withContext null
        return@withContext try {
            val response = if (isTvShow) {
                apiService.getTvVideos(tmdbId, getApiKey())
            } else {
                apiService.getMovieVideos(tmdbId, getApiKey())
            }
            val youtubeVideos = response.results.orEmpty()
                .filter { it.site.equals("YouTube", ignoreCase = true) && !it.key.isNullOrBlank() }
            val preferred = youtubeVideos.firstOrNull {
                it.type.equals("Trailer", ignoreCase = true) && it.official == true
            } ?: youtubeVideos.firstOrNull {
                it.type.equals("Trailer", ignoreCase = true)
            } ?: youtubeVideos.firstOrNull {
                it.type.equals("Teaser", ignoreCase = true)
            } ?: youtubeVideos.firstOrNull()

            preferred?.let {
                TrailerVideo(
                    key = it.key!!,
                    name = it.name ?: "الإعلان التشويقي",
                    site = it.site ?: "YouTube",
                    type = it.type ?: "Trailer"
                )
            }
        } catch (e: Exception) {
            Log.e("MovieRepository", "Failed to fetch trailer video", e)
            null
        }
    }

    suspend fun fetchMovieFullDetails(
        tmdbId: Int,
        isTvShow: Boolean,
        fallbackCategory: String
    ): MovieItem? = withContext(Dispatchers.IO) {
        val offlineMatch = OfflineCatalog.items.find { it.tmdbId == tmdbId && it.isTvShow == isTvShow }
        val lang = getPreferredLanguage()
        if (isApiKeyAvailable()) {
            try {
                if (isTvShow) {
                    val tv = apiService.getTvDetails(tmdbId, getApiKey(), language = lang)
                    val fallbackEn = if (lang == "ar" && tv.overview.isNullOrBlank()) {
                        try { apiService.getTvDetails(tmdbId, getApiKey(), language = "en-US") } catch (_: Exception) { null }
                    } else null
                    val validSeasons = tv.seasons?.filter { it.seasonNumber > 0 }.orEmpty()
                    return@withContext MovieItem(
                        id = "${tmdbId}_tv",
                        tmdbId = tmdbId,
                        title = tv.name ?: tv.originalName ?: offlineMatch?.title ?: "مسلسل",
                        originalTitle = tv.originalName ?: "",
                        overview = tv.overview?.takeIf { it.isNotBlank() }
                            ?: fallbackEn?.overview?.takeIf { it.isNotBlank() }
                            ?: offlineMatch?.overview
                            ?: "لا يتوفر وصف حالياً.",
                        posterPath = tv.posterPath ?: offlineMatch?.posterPath ?: "",
                        backdropPath = tv.backdropPath ?: offlineMatch?.backdropPath ?: "",
                        category = fallbackCategory,
                        genres = tv.genres?.map { it.name }?.ifEmpty { null } ?: listOf("Drama"),
                        rating = tv.voteAverage ?: 8.0,
                        releaseDate = tv.firstAirDate?.take(4) ?: "",
                        isTvShow = true,
                        isArabic = tv.originalLanguage == "ar" || fallbackCategory.contains("Arabic"),
                        totalSeasons = validSeasons.size.coerceAtLeast(tv.numberOfSeasons ?: 1),
                        episodesPerSeason = validSeasons.map { it.episodeCount.coerceAtLeast(1) }.ifEmpty { listOf(10) },
                        runtimeMinutes = tv.episodeRunTime?.firstOrNull()
                    )
                } else {
                    val mv = apiService.getMovieDetails(tmdbId, getApiKey(), language = lang)
                    val fallbackEn = if (lang == "ar" && mv.overview.isNullOrBlank()) {
                        try { apiService.getMovieDetails(tmdbId, getApiKey(), language = "en-US") } catch (_: Exception) { null }
                    } else null
                    return@withContext MovieItem(
                        id = tmdbId.toString(),
                        tmdbId = tmdbId,
                        title = mv.title ?: mv.originalTitle ?: offlineMatch?.title ?: "فيلم",
                        originalTitle = mv.originalTitle ?: "",
                        overview = mv.overview?.takeIf { it.isNotBlank() }
                            ?: fallbackEn?.overview?.takeIf { it.isNotBlank() }
                            ?: offlineMatch?.overview
                            ?: "لا يتوفر وصف حالياً.",
                        posterPath = mv.posterPath ?: offlineMatch?.posterPath ?: "",
                        backdropPath = mv.backdropPath ?: offlineMatch?.backdropPath ?: "",
                        category = fallbackCategory,
                        genres = mv.genres?.map { it.name }?.ifEmpty { null } ?: listOf("Drama"),
                        rating = mv.voteAverage ?: 8.0,
                        releaseDate = mv.releaseDate?.take(4) ?: "",
                        isTvShow = false,
                        isArabic = mv.originalLanguage == "ar" || fallbackCategory.contains("Arabic"),
                        runtimeMinutes = mv.runtime
                    )
                }
            } catch (e: Exception) {
                Log.e("MovieRepository", "Failed to load full movie details", e)
            }
        }
        return@withContext offlineMatch
    }

    private fun mapTmdbResultToMovieItem(result: TmdbMovieResult, category: String): MovieItem? {
        val tmdbId = result.id
        val isTv = category.contains("Series") || category.contains("Anime") || result.mediaType == "tv"

        val title = if (isTv) result.name ?: result.originalName ?: result.title else result.title ?: result.originalTitle ?: result.name
        val originalTitle = if (isTv) result.originalName ?: "" else result.originalTitle ?: ""

        if (title.isNullOrBlank()) return null

        val releaseDate = if (isTv) result.firstAirDate ?: "" else result.releaseDate ?: ""
        val genres = result.genreIds?.mapNotNull { mapTmdbGenreIdToName(it) }?.distinct()?.ifEmpty { null }
            ?: listOf("Drama")

        return MovieItem(
            id = if (isTv) "${tmdbId}_tv" else tmdbId.toString(),
            tmdbId = tmdbId,
            title = title,
            originalTitle = originalTitle,
            overview = result.overview?.takeIf { it.isNotBlank() } ?: "لا يتوفر وصف حالياً لهذا العمل.",
            posterPath = result.posterPath ?: "",
            backdropPath = result.backdropPath ?: "",
            category = category,
            genres = genres,
            rating = result.voteAverage ?: 7.0,
            releaseDate = if (releaseDate.length >= 4) releaseDate.substring(0, 4) else "N/A",
            isTvShow = isTv,
            isArabic = category.contains("Arabic") || result.originalLanguage == "ar",
            totalSeasons = if (category == "Anime") 1 else 3,
            episodesPerSeason = listOf(12, 12, 12)
        )
    }

    private fun mapTmdbGenreIdToName(id: Int): String? {
        return when (id) {
            28, 10759 -> "Action"
            10749 -> "Romance"
            36, 10768 -> "History"
            35 -> "Comedy"
            878, 10765 -> "Sci-Fi"
            18 -> "Drama"
            9648 -> "Mystery"
            else -> null
        }
    }

    fun getOfflineCatalog(): List<MovieItem> = OfflineCatalog.items

    private fun decryptKey(rawKey: String): String {
        val trimmed = rawKey.trim()
        if (trimmed.isEmpty() || trimmed.contains("YOUR_TMDB_API_KEY")) return ""
        try {
            val decodedBytes = android.util.Base64.decode(trimmed, android.util.Base64.DEFAULT)
            val decodedStr = String(decodedBytes, Charsets.UTF_8).trim()
            val isHex32 = decodedStr.matches(Regex("^[0-9a-fA-F]{32}$"))
            val isLikelyV4 = decodedStr.length > 50 && decodedStr.all { it.isLetterOrDigit() || it == '.' || it == '_' || it == '-' }
            if (isHex32 || isLikelyV4) {
                return decodedStr
            }
        } catch (e: Exception) {
            // fallback
        }
        return trimmed
    }
}
