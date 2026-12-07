package com.example.data

import android.annotation.SuppressLint
import android.content.Context
import android.provider.Settings
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket
import java.security.MessageDigest
import java.util.UUID

private val Context.ziVpnDataStore: DataStore<Preferences> by preferencesDataStore(name = "zivpn_udp_prefs")

class ZiVpnPreferencesRepository(private val context: Context) {

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val serverListType = Types.newParameterizedType(List::class.java, ZiVpnServerNode::class.java)
    private val serverListAdapter = moshi.adapter<List<ZiVpnServerNode>>(serverListType)
    private val serverAdapter = moshi.adapter(ZiVpnServerNode::class.java)
    private val settingsAdapter = moshi.adapter(VpnSettings::class.java)

    companion object {
        private val KEY_SELECTED_SERVER_ID = stringPreferencesKey("selected_server_id")
        private val KEY_SERVERS_JSON = stringPreferencesKey("servers_json")
        private val KEY_CUSTOM_NODE_JSON = stringPreferencesKey("custom_node_json")
        private val KEY_SETTINGS_JSON = stringPreferencesKey("settings_json")
        private val KEY_DEVICE_ID = stringPreferencesKey("device_id")
        private val KEY_LAST_UPDATE_MS = longPreferencesKey("last_update_ms")

        val DEFAULT_CUSTOM_NODE = ZiVpnServerNode(
            id = "custom_zivpn",
            name = "Custom ZIVPN UDP",
            countryCode = "CUSTOM",
            flagEmoji = "🛠️",
            host = "",
            port = 5667,
            portRange = "6000-19999",
            password = "",
            obfs = "zivpn",
            protocol = TunnelProtocol.UDP_CUSTOM,
            signalStrength = 4,
            latencyMs = -1,
            isVip = false,
            isCustom = true
        )

        fun defaultPresetServers(): List<ZiVpnServerNode> = listOf(
            ZiVpnServerNode(
                id = "th_udp_01",
                name = "Thailand UDP Server",
                countryCode = "TH",
                flagEmoji = "🇹🇭",
                host = "th-udp-01.zivpn-node.net",
                port = 5667,
                portRange = "6000-19999",
                password = "zivpn",
                obfs = "zivpn",
                protocol = TunnelProtocol.ZIVPN_UDP,
                signalStrength = 4,
                latencyMs = 28,
                isVip = false
            ),
            ZiVpnServerNode(
                id = "sg_hy_01",
                name = "Singapore SG-01 Hysteria",
                countryCode = "SG",
                flagEmoji = "🇸🇬",
                host = "sg-hy-01.zivpn-node.net",
                port = 36712,
                portRange = "20000-45000",
                password = "zivpn",
                obfs = "salamander",
                protocol = TunnelProtocol.HYSTERIA_UDP,
                signalStrength = 4,
                latencyMs = 34,
                isVip = true
            ),
            ZiVpnServerNode(
                id = "jp_udp_01",
                name = "Japan Tokyo UDP",
                countryCode = "JP",
                flagEmoji = "🇯🇵",
                host = "jp-tyo-01.zivpn-node.net",
                port = 5667,
                portRange = "6000-19999",
                password = "zivpn",
                obfs = "zivpn",
                protocol = TunnelProtocol.ZIVPN_UDP,
                signalStrength = 3,
                latencyMs = 68,
                isVip = false
            ),
            ZiVpnServerNode(
                id = "my_udp_01",
                name = "Malaysia KL UDP",
                countryCode = "MY",
                flagEmoji = "🇲🇾",
                host = "my-kul-01.zivpn-node.net",
                port = 5667,
                portRange = "6000-19999",
                password = "zivpn",
                obfs = "zivpn",
                protocol = TunnelProtocol.ZIVPN_UDP,
                signalStrength = 4,
                latencyMs = 41,
                isVip = false
            ),
            ZiVpnServerNode(
                id = "de_hy_01",
                name = "Germany Frankfurt VIP",
                countryCode = "DE",
                flagEmoji = "🇩🇪",
                host = "de-fra-01.zivpn-node.net",
                port = 36712,
                portRange = "10000-35000",
                password = "zivpn",
                obfs = "zivpn",
                protocol = TunnelProtocol.HYSTERIA_UDP,
                signalStrength = 3,
                latencyMs = 132,
                isVip = true
            )
        )

        val DEFAULT_ANNOUNCEMENTS = listOf(
            AnnouncementNotice(
                id = "promo_1",
                badge = "VIP UDP",
                message = "ZIVPN UDP & Hysteria v2 multi-port hopping active — zero throttling on SG & TH nodes."
            ),
            AnnouncementNotice(
                id = "promo_2",
                badge = "NOTICE",
                message = "Tap 'Custom ZIVPN' in the server sheet to connect your own private ZIVPN server IP & password."
            ),
            AnnouncementNotice(
                id = "promo_3",
                badge = "RELEASE",
                message = "v2.4.0 Engine: Improved tun2socks packet ring buffer & battery-safe Auto-Reconnect."
            )
        )
    }

    val serversFlow: Flow<List<ZiVpnServerNode>> = context.ziVpnDataStore.data.map { prefs ->
        val raw = prefs[KEY_SERVERS_JSON]
        val parsed = raw?.let { runCatching { serverListAdapter.fromJson(it) }.getOrNull() }
        if (parsed.isNullOrEmpty()) defaultPresetServers() else parsed
    }

