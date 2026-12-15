package com.example

import android.app.Application
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BubbleChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderShared
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.ScreenShare
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.StopScreenShare
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.auth.authStateFlow
import com.example.core.configureAppCheck
import com.example.ui.screens.AiChatScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.AutonomousAgentsScreen
import com.example.ui.screens.CybersecurityScreen
import com.example.ui.screens.DailyPlannerScreen
import com.example.ui.screens.FinanceScreen
import com.example.ui.screens.FloatingAssistantScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.ImageEditorScreen
import com.example.ui.screens.ImageStudioScreen
import com.example.ui.screens.MemoryAndFilesScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.PermissionPrivacyCenterScreen
import com.example.ui.screens.PhoneControlScreen
import com.example.ui.screens.ResearchAndExtrasScreen
import com.example.ui.screens.ScreenUnderstandingScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SmsAndCommsScreen
import com.example.ui.screens.VideoStudioScreen
import com.example.ui.screens.VoiceAssistantScreen
import com.example.ui.screens.YouTubeStudioScreen
import com.example.ui.theme.CyberAmber
import com.example.ui.theme.CyberRed
import com.example.ui.theme.JeetAiUltraTheme
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonGreen
import com.example.viewmodel.JeetMainViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

data class NavItem(
    val route: String,
    val label: String,
    val icon: ImageVector
)

private val PrimaryDestinations = listOf(
    NavItem("home", "Home", Icons.Default.Home),
    NavItem("ai_chat", "AI Chat", Icons.Default.AutoAwesome),
    NavItem("voice", "Voice", Icons.Default.Mic),
    NavItem("image_studio", "Image AI", Icons.Default.Image),
    NavItem("youtube_studio", "YouTube", Icons.Default.PlayCircle)
)

private val AllModuleDestinations = listOf(
    NavItem("home", "Home Dashboard", Icons.Default.Home),
    NavItem("ai_chat", "AI Chat (BN/EN/HI)", Icons.Default.AutoAwesome),
    NavItem("voice", "Voice Companion (বাংলা)", Icons.Default.Mic),
    NavItem("screen_share", "Screen Understanding", Icons.Default.ScreenShare),
    NavItem("phone_control", "Phone Control", Icons.Default.PhoneAndroid),
    NavItem("floating", "Floating Assistant", Icons.Default.BubbleChart),
    NavItem("sms_comms", "SMS & Communication", Icons.Default.Sms),
    NavItem("notifications", "Notifications", Icons.Default.Notifications),
    NavItem("planner", "Daily Planner & Calendar", Icons.Default.CalendarMonth),
    NavItem("agents", "Autonomous AI Agents", Icons.Default.SmartToy),
    NavItem("image_studio", "AI Image Studio", Icons.Default.Image),
    NavItem("image_editor", "Image & Thumbnail Editor", Icons.Default.Edit),
    NavItem("video_studio", "AI Video Studio", Icons.Default.Videocam),
    NavItem("youtube_studio", "YouTube Creator Studio", Icons.Default.PlayCircle),
    NavItem("memory_files", "Memory, Files & Vision", Icons.Default.FolderShared),
    NavItem("cybersecurity", "Cybersecurity Center", Icons.Default.Security),
    NavItem("finance", "Personal Finance", Icons.Default.AccountBalanceWallet),
    NavItem("research", "Research & Utilities", Icons.Default.Public),
    NavItem("permissions", "Privacy & Permissions", Icons.Default.Lock),
    NavItem("settings", "Settings", Icons.Default.Settings)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // REQUIRED STEP 1: Configure App Check with launch intent before any UI, ViewModels, or Firebase ops
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        setContent {
            JeetRootApp()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        configureAppCheck(this, intent)
    }
}

