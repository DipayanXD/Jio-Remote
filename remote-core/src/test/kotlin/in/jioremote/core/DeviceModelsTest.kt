package `in`.jioremote.core

import org.junit.Test
import kotlin.test.*

class DeviceModelsTest {
    @Test fun savedDeviceEncodingRoundTripsAwkwardNames() {
        val device = SavedDevice(
            endpoint = Endpoint("10.0.0.10", 5555),
            name = "Living room | TV\nbox",
            source = DeviceSource.HOTSPOT_PROBE,
            lastConnectedAt = 1_760_000_000_000L,
        )
        val decoded = assertNotNull(SavedDevice.parse(device.encode()))
        assertEquals(device.endpoint, decoded.endpoint)
        assertEquals("Living room | TV box", decoded.name)
        assertEquals(DeviceSource.HOTSPOT_PROBE, decoded.source)
        assertEquals(device.lastConnectedAt, decoded.lastConnectedAt)
    }

    @Test fun malformedSavedDevicesAreIgnored() {
        listOf("", "1|10.0.0.1|5555", "2|10.0.0.1|5555|MANUAL|0|QQ", "1|bad|5555|MANUAL|0|QQ",
            "1|10.0.0.1|5555|MANUAL|0|***").forEach { assertNull(SavedDevice.parse(it)) }
        assertEquals("Set-top box", SavedDevice.cleanName(" \n "))
        assertTrue(SavedDevice.cleanName("x".repeat(100)).length <= SavedDevice.MAX_NAME_LENGTH)
    }

    @Test fun discoveredDevicesDeduplicateAndPreferMdns() {
        val probe = DiscoveredDevice("ADB device", Endpoint("10.0.0.10"), DeviceSource.HOTSPOT_PROBE)
        val mdns = DiscoveredDevice("JioSTB", Endpoint("10.0.0.10"), DeviceSource.MDNS)
        val second = DiscoveredDevice("Other", Endpoint("10.0.0.11"), DeviceSource.HOTSPOT_PROBE)
        val merged = mergeDiscoveredDevices(listOf(probe, second), listOf(mdns))
        assertEquals(2, merged.size)
        assertEquals("JioSTB", merged.first { it.endpoint.host == "10.0.0.10" }.name)
        assertEquals(DeviceSource.MDNS, merged.first().source)
    }

    @Test fun savedDevicesSortNewestFirstWithoutDuplicates() {
        val old = SavedDevice(Endpoint("10.0.0.11"), "Old", lastConnectedAt = 10)
        val new = SavedDevice(Endpoint("10.0.0.10"), "New", lastConnectedAt = 20)
        assertEquals(listOf(new, old), sortSavedDevices(listOf(old, new, old.copy(name = "Duplicate"))))
    }

    @Test fun privateSubnetProbeIsExactlyOneNarrow24() {
        val subnet = assertNotNull(Ipv4Subnet.of("10.0.0.16"))
        assertEquals("10.0.0.0/24", subnet.cidr)
        val hosts = subnet.hostAddresses(exclude = setOf("10.0.0.16"))
        assertEquals(253, hosts.size)
        assertTrue("10.0.0.1" in hosts)
        assertTrue("10.0.0.254" in hosts)
        assertFalse("10.0.0.0" in hosts)
        assertFalse("10.0.0.255" in hosts)
        assertFalse("10.0.0.16" in hosts)
        assertEquals("172.20.5.0/24", assertNotNull(Ipv4Subnet.of("172.20.5.9")).cidr)
        assertNull(Ipv4Subnet.of("172.32.5.9"))
        assertNull(Ipv4Subnet.of("8.8.8.8"))
        assertNull(Ipv4Subnet.of("10.0.0"))
    }

    @Test fun hotspotSubnetIgnoresCellularAndVpnInterfaces() {
        val interfaces = listOf(
            InterfaceSnapshot("rmnet_data1", true, false, addresses = listOf(InterfaceAddressSnapshot("192.0.0.2", 27))),
            InterfaceSnapshot("vgate0", true, false, true, listOf(InterfaceAddressSnapshot("172.30.246.169", 32))),
            InterfaceSnapshot("wlan2", true, false, addresses = listOf(InterfaceAddressSnapshot("10.0.0.16", 24))),
        )
        assertEquals("10.0.0.0/24", assertNotNull(selectHotspotSubnet(interfaces)).cidr)
        assertNull(selectHotspotSubnet(interfaces.dropLast(1)))
        assertNull(selectHotspotSubnet(listOf(interfaces[2].copy(isUp = false))))
    }

    @Test fun reconnectDelaysAreBoundedExponential() {
        assertEquals(listOf(1_000L, 2_000L, 4_000L), ReconnectPolicy.delays())
        assertEquals(listOf(500L, 1_000L, 2_000L), ReconnectPolicy.delays(baseMillis = 500, retries = 3))
        assertEquals(listOf(1_000L, 2_000L, 3_000L), ReconnectPolicy.delays(maxMillis = 3_000))
        assertTrue(ReconnectPolicy.delays().zipWithNext().all { (a, b) -> b >= a })
    }

    @Test fun identityParserUsesFallbacksAndRejectsPlaceholders() {
        val parsed = parseAdbDeviceIdentity("JioSTB\nSetTopBox-0001\nJMSC200A\n")
        assertEquals("JioSTB", parsed.name)
        assertEquals("JMSC200A", parsed.model)
        assertEquals("SetTopBox-0001", parseAdbDeviceIdentity("null\nSetTopBox-0001\nJMSC200A").name)
        assertEquals("JMSC200A", parseAdbDeviceIdentity("\n\nJMSC200A").name)
        assertNull(parseAdbDeviceIdentity("null\nunknown\n\n").name)
    }
}
