package com.example.data

import android.annotation.SuppressLint
import android.content.Context
import android.provider.Settings
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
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
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetSocketAddress
import java.net.Socket
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.TimeUnit

private val Context.ziVpnDataStore: DataStore<Preferences> by preferencesDataStore(name = "zivpn_udp_prefs")

class ZiVpnPreferencesRepository(private val context: Context) {

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val serverListType = Types.newParameterizedType(List::class.java, ZiVpnServerNode::class.java)
    private val serverListAdapter = moshi.adapter<List<ZiVpnServerNode>>(serverListType)
    private val settingsAdapter = moshi.adapter(VpnSettings::class.java)

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    companion object {
        const val OFFICIAL_CONFIG_URL =
            "https://raw.githubusercontent.com/PAOVPN/ZIVPN-UDP-NET/main/config.json"

        private val KEY_SELECTED_SERVER_ID = stringPreferencesKey("selected_server_id")
        private val KEY_SERVERS_JSON = stringPreferencesKey("servers_json")
        private val KEY_CUSTOM_SERVERS_JSON = stringPreferencesKey("custom_servers_json")
        private val KEY_SETTINGS_JSON = stringPreferencesKey("settings_json")
        private val KEY_DEVICE_ID = stringPreferencesKey("device_id")
        private val KEY_LAST_UPDATE_MS = longPreferencesKey("last_update_ms")
        private val KEY_REMOTE_NOTICE = stringPreferencesKey("remote_notice")
        private val KEY_CONFIG_VERSION = intPreferencesKey("config_version")

        fun defaultPresetServers(): List<ZiVpnServerNode> = listOf(
            ZiVpnServerNode(
                id = "sg_vip_1",
                name = "Singapore VIP 1 (Gaming)",
                countryCode = "SG",
                flagEmoji = "🇸🇬",
                host = "vps.hiinternetvps.xyz",
                port = 5667,
                portRange = "6000-19999",
                password = "your_secret_password",
                obfs = "zivpn",
                protocol = TunnelProtocol.ZIVPN_UDP,
                signalStrength = 4,
                latencyMs = 26,
                isVip = true,
                isLocked = true
            ),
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
                isVip = false,
                isLocked = true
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
                isVip = true,
                isLocked = true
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
                isVip = false,
                isLocked = true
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
                isVip = false,
                isLocked = true
            )
        )

