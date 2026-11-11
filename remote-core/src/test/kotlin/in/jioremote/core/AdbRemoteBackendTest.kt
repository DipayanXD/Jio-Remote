package `in`.jioremote.core

import kotlinx.coroutines.runBlocking
import org.junit.Test
import java.net.ServerSocket
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.interfaces.RSAPublicKey
import java.util.Base64
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.*

class AdbRemoteBackendTest {
    private val keys = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()

    @Test fun validatesEndpoints() {
        listOf("", "host", "1.2.3", "1.2.3.256", "1.2.3.-1", "1.2.3.4;reboot").forEach {
            assertFailsWith<IllegalArgumentException> { Endpoint(it) }
        }
        assertFailsWith<IllegalArgumentException> { Endpoint("127.0.0.1", 0) }
        assertEquals(65535, Endpoint("127.0.0.1", 65535).port)
    }

    @Test fun publicKeyWireFormatMatchesIdentity() {
        val text = adbPublicKey(keys.public as RSAPublicKey).toString(Charsets.UTF_8)
        assertTrue(text.endsWith(" JioRemote@Android\u0000"))
        val wire = ByteBuffer.wrap(Base64.getDecoder().decode(text.substringBefore(' '))).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(524, wire.capacity())
        assertEquals(64, wire.int)
        val inverse = wire.int
        val words = ByteArray(256).also(wire::get)
        assertEquals((keys.public as RSAPublicKey).modulus, java.math.BigInteger(1, words.reversedArray()))
        val lowWord = ByteBuffer.wrap(words).order(ByteOrder.LITTLE_ENDIAN).int
        assertEquals(-1, lowWord * inverse)
        wire.position(520)
        assertEquals(65537, wire.int)
    }

    @Test fun authenticatesFreshKeyAndSendsEveryCommand() = runBlocking {
        ServerSocket(0).use { server ->
            val executor = Executors.newSingleThreadExecutor()
            try {
                val future = executor.submit<List<String>> {
                    server.accept().use { socket ->
                        socket.soTimeout = 5000
                        assertEquals("CNXN", socket.readPacket().name)
                        val token = ByteArray(20) { it.toByte() }
                        socket.packet("AUTH", 1, 0, token)
                        val signature = socket.readPacket()
                        assertEquals(2, signature.a)
                        // ADB signs a SHA-1 digest, so verify the recovered PKCS#1 block directly.
                        val rsa = javax.crypto.Cipher.getInstance("RSA/ECB/PKCS1Padding")
                        rsa.init(javax.crypto.Cipher.DECRYPT_MODE, keys.public)
                        assertContentEquals(token, rsa.doFinal(signature.data).takeLast(20).toByteArray())
                        socket.packet("AUTH", 1, 0, token)
                        val offeredKey = socket.readPacket()
                        assertEquals(3, offeredKey.a)
                        assertContentEquals(adbPublicKey(keys.public as RSAPublicKey), offeredKey.data)
                        socket.packet("CNXN", 0x01000000, 4096, "device::features=shell_v2;\u0000".toByteArray())
                        val commands = mutableListOf<String>()
                        repeat(1 + RemoteCommand.entries.size) {
                            val open = socket.readPacket()
                            assertEquals("OPEN", open.name)
                            commands += open.data.toString(Charsets.UTF_8).trimEnd('\u0000')
                            val local = open.a
                            socket.packet("OKAY", 1, local)
                            val output = if (it == 0) "JIO_REMOTE_READY\n".toByteArray() else byteArrayOf()
                            val stdout = ByteBuffer.allocate(5 + output.size).order(ByteOrder.LITTLE_ENDIAN)
                                .put(1).putInt(output.size).put(output).array()
                            val exit = byteArrayOf(3, 1, 0, 0, 0, 0)
                            socket.packet("WRTE", 1, local, stdout + exit)
                            assertEquals("OKAY", socket.readPacket().name)
                            socket.packet("CLSE", 1, local)
                            assertEquals("CLSE", socket.readPacket().name)
                        }
                        commands
                    }
                }
                val backend = AdbRemoteBackend { keys }
                backend.connect(Endpoint("127.0.0.1", server.localPort))
                assertEquals(Phase.CONNECTED, backend.status.value.phase, backend.status.value.message)
                RemoteCommand.entries.forEach { backend.send(it) }
                backend.disconnect()
                assertEquals(Phase.DISCONNECTED, backend.status.value.phase)
                val commands = future.get(10, TimeUnit.SECONDS)
                RemoteCommand.entries.forEach { command -> assertTrue(commands.any { it.endsWith("input keyevent ${command.keyCode}") }) }
            } finally { executor.shutdownNow() }
        }
    }

    @Test fun refusedConnectionNeverReportsConnected() = runBlocking<Unit> {
        val port = ServerSocket(0).use { it.localPort }
        val backend = AdbRemoteBackend { keys }
        backend.connect(Endpoint("127.0.0.1", port))
        assertEquals(Phase.ERROR, backend.status.value.phase)
        assertFailsWith<IllegalStateException> { backend.send(RemoteCommand.HOME) }
    }

    @Test fun tcpReachabilityDoesNotImplyAdbAuthorization() = runBlocking {
        ServerSocket(0).use { server ->
            val backend = AdbRemoteBackend { keys }
            assertTrue(backend.checkTcp(Endpoint("127.0.0.1", server.localPort)).contains("not been checked"))
            assertEquals(Phase.DISCONNECTED, backend.status.value.phase)
        }
    }

    @Test fun rejectedKeyDoesNotReportConnected() = runBlocking<Unit> {
        ServerSocket(0).use { server ->
            val executor = Executors.newSingleThreadExecutor()
            try {
                val peer = executor.submit {
                    server.accept().use { socket ->
                        socket.soTimeout = 5000
                        socket.readPacket()
                        repeat(2) { socket.packet("AUTH", 1, 0, ByteArray(20)); socket.readPacket() }
                        socket.packet("AUTH", 1, 0, ByteArray(20))
                    }
                }
                val backend = AdbRemoteBackend { keys }
                backend.connect(Endpoint("127.0.0.1", server.localPort))
                assertEquals(Phase.ERROR, backend.status.value.phase)
                assertTrue(backend.status.value.message.contains("unauthorized"))
                peer.get(10, TimeUnit.SECONDS)
            } finally { executor.shutdownNow() }
        }
    }
}

private data class Packet(val name: String, val a: Int, val data: ByteArray)
private fun Socket.readPacket(): Packet {
    val input = getInputStream()
    fun read(size: Int): ByteArray = ByteArray(size).also { bytes ->
        var offset = 0
        while (offset < size) { val count = input.read(bytes, offset, size - offset); check(count > 0); offset += count }
    }
    val header = ByteBuffer.wrap(read(24)).order(ByteOrder.LITTLE_ENDIAN)
    val name = ByteArray(4).also(header::get).toString(Charsets.US_ASCII)
    val a = header.int
    header.int
    val length = header.int
    return Packet(name, a, read(length))
}
private fun Socket.packet(name: String, a: Int, b: Int, data: ByteArray = byteArrayOf()) {
    val command = ByteBuffer.wrap(name.toByteArray()).order(ByteOrder.LITTLE_ENDIAN).int
    val bytes = ByteBuffer.allocate(24 + data.size).order(ByteOrder.LITTLE_ENDIAN)
        .putInt(command).putInt(a).putInt(b).putInt(data.size).putInt(data.sumOf { it.toInt() and 255 })
        .putInt(command.inv()).put(data).array()
    getOutputStream().write(bytes)
    getOutputStream().flush()
}
