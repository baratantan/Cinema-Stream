package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.MovieItem
import com.example.ui.MovieViewModel
import com.example.ui.components.PosterMovieCard
import com.example.ui.components.ShimmerGridPlaceholder
import com.example.ui.theme.CinemaCrimson
import java.text.NumberFormat
import java.util.Locale

@Composable
fun ForeignMoviesScreen(
    viewModel: MovieViewModel,
    onBack: () -> Unit,
    onMovieClick: (MovieItem) -> Unit
) = CategoryCatalogScreen(
    categoryKey = "Foreign Movies",
    sectionIcon = Icons.Default.Public,
    viewModel = viewModel,
    onBack = onBack,
    onMovieClick = onMovieClick
)

@Composable
fun ArabicMoviesScreen(
    viewModel: MovieViewModel,
    onBack: () -> Unit,
    onMovieClick: (MovieItem) -> Unit
) = CategoryCatalogScreen(
    categoryKey = "Arabic Movies",
    sectionIcon = Icons.Default.Movie,
    viewModel = viewModel,
    onBack = onBack,
    onMovieClick = onMovieClick
)

@Composable
fun ForeignSeriesScreen(
    viewModel: MovieViewModel,
    onBack: () -> Unit,
    onMovieClick: (MovieItem) -> Unit
) = CategoryCatalogScreen(
    categoryKey = "Foreign Series",
    sectionIcon = Icons.Default.LiveTv,
    viewModel = viewModel,
    onBack = onBack,
    onMovieClick = onMovieClick
)

@Composable
fun ArabicSeriesScreen(
    viewModel: MovieViewModel,
    onBack: () -> Unit,
    onMovieClick: (MovieItem) -> Unit
) = CategoryCatalogScreen(
    categoryKey = "Arabic Series",
    sectionIcon = Icons.Default.Tv,
    viewModel = viewModel,
    onBack = onBack,
    onMovieClick = onMovieClick
)

@Composable
fun AnimeScreen(
    viewModel: MovieViewModel,
    onBack: () -> Unit,
    onMovieClick: (MovieItem) -> Unit
) = CategoryCatalogScreen(
    categoryKey = "Anime",
    sectionIcon = Icons.Default.AutoAwesome,
    viewModel = viewModel,
    onBack = onBack,
    onMovieClick = onMovieClick
)

@Composable
fun PopularMoviesScreen(
    viewModel: MovieViewModel,
    onBack: () -> Unit,
    onMovieClick: (MovieItem) -> Unit
) = CategoryCatalogScreen(
    categoryKey = "Popular Movies",
    sectionIcon = Icons.Default.Whatshot,
    viewModel = viewModel,
    onBack = onBack,
    onMovieClick = onMovieClick
)

