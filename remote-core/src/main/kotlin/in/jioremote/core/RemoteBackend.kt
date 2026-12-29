package `in`.jioremote.core

import kotlinx.coroutines.flow.StateFlow

data class Endpoint(val host: String, val port: Int = DEFAULT_PORT) {
    init {
        require(host.split('.').let { parts -> parts.size == 4 && parts.all { p ->
            p.isNotEmpty() && p.all(Char::isDigit) && p.toIntOrNull() in 0..255
        } }) { "Enter a valid IPv4 address, for example 192.168.1.50." }
        require(port in 1..65535) { "Port must be between 1 and 65535." }
    }
    override fun toString() = "$host:$port"

    companion object {
        const val DEFAULT_PORT = 5555
    }
}

enum class RemoteCommand(val keyCode: Int) {
    UP(19), DOWN(20), LEFT(21), RIGHT(22), SELECT(23), HOME(3), BACK(4),
    VOLUME_UP(24), VOLUME_DOWN(25), PLAY_PAUSE(85), POWER(26),
    MEDIA_PREVIOUS(88), MEDIA_NEXT(87)
}

enum class Phase { DISCONNECTED, CONNECTING, RECONNECTING, CONNECTED, ERROR }

data class ConnectionStatus(
    val phase: Phase = Phase.DISCONNECTED,
    val message: String = "Connect to your Jio set-top box.",
    val endpoint: Endpoint? = null,
    val deviceName: String? = null,
    val deviceModel: String? = null,
)

interface RemoteBackend {
    val status: StateFlow<ConnectionStatus>
    suspend fun checkTcp(endpoint: Endpoint): String

    /** Interactive connection with a longer window for first-time ADB authorization. */
    suspend fun connect(endpoint: Endpoint)

    /** Bounded automatic retries with exponential backoff. Never throws for an ordinary failure. */
    suspend fun reconnect(endpoint: Endpoint): Boolean

    /** Returns true when the existing ADB session still answers. Marks the session lost if not. */
    suspend fun verifySession(): Boolean
    suspend fun disconnect()
    suspend fun send(command: RemoteCommand)
    suspend fun listApps(): List<TvApp>
    suspend fun launchApp(app: TvApp)
}
