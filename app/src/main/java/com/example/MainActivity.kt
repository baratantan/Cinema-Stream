package com.example

import android.annotation.SuppressLint
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.security.AppIntegrityGuard
import com.example.ui.MovieViewModel
import com.example.ui.components.LocalIsInPipMode
import com.example.ui.components.enterCinemaPipMode
import com.example.ui.screens.AnimeScreen
import com.example.ui.screens.ArabicMoviesScreen
import com.example.ui.screens.ArabicSeriesScreen
import com.example.ui.screens.CategoryCatalogScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DetailScreen
import com.example.ui.screens.ExploreScreen
import com.example.ui.screens.ForeignMoviesScreen
import com.example.ui.screens.ForeignSeriesScreen
import com.example.ui.screens.PopularMoviesScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.TrendingScreen
import com.example.ui.screens.WatchlistScreen
import com.example.ui.theme.CinemaCrimson
import com.example.ui.theme.MyApplicationTheme

private data class CinemaNavDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val TopLevelDestinations = listOf(
    CinemaNavDestination(
        route = "home",
        label = "الرئيسية",
        selectedIcon = Icons.Filled.Home,
        unselectedIcon = Icons.Outlined.Home,
        testTag = "nav_home"
    ),
    CinemaNavDestination(
        route = "explore",
        label = "استكشاف",
        selectedIcon = Icons.Filled.Explore,
        unselectedIcon = Icons.Outlined.Explore,
        testTag = "nav_explore"
    ),
    CinemaNavDestination(
        route = "library",
        label = "مكتبتي",
        selectedIcon = Icons.Filled.Bookmark,
        unselectedIcon = Icons.Outlined.BookmarkBorder,
        testTag = "nav_library"
    ),
    CinemaNavDestination(
        route = "settings",
        label = "الإعدادات",
        selectedIcon = Icons.Filled.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        testTag = "nav_settings"
    )
)

private val TopLevelRoutes = TopLevelDestinations.map { it.route }.toSet()

class MainActivity : ComponentActivity() {
    private var isPlayerActive = false
    private var isInPipModeState by mutableStateOf(false)

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (isPlayerActive && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            enterCinemaPipMode(this)
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipModeState = isInPictureInPictureMode
    }

