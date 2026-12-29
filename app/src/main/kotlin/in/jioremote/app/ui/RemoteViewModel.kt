package `in`.jioremote.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import `in`.jioremote.app.data.ConnectionSettings
import `in`.jioremote.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*

data class RemoteUiState(
    val host: String = "",
    val port: String = Endpoint.DEFAULT_PORT.toString(),
    val busy: Boolean = true,
    val diagnostic: String = "Loading saved connection…",
    val theme: String = "Dark",
    val layout: String = "Clickpad",
    val devices: List<SavedDevice> = emptyList(),
    val discovered: List<DiscoveredDevice> = emptyList(),
    val scanning: Boolean = false,
    val scanMessage: String = "",
    val subnetHint: String? = null,
    val apps: List<TvApp> = emptyList(),
    val appsError: String = "",
)

class RemoteViewModel(
    private val backend: RemoteBackend,
    private val settings: ConnectionSettings,
    private val discovery: DeviceDiscovery,
) : ViewModel() {
    private val mutableUi = MutableStateFlow(RemoteUiState())
    val ui = mutableUi.asStateFlow()
    val status = backend.status
    // One-shot presentation events; ordinary keys keep their existing haptic feedback only.
    private val mutableFeedback = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val feedback = mutableFeedback.asSharedFlow()
    private var operation: Job? = null
    private var discoveryJob: Job? = null
    private var healthJob: Job? = null
    private var reconnectJob: Job? = null

    /**
     * One serialized command lane. The UI stays responsive while rapid taps queue here, but the
     * backend mutex still guarantees that no two ADB shell operations ever overlap.
     */
    private val commands = Channel<RemoteCommand>(capacity = 16)
    private var autoReconnect = false

    init {
        viewModelScope.launch {
            for (command in commands) {
                if (status.value.phase != Phase.CONNECTED) continue
                try {
                    backend.send(command)
                    mutableUi.update {
                        it.copy(diagnostic = "")
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    drainCommands()
                    mutableFeedback.tryEmit(errorDetail(e))
                    mutableUi.update { it.copy(diagnostic = errorDetail(e)) }
                    maybeAutoReconnect()
                }
            }
        }
        operation = viewModelScope.launch {
            try {
                val saved = settings.load()
                val theme = settings.appearance()
                val layout = settings.layout()
                val devices = settings.savedDevices()
                mutableUi.update {
                    it.copy(
                        host = saved?.host.orEmpty(),
                        port = (saved?.port ?: Endpoint.DEFAULT_PORT).toString(),
                        diagnostic = "",
                        theme = theme,
                        layout = layout,
                        devices = devices,
                    )
                }
            } catch (e: Exception) {
                mutableUi.update { it.copy(diagnostic = "Settings could not load: ${errorDetail(e)}") }
            } finally {
                mutableUi.update { it.copy(busy = false) }
            }
        }
    }

    fun editHost(value: String) { if (!ui.value.busy) mutableUi.update { it.copy(host = value) } }
    fun editPort(value: String) { if (!ui.value.busy) mutableUi.update { it.copy(port = value) } }

    private fun endpoint() = Endpoint(ui.value.host.trim(), ui.value.port.toIntOrNull() ?: 0)

    private fun runOperation(block: suspend () -> Unit) {
        if (ui.value.busy) return
        mutableUi.update { it.copy(busy = true) }
        operation = viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                mutableFeedback.tryEmit(errorDetail(e))
                mutableUi.update { it.copy(diagnostic = errorDetail(e)) }
                maybeAutoReconnect()
            } finally {
                mutableUi.update { it.copy(busy = false) }
            }
        }
    }

    fun checkTcp() = runOperation {
        val endpoint = endpoint()
        settings.saveEndpoint(endpoint)
        refreshSaved()
        mutableUi.update { it.copy(diagnostic = "Checking TCP…") }
        val result = backend.checkTcp(endpoint)
        mutableUi.update { it.copy(diagnostic = result) }
    }

    fun connect() {
        if (ui.value.busy || status.value.phase == Phase.RECONNECTING) return
        if (ui.value.host.isBlank()) {
            val message = "Add your STB IP address in Devices or Settings first."
            mutableUi.update { it.copy(diagnostic = message) }
            mutableFeedback.tryEmit(message)
            return
        }
        val target = runCatching { endpoint() }.getOrElse { error ->
            val message = error.message ?: "Enter a valid IPv4 address and port."
            mutableUi.update { it.copy(diagnostic = message) }
            mutableFeedback.tryEmit(message)
            return
        }
        beginConnect(target, DeviceSource.MANUAL, "Manual ADB device")
    }

    /** Explicit Reconnect from Settings: bounded retries, never an unbounded background loop. */
    fun reconnectNow() {
        if (ui.value.busy || status.value.phase == Phase.RECONNECTING) return
        val target = status.value.endpoint ?: runCatching { endpoint() }.getOrNull() ?: return
        autoReconnect = true
        runOperation {
            drainCommands()
            if (backend.reconnect(target)) {
                refreshSaved()
                mutableUi.update { it.copy(diagnostic = "Reconnected to $target.") }
            } else {
                autoReconnect = false
            }
        }
    }

    private fun beginConnect(endpoint: Endpoint, source: DeviceSource, fallbackName: String) {
        if (ui.value.busy) return
        drainCommands()
        healthJob?.cancel()
        reconnectJob?.cancel()
        autoReconnect = true
        mutableUi.update {
            it.copy(
                host = endpoint.host,
                port = endpoint.port.toString(),
                busy = true,
                diagnostic = "",
            )
        }
        operation = viewModelScope.launch {
            try {
                quietly { settings.saveEndpoint(endpoint, fallbackName, source) }
                backend.connect(endpoint)
                val result = status.value
                if (result.phase == Phase.CONNECTED) {
                    quietly { settings.saveConnected(endpoint, result.deviceName ?: fallbackName, source) }
                    refreshSaved()
                    mutableUi.update { it.copy(diagnostic = "") }
                } else {
                    autoReconnect = false
                    refreshSaved()
                    mutableUi.update { it.copy(diagnostic = result.message) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                autoReconnect = false
                mutableUi.update { it.copy(diagnostic = errorDetail(e)) }
            } finally {
                mutableUi.update { it.copy(busy = false) }
            }
        }
    }

    fun disconnect() = runOperation {
        autoReconnect = false
        reconnectJob?.cancel()
        healthJob?.cancel()
        drainCommands()
        backend.disconnect()
    }

    fun send(command: RemoteCommand) {
        if (status.value.phase != Phase.CONNECTED) return
        if (commands.trySend(command).isFailure) {
            mutableFeedback.tryEmit("Remote busy — tap again")
        }
    }

    fun selectDevice(device: SavedDevice) {
        if (ui.value.busy) return
        beginConnect(device.endpoint, device.source, device.name)
    }

    fun selectDiscovered(device: DiscoveredDevice) {
        if (ui.value.busy) return
        beginConnect(device.endpoint, device.source, device.name)
    }

    fun renameDevice(device: SavedDevice, name: String) {
        val clean = SavedDevice.cleanName(name, device.name)
        viewModelScope.launch {
            try {
                settings.renameDevice(device.endpoint, clean)
                refreshSaved()
                mutableUi.update { it.copy(diagnostic = "Renamed to $clean.") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                mutableUi.update { it.copy(diagnostic = "Rename failed: ${errorDetail(e)}") }
            }
        }
    }

    fun forgetDevice(device: SavedDevice) {
        viewModelScope.launch {
            try {
                val active = status.value.endpoint == device.endpoint
                if (active) {
                    autoReconnect = false
                    reconnectJob?.cancel()
                    healthJob?.cancel()
                }
                settings.forgetDevice(device.endpoint)
                // A cancelled reconnect loop would otherwise leave RECONNECTING on screen.
                if (active && status.value.phase == Phase.RECONNECTING) backend.disconnect()
                refreshSaved()
                mutableUi.update { it.copy(diagnostic = "Forgot ${device.name}.") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                mutableUi.update { it.copy(diagnostic = "Forget failed: ${errorDetail(e)}") }
            }
        }
    }

    /* -------------------------------------------------------------------------------------- */
    /* Discovery: one scan at a time, started only by opening Devices or tapping a scan action. */
    /* -------------------------------------------------------------------------------------- */

    fun onDevicesOpened() {
        viewModelScope.launch {
            refreshSaved()
            val subnet = runCatching { discovery.localSubnet() }.getOrNull()
            if (subnet != null) mutableUi.update { it.copy(subnetHint = subnet.cidr) }
        }
        scanDevices()
    }

    fun scanDevices() {
        if (discoveryJob?.isActive == true) return
        discoveryJob = viewModelScope.launch {
            mutableUi.update { it.copy(scanning = true, scanMessage = "Searching for mDNS ADB services…") }
            try {
                val outcome = discovery.discoverMdns()
                val subnet = runCatching { discovery.localSubnet() }.getOrNull()
                mutableUi.update { state ->
                    state.copy(
                        scanning = false,
                        scanMessage = outcome.message,
                        subnetHint = subnet?.cidr ?: state.subnetHint,
                        discovered = mergeDiscoveredDevices(
                            state.discovered.filterNot { it.source == DeviceSource.MDNS },
                            outcome.devices,
                        ),
                    )
                }
            } catch (e: CancellationException) {
                mutableUi.update { it.copy(scanning = false) }
                throw e
            } catch (e: Exception) {
                mutableUi.update { it.copy(scanning = false, scanMessage = "Discovery failed: ${errorDetail(e)}") }
            }
        }
    }

    /** Called only after the user confirms the /24 scope in the Devices sheet. */
    fun probeHotspot() {
        if (discoveryJob?.isActive == true) return
        discoveryJob = viewModelScope.launch {
            mutableUi.update { it.copy(scanning = true, scanMessage = "Probing the hotspot for TCP 5555…") }
            try {
                val outcome = discovery.probeHotspot()
                mutableUi.update {
                    it.copy(
                        scanning = false,
                        scanMessage = outcome.message,
                        discovered = mergeDiscoveredDevices(it.discovered, outcome.devices),
                    )
                }
            } catch (e: CancellationException) {
                mutableUi.update { it.copy(scanning = false) }
                throw e
            } catch (e: Exception) {
                mutableUi.update { it.copy(scanning = false, scanMessage = "Probe failed: ${errorDetail(e)}") }
            }
        }
    }

    fun cancelDiscovery() {
        if (discoveryJob?.isActive != true) return
        discoveryJob?.cancel()
        discoveryJob = null
        mutableUi.update { it.copy(scanning = false, scanMessage = "Scan stopped.") }
    }

    /* -------------------------------------------------------------------------------------- */
    /* Lifecycle and recovery                                                                  */
    /* -------------------------------------------------------------------------------------- */

    fun onAppResumed() {
        if (status.value.phase != Phase.CONNECTED) return
        if (healthJob?.isActive == true) return
        healthJob = viewModelScope.launch {
            try {
                if (!backend.verifySession()) maybeAutoReconnect()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                mutableUi.update { it.copy(diagnostic = errorDetail(e)) }
                maybeAutoReconnect()
            }
        }
    }

    fun onAppStopped() = cancelDiscovery()

    private fun maybeAutoReconnect() {
        if (!autoReconnect) return
        val phase = status.value.phase
        if (phase != Phase.RECONNECTING && phase != Phase.ERROR) return
        val target = status.value.endpoint ?: runCatching { endpoint() }.getOrNull() ?: return
        if (reconnectJob?.isActive == true) return
        reconnectJob = viewModelScope.launch {
            try {
                if (backend.reconnect(target)) {
                    refreshSaved()
                    mutableUi.update { it.copy(diagnostic = "Reconnected to $target.") }
                } else {
                    autoReconnect = false
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                mutableUi.update { it.copy(diagnostic = errorDetail(e)) }
            }
        }
    }

    /* -------------------------------------------------------------------------------------- */
    /* Tunables, apps and persistence                                                          */
    /* -------------------------------------------------------------------------------------- */

    fun setTheme(value: String) {
        mutableUi.update { it.copy(theme = value) }
        persist { settings.saveAppearance(value) }
    }

    fun setLayout(value: String) {
        mutableUi.update { it.copy(layout = value) }
        persist { settings.saveLayout(value) }
    }

    /** Appearance writes must outlive an immediate activity recreation. */
    private fun persist(block: suspend () -> Unit) {
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch { runCatching { block() } }
    }

    fun loadApps() = runOperation {
        mutableUi.update { it.copy(apps = emptyList(), appsError = "") }
        try {
            val apps = backend.listApps()
            mutableUi.update {
                it.copy(apps = apps, appsError = if (apps.isEmpty()) "No launchable TV apps reported by this STB." else "")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            mutableUi.update { it.copy(appsError = errorDetail(e)) }
            maybeAutoReconnect()
        }
    }

    fun launchApp(app: TvApp) = runOperation {
        backend.launchApp(app)
        mutableUi.update { it.copy(diagnostic = "") }
        mutableFeedback.tryEmit("Opened ${app.name}")
    }

    private suspend fun refreshSaved() {
        try {
            val devices = settings.savedDevices()
            mutableUi.update { it.copy(devices = devices) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            mutableUi.update { it.copy(diagnostic = "Saved devices could not load: ${errorDetail(e)}") }
        }
    }

    private suspend fun quietly(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Persistence must never turn a successful ADB handshake into a connection failure.
        }
    }

    private fun drainCommands() {
        while (commands.tryReceive().isSuccess) Unit
    }

    override fun onCleared() {
        commands.close()
        discoveryJob?.cancel()
        healthJob?.cancel()
        reconnectJob?.cancel()
        // Separate bounded cleanup scope survives ViewModel cancellation; no service or persistent worker.
        CoroutineScope(Dispatchers.IO).launch { backend.disconnect() }
    }
}
