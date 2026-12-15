package vn.tivichome.helper

import android.content.Context
import android.os.PowerManager
import android.provider.Settings
import vn.tivichome.shared.model.PermissionHealth

/**
 * Kiểm tra định kỳ 3 quyền ADB quan trọng nhất trên TV TCL để đồng bộ lên Firebase.
 */
object PermissionHealthChecker {

    fun check(context: Context): PermissionHealth {
        val accessibilityEnabled = FptAccessibilityService.isServiceEnabled(context)
        val accessibilityConnected = FptAccessibilityService.instance != null
        val canDrawOverlays = Settings.canDrawOverlays(context)
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val ignoringBattery = pm.isIgnoringBatteryOptimizations(context.packageName)

        return PermissionHealth(
            isAccessibilityEnabled = accessibilityEnabled,
            isAccessibilityConnected = accessibilityConnected,
            canDrawOverlays = canDrawOverlays,
            isIgnoringBatteryOptimizations = ignoringBattery,
            checkedAt = System.currentTimeMillis()
        )
    }
}
