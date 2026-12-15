package vn.tivichome.shared.model

import com.google.firebase.database.IgnoreExtraProperties
import java.util.UUID

/**
 * Đại diện 1 kênh truyền hình trên FPT Play, đồng bộ 1:1 giữa TV Launcher và Remote App.
 */
@IgnoreExtraProperties
data class ChannelItem(
    val id: String = "",
    val name: String = "",
    val logoUrl: String = "",
    val fptKeyword: String = "",
    val aliases: List<String> = emptyList(),
    val channelNumber: Int = 0,
    val delayMs: Long = 2200L,
    val deepLinkUri: String = "",
    val macroSteps: String = "",
    val sortOrder: Int = 0,
    val accentColorHex: String = "#FFFFFF"
) {
    /**
     * Danh sách đầy đủ các từ khóa nhận diện node trên FPT Play (kế thừa logic regex từ FptTvHelper).
     */
    fun allMatchKeywords(): List<String> {
        val result = LinkedHashSet<String>()
        if (fptKeyword.isNotBlank()) result.add(fptKeyword.trim())
        if (name.isNotBlank()) result.add(name.trim())
        aliases.forEach { if (it.isNotBlank()) result.add(it.trim()) }
        return result.toList()
    }

    /**
     * Trả về Deep Link mở thẳng kênh trên FPT Play (https://fptplay.vn/xem-truyen-hinh/<slug>).
     * Ưu tiên deepLinkUri người dùng cấu hình; nếu trống sẽ tự ánh xạ theo bảng kênh chuẩn Việt Nam.
     */
    fun resolvedDeepLinkUri(): String {
        val raw = deepLinkUri.trim()
        if (raw.isNotBlank()) {
            // Tự động chuẩn hóa nếu Firebase từng lưu slug cũ chưa khớp trên fptplay.vn
            val normalized = raw
                .replace("/xem-truyen-hinh/thvl1-hd", "/xem-truyen-hinh/thvl1")
                .replace("/xem-truyen-hinh/thvl2-hd", "/xem-truyen-hinh/vinh-long-2")
                .replace("/xem-truyen-hinh/thvl3-hd", "/xem-truyen-hinh/vinh-long-3")
                .replace("/xem-truyen-hinh/vtv-can-tho", "/xem-truyen-hinh/vtv6-hd")
            return normalized
        }
        val key = (id.ifBlank { fptKeyword.ifBlank { name } }).trim().lowercase()
        val slug = DefaultChannels.KNOWN_SLUGS[key]
            ?: DefaultChannels.KNOWN_SLUGS[name.trim().lowercase()]
            ?: DefaultChannels.KNOWN_SLUGS[fptKeyword.trim().lowercase()]
        return if (slug != null) "https://fptplay.vn/xem-truyen-hinh/$slug" else ""
    }
}

/**
 * Các loại lệnh điều khiển gửi qua /devices/{tvId}/commands.
 */
object CommandType {
    const val OPEN_FPT_CHANNEL = "OPEN_FPT_CHANNEL"
    const val OPEN_APP = "OPEN_APP"
    const val VOLUME_UP = "VOLUME_UP"
    const val VOLUME_DOWN = "VOLUME_DOWN"
    const val VOLUME_MUTE = "VOLUME_MUTE"
    const val SET_VOLUME = "SET_VOLUME"
    const val GO_HOME = "GO_HOME"
    const val GO_BACK = "GO_BACK"
    const val POWER_OFF = "POWER_OFF"
    const val WAKE_SCREEN = "WAKE_SCREEN"
    const val DPAD = "DPAD"
    const val MACRO_PLAY = "MACRO_PLAY"
}

/**
 * Lệnh điều khiển từ xa lưu tại /devices/{tvId}/commands/{commandId}.
 */
@IgnoreExtraProperties
data class RemoteCommand(
    val id: String = UUID.randomUUID().toString(),
    val type: String = "",
    val payload: String = "",
    val channelId: String = "",
    val intValue: Int = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val sender: String = "remote"
)

/**
 * Trạng thái 3 quyền ADB cốt lõi trên TV TCL để Remote App cảnh báo đỏ ngay khi bị tắt.
 */
