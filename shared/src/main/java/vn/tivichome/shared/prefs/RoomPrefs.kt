package vn.tivichome.shared.prefs

import android.content.Context

/**
 * Lưu Room ID (tvId) và Firebase Database URL (nếu người dùng muốn ghi đè URL trong google-services.json).
 */
object RoomPrefs {
    private const val PREFS_NAME = "tivi_cho_me_monorepo_prefs"
    private const val KEY_ROOM_ID = "room_id"
    private const val KEY_FIREBASE_URL = "firebase_db_url"
    private const val KEY_LAST_COMMAND_ID = "last_command_id"
    private const val KEY_LOCAL_WALLPAPER_URI = "local_wallpaper_uri"

    const val DEFAULT_ROOM_ID = "tivi-cho-me"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getRoomId(context: Context): String {
        val raw = prefs(context).getString(KEY_ROOM_ID, DEFAULT_ROOM_ID)?.trim().orEmpty()
        return raw.ifEmpty { DEFAULT_ROOM_ID }
    }

    fun setRoomId(context: Context, roomId: String) {
        val sanitized = roomId.trim().replace(Regex("[^a-zA-Z0-9_-]"), "")
            .ifEmpty { DEFAULT_ROOM_ID }
        prefs(context).edit().putString(KEY_ROOM_ID, sanitized).apply()
    }

    fun getFirebaseUrl(context: Context): String =
        prefs(context).getString(KEY_FIREBASE_URL, "")?.trim()?.trimEnd('/') ?: ""

    fun setFirebaseUrl(context: Context, url: String) {
        prefs(context).edit().putString(KEY_FIREBASE_URL, url.trim().trimEnd('/')).apply()
    }

    fun getLastCommandId(context: Context): String =
        prefs(context).getString(KEY_LAST_COMMAND_ID, "") ?: ""

    fun setLastCommandId(context: Context, commandId: String) {
        prefs(context).edit().putString(KEY_LAST_COMMAND_ID, commandId).apply()
    }

    fun getLocalWallpaperUri(context: Context): String =
        prefs(context).getString(KEY_LOCAL_WALLPAPER_URI, "") ?: ""

    fun setLocalWallpaperUri(context: Context, uri: String) {
        prefs(context).edit().putString(KEY_LOCAL_WALLPAPER_URI, uri).apply()
    }
}
