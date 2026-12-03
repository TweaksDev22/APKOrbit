package com.apkorbit.store.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.apkorbit.store.R
import com.apkorbit.store.ui.screens.AccountScreen
import com.apkorbit.store.ui.screens.DetailsScreen
import com.apkorbit.store.ui.screens.DiscoverScreen
import com.apkorbit.store.ui.screens.MyAppsScreen
import com.apkorbit.store.ui.screens.SearchScreen
import com.apkorbit.store.ui.screens.SignInScreen
import com.apkorbit.store.ui.theme.OrbitBackground
import com.apkorbit.store.ui.theme.OrbitColors
import com.apkorbit.store.ui.theme.glass
import kotlinx.coroutines.flow.Flow

object Routes {
    /** First screen, and where the app returns whenever no account is active. */
    const val SIGN_IN = "sign_in"
    /** "Add account" from the Account tab: same screen, with a way back. */
    const val ADD_ACCOUNT = "add_account"
    const val DISCOVER = "discover"
    const val SEARCH = "search"
    const val MY_APPS = "my_apps"
    const val ACCOUNT = "account"
    const val DETAILS = "app/{pkg}"
    /** Not a route: sent through deep links by the "updates available" notification. */
    const val UPDATES_LINK = "__updates__"
    const val SEARCH_LINK = "__search__"
    const val DOWNLOADS_LINK = "__downloads__"
    const val COLLECTIONS_LINK = "__collections__"
    const val SETTINGS_LINK = "__settings__"
    const val DOWNLOADS = "downloads"
    const val COLLECTIONS = "collections"
    const val COLLECTION = "collection/{id}"
    fun collection(id: String) = "collection/$id"
    fun details(pkg: String) = "app/$pkg"
    const val REVIEWS = "reviews/{pkg}"
    const val CATEGORY = "category?url={url}&title={title}"
    const val DEVELOPER = "developer/{id}?name={name}"
    const val HISTORY = "history"
    const val PRIVACY = "privacy"
    const val SETTINGS = "settings"
    const val WELCOME = "welcome"
    fun reviews(pkg: String) = "reviews/$pkg"
    fun category(url: String, title: String) = "category?url=${android.net.Uri.encode(url)}&title=${android.net.Uri.encode(title)}"
    fun developer(id: String, name: String) = "developer/${android.net.Uri.encode(id)}?name=${android.net.Uri.encode(name)}"
}

private data class Tab(val route: String, val label: Int, val icon: ImageVector)

private val tabs = listOf(
    Tab(Routes.DISCOVER, R.string.nav_discover, Icons.Rounded.Explore),
    Tab(Routes.SEARCH, R.string.nav_search, Icons.Rounded.Search),
    Tab(Routes.MY_APPS, R.string.nav_my_apps, Icons.Rounded.Apps),
    Tab(Routes.ACCOUNT, R.string.nav_account, Icons.Rounded.AccountCircle),
)

