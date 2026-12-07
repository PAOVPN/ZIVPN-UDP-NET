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
import com.example.data.TunnelProtocol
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
    val selectedServer: ZiVpnServerNode = ZiVpnPreferencesRepository.defaultPresetServers().first(),
    val connectionState: VpnConnectionState = VpnConnectionState.DISCONNECTED,
    val stats: TunnelStats = TunnelStats(),
    val settings: VpnSettings = VpnSettings(),
    val deviceId: String = "LOADING...",
    val isUpdatingServers: Boolean = false,
    val announcements: List<AnnouncementNotice> = ZiVpnPreferencesRepository.DEFAULT_ANNOUNCEMENTS,
    val currentAnnouncementIndex: Int = 0,
    val configVersion: Int = 1,
    val isAdminUnlocked: Boolean = false,
    val connectionError: String? = null,
    val logs: List<String> = emptyList()
)

class ZiVpnViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        const val ADMIN_PASSWORD = "HiInternetPAO28"

        fun isValidAdminPassword(input: String): Boolean = input == ADMIN_PASSWORD
    }

    private val repository = ZiVpnPreferencesRepository(application.applicationContext)

    private val _deviceId = MutableStateFlow("····-····-····-····")
    private val _isUpdatingServers = MutableStateFlow(false)
    private val _announcementIndex = MutableStateFlow(0)
    private val _isAdminUnlocked = MutableStateFlow(false)

    private val _installedApps = MutableStateFlow<List<AppPackageInfo>>(emptyList())
    val installedApps: StateFlow<List<AppPackageInfo>> = _installedApps.asStateFlow()

    private val _isLoadingApps = MutableStateFlow(false)
    val isLoadingApps: StateFlow<Boolean> = _isLoadingApps.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvents = _snackbarEvents.asSharedFlow()

    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val toastEvents = _toastEvents.asSharedFlow()

    private val _vpnPermissionPrompt = MutableSharedFlow<Intent>(extraBufferCapacity = 2)
    val vpnPermissionPrompt = _vpnPermissionPrompt.asSharedFlow()

    val uiState: StateFlow<MainUiState> = combine(
        repository.serversFlow,
        repository.selectedServerIdFlow,
        repository.settingsFlow,
        repository.announcementsFlow,
        repository.configVersionFlow,
        VpnRuntimeBus.connectionState,
        VpnRuntimeBus.stats,
        VpnRuntimeBus.errorMessage,
        VpnRuntimeBus.logs,
        _deviceId,
        _isUpdatingServers,
        _announcementIndex,
        _isAdminUnlocked
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val servers = values[0] as List<ZiVpnServerNode>
        val selectedId = values[1] as String
        val settings = values[2] as VpnSettings
        @Suppress("UNCHECKED_CAST")
        val announcements = values[3] as List<AnnouncementNotice>
        val configVersion = values[4] as Int
        val connState = values[5] as VpnConnectionState
        val stats = values[6] as TunnelStats
        val errorMsg = values[7] as String?
        @Suppress("UNCHECKED_CAST")
        val logs = values[8] as List<String>
        val deviceId = values[9] as String
        val isUpdating = values[10] as Boolean
        val announcementIdx = (values[11] as Int) % announcements.size.coerceAtLeast(1)
        val isAdminUnlocked = values[12] as Boolean

        val selected = servers.firstOrNull { it.id == selectedId }
            ?: servers.firstOrNull()
            ?: ZiVpnPreferencesRepository.defaultPresetServers().first()

        MainUiState(
            servers = servers,
            selectedServer = selected,
            connectionState = connState,
            stats = stats,
            settings = settings,
            deviceId = deviceId,
            isUpdatingServers = isUpdating,
            announcements = announcements,
            currentAnnouncementIndex = announcementIdx,
            configVersion = configVersion,
            isAdminUnlocked = isAdminUnlocked,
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
        // Auto-check official server config on app launch
        updateServers(isAutoCheck = true)

        viewModelScope.launch {
            while (isActive) {
                delay(7000L)
                val size = uiState.value.announcements.size.coerceAtLeast(1)
                _announcementIndex.value = (_announcementIndex.value + 1) % size
            }
        }
    }

    fun nextAnnouncement() {
        val size = uiState.value.announcements.size.coerceAtLeast(1)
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

    fun updateServers(isAutoCheck: Boolean = false) {
        if (_isUpdatingServers.value) return
        viewModelScope.launch {
            _isUpdatingServers.value = true
            val result = runCatching { repository.refreshServers() }.getOrNull()
            _isUpdatingServers.value = false

            if (result == null) {
                if (!isAutoCheck) {
                    _toastEvents.tryEmit("Unable to reach update server. Using cached nodes.")
                }
                return@launch
            }

            if (result.remoteFetched) {
                _announcementIndex.value = 0
                _toastEvents.tryEmit("Updated to Server Config v${result.version}")
            } else if (!isAutoCheck) {
                _toastEvents.tryEmit("Offline: using cached Server Config v${result.version}")
            }
        }
    }

    fun unlockAdminMode(password: String): Boolean {
        return if (isValidAdminPassword(password)) {
            _isAdminUnlocked.value = true
            _toastEvents.tryEmit("Admin Mode Unlocked")
            true
        } else {
            false
        }
    }

    fun lockAdminMode() {
        _isAdminUnlocked.value = false
        _toastEvents.tryEmit("Admin Mode Locked")
    }

    fun saveAdminServer(
        editingId: String?,
        name: String,
        flagEmoji: String,
        host: String,
        port: Int,
        portRange: String,
        password: String,
        obfs: String
    ): Boolean {
        if (!_isAdminUnlocked.value) return false
        val cleanHost = host.trim()
        if (cleanHost.isBlank() || port !in 1..65535) {
            _snackbarEvents.tryEmit("Enter a valid Server Host/IP and UDP Port (1–65535).")
            return false
        }
        val cleanName = name.trim().ifBlank { "Custom • $cleanHost" }
        val cleanFlag = flagEmoji.trim().ifBlank { "⚡" }
        val cleanRange = portRange.trim().ifBlank { "6000-19999" }
        val cleanObfs = obfs.trim().ifBlank { "zivpn" }
        val nodeId = editingId?.takeIf { it.isNotBlank() }
            ?: "custom_${System.currentTimeMillis().toString().takeLast(6)}"

        val node = ZiVpnServerNode(
            id = nodeId,
            name = cleanName,
            countryCode = "VP",
            flagEmoji = cleanFlag,
            host = cleanHost,
            port = port,
            portRange = cleanRange,
            password = password.trim(),
            obfs = cleanObfs,
            protocol = TunnelProtocol.ZIVPN_UDP,
            signalStrength = 4,
            latencyMs = -1,
            isVip = true,
            isCustom = true,
            isLocked = true
        )

        viewModelScope.launch {
            repository.saveCustomServer(node, selectAfterSave = true)
            _toastEvents.tryEmit("Saved server: $cleanName")
        }
        return true
    }

    fun deleteAdminServer(serverId: String) {
        if (!_isAdminUnlocked.value) return
        viewModelScope.launch {
            repository.deleteCustomServer(serverId)
            _toastEvents.tryEmit("Removed custom server")
        }
    }

    fun buildExportManifestJson(
        versionOverride: Int? = null,
        noticeOverride: String? = null
    ): String? {
        if (!_isAdminUnlocked.value) return null
        val state = uiState.value
        val activeNotice = noticeOverride
            ?: state.announcements.firstOrNull()?.message
        return ZiVpnConfigParser.exportManifestJson(
            version = versionOverride ?: state.configVersion,
            notice = activeNotice,
            servers = state.servers
        )
    }

    fun toggleVpnConnection() {
        val current = uiState.value
        when (current.connectionState) {
            VpnConnectionState.CONNECTED,
            VpnConnectionState.CONNECTING -> {
                val ctx = getApplication<Application>()
                runCatching {
                    ctx.startService(ZiVpnService.buildDisconnectIntent(ctx))
                }.onFailure { err ->
                    VpnRuntimeBus.updateState(VpnConnectionState.DISCONNECTED)
                    _snackbarEvents.tryEmit("Stopped tunnel (${err.message ?: "closed"}). ")
                }
            }
            VpnConnectionState.DISCONNECTED,
            VpnConnectionState.ERROR -> {
                val node = current.selectedServer
                if (!node.hasValidCredentials()) {
                    _snackbarEvents.tryEmit("Server config unavailable. Tap Update Servers to sync.")
                    return
                }
                val ctx = getApplication<Application>()
                val prepareIntent = runCatching { VpnService.prepare(ctx) }.getOrElse { err ->
                    VpnRuntimeBus.updateState(
                        VpnConnectionState.ERROR,
                        "VPN service unavailable on this device."
                    )
                    _snackbarEvents.tryEmit("VPN prepare failed: ${err.message ?: "unsupported"}")
                    return
                }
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
        runCatching {
            ContextCompat.startForegroundService(ctx, intent)
        }.onFailure { err ->
            VpnRuntimeBus.appendLog("Failed to start ZiVpnService: ${err.message}")
            VpnRuntimeBus.updateState(
                VpnConnectionState.ERROR,
                err.message ?: "Could not start VPN service."
            )
            _snackbarEvents.tryEmit("Could not start VPN service: ${err.message ?: "error"}")
        }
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
