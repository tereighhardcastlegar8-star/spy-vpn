package com.spyvpn.android.network

/**
 * Remote VPS subscription configuration for Spy VPN Free.
 *
 * Host a subscription text/base64 file on your VPS (e.g. via Nginx or 3x-ui):
 *   https://your-vps-domain.com/sub/free-servers.txt
 * and update [DEFAULT_VPS_SUB_URL] before building your Google Play release.
 */
object VpsConfig {
    const val DEFAULT_VPS_SUB_NAME = "Spy VPN Free VPS"

    // Replace with your own VPS subscription URL (supports plain vless:// lines or base64)
    const val DEFAULT_VPS_SUB_URL = "https://raw.githubusercontent.com/tereighhardcastlegar8-star/spy-vpn/main/free-servers.txt"

    const val PRIVACY_POLICY_URL = "https://github.com/tereighhardcastlegar8-star/spy-vpn/blob/main/PRIVACY_POLICY.md"
}
