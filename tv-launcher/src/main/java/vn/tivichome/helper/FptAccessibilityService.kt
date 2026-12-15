package vn.tivichome.helper

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.provider.Settings
import android.view.KeyEvent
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
import kotlinx.coroutines.withTimeoutOrNull
import vn.tivichome.shared.model.AccessibilityPhase
import vn.tivichome.shared.model.ChannelItem
import kotlin.math.abs
import kotlin.math.hypot

/**
 * GIỮ NGUYÊN CLASS PATH: vn.tivichome.helper.FptAccessibilityService
 * Master Accessibility Engine gộp 3 chức năng:
 * 1. Giữ làm Home Launcher mặc định trên Google TV TCL (bắt phím Home).
 * 2. State Machine mở kênh FPT Play (kế thừa node-finding & ad-dismiss từ FptTvHelper cũ, chống treo 15s, hủy Job cũ ngay lập tức).
 * 3. Điều khiển nguồn & hệ thống (GLOBAL_ACTION_LOCK_SCREEN, GLOBAL_ACTION_HOME, GLOBAL_ACTION_BACK, D-Pad).
 */
class FptAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: FptAccessibilityService? = null
            private set

        @Volatile
        var lastForegroundPackage: String = ""
            private set

        private const val SWITCH_TIMEOUT_MS = 15_000L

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

    /**
     * Chức năng 1: Bắt phím HOME trên Google TV TCL để luôn quay về giao diện Custom Launcher của app.
     */
    override fun onKeyEvent(event: KeyEvent?): Boolean {
        if (event != null && event.keyCode == KeyEvent.KEYCODE_HOME && event.action == KeyEvent.ACTION_UP) {
            if (lastForegroundPackage != packageName) {
                launchHomeLauncher()
                return true
            }
        }
        return super.onKeyEvent(event)
    }

    fun launchHomeLauncher(): Boolean {
        return try {
            val intent = Intent(this, MainActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
            }
            startActivity(intent)
            true
        } catch (_: Exception) {
            performGlobalAction(GLOBAL_ACTION_HOME)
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

    // --- Chức năng 3: Điều khiển nguồn & hệ thống ---

    fun pressBack(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)

    fun pressHome(): Boolean {
        val launched = launchHomeLauncher()
        return launched || performGlobalAction(GLOBAL_ACTION_HOME)
    }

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

    // --- Chức năng 2: State Machine tự động mở kênh FPT Play ---

    /**
     * State Machine:
     * LAUNCHING_APP -> WAIT_FPT_READY -> NAVIGATE_TO_CHANNEL -> CLICK_CHANNEL -> COMPLETED / FAILED_TIMEOUT
     * - Hủy ngay Job kênh A nếu nhận lệnh kênh B.
     * - Timeout tối đa 15 giây / lượt.
     */
    fun switchToChannel(
        context: Context,
        channel: ChannelItem,
        onProgress: (phase: String, statusMessage: String) -> Unit
    ) {
        activeChannelJob?.cancel()
        activeChannelJob = serviceScope.launch {
            val report: (String, String, Long) -> Unit = { phase, msg, overlayMs ->
                OverlayStatusManager.show(context, msg, overlayMs)
                onProgress(phase, msg)
            }

            report(AccessibilityPhase.LAUNCHING_APP, "Đang chuyển sang ${channel.name}...", 16_000L)

            val finished = withTimeoutOrNull(SWITCH_TIMEOUT_MS) {
                runChannelStateMachine(context, channel, report)
            }

            if (finished == null) {
                report(
                    AccessibilityPhase.FAILED_TIMEOUT,
                    "Quá thời gian 15 giây khi mở ${channel.name}",
                    4500L
                )
            }
        }
    }

    private suspend fun runChannelStateMachine(
        context: Context,
        channel: ChannelItem,
        report: (phase: String, msg: String, overlayMs: Long) -> Unit
    ): Boolean {
        // 1. Macro tùy chỉnh nếu có
        if (channel.macroSteps.isNotBlank()) {
            report(AccessibilityPhase.NAVIGATE_TO_CHANNEL, "Đang chạy kịch bản mở ${channel.name}...", 10_000L)
            executeMacroInternal(context, channel.macroSteps)
            report(AccessibilityPhase.COMPLETED, "Đã mở ${channel.name}", 3000L)
            return true
        }

        // 2. Deep Link chính thức của FPT Play (mở thẳng kênh trong 1-2 giây, chính xác 100%)
        val resolvedDeepLink = channel.resolvedDeepLinkUri()
        if (resolvedDeepLink.isNotBlank()) {
            if (FptPlayInspector.launchDeepLink(context, resolvedDeepLink)) {
                report(AccessibilityPhase.WAIT_FPT_READY, "Đang mở thẳng ${channel.name}...", 6000L)
                delay(1800L)
                // Tự động đóng popup quảng cáo nếu FPT Play hiện thông báo sau khi mở Deep Link
                rootInActiveWindow?.let { root ->
                    val adNode = findNodeByExactOrContains(root, AD_DISMISS_LABELS, exactOnly = true)
                    if (adNode != null) {
                        clickNodeOrTap(adNode)
                        delay(600L)
                    }
                }
                report(AccessibilityPhase.COMPLETED, "Đã chuyển sang ${channel.name}", 2500L)
                return true
            }
        }

        // 3. LAUNCHING_APP: Mở FPT Play
        val fptPkg = FptPlayInspector.findFptPlayPackage(context)
        if (fptPkg == null) {
            report(AccessibilityPhase.FAILED_TIMEOUT, "Chưa cài ứng dụng FPT Play trên TV!", 5000L)
            return false
        }

        val launchDelay = channel.delayMs.coerceIn(800L, 6000L)
        if (!lastForegroundPackage.equals(fptPkg, ignoreCase = true)) {
            FptPlayInspector.launchFptPlay(context)
            report(AccessibilityPhase.WAIT_FPT_READY, "Đang mở FPT Play cho ${channel.name}...", 10_000L)
            delay(launchDelay)
        } else {
            report(AccessibilityPhase.WAIT_FPT_READY, "Đang tìm kênh ${channel.name}...", 10_000L)
            delay(350L)
        }

        // 4. NAVIGATE_TO_CHANNEL -> CLICK_CHANNEL (kế thừa chính xác từ FptTvHelper cũ)
        var clickedLiveTvTab = false
        var clickedFavoritesTab = false
        var exitedFullscreenOnce = false
        var scanStepCount = 0

        for (step in 1..20) {
            val root = rootInActiveWindow
            if (root == null) {
                delay(550L)
                continue
            }

            // A. Tự động đóng popup quảng cáo nếu gặp
            val adDismissNode = findNodeByExactOrContains(root, AD_DISMISS_LABELS, exactOnly = true)
            if (adDismissNode != null) {
                clickNodeOrTap(adDismissNode)
                report(AccessibilityPhase.NAVIGATE_TO_CHANNEL, "Đang đóng quảng cáo FPT Play...", 8000L)
                delay(800L)
                continue
            }

            // B. Tìm trực tiếp node kênh trên màn hình hiện tại
            val channelNode = findChannelNode(root, channel)
            if (channelNode != null) {
                report(AccessibilityPhase.CLICK_CHANNEL, "Đang chọn kênh ${channel.name}...", 5000L)
                clickNodeOrTap(channelNode)
                delay(450L)
                pressOk()
                report(AccessibilityPhase.COMPLETED, "Đã chuyển sang ${channel.name}", 3000L)
                return true
            }

            val visibleTexts = getVisibleScreenTexts(25)

            // C. Nếu đang xem toàn màn hình (ít chữ), bấm Back 1 lần để mở danh sách kênh
            if (!exitedFullscreenOnce && step >= 2 &&
                lastForegroundPackage.equals(fptPkg, ignoreCase = true) &&
                visibleTexts.size <= 2
            ) {
                exitedFullscreenOnce = true
                pressBack()
                report(AccessibilityPhase.NAVIGATE_TO_CHANNEL, "Đang mở danh sách kênh...", 8000L)
                delay(1000L)
                continue
            }

            // D. Ưu tiên vào tab "Yêu thích"
            if (!clickedFavoritesTab) {
                val favNode = findNodeByExactOrContains(root, FAVORITE_TAB_LABELS, exactOnly = true)
                if (favNode != null) {
                    clickedFavoritesTab = true
                    clickNodeOrTap(favNode)
                    report(AccessibilityPhase.NAVIGATE_TO_CHANNEL, "Đang vào mục Yêu thích...", 8000L)
                    delay(1000L)
                    continue
                }
            }

            // E. Vào mục "Truyền hình"
            if (!clickedLiveTvTab) {
                val liveTvNode = findNodeByExactOrContains(root, LIVE_TV_MENU_LABELS, exactOnly = true)
                if (liveTvNode != null) {
                    clickedLiveTvTab = true
                    clickNodeOrTap(liveTvNode)
                    report(AccessibilityPhase.NAVIGATE_TO_CHANNEL, "Đang vào mục Truyền hình...", 8000L)
                    delay(1300L)
                    continue
                }
            }

            // F. Focus-scan D-Pad từng ô (tránh bấm DOWN khi đang ở player Lịch phát sóng)
            scanStepCount++
            val inLivePlayerBar = visibleTexts.any { it.contains("Lịch phát sóng", ignoreCase = true) }
            when {
                inLivePlayerBar && scanStepCount == 1 -> pressOk()
                scanStepCount == 1 -> dpadMove("LEFT")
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
            delay(600L)
        }

        report(AccessibilityPhase.FAILED_TIMEOUT, "Không tìm thấy ${channel.name} trên FPT Play", 4500L)
        return false
    }

    fun executeMacro(context: Context, macroSteps: String, onDone: (String) -> Unit) {
        activeChannelJob?.cancel()
        activeChannelJob = serviceScope.launch {
            withTimeoutOrNull(SWITCH_TIMEOUT_MS) {
                executeMacroInternal(context, macroSteps)
            }
            onDone("Đã chạy xong chuỗi thao tác")
        }
    }

    private suspend fun executeMacroInternal(context: Context, macroSteps: String) {
        val tokens = macroSteps.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        for (token in tokens) {
            val upper = token.uppercase()
            when {
                upper == "LAUNCH_FPT" -> {
                    FptPlayInspector.launchFptPlay(context)
                    delay(2200L)
                }
                upper.startsWith("WAIT:") -> {
                    val ms = token.substringAfter(":").toLongOrNull()?.coerceIn(100L, 10_000L) ?: 800L
                    delay(ms)
                }
                upper.startsWith("TEXT:") -> {
                    val label = token.substringAfter(":").trim()
                    val root = rootInActiveWindow
                    val node = if (root != null) findNodeByExactOrContains(root, listOf(label)) else null
                    if (node != null) clickNodeOrTap(node)
                    delay(700L)
                }
                upper.startsWith("TAP:") -> {
                    val coords = token.substringAfter(":").split("x", ":", ";", " ")
                    val x = coords.getOrNull(0)?.toFloatOrNull() ?: -1f
                    val y = coords.getOrNull(1)?.toFloatOrNull() ?: -1f
                    tapCoordinate(x, y)
                    delay(500L)
                }
                upper.contains(":") -> {
                    val dir = upper.substringBefore(":")
                    val times = upper.substringAfter(":").toIntOrNull()?.coerceIn(1, 20) ?: 1
                    repeat(times) {
                        dpadMove(dir)
                        delay(400L)
                    }
                }
                else -> {
                    dpadMove(upper)
                    delay(450L)
                }
            }
        }
    }

    // --- Helper Node Traversal (kế thừa từ FptTvHelper) ---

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
            val dx = (r.centerX() - cx).toDouble()
            val dy = (r.centerY() - cy).toDouble()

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

    fun getVisibleScreenTexts(limit: Int = 30): List<String> {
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

    private fun matchesChannel(rawLabel: String, channel: ChannelItem): Boolean {
        val cleaned = rawLabel.trim()
        if (cleaned.isEmpty()) return false
        for (keyword in channel.allMatchKeywords()) {
            if (cleaned.equals(keyword, ignoreCase = true)) return true
            val regex = Regex("(?i)(^|[^A-Z0-9])${Regex.escape(keyword)}([^A-Z0-9]|$)")
            if (regex.containsMatchIn(cleaned)) return true
        }
        return false
    }

    private fun findChannelNode(root: AccessibilityNodeInfo, channel: ChannelItem): AccessibilityNodeInfo? {
        for (node in collectNodes(root)) {
            if (!node.isVisibleToUser) continue
            val t = node.text?.toString() ?: ""
            val cd = node.contentDescription?.toString() ?: ""
            if (matchesChannel(t, channel) || matchesChannel(cd, channel)) {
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
}
