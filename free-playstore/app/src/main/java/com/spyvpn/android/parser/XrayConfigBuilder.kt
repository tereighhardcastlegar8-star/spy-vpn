package com.spyvpn.android.parser

import com.spyvpn.android.model.AppSettings
import com.spyvpn.android.model.ProxyProfile
import com.spyvpn.android.model.ProxyProtocol
import com.spyvpn.android.model.RoutingMode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

object XrayConfigBuilder {

    private val json = Json { prettyPrint = false }

    fun build(profile: ProxyProfile, settings: AppSettings): String {
        val root = buildJsonObject {
            putJsonObject("log") {
                put("loglevel", "warning")
            }
            putJsonObject("stats") {}
            putJsonObject("policy") {
                putJsonObject("system") {
                    put("statsOutboundUplink", true)
                    put("statsOutboundDownlink", true)
                }
            }
            putJsonObject("dns") {
                put("queryStrategy", "UseIPv4")
                put("disableCache", false)
                putJsonArray("servers") {
                    add(JsonPrimitive(settings.primaryDns.ifBlank { "1.1.1.1" }))
                    add(JsonPrimitive(settings.secondaryDns.ifBlank { "8.8.8.8" }))
                }
            }
            putJsonArray("inbounds") {
                add(buildTunInbound(settings))
            }
            putJsonArray("outbounds") {
                add(buildProxyOutbound(profile, settings))
                add(buildDirectOutbound())
                add(buildBlockOutbound())
            }
            put("routing", buildRouting(settings))
        }
        return json.encodeToString(JsonObject.serializer(), root)
    }

    private fun buildTunInbound(settings: AppSettings): JsonObject = buildJsonObject {
        put("tag", "tun")
        put("protocol", "tun")
        putJsonObject("settings") {
            put("name", "xray0")
            put("MTU", settings.mtu.coerceIn(1280, 1500))
            put("userLevel", 0)
        }
        putJsonObject("sniffing") {
            put("enabled", true)
            put("routeOnly", true)
            putJsonArray("destOverride") {
                add(JsonPrimitive("http"))
                add(JsonPrimitive("tls"))
                add(JsonPrimitive("quic"))
            }
        }
    }

    private fun buildProxyOutbound(profile: ProxyProfile, settings: AppSettings): JsonObject =
        buildJsonObject {
            put("tag", "proxy")
            when (profile.protocol) {
                ProxyProtocol.VLESS -> {
                    put("protocol", "vless")
                    putJsonObject("settings") {
                        put("address", profile.address)
                        put("port", profile.port)
                        put("id", profile.uuidOrPassword)
                        put("encryption", "none")
                        if (profile.flow.isNotBlank()) {
                            put("flow", profile.flow)
                        }
                    }
                    put("streamSettings", buildStreamSettings(profile, settings))
                }

                ProxyProtocol.VMESS -> {
                    put("protocol", "vmess")
                    putJsonObject("settings") {
                        put("address", profile.address)
                        put("port", profile.port)
                        put("id", profile.uuidOrPassword)
                        put("security", "auto")
                    }
                    put("streamSettings", buildStreamSettings(profile, settings))
                }

                ProxyProtocol.TROJAN -> {
                    put("protocol", "trojan")
                    putJsonObject("settings") {
                        put("address", profile.address)
                        put("port", profile.port)
                        put("password", profile.uuidOrPassword)
                    }
                    put("streamSettings", buildStreamSettings(profile, settings))
                }

                ProxyProtocol.SHADOWSOCKS -> {
                    put("protocol", "shadowsocks")
                    putJsonObject("settings") {
                        put("address", profile.address)
                        put("port", profile.port)
                        put("method", profile.method.ifBlank { "aes-256-gcm" })
                        put("password", profile.uuidOrPassword)
                    }
                }

                ProxyProtocol.HYSTERIA2, ProxyProtocol.TUIC -> {
                    put("protocol", "hysteria")
                    putJsonObject("settings") {
                        put("version", 2)
                        put("address", profile.address)
                        put("port", profile.port)
                    }
                    put("streamSettings", buildJsonObject {
                        put("network", "hysteria")
                        putJsonObject("hysteriaSettings") {
                            put("version", 2)
                            put("auth", profile.uuidOrPassword)
                        }
                        put("security", "tls")
                        putJsonObject("tlsSettings") {
                            put("serverName", profile.sni.ifBlank { profile.address })
                            putJsonArray("alpn") { add(JsonPrimitive("h3")) }
                        }
                    })
                }
            }
        }

