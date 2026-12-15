package vn.tivichome.remote

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

class RemoteMainActivity : ComponentActivity() {

    private val viewModel: RemoteViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                val uiState by viewModel.uiState.collectAsState()
                var showAdmin by remember { mutableStateOf(false) }

                RemoteScreen(
                    uiState = uiState,
                    onOpenChannel = { viewModel.openChannel(it) },
                    onVolumeUp = { viewModel.volumeUp() },
                    onVolumeDown = { viewModel.volumeDown() },
                    onToggleMute = { viewModel.toggleMute() },
                    onSetVolume = { viewModel.setVolume(it) },
                    onGoHome = { viewModel.goHome() },
                    onGoBack = { viewModel.goBack() },
                    onPowerOff = { viewModel.powerOff() },
                    onWakeScreen = { viewModel.wakeScreen(alsoSendWol = true) },
                    onSendWol = { viewModel.sendWakeOnLan(uiState.config.tvMacAddress) },
                    onOpenAdmin = { showAdmin = true }
                )

                if (showAdmin) {
                    AdminConfigDialog(
                        uiState = uiState,
                        onDismiss = { showAdmin = false },
                        onSaveRoomPairing = { room, url -> viewModel.saveRoomPairing(room, url) },
                        onSaveChannels = { viewModel.saveChannels(it) },
                        onSaveRemoteConfig = { wall, mac, loc, title, sleep ->
                            viewModel.saveRemoteConfig(wall, mac, loc, title, sleep)
                        }
                    )
                }
            }
        }
    }
}
