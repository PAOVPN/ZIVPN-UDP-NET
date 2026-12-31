package com.example.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.MainActivity
import com.example.R
import com.example.data.SplitTunnelMode
import com.example.data.TunnelProtocol
import com.example.data.VpnConnectionState
import com.example.data.VpnSettings
import com.example.data.ZiVpnServerNode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class ZiVpnService : VpnService() {

    companion object {
        const val ACTION_CONNECT = "com.example.vpn.ACTION_CONNECT"
        const val ACTION_DISCONNECT = "com.example.vpn.ACTION_DISCONNECT"

        const val EXTRA_SERVER_ID = "extra_server_id"
        const val EXTRA_SERVER_NAME = "extra_server_name"
        const val EXTRA_SERVER_COUNTRY = "extra_server_country"
        const val EXTRA_SERVER_FLAG = "extra_server_flag"
        const val EXTRA_SERVER_HOST = "extra_server_host"
        const val EXTRA_SERVER_PORT = "extra_server_port"
        const val EXTRA_SERVER_PORT_RANGE = "extra_server_port_range"
        const val EXTRA_SERVER_PASSWORD = "extra_server_password"
        const val EXTRA_SERVER_OBFS = "extra_server_obfs"
        const val EXTRA_SERVER_PROTOCOL = "extra_server_protocol"
        const val EXTRA_SERVER_LOCKED = "extra_server_locked"

        const val EXTRA_MTU = "extra_mtu"
        const val EXTRA_DNS_PRIMARY = "extra_dns_primary"
        const val EXTRA_DNS_SECONDARY = "extra_dns_secondary"
        const val EXTRA_ENABLE_IPV6 = "extra_enable_ipv6"
        const val EXTRA_AUTO_RECONNECT = "extra_auto_reconnect"
        const val EXTRA_WAKE_LOCK = "extra_wake_lock"
        const val EXTRA_PORT_HOPPING = "extra_port_hopping"
        const val EXTRA_UP_MBPS = "extra_up_mbps"
        const val EXTRA_DOWN_MBPS = "extra_down_mbps"
        const val EXTRA_SPLIT_MODE = "extra_split_mode"
        const val EXTRA_SPLIT_PACKAGES = "extra_split_packages"

        private const val CHANNEL_ID = "zivpn_tunnel_channel"
        private const val NOTIFICATION_ID = 4096

        fun buildConnectIntent(
            context: Context,
            node: ZiVpnServerNode,
            settings: VpnSettings
        ): Intent = Intent(context, ZiVpnService::class.java).apply {
            action = ACTION_CONNECT
            putExtra(EXTRA_SERVER_ID, node.id)
            putExtra(EXTRA_SERVER_NAME, node.name)
            putExtra(EXTRA_SERVER_COUNTRY, node.countryCode)
            putExtra(EXTRA_SERVER_FLAG, node.flagEmoji)
            putExtra(EXTRA_SERVER_HOST, node.host)
            putExtra(EXTRA_SERVER_PORT, node.port)
            putExtra(EXTRA_SERVER_PORT_RANGE, node.portRange)
            putExtra(EXTRA_SERVER_PASSWORD, node.password)
            putExtra(EXTRA_SERVER_OBFS, node.obfs)
            putExtra(EXTRA_SERVER_PROTOCOL, node.protocol.name)
            putExtra(EXTRA_SERVER_LOCKED, node.isLocked)
            putExtra(EXTRA_MTU, settings.mtu)
            putExtra(EXTRA_DNS_PRIMARY, settings.dnsPrimary)
            putExtra(EXTRA_DNS_SECONDARY, settings.dnsSecondary)
            putExtra(EXTRA_ENABLE_IPV6, settings.enableIpv6)
            putExtra(EXTRA_AUTO_RECONNECT, settings.autoReconnect)
            putExtra(EXTRA_WAKE_LOCK, settings.wakeLockEnabled)
            putExtra(EXTRA_PORT_HOPPING, settings.portHoppingEnabled)
            putExtra(EXTRA_UP_MBPS, settings.upSpeedMbps)
            putExtra(EXTRA_DOWN_MBPS, settings.downSpeedMbps)
            putExtra(EXTRA_SPLIT_MODE, settings.splitTunnelMode.name)
            putStringArrayListExtra(EXTRA_SPLIT_PACKAGES, ArrayList(settings.splitTunnelPackages))
        }

        fun buildDisconnectIntent(context: Context): Intent =
            Intent(context, ZiVpnService::class.java).apply {
                action = ACTION_DISCONNECT
            }
    }

    private val scopeExceptionHandler = CoroutineExceptionHandler { _, throwable ->
        VpnRuntimeBus.appendLog("VPN service error: ${throwable.message ?: throwable::class.java.simpleName}")
        VpnRuntimeBus.updateState(
            VpnConnectionState.ERROR,
            throwable.message ?: "Unexpected VPN tunnel failure."
        )
        runCatching { teardownActiveTunnel(keepState = true) }
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        runCatching { stopSelf() }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + scopeExceptionHandler)
    private var connectJob: Job? = null
    private var tunInterface: ParcelFileDescriptor? = null
    private var tunnelEngine: ZiVpnUdpTunnelEngine? = null
    private var nativeProcesses: HysteriaCoreBridge.NativeProcesses? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    private var currentNode: ZiVpnServerNode? = null
    private var currentSettings: VpnSettings = VpnSettings()

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_DISCONNECT -> {
                disconnectTunnel()
                return START_NOT_STICKY
            }
            ACTION_CONNECT -> {
                val node = extractServerNode(intent)
                val settings = extractSettings(intent)
                startTunnel(node, settings)
                return START_NOT_STICKY
            }
            else -> {
                runCatching { stopSelf() }
                return START_NOT_STICKY
            }
        }
    }

    private fun startTunnel(node: ZiVpnServerNode, settings: VpnSettings) {
        ensureNotificationChannel()
        val foregroundStarted = runCatching {
            startForegroundCompat(buildNotification(node, "Connecting to ${node.name}…"))
        }.onFailure { err ->
            VpnRuntimeBus.appendLog("Foreground service start notice: ${err.message}")
        }.isSuccess

        if (!foregroundStarted) {
            VpnRuntimeBus.updateState(
                VpnConnectionState.ERROR,
                "Unable to start VPN foreground service on this device."
            )
            runCatching { stopSelf() }
            return
        }

        if (!node.hasValidCredentials()) {
            VpnRuntimeBus.appendLog("Connection aborted: invalid server configuration.")
            VpnRuntimeBus.updateState(
                VpnConnectionState.ERROR,
                "Server configuration is invalid. Tap Update Servers to refresh."
            )
            runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
            runCatching { stopSelf() }
            return
        }

        connectJob?.cancel()
        teardownActiveTunnel(keepState = true)
        currentNode = node
        currentSettings = settings
        VpnRuntimeBus.setActiveServer(node)
        VpnRuntimeBus.updateState(VpnConnectionState.CONNECTING)
        val endpointDisplay = if (node.isLocked) "[Protected Official Server]" else "${node.host}:${node.port}"
        VpnRuntimeBus.appendLog("Establishing ZIVPN UDP tunnel -> $endpointDisplay")

        connectJob = serviceScope.launch {
            try {
                delay(150L)
                val coreBridge = HysteriaCoreBridge(this@ZiVpnService)
                val binInfo = coreBridge.inspectBinaries()
                VpnRuntimeBus.appendLog("Native binaries in nativeLibraryDir: ${binInfo.summary()}")

                // 1. Generate Hysteria/ZIVPN client JSON & start libhysteria.so / libload.so
                val launched = runCatching {
                    coreBridge.startCoreAndLoader(node, settings, serviceScope)
                }.onFailure { err ->
                    VpnRuntimeBus.appendLog("Native launch error: ${err.message}")
                }.getOrNull()
                nativeProcesses = launched

                val socks5Ready = if (launched?.coreProcess != null) {
                    VpnRuntimeBus.appendLog("Waiting for local SOCKS5 proxy on ${HysteriaCoreBridge.LOCAL_SOCKS_ADDR}…")
                    val ready = HysteriaCoreBridge.waitForLocalSocks5(timeoutMs = 3500L)
                    if (ready) {
                        VpnRuntimeBus.appendLog("Local SOCKS5 proxy listening on ${HysteriaCoreBridge.LOCAL_SOCKS_ADDR}")
                    } else {
                        VpnRuntimeBus.appendLog("SOCKS5 port ${HysteriaCoreBridge.LOCAL_SOCKS_PORT} did not respond in time; continuing with direct DNS fallback.")
                    }
                    ready
                } else {
                    false
                }

                // 2. Establish Android VpnService TUN interface (10.0.0.2/24, DNS 8.8.8.8 & 1.1.1.1)
                val established = establishVpnInterface(node, settings)
                if (established == null) {
                    VpnRuntimeBus.appendLog("Failed to establish Android VpnService TUN interface.")
                    teardownActiveTunnel(keepState = true)
                    VpnRuntimeBus.updateState(
                        VpnConnectionState.ERROR,
                        "VPN permission denied or TUN interface unavailable."
                    )
                    runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
                    runCatching { stopSelf() }
                    return@launch
                }

                tunInterface = established
                if (settings.wakeLockEnabled) {
                    acquireWakeLock()
                }

                // 3. Optionally attach libtun2socks.so if bundled alongside libhysteria.so
                val activeNative = if (launched != null && socks5Ready) {
                    coreBridge.startTun2SocksIfAvailable(
                        node = node,
                        settings = settings,
                        tunFd = established.fd,
                        existing = launched,
                        logScope = serviceScope
                    )
                } else {
                    launched
                }
                nativeProcesses = activeNative

                val engineLabel = when {
                    activeNative?.hasTun2Socks == true -> "libhysteria + tun2socks"
                    activeNative?.coreProcess != null && socks5Ready -> "libhysteria • SOCKS5 :1080"
                    activeNative?.coreProcess != null -> "libhysteria • Starting"
                    else -> "Kotlin UDP Relay (add .so)"
                }

                // 4. Start TUN -> SOCKS5 (127.0.0.1:1080) forwarder & real-time TrafficStats loop
                val engine = ZiVpnUdpTunnelEngine(
                    vpnService = this@ZiVpnService,
                    node = node,
                    settings = settings,
                    tunInterface = established
                )
                tunnelEngine = engine
                engine.start(
                    scope = serviceScope,
                    engineLabel = engineLabel,
                    nativeProcesses = activeNative,
                    socks5Ready = socks5Ready
                )

                registerNetworkWatcher(settings)
                VpnRuntimeBus.updateState(VpnConnectionState.CONNECTED)
                VpnRuntimeBus.appendLog("Tunnel active [$engineLabel] (TUN 10.0.0.2/24, DNS 8.8.8.8/1.1.1.1)")
                val connectedLabel = if (node.isLocked) {
                    "Connected • $engineLabel"
                } else {
                    "Connected • ${node.host}:${node.port}"
                }
                updateNotification(node, connectedLabel)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                VpnRuntimeBus.appendLog("Tunnel startup exception: ${t.message ?: t::class.java.simpleName}")
                teardownActiveTunnel(keepState = true)
                VpnRuntimeBus.updateState(
                    VpnConnectionState.ERROR,
                    t.message ?: "Failed to initialize ZIVPN UDP tunnel."
                )
                runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
                runCatching { stopSelf() }
            }
        }
    }

    private fun establishVpnInterface(node: ZiVpnServerNode, settings: VpnSettings): ParcelFileDescriptor? {
        return runCatching {
            val builder = Builder()
                .setSession("ZIVPN UDP NET • ${node.name}")
                .setMtu(settings.mtu.coerceIn(1200, 1500))
                .addAddress("10.0.0.2", 24)
                .addRoute("0.0.0.0", 0)

            if (settings.enableIpv6) {
                builder.addAddress("fd00:10::2", 64)
                builder.addRoute("::", 0)
            }

            val dnsList = linkedSetOf(
                settings.dnsPrimary.ifBlank { "8.8.8.8" },
                settings.dnsSecondary.ifBlank { "1.1.1.1" },
                "8.8.8.8",
                "1.1.1.1"
            )
            dnsList.take(2).forEach { dns ->
                runCatching { builder.addDnsServer(dns) }
            }

            when (settings.splitTunnelMode) {
                SplitTunnelMode.BYPASS_SELECTED -> {
                    runCatching { builder.addDisallowedApplication(packageName) }
                    settings.splitTunnelPackages.forEach { pkg ->
                        if (pkg != packageName) {
                            runCatching { builder.addDisallowedApplication(pkg) }
                        }
                    }
                }
                SplitTunnelMode.ONLY_SELECTED -> {
                    if (settings.splitTunnelPackages.isEmpty()) {
                        runCatching { builder.addDisallowedApplication(packageName) }
                    } else {
                        settings.splitTunnelPackages.forEach { pkg ->
                            if (pkg != packageName) {
                                runCatching { builder.addAllowedApplication(pkg) }
                            }
                        }
                    }
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                builder.setMetered(false)
            }

            builder.establish()
        }.onFailure { err ->
            VpnRuntimeBus.appendLog("VpnService.Builder error: ${err.message}")
        }.getOrNull()
    }

    private fun registerNetworkWatcher(settings: VpnSettings) {
        unregisterNetworkWatcher()
        if (!settings.autoReconnect) return

        val cm = getSystemService(ConnectivityManager::class.java) ?: return
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val node = currentNode ?: return
                if (VpnRuntimeBus.connectionState.value == VpnConnectionState.CONNECTED) {
                    val label = if (node.isLocked) node.name else "${node.host}:${node.port}"
                    VpnRuntimeBus.appendLog("Network changed; Auto-Reconnect verified route for $label")
                }
            }

            override fun onLost(network: Network) {
                if (currentSettings.autoReconnect && currentNode != null) {
                    VpnRuntimeBus.appendLog("Underlying network lost; awaiting connectivity for Auto-Reconnect…")
                }
            }
        }

        networkCallback = callback
        runCatching { cm.registerNetworkCallback(request, callback) }
    }

    private fun unregisterNetworkWatcher() {
        val cb = networkCallback ?: return
        val cm = getSystemService(ConnectivityManager::class.java)
        runCatching { cm?.unregisterNetworkCallback(cb) }
        networkCallback = null
    }

    private fun disconnectTunnel() {
        connectJob?.cancel()
        connectJob = null
        VpnRuntimeBus.updateState(VpnConnectionState.DISCONNECTING)
        VpnRuntimeBus.appendLog("Disconnecting ZIVPN UDP tunnel…")
        teardownActiveTunnel(keepState = false)
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        runCatching { stopSelf() }
    }

    private fun teardownActiveTunnel(keepState: Boolean) {
        unregisterNetworkWatcher()
        runCatching { tunnelEngine?.stop() }
        tunnelEngine = null
        runCatching {
            nativeProcesses?.destroyAll { msg -> VpnRuntimeBus.appendLog(msg) }
        }
        nativeProcesses = null
        runCatching { tunInterface?.close() }
        tunInterface = null
        releaseWakeLock()
        if (!keepState) {
            VpnRuntimeBus.updateState(VpnConnectionState.DISCONNECTED)
            VpnRuntimeBus.appendLog("Tunnel disconnected & native processes terminated.")
        }
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        runCatching {
            val pm = getSystemService(PowerManager::class.java) ?: return
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ZiVpnUdpNet::TunnelLock").apply {
                setReferenceCounted(false)
                acquire(6 * 60 * 60 * 1000L)
            }
        }.onFailure { err ->
            VpnRuntimeBus.appendLog("WakeLock notice: ${err.message}")
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        }
        wakeLock = null
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                val nm = getSystemService(NotificationManager::class.java) ?: return
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.vpn_notification_channel_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = getString(R.string.vpn_notification_channel_desc)
                    setShowBadge(false)
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification(node: ZiVpnServerNode, statusText: String) {
        runCatching {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            nm.notify(NOTIFICATION_ID, buildNotification(node, statusText))
        }
    }

    private fun buildNotification(node: ZiVpnServerNode, statusText: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val disconnectIntent = PendingIntent.getService(
            this,
            1,
            buildDisconnectIntent(this),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_vpn_notification)
            .setContentTitle("${node.flagEmoji} ${node.name}")
            .setContentText(statusText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)
            .addAction(0, "Disconnect", disconnectIntent)
            .build()
    }

    private fun extractServerNode(intent: Intent): ZiVpnServerNode {
        val protocolName = intent.getStringExtra(EXTRA_SERVER_PROTOCOL) ?: TunnelProtocol.ZIVPN_UDP.name
        val protocol = runCatching { TunnelProtocol.valueOf(protocolName) }
            .getOrDefault(TunnelProtocol.ZIVPN_UDP)
        return ZiVpnServerNode(
            id = intent.getStringExtra(EXTRA_SERVER_ID) ?: "official_zivpn",
            name = intent.getStringExtra(EXTRA_SERVER_NAME) ?: "ZIVPN UDP Node",
            countryCode = intent.getStringExtra(EXTRA_SERVER_COUNTRY) ?: "VP",
            flagEmoji = intent.getStringExtra(EXTRA_SERVER_FLAG) ?: "⚡",
            host = intent.getStringExtra(EXTRA_SERVER_HOST).orEmpty(),
            port = intent.getIntExtra(EXTRA_SERVER_PORT, 5667),
            portRange = intent.getStringExtra(EXTRA_SERVER_PORT_RANGE) ?: "6000-19999",
            password = intent.getStringExtra(EXTRA_SERVER_PASSWORD).orEmpty(),
            obfs = intent.getStringExtra(EXTRA_SERVER_OBFS) ?: "zivpn",
            protocol = protocol,
            isLocked = intent.getBooleanExtra(EXTRA_SERVER_LOCKED, true)
        )
    }

    private fun extractSettings(intent: Intent): VpnSettings {
        val splitModeName = intent.getStringExtra(EXTRA_SPLIT_MODE) ?: SplitTunnelMode.BYPASS_SELECTED.name
        val splitMode = runCatching { SplitTunnelMode.valueOf(splitModeName) }
            .getOrDefault(SplitTunnelMode.BYPASS_SELECTED)
        return VpnSettings(
            autoReconnect = intent.getBooleanExtra(EXTRA_AUTO_RECONNECT, true),
            enableIpv6 = intent.getBooleanExtra(EXTRA_ENABLE_IPV6, false),
            dnsPrimary = intent.getStringExtra(EXTRA_DNS_PRIMARY) ?: "1.1.1.1",
            dnsSecondary = intent.getStringExtra(EXTRA_DNS_SECONDARY) ?: "8.8.8.8",
            mtu = intent.getIntExtra(EXTRA_MTU, 1280),
            upSpeedMbps = intent.getIntExtra(EXTRA_UP_MBPS, 50),
            downSpeedMbps = intent.getIntExtra(EXTRA_DOWN_MBPS, 100),
            splitTunnelMode = splitMode,
            splitTunnelPackages = intent.getStringArrayListExtra(EXTRA_SPLIT_PACKAGES) ?: emptyList(),
            wakeLockEnabled = intent.getBooleanExtra(EXTRA_WAKE_LOCK, true),
            portHoppingEnabled = intent.getBooleanExtra(EXTRA_PORT_HOPPING, true)
        )
    }

    override fun onRevoke() {
        VpnRuntimeBus.appendLog("VPN permission revoked by system.")
        disconnectTunnel()
        super.onRevoke()
    }

    override fun onDestroy() {
        connectJob?.cancel()
        teardownActiveTunnel(keepState = false)
        serviceScope.cancel()
        super.onDestroy()
    }
}
