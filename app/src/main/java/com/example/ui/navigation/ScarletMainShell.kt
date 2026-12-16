package com.example.ui.navigation

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.R
import com.example.di.ServiceLocator
import com.example.domain.model.MediaItem
import com.example.ui.components.GlassCard
import com.example.ui.components.LuxuryBackdropContainer
import com.example.ui.screens.DetailsScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MoviesCatalogScreen
import com.example.ui.screens.PlaybackRequest
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.TvShowsCatalogScreen
import com.example.ui.screens.VideoPlayerScreen
import com.example.ui.theme.LocalScarletGlass
import com.example.ui.theme.ScarletTheme
import com.example.ui.viewmodel.DetailsViewModel
import com.example.ui.viewmodel.MainViewModel

const val ROUTE_HOME = "home"
const val ROUTE_MOVIES = "movies"
const val ROUTE_TV_SHOWS = "tv_shows"
const val ROUTE_SEARCH = "search"
const val ROUTE_PROFILE = "profile"
const val ROUTE_DETAILS = "details?mediaId={mediaId}&titleHint={titleHint}"
const val ROUTE_PLAYER = "player"

private data class BottomTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val bottomTabs = listOf(
    BottomTab(ROUTE_HOME, R.string.nav_home, Icons.Rounded.Home, Icons.Outlined.Home, "nav_home"),
    BottomTab(ROUTE_MOVIES, R.string.nav_movies, Icons.Rounded.Movie, Icons.Outlined.Movie, "nav_movies"),
    BottomTab(ROUTE_TV_SHOWS, R.string.nav_tv_shows, Icons.Rounded.LiveTv, Icons.Outlined.LiveTv, "nav_tv_shows"),
    BottomTab(ROUTE_SEARCH, R.string.nav_search, Icons.Rounded.Search, Icons.Outlined.Search, "nav_search"),
    BottomTab(ROUTE_PROFILE, R.string.nav_profile, Icons.Rounded.Person, Icons.Outlined.Person, "nav_profile")
)

