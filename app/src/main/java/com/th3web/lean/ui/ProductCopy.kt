package com.th3web.lean.ui

internal const val PRODUCT_DESCRIPTION =
    "Клиент для подключения к VPN-серверам: подписки и свои конфиги, обход блокировок, " +
        "выбор быстрейшего сервера."

internal const val SETTINGS_RUNTIME_VERSION =
    "Версия %s · libcore (NekoBox) + AmneziaWG-Go"

internal const val AWG_EDITOR_DESCRIPTION =
    "Использует отдельное нативное ядро AmneziaWG-Go. Junk-пакеты Jc/Jmin/Jmax маскируют " +
        "рукопожатие от DPI; S1–S4, H1–H4 и I1–I5 должны совпадать с настройками сервера."

internal const val LEAN_BOT_URL = "https://t.me/VPN_Lean_bot"
internal const val BOOSTY_URL = "https://boosty.to/th3nekit"

internal const val CREDIT_ENGINE =
    "Сетевое ядро — libcore из NekoBox for Android (MatsuriDayo), собранное из исходников; " +
        "внутри — форк sing-box того же автора. Оба под GPL-3.0."

internal const val CREDIT_PROTOCOLS =
    "Протоколы VLESS/Reality, VMess, Trojan, Shadowsocks, Hysteria2 и TUIC обеспечиваются " +
        "этим ядром."

internal const val CREDIT_HELPERS =
    "Отдельными процессами внутри приложения работают NaiveProxy (klzgrad, BSD-3-Clause), " +
        "Mieru (enfein, GPL-3.0), olcRTC (OpenLibreCommunity, WTFPL) и Xray-core " +
        "(XTLS, MPL-2.0) — последний нужен только для VLESS поверх XHTTP."

internal const val CREDIT_HELPERS_NO_NAIVE =
    "Отдельными процессами внутри приложения работают Mieru (enfein, GPL-3.0), olcRTC " +
        "(OpenLibreCommunity, WTFPL) и Xray-core (XTLS, MPL-2.0) — последний нужен только " +
        "для VLESS поверх XHTTP. NaiveProxy в эту сборку не входит."

internal const val CREDIT_AWG =
    "WireGuard и AmneziaWG — отдельное нативное ядро AmneziaWG-Go (Amnezia VPN, MIT) " +
        "с JNI-обвязкой из amneziawg-android (Apache-2.0)."

internal const val CREDIT_DESIGN =
    "Дизайн и идеи интерфейса вдохновлены приложениями Happ и Incy."

internal const val CREDIT_LICENSE =
    "Сам Lean распространяется под GPL-3.0-or-later: приложение линкуется с sing-box и " +
        "libcore, а они под GPL, поэтому и сборка целиком под ней же. Тексты лицензий " +
        "лежат ниже, точные ревизии зафиксированы в native/versions.lock."