@Composable
fun JeetRootApp() {
    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        JeetAiUltraTheme(darkTheme = true) {
            Surface(modifier = Modifier.fillMaxSize()) {
                AuthScreen(onAuthSuccess = {})
            }
        }
    } else {
        val uid = user.uid
        val displayName = user.displayName ?: user.email?.substringBefore("@") ?: "Friend"
        val email = user.email ?: "Signed in with Google"

        key(uid) {
            val context = LocalContext.current
            val app = context.applicationContext as Application
            val dbId = remember(context) { context.getString(R.string.firestore_database_id) }

            val viewModel: JeetMainViewModel = viewModel(
                key = uid,
                factory = JeetMainViewModel.provideFactory(app, dbId, uid, displayName)
            )
            val settings by viewModel.settings.collectAsStateWithLifecycle()

            JeetAiUltraTheme(darkTheme = settings.darkTheme) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    JeetMainShell(
                        viewModel = viewModel,
                        userDisplayName = displayName,
                        userEmail = email
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JeetMainShell(
    viewModel: JeetMainViewModel,
    userDisplayName: String,
    userEmail: String
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: "home"

    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val toastBanner by viewModel.toastBanner.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.voiceEngine.isSpeaking.collectAsStateWithLifecycle()
    val screenSharingActive by viewModel.screenSharingActive.collectAsStateWithLifecycle()

    LaunchedEffect(toastBanner) {
        toastBanner?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    val navigateTo: (String) -> Unit = { route ->
        if (currentRoute != route) {
            navController.navigate(route) {
                popUpTo("home") { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
        scope.launch { drawerState.close() }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(modifier = Modifier.width(300.dp)) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(12.dp)
                ) {
                    Text(
                        text = "JEET AI ULTRA",
                        style = MaterialTheme.typography.headlineLarge,
                        color = NeonCyan,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                    Text(
                        text = userEmail,
                        style = MaterialTheme.typography.labelSmall,
                        color = NeonGreen,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    AllModuleDestinations.forEach { item ->
                        NavigationDrawerItem(
                            label = { Text(item.label, style = MaterialTheme.typography.bodyMedium) },
                            selected = currentRoute == item.route,
                            onClick = { navigateTo(item.route) },
                            icon = { Icon(item.icon, contentDescription = item.label) }
                        )
                    }
                }
            }
        }
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 640.dp

            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    TopAppBar(
                        title = {
                            Text(
                                text = AllModuleDestinations.firstOrNull { it.route == currentRoute }?.label ?: "JEET AI ULTRA",
                                style = MaterialTheme.typography.titleLarge
                            )
                        },
                        navigationIcon = {
                            IconButton(
                                onClick = { scope.launch { drawerState.open() } },
                                modifier = Modifier.testTag("open_drawer_button")
                            ) {
                                Icon(Icons.Default.Menu, contentDescription = "Open All Modules Menu")
                            }
                        },
                        actions = {
                            if (isSpeaking) {
                                IconButton(
                                    onClick = { viewModel.stopAiSpeakingImmediately() },
                                    modifier = Modifier.testTag("topbar_stop_speaking")
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.VolumeOff,
                                        contentDescription = "Stop AI Speaking",
                                        tint = CyberAmber
                                    )
                                }
                            }
                            if (screenSharingActive) {
                                IconButton(
                                    onClick = { viewModel.stopScreenSharing() },
                                    modifier = Modifier.testTag("topbar_stop_screen_share")
                                ) {
                                    Icon(
                                        Icons.Default.StopScreenShare,
                                        contentDescription = "Stop Screen Sharing",
                                        tint = CyberRed
                                    )
                                }
                            }
                            IconButton(
                                onClick = { viewModel.emergencyStop() },
                                modifier = Modifier.testTag("topbar_emergency_stop")
                            ) {
                                Icon(
                                    Icons.Default.StopCircle,
                                    contentDescription = "Emergency Stop",
                                    tint = CyberRed
                                )
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
                        )
                    )
                },
                bottomBar = {
                    if (!useRail) {
                        NavigationBar {
                            PrimaryDestinations.forEach { item ->
                                NavigationBarItem(
                                    selected = currentRoute == item.route,
                                    onClick = { navigateTo(item.route) },
                                    icon = { Icon(item.icon, contentDescription = item.label) },
                                    label = { Text(item.label, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        NavigationRail {
                            Spacer(Modifier.weight(1f))
                            PrimaryDestinations.forEach { item ->
                                NavigationRailItem(
                                    selected = currentRoute == item.route,
                                    onClick = { navigateTo(item.route) },
                                    icon = { Icon(item.icon, contentDescription = item.label) },
                                    label = { Text(item.label) }
                                )
                            }
                            Spacer(Modifier.weight(1f))
                        }
                    }

                    NavHost(
                        navController = navController,
                        startDestination = "home",
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    ) {
                        composable("home") {
                            HomeDashboardScreen(viewModel, userDisplayName, navigateTo)
                        }
                        composable("ai_chat") { AiChatScreen(viewModel) }
                        composable("voice") { VoiceAssistantScreen(viewModel) }
                        composable("screen_share") { ScreenUnderstandingScreen(viewModel) }
                        composable("phone_control") { PhoneControlScreen(viewModel) }
                        composable("floating") { FloatingAssistantScreen(viewModel) }
                        composable("sms_comms") { SmsAndCommsScreen(viewModel) }
                        composable("notifications") { NotificationsScreen(viewModel) }
                        composable("planner") { DailyPlannerScreen(viewModel) }
                        composable("agents") { AutonomousAgentsScreen(viewModel) }
                        composable("image_studio") {
                            ImageStudioScreen(viewModel) { navigateTo("image_editor") }
                        }
                        composable("image_editor") { ImageEditorScreen(viewModel) }
                        composable("video_studio") { VideoStudioScreen(viewModel) }
                        composable("youtube_studio") {
                            YouTubeStudioScreen(viewModel) { thumbPrompt ->
                                viewModel.generateAiImage(thumbPrompt, "16:9", "YouTube thumbnail", 1)
                                navigateTo("image_studio")
                            }
                        }
                        composable("memory_files") { MemoryAndFilesScreen(viewModel) }
                        composable("cybersecurity") { CybersecurityScreen(viewModel) }
                        composable("finance") { FinanceScreen(viewModel) }
                        composable("research") { ResearchAndExtrasScreen(viewModel) }
                        composable("permissions") { PermissionPrivacyCenterScreen(viewModel) }
                        composable("settings") { SettingsScreen(viewModel, userEmail) }
                    }
                }
            }
        }
    }
}
