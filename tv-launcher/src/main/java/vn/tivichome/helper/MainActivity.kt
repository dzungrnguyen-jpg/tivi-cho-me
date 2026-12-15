package vn.tivichome.helper

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

class MainActivity : ComponentActivity() {

    private val viewModel: TvLauncherViewModel by viewModels()

    private val pickWallpaperLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                try {
                    contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                } catch (_: Exception) {
                }
                viewModel.setLocalWallpaper(uri.toString())
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Khởi chạy ForegroundService lắng nghe Firebase Realtime Database 24/7
        TvCommandForegroundService.start(this)

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                val uiState by viewModel.uiState.collectAsState()
                var showSettings by remember { mutableStateOf(false) }

                TvHomeScreen(
                    uiState = uiState,
                    onChannelClick = { viewModel.onChannelClicked(it) },
                    onAppClick = { viewModel.onAppClicked(it) },
                    onOpenSettings = { showSettings = true }
                )

                if (showSettings) {
                    TvSettingsDialog(
                        uiState = uiState,
                        onDismiss = { showSettings = false },
                        onSaveRoom = { room, url ->
                            viewModel.updateRoomSettings(room, url)
                        },
                        onUpdateWallpaperUrl = { url ->
                            viewModel.updateRemoteWallpaperUrl(url)
                        },
                        onPickLocalWallpaper = {
                            pickWallpaperLauncher.launch(arrayOf("image/*"))
                        },
                        onToggleAppHidden = { pkg ->
                            viewModel.toggleAppVisibility(pkg)
                        }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.loadInstalledApps()
    }
}
