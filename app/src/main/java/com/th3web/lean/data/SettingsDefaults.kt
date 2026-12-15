package com.th3web.lean.data

object SettingsDefaults {
    const val SCHEMA_VERSION = 9

    const val SERVICE_MODE = "vpn"
    const val SERVICE_MODE_VPN = "vpn"
    const val SERVICE_MODE_PROXY = "proxy"
    const val SERVICE_MODE_VPN_PROXY = "vpn_proxy"

    const val PROXY_PORT = 2080

    const val PROXY_ALLOW_LAN = false

    const val PROXY_AUTH = true
    const val PROXY_USER = "lean"

    const val LOG_LEVEL = "warn"
    const val IPV6 = false
    const val TUN_STACK = "gvisor"
    const val TUN_MTU = 9_000
    const val WG_MTU = 1_280
    const val SNIFF_ENABLED = true
    const val SNIFF_OVERRIDE_DESTINATION = false
    const val SNIFF_RESOLVE_DESTINATION = false
    const val DNS_ROUTING = true
    const val FAKE_DNS = true
    const val RESET_CONNECTIONS_ON_NETWORK_CHANGE = true

    const val NETWORK_RULES = false

    const val TRAVEL_MODE = false
    const val SUBSCRIPTION_NOTES = true

    const val ROOT_REDIRECT = false

    const val WIFI_PROFILE_ID = ""
    const val MOBILE_PROFILE_ID = ""
    const val ALLOW_INSECURE = false
    const val REMOTE_DNS = "https://dns.google/dns-query"

    const val DIRECT_DNS = "local"
    const val PING_PROTOCOL = "URLTEST"
    const val TEST_URL = "https://connectivitycheck.grapheneos.network/generate_204"
    const val PROFILE_TEST_TIMEOUT_MS = 5_000
    const val ACTIVE_CONNECTION_TEST_TIMEOUT_MS = 3_000
    const val SERVER_DOMAIN_STRATEGY = "auto"

    const val SERVER_DIAL_STRATEGY = "prefer_ipv4"
    const val HYSTERIA2_PORT = 443
    const val HYSTERIA2_HOP_INTERVAL_SECONDS = 10
    const val HYSTERIA2_BANDWIDTH_MBPS = 0

    const val ACCENT_LEGACY_DEFAULT = 0xFFF3F4F7L

    const val THEME_SCHED_FROM = 1_380
    const val THEME_SCHED_TO = 420

    const val ACCENT_CHROMA = 60

    const val SURFACE_TINT = 6

    const val QUICK_PEEK = 3

    const val HOME_BLOCKS = 15

    const val LAT_T1 = 120
    const val LAT_T2 = 250
    const val LAT_T3 = 500

    const val SELECTION_WASH = 10

    const val SERVER_TAG_KINDS = "pst"

    const val BG_IMAGE_DIM = 55

    const val BG_IMAGE_BLUR = 0

    const val BG_IMAGE_SATURATION = 100

    const val BG_IMAGE_ZOOM = 100

    const val BG_IMAGE_ALIGN = "center"

    const val GLASS_TINT = 62

    const val NY_SNOW_DENSITY = 55
    const val NY_SNOW_SIZE = 100
    const val NY_SNOW_SPEED = 100
    const val NY_SNOW_WIND = 35
    const val NY_GARLAND_STYLE = "warm"
    const val NY_GARLAND_MODE = "twinkle"
    const val NY_GARLAND_BRIGHTNESS = 80
}
