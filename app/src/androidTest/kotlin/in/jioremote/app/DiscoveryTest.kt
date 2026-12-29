package `in`.jioremote.app

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import `in`.jioremote.app.data.AndroidDeviceDiscovery
import `in`.jioremote.core.DiscoveredDevice
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Hardware discovery checks. mDNS is not guaranteed on a phone-hosted hotspot, so these tests
 * assert honesty (every listed endpoint is reachable) rather than inventing a result.
 * Enable with -e realDiscovery true / -e realProbe true.
 */
@RunWith(AndroidJUnit4::class)
class DiscoveryTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val arguments get() = InstrumentationRegistry.getArguments()

    @Test fun mdnsDiscoveryOnlyReturnsReachableAdbEndpoints() = runBlocking<Unit> {
        assumeTrue(arguments.getString("realDiscovery") == "true")
        val outcome = AndroidDeviceDiscovery(context).discoverMdns()
        Log.i("JioRemoteTest", "mDNS outcome: ${outcome.message} devices=${outcome.devices}")
        outcome.devices.forEach { device -> assertReachable(device) }
        assertTrue("Scan message must be honest", outcome.message.isNotBlank())
    }

    @Test fun hotspotProbeFindsTheConfiguredStbInsideOnePrivate24() = runBlocking<Unit> {
        assumeTrue(arguments.getString("realProbe") == "true")
        val discovery = AndroidDeviceDiscovery(context)
        val subnet = requireNotNull(discovery.localSubnet()) { "A private Wi-Fi /24 must be readable" }
        Log.i("JioRemoteTest", "Probe scope: ${subnet.cidr}")
        assertEquals(24, subnet.prefixLength)
        assertTrue(subnet.network.startsWith("10.") || subnet.network.startsWith("192.168.") ||
            subnet.network.startsWith("172."))

        val outcome = discovery.probeHotspot()
        Log.i("JioRemoteTest", "Probe outcome: ${outcome.message} devices=${outcome.devices}")
        val allowedHosts = subnet.hostAddresses().toSet()
        outcome.devices.forEach { device ->
            assertTrue("Probe escaped its /24: ${device.endpoint}", device.endpoint.host in allowedHosts)
            assertEquals(5555, device.endpoint.port)
            assertReachable(device)
        }

        val stbHost = arguments.getString("stbHost")
        if (!stbHost.isNullOrBlank() && stbHost in allowedHosts) {
            assertTrue(
                "The configured STB $stbHost was not found by the confirmed probe: ${outcome.devices}",
                outcome.devices.any { it.endpoint.host == stbHost },
            )
        } else {
            Log.i("JioRemoteTest", "No in-scope stbHost configured for ${subnet.cidr}; probe target assertion skipped")
        }
    }

    private fun assertReachable(device: DiscoveredDevice) {
        assertFalse(device.name.isBlank())
        val reachable = runCatching {
            Socket().use {
                it.connect(InetSocketAddress(device.endpoint.host, device.endpoint.port), 2000)
            }
        }.isSuccess
        assertTrue("Listed endpoint ${device.endpoint} must answer TCP", reachable)
    }
}