/** [deepLinks] emits package names from market:// and play.google.com links. */
@Composable
fun OrbitNavHost(deepLinks: Flow<String>, hinge: Hinge? = null) {
    val nav = rememberNavController()
    val g = graph
    val start = remember { if (g.accounts.active.value != null) Routes.DISCOVER else Routes.SIGN_IN }
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val active by g.accounts.active.collectAsState()

    // Tablets and unfolded phones: the list on one side, the app's page on the other.
    val layout = rememberOrbitLayout(hinge)
    val wide = layout.twoPane
    var paneApp by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf<String?>(null) }
    val openApp: (String) -> Unit = { pkg -> if (wide) paneApp = pkg else nav.navigate(Routes.details(pkg)) }

    // Ask once for notifications (Android 13+), after the user is signed in.
    val askNotifications = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { }
    LaunchedEffect(active != null) {
        if (active != null && android.os.Build.VERSION.SDK_INT >= 33 && !g.settings.askedNotifications) {
            g.settings.askedNotifications = true
            askNotifications.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Always signed in: losing the active account (removed, or microG revoked it) goes back to sign-in.
    LaunchedEffect(active == null) {
        val current = nav.currentDestination?.route ?: return@LaunchedEffect
        if (active == null && current != Routes.SIGN_IN) {
            nav.navigate(Routes.SIGN_IN) { popUpTo(0) { inclusive = true } }
        }
    }
    // Room under the floating bar so lists can scroll their last item above it (none with a rail).
    val barSpace = PaddingValues(bottom = if (layout.rail) 16.dp else 96.dp)
    // Opening animation, once per launch (not on rotation or language change).
    var splash by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(true) }
    val showNav = !splash && tabs.any { it.route == route }
    val railSpace by androidx.compose.animation.core.animateDpAsState(
        if (layout.rail && showNav) OrbitLayout.RAIL_WIDTH else 0.dp, label = "rail",
    )

    LaunchedEffect(Unit) {
        deepLinks.collect { link ->
            if (g.accounts.active.value == null) return@collect
            when (link) {
                Routes.UPDATES_LINK -> nav.navigate(Routes.MY_APPS) { popUpTo(Routes.DISCOVER); launchSingleTop = true }
                Routes.SEARCH_LINK -> nav.navigate(Routes.SEARCH) { popUpTo(Routes.DISCOVER); launchSingleTop = true }
                Routes.DOWNLOADS_LINK -> nav.navigate(Routes.DOWNLOADS) { launchSingleTop = true }
                Routes.COLLECTIONS_LINK -> nav.navigate(Routes.COLLECTIONS) { launchSingleTop = true }
                Routes.SETTINGS_LINK -> nav.navigate(Routes.SETTINGS) { launchSingleTop = true }
                else -> nav.navigate(Routes.details(link))
            }
        }
    }

    androidx.compose.runtime.CompositionLocalProvider(LocalOrbitLayout provides layout) {
    OrbitBackground {
        NavHost(
            nav,
            startDestination = start,
            modifier = (if (wide) Modifier.align(Alignment.CenterStart).fillMaxHeight().fillMaxWidth(layout.listFraction) else Modifier.fillMaxSize())
                .padding(start = railSpace),
            // Screens drift in slightly enlarged and settle, like coming into orbit.
            enterTransition = { fadeIn(androidx.compose.animation.core.tween(280)) + androidx.compose.animation.scaleIn(androidx.compose.animation.core.tween(280), initialScale = 0.94f) },
            exitTransition = { fadeOut(androidx.compose.animation.core.tween(180)) },
            popEnterTransition = { fadeIn(androidx.compose.animation.core.tween(240)) },
            popExitTransition = { fadeOut(androidx.compose.animation.core.tween(200)) + androidx.compose.animation.scaleOut(androidx.compose.animation.core.tween(200), targetScale = 0.94f) },
        ) {
            composable(Routes.SIGN_IN) {
                Readable {
                SignInScreen(onDone = {
                    // First time: a short guide before the store.
                    nav.navigate(if (g.settings.onboardingDone) Routes.DISCOVER else Routes.WELCOME) { popUpTo(0) { inclusive = true } }
                })
                }
            }
            composable(Routes.WELCOME) {
                Readable {
                com.apkorbit.store.ui.screens.WelcomeScreen(onDone = { nav.navigate(Routes.DISCOVER) { popUpTo(0) { inclusive = true } } })
                }
            }
            composable(Routes.ADD_ACCOUNT) {
                Readable {
                SignInScreen(onDone = { nav.popBackStack() }, onCancel = { nav.popBackStack() })
                }
            }
            composable(Routes.DISCOVER) {
                DiscoverScreen(
                    onApp = openApp,
                    contentPadding = barSpace,
                    onCategory = { url, title -> nav.navigate(Routes.category(url, title)) },
                    onDeveloper = { id, name -> nav.navigate(Routes.developer(id, name)) },
                )
            }
            composable(Routes.SEARCH) { SearchScreen(onApp = openApp, contentPadding = barSpace) }
            composable(Routes.MY_APPS) {
                MyAppsScreen(
                    onApp = openApp,
                    onSignIn = { nav.navigate(Routes.ADD_ACCOUNT) },
                    contentPadding = barSpace,
                    onDownloads = { nav.navigate(Routes.DOWNLOADS) },
                    onCollections = { nav.navigate(Routes.COLLECTIONS) },
                )
            }
            composable(Routes.ACCOUNT) {
                AccountScreen(
                    onAddAccount = { nav.navigate(Routes.ADD_ACCOUNT) },
                    contentPadding = barSpace,
                    onHistory = { nav.navigate(Routes.HISTORY) },
                    onSettings = { nav.navigate(Routes.SETTINGS) },
                    onPrivacy = { nav.navigate(Routes.PRIVACY) },
                )
            }
            composable(Routes.DETAILS, arguments = listOf(navArgument("pkg") { type = NavType.StringType })) { e ->
                Readable {
                DetailsScreen(
                    packageName = e.arguments?.getString("pkg").orEmpty(),
                    onBack = { nav.popBackStack() },
                    onSignIn = { nav.navigate(Routes.ADD_ACCOUNT) },
                    onApp = openApp,
                    onDeveloper = { id, name -> nav.navigate(Routes.developer(id, name)) },
                    onReviews = { nav.navigate(Routes.reviews(it)) },
                )
                }
            }
            composable(Routes.REVIEWS, arguments = listOf(navArgument("pkg") { type = NavType.StringType })) { e ->
                Readable {
                com.apkorbit.store.ui.screens.ReviewsScreen(e.arguments?.getString("pkg").orEmpty(), onBack = { nav.popBackStack() })
                }
            }
            composable(
                Routes.CATEGORY,
                arguments = listOf(
                    navArgument("url") { type = NavType.StringType; defaultValue = "" },
                    navArgument("title") { type = NavType.StringType; defaultValue = "" },
                ),
            ) { e ->
                com.apkorbit.store.ui.screens.CategoryScreen(
                    e.arguments?.getString("url").orEmpty(), e.arguments?.getString("title").orEmpty(),
                    onApp = openApp, onBack = { nav.popBackStack() },
                )
            }
            composable(
                Routes.DEVELOPER,
                arguments = listOf(
                    navArgument("id") { type = NavType.StringType },
                    navArgument("name") { type = NavType.StringType; defaultValue = "" },
                ),
            ) { e ->
                com.apkorbit.store.ui.screens.DeveloperScreen(
                    e.arguments?.getString("id").orEmpty(), e.arguments?.getString("name").orEmpty(),
                    onApp = openApp, onBack = { nav.popBackStack() },
                )
            }
            composable(Routes.DOWNLOADS) {
                Readable {
                com.apkorbit.store.ui.screens.DownloadsScreen(onApp = openApp, onBack = { nav.popBackStack() })
                }
            }
            composable(Routes.COLLECTIONS) {
                com.apkorbit.store.ui.screens.CollectionsScreen(onOpen = { nav.navigate(Routes.collection(it)) }, onBack = { nav.popBackStack() })
            }
            composable(Routes.COLLECTION, arguments = listOf(navArgument("id") { type = NavType.StringType })) { e ->
                com.apkorbit.store.ui.screens.CollectionScreen(
                    e.arguments?.getString("id").orEmpty(), onApp = openApp, onBack = { nav.popBackStack() },
                )
            }
            composable(Routes.SETTINGS) {
                Readable {
                com.apkorbit.store.ui.screens.SettingsScreen(onBack = { nav.popBackStack() })
                }
            }
            composable(Routes.HISTORY) {
                Readable {
                com.apkorbit.store.ui.screens.HistoryScreen(onApp = openApp, onBack = { nav.popBackStack() })
                }
            }
            composable(Routes.PRIVACY) {
                Readable {
                com.apkorbit.store.ui.screens.PrivacyScreen(onBack = { nav.popBackStack() }, onApp = openApp)
                }
            }
        }

        // The app pane on wide screens.
        if (wide) {
            Box(
                Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(1f - layout.listFraction)
                    // Keep clear of a foldable's hinge.
                    .padding(start = maxOf(8.dp, layout.hingeGap), top = 8.dp, end = 8.dp, bottom = 8.dp)
                    .glass(MaterialTheme.shapes.large),
            ) {
                val pkg = paneApp
                if (pkg == null) {
                    com.apkorbit.store.ui.components.Message(stringResource(R.string.pane_empty))
                } else {
                    androidx.compose.runtime.key(pkg) {
                        DetailsScreen(
                            packageName = pkg,
                            onBack = { paneApp = null },
                            onSignIn = { nav.navigate(Routes.ADD_ACCOUNT) },
                            onApp = openApp,
                            onDeveloper = { id, name -> nav.navigate(Routes.developer(id, name)) },
                            onReviews = { nav.navigate(Routes.reviews(it)) },
                        )
                    }
                }
            }
        }

        // Offline: showing the last saved copy.
        val offline by g.store.offline.collectAsState()
        AnimatedVisibility(offline, modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 6.dp)) {
            Text(
                stringResource(R.string.offline_banner),
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.glass(CircleShape, strong = true).padding(horizontal = 14.dp, vertical = 6.dp),
            )
        }

        AnimatedVisibility(splash, exit = fadeOut(androidx.compose.animation.core.tween(400))) {
            com.apkorbit.store.ui.components.OrbitSplash { splash = false }
        }

        if (layout.rail) {
            AnimatedVisibility(
                visible = showNav,
                enter = androidx.compose.animation.slideInHorizontally { -it } + fadeIn(),
                exit = androidx.compose.animation.slideOutHorizontally { -it } + fadeOut(),
                modifier = Modifier.align(Alignment.CenterStart),
            ) {
                OrbitRail(current = route, nav = nav, labels = !layout.largeText)
            }
        } else {
            AnimatedVisibility(
                visible = showNav,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
                modifier = if (wide) Modifier.align(Alignment.BottomStart).fillMaxWidth(layout.listFraction) else Modifier.align(Alignment.BottomCenter),
            ) {
                PillBar(current = route, nav = nav, labels = !layout.largeText)
            }
        }

        // "What's new" once after APKOrbit updated (not on a first install: the guide covers it).
        var whatsNew by remember {
            androidx.compose.runtime.mutableStateOf(g.settings.onboardingDone && g.settings.lastSeenVersion != g.selfUpdate.currentVersion)
        }
        if (whatsNew && !splash && active != null) {
            com.apkorbit.store.ui.screens.WhatsNewSheet(onDismiss = {
                g.settings.lastSeenVersion = g.selfUpdate.currentVersion
                whatsNew = false
            })
        }
    }
    }
}

