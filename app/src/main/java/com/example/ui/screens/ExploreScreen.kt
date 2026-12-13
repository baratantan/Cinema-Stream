package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.MovieItem
import com.example.ui.MovieViewModel
import com.example.ui.components.PosterMovieCard
import com.example.ui.components.ShimmerGridPlaceholder
import com.example.ui.theme.CinemaCrimson

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreScreen(
    viewModel: MovieViewModel,
    onMovieClick: (MovieItem) -> Unit,
    modifier: Modifier = Modifier,
    onOpenCategoryPage: ((String) -> Unit)? = null
) {
    val currentCategory by viewModel.currentCategory.collectAsState()
    val selectedGenre by viewModel.selectedGenre.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val sortBy by viewModel.sortBy.collectAsState()
    val selectedYear by viewModel.selectedYear.collectAsState()
    val minRating by viewModel.minRating.collectAsState()
    val exploreItems by viewModel.exploreItems.collectAsState()
    val isLoading by viewModel.isExploreLoading.collectAsState()
    val isLoadingMore by viewModel.isLoadingMore.collectAsState()
    val hasMorePages by viewModel.hasMorePages.collectAsState()
    val exploreError by viewModel.exploreError.collectAsState()
    val recentSearches by viewModel.recentSearches.collectAsState()

    val hasActiveFilters = currentCategory != "All" ||
        selectedGenre != null ||
        selectedYear != null ||
        minRating != null ||
        sortBy != "popularity.desc" ||
        searchQuery.isNotBlank()

    val configuration = LocalConfiguration.current
    val isTablet = configuration.screenWidthDp >= 600
    val focusManager = LocalFocusManager.current
    val gridState = rememberLazyGridState()

    var showSortMenu by remember { mutableStateOf(false) }

    // Pagination trigger when near end of grid
    val shouldLoadMore by remember {
        derivedStateOf {
            val lastVisible = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val total = gridState.layoutInfo.totalItemsCount
            total > 0 && lastVisible >= total - 4 && hasMorePages && !isLoadingMore && !isLoading
        }
    }

    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) {
            viewModel.loadMoreExplore()
        }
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

    val sortLabel = when (sortBy) {
        "vote_average.desc" -> "الأعلى تقييماً"
        "primary_release_date.desc" -> "الأحدث"
        else -> "الأكثر شعبية"
    }

    val years = listOf<Int?>(null, 2026, 2025, 2024, 2023, 2022)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        // 1. Search Bar + Sort Trigger
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { viewModel.setSearchQuery(it) },
                placeholder = {
                    Text(
                        text = "ابحث عن فيلم، مسلسل، أو أنمي...",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = "بحث",
                        tint = CinemaCrimson
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.setSearchQuery("") }) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "مسح البحث",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        viewModel.commitSearchQuery(searchQuery)
                        focusManager.clearFocus()
                    }
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CinemaCrimson,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer
                ),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .testTag("explore_search_input")
            )

            Box {
                IconButton(
                    onClick = { showSortMenu = true },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .testTag("explore_sort_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Sort,
                        contentDescription = "ترتيب حسب",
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
                            viewModel.setSortBy("popularity.desc")
                            showSortMenu = false
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("الأعلى تقييماً") },
                        leadingIcon = {
                            if (sortBy == "vote_average.desc") Icon(Icons.Default.Check, contentDescription = null, tint = CinemaCrimson)
                        },
                        onClick = {
                            viewModel.setSortBy("vote_average.desc")
                            showSortMenu = false
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("الأحدث") },
                        leadingIcon = {
                            if (sortBy == "primary_release_date.desc") Icon(Icons.Default.Check, contentDescription = null, tint = CinemaCrimson)
                        },
                        onClick = {
                            viewModel.setSortBy("primary_release_date.desc")
                            showSortMenu = false
                        }
                    )
                }
            }
        }

        // 2. Recent Searches (when idle)
        if (searchQuery.isBlank() && recentSearches.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "عمليات البحث الأخيرة",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(onClick = { viewModel.clearRecentSearches() }) {
                    Text("مسح الكل", fontSize = 11.sp, color = CinemaCrimson)
                }
            }

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 8.dp)
            ) {
                items(recentSearches) { item ->
                    InputChip(
                        selected = false,
                        onClick = { viewModel.setSearchQuery(item) },
                        label = { Text(item, fontSize = 12.sp) },
                        leadingIcon = {
                            Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(15.dp))
                        },
                        trailingIcon = {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "حذف",
                                modifier = Modifier
                                    .size(14.dp)
                                    .clickable { viewModel.removeRecentSearch(item) }
                            )
                        }
                    )
                }
            }
        }

        // 3. Category Pills
        CategorySelector(
            categories = viewModel.categories,
            selectedCategory = currentCategory,
            onCategorySelect = { viewModel.setCategory(it) }
        )

        Spacer(modifier = Modifier.height(8.dp))

        // 4. Genre Filter Chips + Active Sort Indicator
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item {
                FilterChip(
                    selected = selectedGenre == null,
                    onClick = { viewModel.selectGenre(null) },
                    label = { Text("كل الأنواع", fontSize = 12.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CinemaCrimson.copy(alpha = 0.2f),
                        selectedLabelColor = CinemaCrimson
                    )
                )
            }

            items(viewModel.genres) { genre ->
                val isSelected = selectedGenre == genre
                FilterChip(
                    selected = isSelected,
                    onClick = { viewModel.selectGenre(if (isSelected) null else genre) },
                    label = { Text(genreArabicMap[genre] ?: genre, fontSize = 12.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CinemaCrimson.copy(alpha = 0.2f),
                        selectedLabelColor = CinemaCrimson
                    ),
                    modifier = Modifier.testTag("explore_genre_$genre")
                )
            }
        }

        // 5. Year Filter & Sort Summary Row
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(vertical = 4.dp)
        ) {
            item {
                AssistChip(
                    onClick = { showSortMenu = true },
                    label = { Text("الفرز: $sortLabel", fontSize = 11.sp) },
                    leadingIcon = {
                        Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(14.dp), tint = CinemaCrimson)
                    }
                )
            }

            if (currentCategory != "All" && onOpenCategoryPage != null) {
                item {
                    AssistChip(
                        onClick = { onOpenCategoryPage(currentCategory) },
                        label = { Text("فتح صفحة القسم الكاملة", fontSize = 11.sp, color = CinemaCrimson) },
                        leadingIcon = {
                            Icon(Icons.Default.GridView, contentDescription = null, modifier = Modifier.size(14.dp), tint = CinemaCrimson)
                        },
                        modifier = Modifier.testTag("explore_open_category_page_chip")
                    )
                }
            }

            if (hasActiveFilters) {
                item {
                    AssistChip(
                        onClick = { viewModel.resetExploreFilters() },
                        label = { Text("مسح الفلاتر", fontSize = 11.sp, color = CinemaCrimson) },
                        leadingIcon = {
                            Icon(Icons.Default.RestartAlt, contentDescription = "إعادة ضبط الفلاتر", modifier = Modifier.size(14.dp), tint = CinemaCrimson)
                        },
                        modifier = Modifier.testTag("explore_reset_filters_chip")
                    )
                }
            }

            items(years) { year ->
                val selected = selectedYear == year
                FilterChip(
                    selected = selected,
                    onClick = { viewModel.setSelectedYear(year) },
                    label = { Text(year?.toString() ?: "كل السنوات", fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CinemaCrimson,
                        selectedLabelColor = Color.White
                    )
                )
            }
        }

        // 5b. Minimum Rating Filter Chips
        val ratingOptions = listOf<Pair<Double?, String>>(
            null to "كل التقييمات",
            6.0 to "+6.0 ★",
            7.0 to "+7.0 ★",
            8.0 to "+8.0 ★"
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(bottom = 4.dp)
        ) {
            items(ratingOptions) { (ratingVal, label) ->
                val selected = minRating == ratingVal
                FilterChip(
                    selected = selected,
                    onClick = { viewModel.setMinRating(ratingVal) },
                    label = { Text(label, fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CinemaCrimson.copy(alpha = 0.2f),
                        selectedLabelColor = CinemaCrimson
                    ),
                    modifier = Modifier.testTag("explore_rating_${ratingVal ?: "all"}")
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // 6. Results Grid
        if (isLoading && exploreItems.isEmpty()) {
            ShimmerGridPlaceholder(columnsCount = if (isTablet) 4 else 3)
        } else if (exploreError != null && exploreItems.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                OfflineOrErrorState(
                    message = exploreError ?: "تعذر تحميل النتائج",
                    onRetry = { viewModel.retryExplore() }
                )
            }
        } else if (exploreItems.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                EmptyState(
                    message = "لا توجد نتائج مطابقة للفلاتر المختارة.",
                    actionLabel = "إعادة ضبط الفلاتر",
                    onActionClick = { viewModel.resetExploreFilters() }
                )
            }
        } else {
            PullToRefreshBox(
                isRefreshing = isLoading && exploreItems.isNotEmpty(),
                onRefresh = { viewModel.retryExplore() },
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
                    items(exploreItems, key = { it.id }) { movie ->
                        PosterMovieCard(
                            movie = movie,
                            onClick = {
                                if (searchQuery.isNotBlank()) {
                                    viewModel.commitSearchQuery(searchQuery)
                                }
                                onMovieClick(movie)
                            }
                        )
                    }

                    if (isLoadingMore) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    color = CinemaCrimson,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
