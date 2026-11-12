package `in`.jioremote.core

import java.util.Base64

/** How an endpoint was found. The app never presents a guessed transport as a working one. */
enum class DeviceSource(val label: String) {
    MDNS("mDNS"),
    HOTSPOT_PROBE("Hotspot probe"),
    MANUAL("Manual");
}

/** A candidate endpoint returned by discovery. TCP reachability is verified before it is shown. */
data class DiscoveredDevice(
    val name: String,
    val endpoint: Endpoint,
    val source: DeviceSource,
    val detail: String = "",
)

/** A device the user has connected to (or explicitly checked) on this phone. */
data class SavedDevice(
    val endpoint: Endpoint,
    val name: String,
    val source: DeviceSource = DeviceSource.MANUAL,
    val lastConnectedAt: Long = 0L,
) {
    fun encode(): String {
        val encodedName = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(name.toByteArray(Charsets.UTF_8))
        return "$VERSION|${endpoint.host}|${endpoint.port}|${source.name}|$lastConnectedAt|$encodedName"
    }

    companion object {
        const val MAX_NAME_LENGTH = 40
        private const val VERSION = "1"

        /** Names are displayed in single-line UI, so control characters never belong in them. */
        fun cleanName(value: String, fallback: String = "Set-top box"): String = value
            .map { if (it.isISOControl()) ' ' else it }
            .joinToString("")
            .trim()
            .replace(Regex("\\s+"), " ")
            .take(MAX_NAME_LENGTH)
            .trim()
            .ifBlank { fallback }

        fun parse(encoded: String): SavedDevice? {
            val parts = encoded.split('|', limit = 6)
            if (parts.size != 6 || parts[0] != VERSION) return null
            val endpoint = runCatching { Endpoint(parts[1], parts[2].toInt()) }.getOrNull() ?: return null
            val source = runCatching { DeviceSource.valueOf(parts[3]) }.getOrDefault(DeviceSource.MANUAL)
            val lastConnectedAt = parts[4].toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            val name = runCatching {
                String(Base64.getUrlDecoder().decode(parts[5]), Charsets.UTF_8)
            }.getOrNull() ?: return null
            return SavedDevice(endpoint, cleanName(name), source, lastConnectedAt)
        }
    }
}

/**
 * Merges results from multiple scans. An endpoint is shown once; passive mDNS information is
 * preferred over a bare reachability probe because it carries a real service/device name.
 */
fun mergeDiscoveredDevices(vararg lists: List<DiscoveredDevice>): List<DiscoveredDevice> {
    val merged = LinkedHashMap<Endpoint, DiscoveredDevice>()
    for (list in lists) {
        for (device in list) {
            val current = merged[device.endpoint]
            if (current == null || sourceRank(device.source) < sourceRank(current.source)) {
                merged[device.endpoint] = device
            }
        }
    }
    return merged.values.sortedWith(
        compareBy<DiscoveredDevice> { sourceRank(it.source) }
            .thenBy { it.name.lowercase() }
            .thenBy { it.endpoint.host },
    )
}

/** Orders saved devices with the most recently connected first, without ever inventing a record. */
fun sortSavedDevices(devices: List<SavedDevice>): List<SavedDevice> = devices
    .distinctBy { it.endpoint }
    .sortedWith(compareByDescending<SavedDevice> { it.lastConnectedAt }.thenBy { it.name.lowercase() })

private fun sourceRank(source: DeviceSource): Int = when (source) {
    DeviceSource.MDNS -> 0
    DeviceSource.HOTSPOT_PROBE -> 1
    DeviceSource.MANUAL -> 2
}
