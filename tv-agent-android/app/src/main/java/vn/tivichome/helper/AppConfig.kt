package vn.tivichome.helper

import android.content.Context
import org.json.JSONObject

data class ChannelProfile(
    val code: String,
    val displayName: String,
    val aliases: List<String>,
    val deepLinkUri: String = "",
    val macroSteps: String = ""
)

object AppConfig {
    private const val PREFS_NAME = "tivi_cho_me_prefs"
    private const val KEY_FIREBASE_URL = "firebase_db_url"
    private const val KEY_ROOM_KEY = "room_key"
    private const val KEY_SLEEP_MODE = "sleep_mode" // BLACK_SCREEN | SYSTEM_SLEEP
    private const val KEY_LAST_CMD_ID = "last_cmd_id"
    private const val KEY_LAST_CHANNEL = "last_channel"
    private const val KEY_CHANNEL_OVERRIDES = "channel_overrides_json"

    const val SLEEP_MODE_BLACK_SCREEN = "BLACK_SCREEN"
    const val SLEEP_MODE_SYSTEM = "SYSTEM_SLEEP"

    val DEFAULT_CHANNELS: List<ChannelProfile> = listOf(
        ChannelProfile("VTV3", "VTV3", listOf("VTV3 HD", "VTV3", "VTV 3")),
        ChannelProfile("VTV1", "VTV1", listOf("VTV1 HD", "VTV1", "VTV 1")),
        ChannelProfile("HTV9", "HTV9", listOf("HTV9 HD", "HTV9", "HTV 9")),
        ChannelProfile("HTV7", "HTV7", listOf("HTV7 HD", "HTV7", "HTV 7")),
        ChannelProfile("THVL1", "THVL1", listOf("THVL1 HD", "THVL1", "THVL 1", "Vĩnh Long 1")),
        ChannelProfile("THVL2", "THVL2", listOf("THVL2 HD", "THVL2", "THVL 2", "Vĩnh Long 2")),
        ChannelProfile("THVL3", "THVL3", listOf("THVL3 HD", "THVL3", "THVL 3", "Vĩnh Long 3"))
    )

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getFirebaseUrl(context: Context): String =
        prefs(context).getString(KEY_FIREBASE_URL, "")?.trim()?.trimEnd('/') ?: ""

    fun getRoomKey(context: Context): String =
        prefs(context).getString(KEY_ROOM_KEY, "")?.trim() ?: ""

    fun saveFirebaseConfig(context: Context, firebaseUrl: String, roomKey: String, sleepMode: String? = null) {
        val cleanUrl = firebaseUrl.trim().trimEnd('/')
        val cleanRoom = roomKey.trim().replace(Regex("[^a-zA-Z0-9_-]"), "")
        val editor = prefs(context).edit()
            .putString(KEY_FIREBASE_URL, cleanUrl)
            .putString(KEY_ROOM_KEY, cleanRoom)
        if (!sleepMode.isNullOrBlank()) {
            editor.putString(KEY_SLEEP_MODE, sleepMode)
        }
        editor.apply()
    }

    fun getSleepMode(context: Context): String =
        prefs(context).getString(KEY_SLEEP_MODE, SLEEP_MODE_BLACK_SCREEN) ?: SLEEP_MODE_BLACK_SCREEN

    fun setSleepMode(context: Context, mode: String) {
        prefs(context).edit().putString(KEY_SLEEP_MODE, mode).apply()
    }

    fun getLastCommandId(context: Context): String =
        prefs(context).getString(KEY_LAST_CMD_ID, "") ?: ""

    fun setLastCommandId(context: Context, cmdId: String) {
        prefs(context).edit().putString(KEY_LAST_CMD_ID, cmdId).apply()
    }

    fun getLastChannel(context: Context): String =
        prefs(context).getString(KEY_LAST_CHANNEL, "VTV3") ?: "VTV3"

    fun setLastChannel(context: Context, code: String) {
        prefs(context).edit().putString(KEY_LAST_CHANNEL, code).apply()
    }

    fun saveChannelOverride(context: Context, code: String, deepLinkUri: String, macroSteps: String) {
        val root = try {
            JSONObject(prefs(context).getString(KEY_CHANNEL_OVERRIDES, "{}") ?: "{}")
        } catch (_: Exception) {
            JSONObject()
        }
        val item = JSONObject().apply {
            put("deepLinkUri", deepLinkUri.trim())
            put("macroSteps", macroSteps.trim())
        }
        root.put(code.uppercase(), item)
        prefs(context).edit().putString(KEY_CHANNEL_OVERRIDES, root.toString()).apply()
    }

    fun getChannelOverridesJson(context: Context): JSONObject {
        return try {
            JSONObject(prefs(context).getString(KEY_CHANNEL_OVERRIDES, "{}") ?: "{}")
        } catch (_: Exception) {
            JSONObject()
        }
    }

    fun getChannelProfile(context: Context, rawCode: String): ChannelProfile {
        val upper = rawCode.trim().uppercase()
        val base = DEFAULT_CHANNELS.find { it.code == upper }
            ?: ChannelProfile(upper, upper, listOf("$upper HD", upper))
        val overrides = getChannelOverridesJson(context).optJSONObject(upper) ?: return base
        return base.copy(
            deepLinkUri = overrides.optString("deepLinkUri", ""),
            macroSteps = overrides.optString("macroSteps", "")
        )
    }

    fun isConfigured(context: Context): Boolean =
        getFirebaseUrl(context).startsWith("https://") && getRoomKey(context).isNotEmpty()
}
