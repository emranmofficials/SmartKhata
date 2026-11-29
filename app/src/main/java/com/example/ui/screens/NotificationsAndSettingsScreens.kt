package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.localization.AppLanguage
import com.example.localization.Formatters
import com.example.localization.LocalAppStrings
import com.example.localization.SupportedCurrency
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.viewmodel.AlertType
import com.example.ui.viewmodel.SmartKhataUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsScreen(
    uiState: SmartKhataUiState,
    onBack: () -> Unit,
    onSyncNow: () -> Unit,
    onAlertNavigate: (AlertType) -> Unit
) {
    BackHandler(onBack = onBack)
    val strings = LocalAppStrings.current
    val financeColors = LocalFinanceColors.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.notifications) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (uiState.alerts.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Filled.NotificationsNone,
                        title = strings.notifications,
                        subtitle = strings.noAlertsMessage,
                        modifier = Modifier.widthIn(max = 720.dp)
                    )
                }
            } else {
                items(uiState.alerts, key = { it.id }) { alert ->
                    val tint = when (alert.type) {
                        AlertType.OUT_OF_STOCK -> financeColors.expense
                        AlertType.LOW_STOCK, AlertType.CUSTOMER_DUE -> financeColors.due
                        AlertType.SUPPLIER_PAYABLE -> financeColors.info
                        AlertType.PENDING_SYNC -> MaterialTheme.colorScheme.primary
                    }
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, financeColors.cardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 720.dp)
                            .clickable {
                                if (alert.type == AlertType.PENDING_SYNC) onSyncNow()
                                else onAlertNavigate(alert.type)
                            }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(alert.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(alert.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (alert.type == AlertType.PENDING_SYNC) {
                                TextButton(onClick = onSyncNow) { Text(strings.syncNow) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    uiState: SmartKhataUiState,
    userEmail: String?,
    isSyncRunning: Boolean,
    onBack: () -> Unit,
    onUpdateShop: (String, String, String, String, String, String, Double) -> Unit,
    onLanguageChange: (AppLanguage) -> Unit,
    onThemeChange: (AppThemeMode) -> Unit,
    onLowStockToggle: (Boolean) -> Unit,
    onDueReminderToggle: (Boolean) -> Unit,
    onSyncNow: () -> Unit,
    onRestoreCloud: () -> Unit,
    onSignOut: () -> Unit
) {
    BackHandler(onBack = onBack)
    val strings = LocalAppStrings.current
    val financeColors = LocalFinanceColors.current
    val shop = uiState.shop

    var showEditShop by remember { mutableStateOf(false) }
    var showPlansDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var showSignOutConfirm by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.settingsTitle) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Shop & Owner Profile Card
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, financeColors.cardBorder),
                    modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Storefront, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(8.dp))
                                Text(shop?.name ?: strings.shopProfile, style = MaterialTheme.typography.titleMedium)
                            }
                            TextButton(onClick = { showEditShop = true }) { Text(strings.edit) }
                        }
                        if (shop != null) {
                            Text("${strings.ownerName}: ${shop.ownerName}", style = MaterialTheme.typography.bodyMedium)
                            if (shop.phone.isNotBlank()) Text("${strings.phone}: ${shop.phone}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (shop.address.isNotBlank()) Text("${strings.address}: ${shop.address}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (!userEmail.isNullOrBlank()) {
                            Text("Google Account: $userEmail", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            // Language, Currency & Theme
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, financeColors.cardBorder),
                    modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(strings.languageSetting, style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AppLanguage.entries.forEach { lang ->
                                FilterChip(
                                    selected = uiState.preferences.language == lang,
                                    onClick = { onLanguageChange(lang) },
                                    label = { Text(lang.displayLabel) },
                                    modifier = Modifier.testTag("settings_lang_${lang.code}")
                                )
                            }
                        }

                        HorizontalDivider()

                        Text(strings.currencySetting, style = MaterialTheme.typography.titleSmall)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SupportedCurrency.entries.forEach { cur ->
                                FilterChip(
                                    selected = uiState.currencyCode == cur.code,
                                    onClick = {
                                        if (shop != null) {
                                            onUpdateShop(shop.name, shop.ownerName, shop.phone, shop.address, shop.category, cur.code, shop.openingCashBalance)
                                        }
                                    },
                                    label = { Text("${cur.code} (${cur.symbol})") }
                                )
                            }
                        }

                        HorizontalDivider()

                        Text(strings.themeSetting, style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val modes = listOf(
                                AppThemeMode.LIGHT to strings.lightMode,
                                AppThemeMode.DARK to strings.darkMode,
                                AppThemeMode.SYSTEM to strings.systemMode
                            )
                            modes.forEach { (mode, label) ->
                                FilterChip(
                                    selected = uiState.preferences.themeMode == mode,
                                    onClick = { onThemeChange(mode) },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }
                }
            }

            // Cloud Sync & Backup Center
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, financeColors.cardBorder),
                    modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(strings.cloudSyncBackup, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${strings.pendingSyncItems}: ${uiState.pendingSyncCount}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            "${strings.lastSynced}: ${if (uiState.preferences.lastSyncedMillis > 0) Formatters.formatDateTime(uiState.preferences.lastSyncedMillis, strings.language) else "-"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = onSyncNow,
                                enabled = !isSyncRunning,
                                modifier = Modifier.weight(1f).testTag("settings_sync_now_button")
                            ) {
                                if (isSyncRunning) {
                                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                                } else {
                                    Icon(Icons.Filled.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                                Spacer(Modifier.width(6.dp))
                                Text(strings.syncNow)
                            }
                            OutlinedButton(
                                onClick = onRestoreCloud,
                                enabled = !isSyncRunning,
                                modifier = Modifier.weight(1f).testTag("settings_restore_button")
                            ) {
                                Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(strings.restoreFromCloud)
                            }
                        }
                    }
                }
            }

            // Alert Preferences + Subscription Plans
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, financeColors.cardBorder),
                    modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(strings.lowStock, style = MaterialTheme.typography.bodyLarge)
                            Switch(checked = uiState.preferences.lowStockAlertsEnabled, onCheckedChange = onLowStockToggle)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(strings.customerReceivable, style = MaterialTheme.typography.bodyLarge)
                            Switch(checked = uiState.preferences.dueRemindersEnabled, onCheckedChange = onDueReminderToggle)
                        }
                        HorizontalDivider()
                        OutlinedButton(
                            onClick = { showPlansDialog = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.WorkspacePremium, contentDescription = null, tint = financeColors.gold)
                            Spacer(Modifier.width(8.dp))
                            Text(strings.subscriptionPlans)
                        }
                        OutlinedButton(
                            onClick = { showAboutDialog = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text(strings.privacyAndAbout)
                        }
                    }
                }
            }

            // Sign Out
            item {
                Button(
                    onClick = { showSignOutConfirm = true },
                    colors = ButtonDefaults.buttonColors(containerColor = financeColors.expense),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp)
                        .height(50.dp)
                        .testTag("settings_sign_out_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(strings.signOut)
                }
            }
        }
    }

    if (showEditShop && shop != null) {
        var name by remember { mutableStateOf(shop.name) }
        var owner by remember { mutableStateOf(shop.ownerName) }
        var phone by remember { mutableStateOf(shop.phone) }
        var address by remember { mutableStateOf(shop.address) }
        AlertDialog(
            onDismissRequest = { showEditShop = false },
            title = { Text(strings.shopProfile) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(strings.shopName) }, singleLine = true)
                    OutlinedTextField(value = owner, onValueChange = { owner = it }, label = { Text(strings.ownerName) }, singleLine = true)
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text(strings.mobileNumber) }, singleLine = true)
                    OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text(strings.shopAddress) }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank() && owner.isNotBlank()) {
                        onUpdateShop(name.trim(), owner.trim(), phone.trim(), address.trim(), shop.category, shop.currencyCode, shop.openingCashBalance)
                        showEditShop = false
                    }
                }) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { showEditShop = false }) { Text(strings.cancel) } }
        )
    }

    if (showPlansDialog) {
        val isBn = strings.language == AppLanguage.BANGLA
        AlertDialog(
            onDismissRequest = { showPlansDialog = false },
            title = { Text(strings.subscriptionPlans) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PlanTierRow(
                        if (isBn) "ফ্রি — ৳০" else "Free — ৳0",
                        if (isBn) "প্রতিদিনের বিক্রি, সাধারণ খাতা ও সম্পূর্ণ অফলাইন মোড" else "Core daily sales, basic khata, offline mode"
                    )
                    PlanTierRow(
                        if (isBn) "স্টার্টার — ৳৯৯/মাস" else "Starter — ৳99/mo",
                        if (isBn) "বিক্রি, ক্রয়, খরচ, কাস্টমার ও সাপ্লায়ার খাতা এবং ক্লাউড ব্যাকআপ" else "Sales, Purchases, Expenses, Customer & Supplier Ledger, Cloud Backup"
                    )
                    PlanTierRow(
                        if (isBn) "প্রো — ৳১৯৯/মাস" else "Pro — ৳199/mo",
                        if (isBn) "সম্পূর্ণ স্টক অ্যালার্ট, PDF/CSV রিপোর্ট, ডেটা রিস্টোর ও লাভ-ক্ষতি বিশ্লেষণ" else "Full Inventory Alerts, PDF/CSV Reports, Data Restore, P&L Analytics"
                    )
                    PlanTierRow(
                        if (isBn) "বিজনেস — ৳৩৯৯/মাস" else "Business — ৳399/mo",
                        if (isBn) "মাল্টি-ডিভাইস সিঙ্ক, দীর্ঘ ব্যাকআপ হিস্ট্রি ও প্রায়োরিটি সাপোর্ট" else "Multi-device Sync, Extended Backup History & Priority Support"
                    )
                }
            },
            confirmButton = { TextButton(onClick = { showPlansDialog = false }) { Text(strings.close) } }
        )
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            title = { Text(strings.privacyAndAbout) },
            text = { Text(strings.privacyAboutContent, style = MaterialTheme.typography.bodyMedium) },
            confirmButton = { TextButton(onClick = { showAboutDialog = false }) { Text(strings.close) } }
        )
    }

    if (showSignOutConfirm) {
        AlertDialog(
            onDismissRequest = { showSignOutConfirm = false },
            title = { Text(strings.signOut) },
            text = { Text(strings.signOutConfirm) },
            confirmButton = {
                Button(
                    onClick = { showSignOutConfirm = false; onSignOut() },
                    colors = ButtonDefaults.buttonColors(containerColor = financeColors.expense)
                ) { Text(strings.confirm) }
            },
            dismissButton = { TextButton(onClick = { showSignOutConfirm = false }) { Text(strings.cancel) } }
        )
    }
}

@Composable
private fun PlanTierRow(title: String, desc: String) {
    Column {
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
