package vn.tivichome.helper

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.provider.Settings
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot

class FptAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: FptAccessibilityService? = null
            private set

        @Volatile
        var lastForegroundPackage: String = ""
            private set

        // Android 13+ (API 33+) Global Action IDs for D-Pad
        private const val GLOBAL_DPAD_UP = 16
        private const val GLOBAL_DPAD_DOWN = 17
        private const val GLOBAL_DPAD_LEFT = 18
        private const val GLOBAL_DPAD_RIGHT = 19
        private const val GLOBAL_DPAD_CENTER = 20

        private val AD_DISMISS_LABELS = listOf(
            "bỏ qua", "đóng", "để sau", "thoát quảng cáo", "đóng quảng cáo",
            "skip", "close", "skip ad", "không nhắc lại"
        )

        private val LIVE_TV_MENU_LABELS = listOf(
            "truyền hình", "kênh truyền hình", "live tv"
        )

        private val FAVORITE_TAB_LABELS = listOf(
            "yêu thích", "kênh yêu thích"
        )

        fun isServiceEnabled(context: Context): Boolean {
            if (instance != null) return true
            val enabledServices = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            return enabledServices.contains(context.packageName, ignoreCase = true)
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var activeChannelJob: Job? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString()
        if (!pkg.isNullOrBlank() && pkg != "com.android.systemui") {
            lastForegroundPackage = pkg
        }
    }

    override fun onInterrupt() {
        activeChannelJob?.cancel()
    }

    override fun onDestroy() {
        if (instance === this) {
            instance = null
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    fun pressBack(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)

    fun pressHome(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)

    fun lockScreenIfSupported(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
        } else {
            false
        }
    }

    fun tapCoordinate(x: Float, y: Float): Boolean {
        if (x < 0f || y < 0f) return false
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 80L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    fun pressOk(): Boolean {
        if (Build.VERSION.SDK_INT >= 33 && performGlobalAction(GLOBAL_DPAD_CENTER)) {
            return true
        }
        val root = rootInActiveWindow ?: return false
        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            ?: root.findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY)
            ?: return false
        return clickNodeOrTap(focused)
    }

    fun dpadMove(direction: String): Boolean {
        val upper = direction.uppercase()
        if (Build.VERSION.SDK_INT >= 33) {
            val globalId = when (upper) {
                "UP" -> GLOBAL_DPAD_UP
                "DOWN" -> GLOBAL_DPAD_DOWN
                "LEFT" -> GLOBAL_DPAD_LEFT
                "RIGHT" -> GLOBAL_DPAD_RIGHT
                "OK", "CENTER", "ENTER" -> return pressOk()
                "BACK" -> return pressBack()
                "HOME" -> return pressHome()
                else -> -1
            }
            if (globalId != -1 && performGlobalAction(globalId)) {
                return true
            }
        } else {
            when (upper) {
                "OK", "CENTER", "ENTER" -> return pressOk()
                "BACK" -> return pressBack()
                "HOME" -> return pressHome()
            }
        }

        val root = rootInActiveWindow ?: return false
        val viewDir = when (upper) {
            "UP" -> View.FOCUS_UP
            "DOWN" -> View.FOCUS_DOWN
            "LEFT" -> View.FOCUS_LEFT
            "RIGHT" -> View.FOCUS_RIGHT
            else -> return false
        }

        val current = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            ?: root.findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY)

        if (current != null) {
            val next = current.focusSearch(viewDir)
            if (next != null && focusNode(next)) {
                return true
            }
            val spatialNext = findSpatialNeighbor(root, current, upper)
            if (spatialNext != null && focusNode(spatialNext)) {
                return true
            }
            // Nếu đang ở biên của danh sách cuộn được, cuộn tiếp
            if (upper == "DOWN" || upper == "RIGHT") {
                scrollAnyContainer(root, forward = true)
            } else if (upper == "UP" || upper == "LEFT") {
                scrollAnyContainer(root, forward = false)
            }
            return false
        } else {
            val firstFocusable = collectNodes(root).firstOrNull { it.isFocusable && it.isVisibleToUser }
            return if (firstFocusable != null) focusNode(firstFocusable) else false
        }
    }

    private fun focusNode(node: AccessibilityNodeInfo): Boolean {
        val okInput = node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val okA11y = node.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS)
        node.performAction(AccessibilityNodeInfo.ACTION_SELECT)
        return okInput || okA11y
    }

    private fun clickNodeOrTap(target: AccessibilityNodeInfo): Boolean {
        focusNode(target)
        var curr: AccessibilityNodeInfo? = target
        var depth = 0
        while (curr != null && depth < 6) {
            if (curr.isClickable || curr.isFocusable) {
                curr.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
                if (curr.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    return true
                }
            }
            curr = curr.parent
            depth++
        }
        val rect = Rect()
        target.getBoundsInScreen(rect)
        if (rect.width() > 4 && rect.height() > 4) {
            return tapCoordinate(rect.exactCenterX(), rect.exactCenterY())
        }
        return false
    }

    private fun findSpatialNeighbor(
        root: AccessibilityNodeInfo,
        current: AccessibilityNodeInfo,
        direction: String
    ): AccessibilityNodeInfo? {
        val curRect = Rect()
        current.getBoundsInScreen(curRect)
        val cx = curRect.centerX()
        val cy = curRect.centerY()

        var bestNode: AccessibilityNodeInfo? = null
        var bestScore = Double.MAX_VALUE

        for (candidate in collectNodes(root)) {
            if (candidate == current || !candidate.isFocusable || !candidate.isVisibleToUser) continue
            val r = Rect()
            candidate.getBoundsInScreen(r)
            if (r.width() <= 0 || r.height() <= 0) continue
            val nx = r.centerX()
            val ny = r.centerY()
            val dx = (nx - cx).toDouble()
            val dy = (ny - cy).toDouble()

            val inCone = when (direction) {
                "RIGHT" -> dx > 12 && abs(dy) <= dx * 1.4
                "LEFT" -> dx < -12 && abs(dy) <= abs(dx) * 1.4
                "DOWN" -> dy > 12 && abs(dx) <= dy * 1.8
                "UP" -> dy < -12 && abs(dx) <= abs(dy) * 1.8
                else -> false
            }
            if (!inCone) continue

            val score = hypot(dx, dy) + when (direction) {
                "RIGHT", "LEFT" -> abs(dy) * 1.5
                else -> abs(dx) * 1.5
            }
            if (score < bestScore) {
                bestScore = score
                bestNode = candidate
            }
        }
        return bestNode
    }

    private fun scrollAnyContainer(root: AccessibilityNodeInfo, forward: Boolean): Boolean {
        val action = if (forward) {
            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
        } else {
            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        }
        val scrollable = collectNodes(root).firstOrNull { it.isScrollable && it.isVisibleToUser }
        return scrollable?.performAction(action) ?: false
    }

    fun getVisibleScreenTexts(limit: Int = 35): List<String> {
        val root = rootInActiveWindow ?: return emptyList()
        val texts = LinkedHashSet<String>()
        for (node in collectNodes(root)) {
            if (!node.isVisibleToUser) continue
            val t = node.text?.toString()?.trim()
            val cd = node.contentDescription?.toString()?.trim()
            if (!t.isNullOrBlank() && t.length <= 60) texts.add(t)
            if (!cd.isNullOrBlank() && cd.length <= 60) texts.add(cd)
            if (texts.size >= limit) break
        }
        return texts.toList()
    }

    private fun collectNodes(root: AccessibilityNodeInfo): List<AccessibilityNodeInfo> {
        val list = ArrayList<AccessibilityNodeInfo>(128)
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty() && list.size < 450) {
            val node = queue.removeFirst()
            list.add(node)
            val count = node.childCount
            for (i in 0 until count) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return list
    }

    private fun matchesChannel(rawLabel: String, profile: ChannelProfile): Boolean {
        val cleaned = rawLabel.trim()
        if (cleaned.isEmpty()) return false
        for (alias in profile.aliases) {
            if (cleaned.equals(alias, ignoreCase = true)) return true
            val regex = Regex("(?i)(^|[^A-Z0-9])${Regex.escape(alias)}([^A-Z0-9]|$)")
            if (regex.containsMatchIn(cleaned)) return true
        }
        return false
    }

    private fun findChannelNode(root: AccessibilityNodeInfo, profile: ChannelProfile): AccessibilityNodeInfo? {
        for (node in collectNodes(root)) {
            if (!node.isVisibleToUser) continue
            val t = node.text?.toString() ?: ""
            val cd = node.contentDescription?.toString() ?: ""
            if (matchesChannel(t, profile) || matchesChannel(cd, profile)) {
                return node
            }
        }
        return null
    }

    private fun findNodeByExactOrContains(
        root: AccessibilityNodeInfo,
        labels: List<String>,
        exactOnly: Boolean = false
    ): AccessibilityNodeInfo? {
        val nodes = collectNodes(root).filter { it.isVisibleToUser }
        // Ưu tiên khớp chính xác trước
        for (label in labels) {
            val exact = nodes.firstOrNull { n ->
                n.text?.toString()?.trim()?.equals(label, ignoreCase = true) == true ||
                    n.contentDescription?.toString()?.trim()?.equals(label, ignoreCase = true) == true
            }
            if (exact != null) return exact
        }
        if (exactOnly) return null
        for (label in labels) {
            val partial = nodes.firstOrNull { n ->
                n.text?.toString()?.trim()?.contains(label, ignoreCase = true) == true ||
                    n.contentDescription?.toString()?.trim()?.contains(label, ignoreCase = true) == true
            }
            if (partial != null) return partial
        }
        return null
    }

    /**
     * Điều hướng thông minh mở đúng kênh trên FPT Play TV:
     * 1. Nếu có Macro riêng (do con cấu hình từ xa) -> chạy Macro.
     * 2. Nếu có Deep Link riêng -> mở thẳng Deep Link.
     * 3. Tự động mở FPT Play -> tắt quảng cáo -> vào Truyền hình / Yêu thích -> tìm tên kênh hoặc dò từng ô -> chọn mở.
     */
    fun switchToChannel(
        context: Context,
        profile: ChannelProfile,
        onStatusUpdate: (String) -> Unit
    ) {
        activeChannelJob?.cancel()
        activeChannelJob = serviceScope.launch {
            onStatusUpdate("Đang chuyển sang kênh ${profile.displayName}...")

            // 1. Macro tùy chỉnh nếu người dùng đã lưu từ điện thoại
            if (profile.macroSteps.isNotBlank()) {
                executeMacroInternal(context, profile.macroSteps, onStatusUpdate)
                onStatusUpdate("Đã chạy kịch bản mở kênh ${profile.displayName}")
                return@launch
            }

            // 2. Deep Link nếu có cấu hình riêng
            if (profile.deepLinkUri.isNotBlank()) {
                if (FptPlayInspector.launchDeepLink(context, profile.deepLinkUri)) {
                    delay(1200)
                    onStatusUpdate("Đã mở kênh ${profile.displayName} (Deep Link)")
                    return@launch
                }
            }

            // 3. Mở ứng dụng FPT Play & tự động tìm kênh bằng Accessibility
            val fptPkg = FptPlayInspector.findFptPlayPackage(context)
            if (fptPkg == null) {
                onStatusUpdate("Chưa tìm thấy ứng dụng FPT Play trên TV!")
                return@launch
            }

            if (!lastForegroundPackage.equals(fptPkg, ignoreCase = true)) {
                FptPlayInspector.launchFptPlay(context)
                delay(2400)
            } else {
                delay(300)
            }

            var clickedLiveTvTab = false
            var clickedFavoritesTab = false
            var exitedFullscreenOnce = false
            var scanStepCount = 0

            for (step in 1..20) {
                val root = rootInActiveWindow
                if (root == null) {
                    delay(650)
                    continue
                }

                // A. Tự động đóng popup quảng cáo nếu xuất hiện
                val adDismissNode = findNodeByExactOrContains(root, AD_DISMISS_LABELS, exactOnly = true)
                if (adDismissNode != null) {
                    clickNodeOrTap(adDismissNode)
                    onStatusUpdate("Đã tự đóng thông báo quảng cáo...")
                    delay(900)
                    continue
                }

                // B. Tìm trực tiếp tên kênh trên màn hình hiện tại
                val channelNode = findChannelNode(root, profile)
                if (channelNode != null) {
                    val clicked = clickNodeOrTap(channelNode)
                    delay(500)
                    // Nếu ô chỉ mới nhận focus mà chưa mở, gửi thêm lệnh OK
                    pressOk()
                    onStatusUpdate(
                        if (clicked) "Đã chọn kênh ${profile.displayName}"
                        else "Đã nhấn mở kênh ${profile.displayName}"
                    )
                    return@launch
                }

                val visibleTexts = getVisibleScreenTexts(25)

                // C. Nếu đang phát video toàn màn hình (rất ít chữ trên màn hình), bấm Back 1 lần để hiện danh sách kênh
                if (!exitedFullscreenOnce && step >= 2 &&
                    lastForegroundPackage.equals(fptPkg, ignoreCase = true) &&
                    visibleTexts.size <= 2
                ) {
                    exitedFullscreenOnce = true
                    pressBack()
                    onStatusUpdate("Đang mở danh sách kênh Truyền hình...")
                    delay(1100)
                    continue
                }

                // D. Ưu tiên bấm vào tab "Yêu thích" nếu thấy trên màn hình (nơi ghim 7 kênh của Mẹ)
                if (!clickedFavoritesTab) {
                    val favNode = findNodeByExactOrContains(root, FAVORITE_TAB_LABELS, exactOnly = true)
                    if (favNode != null) {
                        clickedFavoritesTab = true
                        clickNodeOrTap(favNode)
                        onStatusUpdate("Đang vào danh sách kênh Yêu thích...")
                        delay(1100)
                        continue
                    }
                }

                // E. Nếu chưa vào mục "Truyền hình", tìm và bấm vào "Truyền hình"
                if (!clickedLiveTvTab) {
                    val liveTvNode = findNodeByExactOrContains(root, LIVE_TV_MENU_LABELS, exactOnly = true)
                    if (liveTvNode != null) {
                        clickedLiveTvTab = true
                        clickNodeOrTap(liveTvNode)
                        onStatusUpdate("Đang vào mục Truyền hình...")
                        delay(1500)
                        continue
                    }
                }

                // F. Dò từng ô (Focus-scan): một số giao diện FPT Play chỉ hiện tên kênh khi con trỏ di chuyển tới ô logo
                scanStepCount++
                when {
                    scanStepCount == 1 -> dpadMove("DOWN")
                    scanStepCount % 5 == 0 -> {
                        if (!scrollAnyContainer(root, forward = true)) {
                            dpadMove("DOWN")
                        }
                    }
                    else -> {
                        if (!dpadMove("RIGHT")) {
                            dpadMove("DOWN")
                        }
                    }
                }
                delay(700)
            }

            onStatusUpdate("Chưa dò thấy ô kênh ${profile.displayName} - Con có thể hỗ trợ qua Remote 4G")
        }
    }

    fun executeMacro(context: Context, macroSteps: String, onStatusUpdate: (String) -> Unit) {
        activeChannelJob?.cancel()
        activeChannelJob = serviceScope.launch {
            executeMacroInternal(context, macroSteps, onStatusUpdate)
        }
    }

    private suspend fun executeMacroInternal(
        context: Context,
        macroSteps: String,
        onStatusUpdate: (String) -> Unit
    ) {
        val tokens = macroSteps.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        for (token in tokens) {
            val upper = token.uppercase()
            when {
                upper == "LAUNCH_FPT" -> {
                    FptPlayInspector.launchFptPlay(context)
                    delay(2500)
                }
                upper.startsWith("WAIT:") -> {
                    val ms = token.substringAfter(":").toLongOrNull()?.coerceIn(100L, 15000L) ?: 800L
                    delay(ms)
                }
                upper.startsWith("TEXT:") -> {
                    val label = token.substringAfter(":").trim()
                    val root = rootInActiveWindow
                    val node = if (root != null) findNodeByExactOrContains(root, listOf(label)) else null
                    if (node != null) clickNodeOrTap(node)
                    delay(800)
                }
                upper.startsWith("TAP:") -> {
                    val coords = token.substringAfter(":").split("x", ":", ";", " ")
                    val x = coords.getOrNull(0)?.toFloatOrNull() ?: -1f
                    val y = coords.getOrNull(1)?.toFloatOrNull() ?: -1f
                    tapCoordinate(x, y)
                    delay(600)
                }
                upper.contains(":") -> {
                    val dir = upper.substringBefore(":")
                    val times = upper.substringAfter(":").toIntOrNull()?.coerceIn(1, 20) ?: 1
                    repeat(times) {
                        dpadMove(dir)
                        delay(420)
                    }
                }
                else -> {
                    dpadMove(upper)
                    delay(500)
                }
            }
        }
        onStatusUpdate("Đã thực hiện xong chuỗi thao tác")
    }
}
