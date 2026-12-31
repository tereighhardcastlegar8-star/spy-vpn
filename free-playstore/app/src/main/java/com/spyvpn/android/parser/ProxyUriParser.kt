package com.spyvpn.android.parser

import com.spyvpn.android.model.ProxyProfile
import com.spyvpn.android.model.ProxyProtocol
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Base64

object ProxyUriParser {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    data class UserInfoMeta(
        val uploadBytes: Long = 0L,
        val downloadBytes: Long = 0L,
        val totalBytes: Long = 0L,
        val expireTimestampSec: Long = 0L
    )

    fun parseSubscriptionPayload(rawBody: String, subscriptionId: String? = null): List<ProxyProfile> {
        val trimmed = rawBody.trim()
        if (trimmed.isEmpty()) return emptyList()

        val decoded = if (looksLikeProxyLines(trimmed)) {
            trimmed
        } else {
            decodeBase64Safe(trimmed) ?: trimmed
        }

        return decoded
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") && !it.startsWith("//") }
            .mapNotNull { line -> parseSingleUri(line, subscriptionId) }
            .toList()
    }

    fun parseSingleUri(rawUri: String, subscriptionId: String? = null): ProxyProfile? {
        val uriStr = rawUri.trim()
        if (uriStr.isEmpty()) return null
        return runCatching {
            when {
                uriStr.startsWith("vless://", ignoreCase = true) -> parseVless(uriStr, subscriptionId)
                uriStr.startsWith("vmess://", ignoreCase = true) -> parseVmess(uriStr, subscriptionId)
                uriStr.startsWith("trojan://", ignoreCase = true) -> parseTrojan(uriStr, subscriptionId)
                uriStr.startsWith("ss://", ignoreCase = true) -> parseShadowsocks(uriStr, subscriptionId)
                uriStr.startsWith("hysteria2://", ignoreCase = true) ||
                    uriStr.startsWith("hy2://", ignoreCase = true) -> parseHysteria2(uriStr, subscriptionId)
                uriStr.startsWith("tuic://", ignoreCase = true) -> parseTuic(uriStr, subscriptionId)
                else -> null
            }
        }.getOrNull()
    }

    fun parseUserInfoHeader(headerValue: String?): UserInfoMeta {
        if (headerValue.isNullOrBlank()) return UserInfoMeta()
        var upload = 0L
        var download = 0L
        var total = 0L
        var expire = 0L
        headerValue.split(";").forEach { part ->
            val kv = part.trim().split("=", limit = 2)
            if (kv.size == 2) {
                val value = kv[1].trim().toLongOrNull() ?: 0L
                when (kv[0].trim().lowercase()) {
                    "upload" -> upload = value
                    "download" -> download = value
                    "total" -> total = value
                    "expire" -> expire = value
                }
            }
        }
        return UserInfoMeta(upload, download, total, expire)
    }

    private fun parseVless(uriStr: String, subscriptionId: String?): ProxyProfile? {
        val uri = URI(uriStr)
        val host = uri.host ?: return null
        val port = if (uri.port > 0) uri.port else 443
        val uuid = uri.userInfo ?: return null
        val params = parseQueryParams(uri.rawQuery)
        val remarks = decodeUrl(uri.rawFragment).ifBlank { "$host:$port" }

        return ProxyProfile(
            name = remarks,
            protocol = ProxyProtocol.VLESS,
            address = host,
            port = port,
            uuidOrPassword = uuid,
            network = params["type"] ?: "tcp",
            security = params["security"] ?: "none",
            sni = params["sni"] ?: "",
            host = params["host"] ?: "",
            path = params["path"] ?: "",
            fingerprint = params["fp"] ?: "",
            publicKey = params["pbk"] ?: "",
            shortId = params["sid"] ?: "",
            flow = params["flow"] ?: "",
            alpn = params["alpn"] ?: "",
            rawUri = uriStr,
            subscriptionId = subscriptionId
        )
    }