@Composable
fun ScarletMainShell() {
    val context = LocalContext.current

    val mainViewModel: MainViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                MainViewModel(
                    userDataRepository = ServiceLocator.provideUserDataRepository(app),
                    streamingRepository = ServiceLocator.provideStreamingRepository(app),
                    themeStore = ServiceLocator.provideThemePreferences(app)
                )
            }
        }
    )

    val themeMode by mainViewModel.themeMode.collectAsStateWithLifecycle()
    val accentOption by mainViewModel.accentOption.collectAsStateWithLifecycle()
    val viewerName by mainViewModel.viewerName.collectAsStateWithLifecycle()
    val watchlist by mainViewModel.watchlist.collectAsStateWithLifecycle()
    val continueWatching by mainViewModel.continueWatching.collectAsStateWithLifecycle()
    val backendConfig by mainViewModel.backendConfig.collectAsStateWithLifecycle()
    val contentConfig by mainViewModel.contentConfig.collectAsStateWithLifecycle()
    val settingsConfig by mainViewModel.settingsConfig.collectAsStateWithLifecycle()

    val homeState by mainViewModel.homeState.collectAsStateWithLifecycle()
    val moviesState by mainViewModel.moviesState.collectAsStateWithLifecycle()
    val tvShowsState by mainViewModel.tvShowsState.collectAsStateWithLifecycle()
    val categories by mainViewModel.categoriesState.collectAsStateWithLifecycle()
    val selectedCategoryPath by mainViewModel.selectedCategoryPath.collectAsStateWithLifecycle()
    val searchQuery by mainViewModel.searchQuery.collectAsStateWithLifecycle()
    val searchState by mainViewModel.searchState.collectAsStateWithLifecycle()

    var activePlaybackRequest by remember { mutableStateOf<PlaybackRequest?>(null) }

    ScarletTheme(themeMode = themeMode, accent = accentOption) {
        if (settingsConfig?.maintenanceMode == true) {
            MaintenanceScreen(
                message = settingsConfig?.maintenanceMessage
                    ?.takeIf { it.isNotBlank() }
                    ?: "Scarlet is undergoing scheduled maintenance. Please check back shortly."
            )
            return@ScarletTheme
        }

        val navController = rememberNavController()
        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = navBackStackEntry?.destination?.route
        val showChromeNav = currentRoute in bottomTabs.map { it.route }

        val openDetails: (MediaItem) -> Unit = { item ->
            if (item.id.isNotBlank()) {
                val encId = Uri.encode(item.id)
                val encTitle = Uri.encode(item.title)
                navController.navigate("details?mediaId=$encId&titleHint=$encTitle")
            }
        }

        val openPlayback: (PlaybackRequest) -> Unit = { req ->
            if (req.sources.isNotEmpty()) {
                activePlaybackRequest = req
                navController.navigate(ROUTE_PLAYER)
            }
        }

        val resumeFromDoc: (com.example.data.model.ContinueWatchingDoc) -> Unit = { doc ->
            if (doc.mediaId.isNotBlank()) {
                val encId = Uri.encode(doc.mediaId)
                val encTitle = Uri.encode(doc.title)
                navController.navigate("details?mediaId=$encId&titleHint=$encTitle")
            }
        }

        LuxuryBackdropContainer {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useNavigationRail = maxWidth >= 600.dp

                Row(modifier = Modifier.fillMaxSize()) {
                    if (useNavigationRail && showChromeNav) {
                        NavigationRail(
                            containerColor = LocalScarletGlass.current.glassFill,
                            windowInsets = WindowInsets(0, 0, 0, 0),
                            modifier = Modifier
                                .fillMaxHeight()
                                .statusBarsPadding()
                        ) {
                            Spacer(modifier = Modifier.height(16.dp))
                            bottomTabs.forEach { tab ->
                                val selected = currentRoute == tab.route
                                val label = stringResource(tab.labelRes)
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(tab.route) {
                                            popUpTo(ROUTE_HOME) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = {
                                        Icon(
                                            if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = label
                                        )
                                    },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag(tab.testTag)
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        NavHost(
                            navController = navController,
                            startDestination = ROUTE_HOME,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            composable(ROUTE_HOME) {
                                HomeScreen(
                                    homeState = homeState,
                                    continueWatching = continueWatching,
                                    watchlist = watchlist,
                                    contentConfig = contentConfig,
                                    onRetry = { mainViewModel.refreshAll() },
                                    onMediaClick = openDetails,
                                    onResumeClick = resumeFromDoc,
                                    onCategoryClick = { cat ->
                                        mainViewModel.selectCategory(cat.path)
                                        navController.navigate(ROUTE_MOVIES) {
                                            popUpTo(ROUTE_HOME) { saveState = true }
                                            launchSingleTop = true
                                        }
                                    },
                                    onToggleWatchlist = { mainViewModel.toggleWatchlist(it) },
                                    modifier = Modifier.statusBarsPadding()
                                )
                            }

                            composable(ROUTE_MOVIES) {
                                MoviesCatalogScreen(
                                    moviesState = moviesState,
                                    categories = categories,
                                    selectedCategoryPath = selectedCategoryPath,
                                    onSelectCategory = { mainViewModel.selectCategory(it) },
                                    onRetry = { mainViewModel.refreshAll() },
                                    onMediaClick = openDetails,
                                    modifier = Modifier.statusBarsPadding()
                                )
                            }

                            composable(ROUTE_TV_SHOWS) {
                                TvShowsCatalogScreen(
                                    tvShowsState = tvShowsState,
                                    onRetry = { mainViewModel.refreshAll() },
                                    onMediaClick = openDetails,
                                    modifier = Modifier.statusBarsPadding()
                                )
                            }

                            composable(ROUTE_SEARCH) {
                                SearchScreen(
                                    query = searchQuery,
                                    searchState = searchState,
                                    onQueryChange = { mainViewModel.onSearchQueryChanged(it) },
                                    onMediaClick = openDetails,
                                    modifier = Modifier.statusBarsPadding()
                                )
                            }

                            composable(ROUTE_PROFILE) {
                                ProfileScreen(
                                    viewerName = viewerName,
                                    watchlist = watchlist,
                                    continueWatching = continueWatching,
                                    currentTheme = themeMode,
                                    currentAccent = accentOption,
                                    onThemeChange = { mode -> mainViewModel.updateThemeAndAccent(mode, accentOption) },
                                    onAccentChange = { acc -> mainViewModel.updateThemeAndAccent(themeMode, acc) },
                                    onOpenMedia = openDetails,
                                    onResumeClick = resumeFromDoc,
                                    onRemoveWatchlist = { mainViewModel.removeWatchlistByMediaId(it) },
                                    modifier = Modifier.statusBarsPadding()
                                )
                            }

                            composable(
                                route = ROUTE_DETAILS,
                                arguments = listOf(
                                    navArgument("mediaId") {
                                        type = NavType.StringType
                                        defaultValue = ""
                                    },
                                    navArgument("titleHint") {
                                        type = NavType.StringType
                                        defaultValue = ""
                                    }
                                )
                            ) { backStackEntry ->
                                val encodedId = backStackEntry.arguments?.getString("mediaId").orEmpty()
                                val encodedTitle = backStackEntry.arguments?.getString("titleHint").orEmpty()
                                val mediaId = Uri.decode(encodedId)
                                val titleHint = Uri.decode(encodedTitle)

                                val detailsVm: DetailsViewModel = viewModel(
                                    key = "details_${mediaId.ifBlank { "empty" }}",
                                    factory = viewModelFactory {
                                        initializer {
                                            val app = checkNotNull(this[APPLICATION_KEY])
                                            DetailsViewModel(
                                                streamingRepository = ServiceLocator.provideStreamingRepository(app),
                                                userDataRepository = ServiceLocator.provideUserDataRepository(app),
                                                mediaId = mediaId,
                                                titleHint = titleHint
                                            )
                                        }
                                    }
                                )

                                val isInWatchlist = watchlist.any { it.mediaId == mediaId }
                                val resumeRecord = continueWatching.firstOrNull { it.mediaId == mediaId }
                                val downloadsEnabled = settingsConfig?.downloadsEnabled ?: true

                                DetailsScreen(
                                    viewModel = detailsVm,
                                    isInWatchlist = isInWatchlist,
                                    resumeRecord = resumeRecord,
                                    downloadsEnabled = downloadsEnabled,
                                    onBack = { navController.popBackStack() },
                                    onPlay = openPlayback,
                                    onOpenSimilar = openDetails
                                )
                            }

                            composable(ROUTE_PLAYER) {
                                val req = activePlaybackRequest
                                if (req != null) {
                                    VideoPlayerScreen(
                                        request = req,
                                        proxyBaseUrl = backendConfig?.proxyBaseUrl.orEmpty(),
                                        userDataRepository = ServiceLocator.provideUserDataRepository(context),
                                        onBack = { navController.popBackStack() }
                                    )
                                } else {
                                    androidx.compose.runtime.LaunchedEffect(Unit) {
                                        navController.popBackStack()
                                    }
                                }
                            }
                        }

                        if (!useNavigationRail && showChromeNav) {
                            GlassBottomBar(
                                currentRoute = currentRoute,
                                onNavigate = { route ->
                                    navController.navigate(route) {
                                        popUpTo(ROUTE_HOME) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .navigationBarsPadding()
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GlassBottomBar(
    currentRoute: String?,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalScarletGlass.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        color = glass.glassElevated,
        border = BorderStroke(
            1.dp,
            Brush.linearGradient(
                colors = listOf(
                    glass.glassBorder,
                    glass.accent.primary.copy(alpha = 0.35f)
                )
            )
        ),
        shadowElevation = 12.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            bottomTabs.forEach { tab ->
                val selected = currentRoute == tab.route
                val label = stringResource(tab.labelRes)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            if (selected) glass.accent.primary.copy(alpha = 0.22f)
                            else Color.Transparent
                        )
                        .clickable { onNavigate(tab.route) }
                        .padding(vertical = 8.dp)
                        .testTag(tab.testTag),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                        contentDescription = label,
                        tint = if (selected) glass.accent.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        color = if (selected) glass.accent.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun MaintenanceScreen(message: String) {
    LuxuryBackdropContainer {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            GlassCard(elevated = true, accentBorder = true) {
                Column(
                    modifier = Modifier.padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Build,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(44.dp)
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = stringResource(R.string.maintenance_title),
                        style = MaterialTheme.typography.headlineMedium,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}
