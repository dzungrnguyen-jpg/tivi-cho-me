package vn.tivichome.helper

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.media.AudioManager
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity
import java.lang.ref.WeakReference

/**
 * Kế thừa từ FptTvHelper: Màn hình đen giữ Wi-Fi để bật lại TV tức thì từ Remote 4G/5G.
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
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0)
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

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        unmuteAudio(this)
        isSleepingOverlayActive = false
        finish()
        return true
    }

    override fun onTouchEvent(event: MotionEvent?): Boolean {
        if (event?.action == MotionEvent.ACTION_DOWN) {
            unmuteAudio(this)
            isSleepingOverlayActive = false
            finish()
            return true
        }
        return super.onTouchEvent(event)
    }

    override fun onDestroy() {
        isSleepingOverlayActive = false
        if (currentRef?.get() === this) currentRef = null
        super.onDestroy()
    }
}
