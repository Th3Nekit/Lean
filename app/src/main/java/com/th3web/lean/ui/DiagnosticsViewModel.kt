package com.th3web.lean.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.th3web.lean.LeanApp
import com.th3web.lean.data.SettingsDefaults
import com.th3web.lean.data.net.DpiProbe

class DiagnosticsViewModel : ViewModel() {
    private val app get() = LeanApp.instance
    private val settings get() = app.settings

    private val _findings = MutableStateFlow<List<DpiProbe.Finding>>(emptyList())
    val findings: StateFlow<List<DpiProbe.Finding>> = _findings.asStateFlow()

    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running.asStateFlow()

    private val _applied = MutableStateFlow(false)
    val applied: StateFlow<Boolean> = _applied.asStateFlow()

    private var job: Job? = null

    fun start() {
        if (_running.value) return
        job?.cancel()
        job = viewModelScope.launch {
            _running.value = true
            _findings.value = emptyList()
            _applied.value = false
            try {
                DpiProbe.run(app) { finding ->
                    _findings.update { it + finding }
                }
            } finally {
                _running.value = false
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        _running.value = false
    }

    data class Advice(val text: String, val actionable: Boolean)

    val advice: List<Advice>
        get() {
            val report = DpiProbe.Report(_findings.value)
            if (_findings.value.isEmpty()) return emptyList()
            val list = mutableListOf<Advice>()
            if (report.verdictOf(DpiProbe.ID_TCP) == DpiProbe.Verdict.Blocked) {
                return listOf(
                    Advice(
                        "Сеть не пускает даже обычный HTTPS. Это не DPI, а отсутствие доступа: " +
                            "проверьте Wi-Fi, баланс или тариф.",
                        actionable = false,
                    ),
                )
            }
            if (report.verdictOf(DpiProbe.ID_TLS_SNI) == DpiProbe.Verdict.Blocked) {
                list += Advice(
                    "Провайдер рвёт TLS по имени сайта. Включите фрагментацию и маскировку " +
                        "uTLS — тогда DPI не увидит имя целиком.",
                    actionable = true,
                )
            }
            if (report.verdictOf(DpiProbe.ID_SUSTAINED) == DpiProbe.Verdict.Blocked) {
                list += Advice(
                    "Соединение обрывают, когда пошёл реальный объём данных. Помогает та же " +
                        "фрагментация, а если не помогло — транспорт XHTTP или NaiveProxy.",
                    actionable = true,
                )
            }
            if (report.verdictOf(DpiProbe.ID_DNS) == DpiProbe.Verdict.Blocked) {
                list += Advice(
                    "DNS отвечает не тот, кого спрашивали. Нужен шифрованный DNS в туннеле " +
                        "и маршрутизация запросов через него.",
                    actionable = true,
                )
            }
            if (report.verdictOf(DpiProbe.ID_UDP) == DpiProbe.Verdict.Blocked) {
                list += Advice(
                    "UDP наружу не проходит: Hysteria2, TUIC и WireGuard здесь не заработают " +
                        "никакими настройками. Берите VLESS/Reality, XHTTP или NaiveProxy.",
                    actionable = false,
                )
            }
            if (list.isEmpty()) {
                list += Advice(
                    "Сеть чистая: ни фильтра по имени, ни обрывов, ни подмены DNS. " +
                        "Если сервер не работает — дело в сервере, а не в провайдере.",
                    actionable = false,
                )
            }
            return list
        }

    val canApply: Boolean
        get() = !_running.value && advice.any { it.actionable }

    fun applyRecommended() {
        viewModelScope.launch {
            val report = DpiProbe.Report(_findings.value)
            val current = settings.flow.first()
            val sniFiltered = report.verdictOf(DpiProbe.ID_TLS_SNI) == DpiProbe.Verdict.Blocked
            val torn = report.verdictOf(DpiProbe.ID_SUSTAINED) == DpiProbe.Verdict.Blocked
            val dnsForged = report.verdictOf(DpiProbe.ID_DNS) == DpiProbe.Verdict.Blocked

            if (sniFiltered || torn) {
                settings.setFragment(true)
                if (current.utlsFingerprint.isBlank() || current.utlsFingerprint == "none") {
                    settings.setUtlsFingerprint("chrome")
                }
            }
            if (dnsForged) {
                if (!current.remoteDns.startsWith("https://")) {
                    settings.setRemoteDns(SettingsDefaults.REMOTE_DNS)
                }
            }
            _applied.value = true
        }
    }
}
