package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.example.data.local.WatchHistoryEntity
import com.example.data.model.MovieItem
import com.example.ui.HomeUiState
import com.example.ui.MovieUiState
import com.example.ui.MovieViewModel
import com.example.ui.components.*
import com.example.ui.theme.CinemaCrimson
import com.example.ui.theme.CinemaGold
import com.example.ui.theme.OutfitFontFamily
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    viewModel: MovieViewModel,
    onMovieClick: (MovieItem) -> Unit,
    onResumeClick: (MovieItem, Int, Int) -> Unit,
    onSearchNavigate: () -> Unit,
    onSeeAllCategory: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val homeCategoryFilter by viewModel.homeCategoryFilter.collectAsState()
    val homeUiState by viewModel.homeUiState.collectAsState()
    val isRefreshingHome by viewModel.isRefreshingHome.collectAsState()
    val categoryUiState by viewModel.uiState.collectAsState()
    val watchHistory by viewModel.watchHistory.collectAsState()
    var showClearContinueDialog by remember { mutableStateOf(false) }

    val configuration = LocalConfiguration.current
    val isTablet = configuration.screenWidthDp >= 600
    val listState = rememberLazyListState()

    val isScrolled by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 60
        }
    }

    val topBarBgColor by animateColorAsState(
        targetValue = if (isScrolled) MaterialTheme.colorScheme.surface.copy(alpha = 0.94f) else Color.Transparent,
        animationSpec = tween(250),
        label = "TopBarBg"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        when (val state = homeUiState) {
            is HomeUiState.Loading -> {
                ShimmerHomePlaceholder()
            }

            is HomeUiState.Error -> {
                OfflineOrErrorState(
                    message = state.message,
                    onRetry = { viewModel.refreshHome() }
                )
            }

            is HomeUiState.Success -> {
                val rails = state.rails
                PullToRefreshBox(
                    isRefreshing = isRefreshingHome,
                    onRefresh = { viewModel.refreshHome(isUserPull = true) },
                    modifier = Modifier.fillMaxSize()
                ) {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    // 1. Edge-to-edge Featured Carousel
                    if (rails.featured.isNotEmpty()) {
                        item {
                            MovieCarousel(
                                movies = rails.featured,
                                viewModel = viewModel,
                                onPlayClick = { movie ->
                                    onResumeClick(movie, 1, 1)
                                },
                                onInfoClick = onMovieClick,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    // Offline fallback notice banner
                    if (rails.isOfflineFallback) {
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, CinemaCrimson.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .testTag("offline_fallback_banner")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CloudOff,
                                            contentDescription = null,
                                            tint = CinemaCrimson,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "وضع عدم الاتصال: يتم عرض الكتالوج المحفوظ",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    TextButton(
                                        onClick = { viewModel.refreshHome(isUserPull = true) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        colors = ButtonDefaults.textButtonColors(contentColor = CinemaCrimson)
                                    ) {
                                        Text("تحديث", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    // 2. Category Quick Selector (opens dedicated page per content section)
                    item {
                        CategorySelector(
                            categories = viewModel.categories,
                            selectedCategory = homeCategoryFilter,
                            onCategorySelect = { category ->
                                if (category == "All") {
                                    viewModel.setHomeCategoryFilter("All")
                                } else {
                                    onSeeAllCategory(category)
                                }
                            }
                        )
                    }

                    if (homeCategoryFilter == "All") {
                        // 3. Continue Watching Rail
                        if (watchHistory.isNotEmpty()) {
                            item {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "استكمل المشاهدة",
                                            color = MaterialTheme.colorScheme.onBackground,
                                            fontSize = 17.sp,
                                            fontWeight = FontWeight.Black
                                        )
                                        TextButton(
                                            onClick = { showClearContinueDialog = true },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                            colors = ButtonDefaults.textButtonColors(contentColor = CinemaCrimson),
                                            modifier = Modifier.testTag("clear_continue_watching_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.DeleteSweep,
                                                contentDescription = null,
                                                modifier = Modifier.size(17.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("حذف الكل", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        items(watchHistory.take(8), key = { it.id }) { history ->
                                            ContinueWatchingCard(
                                                history = history,
                                                onClick = {
                                                    val catalogItem = viewModel.getOfflineCatalog().find { it.tmdbId == history.tmdbId }
                                                    val target = catalogItem ?: MovieItem(
                                                        id = history.id,
                                                        tmdbId = history.tmdbId,
                                                        title = history.title,
                                                        originalTitle = "",
                                                        overview = "متابعة المشاهدة من حيث توقفت.",
                                                        posterPath = history.posterPath,
                                                        backdropPath = history.posterPath,
                                                        category = history.category,
                                                        genres = listOf("Drama"),
                                                        rating = 8.0,
                                                        releaseDate = "",
                                                        isTvShow = history.isTvShow,
                                                        isArabic = history.category.contains("Arabic")
                                                    )
                                                    onResumeClick(target, history.lastWatchedSeason, history.lastWatchedEpisode)
                                                },
                                                onRemoveClick = {
                                                    viewModel.deleteHistoryItem(history.id)
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // 4. Top 10 Trending Rail
                        if (rails.trending.isNotEmpty()) {
                            item {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    RailHeader(
                                        title = "الأكثر مشاهدة اليوم (Top 10)",
                                        onSeeAllClick = { onSeeAllCategory("Trending") }
                                    )
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                                    ) {
                                        itemsIndexed(rails.trending.take(10)) { index, movie ->
                                            TopRankedMovieCard(
                                                rank = index + 1,
                                                movie = movie,
                                                onClick = { onMovieClick(movie) }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // 4b. Popular Movies Rail (/3/movie/popular)
                        if (rails.popularMovies.isNotEmpty()) {
                            item(key = "popular_movies_rail") {
                                MovieHorizontalRail(
                                    title = "الأفلام الشائعة الآن",
                                    movies = rails.popularMovies,
                                    onMovieClick = onMovieClick,
                                    onSeeAllClick = { onSeeAllCategory("Popular Movies") }
                                )
                            }
                        }

                        // 5. Category Horizontal Rails
                        val sections = listOf(
                            Triple("أفلام عربية مختارة", "Arabic Movies", rails.arabicMovies),
                            Triple("أفلام أجنبية وعالمية", "Foreign Movies", rails.foreignMovies),
                            Triple("مسلسلات عربية", "Arabic Series", rails.arabicSeries),
                            Triple("مسلسلات أجنبية", "Foreign Series", rails.foreignSeries),
                            Triple("أنمي وكرتون", "Anime", rails.anime)
                        )

                        sections.forEach { (title, categoryKey, itemsList) ->
                            if (itemsList.isNotEmpty()) {
                                item(key = categoryKey) {
                                    MovieHorizontalRail(
                                        title = title,
                                        movies = itemsList,
                                        onMovieClick = onMovieClick,
                                        onSeeAllClick = { onSeeAllCategory(categoryKey) }
                                    )
                                }
                            }
                        }
                    } else {
                        // Filtered Single Category Grid on Home
                        when (val catState = categoryUiState) {
                            is MovieUiState.Loading -> {
                                item {
                                    ShimmerGridPlaceholder(columnsCount = if (isTablet) 4 else 3)
                                }
                            }
                            is MovieUiState.Error -> {
                                item {
                                    EmptyState(message = "تعذر تحميل القسم: ${catState.message}")
                                }
                            }
                            is MovieUiState.Success -> {
                                val columnsCount = if (isTablet) 4 else 3
                                val chunked = catState.items.chunked(columnsCount)
                                if (chunked.isEmpty()) {
                                    item {
                                        EmptyState(message = "لا توجد أعمال متوفرة حالياً في هذا القسم.")
                                    }
                                } else {
                                    items(chunked.size) { rowIndex ->
                                        val rowItems = chunked[rowIndex]
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            rowItems.forEach { movie ->
                                                PosterMovieCard(
                                                    movie = movie,
                                                    onClick = { onMovieClick(movie) },
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                            if (rowItems.size < columnsCount) {
                                                repeat(columnsCount - rowItems.size) {
                                                    Spacer(modifier = Modifier.weight(1f))
                                                }
                                            }
                                        }
                                    }

                                    item {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 6.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            OutlinedButton(
                                                onClick = { onSeeAllCategory(homeCategoryFilter) },
                                                border = BorderStroke(1.dp, CinemaCrimson),
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = CinemaCrimson),
                                                shape = RoundedCornerShape(10.dp)
                                            ) {
                                                Text("عرض جميع الصفحات في الاستكشاف", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                }
            }
        }

        // Clean Floating Transparent Top Header (Logo + Quick Surprise & Search Buttons)
        HomeTopHeader(
            backgroundColor = topBarBgColor,
            isScrolled = isScrolled,
            onSurpriseMeClick = {
                viewModel.pickRandomMovie()?.let(onMovieClick)
            },
            onSearchClick = onSearchNavigate,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .zIndex(2f)
        )

        if (showClearContinueDialog) {
            AlertDialog(
                onDismissRequest = { showClearContinueDialog = false },
                containerColor = MaterialTheme.colorScheme.surface,
                title = {
                    Text(
                        text = "حذف قائمة استكمل المشاهدة",
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                },
                text = {
                    Text(
                        text = "هل تريد مسح جميع الأعمال من قائمة استكمل المشاهدة؟ (ستبقى أعمالك المفضلة محفوظة)",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 19.sp
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            viewModel.clearWatchHistory()
                            showClearContinueDialog = false
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CinemaCrimson,
                            contentColor = Color.White
                        ),
                        modifier = Modifier.testTag("confirm_clear_continue_watching_button")
                    ) {
                        Text("حذف الكل", fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { showClearContinueDialog = false },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant)
                    ) {
                        Text("إلغاء")
                    }
                }
            )
        }
    }
}

@Composable
private fun HomeTopHeader(
    backgroundColor: Color,
    isScrolled: Boolean,
    onSurpriseMeClick: () -> Unit,
    onSearchClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(
                if (isScrolled) Brush.verticalGradient(listOf(backgroundColor, backgroundColor))
                else Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent))
            )
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "CINEMA",
                    fontFamily = OutfitFontFamily,
                    fontSize = 20.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Black,
                    color = if (isScrolled) MaterialTheme.colorScheme.onSurface else Color.White,
                    letterSpacing = 1.4.sp,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.alignByBaseline()
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = "STREAM",
                    fontFamily = OutfitFontFamily,
                    fontSize = 20.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = CinemaCrimson,
                    letterSpacing = 1.4.sp,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.alignByBaseline()
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(
                onClick = onSurpriseMeClick,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(
                        if (isScrolled) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f)
                        else Color.Black.copy(alpha = 0.45f)
                    )
                    .testTag("surprise_me_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Casino,
                    contentDescription = "اقتراح عمل عشوائي",
                    tint = CinemaCrimson
                )
            }

            IconButton(
                onClick = onSearchClick,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(
                        if (isScrolled) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f)
                        else Color.Black.copy(alpha = 0.45f)
                    )
                    .testTag("home_search_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = "البحث والاستكشاف",
                    tint = if (isScrolled) MaterialTheme.colorScheme.onSurface else Color.White
                )
            }
        }
    }
}

@Composable
fun CategorySelector(
    categories: List<String>,
    selectedCategory: String,
    onCategorySelect: (String) -> Unit
) {
    val categoryArabicMap = mapOf(
        "All" to "الكل",
        "Popular Movies" to "الأفلام الشائعة",
        "Trending" to "الأكثر مشاهدة",
        "Arabic Movies" to "أفلام عربية",
        "Foreign Movies" to "أفلام أجنبية",
        "Arabic Series" to "مسلسلات عربية",
        "Foreign Series" to "مسلسلات أجنبية",
        "Anime" to "أنمي وكرتون"
    )

    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        items(categories) { category ->
            val isSelected = category == selectedCategory
            val arName = categoryArabicMap[category] ?: category

            Surface(
                onClick = { onCategorySelect(category) },
                color = if (isSelected) CinemaCrimson else MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .defaultMinSize(minHeight = 40.dp)
                    .testTag("category_tab_$category")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = arName,
                        color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun RailHeader(
    title: String,
    onSeeAllClick: (() -> Unit)?
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = 17.sp,
            fontWeight = FontWeight.Black
        )

        if (onSeeAllClick != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onSeeAllClick() }
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "عرض الكل",
                    color = CinemaCrimson,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = "عرض الكل",
                    tint = CinemaCrimson,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun MovieHorizontalRail(
    title: String,
    movies: List<MovieItem>,
    onMovieClick: (MovieItem) -> Unit,
    onSeeAllClick: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        RailHeader(title = title, onSeeAllClick = onSeeAllClick)

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(movies, key = { it.id }) { movie ->
                PosterMovieCard(
                    movie = movie,
                    onClick = { onMovieClick(movie) },
                    modifier = Modifier.width(126.dp)
                )
            }
        }
    }
}

@Composable
fun HeroBanner(
    movie: MovieItem,
    isBookmarked: Boolean,
    onPlayClick: (MovieItem) -> Unit,
    onInfoClick: (MovieItem) -> Unit,
    onToggleBookmark: (MovieItem) -> Unit
) {
    val heroImageUrl = resolveTmdbBackdropUrl(movie.backdropPath, movie.posterPath, size = "w1280")
    val bgColor = MaterialTheme.colorScheme.background

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(380.dp)
            .clickable { onInfoClick(movie) }
            .testTag("hero_banner")
    ) {
        AsyncImage(
            model = heroImageUrl,
            contentDescription = movie.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.25f),
                            Color.Black.copy(alpha = 0.35f),
                            bgColor.copy(alpha = 0.88f),
                            bgColor
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomStart)
                .padding(start = 16.dp, end = 16.dp, bottom = 30.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .background(CinemaCrimson, shape = RoundedCornerShape(4.dp))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text("مميز حصرياً", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
                if (movie.releaseDate.isNotBlank()) {
                    Text(
                        text = movie.releaseDate,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text(
                    text = "★ ${movie.rating.toString().take(3)}",
                    color = CinemaGold,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = movie.title,
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 24.sp,
                fontWeight = FontWeight.Black,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = movie.overview,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 17.sp
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { onPlayClick(movie) },
                    colors = ButtonDefaults.buttonColors(containerColor = CinemaCrimson),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                    modifier = Modifier.height(44.dp)
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = "شاهد الآن", tint = Color.White)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("شاهد الآن", fontWeight = FontWeight.Bold, color = Color.White)
                }

                Button(
                    onClick = { onInfoClick(movie) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.92f),
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier.height(44.dp)
                ) {
                    Icon(Icons.Outlined.Info, contentDescription = "التفاصيل")
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("التفاصيل", fontWeight = FontWeight.Bold)
                }

                IconButton(
                    onClick = { onToggleBookmark(movie) },
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.92f))
                        .testTag("hero_bookmark_${movie.tmdbId}")
                ) {
                    Icon(
                        imageVector = if (isBookmarked) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                        contentDescription = "إضافة لقائمتي",
                        tint = if (isBookmarked) CinemaCrimson else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
fun MovieCarousel(
    movies: List<MovieItem>,
    viewModel: MovieViewModel,
    onPlayClick: (MovieItem) -> Unit,
    onInfoClick: (MovieItem) -> Unit,
    modifier: Modifier = Modifier
) {
    if (movies.isEmpty()) return

    val pagerState = rememberPagerState(pageCount = { movies.size })

    LaunchedEffect(key1 = movies) {
        while (movies.size > 1) {
            delay(4500)
            try {
                val nextPage = (pagerState.currentPage + 1) % movies.size
                pagerState.animateScrollToPage(nextPage)
            } catch (_: Exception) {
            }
        }
    }

    // Subtle animated badge tucked in the top-end corner so it never hides poster faces
    val badgeAlpha = remember { Animatable(0f) }
    LaunchedEffect(pagerState.currentPage) {
        badgeAlpha.animateTo(1f, tween(500, easing = LinearOutSlowInEasing))
        delay(1800)
        badgeAlpha.animateTo(0f, tween(800, easing = FastOutLinearInEasing))
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(380.dp)
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val currentMovie = movies[page]
            val isBookmarked by remember(currentMovie.id) {
                viewModel.isBookmarked(currentMovie)
            }.collectAsState(initial = false)

            HeroBanner(
                movie = currentMovie,
                isBookmarked = isBookmarked,
                onPlayClick = onPlayClick,
                onInfoClick = onInfoClick,
                onToggleBookmark = { viewModel.toggleWatchlist(it) }
            )
        }

        // Animated brand pill in upper-end corner below status bar
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = 62.dp, end = 16.dp)
                .graphicsLayer { alpha = badgeAlpha.value }
                .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Text(
                text = "CINEMA STREAM",
                fontFamily = OutfitFontFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.Black,
                color = Color.White,
                letterSpacing = 1.5.sp
            )
        }

        // Dot indicators at bottom center
        if (movies.size > 1) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 8.dp)
                    .background(Color.Black.copy(alpha = 0.35f), shape = RoundedCornerShape(10.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(movies.size) { index ->
                    val active = pagerState.currentPage == index
                    Box(
                        modifier = Modifier
                            .height(6.dp)
                            .width(if (active) 18.dp else 6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(if (active) CinemaCrimson else Color.LightGray.copy(alpha = 0.55f))
                    )
                }
            }
        }
    }
}

@Composable
fun OfflineOrErrorState(
    message: String,
    onRetry: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Default.WifiOff,
            contentDescription = "خطأ في الاتصال",
            tint = CinemaCrimson,
            modifier = Modifier.size(64.dp)
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "تعذر تحميل المحتوى",
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = message,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(20.dp))
        Button(
            onClick = onRetry,
            colors = ButtonDefaults.buttonColors(containerColor = CinemaCrimson),
            shape = RoundedCornerShape(10.dp)
        ) {
            Icon(Icons.Default.Refresh, contentDescription = null, tint = Color.White)
            Spacer(modifier = Modifier.width(8.dp))
            Text("إعادة المحاولة", color = Color.White, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun EmptyState(
    message: String,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Default.Movie,
            contentDescription = "لا توجد نتائج",
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.size(64.dp)
        )
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = message,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 14.sp,
            textAlign = TextAlign.Center
        )
        if (actionLabel != null && onActionClick != null) {
            Spacer(modifier = Modifier.height(14.dp))
            OutlinedButton(
                onClick = onActionClick,
                border = BorderStroke(1.dp, CinemaCrimson),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = CinemaCrimson),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(actionLabel, fontWeight = FontWeight.Bold)
            }
        }
    }
}
