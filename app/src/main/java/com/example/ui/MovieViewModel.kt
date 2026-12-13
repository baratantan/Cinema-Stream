package com.example.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.local.AppDatabase
import com.example.data.local.WatchHistoryEntity
import com.example.data.model.CastMember
import com.example.data.model.EpisodeItem
import com.example.data.model.MovieItem
import com.example.data.model.StreamingServer
import com.example.data.model.TrailerVideo
import com.example.data.remote.ArabicStreamResolver
import com.example.data.repository.HomeRailsData
import com.example.data.repository.MovieRepository
import com.example.security.AppIntegrityGuard
import com.example.security.SecureVault
import com.example.security.SecurityReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

sealed interface MovieUiState {
    object Loading : MovieUiState
    data class Success(val items: List<MovieItem>) : MovieUiState
    data class Error(val message: String) : MovieUiState
}

sealed interface HomeUiState {
    object Loading : HomeUiState
    data class Success(val rails: HomeRailsData) : HomeUiState
    data class Error(val message: String) : HomeUiState
}

class MovieViewModel(
    application: Application,
    private val repository: MovieRepository
) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences("cinema_stream_prefs", Context.MODE_PRIVATE)

    val categories = listOf(
        "All",
        "Popular Movies",
        "Trending",
        "Arabic Movies",
        "Foreign Movies",
        "Arabic Series",
        "Foreign Series",
        "Anime"
    )

    val genres = listOf(
        "Action",
        "Romance",
        "History",
        "Comedy",
        "Sci-Fi",
        "Drama",
        "Mystery"
    )

    val streamingServers = listOf(
        StreamingServer(
            name = "سيرفر ١ (VidSrc TO)",
            baseUrl = "https://vidsrc.to/embed",
            isMoviePattern = "{baseUrl}/movie/{id}",
            isTvPattern = "{baseUrl}/tv/{id}/{season}/{episode}"
        ),
        StreamingServer(
            name = "سيرفر ٢ (VidSrc ME)",
            baseUrl = "https://vidsrc.me/embed",
            isMoviePattern = "{baseUrl}/movie?tmdb={id}",
            isTvPattern = "{baseUrl}/tv?tmdb={id}&season={season}&episode={episode}"
        ),
        StreamingServer(
            name = "سيرفر ٣ (Embed SU)",
            baseUrl = "https://embed.su/embed",
            isMoviePattern = "{baseUrl}/movie/{id}",
            isTvPattern = "{baseUrl}/tv/{id}/{season}/{episode}"
        ),
        StreamingServer(
            name = "سيرفر ٤ (AutoEmbed)",
            baseUrl = "https://autoembed.co",
            isMoviePattern = "{baseUrl}/movie/tmdb/{id}",
            isTvPattern = "{baseUrl}/tv/tmdb/{id}-{season}-{episode}"
        ),
        StreamingServer(
            name = "سيرفر ٥ (VidSrc CC)",
            baseUrl = "https://vidsrc.cc/v2/embed",
            isMoviePattern = "{baseUrl}/movie/{id}",
            isTvPattern = "{baseUrl}/tv/{id}/{season}/{episode}"
        ),
        StreamingServer(
            name = "سيرفر ٦ (MultiEmbed)",
            baseUrl = "https://multiembed.to",
            isMoviePattern = "{baseUrl}/?video_id={id}&tmdb=1",
            isTvPattern = "{baseUrl}/?video_id={id}&tmdb=1&s={season}&e={episode}"
        )
    )

    // --- Home State ---
    private val _homeCategoryFilter = MutableStateFlow("All")
    val homeCategoryFilter: StateFlow<String> = _homeCategoryFilter.asStateFlow()

    private val _homeUiState = MutableStateFlow<HomeUiState>(HomeUiState.Loading)
    val homeUiState: StateFlow<HomeUiState> = _homeUiState.asStateFlow()

    private val _isRefreshingHome = MutableStateFlow(false)
    val isRefreshingHome: StateFlow<Boolean> = _isRefreshingHome.asStateFlow()

    // --- Explore & Search State ---
    private val _currentCategory = MutableStateFlow("All")
    val currentCategory: StateFlow<String> = _currentCategory.asStateFlow()

    private val _selectedGenre = MutableStateFlow<String?>(null)
    val selectedGenre: StateFlow<String?> = _selectedGenre.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _sortBy = MutableStateFlow("popularity.desc")
    val sortBy: StateFlow<String> = _sortBy.asStateFlow()

    private val _selectedYear = MutableStateFlow<Int?>(null)
    val selectedYear: StateFlow<Int?> = _selectedYear.asStateFlow()

    private val _minRating = MutableStateFlow<Double?>(null)
    val minRating: StateFlow<Double?> = _minRating.asStateFlow()

    private val _explorePage = MutableStateFlow(1)
    private val _exploreItems = MutableStateFlow<List<MovieItem>>(emptyList())
    private val _isExploreLoading = MutableStateFlow(false)
    val isExploreLoading: StateFlow<Boolean> = _isExploreLoading.asStateFlow()
    private val _isLoadingMore = MutableStateFlow(false)
    val isLoadingMore: StateFlow<Boolean> = _isLoadingMore.asStateFlow()
    private val _hasMorePages = MutableStateFlow(true)
    val hasMorePages: StateFlow<Boolean> = _hasMorePages.asStateFlow()
    private val _exploreError = MutableStateFlow<String?>(null)
    val exploreError: StateFlow<String?> = _exploreError.asStateFlow()

    val exploreItems: StateFlow<List<MovieItem>> = _exploreItems.asStateFlow()

    private val _recentSearches = MutableStateFlow(loadRecentSearches())
    val recentSearches: StateFlow<List<String>> = _recentSearches.asStateFlow()

    // --- Dedicated Category Page State (Multi-page full catalog per section) ---
    private val _categoryPageKey = MutableStateFlow("Foreign Movies")
    val categoryPageKey: StateFlow<String> = _categoryPageKey.asStateFlow()

    private val _categoryPageItems = MutableStateFlow<List<MovieItem>>(emptyList())
    val categoryPageItems: StateFlow<List<MovieItem>> = _categoryPageItems.asStateFlow()

    private val _isCategoryPageLoading = MutableStateFlow(false)
    val isCategoryPageLoading: StateFlow<Boolean> = _isCategoryPageLoading.asStateFlow()

    private val _isCategoryPageLoadingMore = MutableStateFlow(false)
    val isCategoryPageLoadingMore: StateFlow<Boolean> = _isCategoryPageLoadingMore.asStateFlow()

    private val _categoryPageHasMore = MutableStateFlow(true)
    val categoryPageHasMore: StateFlow<Boolean> = _categoryPageHasMore.asStateFlow()

    private val _categoryPageCurrent = MutableStateFlow(1)
    val categoryPageCurrent: StateFlow<Int> = _categoryPageCurrent.asStateFlow()

    private val _categoryPageTotal = MutableStateFlow(1)
    val categoryPageTotal: StateFlow<Int> = _categoryPageTotal.asStateFlow()

    private val _categoryPageTotalResults = MutableStateFlow(0)
    val categoryPageTotalResults: StateFlow<Int> = _categoryPageTotalResults.asStateFlow()

    private val _categoryPageError = MutableStateFlow<String?>(null)
    val categoryPageError: StateFlow<String?> = _categoryPageError.asStateFlow()

    private val _categoryPageGenre = MutableStateFlow<String?>(null)
    val categoryPageGenre: StateFlow<String?> = _categoryPageGenre.asStateFlow()

    private val _categoryPageSortBy = MutableStateFlow("popularity.desc")
    val categoryPageSortBy: StateFlow<String> = _categoryPageSortBy.asStateFlow()

    private val _categoryPageYear = MutableStateFlow<Int?>(null)
    val categoryPageYear: StateFlow<Int?> = _categoryPageYear.asStateFlow()

    private val _categoryPageMinRating = MutableStateFlow<Double?>(null)
    val categoryPageMinRating: StateFlow<Double?> = _categoryPageMinRating.asStateFlow()

    private val _categoryPageSearchQuery = MutableStateFlow("")
    val categoryPageSearchQuery: StateFlow<String> = _categoryPageSearchQuery.asStateFlow()

    private var categoryPageLoadJob: Job? = null

    private val arabicStreamResolver = ArabicStreamResolver()
    private var arabicResolveJob: Job? = null

    private val _arabicResolvedServers = MutableStateFlow<List<StreamingServer>>(emptyList())
    private val _isResolvingArabicStreams = MutableStateFlow(false)
    val isResolvingArabicStreams: StateFlow<Boolean> = _isResolvingArabicStreams.asStateFlow()

    private val _arabicResolutionNote = MutableStateFlow<String?>(null)
    val arabicResolutionNote: StateFlow<String?> = _arabicResolutionNote.asStateFlow()

    // --- Player & Detail State ---
    private val savedServerIndex = prefs.getInt("default_server_index", 0).coerceIn(0, streamingServers.lastIndex)
    private val _selectedServer = MutableStateFlow(streamingServers[savedServerIndex])
    val selectedServer: StateFlow<StreamingServer> = _selectedServer.asStateFlow()

    private val _selectedMovie = MutableStateFlow<MovieItem?>(null)
    val selectedMovie: StateFlow<MovieItem?> = _selectedMovie.asStateFlow()

    val activeStreamingServers: StateFlow<List<StreamingServer>> = combine(
        _selectedMovie,
        _arabicResolvedServers
    ) { movie, arabicServers ->
        if (movie != null && ArabicStreamResolver.isArabicContent(movie)) {
            arabicServers + streamingServers
        } else {
            streamingServers
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), streamingServers)

    private val _tvSeasonsCount = MutableStateFlow(1)
    val tvSeasonsCount: StateFlow<Int> = _tvSeasonsCount.asStateFlow()

    private val _tvEpisodesInSeasons = MutableStateFlow<List<Int>>(listOf(10))
    val tvEpisodesInSeasons: StateFlow<List<Int>> = _tvEpisodesInSeasons.asStateFlow()

    private val _seasonEpisodes = MutableStateFlow<List<EpisodeItem>>(emptyList())
    val seasonEpisodes: StateFlow<List<EpisodeItem>> = _seasonEpisodes.asStateFlow()

    private val _isEpisodesLoading = MutableStateFlow(false)
    val isEpisodesLoading: StateFlow<Boolean> = _isEpisodesLoading.asStateFlow()

    private val _similarMovies = MutableStateFlow<List<MovieItem>>(emptyList())
    val similarMovies: StateFlow<List<MovieItem>> = _similarMovies.asStateFlow()

    private val _castMembers = MutableStateFlow<List<CastMember>>(emptyList())
    val castMembers: StateFlow<List<CastMember>> = _castMembers.asStateFlow()

    private val _trailerVideo = MutableStateFlow<TrailerVideo?>(null)
    val trailerVideo: StateFlow<TrailerVideo?> = _trailerVideo.asStateFlow()

    private val _isPlayingTrailer = MutableStateFlow(false)
    val isPlayingTrailer: StateFlow<Boolean> = _isPlayingTrailer.asStateFlow()

    private val _currentSeason = MutableStateFlow(1)
    val currentSeason: StateFlow<Int> = _currentSeason.asStateFlow()

    private val _currentEpisode = MutableStateFlow(1)
    val currentEpisode: StateFlow<Int> = _currentEpisode.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    val watchlist: StateFlow<List<WatchHistoryEntity>> = repository.watchlist
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val watchHistory: StateFlow<List<WatchHistoryEntity>> = repository.watchHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _refreshTrigger = MutableStateFlow(0)

    @OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
    val uiState: StateFlow<MovieUiState> = combine(
        _homeCategoryFilter,
        _refreshTrigger
    ) { category, _ -> category }
        .flatMapLatest { category ->
            flow {
                if (category == "All") {
                    val current = _homeUiState.value
                    if (current is HomeUiState.Success) {
                        emit(MovieUiState.Success(current.rails.featured))
                    } else {
                        emit(MovieUiState.Loading)
                    }
                } else {
                    emit(MovieUiState.Loading)
                    try {
                        val page1 = repository.fetchCategoryPage(category, page = 1).items
                        val page2 = repository.fetchCategoryPage(category, page = 2).items
                        val combined = (page1 + page2).distinctBy { it.id }
                        emit(MovieUiState.Success(combined))
                    } catch (e: Exception) {
                        emit(MovieUiState.Error(e.message ?: "حدث خطأ غير متوقع"))
                    }
                }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), MovieUiState.Loading)

    init {
        refreshHome()
        observeExploreFilters()
    }

    @OptIn(FlowPreview::class)
    private fun observeExploreFilters() {
        viewModelScope.launch {
            combine<Any?, ExploreFilterParams>(
                _currentCategory,
                _selectedGenre,
                _searchQuery.debounce(350),
                _sortBy,
                _selectedYear,
                _minRating,
                _refreshTrigger
            ) { values ->
                val cat = values[0] as String
                val genre = values[1] as String?
                val query = values[2] as String
                val sort = values[3] as String
                val year = values[4] as Int?
                val rating = values[5] as Double?
                ExploreFilterParams(cat, genre, query, sort, year, rating)
            }.collectLatest { params ->
                loadExplorePage(params, page = 1, append = false)
            }
        }
    }

    private data class ExploreFilterParams(
        val category: String,
        val genre: String?,
        val query: String,
        val sortBy: String,
        val year: Int?,
        val minRating: Double?
    )

    private suspend fun loadExplorePage(params: ExploreFilterParams, page: Int, append: Boolean) {
        if (append) {
            _isLoadingMore.value = true
        } else {
            _isExploreLoading.value = true
            _exploreError.value = null
            _explorePage.value = 1
            _hasMorePages.value = true
        }

        try {
            val q = params.query.takeIf { it.isNotBlank() }
            val result = repository.fetchCategoryPage(
                category = params.category,
                selectedGenre = params.genre,
                searchQuery = q,
                sortBy = params.sortBy,
                year = params.year,
                minRating = params.minRating,
                page = page
            )
            val items = result.items
            if (append) {
                val combined = (_exploreItems.value + items).distinctBy { it.id }
                _exploreItems.value = combined
                _hasMorePages.value = result.hasMore && items.isNotEmpty()
            } else {
                _exploreItems.value = items
                _hasMorePages.value = result.hasMore
            }
            _explorePage.value = page
        } catch (e: Exception) {
            if (!append) {
                _exploreError.value = e.message ?: "تعذر تحميل النتائج"
            }
        } finally {
            _isExploreLoading.value = false
            _isLoadingMore.value = false
        }
    }

    fun loadMoreExplore() {
        if (_isExploreLoading.value || _isLoadingMore.value || !_hasMorePages.value) return
        val nextPage = _explorePage.value + 1
        val params = ExploreFilterParams(
            category = _currentCategory.value,
            genre = _selectedGenre.value,
            query = _searchQuery.value,
            sortBy = _sortBy.value,
            year = _selectedYear.value,
            minRating = _minRating.value
        )
        viewModelScope.launch {
            loadExplorePage(params, page = nextPage, append = true)
        }
    }

    fun refreshHome(isUserPull: Boolean = false) {
        viewModelScope.launch {
            if (isUserPull && _homeUiState.value is HomeUiState.Success) {
                _isRefreshingHome.value = true
            } else {
                _homeUiState.value = HomeUiState.Loading
            }
            try {
                val rails = repository.fetchHomeRails()
                _homeUiState.value = HomeUiState.Success(rails)
                _refreshTrigger.value += 1
            } catch (e: Exception) {
                if (!isUserPull || _homeUiState.value !is HomeUiState.Success) {
                    _homeUiState.value = HomeUiState.Error(e.message ?: "تعذر الاتصال بالخادم")
                }
            } finally {
                _isRefreshingHome.value = false
            }
        }
    }

    fun retryExplore() {
        _refreshTrigger.value += 1
    }

    fun setHomeCategoryFilter(category: String) {
        _homeCategoryFilter.value = category
    }

    fun setCategory(category: String) {
        _currentCategory.value = category
        _selectedGenre.value = null
    }

    fun selectGenre(genre: String?) {
        _selectedGenre.value = genre
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun commitSearchQuery(query: String) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        val current = _recentSearches.value.toMutableList()
        current.remove(clean)
        current.add(0, clean)
        val updated = current.take(8)
        _recentSearches.value = updated
        saveRecentSearches(updated)
    }

    fun removeRecentSearch(query: String) {
        val updated = _recentSearches.value.filterNot { it == query }
        _recentSearches.value = updated
        saveRecentSearches(updated)
    }

    fun clearRecentSearches() {
        _recentSearches.value = emptyList()
        saveRecentSearches(emptyList())
    }

    fun setSortBy(sort: String) {
        _sortBy.value = sort
    }

    fun setSelectedYear(year: Int?) {
        _selectedYear.value = year
    }

    fun setMinRating(rating: Double?) {
        _minRating.value = rating
    }

    fun resetExploreFilters() {
        _currentCategory.value = "All"
        _selectedGenre.value = null
        _searchQuery.value = ""
        _sortBy.value = "popularity.desc"
        _selectedYear.value = null
        _minRating.value = null
    }

    fun openCategoryInExplore(category: String) {
        _currentCategory.value = category
        _selectedGenre.value = null
        _searchQuery.value = ""
        _minRating.value = null
    }

    fun getCategoryArabicTitle(categoryKey: String): String = when (categoryKey) {
        "Popular Movies" -> "الأفلام الشائعة الآن"
        "Trending" -> "الأكثر مشاهدة اليوم"
        "Arabic Movies" -> "الأفلام العربية"
        "Foreign Movies" -> "الأفلام الأجنبية"
        "Arabic Series" -> "المسلسلات العربية"
        "Foreign Series" -> "المسلسلات الأجنبية"
        "Anime" -> "الأنمي والكرتون"
        else -> "جميع الأعمال"
    }

    fun openCategoryPage(categoryKey: String) {
        val isNewCategory = _categoryPageKey.value != categoryKey || _categoryPageItems.value.isEmpty()
        _categoryPageKey.value = categoryKey
        if (isNewCategory) {
            _categoryPageGenre.value = null
            _categoryPageSortBy.value = "popularity.desc"
            _categoryPageYear.value = null
            _categoryPageMinRating.value = null
            _categoryPageSearchQuery.value = ""
            loadCategoryPageBatch(reset = true)
        }
    }

    fun setCategoryPageGenre(genre: String?) {
        _categoryPageGenre.value = genre
        loadCategoryPageBatch(reset = true)
    }

    fun setCategoryPageSortBy(sort: String) {
        _categoryPageSortBy.value = sort
        loadCategoryPageBatch(reset = true)
    }

    fun setCategoryPageYear(year: Int?) {
        _categoryPageYear.value = year
        loadCategoryPageBatch(reset = true)
    }

    fun setCategoryPageMinRating(rating: Double?) {
        _categoryPageMinRating.value = rating
        loadCategoryPageBatch(reset = true)
    }

    fun setCategoryPageSearchQuery(query: String) {
        _categoryPageSearchQuery.value = query
        loadCategoryPageBatch(reset = true)
    }

    fun resetCategoryPageFilters() {
        _categoryPageGenre.value = null
        _categoryPageSortBy.value = "popularity.desc"
        _categoryPageYear.value = null
        _categoryPageMinRating.value = null
        _categoryPageSearchQuery.value = ""
        loadCategoryPageBatch(reset = true)
    }

    fun retryCategoryPage() {
        loadCategoryPageBatch(reset = true)
    }

    fun loadMoreCategoryPage() {
        if (_isCategoryPageLoading.value || _isCategoryPageLoadingMore.value || !_categoryPageHasMore.value) return
        loadCategoryPageBatch(reset = false)
    }

    private fun loadCategoryPageBatch(reset: Boolean) {
        if (reset) {
            categoryPageLoadJob?.cancel()
            _isCategoryPageLoading.value = true
            _isCategoryPageLoadingMore.value = false
            _categoryPageError.value = null
            _categoryPageCurrent.value = 0
            _categoryPageHasMore.value = true
        } else {
            _isCategoryPageLoadingMore.value = true
        }

        val category = _categoryPageKey.value
        val genre = _categoryPageGenre.value
        val sort = _categoryPageSortBy.value
        val year = _categoryPageYear.value
        val rating = _categoryPageMinRating.value
        val query = _categoryPageSearchQuery.value.takeIf { it.isNotBlank() }
        val startPage = if (reset) 1 else _categoryPageCurrent.value + 1

        categoryPageLoadJob = viewModelScope.launch {
            try {
                // Fetch 2 pages concurrently per batch so each dedicated category page populates richly and fast
                val batchResult = supervisorScope {
                    val page1Def = async {
                        repository.fetchCategoryPage(
                            category = category,
                            selectedGenre = genre,
                            searchQuery = query,
                            sortBy = sort,
                            year = year,
                            minRating = rating,
                            page = startPage
                        )
                    }
                    val p1 = page1Def.await()
                    val p2 = if (p1.hasMore) {
                        runCatching {
                            repository.fetchCategoryPage(
                                category = category,
                                selectedGenre = genre,
                                searchQuery = query,
                                sortBy = sort,
                                year = year,
                                minRating = rating,
                                page = startPage + 1
                            )
                        }.getOrNull()
                    } else null

                    val combinedNew = if (p2 != null) {
                        (p1.items + p2.items).distinctBy { it.id }
                    } else {
                        p1.items
                    }
                    val lastPage = p2?.currentPage ?: p1.currentPage
                    val totalPages = p2?.totalPages ?: p1.totalPages
                    val totalResults = p2?.totalResults ?: p1.totalResults
                    val hasMore = p2?.hasMore ?: p1.hasMore

                    Triple(
                        combinedNew,
                        Triple(lastPage, totalPages, totalResults),
                        hasMore
                    )
                }

                val newItems = batchResult.first
                val (lastPage, totalPages, totalResults) = batchResult.second
                val hasMore = batchResult.third

                if (reset) {
                    _categoryPageItems.value = newItems
                    _categoryPageHasMore.value = hasMore
                } else {
                    val merged = (_categoryPageItems.value + newItems).distinctBy { it.id }
                    _categoryPageItems.value = merged
                    _categoryPageHasMore.value = hasMore && newItems.isNotEmpty()
                }
                _categoryPageCurrent.value = lastPage
                _categoryPageTotal.value = totalPages
                _categoryPageTotalResults.value = totalResults
            } catch (e: Exception) {
                if (reset) {
                    _categoryPageError.value = e.message ?: "تعذر تحميل محتوى القسم"
                }
            } finally {
                _isCategoryPageLoading.value = false
                _isCategoryPageLoadingMore.value = false
            }
        }
    }

    fun pickRandomMovie(): MovieItem? {
        val pool = when (val home = _homeUiState.value) {
            is HomeUiState.Success -> {
                (home.rails.popularMovies +
                    home.rails.trending +
                    home.rails.arabicMovies +
                    home.rails.foreignMovies +
                    home.rails.arabicSeries +
                    home.rails.foreignSeries +
                    home.rails.anime).distinctBy { it.id }
            }
            else -> repository.getOfflineCatalog()
        }.ifEmpty { repository.getOfflineCatalog() }

        val currentId = _selectedMovie.value?.id
        val candidates = pool.filterNot { it.id == currentId }.ifEmpty { pool }
        return candidates.randomOrNull()
    }

    private fun loadRecentSearches(): List<String> {
        val raw = prefs.getString("recent_searches", "") ?: ""
        return if (raw.isBlank()) emptyList() else raw.split("||").filter { it.isNotBlank() }
    }

    private fun saveRecentSearches(items: List<String>) {
        prefs.edit().putString("recent_searches", items.joinToString("||")).apply()
    }

    fun selectMovie(movie: MovieItem?) {
        _selectedMovie.value = movie
        _isPlaying.value = false
        _isPlayingTrailer.value = false
        _similarMovies.value = emptyList()
        _seasonEpisodes.value = emptyList()
        _castMembers.value = emptyList()
        _trailerVideo.value = null
        _arabicResolvedServers.value = emptyList()
        _arabicResolutionNote.value = null
        arabicResolveJob?.cancel()

        if (movie != null) {
            _currentSeason.value = 1
            _currentEpisode.value = 1

            if (!ArabicStreamResolver.isArabicContent(movie)) {
                _isResolvingArabicStreams.value = false
                if (_selectedServer.value.isArabicSource) {
                    _selectedServer.value = streamingServers[getDefaultServerIndex()]
                }
            } else if (!movie.isTvShow) {
                resolveArabicStreamsIfNeeded(movie, 1, 1)
            }

            viewModelScope.launch {
                _similarMovies.value = repository.fetchSimilarItems(movie)
            }
            viewModelScope.launch {
                _castMembers.value = repository.fetchCastMembers(movie.tmdbId, movie.isTvShow)
            }
            viewModelScope.launch {
                _trailerVideo.value = repository.fetchTrailerVideo(movie.tmdbId, movie.isTvShow)
            }
            viewModelScope.launch {
                val enriched = repository.fetchMovieFullDetails(movie.tmdbId, movie.isTvShow, movie.category)
                if (enriched != null && _selectedMovie.value?.tmdbId == movie.tmdbId) {
                    _selectedMovie.value = enriched
                    if (ArabicStreamResolver.isArabicContent(enriched) &&
                        (enriched.originalTitle != movie.originalTitle ||
                            enriched.releaseDate != movie.releaseDate ||
                            _arabicResolvedServers.value.isEmpty())
                    ) {
                        resolveArabicStreamsIfNeeded(enriched, _currentSeason.value, _currentEpisode.value)
                    }
                }
            }

            if (movie.isTvShow) {
                viewModelScope.launch {
                    val details = repository.getShowDetails(movie.tmdbId)
                    _tvSeasonsCount.value = details.first
                    _tvEpisodesInSeasons.value = details.second

                    val progressId = "${movie.tmdbId}_tv"
                    val history = repository.observeWatchHistoryById(progressId).firstOrNull()
                    val targetSeason = history?.lastWatchedSeason?.coerceIn(1, details.first) ?: 1
                    val maxEp = details.second.getOrNull(targetSeason - 1) ?: 10
                    val targetEpisode = history?.lastWatchedEpisode?.coerceIn(1, maxEp) ?: 1

                    _currentSeason.value = targetSeason
                    _currentEpisode.value = targetEpisode
                    loadSeasonEpisodes(movie.tmdbId, targetSeason, maxEp)
                    val latestMovie = _selectedMovie.value ?: movie
                    if (ArabicStreamResolver.isArabicContent(latestMovie)) {
                        resolveArabicStreamsIfNeeded(latestMovie, targetSeason, targetEpisode)
                    }
                }
            } else {
                viewModelScope.launch {
                    val progressId = movie.tmdbId.toString()
                    val history = repository.observeWatchHistoryById(progressId).firstOrNull()
                    if (history != null) {
                        _currentSeason.value = history.lastWatchedSeason
                        _currentEpisode.value = history.lastWatchedEpisode
                    }
                }
            }
        } else {
            _isResolvingArabicStreams.value = false
        }
    }

    fun resumeMovie(movie: MovieItem, season: Int, episode: Int) {
        _selectedMovie.value = movie
        _currentSeason.value = season
        _currentEpisode.value = episode
        _isPlayingTrailer.value = false
        _isPlaying.value = true
        _castMembers.value = emptyList()
        _trailerVideo.value = null
        _arabicResolvedServers.value = emptyList()
        _arabicResolutionNote.value = null

        if (ArabicStreamResolver.isArabicContent(movie)) {
            resolveArabicStreamsIfNeeded(movie, season, episode)
        } else if (_selectedServer.value.isArabicSource) {
            _selectedServer.value = streamingServers[getDefaultServerIndex()]
        }

        viewModelScope.launch {
            _similarMovies.value = repository.fetchSimilarItems(movie)
        }
        viewModelScope.launch {
            _castMembers.value = repository.fetchCastMembers(movie.tmdbId, movie.isTvShow)
        }
        viewModelScope.launch {
            _trailerVideo.value = repository.fetchTrailerVideo(movie.tmdbId, movie.isTvShow)
        }

        if (movie.isTvShow) {
            viewModelScope.launch {
                val details = repository.getShowDetails(movie.tmdbId)
                _tvSeasonsCount.value = details.first
                _tvEpisodesInSeasons.value = details.second
                val maxEp = details.second.getOrNull(season - 1) ?: 10
                loadSeasonEpisodes(movie.tmdbId, season, maxEp)
            }
        }

        viewModelScope.launch {
            val enriched = repository.fetchMovieFullDetails(movie.tmdbId, movie.isTvShow, movie.category)
            if (enriched != null && _selectedMovie.value?.tmdbId == movie.tmdbId) {
                _selectedMovie.value = enriched
                if (ArabicStreamResolver.isArabicContent(enriched) &&
                    (enriched.originalTitle != movie.originalTitle || _arabicResolvedServers.value.isEmpty())
                ) {
                    resolveArabicStreamsIfNeeded(enriched, season, episode)
                }
            }
        }

        viewModelScope.launch {
            repository.saveWatchProgress(
                tmdbId = movie.tmdbId,
                title = movie.title,
                posterPath = movie.posterPath,
                category = movie.category,
                isTvShow = movie.isTvShow,
                season = season,
                episode = episode
            )
        }
    }

    fun openFromLibrary(entity: WatchHistoryEntity, onReady: (MovieItem) -> Unit) {
        val fallback = MovieItem(
            id = entity.id,
            tmdbId = entity.tmdbId,
            title = entity.title,
            originalTitle = "",
            overview = "عمل مضاف إلى مكتبتك الخاصة.",
            posterPath = entity.posterPath,
            backdropPath = entity.posterPath,
            category = entity.category,
            genres = listOf("Drama"),
            rating = 8.0,
            releaseDate = "",
            isTvShow = entity.isTvShow,
            isArabic = entity.category.contains("Arabic")
        )
        selectMovie(fallback)
        onReady(fallback)
    }

    private fun resolveArabicStreamsIfNeeded(movie: MovieItem, season: Int, episode: Int) {
        arabicResolveJob?.cancel()
        if (!ArabicStreamResolver.isArabicContent(movie)) {
            _arabicResolvedServers.value = emptyList()
            _isResolvingArabicStreams.value = false
            _arabicResolutionNote.value = null
            return
        }

        _isResolvingArabicStreams.value = true
        _arabicResolutionNote.value = "جاري البحث بالاسم العربي الأصلي وسنة الإنتاج..."
        arabicResolveJob = viewModelScope.launch {
            try {
                val result = arabicStreamResolver.resolveForArabicContent(
                    movie = movie,
                    season = season,
                    episode = episode
                )
                if (_selectedMovie.value?.tmdbId != movie.tmdbId) return@launch
                _arabicResolvedServers.value = result.arabicServers
                _arabicResolutionNote.value = result.statusNote
                if (result.arabicServers.isNotEmpty()) {
                    _selectedServer.value = result.arabicServers.first()
                }
            } finally {
                if (_selectedMovie.value?.tmdbId == movie.tmdbId) {
                    _isResolvingArabicStreams.value = false
                }
            }
        }
    }

    fun retryArabicStreamResolution() {
        val movie = _selectedMovie.value ?: return
        resolveArabicStreamsIfNeeded(movie, _currentSeason.value, _currentEpisode.value)
    }

    private fun loadSeasonEpisodes(tmdbId: Int, seasonNumber: Int, fallbackCount: Int) {
        viewModelScope.launch {
            _isEpisodesLoading.value = true
            _seasonEpisodes.value = repository.fetchSeasonEpisodes(tmdbId, seasonNumber, fallbackCount)
            _isEpisodesLoading.value = false
        }
    }

    fun setSeason(season: Int) {
        _currentSeason.value = season
        _currentEpisode.value = 1
        val movie = _selectedMovie.value ?: return
        val maxEp = _tvEpisodesInSeasons.value.getOrNull(season - 1) ?: 10
        loadSeasonEpisodes(movie.tmdbId, season, maxEp)
        if (ArabicStreamResolver.isArabicContent(movie)) {
            resolveArabicStreamsIfNeeded(movie, season, 1)
        }
    }

    fun setEpisode(episode: Int) {
        _currentEpisode.value = episode
        val movie = _selectedMovie.value ?: return
        if (ArabicStreamResolver.isArabicContent(movie)) {
            resolveArabicStreamsIfNeeded(movie, _currentSeason.value, episode)
        }
    }

    val hasNextEpisode: StateFlow<Boolean> = combine(
        _selectedMovie,
        _currentSeason,
        _currentEpisode,
        _tvSeasonsCount,
        _tvEpisodesInSeasons
    ) { movie, season, episode, totalSeasons, epsPerSeason ->
        if (movie == null || !movie.isTvShow) return@combine false
        val maxEpInSeason = epsPerSeason.getOrNull(season - 1) ?: 10
        episode < maxEpInSeason || season < totalSeasons
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    fun nextEpisode(): Boolean {
        val movie = _selectedMovie.value ?: return false
        if (!movie.isTvShow) return false
        val maxEpInSeason = _tvEpisodesInSeasons.value.getOrNull(_currentSeason.value - 1) ?: 10
        return if (_currentEpisode.value < maxEpInSeason) {
            _currentEpisode.value += 1
            if (ArabicStreamResolver.isArabicContent(movie)) {
                resolveArabicStreamsIfNeeded(movie, _currentSeason.value, _currentEpisode.value)
            }
            startPlaying()
            true
        } else if (_currentSeason.value < _tvSeasonsCount.value) {
            val nextSeason = _currentSeason.value + 1
            _currentSeason.value = nextSeason
            _currentEpisode.value = 1
            val nextMaxEp = _tvEpisodesInSeasons.value.getOrNull(nextSeason - 1) ?: 10
            loadSeasonEpisodes(movie.tmdbId, nextSeason, nextMaxEp)
            if (ArabicStreamResolver.isArabicContent(movie)) {
                resolveArabicStreamsIfNeeded(movie, nextSeason, 1)
            }
            startPlaying()
            true
        } else {
            false
        }
    }

    fun selectServer(server: StreamingServer) {
        _selectedServer.value = server
    }

    fun setDefaultServerIndex(index: Int) {
        val safeIdx = index.coerceIn(0, streamingServers.lastIndex)
        prefs.edit().putInt("default_server_index", safeIdx).apply()
        _selectedServer.value = streamingServers[safeIdx]
    }

    fun getDefaultServerIndex(): Int =
        prefs.getInt("default_server_index", 0).coerceIn(0, streamingServers.lastIndex)

    fun startPlaying() {
        _isPlayingTrailer.value = false
        _isPlaying.value = true
        val movie = _selectedMovie.value ?: return
        viewModelScope.launch {
            repository.saveWatchProgress(
                tmdbId = movie.tmdbId,
                title = movie.title,
                posterPath = movie.posterPath,
                category = movie.category,
                isTvShow = movie.isTvShow,
                season = _currentSeason.value,
                episode = _currentEpisode.value
            )
        }
    }

    fun startPlayingTrailer() {
        if (_trailerVideo.value != null) {
            _isPlayingTrailer.value = true
            _isPlaying.value = true
        }
    }

    fun stopPlaying() {
        _isPlaying.value = false
        _isPlayingTrailer.value = false
    }

    fun toggleWatchlist(movie: MovieItem) {
        viewModelScope.launch {
            repository.toggleWatchlist(movie)
        }
    }

    fun isBookmarked(movie: MovieItem): Flow<Boolean> {
        val id = if (movie.isTvShow) "${movie.tmdbId}_tv" else movie.tmdbId.toString()
        return repository.observeWatchHistoryById(id).map { it?.isWatchlist == true }
    }

    fun getOfflineCatalog(): List<MovieItem> = repository.getOfflineCatalog()

    fun removeFromWatchlist(id: String) {
        viewModelScope.launch {
            repository.removeFromWatchlistOnly(id)
        }
    }

    fun deleteHistoryItem(id: String) {
        viewModelScope.launch {
            repository.removeWatchHistory(id)
        }
    }

    fun clearWatchHistory() {
        viewModelScope.launch {
            repository.clearAllHistory()
        }
    }

    // --- Settings, Preferences, Developer Mode & Keys ---
    private fun decryptKey(rawKey: String): String {
        val trimmed = rawKey.trim()
        if (trimmed.isEmpty()) return ""
        try {
            val decodedBytes = android.util.Base64.decode(trimmed, android.util.Base64.DEFAULT)
            val decodedStr = String(decodedBytes, Charsets.UTF_8).trim()
            if (decodedStr.isNotEmpty() && decodedStr.all { it.code in 32..126 }) {
                return decodedStr
            }
        } catch (e: Exception) {
            // ignore
        }
        return trimmed
    }

    private val _isDeveloperMode = MutableStateFlow(prefs.getBoolean("developer_mode_unlocked", false))
    val isDeveloperMode: StateFlow<Boolean> = _isDeveloperMode.asStateFlow()

    fun unlockDeveloperMode() {
        _isDeveloperMode.value = true
        prefs.edit().putBoolean("developer_mode_unlocked", true).apply()
    }

    fun lockDeveloperMode() {
        _isDeveloperMode.value = false
        prefs.edit().putBoolean("developer_mode_unlocked", false).apply()
    }

    val overrideTmdbBaseUrl = MutableStateFlow(SecureVault.getDecryptedString(prefs, "override_tmdb_base_url"))
    val overrideTmdbApiKey = MutableStateFlow(SecureVault.getDecryptedString(prefs, "override_tmdb_api_key"))
    val overrideAdsterraBannerKey = MutableStateFlow(SecureVault.getDecryptedString(prefs, "override_adsterra_banner_key"))
    val overrideAdsterraBannerDomain = MutableStateFlow(SecureVault.getDecryptedString(prefs, "override_adsterra_banner_domain"))
    val overrideAdsterraSmartLink = MutableStateFlow(SecureVault.getDecryptedString(prefs, "override_adsterra_smart_link"))
    val overrideAdsterraBannerWidth = MutableStateFlow(prefs.getString("override_adsterra_banner_width", "300") ?: "300")
    val overrideAdsterraBannerHeight = MutableStateFlow(prefs.getString("override_adsterra_banner_height", "250") ?: "250")

    fun getEffectiveTmdbBaseUrl(): String = repository.getTmdbBaseUrl()

    fun isTmdbProxyActive(): Boolean = repository.isProxyActive()

    fun getSecurityReport(): SecurityReport = AppIntegrityGuard.evaluate(getApplication())

    fun getAdsterraBannerKey(): String {
        val override = overrideAdsterraBannerKey.value
        if (override.isNotBlank()) return override.trim()
        return decryptKey(BuildConfig.ADSTERRA_BANNER_KEY)
    }

    fun getAdsterraBannerDomain(): String {
        val override = overrideAdsterraBannerDomain.value
        if (override.isNotBlank()) return override.trim()
        return decryptKey(BuildConfig.ADSTERRA_BANNER_DOMAIN)
    }

    fun getAdsterraBannerWidth(): Int {
        val override = overrideAdsterraBannerWidth.value
        if (override.isNotBlank()) return override.toIntOrNull() ?: 300
        return try { BuildConfig.ADSTERRA_BANNER_WIDTH.toInt() } catch (e: Exception) { 300 }
    }

    fun getAdsterraBannerHeight(): Int {
        val override = overrideAdsterraBannerHeight.value
        if (override.isNotBlank()) return override.toIntOrNull() ?: 250
        return try { BuildConfig.ADSTERRA_BANNER_HEIGHT.toInt() } catch (e: Exception) { 250 }
    }

    fun getAdsterraSmartLink(): String {
        val override = overrideAdsterraSmartLink.value
        if (override.isNotBlank()) return override.trim()
        return decryptKey(BuildConfig.ADSTERRA_SMART_LINK)
    }

    fun saveKeysOverrides(
        tmdbKey: String,
        bannerKey: String,
        bannerDomain: String,
        smartLink: String,
        bannerWidth: String = "300",
        bannerHeight: String = "250",
        tmdbBaseUrl: String = overrideTmdbBaseUrl.value
    ) {
        SecureVault.putEncryptedString(prefs, "override_tmdb_base_url", tmdbBaseUrl)
        SecureVault.putEncryptedString(prefs, "override_tmdb_api_key", tmdbKey)
        SecureVault.putEncryptedString(prefs, "override_adsterra_banner_key", bannerKey)
        SecureVault.putEncryptedString(prefs, "override_adsterra_banner_domain", bannerDomain)
        SecureVault.putEncryptedString(prefs, "override_adsterra_smart_link", smartLink)
        prefs.edit().apply {
            putString("override_adsterra_banner_width", bannerWidth.trim())
            putString("override_adsterra_banner_height", bannerHeight.trim())
            apply()
        }
        overrideTmdbBaseUrl.value = tmdbBaseUrl.trim()
        overrideTmdbApiKey.value = tmdbKey.trim()
        overrideAdsterraBannerKey.value = bannerKey.trim()
        overrideAdsterraBannerDomain.value = bannerDomain.trim()
        overrideAdsterraSmartLink.value = smartLink.trim()
        overrideAdsterraBannerWidth.value = bannerWidth.trim()
        overrideAdsterraBannerHeight.value = bannerHeight.trim()
        refreshHome()
    }

    fun clearKeysOverrides() {
        prefs.edit().apply {
            remove("override_tmdb_base_url")
            remove("override_tmdb_api_key")
            remove("override_adsterra_banner_key")
            remove("override_adsterra_banner_domain")
            remove("override_adsterra_smart_link")
            remove("override_adsterra_banner_width")
            remove("override_adsterra_banner_height")
            apply()
        }
        overrideTmdbBaseUrl.value = ""
        overrideTmdbApiKey.value = ""
        overrideAdsterraBannerKey.value = ""
        overrideAdsterraBannerDomain.value = ""
        overrideAdsterraSmartLink.value = ""
        overrideAdsterraBannerWidth.value = "300"
        overrideAdsterraBannerHeight.value = "250"
        refreshHome()
    }

    private val _isDarkTheme = MutableStateFlow(prefs.getBoolean("is_dark_theme", true))
    val isDarkTheme: StateFlow<Boolean> = _isDarkTheme.asStateFlow()

    private val _isNotificationsEnabled = MutableStateFlow(prefs.getBoolean("is_notifications_enabled", true))
    val isNotificationsEnabled: StateFlow<Boolean> = _isNotificationsEnabled.asStateFlow()

    private val _autoPlayNextEpisode = MutableStateFlow(prefs.getBoolean("auto_play_next", true))
    val autoPlayNextEpisode: StateFlow<Boolean> = _autoPlayNextEpisode.asStateFlow()

    private val _contentLanguage = MutableStateFlow(prefs.getString("content_language", "ar") ?: "ar")
    val contentLanguage: StateFlow<String> = _contentLanguage.asStateFlow()

    val overrideUpdateManifestUrl = MutableStateFlow(SecureVault.getDecryptedString(prefs, "override_update_manifest_url"))

    fun setDarkTheme(enabled: Boolean) {
        _isDarkTheme.value = enabled
        prefs.edit().putBoolean("is_dark_theme", enabled).apply()
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        _isNotificationsEnabled.value = enabled
        prefs.edit().putBoolean("is_notifications_enabled", enabled).apply()
    }

    fun setAutoPlayNextEpisode(enabled: Boolean) {
        _autoPlayNextEpisode.value = enabled
        prefs.edit().putBoolean("auto_play_next", enabled).apply()
    }

    fun setContentLanguage(lang: String) {
        val safeLang = if (lang == "en") "en" else "ar"
        if (_contentLanguage.value != safeLang) {
            _contentLanguage.value = safeLang
            prefs.edit().putString("content_language", safeLang).apply()
            refreshHome()
        }
    }

    fun saveUpdateManifestUrl(url: String) {
        val clean = url.trim()
        overrideUpdateManifestUrl.value = clean
        SecureVault.putEncryptedString(prefs, "override_update_manifest_url", clean)
    }

    fun getCacheSize(): String {
        return try {
            val cacheDir = getApplication<Application>().cacheDir
            formatSize(getFolderSize(cacheDir))
        } catch (e: Exception) {
            "0.00 B"
        }
    }

    private fun getFolderSize(file: java.io.File?): Long {
        if (file == null || !file.exists()) return 0L
        if (file.isFile) return file.length()
        var size = 0L
        val files = file.listFiles() ?: return 0L
        for (f in files) {
            size += getFolderSize(f)
        }
        return size
    }

    private fun formatSize(bytes: Long): String {
        if (bytes <= 0) return "0.00 B"
        val units = arrayOf("B", "KB", "MB", "GB")
        val digitGroups = (Math.log10(bytes.toDouble()) / Math.log10(1024.0)).toInt()
        val index = digitGroups.coerceAtMost(units.lastIndex)
        return String.format(java.util.Locale.US, "%.2f %s", bytes / Math.pow(1024.0, index.toDouble()), units[index])
    }

    fun clearCache(): Boolean {
        return try {
            getApplication<Application>().cacheDir.deleteRecursively()
        } catch (e: Exception) {
            false
        }
    }

    private val _updateState = MutableStateFlow<UpdateInfo?>(null)
    val updateState: StateFlow<UpdateInfo?> = _updateState.asStateFlow()

    private val _updateCheckMessage = MutableStateFlow<String?>(null)
    val updateCheckMessage: StateFlow<String?> = _updateCheckMessage.asStateFlow()

    private val _isCheckingForUpdates = MutableStateFlow(false)
    val isCheckingForUpdates: StateFlow<Boolean> = _isCheckingForUpdates.asStateFlow()

    private val httpClient by lazy { OkHttpClient() }

    fun checkForUpdates(manual: Boolean = false) {
        viewModelScope.launch(Dispatchers.IO) {
            _isCheckingForUpdates.value = true
            _updateCheckMessage.value = null
            val manifestUrl = overrideUpdateManifestUrl.value.trim()
            val currentVersion = "2.0.0"

            if (manifestUrl.startsWith("http://") || manifestUrl.startsWith("https://")) {
                try {
                    val request = Request.Builder().url(manifestUrl).build()
                    httpClient.newCall(request).execute().use { response ->
                        if (response.isSuccessful) {
                            val body = response.body?.string()
                            if (!body.isNullOrBlank()) {
                                val json = JSONObject(body)
                                val remoteVersion = json.optString("latestVersion", currentVersion)
                                val downloadUrl = json.optString("updateUrl", "https://t.me/CinemaStreamOfficial")
                                val notes = json.optString("releaseNotes", "تحديث جديد متوفر للتحميل.")
                                val force = json.optBoolean("isForceUpdate", false)

                                if (isNewerVersion(remoteVersion, currentVersion)) {
                                    _updateState.value = UpdateInfo(
                                        latestVersion = remoteVersion,
                                        updateUrl = downloadUrl,
                                        releaseNotes = notes,
                                        isForceUpdate = force
                                    )
                                } else if (manual) {
                                    _updateCheckMessage.value = "أنت تستخدم أحدث إصدار حالياً (v$currentVersion)"
                                }
                            } else if (manual) {
                                _updateCheckMessage.value = "تعذر قراءة ملف التحديث من الخادم."
                            }
                        } else if (manual) {
                            _updateCheckMessage.value = "تعذر الاتصال بخادم التحديثات (${response.code})."
                        }
                    }
                } catch (e: Exception) {
                    if (manual) {
                        _updateCheckMessage.value = "تعذر فحص التحديثات: تحقق من اتصال الإنترنت."
                    }
                }
            } else if (manual) {
                _updateCheckMessage.value = "أنت تستخدم أحدث إصدار حالياً (v$currentVersion)"
            }
            _isCheckingForUpdates.value = false
        }
    }

    private fun isNewerVersion(remote: String, current: String): Boolean {
        val remoteParts = remote.split(".").mapNotNull { it.toIntOrNull() }
        val currentParts = current.split(".").mapNotNull { it.toIntOrNull() }
        val maxLen = maxOf(remoteParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (r > c) return true
            if (r < c) return false
        }
        return false
    }

    fun clearUpdateCheckMessage() {
        _updateCheckMessage.value = null
    }

    fun dismissUpdate() {
        _updateState.value = null
    }

    class Factory(private val application: Application) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val db = AppDatabase.getDatabase(application)
            val repo = MovieRepository(db.movieDao(), application)
            return MovieViewModel(application, repo) as T
        }
    }
}

data class UpdateInfo(
    val latestVersion: String,
    val updateUrl: String,
    val releaseNotes: String,
    val isForceUpdate: Boolean
)
