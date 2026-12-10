package vn.tivichome.helper

import android.content.Context
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.concurrent.Executors

/**
 * Máy chủ HTTP nội bộ chạy ngay trên TV TCL tại cổng 8765.
 * Giúp con chỉ cần mở trình duyệt điện thoại Samsung (cùng Wi-Fi nhà) vào http://<IP-của-TV>:8765
 * để dán link Firebase & Mã phòng trong 5 giây mà KHÔNG cần gõ từng chữ cái bằng remote TV!
 */
class LocalSetupHttpServer(
    private val context: Context,
    private val port: Int = 8765,
    private val onConfigUpdated: () -> Unit,
    private val onLocalCommand: (type: String, payload: String) -> String
) {
    private var serverSocket: ServerSocket? = null
    private val executor = Executors.newCachedThreadPool()
    @Volatile
    private var running = false

    companion object {
        fun getLocalIpv4Address(): String {
            try {
                val interfaces = NetworkInterface.getNetworkInterfaces() ?: return "127.0.0.1"
                for (intf in java.util.Collections.list(interfaces)) {
                    if (!intf.isUp || intf.isLoopback) continue
                    for (addr in java.util.Collections.list(intf.inetAddresses)) {
                        if (!addr.isLoopbackAddress && addr is Inet4Address) {
                            return addr.hostAddress ?: "127.0.0.1"
                        }
                    }
                }
            } catch (_: Exception) {
            }
            return "127.0.0.1"
        }
    }

    fun start() {
        if (running) return
        running = true
        executor.execute {
            try {
                val server = ServerSocket(port)
                serverSocket = server
                while (running) {
                    val client = server.accept()
                    executor.execute { handleClient(client) }
                }
            } catch (_: Exception) {
                running = false
            }
        }
    }

    fun stop() {
        running = false
        try {
            serverSocket?.close()
        } catch (_: Exception) {
        }
        serverSocket = null
    }

    private fun handleClient(socket: Socket) {
        socket.use { s ->
            s.soTimeout = 5000
            val reader = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.UTF_8))
            val requestLine = reader.readLine() ?: return
            val parts = requestLine.split(" ")
            val method = parts.getOrNull(0) ?: "GET"
            val fullPath = parts.getOrNull(1) ?: "/"

            var contentLength = 0
            while (true) {
                val header = reader.readLine()
                if (header.isNullOrEmpty()) break
                if (header.lowercase().startsWith("content-length:")) {
                    contentLength = header.substringAfter(":").trim().toIntOrNull() ?: 0
                }
            }

            val bodyChars = CharArray(contentLength.coerceIn(0, 65536))
            var readTotal = 0
            while (readTotal < bodyChars.size) {
                val r = reader.read(bodyChars, readTotal, bodyChars.size - readTotal)
                if (r <= 0) break
                readTotal += r
            }
            val body = String(bodyChars, 0, readTotal)

            when {
                method == "POST" && fullPath.startsWith("/save") -> {
                    val params = parseFormUrlEncoded(body)
                    val fbUrl = params["firebaseUrl"] ?: ""
                    val roomKey = params["roomKey"] ?: ""
                    val sleepMode = params["sleepMode"] ?: AppConfig.SLEEP_MODE_BLACK_SCREEN
                    AppConfig.saveFirebaseConfig(context, fbUrl, roomKey, sleepMode)
                    onConfigUpdated()
                    sendHtmlResponse(s, renderSetupPage("Đã lưu cấu hình lên TV thành công!"))
                }
                method == "POST" && fullPath.startsWith("/test") -> {
                    val params = parseFormUrlEncoded(body)
                    val type = params["type"] ?: "CHANNEL"
                    val payload = params["payload"] ?: "VTV3"
                    val msg = onLocalCommand(type, payload)
                    sendHtmlResponse(s, renderSetupPage(msg))
                }
                fullPath.startsWith("/api/inspect") -> {
                    val json = FptPlayInspector.inspectInstalledFptInfo(context)
                    val a11y = FptAccessibilityService.instance
                    json.put("accessibilityRunning", a11y != null)
                    json.put("visibleTexts", org.json.JSONArray(a11y?.getVisibleScreenTexts(40) ?: emptyList<String>()))
                    sendJsonResponse(s, json.toString(2))
                }
                else -> {
                    sendHtmlResponse(s, renderSetupPage(null))
                }
            }
        }
    }

    private fun parseFormUrlEncoded(data: String): Map<String, String> {
        if (data.isBlank()) return emptyMap()
        return data.split("&").mapNotNull { pair ->
            val idx = pair.indexOf('=')
            if (idx <= 0) null
            else {
                val k = URLDecoder.decode(pair.substring(0, idx), "UTF-8")
                val v = URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                k to v
            }
        }.toMap()
    }

    private fun sendHtmlResponse(socket: Socket, html: String) {
        val bytes = html.toByteArray(Charsets.UTF_8)
        val header = "HTTP/1.1 200 OK\r\n" +
            "Content-Type: text/html; charset=utf-8\r\n" +
            "Access-Control-Allow-Origin: *\r\n" +
            "Content-Length: ${bytes.size}\r\n" +
            "Connection: close\r\n\r\n"
        val out = socket.getOutputStream()
        out.write(header.toByteArray(Charsets.UTF_8))
        out.write(bytes)
        out.flush()
    }

    private fun sendJsonResponse(socket: Socket, json: String) {
        val bytes = json.toByteArray(Charsets.UTF_8)
        val header = "HTTP/1.1 200 OK\r\n" +
            "Content-Type: application/json; charset=utf-8\r\n" +
            "Access-Control-Allow-Origin: *\r\n" +
            "Content-Length: ${bytes.size}\r\n" +
            "Connection: close\r\n\r\n"
        val out = socket.getOutputStream()
        out.write(header.toByteArray(Charsets.UTF_8))
        out.write(bytes)
        out.flush()
    }

    private fun escapeHtml(s: String): String =
        s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private fun renderSetupPage(flashMessage: String?): String {
        val fbUrl = escapeHtml(AppConfig.getFirebaseUrl(context))
        val roomKey = escapeHtml(AppConfig.getRoomKey(context))
        val sleepMode = AppConfig.getSleepMode(context)
        val a11yOk = FptAccessibilityService.isServiceEnabled(context)
        val fptPkg = FptPlayInspector.findFptPlayPackage(context) ?: "Chưa tìm thấy"

        return """
<!DOCTYPE html>
<html lang="vi">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1" />
  <title>Cài đặt nhanh Tivi Của Mẹ (TCL TV)</title>
  <style>
    body { font-family: system-ui, sans-serif; background: #0f172a; color: #f8fafc; margin: 0; padding: 18px; }
    .card { max-width: 540px; margin: 0 auto 16px; background: #1e293b; border-radius: 14px; padding: 18px; border: 1px solid #334155; }
    h1 { font-size: 20px; margin: 0 0 12px; color: #38bdf8; }
    label { display: block; font-size: 14px; margin: 12px 0 6px; color: #cbd5e1; }
    input, select { width: 100%; box-sizing: border-box; padding: 12px; border-radius: 10px; border: 1px solid #475569; background: #0f172a; color: #fff; font-size: 15px; }
    button { background: #0d9488; color: #fff; border: none; padding: 12px 16px; border-radius: 10px; font-size: 15px; font-weight: 700; cursor: pointer; margin-top: 12px; width: 100%; }
    .grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: 8px; margin-top: 10px; }
    .grid button { margin-top: 0; background: #2563eb; padding: 10px 6px; font-size: 14px; }
    .flash { background: #065f46; color: #a7f3d0; padding: 10px 14px; border-radius: 10px; margin-bottom: 12px; font-weight: 600; }
    .badge { display: inline-block; padding: 4px 10px; border-radius: 99px; font-size: 13px; font-weight: 600; }
    .ok { background: #065f46; color: #6ee7b7; }
    .warn { background: #7c2d12; color: #fdba74; }
  </style>
</head>
<body>
  <div class="card">
    <h1>📺 Cài đặt Tivi Của Mẹ (Mạng nội bộ)</h1>
    ${if (flashMessage != null) "<div class=\"flash\">${escapeHtml(flashMessage)}</div>" else ""}
    <p>Quyền Trợ năng (Accessibility): <span class="badge ${if (a11yOk) "ok" else "warn"}">${if (a11yOk) "ĐÃ BẬT" else "CHƯA BẬT TRÊN TV"}</span></p>
    <p>Gói FPT Play phát hiện: <strong>${escapeHtml(fptPkg)}</strong></p>

    <form method="POST" action="/save">
      <label>Firebase Realtime Database URL</label>
      <input name="firebaseUrl" placeholder="https://ten-du-an-default-rtdb.asia-southeast1.firebasedatabase.app" value="$fbUrl" required />

      <label>Mã Phòng Bảo Mật (dùng chung cho TV, Tablet Mẹ và Điện thoại Con)</label>
      <input name="roomKey" placeholder="Ví dụ: nha-me-8899" value="$roomKey" required />

      <label>Chế độ khi bấm nút TẮT TV</label>
      <select name="sleepMode">
        <option value="BLACK_SCREEN" ${if (sleepMode == "BLACK_SCREEN") "selected" else ""}>Ngủ màn hình đen & tắt tiếng (Giữ Wi-Fi 100% để luôn bật lại được)</option>
        <option value="SYSTEM_SLEEP" ${if (sleepMode == "SYSTEM_SLEEP") "selected" else ""}>Tắt Standby hệ thống (Cần bật Khởi động nhanh trên TV TCL)</option>
      </select>

      <button type="submit">💾 Lưu cấu hình lên TV</button>
    </form>
  </div>

  <div class="card">
    <h1>⚡ Bấm thử chuyển kênh ngay qua Wi-Fi</h1>
    <div class="grid">
      ${AppConfig.DEFAULT_CHANNELS.joinToString("") { ch ->
            """<form method="POST" action="/test"><input type="hidden" name="type" value="CHANNEL"/><input type="hidden" name="payload" value="${ch.code}"/><button type="submit">${ch.displayName}</button></form>"""
        }}
      <form method="POST" action="/test"><input type="hidden" name="type" value="LAUNCH_FPT"/><input type="hidden" name="payload" value=""/><button type="submit" style="background:#d97706">Mở FPT</button></form>
    </div>
    <p style="font-size:13px;color:#94a3b8;margin-top:12px;">Xem thông tin kỹ thuật giao diện TV: <a href="/api/inspect" style="color:#38bdf8">/api/inspect</a></p>
  </div>
</body>
</html>
        """.trimIndent()
    }
}
