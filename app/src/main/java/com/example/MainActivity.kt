package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.PointOfSale
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.BuildConfig
import com.example.auth.AppAuth
import com.example.data.local.AppPreferences
import com.example.data.local.PreferencesRepository
import com.example.data.local.SmartKhataDatabase
import com.example.data.remote.CloudSync
import com.example.data.remote.CloudSyncRepository
import com.example.data.remote.OfflineCloudSync
import com.example.data.repository.SmartKhataRepository
import com.example.localization.AppLanguage
import com.example.localization.BanglaStrings
import com.example.localization.EnglishStrings
import com.example.localization.LocalAppStrings
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.LedgerQuickTrigger
import com.example.ui.screens.LedgerScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.SalesScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.ShopSetupScreen
import com.example.ui.screens.SmartKhataTopHeader
import com.example.ui.screens.StockScreen
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.theme.SmartKhataTheme
import com.example.ui.viewmodel.AlertType
import com.example.ui.viewmodel.SmartKhataViewModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SmartKhataRoot()
        }
    }
}

private enum class OverlayScreen {
    NONE, NOTIFICATIONS, SETTINGS
}

private data class NavDestination(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
fun SmartKhataRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefsRepo = remember { PreferencesRepository(context.applicationContext) }
    val preferences by prefsRepo.preferencesFlow.collectAsStateWithLifecycle(initialValue = AppPreferences())
    val currentUser by AppAuth.userFlow().collectAsStateWithLifecycle(initialValue = AppAuth.currentUser())

    val appStrings = if (preferences.language == AppLanguage.BANGLA) BanglaStrings else EnglishStrings

    SmartKhataTheme(themeMode = preferences.themeMode) {
        CompositionLocalProvider(LocalAppStrings provides appStrings) {
            if (!preferences.onboardingCompleted && currentUser == null) {
                OnboardingScreen(
                    onToggleLanguage = { lang -> scope.launch { prefsRepo.setLanguage(lang) } },
                    onFinish = { scope.launch { prefsRepo.setOnboardingCompleted(true) } }
                )
            } else if (currentUser == null) {
                AuthScreen(
                    onToggleLanguage = { lang -> scope.launch { prefsRepo.setLanguage(lang) } },
                    onAuthSuccess = {
                        scope.launch { prefsRepo.setOnboardingCompleted(true) }
                    }
                )
            } else {
                val user = currentUser!!
                key(user.uid) {
                    AuthenticatedSmartKhataApp(
                        currentUserId = user.uid,
                        userDisplayName = user.displayName ?: "",
                        userEmail = user.email
                    )
                }
            }
        }
    }
}