@Composable
fun TrendingScreen(
    viewModel: MovieViewModel,
    onBack: () -> Unit,
    onMovieClick: (MovieItem) -> Unit
) = CategoryCatalogScreen(
    categoryKey = "Trending",
    sectionIcon = Icons.Default.LocalFireDepartment,
    viewModel = viewModel,
    onBack = onBack,
    onMovieClick = onMovieClick
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryCatalogScreen(
    categoryKey: String,
    viewModel: MovieViewModel,
    onBack: () -> Unit,
    onMovieClick: (MovieItem) -> Unit,
    modifier: Modifier = Modifier,
    sectionIcon: ImageVector = Icons.Default.Movie
) {
    LaunchedEffect(categoryKey) {
        viewModel.openCategoryPage(categoryKey)
    }

    val items by viewModel.categoryPageItems.collectAsState()
    val isLoading by viewModel.isCategoryPageLoading.collectAsState()
    val isLoadingMore by viewModel.isCategoryPageLoadingMore.collectAsState()
    val hasMorePages by viewModel.categoryPageHasMore.collectAsState()
    val currentPage by viewModel.categoryPageCurrent.collectAsState()
    val totalPages by viewModel.categoryPageTotal.collectAsState()
    val totalResults by viewModel.categoryPageTotalResults.collectAsState()
    val error by viewModel.categoryPageError.collectAsState()

    val selectedGenre by viewModel.categoryPageGenre.collectAsState()
    val sortBy by viewModel.categoryPageSortBy.collectAsState()
    val selectedYear by viewModel.categoryPageYear.collectAsState()
    val minRating by viewModel.categoryPageMinRating.collectAsState()
    val searchQuery by viewModel.categoryPageSearchQuery.collectAsState()

    var showSearchBar by remember(categoryKey) { mutableStateOf(false) }
    var localSearchInput by remember(categoryKey) { mutableStateOf(searchQuery) }
    var showSortMenu by remember { mutableStateOf(false) }

    val hasActiveFilters = selectedGenre != null ||
        selectedYear != null ||
        minRating != null ||
        sortBy != "popularity.desc" ||
        searchQuery.isNotBlank()

    val configuration = LocalConfiguration.current
    val isTablet = configuration.screenWidthDp >= 600
    val focusManager = LocalFocusManager.current
    val gridState = rememberLazyGridState()

    val shouldLoadMore by remember {
        derivedStateOf {
            val lastVisible = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val total = gridState.layoutInfo.totalItemsCount
            total > 0 && lastVisible >= total - 6 && hasMorePages && !isLoadingMore && !isLoading
        }
    }

    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) {
            viewModel.loadMoreCategoryPage()
        }
    }

    val categoryTitle = remember(categoryKey) {
        viewModel.getCategoryArabicTitle(categoryKey)
    }

    val formattedTotal = remember(totalResults, items.size) {
        NumberFormat.getIntegerInstance(Locale.US).format(totalResults.coerceAtLeast(items.size))
    }

    val genreArabicMap = mapOf(
        "Action" to "أكشن",
        "Romance" to "رومانسي",
        "History" to "تاريخي",
        "Comedy" to "كوميدي",
        "Sci-Fi" to "خيال علمي",
        "Drama" to "دراما",
        "Mystery" to "غموض"
    )
    val years = listOf<Int?>(null, 2026, 2025, 2024, 2023, 2022, 2021, 2020)
    val ratingOptions = listOf<Pair<Double?, String>>(
        null to "كل التقييمات",
        6.0 to "+6.0 ★",
        7.0 to "+7.0 ★",
        8.0 to "+8.0 ★"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("category_catalog_screen")
    ) {
        // Dedicated Header Bar strictly for this section only
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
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
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("category_page_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "رجوع",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Spacer(modifier = Modifier.width(4.dp))

                    Icon(
                        imageVector = sectionIcon,
                        contentDescription = null,
                        tint = CinemaCrimson,
                        modifier = Modifier.size(22.dp)
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = categoryTitle,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val statsText = if (items.isNotEmpty()) {
                            "تم جلب ${items.size} من أصل $formattedTotal عمل • صفحة $currentPage/$totalPages"
                        } else if (isLoading) {
                            "جاري جلب جميع الأعمال..."
                        } else {
                            "صفحة مستقلة لـ $categoryTitle"
                        }
                        Text(
                            text = statsText,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = { showSearchBar = !showSearchBar },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("category_page_search_toggle")
                    ) {
                        Icon(
                            imageVector = if (showSearchBar) Icons.Default.Close else Icons.Outlined.Search,
                            contentDescription = "بحث داخل $categoryTitle",
                            tint = if (showSearchBar || searchQuery.isNotBlank()) CinemaCrimson else MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Box {
                        IconButton(
                            onClick = { showSortMenu = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("category_page_sort_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Sort,
                                contentDescription = "ترتيب",
                                tint = CinemaCrimson
                            )
                        }

                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("الأكثر شعبية") },
                                leadingIcon = {
                                    if (sortBy == "popularity.desc") Icon(Icons.Default.Check, contentDescription = null, tint = CinemaCrimson)
                                },
                                onClick = {
                                    viewModel.setCategoryPageSortBy("popularity.desc")
                                    showSortMenu = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("الأعلى تقييماً") },
                                leadingIcon = {
                                    if (sortBy == "vote_average.desc") Icon(Icons.Default.Check, contentDescription = null, tint = CinemaCrimson)
                                },
                                onClick = {
                                    viewModel.setCategoryPageSortBy("vote_average.desc")
                                    showSortMenu = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("الأحدث") },
                                leadingIcon = {
                                    if (sortBy == "primary_release_date.desc") Icon(Icons.Default.Check, contentDescription = null, tint = CinemaCrimson)
                                },
                                onClick = {
                                    viewModel.setCategoryPageSortBy("primary_release_date.desc")
                                    showSortMenu = false
                                }
                            )
                        }
                    }
                }
            }
        }

        // Collapsible Search Strictly Inside This Section
        AnimatedVisibility(visible = showSearchBar) {
            OutlinedTextField(
                value = localSearchInput,
                onValueChange = { localSearchInput = it },
                placeholder = {
                    Text(
                        text = "ابحث داخل $categoryTitle فقط...",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                leadingIcon = {
                    Icon(Icons.Outlined.Search, contentDescription = "بحث", tint = CinemaCrimson)
                },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (localSearchInput.isNotBlank()) {
                            IconButton(
                                onClick = {
                                    localSearchInput = ""
                                    viewModel.setCategoryPageSearchQuery("")
                                }
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "مسح", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        IconButton(
                            onClick = {
                                viewModel.setCategoryPageSearchQuery(localSearchInput)
                                focusManager.clearFocus()
                            }
                        ) {
                            Icon(Icons.Default.Search, contentDescription = "تطبيق البحث", tint = CinemaCrimson)
                        }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        viewModel.setCategoryPageSearchQuery(localSearchInput)
                        focusManager.clearFocus()
                    }
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CinemaCrimson,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer
                ),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .testTag("category_page_search_input")
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Section-Scoped Genre Filter Chips (no links to other categories)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item {
                FilterChip(
                    selected = selectedGenre == null,
                    onClick = { viewModel.setCategoryPageGenre(null) },
                    label = { Text("كل الأنواع", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CinemaCrimson,
                        selectedLabelColor = Color.White,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        labelColor = MaterialTheme.colorScheme.onSurface
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selectedGenre == null,
                        borderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                        selectedBorderColor = CinemaCrimson
                    )
                )
            }

            items(viewModel.genres) { genre ->
                val selected = selectedGenre == genre
                FilterChip(
                    selected = selected,
                    onClick = { viewModel.setCategoryPageGenre(if (selected) null else genre) },
                    label = { Text(genreArabicMap[genre] ?: genre, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CinemaCrimson,
                        selectedLabelColor = Color.White,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        labelColor = MaterialTheme.colorScheme.onSurface
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                        selectedBorderColor = CinemaCrimson
                    )
                )
            }
        }

        // Year, Rating & Reset Filter Row
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(vertical = 4.dp)
        ) {
            if (hasActiveFilters) {
                item {
                    AssistChip(
                        onClick = {
                            localSearchInput = ""
                            viewModel.resetCategoryPageFilters()
                        },
                        label = { Text("مسح الفلاتر", fontSize = 11.sp, color = CinemaCrimson, fontWeight = FontWeight.Bold) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.RestartAlt,
                                contentDescription = "إعادة ضبط الفلاتر",
                                modifier = Modifier.size(14.dp),
                                tint = CinemaCrimson
                            )
                        }
                    )
                }
            }

            items(ratingOptions) { (ratingVal, label) ->
                val selected = minRating == ratingVal
                FilterChip(
                    selected = selected,
                    onClick = { viewModel.setCategoryPageMinRating(ratingVal) },
                    label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CinemaCrimson,
                        selectedLabelColor = Color.White,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        labelColor = MaterialTheme.colorScheme.onSurface
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                        selectedBorderColor = CinemaCrimson
                    )
                )
            }

            items(years) { year ->
                val selected = selectedYear == year
                FilterChip(
                    selected = selected,
                    onClick = { viewModel.setCategoryPageYear(year) },
                    label = { Text(year?.toString() ?: "كل السنوات", fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CinemaCrimson,
                        selectedLabelColor = Color.White,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        labelColor = MaterialTheme.colorScheme.onSurface
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                        selectedBorderColor = CinemaCrimson
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Main Endless Catalog Grid
        if (isLoading && items.isEmpty()) {
            ShimmerGridPlaceholder(columnsCount = if (isTablet) 4 else 3)
        } else if (error != null && items.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                OfflineOrErrorState(
                    message = error ?: "تعذر تحميل المحتوى",
                    onRetry = { viewModel.retryCategoryPage() }
                )
            }
        } else if (items.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                EmptyState(
                    message = "لا توجد أعمال مطابقة داخل $categoryTitle.",
                    actionLabel = "إعادة ضبط الفلاتر",
                    onActionClick = {
                        localSearchInput = ""
                        viewModel.resetCategoryPageFilters()
                    }
                )
            }
        } else {
            PullToRefreshBox(
                isRefreshing = isLoading && items.isNotEmpty(),
                onRefresh = { viewModel.retryCategoryPage() },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Adaptive(minSize = if (isTablet) 150.dp else 110.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(items, key = { it.id }) { movie ->
                        PosterMovieCard(
                            movie = movie,
                            onClick = { onMovieClick(movie) }
                        )
                    }

                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isLoadingMore) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(
                                        color = CinemaCrimson,
                                        modifier = Modifier.size(22.dp),
                                        strokeWidth = 2.5.dp
                                    )
                                    Text(
                                        text = "جاري جلب المزيد من الأعمال...",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            } else if (hasMorePages) {
                                OutlinedButton(
                                    onClick = { viewModel.loadMoreCategoryPage() },
                                    border = BorderStroke(1.dp, CinemaCrimson),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CinemaCrimson),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.testTag("category_page_load_more_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AddCircleOutline,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "تحميل المزيد (${items.size} / $formattedTotal)",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            } else {
                                Text(
                                    text = "تم عرض جميع الأعمال المتوفرة (${items.size})",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
