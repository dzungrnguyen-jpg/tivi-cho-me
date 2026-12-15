package vn.tivichome.helper

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import vn.tivichome.shared.firebase.FirebaseTvRepository
import vn.tivichome.shared.model.AccessibilityPhase
import vn.tivichome.shared.model.ChannelItem
import vn.tivichome.shared.model.CommandType
import vn.tivichome.shared.model.DefaultChannels
import vn.tivichome.shared.model.LauncherConfig
import vn.tivichome.shared.model.RemoteCommand
import vn.tivichome.shared.model.TvState
import vn.tivichome.shared.prefs.RoomPrefs
import java.net.Inet4Address
import java.net.NetworkInterface
import kotlin.math.roundToInt

/**
 * ForegroundService (START_STICKY, dataSync) luôn lắng nghe /devices/{tvId}/commands trên Firebase
 * và đồng bộ Permission Health + trạng thái TV lên /devices/{tvId}/state.
 */
class TvCommandForegroundService : Service() {

    companion object {
        private const val CHANNEL_ID = "tivi_cho_me_fg_channel"
        private const val NOTIFICATION_ID = 2001

        const val ACTION_RELOAD_ROOM = "vn.tivichome.helper.ACTION_RELOAD_ROOM"
        const val ACTION_OPEN_CHANNEL = "vn.tivichome.helper.ACTION_OPEN_CHANNEL"
        const val EXTRA_CHANNEL_ID = "extra_channel_id"

        fun start(context: Context) {
            val intent = Intent(context, TvCommandForegroundService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun reloadRoom(context: Context) {
            val intent = Intent(context, TvCommandForegroundService::class.java).apply {
                action = ACTION_RELOAD_ROOM
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun openChannelFromTv(context: Context, channelId: String) {
            val intent = Intent(context, TvCommandForegroundService::class.java).apply {
                action = ACTION_OPEN_CHANNEL
                putExtra(EXTRA_CHANNEL_ID, channelId)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var repository: FirebaseTvRepository

    private var commandJob: Job? = null
    private var configJob: Job? = null
    private var healthJob: Job? = null

    private var keepAliveWakeLock: PowerManager.WakeLock? = null
    private var keepAliveWifiLock: WifiManager.WifiLock? = null

    @Volatile
    private var latestConfig: LauncherConfig = LauncherConfig()

    @Volatile
    private var currentChannelId: String = ""

    @Volatile
    private var currentChannelName: String = ""

    @Volatile
    private var lastStatusMessage: String = "Sẵn sàng nhận lệnh"

    @Volatile
    private var lastPhase: String = AccessibilityPhase.IDLE

    override fun onCreate() {
        super.onCreate()
        repository = FirebaseTvRepository(applicationContext)
        startForegroundCompat()
        acquireKeepAliveLocks()
        startFirebaseLoops()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_RELOAD_ROOM -> startFirebaseLoops()
            ACTION_OPEN_CHANNEL -> {
                val chId = intent.getStringExtra(EXTRA_CHANNEL_ID).orEmpty()
                if (chId.isNotBlank()) {
                    serviceScope.launch(Dispatchers.Main) {
                        openFptChannelByIdOrName(chId)
                    }
                }
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        releaseKeepAliveLocks()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startForegroundCompat() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Tivi Của Mẹ - Nhận lệnh từ xa",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Duy trì kết nối Firebase Realtime Database để điều khiển TV từ xa"
            }
            nm.createNotificationChannel(channel)
        }

        val pi = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Tivi Của Mẹ đang hoạt động")
            .setContentText("Phòng: ${RoomPrefs.getRoomId(this)} • Sẵn sàng nhận lệnh")
            .setSmallIcon(R.drawable.ic_tv_icon)
            .setContentIntent(pi)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun startFirebaseLoops() {
        commandJob?.cancel()
        configJob?.cancel()
        healthJob?.cancel()

        val tvId = RoomPrefs.getRoomId(this)

        serviceScope.launch {
            repository.ensureDefaultConfigExists(tvId)
            pushFullStateNow(tvId)
        }

        configJob = serviceScope.launch {
            repository.observeConfig(tvId).collectLatest { cfg ->
                latestConfig = cfg
            }
        }

        commandJob = serviceScope.launch {
            repository.observeIncomingCommands(tvId).collect { cmd ->
                val lastId = RoomPrefs.getLastCommandId(applicationContext)
                if (cmd.id.isNotBlank() && cmd.id == lastId) return@collect
                RoomPrefs.setLastCommandId(applicationContext, cmd.id)
                launch(Dispatchers.Main) {
                    executeRemoteCommand(tvId, cmd)
                }
            }
        }

        // Permission Health Monitor & Heartbeat mỗi 15 giây
        healthJob = serviceScope.launch {
            while (isActive) {
                pushFullStateNow(tvId)
                delay(15_000L)
            }
        }
    }

    private fun executeRemoteCommand(tvId: String, cmd: RemoteCommand) {
        val a11y = FptAccessibilityService.instance

        when (cmd.type.trim().uppercase()) {
            CommandType.OPEN_FPT_CHANNEL -> {
                wakeUpScreenAndAudio()
                val key = cmd.channelId.ifBlank { cmd.payload }
                openFptChannelByIdOrName(key)
            }

            CommandType.OPEN_APP -> {
                wakeUpScreenAndAudio()
                val pkg = cmd.payload.trim()
                val ok = FptPlayInspector.launchAppByPackage(this, pkg)
                val msg = if (ok) "Đã mở ứng dụng $pkg" else "Không tìm thấy ứng dụng $pkg"
                OverlayStatusManager.show(this, msg, 3500L)
                updateStatus(tvId, msg, AccessibilityPhase.COMPLETED)
            }

            CommandType.VOLUME_UP -> {
                val steps = cmd.intValue.takeIf { it > 0 } ?: 2
                adjustVolume(AudioManager.ADJUST_RAISE, steps)
                OverlayStatusManager.show(this, "Tăng âm lượng", 2000L)
                updateStatus(tvId, "Đã tăng âm lượng (+$steps)")
            }

            CommandType.VOLUME_DOWN -> {
                val steps = cmd.intValue.takeIf { it > 0 } ?: 2
                adjustVolume(AudioManager.ADJUST_LOWER, steps)
                OverlayStatusManager.show(this, "Giảm âm lượng", 2000L)
                updateStatus(tvId, "Đã giảm âm lượng (-$steps)")
            }

            CommandType.VOLUME_MUTE -> {
                val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
                val currentlyMuted = am.isStreamMute(AudioManager.STREAM_MUSIC)
                val targetMute = when (cmd.payload.lowercase()) {
                    "true", "mute", "1" -> true
                    "false", "unmute", "0" -> false
                    else -> !currentlyMuted
                }
                muteAudio(targetMute)
                val msg = if (targetMute) "Đã tắt tiếng (Mute)" else "Đã mở lại tiếng"
                OverlayStatusManager.show(this, msg, 2500L)
                updateStatus(tvId, msg)
            }

            CommandType.SET_VOLUME -> {
                val percent = (cmd.intValue.takeIf { it in 0..100 }
                    ?: cmd.payload.toIntOrNull()
                    ?: 35).coerceIn(0, 100)
                setVolumePercent(percent)
                OverlayStatusManager.show(this, "Âm lượng: $percent%", 2000L)
                updateStatus(tvId, "Đã đặt âm lượng $percent%")
            }

            CommandType.GO_HOME -> {
                wakeUpScreenAndAudio(unmute = false)
                if (a11y != null) {
                    a11y.pressHome()
                } else {
                    val homeIntent = Intent(this, MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    }
                    startActivity(homeIntent)
                }
                OverlayStatusManager.show(this, "Về màn hình chính", 2500L)
                updateStatus(tvId, "Đã về màn hình chính")
            }

            CommandType.GO_BACK -> {
                val ok = a11y?.pressBack() ?: false
                updateStatus(tvId, if (ok) "Đã bấm Quay lại (Back)" else "Chưa bật quyền Trợ năng")
            }

            CommandType.POWER_OFF -> {
                a11y?.pressHome()
                muteAudio(true)
                if (latestConfig.sleepMode == LauncherConfig.SLEEP_MODE_SYSTEM &&
                    a11y?.lockScreenIfSupported() == true
                ) {
                    updateStatus(tvId, "Đã khóa màn hình TV (Standby)")
                } else {
                    BlackScreenActivity.launch(this)
                    updateStatus(tvId, "Đã tắt màn hình & tiếng (Giữ Wi-Fi)")
                }
            }

            CommandType.WAKE_SCREEN -> {
                wakeUpScreenAndAudio()
                val homeIntent = Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
                try {
                    startActivity(homeIntent)
                } catch (_: Exception) {
                }
                OverlayStatusManager.show(this, "TV đã bật sáng", 2500L)
                updateStatus(tvId, "Đã đánh thức màn hình TV")
            }

            CommandType.DPAD -> {
                wakeUpScreenAndAudio(unmute = false)
                val ok = a11y?.dpadMove(cmd.payload) ?: false
                updateStatus(tvId, if (ok) "Đã bấm phím ${cmd.payload}" else "Không bấm được ${cmd.payload}")
            }

            CommandType.MACRO_PLAY -> {
                wakeUpScreenAndAudio()
                if (a11y != null) {
                    a11y.executeMacro(this, cmd.payload) { msg -> updateStatus(tvId, msg) }
                } else {
                    updateStatus(tvId, "Chưa bật quyền Trợ năng để chạy Macro")
                }
            }
        }
    }

    private fun openFptChannelByIdOrName(idOrName: String) {
        val tvId = RoomPrefs.getRoomId(this)
        val channels = latestConfig.channels.ifEmpty { DefaultChannels.ITEMS }
        val channel = channels.firstOrNull {
            it.id.equals(idOrName, ignoreCase = true) ||
                it.name.equals(idOrName, ignoreCase = true) ||
                it.fptKeyword.equals(idOrName, ignoreCase = true)
        } ?: ChannelItem(
            id = idOrName.lowercase(),
            name = idOrName,
            fptKeyword = idOrName,
            aliases = listOf("$idOrName HD", idOrName)
        )

        currentChannelId = channel.id
        currentChannelName = channel.name

        val a11y = FptAccessibilityService.instance
        if (a11y == null) {
            val launched = FptPlayInspector.launchFptPlay(this)
            val msg = if (launched) {
                "Đã mở FPT Play (cần bật quyền Trợ năng để tự chọn ${channel.name})"
            } else {
                "Chưa cài FPT Play & chưa bật quyền Trợ năng"
            }
            OverlayStatusManager.show(this, msg, 4500L)
            updateStatus(tvId, msg, AccessibilityPhase.FAILED_TIMEOUT)
            return
        }

        a11y.switchToChannel(this, channel) { phase, msg ->
            lastPhase = phase
            lastStatusMessage = msg
            serviceScope.launch {
                repository.updateStatusMessage(tvId, msg, phase)
                if (phase == AccessibilityPhase.COMPLETED || phase == AccessibilityPhase.FAILED_TIMEOUT) {
                    pushFullStateNow(tvId)
                }
            }
        }
    }

    private fun updateStatus(tvId: String, msg: String, phase: String = AccessibilityPhase.IDLE) {
        lastStatusMessage = msg
        lastPhase = phase
        serviceScope.launch {
            pushFullStateNow(tvId)
        }
    }

    private suspend fun pushFullStateNow(tvId: String) {
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val curVol = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val volPercent = ((curVol.toDouble() / maxVol.toDouble()) * 100.0).roundToInt()
        val isMuted = am.isStreamMute(AudioManager.STREAM_MUSIC)

        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        val tvSleeping = BlackScreenActivity.isSleepingOverlayActive || !pm.isInteractive

        val health = PermissionHealthChecker.check(this)

        val state = TvState(
            online = true,
            heartbeatTimestamp = System.currentTimeMillis(),
            currentChannelId = currentChannelId,
            currentChannelName = currentChannelName,
            statusMessage = lastStatusMessage,
            accessibilityPhase = lastPhase,
            volumePercent = volPercent,
            isMuted = isMuted,
            tvSleeping = tvSleeping,
            activePackage = FptAccessibilityService.lastForegroundPackage,
            fptPackage = FptPlayInspector.findFptPlayPackage(this).orEmpty(),
            localIp = getLocalIpv4Address(),
            lastCommandId = RoomPrefs.getLastCommandId(this),
            permissions = health
        )
        repository.updateTvState(tvId, state)
    }

    private fun wakeUpScreenAndAudio(unmute: Boolean = true) {
        BlackScreenActivity.dismissIfOpen(this)
        if (unmute) muteAudio(false)
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            if (!pm.isInteractive) {
                WakeUpActivity.launch(this)
            }
            @Suppress("DEPRECATION")
            val wl = pm.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
                    PowerManager.ACQUIRE_CAUSES_WAKEUP or
                    PowerManager.ON_AFTER_RELEASE,
                "TiviChoMe:ScreenWake"
            )
            wl.acquire(4000L)
        } catch (_: Exception) {
        }
    }

    private fun adjustVolume(direction: Int, steps: Int) {
        try {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            muteAudio(false)
            repeat(steps.coerceIn(1, 10)) {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
            }
        } catch (_: Exception) {
        }
    }

    private fun setVolumePercent(percent: Int) {
        try {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val target = ((percent / 100.0) * max).roundToInt().coerceIn(0, max)
            muteAudio(false)
            am.setStreamVolume(AudioManager.STREAM_MUSIC, target, AudioManager.FLAG_SHOW_UI)
        } catch (_: Exception) {
        }
    }

    private fun muteAudio(mute: Boolean) {
        try {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.adjustStreamVolume(
                AudioManager.STREAM_MUSIC,
                if (mute) AudioManager.ADJUST_MUTE else AudioManager.ADJUST_UNMUTE,
                AudioManager.FLAG_SHOW_UI
            )
        } catch (_: Exception) {
        }
    }

    private fun acquireKeepAliveLocks() {
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            keepAliveWakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "TiviChoMe:CpuKeepAlive").apply {
                setReferenceCounted(false)
                acquire()
            }
        } catch (_: Exception) {
        }
        try {
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            @Suppress("DEPRECATION")
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                WifiManager.WIFI_MODE_FULL_LOW_LATENCY
            } else {
                WifiManager.WIFI_MODE_FULL_HIGH_PERF
            }
            keepAliveWifiLock = wm.createWifiLock(mode, "TiviChoMe:WifiKeepAlive").apply {
                setReferenceCounted(false)
                acquire()
            }
        } catch (_: Exception) {
        }
    }

    private fun releaseKeepAliveLocks() {
        try {
            if (keepAliveWakeLock?.isHeld == true) keepAliveWakeLock?.release()
            if (keepAliveWifiLock?.isHeld == true) keepAliveWifiLock?.release()
        } catch (_: Exception) {
        }
    }

    private fun getLocalIpv4Address(): String {
        return try {
            val interfaces = NetworkInterface.getNetworkInterfaces()
            while (interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                if (!iface.isUp || iface.isLoopback) continue
                val addrs = iface.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        return addr.hostAddress.orEmpty()
                    }
                }
            }
            ""
        } catch (_: Exception) {
            ""
        }
    }
}