@IgnoreExtraProperties
data class PermissionHealth(
    val isAccessibilityEnabled: Boolean = false,
    val isAccessibilityConnected: Boolean = false,
    val canDrawOverlays: Boolean = false,
    val isIgnoringBatteryOptimizations: Boolean = false,
    val checkedAt: Long = 0L
) {
    fun allHealthy(): Boolean =
        isAccessibilityEnabled && canDrawOverlays && isIgnoringBatteryOptimizations

    fun missingPermissionsVietnamese(): List<String> {
        val missing = mutableListOf<String>()
        if (!isAccessibilityEnabled) missing.add("Quyền Trợ năng (Accessibility)")
        if (!canDrawOverlays) missing.add("Quyền Hiển thị trên ứng dụng khác (Overlay)")
        if (!isIgnoringBatteryOptimizations) missing.add("Quyền Bỏ qua tối ưu hóa pin (Battery Whitelist)")
        return missing
    }
}

/**
 * Trạng thái State Machine chuyển kênh của FptAccessibilityService.
 */
object AccessibilityPhase {
    const val IDLE = "IDLE"
    const val LAUNCHING_APP = "LAUNCHING_APP"
    const val WAIT_FPT_READY = "WAIT_FPT_READY"
    const val NAVIGATE_TO_CHANNEL = "NAVIGATE_TO_CHANNEL"
    const val CLICK_CHANNEL = "CLICK_CHANNEL"
    const val COMPLETED = "COMPLETED"
    const val FAILED_TIMEOUT = "FAILED_TIMEOUT"
}

/**
 * Trạng thái realtime của TV tại /devices/{tvId}/state.
 */
@IgnoreExtraProperties
data class TvState(
    val online: Boolean = false,
    val heartbeatTimestamp: Long = 0L,
    val currentChannelId: String = "",
    val currentChannelName: String = "",
    val statusMessage: String = "Sẵn sàng",
    val accessibilityPhase: String = AccessibilityPhase.IDLE,
    val volumePercent: Int = 35,
    val isMuted: Boolean = false,
    val tvSleeping: Boolean = false,
    val activePackage: String = "",
    val fptPackage: String = "",
    val localIp: String = "",
    val wifiSsid: String = "",
    val lastCommandId: String = "",
    val permissions: PermissionHealth = PermissionHealth()
) {
    fun isRecentlyOnline(nowMs: Long = System.currentTimeMillis(), thresholdMs: Long = 45_000L): Boolean {
        return online && heartbeatTimestamp > 0L && (nowMs - heartbeatTimestamp) <= thresholdMs
    }
}

/**
 * Cấu hình Launcher lưu tại /devices/{tvId}/config.
 */
@IgnoreExtraProperties
data class LauncherConfig(
    val channels: List<ChannelItem> = DefaultChannels.ITEMS,
    val wallpaperUrl: String = DefaultChannels.DEFAULT_WALLPAPER_URL,
    val hiddenAppPackages: List<String> = emptyList(),
    val locationName: String = "Phường Uông Bí",
    val latitude: Double = 21.0358,
    val longitude: Double = 106.7733,
    val tvMacAddress: String = "",
    val sleepMode: String = SLEEP_MODE_BLACK_SCREEN,
    val familyTitle: String = "Tivi Của Mẹ"
) {
    companion object {
        const val SLEEP_MODE_BLACK_SCREEN = "BLACK_SCREEN"
        const val SLEEP_MODE_SYSTEM = "SYSTEM_SLEEP"
    }
}

object DefaultChannels {
    const val DEFAULT_WALLPAPER_URL =
        "https://images.unsplash.com/photo-1506744038136-46273834b3fb?auto=format&fit=crop&w=1920&q=80"

