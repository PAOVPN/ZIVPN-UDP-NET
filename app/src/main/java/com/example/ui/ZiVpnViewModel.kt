package com.example.ui

import android.app.Application
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AnnouncementNotice
import com.example.data.AppPackageInfo
import com.example.data.SplitTunnelMode
import com.example.data.TunnelStats
import com.example.data.VpnConnectionState
import com.example.data.VpnSettings
import com.example.data.ZiVpnConfigParser
import com.example.data.ZiVpnPreferencesRepository
import com.example.data.ZiVpnServerNode
import com.example.vpn.VpnRuntimeBus
import com.example.vpn.ZiVpnService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class MainUiState(
    val servers: List<ZiVpnServerNode> = emptyList(),
    val customNode: ZiVpnServerNode = ZiVpnPreferencesRepository.DEFAULT_CUSTOM_NODE,
    val selectedServer: ZiVpnServerNode = ZiVpnPreferencesRepository.defaultPresetServers().first(),
    val connectionState: VpnConnectionState = VpnConnectionState.DISCONNECTED,
    val stats: TunnelStats = TunnelStats(),
    val settings: VpnSettings = VpnSettings(),
    val deviceId: String = "LOADING...",
    val isUpdatingServers: Boolean = false,
    val announcements: List<AnnouncementNotice> = ZiVpnPreferencesRepository.DEFAULT_ANNOUNCEMENTS,
    val currentAnnouncementIndex: Int = 0,
    val connectionError: String? = null,
    val logs: List<String> = emptyList()
)

class ZiVpnViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = ZiVpnPreferencesRepository(application.applicationContext)

    private val _deviceId = MutableStateFlow("····-····-····-····")
    private val _isUpdatingServers = MutableStateFlow(false)
    private val _announcementIndex = MutableStateFlow(0)

    private val _installedApps = MutableStateFlow<List<AppPackageInfo>>(emptyList())
    val installedApps: StateFlow<List<AppPackageInfo>> = _installedApps.asStateFlow()

    private val _isLoadingApps = MutableStateFlow(false)
    val isLoadingApps: StateFlow<Boolean> = _isLoadingApps.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvents = _snackbarEvents.asSharedFlow()

    private val _vpnPermissionPrompt = MutableSharedFlow<Intent>(extraBufferCapacity = 2)
    val vpnPermissionPrompt = _vpnPermissionPrompt.asSharedFlow()

    val uiState: StateFlow<MainUiState> = combine(
        repository.serversFlow,
        repository.customNodeFlow,
        repository.selectedServerIdFlow,
        repository.settingsFlow,
        VpnRuntimeBus.connectionState,
        VpnRuntimeBus.stats,
        VpnRuntimeBus.errorMessage,
        VpnRuntimeBus.logs,
        _deviceId,
        _isUpdatingServers,
        _announcementIndex
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val servers = values[0] as List<ZiVpnServerNode>
        val customNode = values[1] as ZiVpnServerNode
        val selectedId = values[2] as String
        val settings = values[3] as VpnSettings
        val connState = values[4] as VpnConnectionState
        val stats = values[5] as TunnelStats
        val errorMsg = values[6] as String?
        @Suppress("UNCHECKED_CAST")
        val logs = values[7] as List<String>
        val deviceId = values[8] as String
        val isUpdating = values[9] as Boolean
        val announcementIdx = values[10] as Int

        val selected = if (selectedId == customNode.id) {
            customNode
        } else {
            servers.firstOrNull { it.id == selectedId } ?: servers.firstOrNull() ?: customNode
        }

        MainUiState(
            servers = servers,
            customNode = customNode,
            selectedServer = selected,
            connectionState = connState,
            stats = stats,
            settings = settings,
            deviceId = deviceId,
            isUpdatingServers = isUpdating,
            announcements = ZiVpnPreferencesRepository.DEFAULT_ANNOUNCEMENTS,
            currentAnnouncementIndex = announcementIdx,
            connectionError = errorMsg,
            logs = logs
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = MainUiState()
    )

    init {
        viewModelScope.launch {
            _deviceId.value = repository.getOrCreateDeviceId()
        }
        viewModelScope.launch {
            while (isActive) {
                delay(7000L)
                val size = ZiVpnPreferencesRepository.DEFAULT_ANNOUNCEMENTS.size
                _announcementIndex.value = (_announcementIndex.value + 1) % size
            }
        }
    }

    fun nextAnnouncement() {
        val size = ZiVpnPreferencesRepository.DEFAULT_ANNOUNCEMENTS.size
        _announcementIndex.value = (_announcementIndex.value + 1) % size
    }

    fun selectServer(serverId: String) {
        viewModelScope.launch {
            repository.selectServer(serverId)
            if (uiState.value.connectionState == VpnConnectionState.CONNECTED) {
                _snackbarEvents.tryEmit("Server changed. Reconnect tunnel to apply new node.")
            }
        }
    }

    fun saveCustomNode(node: ZiVpnServerNode) {
        viewModelScope.launch {
            repository.saveCustomNode(node, selectImmediately = true)
            _snackbarEvents.tryEmit("Custom ZIVPN UDP credentials saved.")
        }
    }

    fun deleteImportedServer(serverId: String) {
        viewModelScope.launch {
            repository.deleteServer(serverId)
            _snackbarEvents.tryEmit("Removed VIP server node.")
        }
    }

    fun updateServers() {
        if (_isUpdatingServers.value) return
        viewModelScope.launch {
            _isUpdatingServers.value = true
            val updated = repository.refreshServers()
            _isUpdatingServers.value = false
            val reachableCount = updated.count { it.latencyMs in 1..9999 }
            _snackbarEvents.tryEmit(
                if (reachableCount > 0) {
                    "Updated ${updated.size} nodes ($reachableCount reachable)."
                } else {
                    "Server list synced (${updated.size} nodes ready)."
                }
            )
        }
    }

    fun importVipConfig(rawInput: String): Boolean {
        val result = ZiVpnConfigParser.parse(rawInput)
        return result.fold(
            onSuccess = { node ->
                viewModelScope.launch {
                    repository.addImportedServer(node)
                    _snackbarEvents.tryEmit("Imported VIP node: ${node.name}")
                }
                true
            },
            onFailure = { err ->
                _snackbarEvents.tryEmit(err.message ?: "Invalid VIP config format.")
                false
            }
        )
    }

    fun toggleVpnConnection() {
        val current = uiState.value
        when (current.connectionState) {
            VpnConnectionState.CONNECTED,
            VpnConnectionState.CONNECTING -> {
                val ctx = getApplication<Application>()
                ctx.startService(ZiVpnService.buildDisconnectIntent(ctx))
            }
            VpnConnectionState.DISCONNECTED,
            VpnConnectionState.ERROR -> {
                val node = current.selectedServer
                if (!node.hasValidCredentials()) {
                    _snackbarEvents.tryEmit("Please enter a valid Server IP/Domain and UDP Port first.")
                    return
                }
                val ctx = getApplication<Application>()
                val prepareIntent = VpnService.prepare(ctx)
                if (prepareIntent != null) {
                    _vpnPermissionPrompt.tryEmit(prepareIntent)
                } else {
                    launchVpnService(node, current.settings)
                }
            }
            VpnConnectionState.DISCONNECTING -> Unit
        }
    }

    fun onVpnPermissionGranted() {
        val current = uiState.value
        launchVpnService(current.selectedServer, current.settings)
    }

    fun onVpnPermissionDenied() {
        _snackbarEvents.tryEmit("VPN permission is required to start ZIVPN UDP tunnel.")
    }

    private fun launchVpnService(node: ZiVpnServerNode, settings: VpnSettings) {
        val ctx = getApplication<Application>()
        val intent = ZiVpnService.buildConnectIntent(ctx, node, settings)
        ContextCompat.startForegroundService(ctx, intent)
    }

    fun setAutoReconnect(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(autoReconnect = enabled) }
        }
    }

    fun updateSettings(transform: (VpnSettings) -> VpnSettings) {
        viewModelScope.launch {
            repository.updateSettings(transform)
        }
    }

    fun toggleSplitTunnelApp(packageName: String) {
        viewModelScope.launch {
            repository.updateSettings { current ->
                val updated = current.splitTunnelPackages.toMutableSet()
                if (!updated.add(packageName)) {
                    updated.remove(packageName)
                }
                current.copy(splitTunnelPackages = updated.toList())
            }
        }
    }

    fun setSplitTunnelMode(mode: SplitTunnelMode) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(splitTunnelMode = mode) }
        }
    }

    fun clearSplitTunnelSelection() {
        viewModelScope.launch {
            repository.updateSettings { it.copy(splitTunnelPackages = emptyList()) }
        }
    }

    fun loadInstalledApps() {
        if (_installedApps.value.isNotEmpty()) return
        viewModelScope.launch {
            _isLoadingApps.value = true
            val apps = withContext(Dispatchers.IO) {
                val pm = getApplication<Application>().packageManager
                val selfPkg = getApplication<Application>().packageName
                val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.queryIntentActivities(launcherIntent, PackageManager.ResolveInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.queryIntentActivities(launcherIntent, 0)
                }

                resolved
                    .mapNotNull { info ->
                        val appInfo = info.activityInfo?.applicationInfo ?: return@mapNotNull null
                        if (appInfo.packageName == selfPkg) return@mapNotNull null
                        val label = info.loadLabel(pm)?.toString()?.takeIf { it.isNotBlank() }
                            ?: appInfo.packageName
                        val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                        AppPackageInfo(
                            packageName = appInfo.packageName,
                            appName = label,
                            isSystemApp = isSystem
                        )
                    }
                    .distinctBy { it.packageName }
                    .sortedBy { it.appName.lowercase() }
            }
            _installedApps.value = apps
            _isLoadingApps.value = false
        }
    }

    fun clearLogs() {
        VpnRuntimeBus.clearLogs()
    }

    fun notifyMessage(msg: String) {
        _snackbarEvents.tryEmit(msg)
    }
}
