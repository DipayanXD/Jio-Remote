package `in`.jioremote.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import `in`.jioremote.app.data.ConnectionSettings
import `in`.jioremote.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class RemoteUiState(val host: String = "10.0.0.10", val port: String = "5555",
    val busy: Boolean = true, val diagnostic: String = "Loading saved connection…", val lastCommand: String = "",
    val theme: String = "Dark", val layout: String = "Clickpad", val devices: List<Endpoint> = emptyList(),
    val apps: List<TvApp> = emptyList(), val appsError: String = "")

class RemoteViewModel(private val backend: RemoteBackend, private val settings: ConnectionSettings) : ViewModel() {
    private val mutableUi = MutableStateFlow(RemoteUiState())
    val ui = mutableUi.asStateFlow()
    val status = backend.status
    private var operation: Job? = null

    init {
        operation = viewModelScope.launch {
            try {
                val saved = settings.load()
                val theme = settings.appearance()
                val layout = settings.layout()
                val devices = settings.devices()
                mutableUi.update { it.copy(host = saved.host, port = saved.port.toString(), diagnostic = "",
                    theme = theme, layout = layout, devices = devices) }
            } catch (e: Exception) { mutableUi.update { it.copy(diagnostic = "Settings could not load: ${errorDetail(e)}") } }
            finally { mutableUi.update { it.copy(busy = false) } }
        }
    }
    fun editHost(value: String) { if (!ui.value.busy) mutableUi.update { it.copy(host = value) } }
    fun editPort(value: String) { if (!ui.value.busy) mutableUi.update { it.copy(port = value) } }
    private fun endpoint() = Endpoint(ui.value.host.trim(), ui.value.port.toIntOrNull() ?: 0)
    private fun runOperation(block: suspend () -> Unit) {
        if (ui.value.busy) return
        mutableUi.update { it.copy(busy = true) }
        operation = viewModelScope.launch {
            try { block() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { mutableUi.update { it.copy(diagnostic = errorDetail(e)) } }
            finally { mutableUi.update { it.copy(busy = false) } }
        }
    }
    fun checkTcp() = runOperation {
        val endpoint = endpoint()
        settings.save(endpoint)
        mutableUi.update { it.copy(diagnostic = "Checking TCP…") }
        val result = backend.checkTcp(endpoint)
        mutableUi.update { it.copy(diagnostic = result) }
    }
    fun connect() = runOperation {
        val endpoint = endpoint()
        settings.save(endpoint)
        mutableUi.update { it.copy(diagnostic = "", lastCommand = "") }
        backend.connect(endpoint)
        val devices = settings.devices()
        mutableUi.update { it.copy(devices = devices) }
    }
    fun disconnect() = runOperation { backend.disconnect() }
    fun send(command: RemoteCommand) = runOperation {
        backend.send(command)
        mutableUi.update { it.copy(lastCommand = "${command.name.replace('_', ' ')} sent", diagnostic = "") }
    }
    fun selectDevice(endpoint: Endpoint) {
        if (ui.value.busy) return
        mutableUi.update { it.copy(host = endpoint.host, port = endpoint.port.toString()) }
        connect()
    }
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
            mutableUi.update { it.copy(apps = apps, appsError = if (apps.isEmpty()) "No launchable TV apps reported by this STB." else "") }
        } catch (e: Exception) { mutableUi.update { it.copy(appsError = errorDetail(e)) } }
    }
    fun launchApp(app: TvApp) = runOperation {
        backend.launchApp(app)
        mutableUi.update { it.copy(lastCommand = "Opened ${app.name}", diagnostic = "") }
    }
    override fun onCleared() {
        // Separate bounded cleanup scope survives ViewModel cancellation; no service or persistent worker.
        CoroutineScope(Dispatchers.IO).launch { backend.disconnect() }
    }
}
