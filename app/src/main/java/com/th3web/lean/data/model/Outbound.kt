package com.th3web.lean.data.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Immutable
@Serializable
sealed class Outbound {
    abstract val server: String
    abstract val serverPort: Int

    abstract val protocol: String

    @Serializable
    @SerialName("vless")
    data class Vless(
        override val server: String,
        override val serverPort: Int,
        val uuid: String,
        val flow: String = "",
        val network: String = "tcp",
        val encryption: String = "none",
        val tls: TlsSettings? = null,
        val transport: TransportSettings? = null,
    ) : Outbound() {
        override val protocol get() = "VLESS"
    }

    @Serializable
    @SerialName("vmess")
    data class Vmess(
        override val server: String,
        override val serverPort: Int,
        val uuid: String,
        val alterId: Int = 0,
        val security: String = "auto",
        val network: String = "tcp",
        val tls: TlsSettings? = null,
        val transport: TransportSettings? = null,
    ) : Outbound() {
        override val protocol get() = "VMess"
    }

    @Serializable
    @SerialName("trojan")
    data class Trojan(
        override val server: String,
        override val serverPort: Int,
        val password: String,
        val network: String = "tcp",
        val tls: TlsSettings? = null,
        val transport: TransportSettings? = null,
    ) : Outbound() {
        override val protocol get() = "Trojan"
    }

    @Serializable
    @SerialName("shadowsocks")
    data class Shadowsocks(
        override val server: String,
        override val serverPort: Int,
        val method: String,
        val password: String,
        val plugin: String = "",
        val pluginOpts: String = "",
    ) : Outbound() {
        override val protocol get() = "Shadowsocks"
    }

    @Serializable
    @SerialName("hysteria2")
    data class Hysteria2(
        override val server: String,
        override val serverPort: Int,
        val password: String,
        val obfsType: String = "",
        val obfsPassword: String = "",
        val tls: TlsSettings? = null,
    ) : Outbound() {
        override val protocol get() = "Hysteria2"
    }

    @Serializable
    @SerialName("hysteria")
    data class Hysteria(
        override val server: String,
        override val serverPort: Int,
        val authStr: String = "",
        val upMbps: Int = 0,
        val downMbps: Int = 0,
        val obfs: String = "",
        val serverPorts: List<String> = emptyList(),
        val tls: TlsSettings? = null,
    ) : Outbound() {
        override val protocol get() = "Hysteria"
    }

    @Serializable
    @SerialName("tuic")
    data class Tuic(
        override val server: String,
        override val serverPort: Int,
        val uuid: String,
        val password: String,
        val congestionControl: String = "bbr",
        val udpRelayMode: String = "native",
        val tls: TlsSettings? = null,
    ) : Outbound() {
        override val protocol get() = "TUIC"
    }

    @Serializable
    @SerialName("wireguard")
    data class WireGuard(
        override val server: String,
        override val serverPort: Int,
        val privateKey: String,
        val peerPublicKey: String,
        val preSharedKey: String = "",
        val localAddresses: List<String> = emptyList(),
        val dnsServers: List<String> = emptyList(),
        val allowedIps: List<String> = listOf("0.0.0.0/0", "::/0"),
        val persistentKeepalive: Int = 0,
        val mtu: Int = 0,
        val reserved: List<Int> = emptyList(),
        val awg: AmneziaParams? = null,
        val amneziaUnsupported: Boolean = false,
    ) : Outbound() {
        override val protocol get() = if (awg != null) "AmneziaWG" else "WireGuard"
    }

    @Serializable
    @SerialName("naive")
    data class Naive(
        override val server: String,
        override val serverPort: Int = 443,
        val proto: String = "https",
        val username: String = "",
        val password: String = "",
        val sni: String = "",
        val certificates: String = "",
        val extraHeaders: String = "",
        val insecureConcurrency: Int = 0,
    ) : Outbound() {
        override val protocol get() = "NaiveProxy"
    }

    @Serializable
    @SerialName("mieru")
    data class Mieru(
        override val server: String,
        override val serverPort: Int,
        val transport: String = "TCP",
        val username: String = "",
        val password: String = "",
        val mtu: Int = 1400,
    ) : Outbound() {
        override val protocol get() = "Mieru"
    }

    @Serializable
    @SerialName("olcrtc")
    data class Olcrtc(
        override val server: String,
        override val serverPort: Int = 443,
        val provider: String = "jitsi",
        val transport: String = "datachannel",
        val roomId: String = "",
        val key: String = "",
        val options: Map<String, String> = emptyMap(),
    ) : Outbound() {
        override val protocol get() = "olcRTC"
    }

    @Serializable
    @SerialName("auto")
    data class Auto(
        val nodes: List<AutoNode>,
        val strategy: String = "leastPing",
        val probeUrl: String = "",
        val probeInterval: String = "",
    ) : Outbound() {
        override val server: String get() = nodes.firstOrNull()?.outbound?.server.orEmpty()
        override val serverPort: Int get() = nodes.firstOrNull()?.outbound?.serverPort ?: 0
        override val protocol get() = "Auto"
    }
}

@Immutable
@Serializable
data class AutoNode(
    val name: String,
    val outbound: Outbound,
)

@Serializable
data class AmneziaParams(
    val jc: Int = 0,
    val jmin: Int = 0,
    val jmax: Int = 0,
    val s1: Int = 0,
    val s2: Int = 0,
    val s3: Int = 0,
    val s4: Int = 0,
    val h1: String = "",
    val h2: String = "",
    val h3: String = "",
    val h4: String = "",
    val i1: String = "",
    val i2: String = "",
    val i3: String = "",
    val i4: String = "",
    val i5: String = "",
)

@Serializable
data class TlsSettings(
    val enabled: Boolean = true,
    val serverName: String = "",
    val insecure: Boolean = false,
    val alpn: List<String> = emptyList(),
    val utlsFingerprint: String = "",
    val reality: RealitySettings? = null,
)

@Serializable
data class RealitySettings(
    val publicKey: String,
    val shortId: String = "",
    val spiderX: String = "",
)

@Serializable
data class TransportSettings(
    val type: String,
    val path: String = "",
    val host: String = "",
    val serviceName: String = "",
    val mode: String = "",
    val extra: String = "",
)
