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
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

class TvAgentService : Service() {

    companion object {
        private const val CHANNEL_ID = "tivi_cho_me_channel"
        private const val NOTIFICATION_ID = 1001
        const val ACTION_RELOAD_CONFIG = "vn.tivichome.helper.RELOAD_CONFIG"
        const val ACTION_TEST_CHANNEL = "vn.tivichome.helper.TEST_CHANNEL"
        const val EXTRA_CHANNEL_CODE = "channel_code"

        @Volatile
        var cloudConnected: Boolean = false
            private set

        @Volatile
        var lastActionStatus: String = "Sẵn sàng nhận lệnh"
            private set
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var sseJob: Job? = null
    private var heartbeatJob: Job? = null
    private var localServer: LocalSetupHttpServer? = null
    private var keepAliveWakeLock: PowerManager.WakeLock? = null
    private var keepAliveWifiLock: WifiManager.WifiLock? = null

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .readTimeout(75, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val shortHttpClient = httpClient.newBuilder()
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    override fun onCreate() {
        super.onCreate()
        startForegroundCompat()
        acquireBackgroundKeepAliveLocks()
        startLocalHttpServer()
        restartCloudSync()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_RELOAD_CONFIG -> restartCloudSync()
            ACTION_TEST_CHANNEL -> {
                val ch = intent.getStringExtra(EXTRA_CHANNEL_CODE) ?: "VTV3"
                scope.launch(Dispatchers.Main) {
                    executeCommandInternal("local_test_${System.currentTimeMillis()}", "CHANNEL", ch)
                }
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        releaseBackgroundKeepAliveLocks()
        localServer?.stop()
        scope.cancel()
        super.onDestroy()
    }

    private fun acquireBackgroundKeepAliveLocks() {
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            if (keepAliveWakeLock == null) {
                keepAliveWakeLock = pm.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,
                    "TiviChoMe:KeepAliveCpu"
                ).apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }
        } catch (_: Exception) {
        }
        try {
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            if (keepAliveWifiLock == null) {
                @Suppress("DEPRECATION")
                val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                } else {
                    WifiManager.WIFI_MODE_FULL_HIGH_PERF
                }
                keepAliveWifiLock = wm.createWifiLock(mode, "TiviChoMe:KeepAliveWifi").apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun releaseBackgroundKeepAliveLocks() {
        try {
            if (keepAliveWakeLock?.isHeld == true) keepAliveWakeLock?.release()
        } catch (_: Exception) {
        }
        try {
            if (keepAliveWifiLock?.isHeld == true) keepAliveWifiLock?.release()
        } catch (_: Exception) {
        }
        keepAliveWakeLock = null
        keepAliveWifiLock = null
    }

    private fun startForegroundCompat() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Trợ lý Tivi Của Mẹ",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Giữ kết nối nhận lệnh chọn kênh từ Tablet của Mẹ và Điện thoại 4G"
            }
            nm.createNotificationChannel(channel)
        }

        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Tivi Của Mẹ đang hoạt động")
            .setContentText("Cài đặt nhanh: http://${LocalSetupHttpServer.getLocalIpv4Address()}:8765")
            .setSmallIcon(R.drawable.ic_tv_icon)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun startLocalHttpServer() {
        val server = LocalSetupHttpServer(
            context = applicationContext,
            port = 8765,
            onConfigUpdated = { restartCloudSync() },
            onLocalCommand = { type, payload ->
                scope.launch(Dispatchers.Main) {
                    executeCommandInternal("lan_${System.currentTimeMillis()}", type, payload)
                }
                "Đã gửi lệnh $type ($payload) lên TV!"
            }
        )
        server.start()
        localServer = server
    }

    private fun restartCloudSync() {
        sseJob?.cancel()
        heartbeatJob?.cancel()

        if (!AppConfig.isConfigured(this)) {
            cloudConnected = false
            lastActionStatus = "Chưa cấu hình Firebase URL & Mã phòng"
            return
        }

        sseJob = scope.launch { runFirebaseSseLoop() }
        heartbeatJob = scope.launch { runStatusHeartbeatLoop() }
    }

    private suspend fun runFirebaseSseLoop() {
        var backoffMs = 2000L
        var isFirstConnectAfterStart = true

        while (scope.isActive && AppConfig.isConfigured(this@TvAgentService)) {
            val baseUrl = AppConfig.getFirebaseUrl(this@TvAgentService)
            val roomKey = AppConfig.getRoomKey(this@TvAgentService)
            val cmdUrl = "$baseUrl/rooms/$roomKey/command.json"

            try {
                val req = Request.Builder()
                    .url(cmdUrl)
                    .header("Accept", "text/event-stream")
                    .header("Cache-Control", "no-cache")
                    .build()

                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        cloudConnected = false
                        lastActionStatus = "Lỗi kết nối Firebase (HTTP ${resp.code})"
                        delay(backoffMs)
                        backoffMs = (backoffMs * 2).coerceAtMost(20000L)
                        return@use
                    }

                    cloudConnected = true
                    backoffMs = 2000L
                    pushStatusNow()

                    val bodyStream = resp.body?.byteStream() ?: return@use
                    val reader = BufferedReader(InputStreamReader(bodyStream, Charsets.UTF_8))
                    var eventType = ""

                    while (scope.isActive) {
                        val line = reader.readLine() ?: break
                        when {
                            line.startsWith("event:") -> {
                                eventType = line.substringAfter("event:").trim()
                            }
                            line.startsWith("data:") -> {
                                val rawData = line.substringAfter("data:").trim()
                                if ((eventType == "put" || eventType == "patch") &&
                                    rawData.isNotEmpty() && rawData != "null"
                                ) {
                                    handleSsePayload(rawData, isInitialSnapshot = isFirstConnectAfterStart)
                                    isFirstConnectAfterStart = false
                                }
                            }
                        }
                    }
                }
            } catch (_: Exception) {
                cloudConnected = false
            }

            delay(backoffMs)
            backoffMs = (backoffMs * 2).coerceAtMost(15000L)
        }
    }

    private suspend fun runStatusHeartbeatLoop() {
        while (scope.isActive && AppConfig.isConfigured(this@TvAgentService)) {
            pushStatusNow()
            // Đồng thời kiểm tra nhẹ command.json phòng trường hợp router chặn giữ luồng SSE dài
            pollLatestCommandFallback()
            delay(18000L)
        }
    }

    private fun pollLatestCommandFallback() {
        try {
            val baseUrl = AppConfig.getFirebaseUrl(this)
            val roomKey = AppConfig.getRoomKey(this)
            if (baseUrl.isBlank() || roomKey.isBlank()) return
            val req = Request.Builder().url("$baseUrl/rooms/$roomKey/command.json").get().build()
            shortHttpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    cloudConnected = true
                    val txt = resp.body?.string()?.trim() ?: return
                    if (txt.isNotEmpty() && txt != "null") {
                        val cmdObj = JSONObject(txt)
                        maybeDispatchCommandObject(cmdObj, isInitialSnapshot = false)
                    }
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun handleSsePayload(rawData: String, isInitialSnapshot: Boolean) {
        try {
            val wrapper = JSONObject(rawData)
            val dataNode = wrapper.optJSONObject("data") ?: return
            val cmdObj = if (dataNode.has("type") && dataNode.has("id")) {
                dataNode
            } else {
                return
            }
            maybeDispatchCommandObject(cmdObj, isInitialSnapshot)
        } catch (_: Exception) {
        }
    }

    private fun maybeDispatchCommandObject(cmdObj: JSONObject, isInitialSnapshot: Boolean) {
        val cmdId = cmdObj.optString("id", "")
        val type = cmdObj.optString("type", "")
        val payload = cmdObj.optString("payload", "")
        val timestamp = cmdObj.optLong("timestamp", 0L)

        if (cmdId.isBlank() || type.isBlank()) return
        if (cmdId == AppConfig.getLastCommandId(this)) return

        // Chống chạy lại lệnh cũ từ hôm trước khi TV vừa mở điện lại
        val ageMs = System.currentTimeMillis() - timestamp
        if (isInitialSnapshot && timestamp > 0L && ageMs > 45_000L) {
            AppConfig.setLastCommandId(this, cmdId)
            return
        }

        AppConfig.setLastCommandId(this, cmdId)
        scope.launch(Dispatchers.Main) {
            executeCommandInternal(cmdId, type, payload)
        }
    }

    private fun executeCommandInternal(cmdId: String, type: String, payload: String) {
        val upperType = type.trim().uppercase()
        val a11y = FptAccessibilityService.instance

        when (upperType) {
            "CHANNEL" -> {
                wakeUpTvScreenAndAudio()
                val profile = AppConfig.getChannelProfile(this, payload)
                AppConfig.setLastChannel(this, profile.code)
                if (a11y == null) {
                    val launched = FptPlayInspector.launchFptPlay(this)
                    updateActionStatus(
                        if (launched) "Đã mở FPT Play nhưng CHƯA BẬT quyền Trợ năng trên TV để tự chọn ${profile.displayName}"
                        else "Chưa bật quyền Trợ năng và chưa tìm thấy FPT Play"
                    )
                } else {
                    a11y.switchToChannel(this, profile) { progressMsg ->
                        updateActionStatus(progressMsg)
                    }
                }
            }

            "POWER_ON" -> {
                wakeUpTvScreenAndAudio()
                if (payload.equals("RESUME_CHANNEL", ignoreCase = true)) {
                    val lastCh = AppConfig.getLastChannel(this)
                    val profile = AppConfig.getChannelProfile(this, lastCh)
                    if (a11y != null) {
                        a11y.switchToChannel(this, profile) { updateActionStatus(it) }
                    } else {
                        FptPlayInspector.launchFptPlay(this)
                        updateActionStatus("Đã bật TV & mở FPT Play")
                    }
                } else {
                    FptPlayInspector.launchFptPlay(this)
                    updateActionStatus("Đã đánh thức TV & mở sẵn FPT Play")
                }
            }

            "POWER_OFF" -> {
                // Thoát FPT Play về màn hình chính để dừng phát video & âm thanh ngay lập tức
                a11y?.pressHome()
                muteAudio(true)
                val sleepMode = AppConfig.getSleepMode(this)
                if (sleepMode == AppConfig.SLEEP_MODE_SYSTEM && a11y?.lockScreenIfSupported() == true) {
                    updateActionStatus("Đã đưa TV về chế độ Tắt chờ (Standby)")
                } else {
                    BlackScreenActivity.launch(this)
                    updateActionStatus("Đã tắt màn hình & tiếng TV (Chế độ ngủ giữ Wi-Fi)")
                }
            }

            "VOL_UP" -> {
                val steps = payload.toIntOrNull()?.coerceIn(1, 10) ?: 2
                adjustVolume(direction = AudioManager.ADJUST_RAISE, steps = steps)
                updateActionStatus("Đã tăng âm lượng (+$steps)")
            }

            "VOL_DOWN" -> {
                val steps = payload.toIntOrNull()?.coerceIn(1, 10) ?: 2
                adjustVolume(direction = AudioManager.ADJUST_LOWER, steps = steps)
                updateActionStatus("Đã giảm âm lượng (-$steps)")
            }

            "SET_VOL" -> {
                val percent = payload.toIntOrNull()?.coerceIn(0, 100) ?: 35
                setVolumePercent(percent)
                updateActionStatus("Đã đặt âm lượng $percent%")
            }

            "MUTE" -> {
                muteAudio(true)
                updateActionStatus("Đã tắt tiếng (Mute)")
            }

            "UNMUTE" -> {
                muteAudio(false)
                updateActionStatus("Đã mở lại tiếng")
            }

            "DPAD" -> {
                wakeUpTvScreenAndAudio(unmute = false)
                val ok = a11y?.dpadMove(payload) ?: false
                updateActionStatus(
                    if (ok) "Đã bấm phím điều hướng: $payload"
                    else "Không bấm được $payload (Kiểm tra quyền Trợ năng)"
                )
            }

            "TAP" -> {
                val parts = payload.split(",", "x", " ")
                val x = parts.getOrNull(0)?.toFloatOrNull() ?: -1f
                val y = parts.getOrNull(1)?.toFloatOrNull() ?: -1f
                val ok = a11y?.tapCoordinate(x, y) ?: false
                updateActionStatus(if (ok) "Đã chạm tọa độ ($x, $y)" else "Không thể chạm tọa độ")
            }

            "LAUNCH_FPT" -> {
                wakeUpTvScreenAndAudio()
                val ok = FptPlayInspector.launchFptPlay(this)
                updateActionStatus(if (ok) "Đã mở ứng dụng FPT Play" else "Không tìm thấy FPT Play trên TV")
            }

            "MACRO_PLAY" -> {
                wakeUpTvScreenAndAudio()
                if (a11y != null) {
                    a11y.executeMacro(this, payload) { updateActionStatus(it) }
                } else {
                    updateActionStatus("Cần bật quyền Trợ năng trên TV để chạy chuỗi thao tác")
                }
            }

            "SAVE_OVERRIDE" -> {
                try {
                    val obj = JSONObject(payload)
                    if (obj.has("sleepMode")) {
                        AppConfig.setSleepMode(this, obj.optString("sleepMode"))
                    }
                    if (obj.has("code")) {
                        AppConfig.saveChannelOverride(
                            this,
                            obj.optString("code"),
                            obj.optString("deepLinkUri", ""),
                            obj.optString("macroSteps", "")
                        )
                    }
                    updateActionStatus("Đã cập nhật cấu hình nâng cao trên TV")
                } catch (_: Exception) {
                    updateActionStatus("Dữ liệu cấu hình không hợp lệ")
                }
            }

            "INSPECT_UI" -> {
                updateActionStatus("Đã quét danh sách chữ hiển thị trên màn hình TV")
            }
        }
    }

    private fun updateActionStatus(message: String) {
        lastActionStatus = message
        scope.launch { pushStatusNow() }
    }

    private fun wakeUpTvScreenAndAudio(unmute: Boolean = true) {
        BlackScreenActivity.dismissIfOpen(this)
        if (unmute) {
            muteAudio(false)
        }
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            if (!pm.isInteractive) {
                // Dùng cả WakeLock lẫn WakeUpActivity (setTurnScreenOn) để đánh thức màn hình Android TV 11-14
                WakeUpActivity.launch(this)
            }
            @Suppress("DEPRECATION")
            val wl = pm.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
                    PowerManager.ACQUIRE_CAUSES_WAKEUP or
                    PowerManager.ON_AFTER_RELEASE,
                "TiviChoMe:WakeLock"
            )
            wl.acquire(4000L)
        } catch (_: Exception) {
        }
    }

    private fun adjustVolume(direction: Int, steps: Int) {
        try {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            muteAudio(false)
            repeat(steps) {
                am.adjustStreamVolume(
                    AudioManager.STREAM_MUSIC,
                    direction,
                    AudioManager.FLAG_SHOW_UI
                )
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
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.adjustStreamVolume(
                    AudioManager.STREAM_MUSIC,
                    if (mute) AudioManager.ADJUST_MUTE else AudioManager.ADJUST_UNMUTE,
                    AudioManager.FLAG_SHOW_UI
                )
            } else {
                @Suppress("DEPRECATION")
                am.setStreamMute(AudioManager.STREAM_MUSIC, mute)
            }
        } catch (_: Exception) {
        }
    }

    private fun buildStatusJson(): JSONObject {
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val curVol = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val volPercent = ((curVol.toDouble() / maxVol.toDouble()) * 100.0).roundToInt()
        val isMuted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            am.isStreamMute(AudioManager.STREAM_MUSIC)
        } else {
            curVol == 0
        }

        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        val interactive = pm.isInteractive
        val tvSleeping = BlackScreenActivity.isSleepingOverlayActive || !interactive

        val a11y = FptAccessibilityService.instance
        val screenTextsArr = JSONArray()
        a11y?.getVisibleScreenTexts(30)?.forEach { screenTextsArr.put(it) }

        return JSONObject().apply {
            put("online", true)
            put("lastSeen", System.currentTimeMillis())
            put("tvSleeping", tvSleeping)
            put("sleepMode", AppConfig.getSleepMode(this@TvAgentService))
            put("volumePercent", volPercent)
            put("rawVolume", curVol)
            put("maxVolume", maxVol)
            put("muted", isMuted)
            put("currentChannel", AppConfig.getLastChannel(this@TvAgentService))
            put("activePackage", FptAccessibilityService.lastForegroundPackage)
            put("fptPackage", FptPlayInspector.findFptPlayPackage(this@TvAgentService) ?: "")
            put("accessibilityEnabled", FptAccessibilityService.isServiceEnabled(this@TvAgentService))
            put("accessibilityConnected", a11y != null)
            put("lastActionResult", lastActionStatus)
            put("lastCommandId", AppConfig.getLastCommandId(this@TvAgentService))
            put("localIp", LocalSetupHttpServer.getLocalIpv4Address())
            put("screenTexts", screenTextsArr)
            put("channelOverrides", AppConfig.getChannelOverridesJson(this@TvAgentService))
        }
    }

    private fun pushStatusNow() {
        if (!AppConfig.isConfigured(this)) return
        try {
            val baseUrl = AppConfig.getFirebaseUrl(this)
            val roomKey = AppConfig.getRoomKey(this)
            val url = "$baseUrl/rooms/$roomKey/status.json"
            val body = buildStatusJson().toString().toRequestBody(jsonMediaType)
            val req = Request.Builder().url(url).patch(body).build()
            shortHttpClient.newCall(req).execute().close()
        } catch (_: Exception) {
        }
    }
}