    val KNOWN_SLUGS: Map<String, String> = mapOf(
        "vtv1" to "vtv1-hd",
        "vtv1 hd" to "vtv1-hd",
        "vtv2" to "vtv2-hd",
        "vtv2 hd" to "vtv2-hd",
        "vtv3" to "vtv3-hd",
        "vtv3 hd" to "vtv3-hd",
        "vtv4" to "vtv4-hd",
        "vtv4 hd" to "vtv4-hd",
        "vtv5" to "vtv5-hd",
        "vtv5 hd" to "vtv5-hd",
        "vtv6" to "vtv6-hd",
        "vtv6 hd" to "vtv6-hd",
        "vtv cần thơ" to "vtv6-hd",
        "vtv7" to "vtv7-hd",
        "vtv7 hd" to "vtv7-hd",
        "vtv8" to "vtv8-hd",
        "vtv8 hd" to "vtv8-hd",
        "vtv9" to "vtv9-hd",
        "vtv9 hd" to "vtv9-hd",
        "htv7" to "htv7-hd",
        "htv7 hd" to "htv7-hd",
        "htv9" to "htv9-hd",
        "htv9 hd" to "htv9-hd",
        "thvl1" to "thvl1",
        "thvl1 hd" to "thvl1",
        "vĩnh long 1" to "thvl1",
        "vĩnh long 1 hd" to "thvl1",
        "thvl2" to "vinh-long-2",
        "thvl2 hd" to "vinh-long-2",
        "vĩnh long 2" to "vinh-long-2",
        "vĩnh long 2 hd" to "vinh-long-2",
        "thvl3" to "vinh-long-3",
        "thvl3 hd" to "vinh-long-3",
        "vĩnh long 3" to "vinh-long-3",
        "vĩnh long 3 hd" to "vinh-long-3"
    )

