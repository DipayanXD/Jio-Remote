package `in`.jioremote.app

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import `in`.jioremote.app.data.SecureIdentity
import `in`.jioremote.core.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeviceSmokeTest {
    @Test fun identityPersists() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val first = SecureIdentity(context).load()
        val second = SecureIdentity(context).load()
        assertArrayEquals(first.public.encoded, second.public.encoded)
        assertArrayEquals(first.private.encoded, second.private.encoded)
        assertFalse(context.noBackupFilesDir.resolve("adb-identity-v1.enc").readBytes()
            .toString(Charsets.ISO_8859_1).contains("PRIVATE KEY"))
    }

    /** Explicit opt-in: sends real TV key events. Never runs against a device by default. */
    @Test fun realStbCommands() = runBlocking {
        val args = InstrumentationRegistry.getArguments()
        assumeTrue(args.getString("realStb") == "true")
        val stbHost = args.getString("stbHost")
        assumeTrue("Pass -e stbHost <ip> to run real STB smoke test", !stbHost.isNullOrBlank())
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val backend = AdbRemoteBackend(SecureIdentity(context))
        val endpoint = Endpoint(stbHost!!, 5555)
        try {
            Log.i("JioRemoteTest", backend.checkTcp(endpoint))
            backend.connect(endpoint)
            assertEquals(backend.status.value.message, Phase.CONNECTED, backend.status.value.phase)
            val commands = listOf(RemoteCommand.HOME, RemoteCommand.UP, RemoteCommand.DOWN,
                RemoteCommand.LEFT, RemoteCommand.RIGHT, RemoteCommand.SELECT, RemoteCommand.BACK, RemoteCommand.HOME)
            for (command in commands) {
                backend.send(command)
                Log.i("JioRemoteTest", "${command.name}: shell exit 0")
                kotlinx.coroutines.delay(1000)
            }
            assertTrue("Live session must answer the health check", backend.verifySession())
            Log.i("JioRemoteTest", "verifySession: live session healthy")
            backend.disconnect()
            assertFalse("A disconnected backend is never reported healthy", backend.verifySession())
            Log.i("JioRemoteTest", "verifySession: disconnected backend not healthy")
            assertTrue("Bounded reconnect must recover the STB session", backend.reconnect(endpoint))
            Log.i("JioRemoteTest", "bounded reconnect: ${backend.status.value.phase}")
            assertEquals("Bounded reconnect", Phase.CONNECTED, backend.status.value.phase)
            assertTrue("Reconnected session must answer the health check", backend.verifySession())
            Log.i("JioRemoteTest", "verifySession: reconnected session healthy")
            backend.disconnect()
            backend.connect(endpoint)
            assertEquals("Persistent-key reconnect", Phase.CONNECTED, backend.status.value.phase)
        } finally { backend.disconnect() }
    }
}
