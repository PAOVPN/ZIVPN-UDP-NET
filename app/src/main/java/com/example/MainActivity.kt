package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.ui.ZiVpnViewModel
import com.example.ui.components.AdminAuthDialog
import com.example.ui.components.CheckUpdatesDialog
import com.example.ui.components.ServerSelectorBottomSheet
import com.example.ui.components.TunnelLogsDialog
import com.example.ui.components.ZiVpnDrawerContent
import com.example.ui.screens.MainDashboardScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplitTunnelingScreen
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.EmeraldSurfaceElevated
import com.example.ui.theme.EmeraldTextPrimary
import com.example.ui.theme.EmeraldVoid
import com.example.ui.theme.ZiVpnTheme
import kotlinx.coroutines.launch

const val ROUTE_MAIN = "main_dashboard"
const val ROUTE_SPLIT_TUNNELING = "split_tunneling"
const val ROUTE_SETTINGS = "settings"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        setContent {
            ZiVpnTheme {
                ZiVpnAppRoot()
            }
        }
    }
}

@Composable
fun ZiVpnAppRoot(
    viewModel: ZiVpnViewModel = viewModel()
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val navController = rememberNavController()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
    val isLoadingApps by viewModel.isLoadingApps.collectAsStateWithLifecycle()

    var showServerSheet by remember { mutableStateOf(false) }
    var serverSheetInitialTab by remember { mutableIntStateOf(0) }
    var showAdminAuthDialog by remember { mutableStateOf(false) }
    var showUpdatesDialog by remember { mutableStateOf(false) }
    var showLogsDialog by remember { mutableStateOf(false) }

    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            viewModel.onVpnPermissionGranted()
        } else {
            viewModel.onVpnPermissionDenied()
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        viewModel.toggleVpnConnection()
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.toastEvents.collect { message ->
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.vpnPermissionPrompt.collect { intent ->
            runCatching {
                vpnPermissionLauncher.launch(intent)
            }.onFailure { err ->
                viewModel.notifyMessage("Unable to open VPN permission prompt: ${err.message}")
            }
        }
    }

    fun triggerVpnWithNotificationCheck() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                runCatching {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }.onFailure {
                    viewModel.toggleVpnConnection()
                }
                return
            }
        }
        viewModel.toggleVpnConnection()
    }

    fun openExternalUrl(url: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            context.startActivity(intent)
        }.onFailure {
            viewModel.notifyMessage("No browser available to open $url")
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = navController.currentDestination?.route == ROUTE_MAIN,
        drawerContent = {
            ZiVpnDrawerContent(
                deviceId = uiState.deviceId,
                autoReconnect = uiState.settings.autoReconnect,
                splitTunnelCount = uiState.settings.splitTunnelPackages.size,
                onCopyDeviceId = {
                    clipboard.setText(AnnotatedString(uiState.deviceId))
                    scope.launch { drawerState.close() }
                    viewModel.notifyMessage("Device ID copied: ${uiState.deviceId}")
                },
                onOpenSplitTunneling = {
                    scope.launch { drawerState.close() }
                    navController.navigate(ROUTE_SPLIT_TUNNELING) { launchSingleTop = true }
                },
                onOpenSettings = {
                    scope.launch { drawerState.close() }
                    navController.navigate(ROUTE_SETTINGS) { launchSingleTop = true }
                },
                onCheckUpdates = {
                    scope.launch { drawerState.close() }
                    showUpdatesDialog = true
                },
                onToggleAutoReconnect = { enabled ->
                    viewModel.setAutoReconnect(enabled)
                },
                onOpenTelegram = {
                    scope.launch { drawerState.close() }
                    openExternalUrl("https://t.me/zivpn_udp_net")
                },
                onOpenFacebook = {
                    scope.launch { drawerState.close() }
                    openExternalUrl("https://www.facebook.com/zivpnudpnet")
                }
            )
        }
    ) {
        Scaffold(
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = EmeraldSurfaceElevated,
                        contentColor = EmeraldTextPrimary,
                        actionColor = EmeraldMint,
                        shape = RoundedCornerShape(14.dp)
                    )
                }
            },
            containerColor = EmeraldVoid,
            modifier = Modifier.fillMaxSize()
        ) { _ ->
            NavHost(
                navController = navController,
                startDestination = ROUTE_MAIN,
                modifier = Modifier.fillMaxSize()
            ) {
                composable(ROUTE_MAIN) {
                    MainDashboardScreen(
                        uiState = uiState,
                        onOpenDrawer = {
                            scope.launch { drawerState.open() }
                        },
                        onUpdateServers = {
                            viewModel.updateServers(isAutoCheck = false)
                        },
                        onCycleAnnouncement = {
                            viewModel.nextAnnouncement()
                        },
                        onOpenServerSelector = {
                            serverSheetInitialTab = 0
                            showServerSheet = true
                        },
                        onRequestAdminUnlock = {
                            if (uiState.isAdminUnlocked) {
                                serverSheetInitialTab = 1
                                showServerSheet = true
                            } else {
                                showAdminAuthDialog = true
                            }
                        },
                        onLockAdminMode = {
                            viewModel.lockAdminMode()
                        },
                        onToggleConnection = {
                            triggerVpnWithNotificationCheck()
                        },
                        onOpenLogs = {
                            showLogsDialog = true
                        }
                    )
                }

                composable(ROUTE_SPLIT_TUNNELING) {
                    SplitTunnelingScreen(
                        apps = installedApps,
                        isLoading = isLoadingApps,
                        mode = uiState.settings.splitTunnelMode,
                        selectedPackages = uiState.settings.splitTunnelPackages.toSet(),
                        onLoadApps = { viewModel.loadInstalledApps() },
                        onModeChange = { viewModel.setSplitTunnelMode(it) },
                        onTogglePackage = { viewModel.toggleSplitTunnelApp(it) },
                        onClearSelection = { viewModel.clearSplitTunnelSelection() },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(ROUTE_SETTINGS) {
                    SettingsScreen(
                        settings = uiState.settings,
                        onUpdateSettings = { viewModel.updateSettings(it) },
                        onOpenLogs = { showLogsDialog = true },
                        onSavedFeedback = {
                            viewModel.notifyMessage("Tunnel settings saved.")
                            navController.popBackStack()
                        },
                        onBack = { navController.popBackStack() }
                    )
                }
            }
        }
    }

    if (showServerSheet) {
        ServerSelectorBottomSheet(
            servers = uiState.servers,
            selectedServerId = uiState.selectedServer.id,
            isUpdatingServers = uiState.isUpdatingServers,
            isAdminUnlocked = uiState.isAdminUnlocked,
            configVersion = uiState.configVersion,
            currentNotice = uiState.announcements.firstOrNull()?.message,
            initialTab = serverSheetInitialTab,
            onSelectServer = { viewModel.selectServer(it) },
            onRefreshServers = { viewModel.updateServers(isAutoCheck = false) },
            onRequestAdminUnlock = {
                showAdminAuthDialog = true
            },
            onLockAdminMode = {
                viewModel.lockAdminMode()
            },
            onSaveAdminServer = { editingId, name, flag, host, port, portRange, password, obfs ->
                viewModel.saveAdminServer(
                    editingId = editingId,
                    name = name,
                    flagEmoji = flag,
                    host = host,
                    port = port,
                    portRange = portRange,
                    password = password,
                    obfs = obfs
                )
            },
            onDeleteAdminServer = { viewModel.deleteAdminServer(it) },
            onExportManifestJson = { versionOverride, noticeOverride ->
                viewModel.buildExportManifestJson(versionOverride, noticeOverride)
            },
            onNotifyMessage = { viewModel.notifyMessage(it) },
            onDismiss = { showServerSheet = false }
        )
    }

    if (showAdminAuthDialog) {
        AdminAuthDialog(
            onSubmitPassword = { entered ->
                val ok = viewModel.unlockAdminMode(entered)
                if (ok) {
                    serverSheetInitialTab = 1
                    showServerSheet = true
                }
                ok
            },
            onDismiss = { showAdminAuthDialog = false }
        )
    }

    if (showUpdatesDialog) {
        CheckUpdatesDialog(onDismiss = { showUpdatesDialog = false })
    }

    if (showLogsDialog) {
        TunnelLogsDialog(
            logs = uiState.logs,
            onClearLogs = { viewModel.clearLogs() },
            onDismiss = { showLogsDialog = false }
        )
    }
}