    private fun buildStreamSettings(profile: ProxyProfile, settings: AppSettings): JsonObject = buildJsonObject {
        val net = profile.network.lowercase().ifBlank { "tcp" }
        put("network", net)

        when (net) {
            "ws" -> {
                putJsonObject("wsSettings") {
                    if (profile.path.isNotBlank()) put("path", profile.path)
                    if (profile.host.isNotBlank()) {
                        put("host", profile.host)
                    }
                }
            }
            "grpc" -> {
                putJsonObject("grpcSettings") {
                    if (profile.path.isNotBlank()) put("serviceName", profile.path)
                }
            }
            "httpupgrade" -> {
                putJsonObject("httpupgradeSettings") {
                    if (profile.path.isNotBlank()) put("path", profile.path)
                    if (profile.host.isNotBlank()) put("host", profile.host)
                }
            }
            "xhttp", "splithttp" -> {
                putJsonObject("xhttpSettings") {
                    if (profile.path.isNotBlank()) put("path", profile.path)
                    if (profile.host.isNotBlank()) put("host", profile.host)
                }
            }
        }

        val sec = profile.security.lowercase().ifBlank { "none" }
        put("security", sec)
        if (sec == "tls") {
            putJsonObject("tlsSettings") {
                val serverName = profile.sni.ifBlank { profile.host.ifBlank { profile.address } }
                if (serverName.isNotBlank()) put("serverName", serverName)
                if (profile.fingerprint.isNotBlank()) put("fingerprint", profile.fingerprint)
                if (profile.alpn.isNotBlank()) {
                    put("alpn", JsonArray(profile.alpn.split(",").map { JsonPrimitive(it.trim()) }))
                }
            }
        } else if (sec == "reality") {
            putJsonObject("realitySettings") {
                put("serverName", profile.sni.ifBlank { profile.address })
                put("fingerprint", profile.fingerprint.ifBlank { "chrome" })
                put("publicKey", profile.publicKey)
                put("shortId", profile.shortId)
                put("spiderX", "/")
            }
        }

        putJsonObject("sockopt") {
            put("tcpKeepAliveInterval", settings.tcpKeepAliveSec.coerceIn(5, 60))
            put("tcpFastOpen", true)
            put("domainStrategy", "UseIPv4")
        }
    }

    private fun buildDirectOutbound(): JsonObject = buildJsonObject {
        put("tag", "direct")
        put("protocol", "freedom")
        putJsonObject("settings") {
            put("domainStrategy", "UseIP")
        }
    }

    private fun buildBlockOutbound(): JsonObject = buildJsonObject {
        put("tag", "block")
        put("protocol", "blackhole")
    }

    private fun buildRouting(settings: AppSettings): JsonObject = buildJsonObject {
        put("domainStrategy", "IPIfNonMatch")
        putJsonArray("rules") {
            if (settings.blockAds) {
                add(buildJsonObject {
                    put("type", "field")
                    put("outboundTag", "block")
                    put("domain", JsonArray(com.spyvpn.android.model.SocialAppsPresets.adDomains.map { JsonPrimitive(it) }))
                })
            }
            when (settings.routingMode) {
                RoutingMode.SOCIAL_ONLY -> {
                    add(buildJsonObject {
                        put("type", "field")
                        put("outboundTag", "proxy")
                        put("domain", JsonArray(com.spyvpn.android.model.SocialAppsPresets.domains.map { JsonPrimitive(it) }))
                    })
                    add(buildJsonObject {
                        put("type", "field")
                        put("outboundTag", "proxy")
                        put("ip", JsonArray(com.spyvpn.android.model.SocialAppsPresets.telegramCidrs.map { JsonPrimitive(it) }))
                    })
                    add(buildJsonObject {
                        put("type", "field")
                        put("outboundTag", "direct")
                        putJsonArray("network") {
                            add(JsonPrimitive("tcp"))
                            add(JsonPrimitive("udp"))
                        }
                    })
                }
                RoutingMode.BYPASS_LAN -> {
                    add(buildJsonObject {
                        put("type", "field")
                        put("outboundTag", "direct")
                        putJsonArray("ip") {
                            add(JsonPrimitive("10.0.0.0/8"))
                            add(JsonPrimitive("172.16.0.0/12"))
                            add(JsonPrimitive("192.168.0.0/16"))
                            add(JsonPrimitive("127.0.0.0/8"))
                            add(JsonPrimitive("169.254.0.0/16"))
                        }
                    })
                    add(buildJsonObject {
                        put("type", "field")
                        put("outboundTag", "proxy")
                        putJsonArray("network") {
                            add(JsonPrimitive("tcp"))
                            add(JsonPrimitive("udp"))
                        }
                    })
                }
                RoutingMode.GLOBAL, RoutingMode.CUSTOM -> {
                    add(buildJsonObject {
                        put("type", "field")
                        put("outboundTag", "proxy")
                        putJsonArray("network") {
                            add(JsonPrimitive("tcp"))
                            add(JsonPrimitive("udp"))
                        }
                    })
                }
            }
        }
    }
}
