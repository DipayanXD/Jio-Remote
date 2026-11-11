package `in`.jioremote.core

import dadb.AdbKeyPair
import dadb.Dadb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket
import java.security.interfaces.RSAPublicKey

class AdbRemoteBackend(private val identity: IdentityProvider) : RemoteBackend {
    private val mutableStatus = MutableStateFlow(ConnectionStatus())
    override val status = mutableStatus.asStateFlow()
    private val mutex = Mutex()
    private var client: Dadb? = null

    override suspend fun checkTcp(endpoint: Endpoint): String = withContext(Dispatchers.IO) {
        Socket().use { it.connect(InetSocketAddress(endpoint.host, endpoint.port), 4000) }
        "TCP reachable at $endpoint. ADB authorization has not been checked."
    }

    override suspend fun connect(endpoint: Endpoint) = withContext(Dispatchers.IO) {
        mutex.withLock {
            closeClient()
            mutableStatus.value = ConnectionStatus(Phase.CONNECTING,
                "Authenticating… Watch the TV for an ADB authorization prompt (up to 30 seconds).", endpoint)
            try {
                val keys = identity.load()
                val adb = Dadb.create(endpoint.host, endpoint.port,
                    AdbKeyPair(keys.private, adbPublicKey(keys.public as RSAPublicKey)),
                    connectTimeout = 4000, socketTimeout = 30000)
                client = adb
                val probe = adb.shell("echo JIO_REMOTE_READY")
                check(probe.exitCode == 0 && probe.output.trim() == "JIO_REMOTE_READY") {
                    "ADB shell verification failed."
                }
                mutableStatus.value = ConnectionStatus(Phase.CONNECTED, "ADB shell verified • $endpoint", endpoint)
            } catch (e: Exception) {
                closeClient()
                mutableStatus.value = ConnectionStatus(Phase.ERROR,
                    "ADB connection failed: ${errorDetail(e)}. If TCP works, check the TV for approval of JioRemote@Android. " +
                    "Windows authorization does not authorize this app. A missing prompt does not prove the key was rejected.", endpoint)
            }
        }
    }

    override suspend fun disconnect() = withContext(Dispatchers.IO) {
        mutex.withLock { closeClient(); mutableStatus.value = ConnectionStatus(message = "Disconnected.") }
    }

    override suspend fun send(command: RemoteCommand) = withContext(Dispatchers.IO) {
        mutex.withLock {
            check(status.value.phase == Phase.CONNECTED) { "Connect before sending commands." }
            try {
                val result = checkNotNull(client).shell("input keyevent ${command.keyCode}")
                check(result.exitCode == 0 && result.allOutput.isBlank()) {
                    "STB refused command: ${result.allOutput.take(200)} (exit ${result.exitCode})"
                }
            } catch (e: Exception) {
                closeClient()
                mutableStatus.value = ConnectionStatus(Phase.ERROR,
                    "Command failed: ${errorDetail(e)}. Reconnect to retry.", status.value.endpoint)
                throw e
            }
        }
    }

    override suspend fun listApps(): List<TvApp> = withContext(Dispatchers.IO) {
        mutex.withLock {
            check(status.value.phase == Phase.CONNECTED) { "Connect to load TV apps." }
            val response = checkNotNull(client).shell(
                "cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LEANBACK_LAUNCHER")
            check(response.exitCode == 0) { "This STB cannot list TV apps: ${response.allOutput.take(200)}" }
            TvApp.parse(response.output)
        }
    }

    override suspend fun launchApp(app: TvApp) = withContext(Dispatchers.IO) {
        mutex.withLock {
            check(status.value.phase == Phase.CONNECTED) { "Connect before opening an app." }
            // TvApp validates shell-safe component characters. Only components returned by the STB are offered.
            val response = checkNotNull(client).shell("am start -n '${app.component}'")
            check(response.exitCode == 0 && !response.allOutput.contains("Error", ignoreCase = true)) {
                "Could not open ${app.name}: ${response.allOutput.take(200)}"
            }
        }
    }

    private fun closeClient() { runCatching { client?.close() }; client = null }
}

fun errorDetail(error: Throwable): String = generateSequence(error) { it.cause }
    .mapNotNull { it.message }.distinct().joinToString(": ").take(400).ifBlank { error.javaClass.simpleName }
