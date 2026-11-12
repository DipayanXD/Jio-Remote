package `in`.jioremote.core

import dadb.AdbKeyPair
import dadb.AdbShellResponse
import dadb.Dadb
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket
import java.security.interfaces.RSAPublicKey
import java.util.concurrent.atomic.AtomicBoolean

class AdbRemoteBackend(
    private val identity: IdentityProvider,
    private val commandTimeoutMillis: Long,
    private val reconnectDelaysMillis: List<Long>,
) : RemoteBackend {
    constructor(identity: IdentityProvider) : this(
        identity,
        DEFAULT_COMMAND_TIMEOUT_MILLIS,
        ReconnectPolicy.delays(),
    )

    init {
        require(commandTimeoutMillis in 100L..60_000L)
        require(reconnectDelaysMillis.all { it in 0L..60_000L })
    }

    private val mutableStatus = MutableStateFlow(ConnectionStatus())
    override val status = mutableStatus.asStateFlow()
    private val mutex = Mutex()

    @Volatile
    private var client: Dadb? = null

    override suspend fun checkTcp(endpoint: Endpoint): String = withContext(Dispatchers.IO) {
        Socket().use { it.connect(InetSocketAddress(endpoint.host, endpoint.port), 4000) }
        "TCP reachable at $endpoint. ADB authorization has not been checked."
    }

    override suspend fun connect(endpoint: Endpoint) = withContext(Dispatchers.IO) {
        mutex.withLock {
            closeClient()
            mutableStatus.value = ConnectionStatus(
                Phase.CONNECTING,
                "Connecting to $endpoint. Watch the TV for an ADB authorization prompt (up to 30 seconds).",
                endpoint,
            )
            try {
                openClient(endpoint)
            } catch (e: CancellationException) {
                closeClient()
                throw e
            } catch (e: Exception) {
                closeClient()
                mutableStatus.value = ConnectionStatus(
                    Phase.ERROR,
                    "ADB connection failed: ${errorDetail(e)}. If TCP works, check the TV for approval of " +
                        "JioRemote@Android. Windows authorization does not authorize this app. " +
                        "A missing prompt does not prove the key was rejected.",
                    endpoint,
                )
            }
        }
    }

    override suspend fun reconnect(endpoint: Endpoint): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            closeClient()
            val attempts = reconnectDelaysMillis.size + 1
            var lastFailure: Exception? = null
            for (attempt in 1..attempts) {
                if (attempt > 1) delay(reconnectDelaysMillis[attempt - 2])
                mutableStatus.value = ConnectionStatus(
                    Phase.RECONNECTING,
                    "Reconnecting to $endpoint (attempt $attempt of $attempts)…",
                    endpoint,
                )
                try {
                    openClient(endpoint)
                    return@withLock true
                } catch (e: CancellationException) {
                    closeClient()
                    throw e
                } catch (e: Exception) {
                    lastFailure = e
                    closeClient()
                }
            }
            mutableStatus.value = ConnectionStatus(
                Phase.ERROR,
                "Reconnect failed after $attempts attempts: ${errorDetail(lastFailure ?: IllegalStateException("unknown failure"))}. " +
                    "Tap Connect to try again.",
                endpoint,
            )
            false
        }
    }

    override suspend fun verifySession(): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (mutableStatus.value.phase != Phase.CONNECTED) return@withLock false
            val endpoint = mutableStatus.value.endpoint ?: return@withLock false
            try {
                val result = runShell("Session check") { "echo JIO_REMOTE_ALIVE" }
                if (result.exitCode == 0 && result.output.trim() == "JIO_REMOTE_ALIVE") {
                    true
                } else {
                    markLost(endpoint, "session check returned exit ${result.exitCode}")
                    false
                }
            } catch (e: CancellationException) {
                closeClient()
                throw e
            } catch (e: Exception) {
                closeClient()
                markLost(endpoint, errorDetail(e))
                false
            }
        }
    }

    override suspend fun disconnect() = withContext(Dispatchers.IO) {
        mutex.withLock {
            closeClient()
            mutableStatus.value = ConnectionStatus(message = "Disconnected.")
        }
    }

    override suspend fun send(command: RemoteCommand) = withContext(Dispatchers.IO) {
        mutex.withLock {
            check(mutableStatus.value.phase == Phase.CONNECTED) { "Connect before sending commands." }
            val endpoint = mutableStatus.value.endpoint
            val result = try {
                runShell("Sending ${command.name}") { "input keyevent ${command.keyCode}" }
            } catch (e: CancellationException) {
                closeClient()
                throw e
            } catch (e: Exception) {
                closeClient()
                endpoint?.let { markLost(it, errorDetail(e)) }
                throw e
            }
            // A non-zero shell result means the STB answered; that is not a lost connection.
            check(result.exitCode == 0 && result.allOutput.isBlank()) {
                "STB refused command: ${result.allOutput.take(200)} (exit ${result.exitCode})"
            }
        }
    }

    override suspend fun listApps(): List<TvApp> = withContext(Dispatchers.IO) {
        mutex.withLock {
            check(mutableStatus.value.phase == Phase.CONNECTED) { "Connect to load TV apps." }
            val endpoint = mutableStatus.value.endpoint
            val response = try {
                runShell("Loading TV apps") {
                    "cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LEANBACK_LAUNCHER"
                }
            } catch (e: CancellationException) {
                closeClient()
                throw e
            } catch (e: Exception) {
                closeClient()
                endpoint?.let { markLost(it, errorDetail(e)) }
                throw e
            }
            check(response.exitCode == 0) { "This STB cannot list TV apps: ${response.allOutput.take(200)}" }
            TvApp.parse(response.output)
        }
    }

    override suspend fun launchApp(app: TvApp) = withContext(Dispatchers.IO) {
        mutex.withLock {
            check(mutableStatus.value.phase == Phase.CONNECTED) { "Connect before opening an app." }
            val endpoint = mutableStatus.value.endpoint
            val response = try {
                // TvApp validates shell-safe component characters. Only components returned by the STB are offered.
                runShell("Opening ${app.name}") { "am start -n '${app.component}'" }
            } catch (e: CancellationException) {
                closeClient()
                throw e
            } catch (e: Exception) {
                closeClient()
                endpoint?.let { markLost(it, errorDetail(e)) }
                throw e
            }
            check(response.exitCode == 0 && !response.allOutput.contains("Error", ignoreCase = true)) {
                "Could not open ${app.name}: ${response.allOutput.take(200)}"
            }
        }
    }

    private suspend fun openClient(endpoint: Endpoint) {
        val keys = identity.load()
        val adb = Dadb.create(
            endpoint.host,
            endpoint.port,
            AdbKeyPair(keys.private, adbPublicKey(keys.public as RSAPublicKey)),
            connectTimeout = 4000,
            socketTimeout = 30_000,
        )
        client = adb
        val probe = runShell("ADB verification") { "echo JIO_REMOTE_READY" }
        check(probe.exitCode == 0 && probe.output.trim() == "JIO_REMOTE_READY") {
            "ADB shell verification failed."
        }
        val identityOutput = runShell("Reading the STB name") {
            "settings get global device_name; getprop net.hostname; getprop ro.product.model"
        }
        val device = parseAdbDeviceIdentity(identityOutput.output)
        mutableStatus.value = ConnectionStatus(
            Phase.CONNECTED,
            "ADB shell verified • $endpoint",
            endpoint,
            deviceName = device.name,
            deviceModel = device.model,
        )
    }

    private suspend fun runShell(label: String, command: () -> String): AdbShellResponse =
        withStallWatchdog(label) { checkNotNull(client).shell(command()) }

    /**
     * Dadb's socket read can block for its 30 s authorization window. A separate watchdog closes
     * that socket at the shorter command deadline, which aborts the blocked read immediately.
     */
    private suspend fun <T> withStallWatchdog(label: String, block: () -> T): T {
        val expired = AtomicBoolean(false)
        val completed = AtomicBoolean(false)
        val result = try {
            coroutineScope {
                val watchdog = launch(Dispatchers.IO) {
                    try {
                        delay(commandTimeoutMillis)
                        expired.set(true)
                        abortClient()
                    } finally {
                        // Also runs when the caller's lifecycle cancels the watchdog while shell is blocked.
                        if (!completed.get()) abortClient()
                    }
                }
                try {
                    block()
                } finally {
                    completed.set(true)
                    watchdog.cancel()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (expired.get()) throw StalledCommandException(label, commandTimeoutMillis, e)
            throw e
        }
        if (expired.get()) throw StalledCommandException(label, commandTimeoutMillis)
        return result
    }

    private fun markLost(endpoint: Endpoint, detail: String) {
        mutableStatus.value = ConnectionStatus(
            Phase.RECONNECTING,
            "Connection lost: ${detail.take(220)}. Reconnecting…",
            endpoint,
        )
    }

    private fun abortClient() {
        runCatching { client?.close() }
        client = null
    }

    private fun closeClient() = abortClient()

    companion object {
        const val DEFAULT_COMMAND_TIMEOUT_MILLIS = 8_000L
    }
}

private class StalledCommandException(
    label: String,
    timeoutMillis: Long,
    cause: Throwable? = null,
) : IllegalStateException("$label timed out after ${timeoutMillis / 1000.0}s. The connection was closed.", cause)

internal data class AdbDeviceIdentity(val name: String?, val model: String?)

/** Parses `device_name`, `net.hostname`, `ro.product.model` in that order. */
internal fun parseAdbDeviceIdentity(output: String): AdbDeviceIdentity {
    val lines = output.lines().map(String::trim)
    fun usable(value: String?): String? = value?.takeIf {
        it.isNotBlank() && !it.equals("null", ignoreCase = true) && it != "unknown"
    }
    val deviceName = usable(lines.getOrNull(0))
    val hostname = usable(lines.getOrNull(1))
    val model = usable(lines.getOrNull(2))
    return AdbDeviceIdentity(
        name = SavedDevice.cleanName(deviceName ?: hostname ?: model ?: "", fallback = "").ifBlank { null },
        model = model,
    )
}

fun errorDetail(error: Throwable): String = generateSequence(error) { it.cause }
    .mapNotNull { it.message }.distinct().joinToString(": ").take(400).ifBlank { error.javaClass.simpleName }
