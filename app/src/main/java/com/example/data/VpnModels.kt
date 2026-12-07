package com.example.data

import com.squareup.moshi.JsonClass

enum class TunnelProtocol(val badge: String, val displayName: String) {
    ZIVPN_UDP("UDP", "ZIVPN UDP"),
    HYSTERIA_UDP("HYSTERIA", "Hysteria UDP"),
    UDP_CUSTOM("CUSTOM", "Custom UDP")
}

enum class VpnConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    DISCONNECTING,
    ERROR
}

enum class SplitTunnelMode(val title: String, val description: String) {
    BYPASS_SELECTED(
        title = "Bypass Selected Apps",
        description = "Selected apps use direct network; all other apps route through ZIVPN UDP."
    ),
    ONLY_SELECTED(
        title = "Tunnel Only Selected Apps",
        description = "Only selected apps route through ZIVPN UDP; all others bypass VPN."
    )
}

@JsonClass(generateAdapter = true)
data class ZiVpnServerNode(
    val id: String,
    val name: String,
    val countryCode: String,
    val flagEmoji: String,
    val host: String,
    val port: Int = 5667,
    val portRange: String = "6000-19999",
    val password: String = "",
    val obfs: String = "zivpn",
    val protocol: TunnelProtocol = TunnelProtocol.ZIVPN_UDP,
    val signalStrength: Int = 4,
    val latencyMs: Int = -1,
    val isVip: Boolean = false,
    val isCustom: Boolean = false,
    val isLocked: Boolean = true,
    val upMbps: Int = 100,
    val downMbps: Int = 100
) {
    fun hasValidCredentials(): Boolean {
        return host.isNotBlank() && port in 1..65535
    }
}

data class ServerManifestPayload(
    val version: Int,
    val notice: String?,
    val servers: List<ZiVpnServerNode>
)

data class TunnelStats(
    val uploadBytesPerSec: Long = 0L,
    val downloadBytesPerSec: Long = 0L,
    val totalUploadBytes: Long = 0L,
    val totalDownloadBytes: Long = 0L,
    val latencyMs: Int = -1,
    val connectedDurationSec: Long = 0L,
    val activeEngineLabel: String = "Standby",
    val packetsRelayed: Long = 0L
)

@JsonClass(generateAdapter = true)
data class VpnSettings(
    val autoReconnect: Boolean = true,
    val enableIpv6: Boolean = false,
    val dnsPrimary: String = "1.1.1.1",
    val dnsSecondary: String = "8.8.8.8",
    val mtu: Int = 1280,
    val upSpeedMbps: Int = 50,
    val downSpeedMbps: Int = 100,
    val splitTunnelMode: SplitTunnelMode = SplitTunnelMode.BYPASS_SELECTED,
    val splitTunnelPackages: List<String> = emptyList(),
    val udpReceiveWindow: Int = 8388608,
    val wakeLockEnabled: Boolean = true,
    val portHoppingEnabled: Boolean = true,
    val remoteConfigUrl: String = "https://raw.githubusercontent.com/PAOVPN/ZIVPN-UDP-NET/main/config.json",
    val configVersion: Int = 1
)

data class AppPackageInfo(
    val packageName: String,
    val appName: String,
    val isSystemApp: Boolean
)

data class AnnouncementNotice(
    val id: String,
    val badge: String,
    val message: String
)
