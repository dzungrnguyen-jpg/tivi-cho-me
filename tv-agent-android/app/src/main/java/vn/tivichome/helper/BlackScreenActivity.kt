package vn.tivichome.helper

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity
import java.lang.ref.WeakReference

/**
 * Màn hình đen tuyệt đối ("Ngủ màn hình giữ mạng"):
 * Khi TV TCL tắt nguồn sâu dễ làm mất Wi-Fi khiến không thể bật lại từ Tablet hoặc qua 4G.
 * Chế độ này thoát FPT Play, tắt tiếng tạm thời, hạ độ sáng màn hình về mức tối nhất và phủ đen 100%,
 * giúp TV im lặng & tối đen như đã tắt nhưng vẫn giữ kết nối Wi-Fi 24/7 để bật lên tức thì.
 * Nếu người ở nhà bấm bất kỳ phím nào trên remote vật lý, màn hình cũng tự sáng và mở tiếng trở lại.
 */
class BlackScreenActivity : AppCompatActivity() {

    companion object {
        @Volatile
        var isSleepingOverlayActive: Boolean = false
            private set

        private var currentRef: WeakReference<BlackScreenActivity>? = null

        fun launch(context: Context) {
            val intent = Intent(context, BlackScreenActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            context.startActivity(intent)
        }

        fun dismissIfOpen(context: Context) {
            unmuteAudio(context)
            isSleepingOverlayActive = false
            currentRef?.get()?.runOnUiThread {
                currentRef?.get()?.finish()
            }
            currentRef = null
        }

        private fun unmuteAudio(context: Context) {
            try {
                val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0)
                } else {
                    @Suppress("DEPRECATION")
                    am.setStreamMute(AudioManager.STREAM_MUSIC, false)
                }
            } catch (_: Exception) {
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        currentRef = WeakReference(this)
        isSleepingOverlayActive = true

        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            keepScreenOn = false
            isFocusable = true
            isFocusableInTouchMode = true
        }
        setContentView(root)
        applyDarkWindowSettings()
    }

    private fun applyDarkWindowSettings() {
        val lp = window.attributes
        lp.screenBrightness = 0.01f
        window.attributes = lp
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                or View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            )
    }

    override fun onResume() {
        super.onResume()
        isSleepingOverlayActive = true
        applyDarkWindowSettings()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        // Bấm bất kỳ nút nào trên remote vật lý của TV sẽ đánh thức TV trở lại bình thường
        wakeAndClose()
        return true
    }

    override fun onTouchEvent(event: MotionEvent?): Boolean {
        if (event?.action == MotionEvent.ACTION_DOWN) {
            wakeAndClose()
            return true
        }
        return super.onTouchEvent(event)
    }

    private fun wakeAndClose() {
        unmuteAudio(this)
        isSleepingOverlayActive = false
        finish()
    }

    override fun onDestroy() {
        isSleepingOverlayActive = false
        if (currentRef?.get() === this) {
            currentRef = null
        }
        super.onDestroy()
    }
}
