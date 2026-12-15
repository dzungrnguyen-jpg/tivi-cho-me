package vn.tivichome.remote

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import vn.tivichome.shared.firebase.FirebaseTvRepository
import vn.tivichome.shared.model.ChannelItem
import vn.tivichome.shared.model.CommandType
import vn.tivichome.shared.model.LauncherConfig
import vn.tivichome.shared.model.RemoteCommand
import vn.tivichome.shared.model.TvState
import vn.tivichome.shared.prefs.RoomPrefs
import java.util.UUID

data class RemoteUiState(
    val roomId: String = RoomPrefs.DEFAULT_ROOM_ID,
    val firebaseUrlOverride: String = "",
    val isFirebaseConnected: Boolean = false,
    val config: LauncherConfig = LauncherConfig(),
    val tvState: TvState = TvState(),
    val localFeedback: String = ""
)

class RemoteViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val repository = FirebaseTvRepository(appContext)

    private val _uiState = MutableStateFlow(
        RemoteUiState(
            roomId = RoomPrefs.getRoomId(appContext),
            firebaseUrlOverride = RoomPrefs.getFirebaseUrl(appContext)
        )
    )
    val uiState: StateFlow<RemoteUiState> = _uiState.asStateFlow()

    private var configJob: Job? = null
    private var stateJob: Job? = null
    private var connJob: Job? = null

    init {
        bindRoom()
    }

    fun bindRoom() {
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
            repository.observeConnectionState().collectLatest { connected ->
                _uiState.update { it.copy(isFirebaseConnected = connected) }
            }
        }

        configJob = viewModelScope.launch {
            repository.observeConfig(roomId).collectLatest { cfg ->
                _uiState.update { it.copy(config = cfg) }
            }
        }

        stateJob = viewModelScope.launch {
            repository.observeTvState(roomId).collectLatest { state ->
                _uiState.update { it.copy(tvState = state) }
            }
        }
    }

    fun saveRoomPairing(newRoomId: String, newFirebaseUrl: String) {
        RoomPrefs.setRoomId(appContext, newRoomId)
        RoomPrefs.setFirebaseUrl(appContext, newFirebaseUrl)
        bindRoom()
        setFeedback("Đã lưu kết nối phòng: ${RoomPrefs.getRoomId(appContext)}")
    }

    fun openChannel(channel: ChannelItem) {
        sendCommand(
            RemoteCommand(
                type = CommandType.OPEN_FPT_CHANNEL,
                channelId = channel.id,
                payload = channel.name
            ),
            feedback = "Đã gửi lệnh chuyển sang ${channel.name}"
        )
    }

    fun volumeUp() {
        sendCommand(RemoteCommand(type = CommandType.VOLUME_UP, intValue = 2), "Đang tăng âm lượng...")
    }

    fun volumeDown() {
        sendCommand(RemoteCommand(type = CommandType.VOLUME_DOWN, intValue = 2), "Đang giảm âm lượng...")
    }

    fun toggleMute() {
        sendCommand(RemoteCommand(type = CommandType.VOLUME_MUTE), "Đang bật/tắt tiếng...")
    }

    fun setVolume(percent: Int) {
        sendCommand(
            RemoteCommand(type = CommandType.SET_VOLUME, intValue = percent, payload = percent.toString()),
            "Đặt âm lượng $percent%"
        )
    }

    fun goHome() {
        sendCommand(RemoteCommand(type = CommandType.GO_HOME), "Đã gửi lệnh về Màn hình chính")
    }

    fun goBack() {
        sendCommand(RemoteCommand(type = CommandType.GO_BACK), "Đã gửi lệnh Quay lại")
    }

    fun powerOff() {
        sendCommand(RemoteCommand(type = CommandType.POWER_OFF), "Đã gửi lệnh Tắt màn hình TV")
    }

    fun wakeScreen(alsoSendWol: Boolean = true) {
        sendCommand(RemoteCommand(type = CommandType.WAKE_SCREEN), "Đã gửi lệnh Bật màn hình TV")
        val mac = _uiState.value.config.tvMacAddress
        if (alsoSendWol && mac.isNotBlank()) {
            sendWakeOnLan(mac)
        }
    }

    fun sendWakeOnLan(macAddress: String) {
        viewModelScope.launch {
            val res = WakeOnLanSender.sendMagicPacket(macAddress)
            setFeedback(
                if (res.isSuccess) "Đã gửi gói tin Wake-on-LAN tới $macAddress"
                else "Lỗi Wake-on-LAN: ${res.exceptionOrNull()?.message}"
            )
        }
    }

    fun sendDpad(direction: String) {
        sendCommand(RemoteCommand(type = CommandType.DPAD, payload = direction), "Bấm phím $direction")
    }

    fun saveChannels(updated: List<ChannelItem>) {
        viewModelScope.launch {
            val ordered = updated.mapIndexed { idx, item ->
                val safeId = item.id.ifBlank { UUID.randomUUID().toString().take(8) }
                item.copy(id = safeId, sortOrder = idx)
            }
            val res = repository.saveChannels(_uiState.value.roomId, ordered)
            setFeedback(
                if (res.isSuccess) "Đã đồng bộ ${ordered.size} kênh lên TV"
                else "Lỗi lưu kênh: ${res.exceptionOrNull()?.message}"
            )
        }
    }

    fun saveRemoteConfig(
        wallpaperUrl: String,
        tvMacAddress: String,
        locationName: String,
        familyTitle: String,
        sleepMode: String
    ) {
        viewModelScope.launch {
            val updated = _uiState.value.config.copy(
                wallpaperUrl = wallpaperUrl.trim(),
                tvMacAddress = tvMacAddress.trim(),
                locationName = locationName.trim().ifEmpty { "Phường Uông Bí" },
                familyTitle = familyTitle.trim().ifEmpty { "Tivi Của Mẹ" },
                sleepMode = sleepMode
            )
            val res = repository.saveConfig(_uiState.value.roomId, updated)
            setFeedback(
                if (res.isSuccess) "Đã cập nhật cấu hình TV từ xa"
                else "Lỗi lưu cấu hình: ${res.exceptionOrNull()?.message}"
            )
        }
    }

    private fun sendCommand(cmd: RemoteCommand, feedback: String) {
        viewModelScope.launch {
            setFeedback(feedback)
            val res = repository.sendCommand(_uiState.value.roomId, cmd)
            if (res.isFailure) {
                setFeedback("Không gửi được lệnh: ${res.exceptionOrNull()?.message}")
            }
        }
    }

    private fun setFeedback(msg: String) {
        _uiState.update { it.copy(localFeedback = msg) }
    }
}