    private fun parseVmess(uriStr: String, subscriptionId: String?): ProxyProfile? {
        val payload = uriStr.substringAfter("://").trim()
        val decoded = decodeBase64Safe(payload) ?: return null
        val obj = json.parseToJsonElement(decoded).jsonObject
        val address = obj["add"]?.jsonPrimitive?.content ?: return null
        val port = obj["port"]?.jsonPrimitive?.content?.toIntOrNull() ?: 443
        val uuid = obj["id"]?.jsonPrimitive?.content ?: return null
        val ps = obj["ps"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: "$address:$port"

        return ProxyProfile(
            name = ps,
            protocol = ProxyProtocol.VMESS,
            address = address,
            port = port,
            uuidOrPassword = uuid,
            network = obj["net"]?.jsonPrimitive?.content ?: "tcp",
            security = obj["tls"]?.jsonPrimitive?.content?.ifBlank { "none" } ?: "none",
            sni = obj["sni"]?.jsonPrimitive?.content ?: "",
            host = obj["host"]?.jsonPrimitive?.content ?: "",
            path = obj["path"]?.jsonPrimitive?.content ?: "",
            fingerprint = obj["fp"]?.jsonPrimitive?.content ?: "",
            alpn = obj["alpn"]?.jsonPrimitive?.content ?: "",
            rawUri = uriStr,
            subscriptionId = subscriptionId
        )
    }

    private fun parseTrojan(uriStr: String, subscriptionId: String?): ProxyProfile? {
        val uri = URI(uriStr)
        val host = uri.host ?: return null
        val port = if (uri.port > 0) uri.port else 443
        val password = uri.userInfo ?: return null
        val params = parseQueryParams(uri.rawQuery)
        val remarks = decodeUrl(uri.rawFragment).ifBlank { "$host:$port" }

        return ProxyProfile(
            name = remarks,
            protocol = ProxyProtocol.TROJAN,
            address = host,
            port = port,
            uuidOrPassword = password,
            network = params["type"] ?: "tcp",
            security = params["security"] ?: "tls",
            sni = params["sni"] ?: host,
            host = params["host"] ?: "",
            path = params["path"] ?: "",
            fingerprint = params["fp"] ?: "",
            alpn = params["alpn"] ?: "",
            rawUri = uriStr,
            subscriptionId = subscriptionId
        )
    }

    private fun parseShadowsocks(uriStr: String, subscriptionId: String?): ProxyProfile? {
        val withoutScheme = uriStr.substringAfter("://")
        val fragmentPart = withoutScheme.substringAfter("#", "")
        val mainPart = withoutScheme.substringBefore("#").substringBefore("?")
        val remarks = decodeUrl(fragmentPart)

        val userInfo: String
        val hostPort: String
        if (mainPart.contains("@")) {
            val rawUser = mainPart.substringBefore("@")
            userInfo = decodeBase64Safe(rawUser) ?: rawUser
            hostPort = mainPart.substringAfter("@")
        } else {
            val decoded = decodeBase64Safe(mainPart) ?: return null
            if (!decoded.contains("@")) return null
            userInfo = decoded.substringBefore("@")
            hostPort = decoded.substringAfter("@")
        }

        val method = userInfo.substringBefore(":", "aes-256-gcm")
        val password = userInfo.substringAfter(":", "")
        val host = hostPort.substringBeforeLast(":")
        val port = hostPort.substringAfterLast(":").toIntOrNull() ?: return null

        return ProxyProfile(
            name = remarks.ifBlank { "$host:$port" },
            protocol = ProxyProtocol.SHADOWSOCKS,
            address = host,
            port = port,
            uuidOrPassword = password,
            method = method,
            network = "tcp",
            security = "none",
            rawUri = uriStr,
            subscriptionId = subscriptionId
        )
    }

    private fun parseHysteria2(uriStr: String, subscriptionId: String?): ProxyProfile? {
        val normalized = if (uriStr.startsWith("hy2://", ignoreCase = true)) {
            "hysteria2://" + uriStr.substringAfter("://")
        } else uriStr
        val uri = URI(normalized)
        val host = uri.host ?: return null
        val port = if (uri.port > 0) uri.port else 443
        val auth = uri.userInfo ?: ""
        val params = parseQueryParams(uri.rawQuery)
        val remarks = decodeUrl(uri.rawFragment).ifBlank { "$host:$port" }

        return ProxyProfile(
            name = remarks,
            protocol = ProxyProtocol.HYSTERIA2,
            address = host,
            port = port,
            uuidOrPassword = auth,
            network = "udp",
            security = "tls",
            sni = params["sni"] ?: host,
            alpn = params["alpn"] ?: "h3",
            rawUri = uriStr,
            subscriptionId = subscriptionId
        )
    }

    private fun parseTuic(uriStr: String, subscriptionId: String?): ProxyProfile? {
        val uri = URI(uriStr)
        val host = uri.host ?: return null
        val port = if (uri.port > 0) uri.port else 443
        val auth = uri.userInfo ?: ""
        val params = parseQueryParams(uri.rawQuery)
        val remarks = decodeUrl(uri.rawFragment).ifBlank { "$host:$port" }

        return ProxyProfile(
            name = remarks,
            protocol = ProxyProtocol.TUIC,
            address = host,
            port = port,
            uuidOrPassword = auth,
            network = "udp",
            security = "tls",
            sni = params["sni"] ?: host,
            alpn = params["alpn"] ?: "h3",
            rawUri = uriStr,
            subscriptionId = subscriptionId
        )
    }

    private fun looksLikeProxyLines(text: String): Boolean {
        val prefixes = listOf("vless://", "vmess://", "trojan://", "ss://", "hysteria2://", "hy2://", "tuic://")
        return prefixes.any { text.contains(it, ignoreCase = true) }
    }

    private fun parseQueryParams(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        return rawQuery.split("&")
            .mapNotNull { pair ->
                val idx = pair.indexOf('=')
                if (idx <= 0) null
                else decodeUrl(pair.substring(0, idx)) to decodeUrl(pair.substring(idx + 1))
            }
            .toMap()
    }

    private fun decodeUrl(value: String?): String {
        if (value.isNullOrBlank()) return ""
        return runCatching {
            URLDecoder.decode(value, StandardCharsets.UTF_8.name())
        }.getOrDefault(value)
    }

    private fun decodeBase64Safe(input: String): String? {
        val cleaned = input.trim().replace("\n", "").replace("\r", "")
        if (cleaned.isEmpty()) return null
        val padded = when (cleaned.length % 4) {
            2 -> "$cleaned=="
            3 -> "$cleaned="
            else -> cleaned
        }
        return runCatching {
            val bytes = if (padded.contains('-') || padded.contains('_')) {
                Base64.getUrlDecoder().decode(padded)
            } else {
                Base64.getDecoder().decode(padded)
            }
            String(bytes, StandardCharsets.UTF_8)
        }.getOrNull()
    }
}
