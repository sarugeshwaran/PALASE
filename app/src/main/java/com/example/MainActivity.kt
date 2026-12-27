package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.HomeWork
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.HomeWork
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.core.configureAppCheck
import com.example.core.performSignOut
import com.example.data.PalaseRepository
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.DiscoverScreen
import com.example.ui.screens.MapDiscoveryScreen
import com.example.ui.screens.OwnerDashboardScreen
import com.example.ui.screens.PropertyDetailScreen
import com.example.ui.screens.SavedAndCompareScreen
import com.example.ui.screens.VoiceAssistantScreen
import com.example.ui.theme.PalaseTheme
import com.example.viewmodel.PalaseViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

private const val ROUTE_DISCOVER = "discover"
private const val ROUTE_MAP = "map"
private const val ROUTE_VOICE = "voice"
private const val ROUTE_SAVED = "saved"
private const val ROUTE_OWNER = "owner"
private const val ROUTE_DETAIL = "detail"

private data class NavDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
)

private val BOTTOM_DESTINATIONS = listOf(
    NavDestination(ROUTE_DISCOVER, "Discover", Icons.Filled.Explore, Icons.Outlined.Explore, "nav_discover"),
    NavDestination(ROUTE_MAP, "Map", Icons.Filled.Map, Icons.Outlined.Map, "nav_map"),
    NavDestination(ROUTE_VOICE, "Voice AI", Icons.Filled.Mic, Icons.Outlined.Mic, "nav_voice"),
    NavDestination(ROUTE_SAVED, "Saved", Icons.Filled.Bookmark, Icons.Outlined.BookmarkBorder, "nav_saved"),
    NavDestination(ROUTE_OWNER, "Owner", Icons.Filled.HomeWork, Icons.Outlined.HomeWork, "nav_owner")
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent BEFORE Compose UI, ViewModels, or Firebase ops.
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        setContent {
            PalaseTheme {
                PalaseRootApp()
            }
        }
    }
}

@Composable
private fun PalaseRootApp() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            AuthenticatedPalaseShell(
                uid = user.uid,
                displayName = user.displayName ?: "PALASE Member",
                onSignOutComplete = { currentUser = null }
            )
        }
    }
}

@Composable
private fun AuthenticatedPalaseShell(
    uid: String,
    displayName: String,
    onSignOutComplete: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val repository = remember(context) { PalaseRepository(context.applicationContext) }
    val viewModel: PalaseViewModel = viewModel(
        key = uid,
        factory = viewModelFactory {
            initializer {
                PalaseViewModel(
                    currentUserId = uid,
                    userDisplayName = displayName,
                    repository = repository
                )
            }
        }
    )

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_DISCOVER
    val showBottomBar = BOTTOM_DESTINATIONS.any { it.route == currentRoute }

    val snackbarHostState = remember { SnackbarHostState() }
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val selectedProperty by viewModel.selectedProperty.collectAsStateWithLifecycle()
    val allCatalog by viewModel.allCatalogProperties.collectAsStateWithLifecycle()

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                ) {
                    BOTTOM_DESTINATIONS.forEach { dest ->
                        val selected = currentRoute == dest.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                if (currentRoute != dest.route) {
                                    navController.navigate(dest.route) {
                                        popUpTo(ROUTE_DISCOVER) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                    contentDescription = dest.label
                                )
                            },
                            label = { Text(dest.label, maxLines = 1) },
                            modifier = Modifier.testTag(dest.tag)
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            NavHost(
                navController = navController,
                startDestination = ROUTE_DISCOVER
            ) {
                composable(ROUTE_DISCOVER) {
                    DiscoverScreen(
                        viewModel = viewModel,
                        onOpenProperty = { prop ->
                            viewModel.selectProperty(prop)
                            navController.navigate(ROUTE_DETAIL)
                        },
                        onOpenVoiceTab = {
                            navController.navigate(ROUTE_VOICE) {
                                popUpTo(ROUTE_DISCOVER) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        onSignOut = {
                            performSignOut(credentialManager, scope, onSignOutComplete)
                        }
                    )
                }

                composable(ROUTE_MAP) {
                    MapDiscoveryScreen(
                        viewModel = viewModel,
                        onOpenProperty = { prop ->
                            viewModel.selectProperty(prop)
                            navController.navigate(ROUTE_DETAIL)
                        }
                    )
                }

                composable(ROUTE_VOICE) {
                    VoiceAssistantScreen(viewModel = viewModel)
                }

                composable(ROUTE_SAVED) {
                    SavedAndCompareScreen(
                        viewModel = viewModel,
                        onOpenPropertyById = { propId ->
                            val found = allCatalog.firstOrNull { it.property.id == propId }?.property
                            if (found != null) {
                                viewModel.selectProperty(found)
                                navController.navigate(ROUTE_DETAIL)
                            }
                        }
                    )
                }

                composable(ROUTE_OWNER) {
                    OwnerDashboardScreen(viewModel = viewModel)
                }

                composable(ROUTE_DETAIL) {
                    val property = selectedProperty
                    if (property != null) {
                        PropertyDetailScreen(
                            property = property,
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                            onOpenVoiceChat = { prop ->
                                viewModel.openVoiceForProperty(prop)
                                navController.navigate(ROUTE_VOICE) {
                                    popUpTo(ROUTE_DISCOVER) { saveState = true }
                                    launchSingleTop = true
                                }
                            }
                        )
                    } else {
                        LaunchedEffect(Unit) { navController.popBackStack() }
                    }
                }
            }
        }
    }
}