    @SuppressLint("UnusedBoxWithConstraintsScope")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        runCatching { WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG) }
        enableEdgeToEdge()
        setContent {
            val isReleaseTampered = remember { AppIntegrityGuard.isReleaseTampered(this@MainActivity) }
            if (isReleaseTampered) {
                MyApplicationTheme(darkTheme = true, dynamicColor = false) {
                    SecurityTamperBlockedScreen()
                }
                return@setContent
            }

            val viewModel: MovieViewModel = viewModel(
                factory = MovieViewModel.Factory(application)
            )
            val isDarkTheme by viewModel.isDarkTheme.collectAsState()
            val isPlaying by viewModel.isPlaying.collectAsState()

            LaunchedEffect(isPlaying) {
                isPlayerActive = isPlaying
            }

            CompositionLocalProvider(LocalIsInPipMode provides isInPipModeState) {
                MyApplicationTheme(darkTheme = isDarkTheme, dynamicColor = false) {
                    val navController = rememberNavController()
                    val navBackStackEntry by navController.currentBackStackEntryAsState()
                    val currentRoute = navBackStackEntry?.destination?.route
                    val showNavChrome = currentRoute in TopLevelRoutes && !isInPipModeState

                    val navigateTopLevel: (String) -> Unit = { route ->
                        if (currentRoute != route) {
                            navController.navigate(route) {
                                popUpTo("home") {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    }

                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val useNavigationRail = maxWidth >= 600.dp

                        if (useNavigationRail && showNavChrome) {
                            Row(modifier = Modifier.fillMaxSize()) {
                                CinemaNavigationRail(
                                    currentRoute = currentRoute,
                                    onSelectRoute = navigateTopLevel
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                ) {
                                    CinemaNavHost(
                                        navController = navController,
                                        viewModel = viewModel,
                                        onNavigateTab = navigateTopLevel,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        } else {
                            Scaffold(
                                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                                containerColor = MaterialTheme.colorScheme.background,
                                bottomBar = {
                                    if (showNavChrome) {
                                        CinemaBottomBar(
                                            currentRoute = currentRoute,
                                            onSelectRoute = navigateTopLevel
                                        )
                                    }
                                }
                            ) { innerPadding ->
                                CinemaNavHost(
                                    navController = navController,
                                    viewModel = viewModel,
                                    onNavigateTab = navigateTopLevel,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(innerPadding)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CinemaNavHost(
    navController: NavHostController,
    viewModel: MovieViewModel,
    onNavigateTab: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    NavHost(
        navController = navController,
        startDestination = "splash",
        modifier = modifier
    ) {
        composable("splash") {
            SplashScreen(
                onSplashComplete = {
                    navController.navigate("home") {
                        popUpTo("splash") { inclusive = true }
                    }
                }
            )
        }

        composable("home") {
            DashboardScreen(
                viewModel = viewModel,
                onMovieClick = { movie ->
                    viewModel.selectMovie(movie)
                    navController.navigate("detail")
                },
                onResumeClick = { movie, season, episode ->
                    viewModel.resumeMovie(movie, season, episode)
                    navController.navigate("detail")
                },
                onSearchNavigate = {
                    onNavigateTab("explore")
                },
                onSeeAllCategory = { category ->
                    navController.navigate(dedicatedCategoryRoute(category))
                }
            )
        }

        composable("foreign_movies") {
            ForeignMoviesScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onMovieClick = { movie ->
                    viewModel.selectMovie(movie)
                    navController.navigate("detail")
                }
            )
        }

        composable("arabic_movies") {
            ArabicMoviesScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onMovieClick = { movie ->
                    viewModel.selectMovie(movie)
                    navController.navigate("detail")
                }
            )
        }

        composable("foreign_series") {
            ForeignSeriesScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onMovieClick = { movie ->
                    viewModel.selectMovie(movie)
                    navController.navigate("detail")
                }
            )
        }

        composable("arabic_series") {
            ArabicSeriesScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onMovieClick = { movie ->
                    viewModel.selectMovie(movie)
                    navController.navigate("detail")
                }
            )
        }

        composable("anime") {
            AnimeScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onMovieClick = { movie ->
                    viewModel.selectMovie(movie)
                    navController.navigate("detail")
                }
            )
        }

        composable("popular_movies") {
            PopularMoviesScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onMovieClick = { movie ->
                    viewModel.selectMovie(movie)
                    navController.navigate("detail")
                }
            )
        }

        composable("trending") {
            TrendingScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onMovieClick = { movie ->
                    viewModel.selectMovie(movie)
                    navController.navigate("detail")
                }
            )
        }

        composable(
            route = "category/{categoryKey}",
            arguments = listOf(navArgument("categoryKey") { type = NavType.StringType })
        ) { backStackEntry ->
            val rawKey = backStackEntry.arguments?.getString("categoryKey") ?: "Foreign Movies"
            val categoryKey = android.net.Uri.decode(rawKey)
            CategoryCatalogScreen(
                categoryKey = categoryKey,
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onMovieClick = { movie ->
                    viewModel.selectMovie(movie)
                    navController.navigate("detail")
                }
            )
        }

        composable("explore") {
            ExploreScreen(
                viewModel = viewModel,
                onMovieClick = { movie ->
                    viewModel.selectMovie(movie)
                    navController.navigate("detail")
                },
                onOpenCategoryPage = { category ->
                    navController.navigate(dedicatedCategoryRoute(category))
                }
            )
        }

        composable("library") {
            WatchlistScreen(
                viewModel = viewModel,
                onItemClick = { _ ->
                    navController.navigate("detail")
                }
            )
        }

        composable("settings") {
            SettingsScreen(
                viewModel = viewModel
            )
        }

        composable("detail") {
            DetailScreen(
                viewModel = viewModel,
                onBack = {
                    viewModel.selectMovie(null)
                    navController.popBackStack()
                }
            )
        }
    }
}

@Composable
private fun CinemaBottomBar(
    currentRoute: String?,
    onSelectRoute: (String) -> Unit
) {
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp,
        modifier = Modifier.navigationBarsPadding()
    ) {
        TopLevelDestinations.forEach { dest ->
            val selected = currentRoute == dest.route
            NavigationBarItem(
                selected = selected,
                onClick = { onSelectRoute(dest.route) },
                icon = {
                    Icon(
                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                        contentDescription = dest.label
                    )
                },
                label = {
                    Text(
                        text = dest.label,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = CinemaCrimson,
                    selectedTextColor = CinemaCrimson,
                    indicatorColor = CinemaCrimson.copy(alpha = 0.14f),
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                modifier = Modifier.testTag(dest.testTag)
            )
        }
    }
}

@Composable
private fun CinemaNavigationRail(
    currentRoute: String?,
    onSelectRoute: (String) -> Unit
) {
    NavigationRail(
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxHeight()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Spacer(modifier = Modifier.weight(1f))
        TopLevelDestinations.forEach { dest ->
            val selected = currentRoute == dest.route
            NavigationRailItem(
                selected = selected,
                onClick = { onSelectRoute(dest.route) },
                icon = {
                    Icon(
                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                        contentDescription = dest.label
                    )
                },
                label = {
                    Text(
                        text = dest.label,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1
                    )
                },
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = CinemaCrimson,
                    selectedTextColor = CinemaCrimson,
                    indicatorColor = CinemaCrimson.copy(alpha = 0.14f),
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                modifier = Modifier.testTag(dest.testTag)
            )
        }
        Spacer(modifier = Modifier.weight(1f))
    }
}

@Composable
private fun SecurityTamperBlockedScreen() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF070708))
            .padding(28.dp)
            .testTag("security_tamper_blocked_screen"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Default.Security,
                contentDescription = "تنبيه أمني",
                tint = CinemaCrimson,
                modifier = Modifier.size(64.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "تم إيقاف التشغيل لحماية التطبيق",
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Black,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "تم رصد تعديل غير مصرح به أو أداة تصحيح وفك تشفير على هذا الإصدار.",
                color = Color(0xFFA6A6B2),
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                lineHeight = 20.sp
            )
        }
    }
}

private fun dedicatedCategoryRoute(category: String): String = when (category) {
    "Foreign Movies" -> "foreign_movies"
    "Arabic Movies" -> "arabic_movies"
    "Foreign Series" -> "foreign_series"
    "Arabic Series" -> "arabic_series"
    "Anime" -> "anime"
    "Popular Movies" -> "popular_movies"
    "Trending" -> "trending"
    else -> "category/${android.net.Uri.encode(category)}"
}

