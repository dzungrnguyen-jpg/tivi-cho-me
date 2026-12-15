package vn.tivichome.shared.firebase

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.database.ChildEventListener
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import vn.tivichome.shared.model.ChannelItem
import vn.tivichome.shared.model.DefaultChannels
import vn.tivichome.shared.model.LauncherConfig
import vn.tivichome.shared.model.PermissionHealth
import vn.tivichome.shared.model.RemoteCommand
import vn.tivichome.shared.model.TvState
import vn.tivichome.shared.prefs.RoomPrefs

/**
 * Kho lưu trữ giao tiếp Firebase Realtime Database chung cho cả :tv-launcher và :remote-app.
 * Cấu trúc node:
 * - /devices/{tvId}/commands  -> Luồng lệnh từ xa (Remote -> TV)
 * - /devices/{tvId}/state     -> Trạng thái TV, tiến trình Accessibility, PermissionHealth, heartbeat
 * - /devices/{tvId}/config    -> Danh sách kênh FPT Play, hình nền, app ẩn, vị trí thời tiết, MAC WOL
 */
class FirebaseTvRepository(private val context: Context) {

    private fun getDatabaseOrNull(): FirebaseDatabase? {
        return try {
            val customUrl = RoomPrefs.getFirebaseUrl(context)
            if (FirebaseApp.getApps(context).isEmpty()) {
                val defaultApp = try {
                    FirebaseApp.initializeApp(context)
                } catch (_: Exception) {
                    null
                }
                if (defaultApp == null && customUrl.startsWith("https://")) {
                    val options = FirebaseOptions.Builder()
                        .setApplicationId("1:000000000000:android:tivichome")
                        .setApiKey("AIzaSyTiviChoMeRtdbUrlOnly00000000000")
                        .setDatabaseUrl(customUrl)
                        .build()
                    FirebaseApp.initializeApp(context, options)
                }
            }
            if (FirebaseApp.getApps(context).isEmpty()) {
                return null
            }
            if (customUrl.startsWith("https://")) {
                FirebaseDatabase.getInstance(customUrl)
            } else {
                FirebaseDatabase.getInstance()
            }
        } catch (_: Exception) {
            null
        }
    }

    fun isFirebaseReady(): Boolean = getDatabaseOrNull() != null

    private fun deviceRef(tvId: String): DatabaseReference? {
        val cleanId = tvId.trim().ifEmpty { RoomPrefs.DEFAULT_ROOM_ID }
        return getDatabaseOrNull()?.reference?.child("devices")?.child(cleanId)
    }

    fun observeConnectionState(): Flow<Boolean> = callbackFlow {
        val db = getDatabaseOrNull()
        if (db == null) {
            trySend(false)
            close()
            return@callbackFlow
        }
        val ref = db.getReference(".info/connected")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                trySend(snapshot.getValue(Boolean::class.java) == true)
            }

