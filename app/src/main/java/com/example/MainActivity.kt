package com.example

import android.Manifest
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.ai.MeetingAiRepository
import com.example.data.auth.signOutUser
import com.example.data.calendar.CalendarSyncManager
import com.example.data.firebase.configureAppCheck
import com.example.data.location.LocationGeocodingManager
import com.example.data.model.Contact
import com.example.data.model.Deal
import com.example.data.model.DeviceCalendarEvent
import com.example.data.model.FollowUpDraftContext
import com.example.data.model.FollowUpTask
import com.example.data.repository.CrmRepository
import com.example.ui.components.TopBarTeamPillShimmer
import com.example.ui.components.WorkspaceSkeletonHost
import com.example.ui.screens.AiFollowUpDraftSheet
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ClientVisitCheckInSheet
import com.example.ui.screens.ContactEditorSheet
import com.example.ui.screens.ContactsScreen
import com.example.ui.screens.DealEditorSheet
import com.example.ui.screens.GlobalSearchAndExportSheet
import com.example.ui.screens.MeetingNoteComposerSheet
import com.example.ui.screens.MeetingNotesScreen
import com.example.ui.screens.PipelineScreen
import com.example.ui.screens.PrivacyPolicySheet
import com.example.ui.screens.SalesCoachSheet
import com.example.ui.screens.TaskEditorSheet
import com.example.ui.screens.TasksCalendarScreen
import com.example.ui.screens.TeamWorkspaceSheet
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.DealPulseTheme
import com.example.ui.theme.Emerald600
import com.example.ui.theme.ThemePreferences
import com.example.ui.theme.resolveDarkTheme
import com.example.ui.util.CsvExportUtils
import com.example.viewmodel.CrmViewModel
import com.example.viewmodel.UiState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

private const val ROUTE_PIPELINE = "pipeline"
private const val ROUTE_CONTACTS = "contacts"
private const val ROUTE_NOTES = "notes"
private const val ROUTE_TASKS = "tasks"

private data class CrmDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val fabLabel: String,
    val fabTestTag: String,
)

private val CRM_DESTINATIONS = listOf(
    CrmDestination(ROUTE_PIPELINE, "Pipeline", Icons.Rounded.TrendingUp, Icons.Outlined.TrendingUp, "New Deal", "add_deal_fab"),
    CrmDestination(ROUTE_CONTACTS, "Contacts", Icons.Rounded.Contacts, Icons.Outlined.Contacts, "Add Contact", "add_contact_fab"),
    CrmDestination(ROUTE_NOTES, "Notes", Icons.Rounded.Description, Icons.Outlined.Description, "Meeting Note", "add_note_fab"),
    CrmDestination(ROUTE_TASKS, "Tasks", Icons.Rounded.TaskAlt, Icons.Outlined.TaskAlt, "New Task", "add_task_fab"),
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        val splashStartUptime = SystemClock.uptimeMillis()
        splashScreen.setKeepOnScreenCondition {
            SystemClock.uptimeMillis() - splashStartUptime < 900L
        }
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent BEFORE Compose UI or ViewModels.
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            var themeMode by remember { mutableStateOf(ThemePreferences.load(this@MainActivity)) }
            val isDarkTheme = resolveDarkTheme(themeMode)

            DisposableEffect(isDarkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDarkTheme) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT,
                        )
                    },
                    navigationBarStyle = if (isDarkTheme) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT,
                        )
                    },
                )
                onDispose {}
            }

            DealPulseTheme(darkTheme = isDarkTheme) {
                DealPulseApp(
                    themeMode = themeMode,
                    isDarkTheme = isDarkTheme,
                    onThemeModeChange = { nextMode ->
                        themeMode = nextMode
                        ThemePreferences.save(this@MainActivity, nextMode)
                    },
                )
            }
        }
    }
}