private fun NavHostController.goTo(tab: Tab) = navigate(tab.route) {
    popUpTo(Routes.DISCOVER) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

/** One destination in the bar or rail: icon, and the label unless text is very large. */
@Composable
private fun TabItem(tab: Tab, selected: Boolean, labels: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val scale by animateFloatAsState(if (selected) 1f else 0.92f, label = "tab")
    val label = stringResource(tab.label)
    Column(
        modifier
            .clip(CircleShape)
            .then(if (selected) Modifier.background(OrbitColors.Accent) else Modifier)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .graphicsLayer { scaleX = scale; scaleY = scale },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        val tint = if (selected) OrbitColors.OnAccent else OrbitColors.TextDim
        Icon(tab.icon, if (labels) null else label, tint = tint, modifier = Modifier.size(22.dp))
        if (labels) {
            Text(
                label, style = MaterialTheme.typography.labelMedium, color = tint,
                maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
        }
    }
}

/** APKOrbit's floating capsule navigation bar (phones). */
@Composable
private fun PillBar(current: String?, nav: NavHostController, labels: Boolean) {
    Row(
        Modifier
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 14.dp)
            .fillMaxWidth()
            .height(66.dp)
            .shadow(28.dp, CircleShape, ambientColor = OrbitColors.Blue, spotColor = OrbitColors.Teal)
            .background(OrbitColors.Bar, CircleShape) // keeps labels readable over scrolling content
            .glass(CircleShape, strong = true)
            .padding(6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEach { tab ->
            val selected = tab.route == current
            TabItem(tab, selected, labels, Modifier.weight(1f).fillMaxSize()) { if (!selected) nav.goTo(tab) }
        }
    }
}

/** The same bar standing on the side: tablets, unfolded phones and phones held sideways. */
@Composable
private fun OrbitRail(current: String?, nav: NavHostController, labels: Boolean) {
    Column(
        Modifier
            .systemBarsPadding()
            .displayCutoutPadding()
            .padding(start = 12.dp, top = 12.dp, bottom = 12.dp)
            .width(OrbitLayout.RAIL_WIDTH - 20.dp)
            .shadow(28.dp, CircleShape, ambientColor = OrbitColors.Blue, spotColor = OrbitColors.Teal)
            .background(OrbitColors.Bar, CircleShape)
            .glass(CircleShape, strong = true)
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        tabs.forEach { tab ->
            val selected = tab.route == current
            TabItem(tab, selected, labels, Modifier.fillMaxWidth().height(64.dp)) { if (!selected) nav.goTo(tab) }
        }
    }
}

/**
 * Pages meant for reading (an app's page, settings, reviews) stay at a comfortable width on
 * tablets and unfolded phones instead of stretching edge to edge.
 */
@Composable
private fun Readable(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.fillMaxHeight().widthIn(max = 760.dp).fillMaxWidth()) { content() }
    }
}
