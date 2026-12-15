package vn.tivichome.helper

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import vn.tivichome.shared.calendar.LunarDateInfo
import vn.tivichome.shared.calendar.VietnameseLunarCalendar
import vn.tivichome.shared.firebase.FirebaseTvRepository
import vn.tivichome.shared.model.ChannelItem
import vn.tivichome.shared.model.DefaultChannels
import vn.tivichome.shared.model.LauncherConfig
import vn.tivichome.shared.model.PermissionHealth
import vn.tivichome.shared.model.TvState
import vn.tivichome.shared.prefs.RoomPrefs
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.UUID

data class TvHomeUiState(
    val timeText: String = "00:00",
    val solarDateText: String = "",
    val lunarInfo: LunarDateInfo = VietnameseLunarCalendar.getLunarInfo(),
    val config: LauncherConfig = LauncherConfig(),
    val localWallpaperUri: String = "",
    val tvState: TvState = TvState(),
    val permissionHealth: PermissionHealth = PermissionHealth(),
    val isWifiConnected: Boolean = false,
    val isFirebaseConnected: Boolean = false,
    val roomId: String = RoomPrefs.DEFAULT_ROOM_ID,
    val firebaseUrlOverride: String = "",
    val installedApps: List<InstalledTvApp> = emptyList()
) {
    /**
     * Ưu tiên ảnh nội bộ người dùng chọn; nếu không có hoặc đang là link Unsplash cũ thì dùng ảnh gia đình tích hợp sẵn.
     */
    val effectiveWallpaperModel: Any
        get() {
            if (localWallpaperUri.isNotBlank()) return localWallpaperUri
            val remoteUrl = config.wallpaperUrl.trim()
            if (remoteUrl.isBlank() || remoteUrl == DefaultChannels.LEGACY_DEFAULT_WALLPAPER_URL) {
                return R.drawable.bg_family_tet
            }
            return remoteUrl
        }

    val visibleApps: List<InstalledTvApp>
        get() = installedApps.filter { it.packageName !in config.hiddenAppPackages }
}

class TvLauncherViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val firebaseRepo = FirebaseTvRepository(appContext)

    private val _uiState = MutableStateFlow(
        TvHomeUiState(
            roomId = RoomPrefs.getRoomId(appContext),
            firebaseUrlOverride = RoomPrefs.getFirebaseUrl(appContext),
            localWallpaperUri = RoomPrefs.getLocalWallpaperUri(appContext)
        )
    )
    val uiState: StateFlow<TvHomeUiState> = _uiState.asStateFlow()

    private var configJob: Job? = null
    private var stateJob: Job? = null
    private var connJob: Job? = null

    init {
        startClockLoop()
        startSystemHealthLoop()
        loadInstalledApps()
        bindFirebase()
    }

    private fun startClockLoop() {
        val timeFmt = DateTimeFormatter.ofPattern("HH:mm")
        viewModelScope.launch {
            while (isActive) {
                val nowTime = LocalTime.now()
                val today = LocalDate.now()
                _uiState.update {
                    it.copy(
                        timeText = nowTime.format(timeFmt),
                        solarDateText = VietnameseLunarCalendar.formatSolarDateVietnamese(today),
                        lunarInfo = VietnameseLunarCalendar.getLunarInfo(today)
                    )
                }
                delay(15_000L)
            }
        }
    }

    private fun startSystemHealthLoop() {
        viewModelScope.launch {
            while (isActive) {
                val wifiOk = checkWifiConnected()
                val perms = PermissionHealthChecker.check(appContext)
                _uiState.update {
                    it.copy(
                        isWifiConnected = wifiOk,
                        permissionHealth = perms
                    )
                }
                delay(10_000L)
            }
        }
    }

    fun loadInstalledApps() {
        viewModelScope.launch(Dispatchers.IO) {
            val apps = FptPlayInspector.getInstalledTvApps(appContext)
            _uiState.update { it.copy(installedApps = apps) }
        }
    }

    fun bindFirebase() {
        configJob?.cancel()
        stateJob?.cancel()
        connJob?.cancel()

        val roomId = RoomPrefs.getRoomId(appContext)
        _uiState.update {
            it.copy(
                roomId = roomId,
                firebaseUrlOverride = RoomPrefs.getFirebaseUrl(appContext)
            )
        }

        connJob = viewModelScope.launch {
            firebaseRepo.observeConnectionState().collectLatest { connected ->
                _uiState.update { it.copy(isFirebaseConnected = connected) }
            }
        }

        configJob = viewModelScope.launch {
            firebaseRepo.observeConfig(roomId).collectLatest { cfg ->
                // Tự động chuẩn hóa tên "VTV Cần Thơ" cũ thành "VTV6 HD"
                val normalizedChannels = cfg.channels.map { ch ->
                    if (ch.id.equals("vtv6", ignoreCase = true) ||
                        ch.name.equals("VTV Cần Thơ", ignoreCase = true)
                    ) {
                        ch.copy(
                            name = "VTV6 HD",
                            fptKeyword = "VTV6 HD",
                            deepLinkUri = "https://fptplay.vn/xem-truyen-hinh/vtv6-hd"
                        )
                    } else {
                        ch
                    }
                }
                _uiState.update { it.copy(config = cfg.copy(channels = normalizedChannels)) }
            }
        }

        stateJob = viewModelScope.launch {
            firebaseRepo.observeTvState(roomId).collectLatest { state ->
                _uiState.update { it.copy(tvState = state) }
            }
        }
    }

    fun onChannelClicked(channel: ChannelItem) {
        TvCommandForegroundService.openChannelFromTv(appContext, channel.id)
    }

    fun onAppClicked(app: InstalledTvApp) {
        FptPlayInspector.launchAppByPackage(appContext, app.packageName)
    }

    fun moveChannel(fromIndex: Int, toIndex: Int) {
        val list = _uiState.value.config.channels.toMutableList()
        if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) return
        val item = list.removeAt(fromIndex)
        list.add(toIndex, item)
        saveUpdatedChannels(list)
    }

    fun moveChannelToTop(index: Int) {
        if (index > 0) moveChannel(index, 0)
    }

    fun deleteChannel(channelId: String) {
        val list = _uiState.value.config.channels.filterNot { it.id == channelId }
        saveUpdatedChannels(list)
    }

    fun addChannel(channel: ChannelItem) {
        val list = _uiState.value.config.channels.toMutableList()
        val safeId = channel.id.ifBlank { UUID.randomUUID().toString().take(8) }
        if (list.any { it.id.equals(safeId, ignoreCase = true) }) return
        list.add(channel.copy(id = safeId, sortOrder = list.size))
        saveUpdatedChannels(list)
    }

    private fun saveUpdatedChannels(channels: List<ChannelItem>) {
        val ordered = channels.mapIndexed { idx, ch -> ch.copy(sortOrder = idx) }
        val updatedConfig = _uiState.value.config.copy(channels = ordered)
        _uiState.update { it.copy(config = updatedConfig) }
        viewModelScope.launch {
            firebaseRepo.saveChannels(_uiState.value.roomId, ordered)
        }
    }

    fun updateRoomSettings(newRoomId: String, newFirebaseUrl: String) {
        RoomPrefs.setRoomId(appContext, newRoomId)
        RoomPrefs.setFirebaseUrl(appContext, newFirebaseUrl)
        bindFirebase()
        TvCommandForegroundService.reloadRoom(appContext)
    }

    fun setLocalWallpaper(uriString: String) {
        RoomPrefs.setLocalWallpaperUri(appContext, uriString)
        _uiState.update { it.copy(localWallpaperUri = uriString) }
    }

    fun resetToFamilyWallpaper() {
        RoomPrefs.setLocalWallpaperUri(appContext, "")
        _uiState.update { it.copy(localWallpaperUri = "") }
        viewModelScope.launch {
            firebaseRepo.updateWallpaperUrl(_uiState.value.roomId, "")
        }
    }

    fun updateRemoteWallpaperUrl(url: String) {
        RoomPrefs.setLocalWallpaperUri(appContext, "")
        _uiState.update { it.copy(localWallpaperUri = "") }
        viewModelScope.launch {
            firebaseRepo.updateWallpaperUrl(_uiState.value.roomId, url)
        }
    }

    fun toggleAppVisibility(packageName: String) {
        val currentHidden = _uiState.value.config.hiddenAppPackages.toMutableList()
        if (packageName in currentHidden) {
            currentHidden.remove(packageName)
        } else {
            currentHidden.add(packageName)
        }
        val updatedConfig = _uiState.value.config.copy(hiddenAppPackages = currentHidden)
        _uiState.update { it.copy(config = updatedConfig) }
        viewModelScope.launch {
            firebaseRepo.saveConfig(_uiState.value.roomId, updatedConfig)
        }
    }

    private fun checkWifiConnected(): Boolean {
        return try {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Exception) {
            false
        }
    }
}