            override fun onCancelled(error: DatabaseError) {
                trySend(false)
            }
        }
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    fun observeConfig(tvId: String): Flow<LauncherConfig> = callbackFlow {
        val ref = deviceRef(tvId)?.child("config")
        if (ref == null) {
            trySend(LauncherConfig())
            close()
            return@callbackFlow
        }
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val parsed = snapshot.getValue(LauncherConfig::class.java)
                if (parsed == null) {
                    trySend(LauncherConfig())
                } else {
                    val channels = parsed.channels.ifEmpty { DefaultChannels.ITEMS }
                        .sortedBy { it.sortOrder }
                    trySend(parsed.copy(channels = channels))
                }
            }

            override fun onCancelled(error: DatabaseError) {
                trySend(LauncherConfig())
            }
        }
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    fun observeTvState(tvId: String): Flow<TvState> = callbackFlow {
        val ref = deviceRef(tvId)?.child("state")
        if (ref == null) {
            trySend(TvState())
            close()
            return@callbackFlow
        }
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val state = snapshot.getValue(TvState::class.java) ?: TvState()
                trySend(state)
            }

            override fun onCancelled(error: DatabaseError) {
                trySend(TvState(online = false, statusMessage = "Mất kết nối Firebase"))
            }
        }
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    /**
     * TV lắng nghe lệnh mới nhất trên /devices/{tvId}/commands.
     * Bỏ qua lệnh cũ hơn 45 giây khi mới khởi động để tránh tự chạy lại lệnh cũ từ hôm trước.
     */
    fun observeIncomingCommands(tvId: String): Flow<RemoteCommand> = callbackFlow {
        val ref = deviceRef(tvId)?.child("commands")
        if (ref == null) {
            close()
            return@callbackFlow
        }
        val query = ref.orderByChild("timestamp").limitToLast(1)
        val listener = object : ChildEventListener {
            override fun onChildAdded(snapshot: DataSnapshot, previousChildName: String?) {
                val cmd = snapshot.getValue(RemoteCommand::class.java) ?: return
                val effectiveCmd = if (cmd.id.isBlank()) cmd.copy(id = snapshot.key.orEmpty()) else cmd
                val ageMs = System.currentTimeMillis() - effectiveCmd.timestamp
                if (effectiveCmd.timestamp > 0L && ageMs > 45_000L) return
                trySend(effectiveCmd)
            }

            override fun onChildChanged(snapshot: DataSnapshot, previousChildName: String?) {
                val cmd = snapshot.getValue(RemoteCommand::class.java) ?: return
                val effectiveCmd = if (cmd.id.isBlank()) cmd.copy(id = snapshot.key.orEmpty()) else cmd
                trySend(effectiveCmd)
            }

            override fun onChildRemoved(snapshot: DataSnapshot) = Unit
            override fun onChildMoved(snapshot: DataSnapshot, previousChildName: String?) = Unit
            override fun onCancelled(error: DatabaseError) = Unit
        }
        query.addChildEventListener(listener)
        awaitClose { query.removeEventListener(listener) }
    }

    suspend fun sendCommand(tvId: String, command: RemoteCommand): Result<Unit> {
        return try {
            val ref = deviceRef(tvId)?.child("commands")
                ?: return Result.failure(IllegalStateException("Firebase chưa được cấu hình"))
            val pushKey = ref.push().key ?: command.id
            val toWrite = command.copy(id = pushKey, timestamp = System.currentTimeMillis())
            ref.child(pushKey).setValue(toWrite).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateTvState(tvId: String, state: TvState) {
        try {
            deviceRef(tvId)?.child("state")?.setValue(state)?.await()
        } catch (_: Exception) {
        }
    }

    suspend fun updateStatusMessage(tvId: String, message: String, phase: String? = null) {
        try {
            val updates = mutableMapOf<String, Any>(
                "statusMessage" to message,
                "heartbeatTimestamp" to System.currentTimeMillis(),
                "online" to true
            )
            if (phase != null) {
                updates["accessibilityPhase"] = phase
            }
            deviceRef(tvId)?.child("state")?.updateChildren(updates)?.await()
        } catch (_: Exception) {
        }
    }

    suspend fun updatePermissionsHealth(tvId: String, permissions: PermissionHealth) {
        try {
            val updates = mapOf<String, Any>(
                "permissions" to permissions,
                "heartbeatTimestamp" to System.currentTimeMillis(),
                "online" to true
            )
            deviceRef(tvId)?.child("state")?.updateChildren(updates)?.await()
        } catch (_: Exception) {
        }
    }

    suspend fun saveConfig(tvId: String, config: LauncherConfig): Result<Unit> {
        return try {
            val ref = deviceRef(tvId)?.child("config")
                ?: return Result.failure(IllegalStateException("Firebase chưa được cấu hình"))
            ref.setValue(config).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun saveChannels(tvId: String, channels: List<ChannelItem>): Result<Unit> {
        return try {
            val ref = deviceRef(tvId)?.child("config")?.child("channels")
                ?: return Result.failure(IllegalStateException("Firebase chưa được cấu hình"))
            val ordered = channels.mapIndexed { index, item -> item.copy(sortOrder = index) }
            ref.setValue(ordered).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateWallpaperUrl(tvId: String, wallpaperUrl: String): Result<Unit> {
        return try {
            val ref = deviceRef(tvId)?.child("config")?.child("wallpaperUrl")
                ?: return Result.failure(IllegalStateException("Firebase chưa được cấu hình"))
            ref.setValue(wallpaperUrl.trim()).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun ensureDefaultConfigExists(tvId: String) {
        try {
            val ref = deviceRef(tvId)?.child("config") ?: return
            val snap = ref.get().await()
            if (!snap.exists()) {
                ref.setValue(LauncherConfig()).await()
            }
        } catch (_: Exception) {
        }
    }
}
