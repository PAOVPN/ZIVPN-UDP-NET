package com.example.data

import android.util.Base64
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.net.URI
import java.net.URLDecoder
import java.util.UUID

object ZiVpnConfigParser {

    @JsonClass(generateAdapter = true)
    internal data class ManifestJsonDto(
        val version: Int = 1,
        val notice: String? = null,
        val servers: List<ServerJsonDto> = emptyList()
    )

    @JsonClass(generateAdapter = true)
    internal data class ServerJsonDto(
        val id: String? = null,
        val name: String? = null,
        val remarks: String? = null,
        val country: String? = null,
        val flag: String? = null,
        val server: String? = null,
        val host: String? = null,
        val port: Int? = null,
        @Json(name = "port_range") val portRange: String? = null,
        val password: String? = null,
        @Json(name = "auth_str") val authStr: String? = null,
        val auth: String? = null,
        val obfs: String? = null,
        val protocol: String? = null,
        @Json(name = "is_locked") val isLocked: Boolean? = null,
        @Json(name = "is_vip") val isVip: Boolean? = null,
        @Json(name = "up_mbps") val upMbps: Int? = null,
        @Json(name = "down_mbps") val downMbps: Int? = null
    )

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val manifestAdapter = moshi.adapter(ManifestJsonDto::class.java)
    private val serverDtoAdapter = moshi.adapter(ServerJsonDto::class.java)
    private val rawMapAdapter = moshi.adapter<Map<String, Any?>>(
        Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
    )

    sealed interface ImportOutcome {
        data class SingleNode(val node: ZiVpnServerNode) : ImportOutcome
        data class Manifest(val payload: ServerManifestPayload) : ImportOutcome
    }