@Composable
private fun AuthenticatedSmartKhataApp(
    currentUserId: String,
    userDisplayName: String,
    userEmail: String?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    val viewModel: SmartKhataViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = SmartKhataDatabase.getInstance(app)
                val prefs = PreferencesRepository(app)
                val cloudSync: CloudSync = if (BuildConfig.FIREBASE_CONFIGURED) {
                    CloudSyncRepository(app, db, prefs)
                } else {
                    OfflineCloudSync
                }
                val repo = SmartKhataRepository(db, cloudSync)
                SmartKhataViewModel(repo, prefs, currentUserId)
            }
        }
    )

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isSyncRunning by viewModel.isSyncActionRunning.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val strings = LocalAppStrings.current

    var selectedTab by remember { mutableIntStateOf(0) }
    var overlayScreen by remember { mutableStateOf(OverlayScreen.NONE) }
    var triggerNewSale by remember { mutableStateOf(false) }
    var triggerAddProduct by remember { mutableStateOf(false) }
    var ledgerQuickTrigger by remember { mutableStateOf(LedgerQuickTrigger.NONE) }

    LaunchedEffect(viewModel) {
        viewModel.snackbarMessages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    if (!uiState.isLoaded) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        }
        return
    }

    if (uiState.shop == null) {
        ShopSetupScreen(
            defaultOwnerName = userDisplayName,
            onToggleLanguage = { viewModel.setLanguage(it) },
            onComplete = { name, owner, phone, address, category, currency, opening ->
                viewModel.saveShop(name, owner, phone, address, category, currency, opening)
            }
        )
        return
    }

    when (overlayScreen) {
        OverlayScreen.NOTIFICATIONS -> {
            NotificationsScreen(
                uiState = uiState,
                onBack = { overlayScreen = OverlayScreen.NONE },
                onSyncNow = { viewModel.triggerManualSync() },
                onAlertNavigate = { alertType ->
                    overlayScreen = OverlayScreen.NONE
                    when (alertType) {
                        AlertType.LOW_STOCK, AlertType.OUT_OF_STOCK -> selectedTab = 3
                        AlertType.CUSTOMER_DUE -> {
                            selectedTab = 2
                            ledgerQuickTrigger = LedgerQuickTrigger.OPEN_CUSTOMERS
                        }
                        AlertType.SUPPLIER_PAYABLE -> {
                            selectedTab = 2
                            ledgerQuickTrigger = LedgerQuickTrigger.OPEN_SUPPLIERS
                        }
                        AlertType.PENDING_SYNC -> viewModel.triggerManualSync()
                    }
                }
            )
            return
        }
        OverlayScreen.SETTINGS -> {
            SettingsScreen(
                uiState = uiState,
                userEmail = userEmail,
                isSyncRunning = isSyncRunning,
                onBack = { overlayScreen = OverlayScreen.NONE },
                onUpdateShop = { name, owner, phone, addr, cat, cur, opening ->
                    viewModel.saveShop(name, owner, phone, addr, cat, cur, opening)
                },
                onLanguageChange = { viewModel.setLanguage(it) },
                onThemeChange = { viewModel.setThemeMode(it) },
                onLowStockToggle = { viewModel.setLowStockAlerts(it) },
                onDueReminderToggle = { viewModel.setDueReminders(it) },
                onSyncNow = { viewModel.triggerManualSync() },
                onRestoreCloud = { viewModel.restoreFromCloud() },
                onSignOut = {
                    AppAuth.signOut(
                        credentialManager = credentialManager,
                        scope = scope,
                        onSignOutComplete = { overlayScreen = OverlayScreen.NONE }
                    )
                }
            )
            return
        }
        OverlayScreen.NONE -> Unit
    }

    val destinations = listOf(
        NavDestination(strings.navHome, Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
        NavDestination(strings.navSales, Icons.Filled.PointOfSale, Icons.Outlined.PointOfSale, "nav_sales"),
        NavDestination(strings.navLedger, Icons.Filled.MenuBook, Icons.Outlined.MenuBook, "nav_ledger"),
        NavDestination(strings.navStock, Icons.Filled.Inventory2, Icons.Outlined.Inventory2, "nav_stock"),
        NavDestination(strings.navReports, Icons.Filled.BarChart, Icons.Outlined.BarChart, "nav_reports")
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                SmartKhataTopHeader(
                    shopName = uiState.shop?.name ?: strings.appName,
                    syncStatus = uiState.syncStatus,
                    pendingSyncCount = uiState.pendingSyncCount,
                    alertCount = uiState.alerts.size,
                    onSyncClick = { viewModel.triggerManualSync() },
                    onNotificationsClick = { overlayScreen = OverlayScreen.NOTIFICATIONS },
                    onSettingsClick = { overlayScreen = OverlayScreen.SETTINGS },
                    modifier = Modifier.statusBarsPadding()
                )
            },
            bottomBar = {
                if (!useRail) {
                    val financeColors = LocalFinanceColors.current
                    Column {
                        HorizontalDivider(thickness = 0.8.dp, color = financeColors.cardBorder)
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp
                        ) {
                            destinations.forEachIndexed { idx, dest ->
                                val selected = selectedTab == idx
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { selectedTab = idx },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.label
                                        )
                                    },
                                    label = { Text(dest.label, maxLines = 1) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.testTag(dest.testTag)
                                )
                            }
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
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        destinations.forEachIndexed { idx, dest ->
                            val selected = selectedTab == idx
                            NavigationRailItem(
                                selected = selected,
                                onClick = { selectedTab = idx },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label, maxLines = 1) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }

                Crossfade(
                    targetState = selectedTab,
                    animationSpec = tween(durationMillis = 180),
                    label = "main_tab_crossfade",
                    modifier = Modifier.weight(1f).fillMaxSize()
                ) { activeTab ->
                    when (activeTab) {
                        0 -> DashboardScreen(
                            uiState = uiState,
                            onDateRangeChange = { viewModel.setDateRange(it) },
                            onQuickAddSale = {
                                selectedTab = 1
                                triggerNewSale = true
                            },
                            onQuickAddExpense = {
                                selectedTab = 2
                                ledgerQuickTrigger = LedgerQuickTrigger.ADD_EXPENSE
                            },
                            onQuickAddPurchase = {
                                selectedTab = 2
                                ledgerQuickTrigger = LedgerQuickTrigger.NEW_PURCHASE
                            },
                            onQuickReceiveDue = {
                                selectedTab = 2
                                ledgerQuickTrigger = LedgerQuickTrigger.RECEIVE_PAYMENT
                            },
                            onQuickPaySupplier = {
                                selectedTab = 2
                                ledgerQuickTrigger = LedgerQuickTrigger.PAY_SUPPLIER
                            },
                            onQuickAddProduct = {
                                selectedTab = 3
                                triggerAddProduct = true
                            },
                            onOpenLedgerCustomers = {
                                selectedTab = 2
                                ledgerQuickTrigger = LedgerQuickTrigger.OPEN_CUSTOMERS
                            },
                            onOpenLedgerSuppliers = {
                                selectedTab = 2
                                ledgerQuickTrigger = LedgerQuickTrigger.OPEN_SUPPLIERS
                            },
                            onOpenAlerts = { overlayScreen = OverlayScreen.NOTIFICATIONS }
                        )
                        1 -> SalesScreen(
                            uiState = uiState,
                            openNewSaleTrigger = triggerNewSale,
                            onNewSaleTriggerConsumed = { triggerNewSale = false },
                            onCreateSale = { lines, custId, custName, disc, extra, paid, method, account, note, onDone ->
                                viewModel.createSale(lines, custId, custName, disc, extra, paid, method, account, note) { onDone() }
                            },
                            onCancelSale = { saleId, reason, onDone ->
                                viewModel.cancelSale(saleId, reason, onDone)
                            },
                            onAddProductShortcut = {
                                selectedTab = 3
                                triggerAddProduct = true
                            }
                        )
                        2 -> LedgerScreen(
                            uiState = uiState,
                            quickTrigger = ledgerQuickTrigger,
                            onQuickTriggerConsumed = { ledgerQuickTrigger = LedgerQuickTrigger.NONE },
                            onSaveCustomer = { existing, name, phone, addr, opening, onDone ->
                                viewModel.saveCustomer(existing, name, phone, addr, opening) { onDone() }
                            },
                            onSaveSupplier = { existing, name, phone, addr, opening, onDone ->
                                viewModel.saveSupplier(existing, name, phone, addr, opening) { onDone() }
                            },
                            onRecordPayment = { type, id, amt, acct, note, onDone ->
                                viewModel.recordPartyPayment(type, id, amt, acct, note, onDone)
                            },
                            onCreatePurchase = { lines, supId, supName, paid, method, acct, note, onDone ->
                                viewModel.createPurchase(lines, supId, supName, paid, method, acct, note, onDone)
                            },
                            onReturnPurchase = { purId, onDone ->
                                viewModel.returnPurchase(purId, onDone)
                            },
                            onRecordExpense = { cat, title, amt, acct, note, onDone ->
                                viewModel.recordExpense(cat, title, amt, acct, note, onDone)
                            },
                            onRecordManualCash = { acct, dir, cat, amt, desc, onDone ->
                                viewModel.recordManualCash(acct, dir, cat, amt, desc, onDone)
                            }
                        )
                        3 -> StockScreen(
                            uiState = uiState,
                            openAddProductTrigger = triggerAddProduct,
                            onAddProductTriggerConsumed = { triggerAddProduct = false },
                            onSaveProduct = { existing, name, sku, barcode, cat, unit, buy, sell, stock, minAlert, desc, onDone ->
                                viewModel.saveProduct(existing, name, sku, barcode, cat, unit, buy, sell, stock, minAlert, desc, onDone)
                            },
                            onAdjustStock = { prodId, isAdd, qty, reason, onDone ->
                                viewModel.adjustStock(prodId, isAdd, qty, reason, onDone)
                            }
                        )
                        4 -> ReportsScreen(
                            uiState = uiState,
                            onDateRangeChange = { viewModel.setDateRange(it) },
                            onBuildCsv = { viewModel.buildCsvExport() }
                        )
                    }
                }
            }
        }
    }
}
