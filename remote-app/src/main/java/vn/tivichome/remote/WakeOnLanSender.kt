package vn.tivichome.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

/**
 * Gửi gói tin Wake-on-LAN (Magic Packet - UDP port 9) để bật TV TCL khi dùng chung Wi-Fi nhà.
 */
object WakeOnLanSender {

    suspend fun sendMagicPacket(macAddress: String, broadcastIp: String = "255.255.255.255"): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                val macBytes = parseMacBytes(macAddress)
                    ?: return@withContext Result.failure(IllegalArgumentException("Địa chỉ MAC không hợp lệ (ví dụ: AA:BB:CC:DD:EE:FF)"))

                val bytes = ByteArray(6 + 16 * macBytes.size)
                for (i in 0 until 6) {
                    bytes[i] = 0xFF.toByte()
                }
                for (i in 6 until bytes.size step macBytes.size) {
                    System.arraycopy(macBytes, 0, bytes, i, macBytes.size)
                }

                val address = InetAddress.getByName(broadcastIp)
                val packet = DatagramPacket(bytes, bytes.size, address, 9)
                DatagramSocket().use { socket ->
                    socket.broadcast = true
                    socket.send(packet)
                }
                Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private fun parseMacBytes(macStr: String): ByteArray? {
        val parts = macStr.trim().split(":", "-")
        if (parts.size != 6) return null
        return try {
            ByteArray(6) { i -> parts[i].toInt(16).toByte() }
        } catch (_: Exception) {
            null
        }
    }
}
