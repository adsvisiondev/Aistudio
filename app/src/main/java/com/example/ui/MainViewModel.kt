package com.example.ui

import android.app.Application
import android.content.Intent
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AegisDatabase
import com.example.data.local.ConnectionLogEntity
import com.example.data.local.ThemeMode
import com.example.data.local.UserPreferencesRepository
import com.example.data.local.UserSettings
import com.example.data.local.WarpProfileEntity
import com.example.data.local.WarpProfileRepository
import com.example.model.AppSplitInfo
import com.example.model.DohProvider
import com.example.model.EndpointProbeResult
import com.example.model.NetworkTraceInfo
import com.example.model.RegionPreset
import com.example.model.RegionPresets
import com.example.model.TunnelProtocol
import com.example.model.TunnelState
import com.example.model.VpnTelemetry
import com.example.network.WarpNetworkEngine
import com.example.vpn.AegisVpnService
import com.example.vpn.AmneziaWarpController
import com.example.vpn.VpnStateHolder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MainUiState(
    val settings: UserSettings = UserSettings(),
    val telemetry: VpnTelemetry = VpnTelemetry(),
    val profiles: List<WarpProfileEntity> = emptyList(),
    val activeProfile: WarpProfileEntity? = null,
    val recentLogs: List<ConnectionLogEntity> = emptyList(),
    val traceInfo: NetworkTraceInfo = NetworkTraceInfo(),
    val isFetchingTrace: Boolean = false,
    val scanResults: List<EndpointProbeResult> = emptyList(),
    val isScanningEndpoints: Boolean = false,
    val isRegisteringWarp: Boolean = false,
    val installedApps: List<AppSplitInfo> = emptyList(),
    val isLoadingApps: Boolean = false,
    val statusBannerMessage: String? = null
) {
    val activeRegion: RegionPreset
        get() = RegionPresets.findById(settings.selectedRegionId)

    val activeProtocol: TunnelProtocol
        get() = TunnelProtocol.entries.firstOrNull { it.id == settings.selectedProtocolId }
            ?: activeRegion.recommendedProtocol

    val activeDohProvider: DohProvider
        get() = DohProvider.entries.firstOrNull { it.id == settings.selectedDohProviderId }
            ?: DohProvider.CLOUDFLARE

    val effectiveDohUrl: String
        get() = if (activeDohProvider == DohProvider.CUSTOM) {
            settings.customDohUrl.ifBlank { DohProvider.CLOUDFLARE.url }
        } else {
            activeDohProvider.url
        }

    val effectiveMtu: Int
        get() = if (settings.autoAntiDpiMtu) activeRegion.recommendedMtu else settings.customMtu

    val isPersian: Boolean
        get() = settings.languageCode == "fa"
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val prefsRepo = UserPreferencesRepository(application)
    private val db = AegisDatabase.getInstance(application)
    private val profileRepo = WarpProfileRepository(application, db.warpDao())
    private val fullTunnelController = AmneziaWarpController(application)

    private val _transient = MutableStateFlow(TransientState())

    private data class TransientState(
        val traceInfo: NetworkTraceInfo = NetworkTraceInfo(),
        val isFetchingTrace: Boolean = false,
        val scanResults: List<EndpointProbeResult> = emptyList(),
        val isScanningEndpoints: Boolean = false,
        val isRegisteringWarp: Boolean = false,
        val installedApps: List<AppSplitInfo> = emptyList(),
        val isLoadingApps: Boolean = false,
        val statusBannerMessage: String? = null
    )

    val uiState: StateFlow<MainUiState> = combine(
        prefsRepo.settingsFlow,
        VpnStateHolder.telemetry,
        profileRepo.allProfiles,
        profileRepo.activeProfile,
        profileRepo.recentLogs,
        _transient
    ) { arr ->
        val settings = arr[0] as UserSettings
        val telemetry = arr[1] as VpnTelemetry
        @Suppress("UNCHECKED_CAST")
        val profiles = arr[2] as List<WarpProfileEntity>
        val activeProfile = arr[3] as WarpProfileEntity?
        @Suppress("UNCHECKED_CAST")
        val logs = arr[4] as List<ConnectionLogEntity>
        val t = arr[5] as TransientState

        MainUiState(
            settings = settings,
            telemetry = telemetry,
            profiles = profiles,
            activeProfile = activeProfile,
            recentLogs = logs,
            traceInfo = t.traceInfo,
            isFetchingTrace = t.isFetchingTrace,
            scanResults = t.scanResults,
            isScanningEndpoints = t.isScanningEndpoints,
            isRegisteringWarp = t.isRegisteringWarp,
            installedApps = t.installedApps,
            isLoadingApps = t.isLoadingApps,
            statusBannerMessage = t.statusBannerMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MainUiState()
    )

    init {
        refreshNetworkTrace()
        viewModelScope.launch {
            prefsRepo.settingsFlow.collectLatest { settings ->
                val apps = profileRepo.loadLaunchableApps(settings.bypassedPackages)
                _transient.update { it.copy(installedApps = apps, isLoadingApps = false) }
            }
        }
    }

    fun startVpnTunnel() {
        val state = uiState.value
        val protocol = state.activeProtocol

        // Strict Zero-Leak DoH mode uses lightweight pure-Kotlin DoH TUN service;
        // All WARP / AmneziaWG / MASQUE modes launch the real native full-device tunnel.
        if (protocol == TunnelProtocol.DOH_STRICT) {
            startDohOnlyService(state)
            return
        }

        viewModelScope.launch {
            // Stop DoH-only service if previously running
            stopDohOnlyService()

            var profile = state.activeProfile ?: profileRepo.activeProfile.first()
            if (profile == null) {
                VpnStateHolder.setConnecting(
                    endpoint = "api.cloudflareclient.com",
                    protocol = protocol,
                    regionId = state.activeRegion.id,
                    mtu = state.effectiveMtu,
                    isFullTunnel = true
                )
                val regResult = WarpNetworkEngine.registerWarpDevice()
                if (regResult.isSuccess) {
                    val reg = regResult.getOrThrow()
                    profileRepo.saveRegisteredWarpProfile(
                        reg = reg,
                        regionId = state.activeRegion.id,
                        dohUrl = state.effectiveDohUrl
                    )
                    profile = profileRepo.activeProfile.first()
                } else {
                    val errMsg = regResult.exceptionOrNull()?.localizedMessage.orEmpty()
                    val isFa = state.isPersian
                    _transient.update {
                        it.copy(
                            statusBannerMessage = if (isFa) {
                                "ثبت خودکار WARP در این شبکه مسدود است ($errMsg). به حالت تونل DoH ضدنشت سوئیچ شد."
                            } else {
                                "Auto WARP registration unreachable ($errMsg). Falling back to Encrypted DoH tunnel."
                            }
                        )
                    }
                    startDohOnlyService(state)
                    return@launch
                }
            }

            val active = profile ?: return@launch
            val endpointOverride = state.settings.customEndpointHost.ifBlank {
                state.activeRegion.candidateEndpoints.firstOrNull()
            }

            fullTunnelController.startFullTunnel(
                profile = active,
                region = state.activeRegion,
                protocol = protocol,
                dnsBootstrapIp = state.activeDohProvider.bootstrapIp,
                mtu = state.effectiveMtu,
                ipv6Guard = state.settings.ipv6GuardEnabled,
                bypassedPackages = state.settings.bypassedPackages,
                endpointHostOverride = endpointOverride,
                onFailoverNeeded = {
                    performEndpointFailover(active, state)
                }
            )
            refreshNetworkTrace()
        }
    }

    private suspend fun performEndpointFailover(
        profile: WarpProfileEntity,
        state: MainUiState
    ) {
        VpnStateHolder.setFailoverRunning(true)
        val probeResults = WarpNetworkEngine.scanGlobalEndpoints()
        _transient.update { it.copy(scanResults = probeResults) }

        val currentHost = state.settings.customEndpointHost.ifBlank { profile.endpointHost }
        val nextBest = probeResults.firstOrNull { it.isReachable && it.host != currentHost }
        if (nextBest != null) {
            prefsRepo.setCustomEndpointHost(nextBest.host)
            fullTunnelController.startFullTunnel(
                profile = profile,
                region = state.activeRegion,
                protocol = state.activeProtocol,
                dnsBootstrapIp = state.activeDohProvider.bootstrapIp,
                mtu = state.effectiveMtu,
                ipv6Guard = state.settings.ipv6GuardEnabled,
                bypassedPackages = state.settings.bypassedPackages,
                endpointHostOverride = nextBest.host,
                onFailoverNeeded = {}
            )
            val isFa = state.isPersian
            _transient.update {
                it.copy(
                    statusBannerMessage = if (isFa) {
                        "تغییر مسیر خودکار (Failover) به گره سریع‌تر ${nextBest.host} (${nextBest.latencyMs}ms)"
                    } else {
                        "Auto-failover switched to ${nextBest.host} (${nextBest.latencyMs}ms)"
                    }
                )
            }
        }
        VpnStateHolder.setFailoverRunning(false)
    }

    private fun startDohOnlyService(state: MainUiState) {
        val app = getApplication<Application>()
        val endpointLabel = state.settings.customEndpointHost.ifBlank {
            state.activeDohProvider.bootstrapIp
        }
        val intent = Intent(app, AegisVpnService::class.java).apply {
            action = AegisVpnService.ACTION_START
            putExtra(AegisVpnService.EXTRA_DOH_URL, state.effectiveDohUrl)
            putExtra(AegisVpnService.EXTRA_BOOTSTRAP_IP, state.activeDohProvider.bootstrapIp)
            putExtra(AegisVpnService.EXTRA_ENDPOINT_LABEL, endpointLabel)
            putExtra(AegisVpnService.EXTRA_PROTOCOL_ID, TunnelProtocol.DOH_STRICT.id)
            putExtra(AegisVpnService.EXTRA_REGION_ID, state.activeRegion.id)
            putExtra(AegisVpnService.EXTRA_MTU, state.effectiveMtu)
            putExtra(AegisVpnService.EXTRA_IPV6_GUARD, state.settings.ipv6GuardEnabled)
            putStringArrayListExtra(
                AegisVpnService.EXTRA_BYPASS_PACKAGES,
                ArrayList(state.settings.bypassedPackages)
            )
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            app.startForegroundService(intent)
        } else {
            app.startService(intent)
        }
        refreshNetworkTrace()
    }

    private fun stopDohOnlyService() {
        val app = getApplication<Application>()
        val intent = Intent(app, AegisVpnService::class.java).apply {
            action = AegisVpnService.ACTION_STOP
        }
        app.startService(intent)
    }

    fun stopVpnTunnel() {
        val currentTelemetry = VpnStateHolder.telemetry.value
        if (currentTelemetry.state == TunnelState.CONNECTED && currentTelemetry.connectedSinceMs > 0L) {
            val durationSec = ((System.currentTimeMillis() - currentTelemetry.connectedSinceMs) / 1000L)
                .coerceAtLeast(1L)
            viewModelScope.launch {
                profileRepo.logSession(
                    regionId = currentTelemetry.activeRegionId,
                    protocolId = currentTelemetry.activeProtocol.id,
                    endpoint = currentTelemetry.activeEndpoint,
                    durationSec = durationSec,
                    bytesTotal = currentTelemetry.bytesIn + currentTelemetry.bytesOut,
                    dnsQueriesResolved = currentTelemetry.dnsQueriesResolved,
                    startedAtMs = currentTelemetry.connectedSinceMs
                )
            }
        }

        viewModelScope.launch {
            fullTunnelController.stopFullTunnel()
            stopDohOnlyService()
            refreshNetworkTrace()
        }
    }

    fun selectRegion(preset: RegionPreset) {
        viewModelScope.launch {
            prefsRepo.setRegionAndApplyDefaults(
                regionId = preset.id,
                protocolId = preset.recommendedProtocol.id,
                mtu = preset.recommendedMtu
            )
            if (VpnStateHolder.telemetry.value.state == TunnelState.CONNECTED) {
                startVpnTunnel()
            }
        }
    }

    fun selectProtocol(protocol: TunnelProtocol) {
        viewModelScope.launch {
            prefsRepo.setProtocol(protocol.id)
            if (VpnStateHolder.telemetry.value.state == TunnelState.CONNECTED) {
                startVpnTunnel()
            }
        }
    }

    fun selectDohProvider(provider: DohProvider) {
        viewModelScope.launch {
            prefsRepo.setDohProvider(provider.id)
            if (VpnStateHolder.telemetry.value.state == TunnelState.CONNECTED) {
                startVpnTunnel()
            }
        }
    }

    fun updateCustomDohUrl(url: String) {
        viewModelScope.launch {
            prefsRepo.setCustomDohUrl(url.trim())
        }
    }

    fun applyScannedEndpoint(host: String) {
        viewModelScope.launch {
            prefsRepo.setCustomEndpointHost(host)
            val isFa = uiState.value.isPersian
            _transient.update {
                it.copy(
                    statusBannerMessage = if (isFa) {
                        "سرور $host به عنوان گره فعال تنظیم شد"
                    } else {
                        "Active endpoint set to $host"
                    }
                )
            }
            if (VpnStateHolder.telemetry.value.state == TunnelState.CONNECTED) {
                startVpnTunnel()
            }
        }
    }

    fun refreshNetworkTrace() {
        viewModelScope.launch {
            _transient.update { it.copy(isFetchingTrace = true) }
            val trace = WarpNetworkEngine.fetchLiveNetworkTrace()
            _transient.update { it.copy(traceInfo = trace, isFetchingTrace = false) }
        }
    }

    fun runEndpointScan() {
        viewModelScope.launch {
            _transient.update { it.copy(isScanningEndpoints = true) }
            val results = WarpNetworkEngine.scanGlobalEndpoints()
            _transient.update {
                it.copy(
                    scanResults = results,
                    isScanningEndpoints = false
                )
            }
        }
    }

    fun registerNewWarpProfile() {
        viewModelScope.launch {
            _transient.update { it.copy(isRegisteringWarp = true, statusBannerMessage = null) }
            val res = WarpNetworkEngine.registerWarpDevice()
            val isFa = uiState.value.isPersian
            res.onSuccess { reg ->
                profileRepo.saveRegisteredWarpProfile(
                    reg = reg,
                    regionId = uiState.value.settings.selectedRegionId,
                    dohUrl = uiState.value.effectiveDohUrl
                )
                _transient.update {
                    it.copy(
                        isRegisteringWarp = false,
                        statusBannerMessage = if (isFa) {
                            "کلید WARP واقعی ثبت و فعال شد"
                        } else {
                            "Real WARP device key registered & activated"
                        }
                    )
                }
            }.onFailure { err ->
                _transient.update {
                    it.copy(
                        isRegisteringWarp = false,
                        statusBannerMessage = if (isFa) {
                            "خطا در ثبت کلید از این شبکه: ${err.localizedMessage}"
                        } else {
                            "Registration failed on current network: ${err.localizedMessage}"
                        }
                    )
                }
            }
        }
    }

    fun importConfigText(rawText: String, name: String?) {
        viewModelScope.launch {
            val res = profileRepo.importWireGuardConf(rawText, name)
            val isFa = uiState.value.isPersian
            res.onSuccess {
                _transient.update {
                    it.copy(
                        statusBannerMessage = if (isFa) {
                            "پروفایل با موفقیت ذخیره و فعال شد"
                        } else {
                            "Profile imported & activated"
                        }
                    )
                }
            }.onFailure { err ->
                _transient.update {
                    it.copy(
                        statusBannerMessage = if (isFa) {
                            "فرمت کانفیگ معتبر نیست: ${err.localizedMessage}"
                        } else {
                            "Invalid WireGuard config: ${err.localizedMessage}"
                        }
                    )
                }
            }
        }
    }

    fun activateProfile(profile: WarpProfileEntity) {
        viewModelScope.launch {
            profileRepo.activateProfile(profile.id)
            prefsRepo.setCustomEndpointHost(profile.endpointHost)
            if (VpnStateHolder.telemetry.value.state == TunnelState.CONNECTED) {
                startVpnTunnel()
            }
        }
    }

    fun deleteProfile(id: Long) {
        viewModelScope.launch {
            profileRepo.deleteProfile(id)
        }
    }

    fun exportProfileConf(profile: WarpProfileEntity): String =
        profileRepo.exportAsWireGuardConf(profile)

    fun clearSessionLogs() {
        viewModelScope.launch {
            profileRepo.clearLogs()
        }
    }

    fun setIpv6Guard(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setIpv6Guard(enabled)
            if (VpnStateHolder.telemetry.value.state == TunnelState.CONNECTED) {
                startVpnTunnel()
            }
        }
    }

    fun setAutoAntiDpiMtu(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setAutoAntiDpiMtu(enabled) }
    }

    fun setCustomMtu(mtu: Int) {
        viewModelScope.launch { prefsRepo.setCustomMtu(mtu) }
    }

    fun toggleAppBypass(packageName: String) {
        viewModelScope.launch {
            prefsRepo.toggleBypassedPackage(packageName)
            if (VpnStateHolder.telemetry.value.state == TunnelState.CONNECTED) {
                startVpnTunnel()
            }
        }
    }

    fun setLanguage(code: String) {
        viewModelScope.launch { prefsRepo.setLanguageCode(code) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefsRepo.setThemeMode(mode) }
    }

    fun clearBannerMessage() {
        _transient.update { it.copy(statusBannerMessage = null) }
    }
}