        val DEFAULT_ANNOUNCEMENTS = listOf(
            AnnouncementNotice(
                id = "promo_v1",
                badge = "V1 UPDATE",
                message = "ဆာဗာအသစ်များ Update လုပ်ပြီးပါပြီ (Version 1)"
            ),
            AnnouncementNotice(
                id = "promo_1",
                badge = "OFFICIAL",
                message = "ZIVPN UDP & Hysteria protected nodes ready — tap Update Servers anytime for latest routes."
            )
        )
    }

    val serversFlow: Flow<List<ZiVpnServerNode>> = context.ziVpnDataStore.data.map { prefs ->
        val officialRaw = prefs[KEY_SERVERS_JSON]
        val officialParsed = officialRaw?.let { runCatching { serverListAdapter.fromJson(it) }.getOrNull() }
        val officialList = if (officialParsed.isNullOrEmpty()) {
            defaultPresetServers()
        } else {
            officialParsed.map { it.copy(isLocked = true) }
        }

        val customRaw = prefs[KEY_CUSTOM_SERVERS_JSON]
        val customList = customRaw?.let { runCatching { serverListAdapter.fromJson(it) }.getOrNull() }
            .orEmpty()
            .map { it.copy(isCustom = true, isLocked = true) }

        if (customList.isEmpty()) {
            officialList
        } else {
            val customIds = customList.map { it.id }.toSet()
            officialList.filterNot { it.id in customIds } + customList
        }
    }

    val selectedServerIdFlow: Flow<String> = context.ziVpnDataStore.data.map { prefs ->
        prefs[KEY_SELECTED_SERVER_ID] ?: "sg_vip_1"
    }

    val settingsFlow: Flow<VpnSettings> = context.ziVpnDataStore.data.map { prefs ->
        val raw = prefs[KEY_SETTINGS_JSON]
        raw?.let { runCatching { settingsAdapter.fromJson(it) }.getOrNull() } ?: VpnSettings()
    }

    val announcementsFlow: Flow<List<AnnouncementNotice>> = context.ziVpnDataStore.data.map { prefs ->
        val remoteNotice = prefs[KEY_REMOTE_NOTICE]
        val version = prefs[KEY_CONFIG_VERSION] ?: 1
        if (!remoteNotice.isNullOrBlank()) {
            listOf(
                AnnouncementNotice(
                    id = "remote_notice_v$version",
                    badge = "V$version UPDATE",
                    message = remoteNotice
                )
            ) + DEFAULT_ANNOUNCEMENTS.drop(1)
        } else {
            DEFAULT_ANNOUNCEMENTS
        }
    }

    val configVersionFlow: Flow<Int> = context.ziVpnDataStore.data.map { prefs ->
        prefs[KEY_CONFIG_VERSION] ?: 1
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

    suspend fun saveCustomServer(node: ZiVpnServerNode, selectAfterSave: Boolean = true) {
        val sanitized = node.copy(
            isCustom = true,
            isLocked = true
        )
        context.ziVpnDataStore.edit { prefs ->
            val existing = prefs[KEY_CUSTOM_SERVERS_JSON]
                ?.let { runCatching { serverListAdapter.fromJson(it) }.getOrNull() }
                .orEmpty()
                .toMutableList()
            val idx = existing.indexOfFirst { it.id == sanitized.id }
            if (idx >= 0) {
                existing[idx] = sanitized
            } else {
                existing.add(0, sanitized)
            }
            prefs[KEY_CUSTOM_SERVERS_JSON] = serverListAdapter.toJson(existing)
            if (selectAfterSave) {
                prefs[KEY_SELECTED_SERVER_ID] = sanitized.id
            }
        }
    }

    suspend fun deleteCustomServer(serverId: String) {
        context.ziVpnDataStore.edit { prefs ->
            val existing = prefs[KEY_CUSTOM_SERVERS_JSON]
                ?.let { runCatching { serverListAdapter.fromJson(it) }.getOrNull() }
                .orEmpty()
            val updated = existing.filterNot { it.id == serverId }
            prefs[KEY_CUSTOM_SERVERS_JSON] = serverListAdapter.toJson(updated)
        }
    }

    suspend fun updateSettings(transform: (VpnSettings) -> VpnSettings) {
        val current = settingsFlow.first()
        val updated = transform(current)
        context.ziVpnDataStore.edit { prefs ->
            prefs[KEY_SETTINGS_JSON] = settingsAdapter.toJson(updated)
        }
    }

    data class RefreshResult(
        val servers: List<ZiVpnServerNode>,
        val remoteFetched: Boolean,
        val version: Int,
        val notice: String?
    )

    suspend fun refreshServers(): RefreshResult = withContext(Dispatchers.IO) {
        val currentSelectedId = selectedServerIdFlow.first()
        val existingServers = serversFlow.first()
        val existingVersion = configVersionFlow.first()

        val fetchedManifest = fetchRemoteManifest(OFFICIAL_CONFIG_URL)
        val remoteFetched = fetchedManifest != null
        val activeVersion = fetchedManifest?.version ?: existingVersion
        val activeNotice = fetchedManifest?.notice

        val baseList: List<ZiVpnServerNode> = if (fetchedManifest != null) {
            fetchedManifest.servers.map { it.copy(isLocked = true) }
        } else {
            existingServers.ifEmpty { defaultPresetServers() }.map { it.copy(isLocked = true) }
        }

        val updatedList = baseList.map { node ->
            val measured = probeTcpLatency(node.host, node.port)
            if (measured > 0) {
                val signal = when {
                    measured < 60 -> 4
                    measured < 120 -> 3
                    measured < 220 -> 2
                    else -> 1
                }
                node.copy(latencyMs = measured, signalStrength = signal, isLocked = true)
            } else {
                node.copy(isLocked = true)
            }
        }

        context.ziVpnDataStore.edit { prefs ->
            prefs[KEY_SERVERS_JSON] = serverListAdapter.toJson(updatedList)
            prefs[KEY_LAST_UPDATE_MS] = System.currentTimeMillis()
            if (remoteFetched) {
                prefs[KEY_CONFIG_VERSION] = activeVersion
                if (!activeNotice.isNullOrBlank()) {
                    prefs[KEY_REMOTE_NOTICE] = activeNotice
                }
                if (updatedList.none { it.id == currentSelectedId } && updatedList.isNotEmpty()) {
                    prefs[KEY_SELECTED_SERVER_ID] = updatedList.first().id
                }
            }
        }

        if (remoteFetched) {
            updateSettings { it.copy(configVersion = activeVersion, remoteConfigUrl = OFFICIAL_CONFIG_URL) }
        }

        RefreshResult(
            servers = updatedList,
            remoteFetched = remoteFetched,
            version = activeVersion,
            notice = activeNotice
        )
    }

    private fun fetchRemoteManifest(url: String): ServerManifestPayload? = runCatching {
        val req = Request.Builder()
            .url(url.trim())
            .header("Accept", "application/json")
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@runCatching null
            val body = resp.body?.string() ?: return@runCatching null
            ZiVpnConfigParser.parseManifest(body).getOrNull()
        }
    }.getOrNull()

    suspend fun probeTcpLatency(host: String, port: Int, timeoutMs: Int = 1500): Int =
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