    val ITEMS: List<ChannelItem> = listOf(
        ChannelItem(
            id = "vtv1",
            name = "VTV1 HD",
            logoUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/3/3c/VTV1_logo_2013_final.svg/512px-VTV1_logo_2013_final.svg.png",
            fptKeyword = "VTV1 HD",
            aliases = listOf("VTV1 HD", "VTV1", "VTV 1"),
            deepLinkUri = "https://fptplay.vn/xem-truyen-hinh/vtv1-hd",
            channelNumber = 1,
            delayMs = 2000L,
            sortOrder = 0
        ),
        ChannelItem(
            id = "vtv2",
            name = "VTV2 HD",
            logoUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/4/45/VTV2_logo_2013_final.svg/512px-VTV2_logo_2013_final.svg.png",
            fptKeyword = "VTV2 HD",
            aliases = listOf("VTV2 HD", "VTV2", "VTV 2"),
            deepLinkUri = "https://fptplay.vn/xem-truyen-hinh/vtv2-hd",
            channelNumber = 2,
            delayMs = 2000L,
            sortOrder = 1
        ),
        ChannelItem(
            id = "vtv3",
            name = "VTV3 HD",
            logoUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/5/5d/VTV3_logo_2013_final.svg/512px-VTV3_logo_2013_final.svg.png",
            fptKeyword = "VTV3 HD",
            aliases = listOf("VTV3 HD", "VTV3", "VTV 3"),
            deepLinkUri = "https://fptplay.vn/xem-truyen-hinh/vtv3-hd",
            channelNumber = 3,
            delayMs = 2000L,
            sortOrder = 2
        ),
        ChannelItem(
            id = "vtv4",
            name = "VTV4 HD",
            logoUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/2/26/VTV4_logo_2013_final.svg/512px-VTV4_logo_2013_final.svg.png",
            fptKeyword = "VTV4 HD",
            aliases = listOf("VTV4 HD", "VTV4", "VTV 4"),
            deepLinkUri = "https://fptplay.vn/xem-truyen-hinh/vtv4-hd",
            channelNumber = 4,
            delayMs = 2000L,
            sortOrder = 3
        ),
        ChannelItem(
            id = "vtv5",
            name = "VTV5 HD",
            logoUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/0/0a/VTV5_logo_2013_final.svg/512px-VTV5_logo_2013_final.svg.png",
            fptKeyword = "VTV5 HD",
            aliases = listOf("VTV5 HD", "VTV5", "VTV 5"),
            deepLinkUri = "https://fptplay.vn/xem-truyen-hinh/vtv5-hd",
            channelNumber = 5,
            delayMs = 2000L,
            sortOrder = 4
        ),
        ChannelItem(
            id = "vtv6",
            name = "VTV Cần Thơ",
            logoUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/a/a2/VTV_C%E1%BA%A7n_Th%C6%A1_logo_2022.svg/512px-VTV_C%E1%BA%A7n_Th%C6%A1_logo_2022.svg.png",
            fptKeyword = "VTV Cần Thơ",
            aliases = listOf("VTV Cần Thơ", "VTV6", "VTV6 HD"),
            deepLinkUri = "https://fptplay.vn/xem-truyen-hinh/vtv6-hd",
            channelNumber = 6,
            delayMs = 2000L,
            sortOrder = 5
        ),
        ChannelItem(
            id = "vtv7",
            name = "VTV7 HD",
            logoUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/c/c8/VTV7_logo_2016.svg/512px-VTV7_logo_2016.svg.png",
            fptKeyword = "VTV7 HD",
            aliases = listOf("VTV7 HD", "VTV7", "VTV 7"),
            deepLinkUri = "https://fptplay.vn/xem-truyen-hinh/vtv7-hd",
            channelNumber = 7,
            delayMs = 2000L,
            sortOrder = 6
        ),
        ChannelItem(
            id = "vtv8",
            name = "VTV8 HD",
            logoUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/6/63/VTV8_logo_2016.svg/512px-VTV8_logo_2016.svg.png",
            fptKeyword = "VTV8 HD",
            aliases = listOf("VTV8 HD", "VTV8", "VTV 8"),
            deepLinkUri = "https://fptplay.vn/xem-truyen-hinh/vtv8-hd",
            channelNumber = 8,
            delayMs = 2000L,
            sortOrder = 7
        ),
        ChannelItem(
            id = "vtv9",
            name = "VTV9 HD",
            logoUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/b/be/VTV9_logo_2016.svg/512px-VTV9_logo_2016.svg.png",
            fptKeyword = "VTV9 HD",
            aliases = listOf("VTV9 HD", "VTV9", "VTV 9"),
            deepLinkUri = "https://fptplay.vn/xem-truyen-hinh/vtv9-hd",
            channelNumber = 9,
            delayMs = 2000L,
            sortOrder = 8
        ),
        ChannelItem(
            id = "htv7",
            name = "HTV7 HD",
            logoUrl = "",
            fptKeyword = "HTV7 HD",
            aliases = listOf("HTV7 HD", "HTV7", "HTV 7"),
            deepLinkUri = "https://fptplay.vn/xem-truyen-hinh/htv7-hd",
            channelNumber = 10,
            delayMs = 2000L,
            sortOrder = 9
        ),
        ChannelItem(
            id = "htv9",
            name = "HTV9 HD",
            logoUrl = "",
            fptKeyword = "HTV9 HD",
            aliases = listOf("HTV9 HD", "HTV9", "HTV 9"),
            deepLinkUri = "https://fptplay.vn/xem-truyen-hinh/htv9-hd",
            channelNumber = 11,
            delayMs = 2000L,
            sortOrder = 10
        ),
        ChannelItem(
            id = "thvl1",
            name = "THVL1 HD",
            logoUrl = "",
            fptKeyword = "THVL1 HD",
            aliases = listOf("THVL1 HD", "THVL1", "THVL 1", "Vĩnh Long 1"),
            deepLinkUri = "https://fptplay.vn/xem-truyen-hinh/thvl1",
            channelNumber = 12,
            delayMs = 2000L,
            sortOrder = 11
        ),
        ChannelItem(
            id = "thvl2",
            name = "THVL2 HD",
            logoUrl = "",
            fptKeyword = "THVL2 HD",
            aliases = listOf("THVL2 HD", "THVL2", "THVL 2", "Vĩnh Long 2"),
            deepLinkUri = "https://fptplay.vn/xem-truyen-hinh/vinh-long-2",
            channelNumber = 13,
            delayMs = 2000L,
            sortOrder = 12
        ),
        ChannelItem(
            id = "thvl3",
            name = "THVL3 HD",
            logoUrl = "",
            fptKeyword = "THVL3 HD",
            aliases = listOf("THVL3 HD", "THVL3", "THVL 3", "Vĩnh Long 3"),
            deepLinkUri = "https://fptplay.vn/xem-truyen-hinh/vinh-long-3",
            channelNumber = 14,
            delayMs = 2000L,
            sortOrder = 13
        )
    )
}
