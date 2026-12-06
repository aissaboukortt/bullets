package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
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
import com.example.data.model.SheetCategory
import com.example.data.preferences.AppPreferencesRepository
import com.example.data.preferences.AppSettings
import com.example.data.repository.AmmoRepository
import com.example.i18n.LocalAppStrings
import com.example.i18n.stringsForLanguage
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOutUser
import com.example.ui.ledger.LedgerViewModel
import com.example.ui.ledger.SpreadsheetScreen
import com.example.ui.lock.AppLockScreen
import com.example.ui.movements.MovementsScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.theme.AmmoLedgerTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

private enum class DepotTab {
    LEDGER,
    MOVEMENTS,
    SETTINGS
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val prefsRepo = AppPreferencesRepository(applicationContext)

        setContent {
            val settings by prefsRepo.settingsFlow.collectAsStateWithLifecycle(
                initialValue = AppSettings()
            )
            val strings = remember(settings.language) { stringsForLanguage(settings.language) }
            val scope = rememberCoroutineScope()

            CompositionLocalProvider(
                LocalAppStrings provides strings,
                LocalLayoutDirection provides settings.language.layoutDirection
            ) {
                AmmoLedgerTheme(
                    themeMode = settings.themeMode,
                    amoledBlack = settings.amoledBlack,
                    dynamicColor = settings.dynamicColor
                ) {
                    AppRoot(
                        settings = settings,
                        prefsRepo = prefsRepo,
                        onUpdateLanguage = { lang -> scope.launch { prefsRepo.setLanguage(lang) } }
                    )
                }
            }
        }
    }
}