@Composable
fun DealPulseApp(
    themeMode: AppThemeMode,
    isDarkTheme: Boolean,
    onThemeModeChange: (AppThemeMode) -> Unit,
) {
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
        AuthScreen(
            isDarkTheme = isDarkTheme,
            onToggleTheme = {
                onThemeModeChange(if (isDarkTheme) AppThemeMode.LIGHT else AppThemeMode.DARK)
            },
            onAuthSuccess = { currentUser = Firebase.auth.currentUser },
        )
    } else {
        val uid = user.uid
        key(uid) {
            DealPulseWorkspaceHost(
                currentUserId = uid,
                themeMode = themeMode,
                isDarkTheme = isDarkTheme,
                onThemeModeChange = onThemeModeChange,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DealPulseWorkspaceHost(
    currentUserId: String,
    themeMode: AppThemeMode,
    isDarkTheme: Boolean,
    onThemeModeChange: (AppThemeMode) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val calendarSyncManager = remember(context) { CalendarSyncManager(context.applicationContext) }
    val locationManager = remember(context) { LocationGeocodingManager(context.applicationContext) }

    val viewModel: CrmViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                CrmViewModel(
                    repository = CrmRepository(db),
                    aiRepository = MeetingAiRepository(),
                    calendarSyncManager = CalendarSyncManager(app),
                    locationManager = LocationGeocodingManager(app),
                    currentUserId = currentUserId,
                )
            }
        }
    )

    val workspaceState by viewModel.workspaceState.collectAsStateWithLifecycle()
    val aiExtractionState by viewModel.aiExtractionState.collectAsStateWithLifecycle()
    val followUpDraftState by viewModel.followUpDraftState.collectAsStateWithLifecycle()
    val cardScanState by viewModel.cardScanState.collectAsStateWithLifecycle()
    val salesCoachState by viewModel.salesCoachState.collectAsStateWithLifecycle()
    val hasCalendarPermission by viewModel.hasCalendarPermission.collectAsStateWithLifecycle()
    val upcomingCalendarEvents by viewModel.upcomingCalendarEvents.collectAsStateWithLifecycle()
    val calendarWindowEvents by viewModel.calendarWindowEvents.collectAsStateWithLifecycle()
    val feedback by viewModel.feedback.collectAsStateWithLifecycle()
    val pendingCalendarIntentTask by viewModel.pendingCalendarIntentTask.collectAsStateWithLifecycle()
    val mapAnchorLocation by viewModel.mapAnchorLocation.collectAsStateWithLifecycle()
    val isLocatingMap by viewModel.isLocatingMap.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    val isDeletingAccount by viewModel.isDeletingAccount.collectAsStateWithLifecycle()

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    var pendingRoute by remember { mutableStateOf(ROUTE_PIPELINE) }
    val currentRoute = if (workspaceState is UiState.Success) {
        navBackStackEntry?.destination?.route ?: pendingRoute
    } else {
        pendingRoute
    }
    val currentDest = CRM_DESTINATIONS.firstOrNull { it.route == currentRoute } ?: CRM_DESTINATIONS.first()

    val snackbarHostState = remember { SnackbarHostState() }

    // Calendar runtime permission launcher
    val calendarPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants.values.all { it }
        viewModel.refreshCalendarStatus()
        if (!granted) {
            // Inform gracefully; Calendar app Intent fallback remains active
            viewModel.clearFeedback()
        }
    }

    // Foreground location permission launcher (shared by Map GPS & Contact Form GPS)
    var pendingLocationGrantedAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var pendingLocationDeniedAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants.values.any { it }
        val onGranted = pendingLocationGrantedAction
        val onDenied = pendingLocationDeniedAction
        pendingLocationGrantedAction = null
        pendingLocationDeniedAction = null
        if (granted) {
            onGranted?.invoke()
        } else {
            onDenied?.invoke()
        }
    }

    fun requestForegroundLocation(
        onGranted: () -> Unit,
        onDenied: () -> Unit = {
            viewModel.showFeedback("Location permission denied. You can still search any city or address.")
        },
    ) {
        if (viewModel.hasLocationPermission()) {
            onGranted()
        } else {
            pendingLocationGrantedAction = onGranted
            pendingLocationDeniedAction = onDenied
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.ACCESS_FINE_LOCATION,
                )
            )
        }
    }

    LaunchedEffect(feedback) {
        feedback?.let { msg ->
            snackbarHostState.showSnackbar(msg.message)
            viewModel.clearFeedback()
        }
    }

    LaunchedEffect(pendingCalendarIntentTask) {
        pendingCalendarIntentTask?.let { task ->
            val intent = calendarSyncManager.buildInsertCalendarIntent(task)
            runCatching { context.startActivity(intent) }
            viewModel.consumePendingCalendarIntent()
        }
    }

    // Modal sheet state
    var showTeamSheet by remember { mutableStateOf(false) }
    var showPrivacySheet by remember { mutableStateOf(false) }
    var editingDeal by remember { mutableStateOf<Deal?>(null) }
    var showDealEditor by remember { mutableStateOf(false) }
    var preselectedDealContact by remember { mutableStateOf<Contact?>(null) }

    var editingContact by remember { mutableStateOf<Contact?>(null) }
    var showContactEditor by remember { mutableStateOf(false) }

    var showNoteComposer by remember { mutableStateOf(false) }
    var notePreselectedDeal by remember { mutableStateOf<Deal?>(null) }
    var notePreselectedContact by remember { mutableStateOf<Contact?>(null) }
    var notePreselectedCalendarEvent by remember { mutableStateOf<DeviceCalendarEvent?>(null) }

    var editingTask by remember { mutableStateOf<FollowUpTask?>(null) }
    var taskPreselectedDueMillis by remember { mutableStateOf<Long?>(null) }
    var showTaskEditor by remember { mutableStateOf(false) }

    var activeFollowUpContext by remember { mutableStateOf<FollowUpDraftContext?>(null) }
    var showGlobalSearchSheet by remember { mutableStateOf(false) }
    var showSalesCoachSheet by remember { mutableStateOf(false) }
    var checkInContact by remember { mutableStateOf<Contact?>(null) }

    val activeTeamName = (workspaceState as? UiState.Success)?.data?.activeTeam?.name ?: "Workspace"

    fun navigateToTab(route: String) {
        pendingRoute = route
        if (workspaceState is UiState.Success) {
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    fun openNoteComposer(
        deal: Deal? = null,
        contact: Contact? = null,
        calendarEvent: DeviceCalendarEvent? = null,
    ) {
        viewModel.resetAiExtraction()
        notePreselectedDeal = deal
        notePreselectedContact = contact
        notePreselectedCalendarEvent = calendarEvent
        showNoteComposer = true
    }

    fun openFollowUpDrafter(context: FollowUpDraftContext) {
        viewModel.resetFollowUpDraft()
        activeFollowUpContext = context
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(
                                painter = painterResource(id = R.drawable.qpal_app_icon_1796896598429),
                                contentDescription = "Qpal logo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(8.dp)),
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    },
                    actions = {
                        if (workspaceState is UiState.Success) {
                            IconButton(
                                onClick = { showGlobalSearchSheet = true },
                                modifier = Modifier.testTag("top_bar_global_search_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = "Search CRM and export CSV",
                                    tint = MaterialTheme.colorScheme.onBackground,
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                onThemeModeChange(if (isDarkTheme) AppThemeMode.LIGHT else AppThemeMode.DARK)
                            },
                            modifier = Modifier.testTag("top_bar_theme_toggle"),
                        ) {
                            Icon(
                                imageVector = if (isDarkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                contentDescription = if (isDarkTheme) "Switch to light mode" else "Switch to dark mode",
                                tint = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(100.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .padding(end = 12.dp)
                                .clip(RoundedCornerShape(100.dp))
                                .clickable { showTeamSheet = true }
                                .testTag("team_workspace_button"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Rounded.Groups,
                                    contentDescription = "Team workspace",
                                    tint = Emerald600,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                if (workspaceState is UiState.Loading) {
                                    TopBarTeamPillShimmer()
                                } else {
                                    Text(
                                        text = activeTeamName,
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    },
                )
            },
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        CRM_DESTINATIONS.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label,
                                    )
                                },
                                label = { Text(dest.label, style = MaterialTheme.typography.labelMedium) },
                                modifier = Modifier.testTag("nav_${dest.route}"),
                            )
                        }
                    }
                }
            },
            floatingActionButton = {
                if (workspaceState is UiState.Success) {
                    ExtendedFloatingActionButton(
                        onClick = {
                            when (currentRoute) {
                                ROUTE_PIPELINE -> {
                                    editingDeal = null
                                    preselectedDealContact = null
                                    showDealEditor = true
                                }
                                ROUTE_CONTACTS -> {
                                    viewModel.resetCardScan()
                                    editingContact = null
                                    showContactEditor = true
                                }
                                ROUTE_NOTES -> openNoteComposer()
                                ROUTE_TASKS -> {
                                    editingTask = null
                                    taskPreselectedDueMillis = null
                                    showTaskEditor = true
                                }
                            }
                        },
                        icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                        text = { Text(currentDest.fabLabel) },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag(currentDest.fabTestTag),
                    )
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useNavigationRail) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        Spacer(Modifier.height(12.dp))
                        CRM_DESTINATIONS.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label,
                                    )
                                },
                                label = { Text(dest.label) },
                                modifier = Modifier.testTag("nav_${dest.route}"),
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    when (val state = workspaceState) {
                        is UiState.Loading -> {
                            WorkspaceSkeletonHost(
                                activeRoute = currentRoute,
                                userDisplayName = Firebase.auth.currentUser?.displayName,
                            )
                        }
                        is UiState.Error -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = "Workspace sync issue",
                                    style = MaterialTheme.typography.titleLarge,
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = state.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.error,
                                )
                                Spacer(Modifier.height(16.dp))
                                Button(onClick = { viewModel.initializeWorkspace() }) {
                                    Text("Retry Sync")
                                }
                            }
                        }
                        is UiState.Success -> {
                            val data = state.data
                            NavHost(
                                navController = navController,
                                startDestination = pendingRoute,
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                composable(ROUTE_PIPELINE) {
                                    PipelineScreen(
                                        deals = data.deals,
                                        contacts = data.contacts,
                                        notes = data.meetingNotes,
                                        tasks = data.tasks,
                                        isSaving = isSaving,
                                        onCreateDeal = {
                                            editingDeal = null
                                            preselectedDealContact = null
                                            showDealEditor = true
                                        },
                                        onMoveStage = { deal, stage -> viewModel.moveDealStage(deal, stage) },
                                        onEditDeal = { deal ->
                                            editingDeal = deal
                                            preselectedDealContact = null
                                            showDealEditor = true
                                        },
                                        onDeleteDeal = { deal -> viewModel.deleteDeal(deal.id) },
                                        onLogNoteForDeal = { deal -> openNoteComposer(deal = deal) },
                                        onDraftFollowUpForDeal = { deal ->
                                            openFollowUpDrafter(viewModel.buildFollowUpContextForDeal(deal))
                                        },
                                        onOpenSalesCoach = { showSalesCoachSheet = true },
                                        onEditTask = { task ->
                                            editingTask = task
                                            taskPreselectedDueMillis = null
                                            showTaskEditor = true
                                        },
                                    )
                                }

                                composable(ROUTE_CONTACTS) {
                                    ContactsScreen(
                                        contacts = data.contacts,
                                        deals = data.deals,
                                        notes = data.meetingNotes,
                                        mapAnchorLocation = mapAnchorLocation,
                                        isLocatingMap = isLocatingMap,
                                        onRequestMyMapLocation = {
                                            requestForegroundLocation(
                                                onGranted = { viewModel.refreshMyMapLocation() },
                                            )
                                        },
                                        onSearchMapCustomLocation = { query ->
                                            viewModel.searchMapCustomLocation(query)
                                        },
                                        onOpenDirections = { contact ->
                                            val lat = contact.latitude
                                            val lng = contact.longitude
                                            if (lat != null && lng != null) {
                                                val intent = locationManager.buildDirectionsIntent(
                                                    latitude = lat,
                                                    longitude = lng,
                                                    label = contact.fullName,
                                                )
                                                runCatching { context.startActivity(intent) }
                                                    .onFailure {
                                                        viewModel.showFeedback("No maps app available to open directions.", true)
                                                    }
                                            }
                                        },
                                        onAddContact = {
                                            viewModel.resetCardScan()
                                            editingContact = null
                                            showContactEditor = true
                                        },
                                        onEditContact = { contact ->
                                            viewModel.resetCardScan()
                                            editingContact = contact
                                            showContactEditor = true
                                        },
                                        onDeleteContact = { contact -> viewModel.deleteContact(contact.id) },
                                        onNewDealForContact = { contact ->
                                            editingDeal = null
                                            preselectedDealContact = contact
                                            showDealEditor = true
                                        },
                                        onNewNoteForContact = { contact -> openNoteComposer(contact = contact) },
                                        onCheckInContact = { contact -> checkInContact = contact },
                                        onDraftFollowUpForContact = { contact ->
                                            openFollowUpDrafter(viewModel.buildFollowUpContextForContact(contact))
                                        },
                                    )
                                }

                                composable(ROUTE_NOTES) {
                                    MeetingNotesScreen(
                                        notes = data.meetingNotes,
                                        upcomingCalendarEvents = upcomingCalendarEvents,
                                        onNewNote = { openNoteComposer() },
                                        onNewNoteFromCalendarEvent = { event -> openNoteComposer(calendarEvent = event) },
                                        onDraftFollowUpForNote = { note ->
                                            openFollowUpDrafter(viewModel.buildFollowUpContextForNote(note))
                                        },
                                        onDeleteNote = { note -> viewModel.deleteMeetingNote(note.id) },
                                    )
                                }

                                composable(ROUTE_TASKS) {
                                    TasksCalendarScreen(
                                        tasks = data.tasks,
                                        hasCalendarPermission = hasCalendarPermission,
                                        upcomingCalendarEvents = upcomingCalendarEvents,
                                        calendarWindowEvents = calendarWindowEvents,
                                        onRequestCalendarPermission = {
                                            calendarPermissionLauncher.launch(
                                                arrayOf(
                                                    Manifest.permission.READ_CALENDAR,
                                                    Manifest.permission.WRITE_CALENDAR,
                                                )
                                            )
                                        },
                                        onRefreshCalendar = { viewModel.refreshCalendarStatus() },
                                        onSyncAllTasks = { viewModel.syncAllOpenTasksToCalendar() },
                                        onSyncTask = { task -> viewModel.syncSingleTaskToCalendar(task) },
                                        onOpenTaskInCalendar = { task -> viewModel.openTaskInCalendarApp(task) },
                                        onToggleTaskDone = { task -> viewModel.toggleTaskDone(task) },
                                        onEditTask = { task ->
                                            editingTask = task
                                            taskPreselectedDueMillis = null
                                            showTaskEditor = true
                                        },
                                        onDeleteTask = { task -> viewModel.deleteTask(task.id) },
                                        onAddTask = {
                                            editingTask = null
                                            taskPreselectedDueMillis = null
                                            showTaskEditor = true
                                        },
                                        onAddTaskForDate = { preselectedDueMillis ->
                                            editingTask = null
                                            taskPreselectedDueMillis = preselectedDueMillis
                                            showTaskEditor = true
                                        },
                                        onCaptureNoteForCalendarEvent = { event ->
                                            openNoteComposer(calendarEvent = event)
                                        },
                                    )
                                }
                            }

                            // --- SHEETS ---
                            if (showDealEditor) {
                                DealEditorSheet(
                                    existingDeal = editingDeal,
                                    contacts = data.contacts,
                                    preselectedContact = preselectedDealContact,
                                    isSaving = isSaving,
                                    onDismiss = { showDealEditor = false },
                                    onSave = { title, company, contact, amount, currency, stage, prob, closeDate, nextStep ->
                                        viewModel.saveDeal(
                                            existingId = editingDeal?.id,
                                            title = title,
                                            company = company,
                                            contact = contact,
                                            amountUsd = amount,
                                            currency = currency,
                                            stage = stage,
                                            probability = prob,
                                            expectedCloseDate = closeDate,
                                            nextStep = nextStep,
                                            onSaved = { showDealEditor = false },
                                        )
                                    },
                                )
                            }

                            if (showContactEditor) {
                                ContactEditorSheet(
                                    existingContact = editingContact,
                                    isSaving = isSaving,
                                    cardScanState = cardScanState,
                                    onScanBusinessCard = { bitmap -> viewModel.scanBusinessCard(bitmap) },
                                    onRequestCurrentGps = { onResolved, onError ->
                                        requestForegroundLocation(
                                            onGranted = {
                                                scope.launch {
                                                    viewModel.fetchCurrentGpsPoint()
                                                        .onSuccess(onResolved)
                                                        .onFailure { err ->
                                                            onError(err.localizedMessage ?: "Unable to read current GPS.")
                                                        }
                                                }
                                            },
                                            onDenied = {
                                                onError("Location permission denied. Type a street address instead.")
                                            },
                                        )
                                    },
                                    onGeocodeAddress = { query ->
                                        viewModel.geocodeContactAddress(query)
                                    },
                                    onDismiss = {
                                        showContactEditor = false
                                        viewModel.resetCardScan()
                                    },
                                    onSave = { name, company, role, email, phone, address, lat, lng, status, tags, summary ->
                                        viewModel.saveContact(
                                            existingId = editingContact?.id,
                                            fullName = name,
                                            company = company,
                                            roleTitle = role,
                                            email = email,
                                            phone = phone,
                                            address = address,
                                            latitude = lat,
                                            longitude = lng,
                                            leadStatus = status,
                                            tagsRaw = tags,
                                            notesSummary = summary,
                                            onSaved = {
                                                showContactEditor = false
                                                viewModel.resetCardScan()
                                            },
                                        )
                                    },
                                )
                            }

                            if (showNoteComposer) {
                                MeetingNoteComposerSheet(
                                    deals = data.deals,
                                    contacts = data.contacts,
                                    preselectedDeal = notePreselectedDeal,
                                    preselectedContact = notePreselectedContact,
                                    preselectedCalendarEvent = notePreselectedCalendarEvent,
                                    aiState = aiExtractionState,
                                    hasCalendarPermission = hasCalendarPermission,
                                    isSaving = isSaving,
                                    onDismiss = {
                                        showNoteComposer = false
                                        viewModel.resetAiExtraction()
                                    },
                                    onExtractWithAi = { title, rawNotes, deal, contact ->
                                        viewModel.extractFollowUpTasksWithAi(title, rawNotes, deal, contact)
                                    },
                                    onToggleDraftSelected = { idx -> viewModel.toggleExtractedTaskSelection(idx) },
                                    onUpdateDraft = { idx, draft -> viewModel.updateExtractedTaskDraft(idx, draft) },
                                    onSaveNoteAndTasks = { title, rawNotes, deal, contact, dateMs, calEventId, autoSync, drafts, summary, sentiment ->
                                        viewModel.saveMeetingNoteWithFollowUps(
                                            title = title,
                                            rawNotes = rawNotes,
                                            deal = deal,
                                            contact = contact,
                                            meetingDateMillis = dateMs,
                                            calendarEventId = calEventId,
                                            autoSyncToCalendar = autoSync,
                                            customDrafts = drafts,
                                            aiSummary = summary,
                                            sentiment = sentiment,
                                            onSaved = { showNoteComposer = false },
                                        )
                                    },
                                )
                            }

                            if (showTaskEditor) {
                                TaskEditorSheet(
                                    existingTask = editingTask,
                                    initialDueAtMillis = taskPreselectedDueMillis,
                                    deals = data.deals,
                                    contacts = data.contacts,
                                    defaultAssignee = data.userProfile?.displayName?.ifBlank { "Sales Rep" } ?: "Sales Rep",
                                    isSaving = isSaving,
                                    onDismiss = {
                                        showTaskEditor = false
                                        editingTask = null
                                        taskPreselectedDueMillis = null
                                    },
                                    onSave = { title, details, priority, status, dueAtMillis, duration, assignee, deal, contact, autoSync ->
                                        viewModel.saveTask(
                                            existingTask = editingTask,
                                            title = title,
                                            details = details,
                                            priority = priority,
                                            status = status,
                                            dueAtMillis = dueAtMillis,
                                            durationMinutes = duration,
                                            assigneeName = assignee,
                                            deal = deal,
                                            contact = contact,
                                            autoSyncCalendar = autoSync,
                                            onSaved = {
                                                showTaskEditor = false
                                                editingTask = null
                                                taskPreselectedDueMillis = null
                                            },
                                        )
                                    },
                                )
                            }

                            if (showTeamSheet) {
                                TeamWorkspaceSheet(
                                    userProfile = data.userProfile,
                                    activeTeam = data.activeTeam,
                                    teams = data.teams,
                                    themeMode = themeMode,
                                    isSaving = isSaving,
                                    isDeletingAccount = isDeletingAccount,
                                    onDismiss = {
                                        if (!isDeletingAccount) showTeamSheet = false
                                    },
                                    onThemeModeChange = onThemeModeChange,
                                    onSwitchTeam = { teamId ->
                                        viewModel.resetSalesCoach()
                                        viewModel.switchTeam(teamId)
                                        showTeamSheet = false
                                    },
                                    onCreateTeam = { name ->
                                        viewModel.createTeam(name) { showTeamSheet = false }
                                    },
                                    onJoinTeam = { code ->
                                        viewModel.joinTeam(code) { showTeamSheet = false }
                                    },
                                    onSyncTeamAccess = { viewModel.syncTeamRecordPermissions() },
                                    dealsCount = data.deals.size,
                                    contactsCount = data.contacts.size,
                                    onExportDealsCsv = {
                                        CsvExportUtils.exportDealsCsv(
                                            context = context,
                                            teamName = activeTeamName,
                                            deals = data.deals,
                                            onResult = { msg, isErr -> viewModel.showFeedback(msg, isErr) },
                                        )
                                    },
                                    onExportContactsCsv = {
                                        CsvExportUtils.exportContactsCsv(
                                            context = context,
                                            teamName = activeTeamName,
                                            contacts = data.contacts,
                                            onResult = { msg, isErr -> viewModel.showFeedback(msg, isErr) },
                                        )
                                    },
                                    onOpenPrivacyPolicy = {
                                        showTeamSheet = false
                                        showPrivacySheet = true
                                    },
                                    onSignOut = {
                                        showTeamSheet = false
                                        signOutUser(credentialManager, scope)
                                    },
                                    onDeleteAccount = {
                                        viewModel.deleteAccountAndData(
                                            context = context,
                                            credentialManager = credentialManager,
                                            onDeleted = { showTeamSheet = false },
                                        )
                                    },
                                )
                            }

                            if (showGlobalSearchSheet) {
                                GlobalSearchAndExportSheet(
                                    teamName = activeTeamName,
                                    deals = data.deals,
                                    contacts = data.contacts,
                                    notes = data.meetingNotes,
                                    tasks = data.tasks,
                                    onExportDealsCsv = {
                                        CsvExportUtils.exportDealsCsv(
                                            context = context,
                                            teamName = activeTeamName,
                                            deals = data.deals,
                                            onResult = { msg, isErr -> viewModel.showFeedback(msg, isErr) },
                                        )
                                    },
                                    onExportContactsCsv = {
                                        CsvExportUtils.exportContactsCsv(
                                            context = context,
                                            teamName = activeTeamName,
                                            contacts = data.contacts,
                                            onResult = { msg, isErr -> viewModel.showFeedback(msg, isErr) },
                                        )
                                    },
                                    onSelectDeal = { deal ->
                                        showGlobalSearchSheet = false
                                        navigateToTab(ROUTE_PIPELINE)
                                        editingDeal = deal
                                        preselectedDealContact = null
                                        showDealEditor = true
                                    },
                                    onSelectContact = { contact ->
                                        showGlobalSearchSheet = false
                                        navigateToTab(ROUTE_CONTACTS)
                                        viewModel.resetCardScan()
                                        editingContact = contact
                                        showContactEditor = true
                                    },
                                    onSelectNote = { note ->
                                        showGlobalSearchSheet = false
                                        navigateToTab(ROUTE_NOTES)
                                        openFollowUpDrafter(viewModel.buildFollowUpContextForNote(note))
                                    },
                                    onSelectTask = { task ->
                                        showGlobalSearchSheet = false
                                        navigateToTab(ROUTE_TASKS)
                                        editingTask = task
                                        taskPreselectedDueMillis = null
                                        showTaskEditor = true
                                    },
                                    onDismiss = { showGlobalSearchSheet = false },
                                )
                            }

                            if (showSalesCoachSheet) {
                                SalesCoachSheet(
                                    deals = data.deals,
                                    notes = data.meetingNotes,
                                    tasks = data.tasks,
                                    coachState = salesCoachState,
                                    onRefresh = { viewModel.generateSalesCoachBriefing() },
                                    onOpenDeal = { deal ->
                                        showSalesCoachSheet = false
                                        editingDeal = deal
                                        preselectedDealContact = null
                                        showDealEditor = true
                                    },
                                    onDraftFollowUpForDeal = { deal ->
                                        showSalesCoachSheet = false
                                        openFollowUpDrafter(viewModel.buildFollowUpContextForDeal(deal))
                                    },
                                    onDismiss = { showSalesCoachSheet = false },
                                )
                            }

                            if (showPrivacySheet) {
                                PrivacyPolicySheet(onDismiss = { showPrivacySheet = false })
                            }

                            checkInContact?.let { targetContact ->
                                val latestContact = data.contacts.firstOrNull { it.id == targetContact.id } ?: targetContact
                                val linkedDeals = data.deals.filter { it.contactId == latestContact.id }
                                val priorVisits = data.meetingNotes.count {
                                    it.contactId == latestContact.id && it.isVisitCheckIn
                                }
                                ClientVisitCheckInSheet(
                                    contact = latestContact,
                                    linkedDeals = linkedDeals,
                                    priorVisitsCount = priorVisits,
                                    hasLocationPermission = viewModel.hasLocationPermission(),
                                    hasCalendarPermission = hasCalendarPermission,
                                    isSaving = isSaving,
                                    onRequestCurrentGps = { onResolved, onError ->
                                        requestForegroundLocation(
                                            onGranted = {
                                                scope.launch {
                                                    viewModel.fetchCurrentGpsPoint()
                                                        .onSuccess(onResolved)
                                                        .onFailure { err ->
                                                            onError(err.localizedMessage ?: "Unable to read GPS right now.")
                                                        }
                                                }
                                            },
                                            onDenied = {
                                                onError("Location permission denied. You can still check in manually.")
                                            },
                                        )
                                    },
                                    onCheckIn = { deal, outcome, notes, gpsPoint, distanceMeters, preset, savePin, autoSyncCal, draftAfter ->
                                        viewModel.logClientVisitCheckIn(
                                            contact = latestContact,
                                            linkedDeal = deal,
                                            outcome = outcome,
                                            visitNotes = notes,
                                            gpsPoint = gpsPoint,
                                            distanceMeters = distanceMeters,
                                            followUpPreset = preset,
                                            saveGpsPinToContact = savePin,
                                            autoSyncToCalendar = autoSyncCal,
                                            onCheckedIn = { updatedContact ->
                                                checkInContact = null
                                                if (draftAfter) {
                                                    openFollowUpDrafter(
                                                        viewModel.buildFollowUpContextForContact(updatedContact)
                                                    )
                                                }
                                            },
                                        )
                                    },
                                    onDismiss = { checkInContact = null },
                                )
                            }

                            activeFollowUpContext?.let { followUpCtx ->
                                AiFollowUpDraftSheet(
                                    draftContext = followUpCtx,
                                    draftState = followUpDraftState,
                                    onGenerate = { channel, tone, customAngle ->
                                        viewModel.generateFollowUpDraft(
                                            context = followUpCtx,
                                            channel = channel,
                                            tone = tone,
                                            customInstruction = customAngle,
                                        )
                                    },
                                    onShowFeedback = { msg, isErr -> viewModel.showFeedback(msg, isErr) },
                                    onDismiss = {
                                        activeFollowUpContext = null
                                        viewModel.resetFollowUpDraft()
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
