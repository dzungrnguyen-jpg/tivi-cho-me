package vn.tivichome.helper

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build

data class InstalledTvApp(
    val packageName: String,
    val label: String,
    val icon: Drawable?
)

/**
 * Kế thừa chính xác danh sách package FPT Play và cơ chế mở app từ FptTvHelper cũ.
 */
object FptPlayInspector {

    val KNOWN_FPT_PACKAGES = listOf(
        "com.fptplay.ottbox",
        "net.fptplay.ottbox",
        "com.fpt.fptplay",
        "vn.fptplay.ott"
    )

    fun findFptPlayPackage(context: Context): String? {
        val pm = context.packageManager
        for (pkg in KNOWN_FPT_PACKAGES) {
            if (isPackageInstalled(pm, pkg)) return pkg
        }
        return try {
            val installed = pm.getInstalledApplications(0)
            installed.firstOrNull { appInfo ->
                val pkgLower = appInfo.packageName.lowercase()
                pkgLower.contains("fptplay") || (pkgLower.contains("fpt") && pkgLower.contains("ott"))
            }?.packageName
        } catch (_: Exception) {
            null
        }
    }

    private fun isPackageInstalled(pm: PackageManager, pkg: String): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(pkg, 0)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun launchFptPlay(context: Context): Boolean {
        val pkg = findFptPlayPackage(context) ?: return false
        return launchAppByPackage(context, pkg)
    }

    fun launchAppByPackage(context: Context, packageName: String): Boolean {
        val pm = context.packageManager
        val intent = pm.getLeanbackLaunchIntentForPackage(packageName)
            ?: pm.getLaunchIntentForPackage(packageName)
            ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        return try {
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun launchDeepLink(context: Context, uriString: String): Boolean {
        return try {
            val pkg = findFptPlayPackage(context)
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uriString)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (pkg != null) {
                    setPackage(pkg)
                }
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            try {
                val fallback = Intent(Intent.ACTION_VIEW, Uri.parse(uriString)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(fallback)
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    /**
     * Lấy danh sách ứng dụng đã cài trên Android TV (ưu tiên Leanback + ứng dụng thường).
     */
    fun getInstalledTvApps(context: Context): List<InstalledTvApp> {
        val pm = context.packageManager
        val ownPkg = context.packageName
        val map = LinkedHashMap<String, InstalledTvApp>()

        val intents = listOf(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER),
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        )

        for (intent in intents) {
            val resolved = try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.queryIntentActivities(intent, 0)
                }
            } catch (_: Exception) {
                emptyList()
            }
            for (info in resolved) {
                val pkg = info.activityInfo?.packageName ?: continue
                if (pkg == ownPkg || map.containsKey(pkg)) continue
                val label = info.loadLabel(pm)?.toString()?.trim().orEmpty().ifEmpty { pkg }
                val icon = try {
                    info.loadIcon(pm)
                } catch (_: Exception) {
                    null
                }
                map[pkg] = InstalledTvApp(packageName = pkg, label = label, icon = icon)
            }
        }

        // Ưu tiên đẩy các app quen thuộc (FPT Play, YouTube, Downloader, Settings) lên đầu
        val priorityOrder = listOf(
            "com.android.tv.settings",
            "com.esaba.downloader",
            "com.fptplay.ottbox",
            "net.fptplay.ottbox",
            "com.fpt.fptplay",
            "vn.fptplay.ott",
            "com.google.android.youtube.tv",
            "com.google.android.youtube"
        )

        return map.values.sortedWith(
            compareBy<InstalledTvApp> { app ->
                val idx = priorityOrder.indexOf(app.packageName)
                if (idx >= 0) idx else Int.MAX_VALUE
            }.thenBy { it.label.lowercase() }
        )
    }
}