@Composable
private fun AppRoot(
    settings: AppSettings,
    prefsRepo: AppPreferencesRepository,
    onUpdateLanguage: (com.example.i18n.AppLanguage) -> Unit
) {
    val strings = LocalAppStrings.current
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var isUnlockedThisSession by rememberSaveable { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val needsUnlock = settings.lockEnabled && settings.pinHash.isNotBlank() && !isUnlockedThisSession

    if (needsUnlock) {
        AppLockScreen(
            appName = settings.customAppName,
            onVerifyPin = { pin -> prefsRepo.verifyPin(pin, settings.pinHash) },
            onUnlocked = { isUnlockedThisSession = true }
        )
        return
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            currentLanguage = settings.language,
            customAppName = settings.customAppName,
            onLanguageSelected = onUpdateLanguage,
            onAuthSuccess = { currentUser = Firebase.auth.currentUser }
        )
    } else {
        val uid = user.uid
        key(uid) {
            AuthenticatedDepotScaffold(
                currentUserId = uid,
                userEmail = user.email,
                settings = settings,
                prefsRepo = prefsRepo,
                onLockNow = { isUnlockedThisSession = false },
                onUnlockSession = { isUnlockedThisSession = true }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedDepotScaffold(
    currentUserId: String,
    userEmail: String?,
    settings: AppSettings,
    prefsRepo: AppPreferencesRepository,
    onLockNow: () -> Unit,
    onUnlockSession: () -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    val viewModel: LedgerViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                LedgerViewModel(AmmoRepository(db), currentUserId)
            }
        }
    )

    val sheetsState by viewModel.sheetsState.collectAsStateWithLifecycle()
    val rowsState by viewModel.filteredRowsState.collectAsStateWithLifecycle()
    val movementsState by viewModel.movementsState.collectAsStateWithLifecycle()
    val selectedSheetId by viewModel.selectedSheetId.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()

    LaunchedEffect(viewModel) {
        viewModel.snackbarMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    var currentTab by rememberSaveable { mutableStateOf(DepotTab.LEDGER) }

    BackHandler(enabled = currentTab != DepotTab.LEDGER) {
        currentTab = DepotTab.LEDGER
    }

    val displayAppName = settings.customAppName.ifBlank { strings.defaultAppName }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 700.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(
                                painter = painterResource(id = R.drawable.img_bullet_icon),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = displayAppName,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    actions = {
                        if (settings.lockEnabled && settings.pinHash.isNotBlank()) {
                            IconButton(
                                onClick = onLockNow,
                                modifier = Modifier.testTag("top_lock_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = strings.lockNow
                                )
                            }
                        }
                    }
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                        NavigationBarItem(
                            selected = currentTab == DepotTab.LEDGER,
                            onClick = { currentTab = DepotTab.LEDGER },
                            icon = { Icon(Icons.Rounded.TableChart, contentDescription = strings.tabLedger) },
                            label = { Text(strings.tabLedger, maxLines = 1) },
                            modifier = Modifier.testTag("nav_ledger")
                        )
                        NavigationBarItem(
                            selected = currentTab == DepotTab.MOVEMENTS,
                            onClick = { currentTab = DepotTab.MOVEMENTS },
                            icon = { Icon(Icons.Rounded.History, contentDescription = strings.tabMovements) },
                            label = { Text(strings.tabMovements, maxLines = 1) },
                            modifier = Modifier.testTag("nav_movements")
                        )
                        NavigationBarItem(
                            selected = currentTab == DepotTab.SETTINGS,
                            onClick = { currentTab = DepotTab.SETTINGS },
                            icon = { Icon(Icons.Rounded.Settings, contentDescription = strings.tabSettings) },
                            label = { Text(strings.tabSettings, maxLines = 1) },
                            modifier = Modifier.testTag("nav_settings")
                        )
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
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                        NavigationRailItem(
                            selected = currentTab == DepotTab.LEDGER,
                            onClick = { currentTab = DepotTab.LEDGER },
                            icon = { Icon(Icons.Rounded.TableChart, contentDescription = strings.tabLedger) },
                            label = { Text(strings.tabLedger) }
                        )
                        NavigationRailItem(
                            selected = currentTab == DepotTab.MOVEMENTS,
                            onClick = { currentTab = DepotTab.MOVEMENTS },
                            icon = { Icon(Icons.Rounded.History, contentDescription = strings.tabMovements) },
                            label = { Text(strings.tabMovements) }
                        )
                        NavigationRailItem(
                            selected = currentTab == DepotTab.SETTINGS,
                            onClick = { currentTab = DepotTab.SETTINGS },
                            icon = { Icon(Icons.Rounded.Settings, contentDescription = strings.tabSettings) },
                            label = { Text(strings.tabSettings) }
                        )
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (currentTab) {
                        DepotTab.LEDGER -> {
                            SpreadsheetScreen(
                                sheetsState = sheetsState,
                                rowsState = rowsState,
                                selectedSheetId = selectedSheetId,
                                searchQuery = searchQuery,
                                onSearchQueryChange = viewModel::updateSearchQuery,
                                onSelectSheet = viewModel::selectSheet,
                                onInitStandardSheets = {
                                    viewModel.initializeStandardDepot(
                                        listOf(
                                            SheetCategory.FIRE_UNIT to strings.catFireUnit,
                                            SheetCategory.MISSILES to strings.catMissiles,
                                            SheetCategory.GRENADES to strings.catGrenades,
                                            SheetCategory.TANK_AMMO to strings.catTankAmmo,
                                            SheetCategory.ARTILLERY to strings.catArtillery,
                                            SheetCategory.MINES to strings.catMines
                                        )
                                    )
                                },
                                onCreateSheet = viewModel::createSheet,
                                onRenameSheet = viewModel::renameSheet,
                                onDeleteSheet = viewModel::deleteSheet,
                                onAddRow = viewModel::addRow,
                                onUpdateRowFields = viewModel::updateRowFields,
                                onDeleteRow = viewModel::deleteRow,
                                onRecordMovement = viewModel::recordMovement
                            )
                        }
                        DepotTab.MOVEMENTS -> {
                            MovementsScreen(movementsState = movementsState)
                        }
                        DepotTab.SETTINGS -> {
                            SettingsScreen(
                                settings = settings,
                                userEmail = userEmail,
                                onLanguageChange = { lang -> scope.launch { prefsRepo.setLanguage(lang) } },
                                onThemeModeChange = { mode -> scope.launch { prefsRepo.setThemeMode(mode) } },
                                onAmoledChange = { enabled -> scope.launch { prefsRepo.setAmoledBlack(enabled) } },
                                onDynamicColorChange = { enabled -> scope.launch { prefsRepo.setDynamicColor(enabled) } },
                                onCustomAppNameSave = { name ->
                                    scope.launch {
                                        prefsRepo.setCustomAppName(name)
                                        snackbarHostState.showSnackbar(strings.savedSuccess)
                                    }
                                },
                                onSetPinAndEnableLock = { pin ->
                                    scope.launch {
                                        prefsRepo.setAppLock(enabled = true, rawPin = pin)
                                        onUnlockSession()
                                        snackbarHostState.showSnackbar(strings.savedSuccess)
                                    }
                                },
                                onDisableLock = {
                                    scope.launch { prefsRepo.setAppLock(enabled = false) }
                                },
                                onLockNow = onLockNow,
                                onSignOut = {
                                    signOutUser(credentialManager, scope)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
