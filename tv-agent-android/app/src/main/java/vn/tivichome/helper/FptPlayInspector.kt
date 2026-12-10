package vn.tivichome.helper

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

object FptPlayInspector {

    private val KNOWN_PACKAGES = listOf(
        "com.fptplay.ottbox",
        "net.fptplay.ottbox",
        "com.fpt.fptplay",
        "vn.fptplay.ott"
    )

    fun findFptPlayPackage(context: Context): String? {
        val pm = context.packageManager
        for (pkg in KNOWN_PACKAGES) {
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
            pm.getPackageInfo(pkg, 0)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun launchFptPlay(context: Context): Boolean {
        val pm = context.packageManager
        val pkg = findFptPlayPackage(context) ?: return false
        val intent = pm.getLeanbackLaunchIntentForPackage(pkg)
            ?: pm.getLaunchIntentForPackage(pkg)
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
            // Fallback không ép package nếu scheme là fptplay:// riêng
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

    fun inspectInstalledFptInfo(context: Context): JSONObject {
        val result = JSONObject()
        val pm = context.packageManager
        val pkg = findFptPlayPackage(context)
        result.put("installed", pkg != null)
        result.put("packageName", pkg ?: "")
        if (pkg == null) return result

        try {
            val pkgInfo = pm.getPackageInfo(pkg, PackageManager.GET_ACTIVITIES)
            result.put("versionName", pkgInfo.versionName ?: "")
            val exportedActivities = JSONArray()
            pkgInfo.activities?.filter { it.exported }?.forEach { act ->
                exportedActivities.put(act.name)
            }
            result.put("exportedActivities", exportedActivities)
        } catch (e: Exception) {
            result.put("inspectError", e.message ?: "unknown")
        }
        return result
    }
}
