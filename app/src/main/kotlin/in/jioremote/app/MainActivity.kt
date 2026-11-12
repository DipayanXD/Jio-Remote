package `in`.jioremote.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import `in`.jioremote.app.data.AndroidDeviceDiscovery
import `in`.jioremote.app.data.ConnectionSettings
import `in`.jioremote.app.data.SecureIdentity
import `in`.jioremote.app.ui.RemoteScreen
import `in`.jioremote.app.ui.RemoteViewModel
import `in`.jioremote.core.AdbRemoteBackend

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val model: RemoteViewModel = viewModel(factory = object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T = RemoteViewModel(
                    AdbRemoteBackend(SecureIdentity(applicationContext)),
                    ConnectionSettings(applicationContext),
                    AndroidDeviceDiscovery(applicationContext),
                ) as T
            })
            RemoteScreen(model)
        }
    }
}
