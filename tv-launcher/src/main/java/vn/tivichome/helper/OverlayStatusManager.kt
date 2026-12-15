package vn.tivichome.helper

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView

/**
 * Tận dụng quyền SYSTEM_ALERT_WINDOW để hiển thị thanh pill thông báo nhẹ ở góc trên TV
 * (ví dụ: "Đang chuyển sang VTV1 HD...") mỗi khi nhận lệnh từ xa.
 */
object OverlayStatusManager {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var currentView: TextView? = null
    private var dismissRunnable: Runnable? = null

    fun show(context: Context, message: String, autoDismissMs: Long = 4500L) {
        if (!Settings.canDrawOverlays(context)) return
        val appCtx = context.applicationContext

        mainHandler.post {
            try {
                val wm = appCtx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
                dismissRunnable?.let { mainHandler.removeCallbacks(it) }

                val tv = currentView ?: TextView(appCtx).apply {
                    setTextColor(Color.WHITE)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                    setPadding(44, 20, 44, 20)
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor("#E6101B2D"))
                        cornerRadius = 999f
                        setStroke(2, Color.parseColor("#80FFFFFF"))
                    }
                    elevation = 14f
                }

                tv.text = message

                if (currentView == null) {
                    val params = WindowManager.LayoutParams(
                        WindowManager.LayoutParams.WRAP_CONTENT,
                        WindowManager.LayoutParams.WRAP_CONTENT,
                        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                        PixelFormat.TRANSLUCENT
                    ).apply {
                        gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                        y = 36
                    }
                    wm.addView(tv, params)
                    currentView = tv
                }

                if (autoDismissMs > 0L) {
                    val runnable = Runnable { hide(appCtx) }
                    dismissRunnable = runnable
                    mainHandler.postDelayed(runnable, autoDismissMs)
                }
            } catch (_: Exception) {
            }
        }
    }

    fun hide(context: Context) {
        val appCtx = context.applicationContext
        mainHandler.post {
            try {
                dismissRunnable?.let { mainHandler.removeCallbacks(it) }
                dismissRunnable = null
                currentView?.let { view ->
                    val wm = appCtx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
                    wm.removeViewImmediate(view)
                }
                currentView = null
            } catch (_: Exception) {
                currentView = null
            }
        }
    }
}
