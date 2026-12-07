package com.example.data

import android.util.Base64
import org.json.JSONObject
import java.net.URI
import java.net.URLDecoder
import java.util.UUID

object ZiVpnConfigParser {

    /**
     * Parses VIP/custom ZIVPN & Hysteria configs in JSON, URI (zivpn://, hysteria://, hysteria2://, hy2://, udp://),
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
                // Attempt raw base64 decode
                runCatching {
                    val decoded = String(Base64.decode(trimmed, Base64.DEFAULT), Charsets.UTF_8)
                    parse(decoded).getOrThrow()
                }
            }
        }
    }

    private fun parseJson(raw: String): Result<ZiVpnServerNode> = runCatching {
        val obj = JSONObject(raw)
        val serverField = obj.optString("server").ifBlank { obj.optString("host") }
        val (parsedHost, parsedPort) = splitHostPort(serverField, obj.optInt("port", 5667))

        require(parsedHost.isNotBlank()) { "Missing 'server' or 'host' field in JSON config." }
        require(parsedPort in 1..65535) { "Invalid UDP port: $parsedPort" }

        val password = obj.optString("password")
            .ifBlank { obj.optString("auth_str") }
            .ifBlank { obj.optString("auth") }
        val obfs = obj.optString("obfs", "zivpn").ifBlank { "zivpn" }
        val portRange = obj.optString("port_range").ifBlank {
            if (serverField.contains("-") && serverField.contains(":")) {
                serverField.substringAfterLast(":")
            } else {
                "6000-19999"
            }
        }
        val name = obj.optString("name")
            .ifBlank { obj.optString("remarks") }
            .ifBlank { "VIP • $parsedHost" }
        val country = obj.optString("country", "VIP").uppercase().take(2).ifBlank { "VP" }
        val protocolStr = obj.optString("protocol", "UDP").uppercase()
        val protocol = when {
            protocolStr.contains("HYSTERIA") -> TunnelProtocol.HYSTERIA_UDP
            protocolStr.contains("CUSTOM") -> TunnelProtocol.UDP_CUSTOM
            else -> TunnelProtocol.ZIVPN_UDP
        }

        ZiVpnServerNode(
            id = "vip_${UUID.randomUUID().toString().take(8)}",
            name = name,
            countryCode = country,
            flagEmoji = flagForCountry(country),
            host = parsedHost,
            port = parsedPort,
            portRange = portRange,
            password = password,
            obfs = obfs,
            protocol = protocol,
            signalStrength = 4,
            latencyMs = -1,
            isVip = true,
            isCustom = true,
            upMbps = obj.optInt("up_mbps", 100).coerceIn(1, 1000),
            downMbps = obj.optInt("down_mbps", 100).coerceIn(1, 1000)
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
        return JSONObject().apply {
            put("name", node.name)
            put("server", "${node.host}:${node.port}")
            put("port", node.port)
            put("port_range", node.portRange)
            put("auth", node.password)
            put("obfs", node.obfs)
            put("protocol", node.protocol.badge)
            put("up_mbps", node.upMbps)
            put("down_mbps", node.downMbps)
        }.toString(2)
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
