package vn.tivichome.helper

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

/**
 * Giao diện bảng điều khiển ngay trên TV TCL — tối ưu cho điều khiển bằng phím mũi tên Remote TV
 * (có viền sáng vàng nổi bật khi di chuyển con trỏ remote tới từng nút).
 */
class MainActivity : AppCompatActivity() {

    private lateinit var tvStatusA11y: TextView
    private lateinit var tvStatusFpt: TextView
    private lateinit var tvStatusLan: TextView
    private lateinit var tvStatusCloud: TextView
    private lateinit var edtFirebaseUrl: EditText
    private lateinit var edtRoomKey: EditText

    private val uiHandler = Handler(Looper.getMainLooper())
    private val refreshRunnable = object : Runnable {
        override fun run() {
            refreshDashboardStatus()
            uiHandler.postDelayed(this, 2000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Khởi động dịch vụ chạy nền ngay khi mở app
        try {
            ContextCompat.startForegroundService(this, Intent(this, TvAgentService::class.java))
        } catch (_: Exception) {
        }

        buildTvFriendlyUi()
    }

    override fun onResume() {
        super.onResume()
        refreshDashboardStatus()
        uiHandler.post(refreshRunnable)
    }

    override fun onPause() {
        uiHandler.removeCallbacks(refreshRunnable)
        super.onPause()
    }

    private fun buildTvFriendlyUi() {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#0F172A"))
            isFillViewport = true
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(36), dp(28), dp(36), dp(36))
        }

        val title = TextView(this).apply {
            text = "📺 TRỢ LÝ TIVI CỦA MẸ (TCL ANDROID TV)"
            textSize = 24f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#38BDF8"))
        }
        container.addView(title)

        val subtitle = TextView(this).apply {
            text = "Ứng dụng chạy ngầm giúp Mẹ chọn nhanh 7 kênh FPT Play trên Xiaomi Pad 7 và hỗ trợ điều khiển từ xa qua 4G."
            textSize = 15f
            setTextColor(Color.parseColor("#CBD5E1"))
            setPadding(0, dp(6), 0, dp(18))
        }
        container.addView(subtitle)

        // Card trạng thái hệ thống
        val statusCard = createCardLayout()
        tvStatusA11y = createStatusLine()
        tvStatusFpt = createStatusLine()
        tvStatusLan = createStatusLine()
        tvStatusCloud = createStatusLine()

        statusCard.addView(tvStatusA11y)
        statusCard.addView(tvStatusFpt)
        statusCard.addView(tvStatusLan)
        statusCard.addView(tvStatusCloud)
        container.addView(statusCard)

        // Hàng nút thao tác nhanh cho Remote TV
        val actionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(16), 0, dp(16))
        }

        val btnOpenA11y = createTvButton("1. BẬT QUYỀN TRỢ NĂNG (ACCESSIBILITY)", "#D97706") {
            try {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            } catch (_: Exception) {
                startActivity(Intent(Settings.ACTION_SETTINGS))
            }
        }

        val btnTestVtv3 = createTvButton("2. THỬ MỞ KÊNH VTV3 NGAY", "#0D9488") {
            val i = Intent(this, TvAgentService::class.java).apply {
                action = TvAgentService.ACTION_TEST_CHANNEL
                putExtra(TvAgentService.EXTRA_CHANNEL_CODE, "VTV3")
            }
            ContextCompat.startForegroundService(this, i)
            Toast.makeText(this, "Đang thử mở FPT Play -> VTV3...", Toast.LENGTH_SHORT).show()
        }

        actionRow.addView(btnOpenA11y, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = dp(12)
        })
        actionRow.addView(btnTestVtv3, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        container.addView(actionRow)

        // Card cấu hình Firebase (Mẹo: có thể nhập từ điện thoại qua địa chỉ IP nội bộ ở trên!)
        val configCard = createCardLayout()
        val configTitle = TextView(this).apply {
            text = "☁️ CẤU HÌNH ĐÁM MÂY FIREBASE (Mẹo: Mở link http://<IP-TV>:8765 trên điện thoại Samsung để dán cho nhanh!)"
            textSize = 16f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#FACC15"))
            setPadding(0, 0, 0, dp(10))
        }
        configCard.addView(configTitle)

        edtFirebaseUrl = createTvEditText(
            hint = "Firebase URL (https://...-default-rtdb.asia-southeast1.firebasedatabase.app)",
            initial = AppConfig.getFirebaseUrl(this)
        ).apply {
            id = View.generateViewId()
            imeOptions = EditorInfo.IME_ACTION_NEXT
        }
        configCard.addView(edtFirebaseUrl)

        edtRoomKey = createTvEditText(
            hint = "Mã phòng bảo mật (ví dụ: nha-me-8899)",
            initial = AppConfig.getRoomKey(this)
        ).apply {
            id = View.generateViewId()
            imeOptions = EditorInfo.IME_ACTION_DONE
        }
        configCard.addView(edtRoomKey)

        val btnSave = createTvButton("💾 LƯU CẤU HÌNH & KẾT NỐI", "#2563EB") {
            val url = edtFirebaseUrl.text?.toString()?.trim() ?: ""
            val room = edtRoomKey.text?.toString()?.trim() ?: ""
            AppConfig.saveFirebaseConfig(this, url, room)
            val reloadIntent = Intent(this, TvAgentService::class.java).apply {
                action = TvAgentService.ACTION_RELOAD_CONFIG
            }
            ContextCompat.startForegroundService(this, reloadIntent)
            Toast.makeText(this, "Đã lưu cấu hình Firebase!", Toast.LENGTH_SHORT).show()
            refreshDashboardStatus()
        }.apply {
            id = View.generateViewId()
        }

        // Gắn rõ thứ tự di chuyển lên/xuống cho remote TV giữa 2 ô nhập và nút Lưu
        edtFirebaseUrl.nextFocusDownId = edtRoomKey.id
        edtRoomKey.nextFocusUpId = edtFirebaseUrl.id
        edtRoomKey.nextFocusDownId = btnSave.id
        btnSave.nextFocusUpId = edtRoomKey.id
        configCard.addView(btnSave, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(10) })

        container.addView(configCard)
        scroll.addView(container)
        setContentView(scroll)

        btnOpenA11y.requestFocus()
    }

    private fun refreshDashboardStatus() {
        val a11yEnabled = FptAccessibilityService.isServiceEnabled(this)
        val a11yActive = FptAccessibilityService.instance != null
        tvStatusA11y.text = when {
            a11yActive -> "✅ Quyền Trợ năng (Accessibility): ĐANG HOẠT ĐỘNG TỐT"
            a11yEnabled -> "🟡 Quyền Trợ năng: Đã bật trong Cài đặt (đang khởi tạo kết nối...)"
            else -> "⚠️ Quyền Trợ năng: CHƯA BẬT — Hãy bấm nút [1. BẬT QUYỀN TRỢ NĂNG] bên dưới!"
        }
        tvStatusA11y.setTextColor(
            if (a11yActive) Color.parseColor("#4ADE80") else Color.parseColor("#FDBA74")
        )

        val fptPkg = FptPlayInspector.findFptPlayPackage(this)
        tvStatusFpt.text = if (fptPkg != null) {
            "✅ Ứng dụng FPT Play trên TV: Đã tìm thấy ($fptPkg)"
        } else {
            "⚠️ Ứng dụng FPT Play: Chưa tìm thấy trên TV này"
        }
        tvStatusFpt.setTextColor(
            if (fptPkg != null) Color.parseColor("#E2E8F0") else Color.parseColor("#FCA5A5")
        )

        val ip = LocalSetupHttpServer.getLocalIpv4Address()
        tvStatusLan.text = "🌐 Cài đặt nhanh từ điện thoại (cùng Wi-Fi):  http://$ip:8765"
        tvStatusLan.setTextColor(Color.parseColor("#38BDF8"))

        val configured = AppConfig.isConfigured(this)
        val connected = TvAgentService.cloudConnected
        val room = AppConfig.getRoomKey(this)
        if (!edtFirebaseUrl.hasFocus() && edtFirebaseUrl.text.isNullOrBlank()) {
            edtFirebaseUrl.setText(AppConfig.getFirebaseUrl(this))
        }
        if (!edtRoomKey.hasFocus() && edtRoomKey.text.isNullOrBlank()) {
            edtRoomKey.setText(room)
        }
        tvStatusCloud.text = when {
            !configured -> "☁️ Kết nối 4G/Tablet: Chưa nhập Firebase URL & Mã phòng"
            connected -> "✅ Kết nối 4G/Tablet: ONLINE (Phòng: $room) — Trạng thái: ${TvAgentService.lastActionStatus}"
            else -> "🔄 Kết nối 4G/Tablet: Đang kết nối tới Firebase (Phòng: $room)... [${TvAgentService.lastActionStatus}]"
        }
        tvStatusCloud.setTextColor(
            if (connected) Color.parseColor("#4ADE80") else Color.parseColor("#FDE047")
        )
    }

    private fun createCardLayout(): LinearLayout {
        val bg = GradientDrawable().apply {
            setColor(Color.parseColor("#1E293B"))
            cornerRadius = dp(14).toFloat()
            setStroke(dp(1), Color.parseColor("#334155"))
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = bg
            setPadding(dp(20), dp(16), dp(20), dp(16))
        }
    }

    private fun createStatusLine(): TextView {
        return TextView(this).apply {
            textSize = 16f
            setPadding(0, dp(5), 0, dp(5))
        }
    }

    private fun createTvEditText(hint: String, initial: String): EditText {
        val normalBg = GradientDrawable().apply {
            setColor(Color.parseColor("#0F172A"))
            cornerRadius = dp(10).toFloat()
            setStroke(dp(2), Color.parseColor("#475569"))
        }
        val focusedBg = GradientDrawable().apply {
            setColor(Color.parseColor("#0F172A"))
            cornerRadius = dp(10).toFloat()
            setStroke(dp(3), Color.parseColor("#FACC15"))
        }
        val states = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), focusedBg)
            addState(intArrayOf(), normalBg)
        }
        return EditText(this).apply {
            this.hint = hint
            setText(initial)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#64748B"))
            textSize = 15f
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            isSingleLine = true
            background = states
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }
    }

    private fun createTvButton(title: String, hexColor: String, onClick: () -> Unit): Button {
        val normalBg = GradientDrawable().apply {
            setColor(Color.parseColor(hexColor))
            cornerRadius = dp(12).toFloat()
        }
        val focusedBg = GradientDrawable().apply {
            setColor(Color.parseColor(hexColor))
            cornerRadius = dp(12).toFloat()
            setStroke(dp(4), Color.parseColor("#FACC15"))
        }
        val states = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), focusedBg)
            addState(intArrayOf(android.R.attr.state_pressed), focusedBg)
            addState(intArrayOf(), normalBg)
        }
        return Button(this).apply {
            text = title
            isAllCaps = false
            textSize = 15f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = states
            isFocusable = true
            isFocusableInTouchMode = false
            setPadding(dp(18), dp(14), dp(18), dp(14))
            setOnClickListener { onClick() }
        }
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()
}