    val customNodeFlow: Flow<ZiVpnServerNode> = context.ziVpnDataStore.data.map { prefs ->
        val raw = prefs[KEY_CUSTOM_NODE_JSON]
        raw?.let { runCatching { serverAdapter.fromJson(it) }.getOrNull() } ?: DEFAULT_CUSTOM_NODE
    }

    val selectedServerIdFlow: Flow<String> = context.ziVpnDataStore.data.map { prefs ->
        prefs[KEY_SELECTED_SERVER_ID] ?: "th_udp_01"
    }

    val settingsFlow: Flow<VpnSettings> = context.ziVpnDataStore.data.map { prefs ->
        val raw = prefs[KEY_SETTINGS_JSON]
        raw?.let { runCatching { settingsAdapter.fromJson(it) }.getOrNull() } ?: VpnSettings()
    }

    val lastUpdateMsFlow: Flow<Long> = context.ziVpnDataStore.data.map { prefs ->
        prefs[KEY_LAST_UPDATE_MS] ?: 0L
    }

    suspend fun getOrCreateDeviceId(): String {
        val existing = context.ziVpnDataStore.data.first()[KEY_DEVICE_ID]
        if (!existing.isNullOrBlank()) return existing

        val generated = generateStableDeviceId()
        context.ziVpnDataStore.edit { prefs ->
            prefs[KEY_DEVICE_ID] = generated
        }
        return generated
    }

    @SuppressLint("HardwareIds")
    private fun generateStableDeviceId(): String {
        val androidId = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull()
        val seed = if (!androidId.isNullOrBlank()) {
            "ZIVPN-$androidId"
        } else {
            "ZIVPN-${UUID.randomUUID()}"
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(seed.toByteArray())
        val hex = digest.joinToString("") { "%02X".format(it) }
        return "${hex.substring(0, 4)}-${hex.substring(4, 8)}-${hex.substring(8, 12)}-${hex.substring(12, 16)}"
    }

    suspend fun selectServer(serverId: String) {
        context.ziVpnDataStore.edit { prefs ->
            prefs[KEY_SELECTED_SERVER_ID] = serverId
        }
    }

    suspend fun saveCustomNode(node: ZiVpnServerNode, selectImmediately: Boolean = true) {
        val normalized = node.copy(id = "custom_zivpn", isCustom = true)
        context.ziVpnDataStore.edit { prefs ->
            prefs[KEY_CUSTOM_NODE_JSON] = serverAdapter.toJson(normalized)
            if (selectImmediately) {
                prefs[KEY_SELECTED_SERVER_ID] = normalized.id
            }
        }
    }

    suspend fun addImportedServer(node: ZiVpnServerNode) {
        val current = serversFlow.first().toMutableList()
        current.removeAll { it.host == node.host && it.port == node.port && it.isVip }
        current.add(0, node)
        context.ziVpnDataStore.edit { prefs ->
            prefs[KEY_SERVERS_JSON] = serverListAdapter.toJson(current)
            prefs[KEY_SELECTED_SERVER_ID] = node.id
        }
    }

    suspend fun deleteServer(serverId: String) {
        val current = serversFlow.first().filterNot { it.id == serverId }
        context.ziVpnDataStore.edit { prefs ->
            prefs[KEY_SERVERS_JSON] = serverListAdapter.toJson(current)
            if (prefs[KEY_SELECTED_SERVER_ID] == serverId) {
                prefs[KEY_SELECTED_SERVER_ID] = current.firstOrNull()?.id ?: "custom_zivpn"
            }
        }
    }

    suspend fun updateSettings(transform: (VpnSettings) -> VpnSettings) {
        val current = settingsFlow.first()
        val updated = transform(current)
        context.ziVpnDataStore.edit { prefs ->
            prefs[KEY_SETTINGS_JSON] = settingsAdapter.toJson(updated)
        }
    }

    suspend fun refreshServers(): List<ZiVpnServerNode> = withContext(Dispatchers.IO) {
        val existing = serversFlow.first()
        val imported = existing.filter { it.isVip && !it.id.startsWith("sg_hy") && !it.id.startsWith("de_hy") }
        val defaults = defaultPresetServers()
        val merged = (imported + defaults).distinctBy { it.id }

        val updatedList = merged.map { node ->
            val measured = probeTcpLatency(node.host, node.port)
            if (measured > 0) {
                val signal = when {
                    measured < 60 -> 4
                    measured < 120 -> 3
                    measured < 220 -> 2
                    else -> 1
                }
                node.copy(latencyMs = measured, signalStrength = signal)
            } else {
                node
            }
        }

        context.ziVpnDataStore.edit { prefs ->
            prefs[KEY_SERVERS_JSON] = serverListAdapter.toJson(updatedList)
            prefs[KEY_LAST_UPDATE_MS] = System.currentTimeMillis()
        }
        updatedList
    }

    /**
     * Measures real socket connect latency (ms) when host is reachable, returning -1 if offline/unreachable.
     */
    suspend fun probeTcpLatency(host: String, port: Int, timeoutMs: Int = 1800): Int =
        withContext(Dispatchers.IO) {
            if (host.isBlank() || port !in 1..65535) return@withContext -1
            runCatching {
                val start = System.nanoTime()
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(host, port), timeoutMs)
                }
                ((System.nanoTime() - start) / 1_000_000L).toInt().coerceAtLeast(1)
            }.getOrDefault(-1)
        }
}
