package `in`.jioremote.app.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import `in`.jioremote.core.DeviceSource
import `in`.jioremote.core.Endpoint
import `in`.jioremote.core.SavedDevice
import `in`.jioremote.core.sortSavedDevices
import kotlinx.coroutines.flow.first

private val Context.settings by preferencesDataStore("connection")

class ConnectionSettings(private val context: Context) {
    private val host = stringPreferencesKey("host")
    private val port = intPreferencesKey("port")
    private val legacyHistory = stringSetPreferencesKey("devices")
    private val savedDevices = stringSetPreferencesKey("saved_devices_v1")
    private val savedInitialized = booleanPreferencesKey("saved_devices_initialized")
    private val appearance = stringPreferencesKey("appearance")
    private val layout = stringPreferencesKey("layout")

    suspend fun appearance() = context.settings.data.first()[appearance] ?: "Dark"
    suspend fun layout() = context.settings.data.first()[layout] ?: "Clickpad"
    suspend fun saveAppearance(value: String) { context.settings.edit { it[appearance] = value } }
    suspend fun saveLayout(value: String) { context.settings.edit { it[layout] = value } }

    suspend fun load(): Endpoint? {
        val preferences = context.settings.data.first()
        val savedHost = preferences[host]?.takeIf { it.isNotBlank() } ?: return null
        return runCatching {
            Endpoint(savedHost, preferences[port] ?: Endpoint.DEFAULT_PORT)
        }.getOrNull()
    }

    /**
     * Migrates the Phase 3 endpoint history once, then treats the saved record set as the source
     * of truth. An empty saved set after Forget is not repopulated from the current endpoint.
     */
    suspend fun savedDevices(): List<SavedDevice> {
        val snapshot = context.settings.data.first()
        if (snapshot[savedInitialized] == true) return decode(snapshot[savedDevices].orEmpty())

        var loaded: List<SavedDevice>? = null
        // The migration runs inside the same DataStore transaction as the initialized flag, so a
        // concurrent saveEndpoint() can never be overwritten by a stale read-then-write pair.
        context.settings.edit { preferences ->
            if (preferences[savedInitialized] == true) {
                loaded = decode(preferences[savedDevices].orEmpty())
                return@edit
            }

            val current = preferences[host]?.takeIf { it.isNotBlank() }?.let { savedHost ->
                runCatching {
                    Endpoint(savedHost, preferences[port] ?: Endpoint.DEFAULT_PORT)
                }.getOrNull()
            }
            val legacy = preferences[legacyHistory].orEmpty().mapNotNull { raw ->
                runCatching {
                    Endpoint(raw.substringBefore(':'), raw.substringAfter(':').toInt())
                }.getOrNull()
            }
            val migrated = (legacy + listOfNotNull(current)).distinct().map { endpoint ->
                SavedDevice(endpoint, "Set-top box", DeviceSource.MANUAL, 0L)
            }
            val combined = sortSavedDevices(decode(preferences[savedDevices].orEmpty()) + migrated)
            preferences[savedDevices] = combined.map(SavedDevice::encode).toSet()
            preferences[savedInitialized] = true
            loaded = combined
        }
        return loaded ?: decode(context.settings.data.first()[savedDevices].orEmpty())
    }

    /** Records a typed/checked endpoint without pretending it has been authorized. */
    suspend fun saveEndpoint(
        endpoint: Endpoint,
        fallbackName: String = "Manual ADB device",
        source: DeviceSource = DeviceSource.MANUAL,
    ) {
        context.settings.edit { preferences ->
            preferences[host] = endpoint.host
            preferences[port] = endpoint.port
            preferences[legacyHistory] = (preferences[legacyHistory].orEmpty()) + endpoint.toString()
            val records = decode(preferences[savedDevices].orEmpty())
            val existing = records.firstOrNull { it.endpoint == endpoint }
            val updated = records.filterNot { it.endpoint == endpoint } + (
                existing ?: SavedDevice(
                    endpoint,
                    SavedDevice.cleanName(fallbackName, "Manual ADB device"),
                    source,
                    0L,
                )
                )
            preferences[savedDevices] = updated.map(SavedDevice::encode).toSet()
            preferences[savedInitialized] = true
        }
    }

    /** Only called after a successful ADB handshake and shell verification. */
    suspend fun saveConnected(
        endpoint: Endpoint,
        name: String,
        source: DeviceSource,
        connectedAt: Long = System.currentTimeMillis(),
    ) {
        context.settings.edit { preferences ->
            preferences[host] = endpoint.host
            preferences[port] = endpoint.port
            val records = decode(preferences[savedDevices].orEmpty()).filterNot { it.endpoint == endpoint }
            val updated = records + SavedDevice(
                endpoint,
                SavedDevice.cleanName(name, "Set-top box"),
                source,
                connectedAt,
            )
            preferences[savedDevices] = updated.map(SavedDevice::encode).toSet()
            preferences[savedInitialized] = true
        }
    }

    suspend fun renameDevice(endpoint: Endpoint, name: String) {
        context.settings.edit { preferences ->
            val updated = decode(preferences[savedDevices].orEmpty()).map {
                if (it.endpoint == endpoint) it.copy(name = SavedDevice.cleanName(name, it.name)) else it
            }
            preferences[savedDevices] = updated.map(SavedDevice::encode).toSet()
            preferences[savedInitialized] = true
        }
    }

    suspend fun forgetDevice(endpoint: Endpoint) {
        context.settings.edit { preferences ->
            val updated = decode(preferences[savedDevices].orEmpty()).filterNot { it.endpoint == endpoint }
            preferences[savedDevices] = updated.map(SavedDevice::encode).toSet()
            preferences[legacyHistory] = preferences[legacyHistory].orEmpty() - endpoint.toString()
            preferences[savedInitialized] = true
        }
    }

    private fun decode(values: Set<String>): List<SavedDevice> =
        sortSavedDevices(values.mapNotNull(SavedDevice::parse))
}
