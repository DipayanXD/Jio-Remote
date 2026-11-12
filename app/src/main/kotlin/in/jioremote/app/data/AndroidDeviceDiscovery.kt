package `in`.jioremote.app.data

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.util.Log
import `in`.jioremote.core.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume

/**
 * Passive mDNS discovery plus a deliberately narrow, user-confirmed TCP 5555 probe.
 *
 * No scan runs in the background: the ViewModel starts one when the Devices sheet is opened or
 * when the user taps Scan Again / Probe. No ADB session is opened during discovery, so the app
 * never triggers an authorization prompt just to list candidates.
 */
@Suppress("DEPRECATION")
class AndroidDeviceDiscovery(private val context: Context) : DeviceDiscovery {
    private val nsd: NsdManager? = context.applicationContext.getSystemService(NsdManager::class.java)

    override suspend fun discoverMdns(): DiscoveryOutcome = withContext(Dispatchers.IO) {
        val manager = nsd ?: return@withContext DiscoveryOutcome(
            message = "mDNS discovery is unavailable on this phone. Use the hotspot probe or manual IP.",
        )
        val queue = ConcurrentLinkedQueue<FoundService>()
        val listeners = mutableListOf<NsdManager.DiscoveryListener>()
        val setupError = AtomicReference<String?>(null)
        val multicastLock = acquireMulticastLock()
        try {
            for (serviceType in MDNS_SERVICE_TYPES) {
                val listener = object : NsdManager.DiscoveryListener {
                    override fun onDiscoveryStarted(serviceType: String) = Unit
                    override fun onDiscoveryStopped(serviceType: String) = Unit
                    override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                        queue += FoundService(serviceInfo, serviceType)
                    }

                    override fun onServiceLost(serviceInfo: NsdServiceInfo) = Unit
                    override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                        setupError.compareAndSet(null, "mDNS search failed for $serviceType (error $errorCode)")
                    }

                    override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
                }
                listeners += listener
                runCatching { manager.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, listener) }
                    .onFailure { setupError.compareAndSet(null, it.message ?: "mDNS could not start") }
            }
            delay(MDNS_WINDOW_MILLIS)
        } catch (e: CancellationException) {
            throw e
        } finally {
            listeners.forEach { listener -> runCatching { manager.stopServiceDiscovery(listener) } }
            runCatching { multicastLock?.release() }
        }

        var androidTvRemoteCount = 0
        var tlsAdbCount = 0
        val devices = mutableListOf<DiscoveredDevice>()
        val ownAddresses = interfaceSnapshots().flatMap { iface ->
            iface.addresses.map { it.address }
        }.toSet()
        for (found in queue.toList().take(MAX_MDNS_CANDIDATES)) {
            when (found.serviceType) {
                ANDROID_TV_REMOTE_SERVICE -> {
                    androidTvRemoteCount++
                    continue // v2 is not implemented by this app; never present it as connectable.
                }
                ADB_TLS_CONNECT_SERVICE -> {
                    tlsAdbCount++
                    continue // Dadb 2.0 talks plain ADB; TLS wireless-debugging endpoints are unsupported.
                }
            }
            val resolved = resolve(found.info) ?: continue
            val addresses = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                resolved.hostAddresses
            } else {
                listOfNotNull(resolved.host)
            }
            val ipv4 = addresses.filterIsInstance<Inet4Address>().firstOrNull() ?: continue
            val host = ipv4.hostAddress ?: continue
            if (host in ownAddresses) continue
            val port = resolved.port.takeIf { it in 1..65535 } ?: 5555
            if (!tcpReachable(host, port, TCP_VERIFY_TIMEOUT_MILLIS)) continue
            devices += DiscoveredDevice(
                name = discoverName(resolved),
                endpoint = Endpoint(host, port),
                source = DeviceSource.MDNS,
                detail = "TCP reachable · authorization checked on connect",
            )
        }
        val merged = mergeDiscoveredDevices(devices)
        val message = when {
            merged.isNotEmpty() -> "Found ${merged.size} reachable ADB endpoint(s) via mDNS."
            androidTvRemoteCount > 0 -> "Found Android TV Remote v2 advertising, but no plain ADB mDNS endpoint. " +
                "This app uses ADB; v2 control is not implemented."
            tlsAdbCount > 0 -> "Found wireless-debugging (TLS) advertising, but no plain ADB endpoint."
            setupError.get() != null -> "mDNS search could not start: ${setupError.get()}. " +
                "Use the hotspot probe or manual IP."
            else -> "No ADB endpoints found via mDNS. You can probe this hotspot or connect by IP."
        }
        Log.i(TAG, "mDNS: ${merged.size} usable, $androidTvRemoteCount v2, $tlsAdbCount TLS; ${message.take(120)}")
        DiscoveryOutcome(merged, message)
    }

    override suspend fun probeHotspot(): DiscoveryOutcome = withContext(Dispatchers.IO) {
        val interfaces = interfaceSnapshots()
        val subnet = selectHotspotSubnet(interfaces) ?: return@withContext DiscoveryOutcome(
            message = "No private Wi-Fi subnet was found. Keep the phone's hotspot on or use manual IP.",
        )
        val ownAddresses = interfaces.flatMap { iface -> iface.addresses.map { it.address } }.toSet()
        val hosts = subnet.hostAddresses(exclude = ownAddresses)
        if (hosts.isEmpty()) {
            return@withContext DiscoveryOutcome(message = "No probeable hosts exist in ${subnet.cidr}.")
        }
        val found = ConcurrentLinkedQueue<DiscoveredDevice>()
        val permits = Semaphore(PROBE_CONCURRENCY)
        coroutineScope {
            hosts.map { host ->
                async {
                    permits.withPermit {
                        if (tcpReachable(host, 5555, PROBE_TIMEOUT_MILLIS)) {
                            found += DiscoveredDevice(
                                name = "ADB device",
                                endpoint = Endpoint(host, 5555),
                                source = DeviceSource.HOTSPOT_PROBE,
                                detail = "TCP reachable · authorization checked on connect",
                            )
                        }
                    }
                }
            }.awaitAll()
        }
        val devices = found.sortedBy { it.endpoint.host }
        val message = "Probed ${subnet.cidr} · ${devices.size} endpoint(s) with TCP 5555 open. " +
            "Authorization is checked only when you connect."
        Log.i(TAG, "Probe ${subnet.cidr}: ${devices.map { it.endpoint.toString() }}")
        DiscoveryOutcome(devices, message)
    }

    override suspend fun localSubnet(): Ipv4Subnet? = withContext(Dispatchers.IO) {
        selectHotspotSubnet(interfaceSnapshots())
    }

    private suspend fun resolve(info: NsdServiceInfo): NsdServiceInfo? {
        val manager = nsd ?: return null
        return withTimeoutOrNull(RESOLVE_TIMEOUT_MILLIS) {
            suspendCancellableCoroutine { continuation ->
                val listener = object : NsdManager.ResolveListener {
                    override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                        if (continuation.isActive) continuation.resume(null)
                    }

                    override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                        if (continuation.isActive) continuation.resume(serviceInfo)
                    }
                }
                try {
                    manager.resolveService(info, listener)
                } catch (e: Exception) {
                    if (continuation.isActive) continuation.resume(null)
                }
            }
        }
    }

    private fun acquireMulticastLock(): WifiManager.MulticastLock? = runCatching {
        val wifi = context.applicationContext.getSystemService(WifiManager::class.java) ?: return null
        wifi.createMulticastLock("jio-remote-mdns").apply {
            setReferenceCounted(false)
            acquire()
        }
    }.getOrNull()

    private fun tcpReachable(host: String, port: Int, timeoutMillis: Int): Boolean = runCatching {
        Socket().use { it.connect(InetSocketAddress(host, port), timeoutMillis) }
    }.isSuccess

    private fun discoverName(info: NsdServiceInfo): String {
        val txtName = listOf("name", "model", "device", "hostname", "md").firstNotNullOfOrNull { key ->
            runCatching { info.attributes[key]?.toString(Charsets.UTF_8)?.trim() }.getOrNull()
                ?.takeIf { it.isNotBlank() }
        }
        val serviceName = info.serviceName.orEmpty()
            .removeSuffix(".local")
            .removeSuffix(".local.")
            .trim()
        val usableServiceName = serviceName.takeIf {
            it.length in 3..SavedDevice.MAX_NAME_LENGTH &&
                !it.startsWith("adb-", ignoreCase = true) &&
                !it.contains("android tv remote", ignoreCase = true)
        }
        return SavedDevice.cleanName(txtName ?: usableServiceName ?: "Android ADB device", "Android ADB device")
    }

    private fun interfaceSnapshots(): List<InterfaceSnapshot> = runCatching {
        val result = mutableListOf<InterfaceSnapshot>()
        val interfaces = NetworkInterface.getNetworkInterfaces() ?: return emptyList()
        while (interfaces.hasMoreElements()) {
            val nif = interfaces.nextElement()
            runCatching {
                val addresses = nif.interfaceAddresses.mapNotNull { address ->
                    (address.address as? Inet4Address)?.hostAddress?.let {
                        InterfaceAddressSnapshot(it, address.networkPrefixLength.toInt())
                    }
                }
                result += InterfaceSnapshot(
                    name = nif.name,
                    isUp = nif.isUp,
                    isLoopback = nif.isLoopback,
                    isPointToPoint = nif.isPointToPoint,
                    addresses = addresses,
                )
            }
        }
        result
    }.getOrDefault(emptyList())

    private data class FoundService(val info: NsdServiceInfo, val serviceType: String)

    companion object {
        private const val TAG = "JioRemoteDiscovery"
        private const val ANDROID_TV_REMOTE_SERVICE = "_androidtvremote2._tcp"
        private const val ADB_SERVICE = "_adb._tcp"
        private const val ADB_TLS_CONNECT_SERVICE = "_adb-tls-connect._tcp"
        private val MDNS_SERVICE_TYPES = listOf(ANDROID_TV_REMOTE_SERVICE, ADB_SERVICE, ADB_TLS_CONNECT_SERVICE)
        private const val MDNS_WINDOW_MILLIS = 5_500L
        private const val RESOLVE_TIMEOUT_MILLIS = 2_500L
        private const val MAX_MDNS_CANDIDATES = 12
        private const val TCP_VERIFY_TIMEOUT_MILLIS = 1_500
        private const val PROBE_CONCURRENCY = 32
        private const val PROBE_TIMEOUT_MILLIS = 900
    }
}
