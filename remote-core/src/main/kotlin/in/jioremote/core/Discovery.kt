package `in`.jioremote.core

/**
 * A deliberately narrow IPv4 probe scope. Even when the phone interface has a wider prefix,
 * the probe is limited to this one /24 and never includes the network or broadcast address.
 */
data class Ipv4Subnet(val network: String, val prefixLength: Int = 24) {
    init {
        val octets = network.split('.').mapNotNull(String::toIntOrNull)
        require(octets.size == 4 && octets.all { it in 0..255 }) { "Invalid IPv4 network." }
        require(prefixLength == 24) { "Only /24 probe scopes are supported." }
    }

    val cidr: String get() = "$network/$prefixLength"

    /** Up to 254 unicast hosts, excluding the phone's own addresses. */
    fun hostAddresses(exclude: Set<String> = emptySet()): List<String> {
        val prefix = network.substringBeforeLast('.')
        return (1..254).map { "$prefix.$it" }.filterNot(exclude::contains)
    }

    companion object {
        /** Returns the private /24 that contains [address], or null for invalid/public addresses. */
        fun of(address: String): Ipv4Subnet? {
            val octets = address.split('.').mapNotNull(String::toIntOrNull)
            if (octets.size != 4 || octets.any { it !in 0..255 }) return null
            if (!isPrivateIpv4(address)) return null
            return Ipv4Subnet("${octets[0]}.${octets[1]}.${octets[2]}.0")
        }
    }
}

fun isPrivateIpv4(host: String): Boolean {
    val octets = host.split('.').mapNotNull(String::toIntOrNull)
    if (octets.size != 4 || octets.any { it !in 0..255 }) return false
    return when {
        octets[0] == 10 -> true
        octets[0] == 172 && octets[1] in 16..31 -> true
        octets[0] == 192 && octets[1] == 168 -> true
        else -> false
    }
}

data class InterfaceAddressSnapshot(val address: String, val prefixLength: Int = 24)

data class InterfaceSnapshot(
    val name: String,
    val isUp: Boolean,
    val isLoopback: Boolean,
    val isPointToPoint: Boolean = false,
    val addresses: List<InterfaceAddressSnapshot> = emptyList(),
)

/**
 * Picks the Wi-Fi/hotspot /24 and deliberately ignores cellular, VPN and point-to-point
 * interfaces. This is used only to describe the scope of an explicitly confirmed probe.
 */
fun selectHotspotSubnet(interfaces: List<InterfaceSnapshot>): Ipv4Subnet? {
    val usable = interfaces.filter { iface ->
        iface.isUp && !iface.isLoopback && !iface.isPointToPoint &&
            EXCLUDED_INTERFACE_PREFIXES.none { iface.name.lowercase().startsWith(it) }
    }
    val preferred = usable.filter { iface ->
        PREFERRED_INTERFACE_PREFIXES.any { iface.name.lowercase().startsWith(it) }
    }
    return (preferred + usable).firstNotNullOfOrNull { iface ->
        iface.addresses.asSequence()
            .filter { it.address.isNotBlank() }
            .mapNotNull { Ipv4Subnet.of(it.address) }
            .firstOrNull()
    }
}

data class DiscoveryOutcome(
    val devices: List<DiscoveredDevice> = emptyList(),
    val message: String = "",
)

/** Android-specific implementation is injected so discovery never leaks into the ADB transport. */
interface DeviceDiscovery {
    /** Passive NSD/mDNS search. No network sweep and no ADB session. */
    suspend fun discoverMdns(): DiscoveryOutcome

    /** User-confirmed TCP 5555 reachability probe of one private /24. */
    suspend fun probeHotspot(): DiscoveryOutcome

    /** Read-only description of the probe scope, used in the confirmation dialog. */
    suspend fun localSubnet(): Ipv4Subnet?
}

/** Bounded exponential retry policy shared by the backend and its unit tests. */
object ReconnectPolicy {
    fun delays(
        baseMillis: Long = 1_000L,
        retries: Int = 3,
        factor: Int = 2,
        maxMillis: Long = 8_000L,
    ): List<Long> {
        require(baseMillis > 0)
        require(retries in 0..10)
        require(factor >= 1)
        require(maxMillis >= baseMillis)
        var value = baseMillis
        return List(retries) {
            val delay = value.coerceAtMost(maxMillis)
            value = if (value > maxMillis / factor) maxMillis else value * factor
            delay
        }
    }
}

private val PREFERRED_INTERFACE_PREFIXES = listOf("wlan", "ap", "softap", "swlan", "wifi")
private val EXCLUDED_INTERFACE_PREFIXES = listOf(
    "rmnet", "ccmni", "pdp", "vgate", "tun", "tap", "dummy", "p2p", "lo",
)