    /**
     * Parses either a full server update manifest JSON (`{"version":1,"notice":"...","servers":[...]}`)
     * or a single VIP/custom config (JSON, zivpn://, hysteria://, hy2://, udp://, host:port@password).
     */
    fun parseAny(rawInput: String): Result<ImportOutcome> {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Config string cannot be empty."))
        }
        if (trimmed.startsWith("{")) {
            val rawMap = runCatching { rawMapAdapter.fromJson(trimmed) }.getOrNull()
            if (rawMap != null && rawMap.containsKey("servers")) {
                return parseManifest(trimmed).map { ImportOutcome.Manifest(it) }
            }
        }
        return parse(trimmed).map { ImportOutcome.SingleNode(it) }
    }

    fun parseManifest(rawInput: String): Result<ServerManifestPayload> = runCatching {
        val dto = manifestAdapter.fromJson(rawInput.trim())
            ?: throw IllegalArgumentException("Invalid manifest JSON.")
        require(dto.servers.isNotEmpty()) { "Manifest 'servers' array cannot be empty." }

        val nodes = dto.servers.map { item ->
            mapServerDto(item, defaultIsVip = false, forceUniqueId = false)
        }
        ServerManifestPayload(
            version = dto.version.coerceAtLeast(1),
            notice = dto.notice?.takeIf { it.isNotBlank() },
            servers = nodes
        )
    }

    /**
     * Parses a single VIP/custom ZIVPN & Hysteria config in JSON, URI (zivpn://, hysteria://, hysteria2://, hy2://, udp://),
     * or delimited host:port@password format.
     */
    fun parse(rawInput: String): Result<ZiVpnServerNode> {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Config string cannot be empty."))
        }

        return when {
            trimmed.startsWith("{") -> parseJson(trimmed)
            trimmed.startsWith("zivpn://", ignoreCase = true) -> parseZiVpnUri(trimmed)
            trimmed.startsWith("hysteria://", ignoreCase = true) ||
                trimmed.startsWith("hysteria2://", ignoreCase = true) ||
                trimmed.startsWith("hy2://", ignoreCase = true) -> parseHysteriaUri(trimmed)
            trimmed.startsWith("udp://", ignoreCase = true) -> parseSimpleUdp(trimmed.removePrefix("udp://"))
            trimmed.contains("@") || trimmed.contains(":") -> parseSimpleUdp(trimmed)
            else -> {
                runCatching {
                    val decoded = String(Base64.decode(trimmed, Base64.DEFAULT), Charsets.UTF_8)
                    parse(decoded).getOrThrow()
                }
            }
        }
    }

    private fun parseJson(raw: String): Result<ZiVpnServerNode> = runCatching {
        val rawMap = rawMapAdapter.fromJson(raw)
        if (rawMap != null && rawMap.containsKey("servers")) {
            return@runCatching parseManifest(raw).getOrThrow().servers.first()
        }
        val dto = serverDtoAdapter.fromJson(raw)
            ?: throw IllegalArgumentException("Invalid server JSON.")
        mapServerDto(dto, defaultIsVip = true, forceUniqueId = true)
    }

    private fun mapServerDto(
        dto: ServerJsonDto,
        defaultIsVip: Boolean,
        forceUniqueId: Boolean
    ): ZiVpnServerNode {
        val serverField = dto.server?.takeIf { it.isNotBlank() } ?: dto.host.orEmpty()
        val (parsedHost, parsedPort) = splitHostPort(serverField, dto.port ?: 5667)

        require(parsedHost.isNotBlank()) { "Missing 'server' or 'host' field in JSON config." }
        require(parsedPort in 1..65535) { "Invalid UDP port: $parsedPort" }

        val password = dto.password?.takeIf { it.isNotBlank() }
            ?: dto.authStr?.takeIf { it.isNotBlank() }
            ?: dto.auth.orEmpty()
        val obfs = dto.obfs?.takeIf { it.isNotBlank() } ?: "zivpn"
        val portRange = dto.portRange?.takeIf { it.isNotBlank() } ?: if (
            serverField.contains("-") && serverField.contains(":")
        ) {
            serverField.substringAfterLast(":")
        } else {
            "6000-19999"
        }
        val name = dto.name?.takeIf { it.isNotBlank() }
            ?: dto.remarks?.takeIf { it.isNotBlank() }
            ?: "VIP • $parsedHost"
        val rawId = dto.id.orEmpty()
        val id = if (!forceUniqueId && rawId.isNotBlank()) {
            rawId
        } else if (!forceUniqueId) {
            "srv_${(name + parsedHost + parsedPort).hashCode().toUInt()}"
        } else {
            "vip_${UUID.randomUUID().toString().take(8)}"
        }
        val country = (dto.country ?: "VIP").uppercase().take(2).ifBlank { "VP" }
        val flagEmoji = dto.flag?.takeIf { it.isNotBlank() } ?: flagForCountry(country)
        val isLocked = dto.isLocked ?: true
        val isVip = dto.isVip ?: (
            defaultIsVip || isLocked ||
                id.contains("vip", ignoreCase = true) ||
                name.contains("vip", ignoreCase = true)
            )
        val protocolStr = (dto.protocol ?: "UDP").uppercase()
        val protocol = when {
            protocolStr.contains("HYSTERIA") -> TunnelProtocol.HYSTERIA_UDP
            protocolStr.contains("CUSTOM") -> TunnelProtocol.UDP_CUSTOM
            else -> TunnelProtocol.ZIVPN_UDP
        }

        return ZiVpnServerNode(
            id = id,
            name = name,
            countryCode = country,
            flagEmoji = flagEmoji,
            host = parsedHost,
            port = parsedPort,
            portRange = portRange,
            password = password,
            obfs = obfs,
            protocol = protocol,
            signalStrength = 4,
            latencyMs = -1,
            isVip = isVip,
            isCustom = defaultIsVip,
            isLocked = isLocked,
            upMbps = (dto.upMbps ?: 100).coerceIn(1, 1000),
            downMbps = (dto.downMbps ?: 100).coerceIn(1, 1000)
        )
    }

    private fun parseZiVpnUri(raw: String): Result<ZiVpnServerNode> = runCatching {
        val payload = raw.substringAfter("://")
        val decoded = runCatching {
            String(Base64.decode(payload.substringBefore("#"), Base64.URL_SAFE or Base64.NO_WRAP), Charsets.UTF_8)
        }.getOrNull()

        if (decoded != null && decoded.trim().startsWith("{")) {
            return parseJson(decoded)
        }
        parseHysteriaUri(raw.replaceFirst("zivpn://", "hysteria://", ignoreCase = true)).getOrThrow()
    }

    private fun parseHysteriaUri(raw: String): Result<ZiVpnServerNode> = runCatching {
        val uri = URI(raw)
        val host = uri.host ?: throw IllegalArgumentException("Missing host in URI.")
        val port = if (uri.port > 0) uri.port else 5667
        val queryMap = parseQuery(uri.rawQuery)
        val password = uri.userInfo?.takeIf { it.isNotBlank() }
            ?: queryMap["auth"]
            ?: queryMap["password"]
            ?: ""
        val obfs = queryMap["obfs-password"] ?: queryMap["obfs"] ?: "zivpn"
        val portRange = queryMap["mport"] ?: queryMap["ports"] ?: "6000-19999"
        val remarks = uri.fragment?.let { URLDecoder.decode(it, "UTF-8") }?.takeIf { it.isNotBlank() }
            ?: "VIP • $host"
        val protocol = if (raw.startsWith("zivpn://", ignoreCase = true)) {
            TunnelProtocol.ZIVPN_UDP
        } else {
            TunnelProtocol.HYSTERIA_UDP
        }

        ZiVpnServerNode(
            id = "vip_${UUID.randomUUID().toString().take(8)}",
            name = remarks,
            countryCode = "VIP",
            flagEmoji = "⚡",
            host = host,
            port = port,
            portRange = portRange,
            password = password,
            obfs = obfs,
            protocol = protocol,
            signalStrength = 4,
            latencyMs = -1,
            isVip = true,
            isCustom = true,
            upMbps = queryMap["upmbps"]?.toIntOrNull() ?: 100,
            downMbps = queryMap["downmbps"]?.toIntOrNull() ?: 100
        )
    }

    private fun parseSimpleUdp(raw: String): Result<ZiVpnServerNode> = runCatching {
        val clean = raw.substringBefore("#").trim()
        val remarks = raw.substringAfter("#", "").trim()
        val (hostPortPart, authPart) = if (clean.contains("@")) {
            val parts = clean.split("@", limit = 2)
            parts[0] to parts[1]
        } else {
            clean to ""
        }
        val colonParts = hostPortPart.split(":")
        val host = colonParts.getOrNull(0)?.trim().orEmpty()
        val port = colonParts.getOrNull(1)?.toIntOrNull() ?: 5667
        val password = authPart.ifBlank { colonParts.getOrNull(2).orEmpty() }

        require(host.isNotBlank()) { "Could not extract server IP or domain." }
        require(port in 1..65535) { "Invalid UDP port number." }

        ZiVpnServerNode(
            id = "vip_${UUID.randomUUID().toString().take(8)}",
            name = remarks.ifBlank { "VIP • $host" },
            countryCode = "VIP",
            flagEmoji = "⚡",
            host = host,
            port = port,
            portRange = "6000-19999",
            password = password,
            obfs = "zivpn",
            protocol = TunnelProtocol.ZIVPN_UDP,
            signalStrength = 4,
            latencyMs = -1,
            isVip = true,
            isCustom = true
        )
    }

    fun exportConfigJson(node: ZiVpnServerNode): String {
        val dto = ServerJsonDto(
            id = node.id,
            name = node.name,
            flag = node.flagEmoji,
            host = node.host,
            port = node.port,
            portRange = node.portRange,
            password = node.password,
            obfs = node.obfs,
            protocol = node.protocol.badge,
            isLocked = node.isLocked
        )
        return serverDtoAdapter.indent("  ").toJson(dto)
    }

    fun exportManifestJson(
        version: Int,
        notice: String?,
        servers: List<ZiVpnServerNode>
    ): String {
        val manifest = ManifestJsonDto(
            version = version.coerceAtLeast(1),
            notice = notice?.takeIf { it.isNotBlank() },
            servers = servers.map { node ->
                ServerJsonDto(
                    id = node.id,
                    name = node.name,
                    flag = node.flagEmoji,
                    host = node.host,
                    port = node.port,
                    portRange = node.portRange.ifBlank { "6000-19999" },
                    password = node.password,
                    obfs = node.obfs.ifBlank { "zivpn" },
                    isLocked = true
                )
            }
        )
        return manifestAdapter.indent("  ").toJson(manifest)
    }

    private fun splitHostPort(serverField: String, fallbackPort: Int): Pair<String, Int> {
        if (!serverField.contains(":")) return serverField.trim() to fallbackPort
        val host = serverField.substringBeforeLast(":").trim(' ', '[', ']')
        val portPart = serverField.substringAfterLast(":").substringBefore("-").toIntOrNull()
        return host to (portPart ?: fallbackPort)
    }

    private fun parseQuery(query: String?): Map<String, String> {
        if (query.isNullOrBlank()) return emptyMap()
        return query.split("&").mapNotNull { pair ->
            val idx = pair.indexOf('=')
            if (idx <= 0) null
            else URLDecoder.decode(pair.substring(0, idx), "UTF-8") to
                URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
        }.toMap()
    }

    fun flagForCountry(code: String): String = when (code.uppercase()) {
        "TH" -> "🇹🇭"
        "SG" -> "🇸🇬"
        "JP" -> "🇯🇵"
        "DE" -> "🇩🇪"
        "US" -> "🇺🇸"
        "MY" -> "🇲🇾"
        "ID" -> "🇮🇩"
        "VN" -> "🇻🇳"
        "GB", "UK" -> "🇬🇧"
        "KR" -> "🇰🇷"
        else -> "⚡"
    }
}
