package `in`.jioremote.app.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import `in`.jioremote.core.Endpoint
import kotlinx.coroutines.flow.first

private val Context.settings by preferencesDataStore("connection")
class ConnectionSettings(private val context: Context) {
    private val host = stringPreferencesKey("host")
    private val port = intPreferencesKey("port")
    private val history = stringSetPreferencesKey("devices")
    private val appearance = stringPreferencesKey("appearance")
    private val layout = stringPreferencesKey("layout")
    suspend fun appearance() = context.settings.data.first()[appearance] ?: "Dark"
    suspend fun layout() = context.settings.data.first()[layout] ?: "Clickpad"
    suspend fun saveAppearance(value: String) { context.settings.edit { it[appearance] = value } }
    suspend fun saveLayout(value: String) { context.settings.edit { it[layout] = value } }
    suspend fun devices(): List<Endpoint> = (context.settings.data.first()[history] ?: emptySet()).mapNotNull {
        runCatching { Endpoint(it.substringBefore(':'), it.substringAfter(':').toInt()) }.getOrNull()
    }.sortedBy { it.host }.ifEmpty { listOf(load()) }
    suspend fun load(): Endpoint {
        val preferences = context.settings.data.first()
        return Endpoint(preferences[host] ?: "10.0.0.10", preferences[port] ?: 5555)
    }
    suspend fun save(endpoint: Endpoint) {
        context.settings.edit {
            it[host] = endpoint.host; it[port] = endpoint.port
            it[history] = (it[history] ?: emptySet()) + endpoint.toString()
        }
    }
}
