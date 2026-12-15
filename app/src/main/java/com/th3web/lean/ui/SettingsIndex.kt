package com.th3web.lean.ui

import androidx.compose.runtime.Immutable
import com.th3web.lean.ui.icons.LeanIcon

@Immutable
internal data class SettingsEntry(
    val title: String,
    val hint: String,
    val where: String,
    val route: String,
    val icon: LeanIcon,
)

private typealias E = SettingsEntry

internal object SettingsIndex {
    val entries: List<SettingsEntry> = listOf(
        E("Сохранить образ", "Запомнить текущее оформление под своим именем", "Внешний вид · Готовые образы", Routes.HUB_APPEARANCE, LeanIcon.Plus),
        E("Новогодняя", "Зимний образ со снегом, гирляндой и инеем", "Внешний вид · Готовые образы", Routes.HUB_APPEARANCE, LeanIcon.Palette),
        E("Код оформления", "Короткая строка — поделиться образом или применить чужой", "Внешний вид · Готовые образы", Routes.HUB_APPEARANCE, LeanIcon.Route),
        E("Тема", "", "Внешний вид · Готовые образы", Routes.HUB_APPEARANCE, LeanIcon.Gear),
        E("Глубина чёрного", "", "Внешний вид · Готовые образы", Routes.HUB_APPEARANCE, LeanIcon.Gear),
        E("Оттенок на AMOLED", "Разрешить акценту подкрашивать поднятые карточки", "Внешний вид · Готовые образы", Routes.HUB_APPEARANCE, LeanIcon.Palette),
        E("Контрастность", "", "Внешний вид · Готовые образы", Routes.HUB_APPEARANCE, LeanIcon.Gear),
        E("Ночью по расписанию", "Переключать тему по часам", "Внешний вид · Готовые образы", Routes.HUB_APPEARANCE, LeanIcon.Cloud),
        E("Начало ночи", "", "Внешний вид · Готовые образы", Routes.HUB_APPEARANCE, LeanIcon.Info),
        E("Конец ночи", "", "Внешний вид · Готовые образы", Routes.HUB_APPEARANCE, LeanIcon.Info),
        E("Тема ночью", "", "Внешний вид · Готовые образы", Routes.HUB_APPEARANCE, LeanIcon.Gear),
        E("Цвет", "Источник, приглушённость, оттенок поверхностей", "Внешний вид · Разделы", Routes.APPEARANCE_COLOR, LeanIcon.Palette),
        E("Шрифты", "Гарнитуры, размер, жирность", "Внешний вид · Разделы", Routes.APPEARANCE_FONTS, LeanIcon.Lang),
        E("Форма и плотность", "Скругление, отступы, контуры, тени", "Внешний вид · Разделы", Routes.APPEARANCE_SHAPE, LeanIcon.Layers),
        E("Главный экран", "Кнопка подключения, трафик, блоки", "Внешний вид · Разделы", Routes.APPEARANCE_HOME, LeanIcon.Power),
        E("Список серверов", "Пинг, теги, выделение", "Внешний вид · Разделы", Routes.APPEARANCE_SERVERS, LeanIcon.Servers),
        E("Движение", "Анимации, переходы, вибро-отклик", "Внешний вид · Разделы", Routes.APPEARANCE_MOTION, LeanIcon.Pulse),
        E("Новогоднее оформление", "Снег, гирлянда, иней — включаются по отдельности", "Внешний вид · Разделы", Routes.APPEARANCE_NEW_YEAR, LeanIcon.Cloud),
        E("Снег на экране", "Плотность, размер, скорость, ветер и порывы", "Внешний вид · Новогоднее оформление", Routes.APPEARANCE_NEW_YEAR, LeanIcon.Cloud),
        E("Гирлянда сверху", "Тёплый огонь, зимний лёд, классика, яркость и режимы", "Внешний вид · Новогоднее оформление", Routes.APPEARANCE_NEW_YEAR, LeanIcon.Pulse),
        E("Морозное сияние", "Мягкая ледяная дымка и иней по верхнему краю экрана", "Внешний вид · Новогоднее оформление", Routes.APPEARANCE_NEW_YEAR, LeanIcon.Palette),
        E("Фон и система", "Фон, системные панели, иконка, язык", "Внешний вид · Разделы", Routes.APPEARANCE_SYSTEM, LeanIcon.Gear),
        E("Экспериментально", "Цвета по ролям, уровень логов, сброс", "Внешний вид · Разделы", Routes.APPEARANCE_LAB, LeanIcon.Split),
        E("Показывать витрину", "", "Внешний вид · Витрина", Routes.HUB_APPEARANCE, LeanIcon.Palette),
        E("Сбросить оформление", "Вернуть образ «Сталь·Ночь»", "Внешний вид · Витрина", Routes.HUB_APPEARANCE, LeanIcon.Refresh),
        E("Порт прокси", "SOCKS5 и HTTP на одном порту", "Соединение · Режим работы", Routes.HUB_CONNECTION, LeanIcon.Cable),
        E("Доступ из локальной сети", "Прокси открыт всем в этой сети Wi-Fi", "Соединение · Режим работы", Routes.HUB_CONNECTION, LeanIcon.Lan),
        E("Логин и пароль", "Прокси пускает только по паролю", "Соединение · Режим работы", Routes.HUB_CONNECTION, LeanIcon.Shield),
        E("Данные для входа", "Логин и пароль локального прокси", "Соединение · Режим работы", Routes.HUB_CONNECTION, LeanIcon.Dots),
        E("Автоподключение", "Подключаться при запуске приложения", "Соединение · Запуск", Routes.HUB_CONNECTION, LeanIcon.Power),
        E("Автопереключение", "Переподключаться при обрыве и переходить на рабочий сервер", "Соединение · Запуск", Routes.HUB_CONNECTION, LeanIcon.Refresh),
        E("Работа в фоне", "Чтобы система не усыпляла Lean", "Соединение · Запуск", Routes.HUB_CONNECTION, LeanIcon.Power),
        E("Как не дать системе убить Lean", "Инструкция для вашей марки телефона", "Соединение · Запуск", Routes.HUB_CONNECTION, LeanIcon.Shield),
        E("Не давать системе усыплять туннель", "Надёжнее в фоне, но расход батареи выше", "Соединение · Запуск", Routes.HUB_CONNECTION, LeanIcon.Power),
        E("Восстанавливать соединение само", "Проверяет туннель в простое и переподключает, если он замолчал", "Соединение · Запуск", Routes.HUB_CONNECTION, LeanIcon.Refresh),
        E("Спать в глубоком сне", "Меньше расход, но пока телефон спит туннель не пропускает трафик", "Соединение · Запуск", Routes.HUB_CONNECTION, LeanIcon.Power),
        E("Выбирать сервер по сети", "На Wi-Fi один сервер, на мобильной другой — меняется сам", "Соединение · Сервер под сеть", Routes.HUB_CONNECTION, LeanIcon.Lan),
        E("На Wi-Fi", "", "Соединение · Сервер под сеть", Routes.HUB_CONNECTION, LeanIcon.Lan),
        E("На мобильной", "", "Соединение · Сервер под сеть", Routes.HUB_CONNECTION, LeanIcon.Cable),
        E("Настройки для плохой сети", "", "Соединение · Уличный режим", Routes.HUB_CONNECTION, LeanIcon.Route),
        E("Что идёт в туннель", "", "Соединение · Маршрутизация", Routes.HUB_CONNECTION, LeanIcon.Route),
        E("Обход локальной сети", "Приватные адреса — напрямую", "Соединение · Маршрутизация", Routes.HUB_CONNECTION, LeanIcon.Lan),
        E("IPv6", "Включить IPv6 в туннеле", "Соединение · Маршрутизация", Routes.HUB_CONNECTION, LeanIcon.Hub),
        E("DNS", "Серверы имён", "Соединение · Маршрутизация", Routes.DNS, LeanIcon.Globe),
        E("Kill-switch", "Блокировать трафик без VPN", "Соединение · Туннель", Routes.HUB_CONNECTION, LeanIcon.Shield),
        E("Фрагментация (DPI)", "Дробление TLS-пакетов против DPI", "Соединение · Туннель", Routes.HUB_CONNECTION, LeanIcon.Split),
        E("Мультиплексирование", "Mux для совместимых серверов", "Соединение · Туннель", Routes.HUB_CONNECTION, LeanIcon.Layers),
        E("Тип IP", "", "Соединение · Туннель", Routes.IP_TYPE, LeanIcon.Hub),
        E("Сетевой стек", "Как туннель обрабатывает пакеты", "Соединение · Туннель", Routes.TUN_STACK, LeanIcon.Layers),
        E("Раздельный туннель", "Приложения в обход/через VPN", "Соединение · Туннель", Routes.PER_APP, LeanIcon.Apps),
        E("Приложения видят VPN", "Банки и госуслуги мимо туннеля", "Соединение · Туннель", Routes.VPN_HIDE, LeanIcon.Shield),
        E("Без VPN через root", "Скрыть VPN: перехват через iptables, без значка и tun", "Соединение · Приложения видят VPN", Routes.VPN_HIDE, LeanIcon.Shield),
        E("Российские сайты — напрямую", "GeoIP/GeoSite РФ мимо VPN (быстрее, меньше нагрузки)", "Соединение · Туннель", Routes.HUB_CONNECTION, LeanIcon.Globe),
        E("Свои rule-set", "Кастомные geoip/geosite (.srs) — напрямую", "Соединение · Туннель", Routes.RULE_SETS, LeanIcon.Globe),
        E("WireGuard MTU", "Меньше — надёжнее на мобильных (меньше фрагментации)", "Соединение · Туннель", Routes.HUB_CONNECTION, LeanIcon.Hub),
        E("Небезопасный TLS", "Для маскировки SNI", "Соединение · Безопасность", Routes.HUB_CONNECTION, LeanIcon.Shield),
        E("Подмена SNI", "Камуфляж под разрешённый домен (для белых списков)", "Соединение · Маскировка трафика", Routes.HUB_CONNECTION, LeanIcon.Globe),
        E("Отпечаток TLS", "Имитация ClientHello браузера (uTLS)", "Соединение · Маскировка трафика", Routes.HUB_CONNECTION, LeanIcon.Shield),
        E("TCP Fast Open", "Выключите, если конфиг не подключается (как в v2rayNG)", "Соединение · Маскировка трафика", Routes.HUB_CONNECTION, LeanIcon.Power),
        E("Авто-обновление подписки", "Только при открытии приложения, не в фоне", "Провайдер и пинг", Routes.HUB_PROVIDER, LeanIcon.Refresh),
        E("Фоновое обновление", "Обновлять подписки по расписанию", "Провайдер и пинг", Routes.HUB_PROVIDER, LeanIcon.Cloud),
        E("Отправлять HWID", "Заголовок x-hwid в запросах подписки", "Провайдер и пинг", Routes.HUB_PROVIDER, LeanIcon.Shield),
        E("ID устройства (HWID)", "Скопировать идентификатор устройства для подписки", "Провайдер и пинг", Routes.HUB_PROVIDER, LeanIcon.Info),
        E("Настройки пинга", "", "Провайдер и пинг", Routes.PING, LeanIcon.Speed),
        E("User-Agent", "", "Провайдер и пинг · User-Agent", Routes.HUB_PROVIDER, LeanIcon.Globe),
        E("Скопировать значение", "копировать", "Провайдер и пинг · User-Agent", Routes.HUB_PROVIDER, LeanIcon.Hub),
        E("О программе", "", "О Lean", Routes.ABOUT, LeanIcon.Info),
        E("Резервная копия", "Экспорт и импорт данных", "О Lean", Routes.BACKUP, LeanIcon.Cloud),
        E("Логи туннеля", "", "О Lean", Routes.LOGS, LeanIcon.Layers),
        E("Отчёты о сбоях", "", "О Lean", Routes.HUB_ABOUT, LeanIcon.Shield),
        E("Открыть список известных ошибок и сообщить о новой", "", "О Lean", Routes.HUB_ABOUT, LeanIcon.Info),
        E("Проверить обновления", "Проверка…", "О Lean · Обновления", Routes.HUB_ABOUT, LeanIcon.Refresh),
        E("Проверять при запуске", "Уведомлять о новой версии приложения", "О Lean · Обновления", Routes.HUB_ABOUT, LeanIcon.Cloud),
        E("Таймаут", "%d мс", "Пинг · Параметры", Routes.PING, LeanIcon.Speed),
        E("Пинг при запуске", "Проверять все серверы при старте приложения", "Пинг · Автопинг", Routes.PING, LeanIcon.Power),
        E("Пинг после обновления", "Проверять серверы после обновления подписки", "Пинг · Автопинг", Routes.PING, LeanIcon.Refresh),
        E("Резолвить домены через туннель", "", "DNS · WireGuard", Routes.DNS, LeanIcon.Shield),
        E("Источник цвета", "", "Внешний вид · Цвет", Routes.APPEARANCE_COLOR, LeanIcon.Gear),
        E("Свой цвет", "Оттенок и насыщенность; палитра достроится сама", "Внешний вид · Цвет", Routes.APPEARANCE_COLOR, LeanIcon.Palette),
        E("Цвет «Подключено»", "", "Внешний вид · Цвет · Оттенок поверхностей", Routes.APPEARANCE_COLOR, LeanIcon.Gear),
        E("Логотип по акценту", "Надпись Lean красится градиентом из акцента", "Внешний вид · Цвет · Цвет ошибок", Routes.APPEARANCE_COLOR, LeanIcon.Palette),
        E("Цвета по ролям", "Десять смысловых слотов вместо всех токенов", "Внешний вид · Цвет · Цвет ошибок", Routes.APPEARANCE_ROLES, LeanIcon.Palette),
        E("Шрифт заголовков", "", "Внешний вид · Шрифты", Routes.APPEARANCE_FONTS, LeanIcon.Lang),
        E("Шрифт текста", "", "Внешний вид · Шрифты", Routes.APPEARANCE_FONTS, LeanIcon.Lang),
        E("Размер текста", "", "Внешний вид · Шрифты", Routes.APPEARANCE_FONTS, LeanIcon.Gear),
        E("Жирность", "", "Внешний вид · Шрифты", Routes.APPEARANCE_FONTS, LeanIcon.Gear),
        E("Табличные цифры", "Цифры одной ширины — пинг и трафик не дёргаются", "Внешний вид · Шрифты", Routes.APPEARANCE_FONTS, LeanIcon.Speed),
        E("Подписи разделов заглавными", "КАК ЭТА или как эта", "Внешний вид · Шрифты", Routes.APPEARANCE_FONTS, LeanIcon.Layers),
        E("Кнопка подключения", "", "Внешний вид · Главный экран", Routes.APPEARANCE_HOME, LeanIcon.Gear),
        E("Размер кнопки", "", "Внешний вид · Главный экран", Routes.APPEARANCE_HOME, LeanIcon.Gear),
        E("Значок кнопки", "", "Внешний вид · Главный экран", Routes.APPEARANCE_HOME, LeanIcon.Power),
        E("Дыхание при подключении", "Кольцо медленно пульсирует, пока туннель поднят", "Внешний вид · Главный экран", Routes.APPEARANCE_HOME, LeanIcon.Pulse),
        E("Кнопка при прокрутке", "Компактная кнопка снизу, когда основная ушла вверх", "Внешний вид · Главный экран", Routes.APPEARANCE_HOME, LeanIcon.Power),
        E("Строка трафика", "", "Внешний вид · Главный экран", Routes.APPEARANCE_HOME, LeanIcon.Gear),
        E("Подпись текущего сервера", "", "Внешний вид · Главный экран", Routes.APPEARANCE_HOME, LeanIcon.Gear),
        E("Блоки на главном", "Что показывать под кнопкой подключения", "Внешний вид · Главный экран · Быстрый выбор", Routes.APPEARANCE_HOME, LeanIcon.Apps),
        E("Уровень логов", "Подробность журнала сетевого ядра", "Внешний вид · Экспериментально", Routes.APPEARANCE_LAB, LeanIcon.Layers),
        E("Показать ключ оформления", "Печатать активный набор и коды цветов прямо на витрине", "Внешний вид · Экспериментально", Routes.APPEARANCE_LAB, LeanIcon.Info),
        E("Сбросить оформление", "Вернуть образ «Сталь·Ночь»", "Внешний вид · Экспериментально", Routes.APPEARANCE_LAB, LeanIcon.Refresh),
        E("Анимации", "", "Внешний вид · Движение", Routes.APPEARANCE_MOTION, LeanIcon.Gear),
        E("Плавные переходы цвета", "", "Внешний вид · Движение", Routes.APPEARANCE_MOTION, LeanIcon.Gear),
        E("Вибро-отклик", "", "Внешний вид · Движение", Routes.APPEARANCE_MOTION, LeanIcon.Gear),
        E("Учитывать системные настройки анимаций", "", "Внешний вид · Движение", Routes.APPEARANCE_MOTION, LeanIcon.Power),
        E("Переливание баннера", "Бегущий блик на баннере Telegram", "Внешний вид · Движение", Routes.APPEARANCE_MOTION, LeanIcon.Refresh),
        E("Сбросить все роли", "Вернуть все десять цветов к теме", "Внешний вид · Роли цветов", Routes.APPEARANCE_ROLES, LeanIcon.Refresh),
        E("Цвет пинга", "", "Внешний вид · Список серверов", Routes.APPEARANCE_SERVERS, LeanIcon.Gear),
        E("Индикатор пинга", "", "Внешний вид · Список серверов", Routes.APPEARANCE_SERVERS, LeanIcon.Gear),
        E("Пороги пинга", "Границы между делениями шкалы", "Внешний вид · Список серверов", Routes.APPEARANCE_SERVERS, LeanIcon.Speed),
        E("Строки списка", "", "Внешний вид · Список серверов", Routes.APPEARANCE_SERVERS, LeanIcon.Gear),
        E("Теги протоколов", "Плашки под именем сервера", "Внешний вид · Список серверов", Routes.APPEARANCE_SERVERS, LeanIcon.Layers),
        E("Протокол", "VLESS, Trojan, Hysteria2…", "Внешний вид · Список серверов", Routes.APPEARANCE_SERVERS, LeanIcon.Hub),
        E("Шифрование", "REALITY, TLS, шифр", "Внешний вид · Список серверов", Routes.APPEARANCE_SERVERS, LeanIcon.Shield),
        E("Транспорт", "TCP, WS, gRPC, QUIC…", "Внешний вид · Список серверов", Routes.APPEARANCE_SERVERS, LeanIcon.Route),
        E("Описание подписки", "Текст провайдера в карточке: поддержка, инструкции, счётчики", "Внешний вид · Список серверов", Routes.APPEARANCE_SERVERS, LeanIcon.Lang),
        E("Выделение сервера", "", "Внешний вид · Список серверов", Routes.APPEARANCE_SERVERS, LeanIcon.Gear),
        E("Скругление", "", "Внешний вид · Форма", Routes.APPEARANCE_SHAPE, LeanIcon.Gear),
        E("Плотность", "", "Внешний вид · Форма", Routes.APPEARANCE_SHAPE, LeanIcon.Gear),
        E("Контуры", "", "Внешний вид · Форма", Routes.APPEARANCE_SHAPE, LeanIcon.Gear),
        E("Тень карточек", "", "Внешний вид · Форма", Routes.APPEARANCE_SHAPE, LeanIcon.Gear),
        E("Разделители", "Волосяные линии между строками", "Внешний вид · Форма", Routes.APPEARANCE_SHAPE, LeanIcon.Layers),
        E("Отступ разделителей", "", "Внешний вид · Форма", Routes.APPEARANCE_SHAPE, LeanIcon.Gear),
        E("Фон приложения", "Ровный, виньетка, градиент, зерно, снег, картинка", "Внешний вид · Фон и система", Routes.APPEARANCE_SYSTEM, LeanIcon.Gear),
        E("Обои", "Своя картинка фоном приложения", "Внешний вид · Фон и система", Routes.APPEARANCE_SYSTEM, LeanIcon.Palette),
        E("Системные панели", "", "Внешний вид · Фон и система", Routes.APPEARANCE_SYSTEM, LeanIcon.Gear),
        E("Экран запуска под тему", "", "Внешний вид · Фон и система", Routes.APPEARANCE_SYSTEM, LeanIcon.Power),
        E("Скорость в шторке", "Показывать ↓/↑ в постоянном уведомлении", "Внешний вид · Фон и система", Routes.APPEARANCE_SYSTEM, LeanIcon.Speed),
        E("Язык", "", "Внешний вид · Фон и система", Routes.LANGUAGE, LeanIcon.Lang),
    )

    val popular: List<SettingsEntry> = listOf(
        "Раздельный туннель",
        "Что идёт в туннель",
        "DNS",
        "Kill-switch",
        "Настройки пинга",
        "Российские сайты — напрямую",
        "Фон приложения",
        "Резервная копия",
    ).mapNotNull { title -> entries.firstOrNull { it.title == title } }

    fun search(query: String, limit: Int = 40): List<SettingsEntry> {
        val q = norm(query)
        if (q.isEmpty()) return emptyList()
        val scored = ArrayList<Pair<Int, SettingsEntry>>()
        for (e in entries) {
            val title = norm(tr(e.title))
            val hint = norm(if (e.hint.isEmpty()) "" else tr(e.hint))
            val where = norm(e.where.split(" · ").joinToString(" ") { tr(it) })
            val score = when {
                title.startsWith(q) -> 0
                title.contains(q) -> 1
                hint.contains(q) -> 2
                where.contains(q) -> 3
                else -> continue
            }
            scored += score to e
        }
        scored.sortBy { it.first }
        return scored.take(limit).map { it.second }
    }

    private fun norm(s: String): String =
        s.lowercase().replace('ё', 'е').replace('-', ' ').trim().replace(Regex("\\s+"), " ")
}
