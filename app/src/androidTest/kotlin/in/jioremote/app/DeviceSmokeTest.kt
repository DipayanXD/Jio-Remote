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
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val backend = AdbRemoteBackend(SecureIdentity(context))
        val endpoint = Endpoint(args.getString("stbHost") ?: "10.0.0.10", 5555)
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
            backend.disconnect()
            backend.connect(endpoint)
            assertEquals("Persistent-key reconnect", Phase.CONNECTED, backend.status.value.phase)
        } finally { backend.disconnect() }
    }
}
