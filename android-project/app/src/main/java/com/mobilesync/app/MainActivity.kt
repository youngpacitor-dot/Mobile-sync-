package com.mobilesync.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Message
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.mobilesync.app.core.SmsRoleHelper
import com.mobilesync.app.services.SyncForegroundService
import com.mobilesync.app.ui.MobileSyncViewModel
import com.mobilesync.app.ui.screens.DashboardScreen
import com.mobilesync.app.ui.screens.HistoryScreen
import com.mobilesync.app.ui.screens.MessagesScreen
import com.mobilesync.app.ui.screens.SettingsScreen
import com.mobilesync.app.ui.theme.MobileSyncTheme

private data class NavTab(val label: String, val icon: ImageVector)

class MainActivity : ComponentActivity() {

    private val viewModel: MobileSyncViewModel by viewModels()

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            val settings by viewModel.settings.collectAsState()
            val counts by viewModel.counts.collectAsState()
            val recentRecords by viewModel.recentRecords.collectAsState()
            val allRecords by viewModel.allRecords.collectAsState()
            val activeSims by viewModel.activeSims.collectAsState()
            val permissions by viewModel.permissions.collectAsState()
            val cellularStatus by viewModel.cellularStatus.collectAsState()
            val deviceMessages by viewModel.deviceMessages.collectAsState()
            val feedback by viewModel.feedbackMessage.collectAsState()

            val snackbarHostState = remember { SnackbarHostState() }
            var selectedTab by remember { mutableIntStateOf(0) }

            val permissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestMultiplePermissions()
            ) {
                viewModel.refreshEnvironment()
            }

            val roleLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.StartActivityForResult()
            ) {
                viewModel.refreshEnvironment()
            }

            val batteryLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.StartActivityForResult()
            ) {
                viewModel.refreshEnvironment()
            }

            LaunchedEffect(feedback) {
                feedback?.let {
                    snackbarHostState.showSnackbar(it)
                    viewModel.clearFeedback()
                }
            }

            val tabs = remember {
                listOf(
                    NavTab("Dashboard", Icons.Outlined.Dashboard),
                    NavTab("Messages", Icons.Outlined.Message),
                    NavTab("History", Icons.Outlined.History),
                    NavTab("Settings", Icons.Outlined.Settings)
                )
            }

            MobileSyncTheme(themeMode = settings.themeMode) {
                Scaffold(
                    topBar = {
                        TopAppBar(
                            title = { Text(if (selectedTab == 0) "Mobile Sync" else tabs[selectedTab].label) }
                        )
                    },
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        NavigationBar {
                            tabs.forEachIndexed { index, tab ->
                                NavigationBarItem(
                                    selected = selectedTab == index,
                                    onClick = { selectedTab = index },
                                    icon = { Icon(tab.icon, contentDescription = tab.label) },
                                    label = { Text(tab.label) }
                                )
                            }
                        }
                    }
                ) { padding ->
                    Box(modifier = Modifier.padding(padding)) {
                        when (selectedTab) {
                            0 -> DashboardScreen(
                                settings = settings,
                                counts = counts,
                                recentRecords = recentRecords,
                                selectedSimLabel = viewModel.selectedSimLabel(),
                                cellularStatus = cellularStatus,
                                permissions = permissions,
                                onToggleSync = viewModel::setSyncEnabled,
                                onSaveReceiver = viewModel::saveReceiverNumber,
                                onToggleIncoming = viewModel::setIncomingEnabled,
                                onToggleOutgoing = viewModel::setOutgoingEnabled,
                                onRequestPermissions = {
                                    permissionLauncher.launch(
                                        SmsRoleHelper.requiredRuntimePermissions().toTypedArray()
                                    )
                                },
                                onRequestDefaultSmsRole = {
                                    roleLauncher.launch(
                                        SmsRoleHelper.createRequestDefaultSmsIntent(this@MainActivity)
                                    )
                                },
                                onRetryRecord = viewModel::retryRecord,
                                onDeleteRecord = viewModel::deleteRecord,
                                onOpenSettings = { selectedTab = 3 },
                                onOpenHistory = { selectedTab = 2 }
                            )
                            1 -> MessagesScreen(
                                messages = deviceMessages,
                                preferredSubId = settings.preferredSubId,
                                isDefaultSmsApp = permissions.isDefaultSmsApp,
                                onRequestDefaultSmsRole = {
                                    roleLauncher.launch(
                                        SmsRoleHelper.createRequestDefaultSmsIntent(this@MainActivity)
                                    )
                                },
                                onSendSms = viewModel::sendSmsAndSync,
                                onRefresh = viewModel::refreshEnvironment
                            )
                            2 -> HistoryScreen(
                                records = allRecords,
                                onRetryRecord = viewModel::retryRecord,
                                onRetryAllPending = viewModel::retryPendingQueue,
                                onDeleteRecord = viewModel::deleteRecord,
                                onClearAll = viewModel::clearAllHistory
                            )
                            3 -> SettingsScreen(
                                settings = settings,
                                activeSims = activeSims,
                                permissions = permissions,
                                onSelectSim = viewModel::setPreferredSim,
                                onSelectTheme = viewModel::setThemeMode,
                                onToggleAutoRetry = viewModel::setAutoRetryEnabled,
                                onMaxRetriesChanged = viewModel::setMaxRetries,
                                onToggleForegroundService = viewModel::setForegroundServiceEnabled,
                                onToggleOutgoingObserver = viewModel::setOutgoingObserverEnabled,
                                onRequestPermissions = {
                                    permissionLauncher.launch(
                                        SmsRoleHelper.requiredRuntimePermissions().toTypedArray()
                                    )
                                },
                                onRequestDefaultSmsRole = {
                                    roleLauncher.launch(
                                        SmsRoleHelper.createRequestDefaultSmsIntent(this@MainActivity)
                                    )
                                },
                                onRequestBatteryExemption = {
                                    batteryLauncher.launch(
                                        SmsRoleHelper.createBatteryOptimizationIntent(this@MainActivity)
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshEnvironment()
        val settings = viewModel.settings.value
        if (settings.syncEnabled && settings.foregroundServiceEnabled) {
            SyncForegroundService.start(this)
        }
    }
}
