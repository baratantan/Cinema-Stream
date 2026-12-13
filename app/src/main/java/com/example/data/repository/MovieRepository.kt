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
import com.example.security.SecureVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext

data class HomeRailsData(
    val featured: List<MovieItem>,
    val popularMovies: List<MovieItem>,
    val trending: List<MovieItem>,
    val arabicMovies: List<MovieItem>,
    val foreignMovies: List<MovieItem>,
    val arabicSeries: List<MovieItem>,
    val foreignSeries: List<MovieItem>,
    val anime: List<MovieItem>,
    val isOfflineFallback: Boolean
)

data class PaginatedMovies(
    val items: List<MovieItem>,
    val hasMore: Boolean,
    val currentPage: Int = 1,
    val totalPages: Int = 1,
    val totalResults: Int = items.size
)

class MovieRepository(
    private val movieDao: MovieDao,
    private val context: Context,
    private val customApiService: TmdbApiService? = null
) {
    private val prefs = context.getSharedPreferences("cinema_stream_prefs", Context.MODE_PRIVATE)

    @Volatile
    private var cachedBaseUrl: String? = null

    @Volatile
    private var cachedApiService: TmdbApiService? = null

    fun getTmdbBaseUrl(): String {
        val override = SecureVault.getDecryptedString(prefs, "override_tmdb_base_url")
        return TmdbApiService.normalizeBaseUrl(override.ifBlank { TmdbApiService.DEFAULT_BASE_URL })
    }

    private fun api(): TmdbApiService {
        customApiService?.let { return it }
        val targetUrl = getTmdbBaseUrl()
        val existing = cachedApiService
        if (existing != null && cachedBaseUrl == targetUrl) {
            return existing
        }
        return synchronized(this) {
            val current = cachedApiService
            if (current != null && cachedBaseUrl == targetUrl) {
                current
            } else {
                TmdbApiService.create(targetUrl).also {
                    cachedBaseUrl = targetUrl
                    cachedApiService = it
                }
            }
        }
    }

    private fun getApiKey(): String {
        val override = SecureVault.getDecryptedString(prefs, "override_tmdb_api_key")
        if (override.isNotBlank()) return override.trim()
        return decryptKey(BuildConfig.TMDB_API_KEY)
    }

    private fun getOptionalApiKey(): String? {
        val key = getApiKey()
        return if (key.isNotBlank() &&
            !key.contains("YOUR_TMDB_API_KEY") &&
            !key.contains("TMDB")
        ) {
            key
        } else {
            null
        }
    }

    fun isApiKeyAvailable(): Boolean = getOptionalApiKey() != null

    fun isProxyActive(): Boolean = !getTmdbBaseUrl().contains("api.themoviedb.org", ignoreCase = true)

    fun canUseRemoteApi(): Boolean = isProxyActive() || isApiKeyAvailable()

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
        if (!canUseRemoteApi()) {
            return@withContext buildOfflineHomeRails(isOffline = false)
        }

        return@withContext try {
            supervisorScope {
                val popularDeferred = async { fetchPopularMoviesRaw(page = 1) }
                val trendingDeferred = async { fetchTrendingItemsRaw() }
                val arMoviesDeferred = async { fetchCategoryPage("Arabic Movies", page = 1).items }
                val enMoviesDeferred = async { fetchCategoryPage("Foreign Movies", page = 1).items }
                val arSeriesDeferred = async { fetchCategoryPage("Arabic Series", page = 1).items }
                val enSeriesDeferred = async { fetchCategoryPage("Foreign Series", page = 1).items }
                val animeDeferred = async { fetchCategoryPage("Anime", page = 1).items }

                val popularRaw = popularDeferred.await()
                val trendingRaw = trendingDeferred.await()

                val arMovies = arMoviesDeferred.await()
                val enMovies = enMoviesDeferred.await()
                val arSeries = arSeriesDeferred.await()
                val enSeries = enSeriesDeferred.await()
                val anime = animeDeferred.await()

                if (popularRaw == null && trendingRaw == null) {
                    return@supervisorScope buildOfflineHomeRails(isOffline = true)
                }

                val popular = popularRaw ?: OfflineCatalog.items.filter { !it.isTvShow }
                val trending = trendingRaw ?: popular.sortedByDescending { it.rating }

                val featuredPool = (popular.take(3) + trending.take(3) + arMovies.take(1))
                    .distinctBy { it.id }
                    .take(6)
                    .ifEmpty { OfflineCatalog.items.take(5) }

                HomeRailsData(
                    featured = featuredPool,
                    popularMovies = popular,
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
            popularMovies = all.filter { !it.isTvShow },
            trending = trending,
            arabicMovies = all.filter { it.category == "Arabic Movies" },
            foreignMovies = all.filter { it.category == "Foreign Movies" },
            arabicSeries = all.filter { it.category == "Arabic Series" },
            foreignSeries = all.filter { it.category == "Foreign Series" },
            anime = all.filter { it.category == "Anime" },
            isOfflineFallback = isOffline
        )
    }

    private suspend fun fetchPopularMoviesRaw(page: Int = 1): List<MovieItem>? {
        return try {
            val response = api().getPopularMovies(
                apiKey = getOptionalApiKey(),
                language = getPreferredLanguage(),
                page = page
            )
            response.results.mapNotNull { result ->
                val cat = if (result.originalLanguage == "ar") "Arabic Movies" else "Foreign Movies"
                mapTmdbResultToMovieItem(result, cat)
            }.takeIf { it.isNotEmpty() }
        } catch (e: Exception) {
            Log.e("MovieRepository", "Popular movies fetch failed: ${e.message}")
            null
        }
    }

    private suspend fun fetchTrendingItemsRaw(): List<MovieItem>? {
        return try {
            val response = api().getTrendingAll(
                apiKey = getOptionalApiKey(),
                language = getPreferredLanguage()
            )
            response.results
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
                .takeIf { it.isNotEmpty() }
        } catch (e: Exception) {
            Log.e("MovieRepository", "Trending fetch failed: ${e.message}")
            null
        }
    }

    suspend fun fetchTrendingItems(): List<MovieItem> = withContext(Dispatchers.IO) {
        if (canUseRemoteApi()) {
            fetchTrendingItemsRaw()?.let { return@withContext it }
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
    ): List<MovieItem> = fetchCategoryPage(
        category = category,
        selectedGenre = selectedGenre,
        searchQuery = searchQuery,
        sortBy = sortBy,
        year = year,
        minRating = minRating,
        page = page
    ).items

    suspend fun fetchCategoryPage(
        category: String,
        selectedGenre: String? = null,
        searchQuery: String? = null,
        sortBy: String = "popularity.desc",
        year: Int? = null,
        minRating: Double? = null,
        page: Int = 1
    ): PaginatedMovies = withContext(Dispatchers.IO) {
        val lang = getPreferredLanguage()
        val key = getOptionalApiKey()

        if (!searchQuery.isNullOrBlank()) {
            if (canUseRemoteApi()) {
                try {
                    val response = api().searchMulti(
                        apiKey = key,
                        query = searchQuery,
                        language = lang,
                        page = page
                    )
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
                            when (category) {
                                "Arabic Movies" -> list.filter { !it.isTvShow && it.isArabic }
                                "Foreign Movies", "Popular Movies" -> list.filter { !it.isTvShow }
                                "Arabic Series" -> list.filter { it.isTvShow && it.isArabic }
                                "Foreign Series" -> list.filter { it.isTvShow }
                                "Anime" -> list.filter { it.category == "Anime" || it.genres.contains("Animation") }
                                else -> list
                            }
                        }
                        .let { list ->
                            if (minRating != null) list.filter { it.rating >= minRating } else list
                        }
                    val totalPages = response.totalPages ?: page
                    val totalResults = response.totalResults ?: items.size
                    return@withContext PaginatedMovies(
                        items = items,
                        hasMore = (response.page ?: page) < totalPages,
                        currentPage = response.page ?: page,
                        totalPages = totalPages,
                        totalResults = totalResults
                    )
                } catch (e: Exception) {
                    Log.e("MovieRepository", "Search failed: ${e.message}", e)
                }
            }
            val offline = if (page == 1) {
                OfflineCatalog.items.filter {
                    (category == "All" || category == "Trending" || category == "Popular Movies" || it.category == category) &&
                        (it.title.contains(searchQuery, ignoreCase = true) ||
                            it.originalTitle.contains(searchQuery, ignoreCase = true) ||
                            it.overview.contains(searchQuery, ignoreCase = true)) &&
                        (minRating == null || it.rating >= minRating)
                }
            } else {
                emptyList()
            }
            return@withContext PaginatedMovies(offline, false, 1, 1, offline.size)
        }

        if (category == "Trending") {
            if (canUseRemoteApi()) {
                try {
                    val hasCustomFilters = selectedGenre != null || year != null || minRating != null || sortBy != "popularity.desc"
                    if (!hasCustomFilters) {
                        val response = api().getTrendingAll(apiKey = key, language = lang, page = page)
                        val items = response.results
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
                        val totalPages = response.totalPages ?: page
                        return@withContext PaginatedMovies(
                            items = items,
                            hasMore = (response.page ?: page) < totalPages,
                            currentPage = response.page ?: page,
                            totalPages = totalPages,
                            totalResults = response.totalResults ?: items.size
                        )
                    }
                } catch (e: Exception) {
                    Log.e("MovieRepository", "Trending page fetch failed: ${e.message}")
                }
            }
            if (!canUseRemoteApi()) {
                val offline = if (page == 1) {
                    filterOffline(OfflineCatalog.items, null, selectedGenre, "vote_average.desc", year, minRating)
                } else emptyList()
                return@withContext PaginatedMovies(offline, false, 1, 1, offline.size)
            }
        }

        if (category == "Popular Movies") {
            if (canUseRemoteApi()) {
                try {
                    val hasCustomFilters = selectedGenre != null || year != null || minRating != null || sortBy != "popularity.desc"
                    val response = if (!hasCustomFilters) {
                        api().getPopularMovies(apiKey = key, language = lang, page = page)
                    } else {
                        val genreId = selectedGenre?.let { getGenreId(it, false) }?.toString()
                        api().discoverMovies(
                            apiKey = key,
                            originalLanguage = null,
                            withGenres = genreId,
                            sortBy = sortBy,
                            year = year,
                            minRating = minRating,
                            language = lang,
                            page = page
                        )
                    }
                    val items = response.results.mapNotNull {
                        val cat = if (it.originalLanguage == "ar") "Arabic Movies" else "Foreign Movies"
                        mapTmdbResultToMovieItem(it, cat)
                    }
                    val totalPages = response.totalPages ?: page
                    return@withContext PaginatedMovies(
                        items = items,
                        hasMore = (response.page ?: page) < totalPages,
                        currentPage = response.page ?: page,
                        totalPages = totalPages,
                        totalResults = response.totalResults ?: items.size
                    )
                } catch (e: Exception) {
                    Log.e("MovieRepository", "Popular movies page fetch failed: ${e.message}")
                }
            }
            val offline = if (page == 1) {
                filterOffline(OfflineCatalog.items.filter { !it.isTvShow }, null, selectedGenre, sortBy, year, minRating)
            } else emptyList()
            return@withContext PaginatedMovies(offline, false, 1, 1, offline.size)
        }

        if (category == "All" || category == "Trending") {
            if (canUseRemoteApi()) {
                try {
                    val hasCustomFilters = selectedGenre != null || year != null || minRating != null
                    if (!hasCustomFilters && sortBy == "popularity.desc") {
                        return@withContext supervisorScope {
                            val moviesDef = async {
                                runCatching { api().getPopularMovies(apiKey = key, language = lang, page = page) }.getOrNull()
                            }
                            val tvDef = async {
                                runCatching { api().getPopularTv(apiKey = key, language = lang, page = page) }.getOrNull()
                            }
                            val mvResp = moviesDef.await()
                            val tvResp = tvDef.await()

                            if (mvResp == null && tvResp == null) {
                                error("Both popular movies and popular tv requests failed")
                            }

                            val mvItems = mvResp?.results.orEmpty().mapNotNull {
                                val cat = if (it.originalLanguage == "ar") "Arabic Movies" else "Foreign Movies"
                                mapTmdbResultToMovieItem(it, cat)
                            }
                            val tvItems = tvResp?.results.orEmpty().mapNotNull {
                                val cat = when (it.originalLanguage) {
                                    "ar" -> "Arabic Series"
                                    "ja" -> "Anime"
                                    else -> "Foreign Series"
                                }
                                mapTmdbResultToMovieItem(it.copy(mediaType = "tv"), cat)
                            }
                            val combined = interleaveLists(mvItems, tvItems).distinctBy { it.id }
                            val mvHasMore = mvResp != null && (mvResp.page ?: page) < (mvResp.totalPages ?: page)
                            val tvHasMore = tvResp != null && (tvResp.page ?: page) < (tvResp.totalPages ?: page)
                            val maxPages = maxOf(mvResp?.totalPages ?: page, tvResp?.totalPages ?: page)
                            val totalCount = (mvResp?.totalResults ?: 0) + (tvResp?.totalResults ?: 0)
                            PaginatedMovies(
                                items = combined,
                                hasMore = mvHasMore || tvHasMore,
                                currentPage = page,
                                totalPages = maxPages,
                                totalResults = totalCount.coerceAtLeast(combined.size)
                            )
                        }
                    } else if (!hasCustomFilters && sortBy == "vote_average.desc") {
                        val response = api().getTopRatedMovies(apiKey = key, language = lang, page = page)
                        val items = response.results.mapNotNull {
                            val cat = if (it.originalLanguage == "ar") "Arabic Movies" else "Foreign Movies"
                            mapTmdbResultToMovieItem(it, cat)
                        }
                        val totalPages = response.totalPages ?: page
                        val hasMore = (response.page ?: page) < totalPages
                        return@withContext PaginatedMovies(
                            items = items,
                            hasMore = hasMore,
                            currentPage = response.page ?: page,
                            totalPages = totalPages,
                            totalResults = response.totalResults ?: items.size
                        )
                    } else {
                        return@withContext supervisorScope {
                            val movieGenreId = selectedGenre?.let { getGenreId(it, false) }?.toString()
                            val tvGenreId = selectedGenre?.let { getGenreId(it, true) }?.toString()
                            val mvDef = async {
                                runCatching {
                                    api().discoverMovies(
                                        apiKey = key,
                                        originalLanguage = null,
                                        withGenres = movieGenreId,
                                        sortBy = sortBy,
                                        year = year,
                                        minRating = minRating,
                                        language = lang,
                                        page = page
                                    )
                                }.getOrNull()
                            }
                            val tvDef = async {
                                runCatching {
                                    api().discoverTvShows(
                                        apiKey = key,
                                        originalLanguage = null,
                                        withGenres = tvGenreId,
                                        sortBy = sortBy,
                                        year = year,
                                        minRating = minRating,
                                        language = lang,
                                        page = page
                                    )
                                }.getOrNull()
                            }
                            val mvResp = mvDef.await()
                            val tvResp = tvDef.await()
                            if (mvResp == null && tvResp == null) {
                                error("Discover failed for All category")
                            }
                            val mvItems = mvResp?.results.orEmpty().mapNotNull {
                                val cat = if (it.originalLanguage == "ar") "Arabic Movies" else "Foreign Movies"
                                mapTmdbResultToMovieItem(it, cat)
                            }
                            val tvItems = tvResp?.results.orEmpty().mapNotNull {
                                val cat = when (it.originalLanguage) {
                                    "ar" -> "Arabic Series"
                                    "ja" -> "Anime"
                                    else -> "Foreign Series"
                                }
                                mapTmdbResultToMovieItem(it.copy(mediaType = "tv"), cat)
                            }
                            val combined = interleaveLists(mvItems, tvItems).distinctBy { it.id }
                            val mvHasMore = mvResp != null && (mvResp.page ?: page) < (mvResp.totalPages ?: page)
                            val tvHasMore = tvResp != null && (tvResp.page ?: page) < (tvResp.totalPages ?: page)
                            val maxPages = maxOf(mvResp?.totalPages ?: page, tvResp?.totalPages ?: page)
                            val totalCount = (mvResp?.totalResults ?: 0) + (tvResp?.totalResults ?: 0)
                            PaginatedMovies(
                                items = combined,
                                hasMore = mvHasMore || tvHasMore,
                                currentPage = page,
                                totalPages = maxPages,
                                totalResults = totalCount.coerceAtLeast(combined.size)
                            )
                        }
                    }
                } catch (e: Exception) {
                    Log.e("MovieRepository", "All category fetch failed: ${e.message}")
                }
            }
            val offline = if (page == 1) {
                filterOffline(OfflineCatalog.items, null, selectedGenre, sortBy, year, minRating)
            } else {
                emptyList()
            }
            return@withContext PaginatedMovies(offline, false, 1, 1, offline.size)
        }

        if (canUseRemoteApi()) {
            try {
                if (category == "Anime") {
                    val tvGenreId = selectedGenre?.let { getGenreId(it, true) }?.toString()
                    val mvGenreId = selectedGenre?.let { getGenreId(it, false) }?.toString()
                    val finalTvGenres = if (tvGenreId != null) "16,$tvGenreId" else "16"
                    val finalMvGenres = if (mvGenreId != null) "16,$mvGenreId" else "16"
                    return@withContext supervisorScope {
                        val tvDef = async {
                            runCatching {
                                api().discoverTvShows(
                                    apiKey = key,
                                    originalLanguage = "ja",
                                    withGenres = finalTvGenres,
                                    sortBy = sortBy,
                                    year = year,
                                    minRating = minRating,
                                    language = lang,
                                    page = page
                                )
                            }.getOrNull()
                        }
                        val mvDef = async {
                            runCatching {
                                api().discoverMovies(
                                    apiKey = key,
                                    originalLanguage = "ja",
                                    withGenres = finalMvGenres,
                                    sortBy = sortBy,
                                    year = year,
                                    minRating = minRating,
                                    language = lang,
                                    page = page
                                )
                            }.getOrNull()
                        }
                        val tvResp = tvDef.await()
                        val mvResp = mvDef.await()
                        if (tvResp == null && mvResp == null) {
                            error("Anime discover failed")
                        }
                        val tvItems = tvResp?.results.orEmpty().mapNotNull {
                            mapTmdbResultToMovieItem(it.copy(mediaType = "tv"), "Anime")
                        }
                        val mvItems = mvResp?.results.orEmpty().mapNotNull {
                            mapTmdbResultToMovieItem(it.copy(mediaType = "movie"), "Anime")
                        }
                        val combined = interleaveLists(tvItems, mvItems).distinctBy { it.id }
                        val tvHasMore = tvResp != null && (tvResp.page ?: page) < (tvResp.totalPages ?: page)
                        val mvHasMore = mvResp != null && (mvResp.page ?: page) < (mvResp.totalPages ?: page)
                        val maxPages = maxOf(tvResp?.totalPages ?: page, mvResp?.totalPages ?: page)
                        val totalCount = (tvResp?.totalResults ?: 0) + (mvResp?.totalResults ?: 0)
                        PaginatedMovies(
                            items = combined,
                            hasMore = tvHasMore || mvHasMore,
                            currentPage = page,
                            totalPages = maxPages,
                            totalResults = totalCount.coerceAtLeast(combined.size)
                        )
                    }
                }

                val isTv = category.contains("Series")
                val genreId = selectedGenre?.let { getGenreId(it, isTv) }
                val genreQueryString = genreId?.toString()

                if (isTv) {
                    // Arabic Series -> originalLanguage = "ar"; Foreign Series -> all world series (null)
                    val originalLanguage = if (category == "Arabic Series") "ar" else null
                    val response = api().discoverTvShows(
                        apiKey = key,
                        originalLanguage = originalLanguage,
                        withGenres = genreQueryString,
                        sortBy = sortBy,
                        year = year,
                        minRating = minRating,
                        language = lang,
                        page = page
                    )
                    val items = response.results.mapNotNull {
                        if (category == "Foreign Series" && it.originalLanguage == "ar") null
                        else mapTmdbResultToMovieItem(it, category)
                    }
                    val totalPages = response.totalPages ?: page
                    val hasMore = (response.page ?: page) < totalPages
                    return@withContext PaginatedMovies(
                        items = items,
                        hasMore = hasMore,
                        currentPage = response.page ?: page,
                        totalPages = totalPages,
                        totalResults = response.totalResults ?: items.size
                    )
                } else {
                    // Arabic Movies -> originalLanguage = "ar"; Foreign Movies -> all global movies without exception (null)
                    val originalLanguage = if (category == "Arabic Movies") "ar" else null
                    val response = api().discoverMovies(
                        apiKey = key,
                        originalLanguage = originalLanguage,
                        withGenres = genreQueryString,
                        sortBy = sortBy,
                        year = year,
                        minRating = minRating,
                        language = lang,
                        page = page
                    )
                    val items = response.results.mapNotNull {
                        if (category == "Foreign Movies" && it.originalLanguage == "ar") null
                        else mapTmdbResultToMovieItem(it, category)
                    }
                    val totalPages = response.totalPages ?: page
                    val hasMore = (response.page ?: page) < totalPages
                    return@withContext PaginatedMovies(
                        items = items,
                        hasMore = hasMore,
                        currentPage = response.page ?: page,
                        totalPages = totalPages,
                        totalResults = response.totalResults ?: items.size
                    )
                }
            } catch (e: Exception) {
                Log.e("MovieRepository", "TMDB API request failed, falling back: ${e.message}", e)
            }
        }

        val offline = if (page == 1) {
            filterOffline(OfflineCatalog.items, category, selectedGenre, sortBy, year, minRating)
        } else {
            emptyList()
        }
        return@withContext PaginatedMovies(offline, false, 1, 1, offline.size)
    }

    private fun interleaveLists(first: List<MovieItem>, second: List<MovieItem>): List<MovieItem> {
        val result = ArrayList<MovieItem>(first.size + second.size)
        val maxLen = maxOf(first.size, second.size)
        for (i in 0 until maxLen) {
            if (i < first.size) result.add(first[i])
            if (i < second.size) result.add(second[i])
        }
        return result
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
        if (canUseRemoteApi()) {
            try {
                val details = api().getTvDetails(tmdbId, getOptionalApiKey(), language = getPreferredLanguage())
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
        if (canUseRemoteApi()) {
            try {
                val lang = getPreferredLanguage()
                val response = api().getTvSeasonDetails(tmdbId, seasonNumber, getOptionalApiKey(), language = lang)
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
        if (canUseRemoteApi()) {
            try {
                val lang = getPreferredLanguage()
                val key = getOptionalApiKey()
                val response = if (movie.isTvShow) {
                    api().getSimilarTv(movie.tmdbId, key, language = lang)
                } else {
                    api().getSimilarMovies(movie.tmdbId, key, language = lang)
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
        if (!canUseRemoteApi()) return@withContext emptyList()
        return@withContext try {
            val lang = getPreferredLanguage()
            val key = getOptionalApiKey()
            val response = if (isTvShow) {
                api().getTvCredits(tmdbId, key, language = lang)
            } else {
                api().getMovieCredits(tmdbId, key, language = lang)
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
        if (!canUseRemoteApi()) return@withContext null
        return@withContext try {
            val key = getOptionalApiKey()
            val response = if (isTvShow) {
                api().getTvVideos(tmdbId, key)
            } else {
                api().getMovieVideos(tmdbId, key)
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
        val key = getOptionalApiKey()
        if (canUseRemoteApi()) {
            try {
                if (isTvShow) {
                    val tv = api().getTvDetails(tmdbId, key, language = lang)
                    val fallbackEn = if (lang == "ar" && tv.overview.isNullOrBlank()) {
                        try { api().getTvDetails(tmdbId, key, language = "en-US") } catch (_: Exception) { null }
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
                        runtimeMinutes = tv.episodeRunTime?.firstOrNull(),
                        originalLanguage = tv.originalLanguage ?: if (fallbackCategory.contains("Arabic")) "ar" else "en"
                    )
                } else {
                    val mv = api().getMovieDetails(tmdbId, key, language = lang)
                    val fallbackEn = if (lang == "ar" && mv.overview.isNullOrBlank()) {
                        try { api().getMovieDetails(tmdbId, key, language = "en-US") } catch (_: Exception) { null }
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
                        runtimeMinutes = mv.runtime,
                        originalLanguage = mv.originalLanguage ?: if (fallbackCategory.contains("Arabic")) "ar" else "en"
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
            episodesPerSeason = listOf(12, 12, 12),
            originalLanguage = result.originalLanguage ?: if (category.contains("Arabic")) "ar" else "en"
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
