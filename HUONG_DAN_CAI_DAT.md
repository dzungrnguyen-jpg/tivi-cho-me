# Hướng Dẫn Cài Đặt Chi Tiết Hệ Thống "Tivi Của Mẹ" v2.0
**(TV TCL Google TV/Android TV + Xiaomi Pad 7 + Điện Thoại 4G/5G)**

Hệ thống đã được biên dịch tự động sẵn trên **GitHub Actions** — bạn **không cần cài Android Studio**, chỉ cần tải trực tiếp 2 file `.apk` và làm theo 5 bước dưới đây (mất khoảng 10 phút).

---

## Link tải trực tiếp 2 file APK (Luôn là bản mới nhất)

| Thiết bị cài | Tên file APK | Link tải trực tiếp |
|---|---|---|
| **TV TCL** (`:tv-launcher`) | `FptTvHelper.apk` | https://dzungrnguyen-jpg.github.io/tivi-cho-me/FptTvHelper.apk |
| **Xiaomi Pad 7 & Điện thoại 4G/5G** (`:remote-app`) | `TiviRemote.apk` | https://dzungrnguyen-jpg.github.io/tivi-cho-me/TiviRemote.apk |

> Bạn cũng có thể tải cả 2 file trong tab **Actions** trên GitHub -> chọn lần chạy xanh gần nhất -> mục **Artifacts -> `TiviChoMe-Monorepo-APKs`**.

---

## Bước 1: Tạo Firebase Realtime Database Miễn Phí (3 phút)
*(Nếu bạn đã tạo Firebase ở phiên bản cũ rồi thì dùng lại luôn **Firebase Database URL** cũ — chỉ cần cập nhật thêm mục `"devices"` trong tab **Rules** bên dưới!)*

1. Mở [https://console.firebase.google.com/](https://console.firebase.google.com/) và đăng nhập Gmail.
2. Bấm **Create a project** -> đặt tên ví dụ `tivi-cua-me` -> tắt Google Analytics -> bấm **Create project**.
3. Menu bên trái chọn **Build** -> **Realtime Database** -> bấm **Create Database**.
4. Chọn máy chủ **Singapore (`asia-southeast1`)** -> chọn **Start in test mode** -> bấm **Enable**.
5. Chuyển sang tab **Rules**, xóa nội dung cũ, dán đoạn JSON dưới đây và bấm **Publish**:

```json
{
  "rules": {
    "devices": {
      "$tvId": {
        ".read": true,
        ".write": true
      }
    }
  }
}
```

6. Quay lại tab **Data**, copy đường dẫn **Database URL** (dạng `https://tivi-cua-me-xxxx-default-rtdb.asia-southeast1.firebasedatabase.app`).
7. Tự chọn 1 **Mã phòng gia đình (`Room ID`)** không dấu, không khoảng trắng, ví dụ: `tivi-cho-me` (hoặc `nha-me-839265`).

> **Không cần biên dịch lại APK!** App đã hỗ trợ nhập trực tiếp **Firebase Database URL** + **Room ID** ngay trong màn hình Cài đặt (⚙️) của TV và Remote App.
> *(Tùy chọn nâng cao: nếu bạn vẫn muốn nhúng sẵn `google-services.json` vào APK khi GitHub Actions build, chỉ cần tạo 2 GitHub Repository Secrets tên `GOOGLE_SERVICES_TV_JSON` và `GOOGLE_SERVICES_REMOTE_JSON` trong Settings -> Secrets and variables -> Actions).*

---

## Bước 2: Chuẩn Bị Trên TV TCL (2 phút)

### 2.1. Thả tim các kênh hay xem trong FPT Play (rất nên làm)
- Mở **FPT Play** trên TV TCL -> vào **Truyền hình** -> bấm **Yêu thích (Thả tim)** cho các kênh hay xem (`VTV1 HD`, `VTV2 HD`, `VTV3 HD`, `HTV7`, `HTV9`, `THVL1`...).
- Việc này giúp Trợ lý tìm thấy kênh ngay ở đầu tab **Yêu thích** chỉ sau 2–3 giây.

### 2.2. Bật chế độ Gỡ lỗi (USB/Network Debugging) & xem IP của TV TCL
1. Trên TV TCL vào **Cài đặt (⚙️)** -> **Hệ thống** -> **Giới thiệu (About)**.
2. Kéo xuống dòng **Bản dựng Android TV OS (Build)** -> bấm nút **OK** liên tục **7 lần** đến khi hiện *"Bạn đã là nhà phát triển"*.
3. Quay lại **Hệ thống** -> vào **Tùy chọn nhà phát triển (Developer Options)** -> bật **Gỡ lỗi USB (USB Debugging)** (và **Gỡ lỗi mạng** nếu có).
4. Vào **Cài đặt** -> **Mạng & Internet** -> bấm vào tên Wi-Fi đang kết nối để xem **Địa chỉ IP** của TV (ví dụ: `192.168.1.55`).

---

## Bước 3: Cài `FptTvHelper.apk` & Cấp Quyền Tự Động Cho TV TCL Bằng Script (2 phút)

1. Trên máy tính Windows (cùng Wi-Fi với TV TCL), tải file `FptTvHelper.apk` từ link:
   `https://dzungrnguyen-jpg.github.io/tivi-cho-me/FptTvHelper.apk`
   và lưu vào thư mục `c:\DungNguyen\personal\AI_projects\tivi-cho-me\FptTvHelper.apk`.
2. Mở **PowerShell** hoặc **Command Prompt (CMD)** và chạy đúng 2 lệnh sau (thay `192.168.1.55` bằng IP thật của TV TCL):

```cmd
cd c:\DungNguyen\personal\AI_projects\tivi-cho-me
scripts\setup_tcl_tv.bat 192.168.1.55 FptTvHelper.apk
```

*(Trên Mac/Linux chạy: `chmod +x scripts/setup_tcl_tv.sh && ./scripts/setup_tcl_tv.sh 192.168.1.55 FptTvHelper.apk`)*

3. Nhìn lên màn hình TV TCL: nếu hiện bảng **"Cho phép gỡ lỗi USB?"**, tick chọn **Luôn cho phép từ máy tính này** -> bấm **OK**.
4. Script sẽ **tự động làm toàn bộ 7 việc**:
   - Kết nối ADB tới TV TCL.
   - Cài đặt đè `FptTvHelper.apk` (`vn.tivichome.helper`).
   - Cấp `ACCESS_RESTRICTED_SETTINGS` (cho Android TV 12/13/14).
   - Bật `vn.tivichome.helper/vn.tivichome.helper.FptAccessibilityService` & `accessibility_enabled 1` (lặp xác nhận 2 lần cho chắc chắn trên Google TV TCL).
   - Thêm vào Battery Doze Whitelist (`dumpsys deviceidle whitelist`).
   - Cấp quyền hiển thị nổi `SYSTEM_ALERT_WINDOW` (hiện thông báo *"Đang chuyển sang VTV1..."* và mở app từ nền).
   - Đặt **Tivi Của Mẹ** làm **Home Launcher mặc định** và tự mở màn hình chính lên ngay.

### 3.1. Nhập kết nối Firebase trên TV TCL (1 lần duy nhất)
1. Trên giao diện chính mới của TV TCL, bấm remote di chuyển lên góc trên bên phải vào biểu tượng **Cài đặt (⚙️)** -> bấm **OK**.
2. Kiểm tra 3 dòng **Kiểm tra sức khỏe quyền hệ thống (ADB)** đều phải hiện màu xanh **`ĐÃ BẬT`**.
3. Nhập:
   - **Mã phòng gia đình (Room ID):** `tivi-cho-me` (hoặc mã bạn đã chọn ở Bước 1).
   - **Firebase Database URL:** dán link `https://...firebasedatabase.app` từ Bước 1.
4. Bấm **Lưu kết nối phòng**. Khi biểu tượng đám mây góc trên phải chuyển sang màu **xanh dương**, TV đã online sẵn sàng!

---

## Bước 4: Cài `TiviRemote.apk` Lên Xiaomi Pad 7 & Điện Thoại 4G/5G (2 phút)

1. Trên **Xiaomi Pad 7** (của Mẹ) và **Điện thoại 4G/5G** (của bạn), mở trình duyệt vào:
   `https://dzungrnguyen-jpg.github.io/tivi-cho-me/TiviRemote.apk`
2. Tải về và bấm cài đặt (nếu Android hỏi *"Cài đặt ứng dụng không rõ nguồn gốc"*, chọn **Cho phép**).
3. Mở app **Điều Khiển Tivi Của Mẹ**:
   - Bấm biểu tượng **⚙️** góc trên phải.
   - Nhập đúng **Room ID** và **Firebase Database URL** giống hệt trên TV TCL -> bấm **Lưu ghép nối Room ID**.
   - Quay ra màn hình chính: bạn sẽ thấy chấm xanh **`TV Đang Online`** cùng toàn bộ lưới nút kênh TV đồng bộ 1:1 với TV TCL!

### Mẹo tối ưu riêng cho Xiaomi Pad 7 (HyperOS) của Mẹ:
- **Sạc bền pin khi cắm lâu:** *Cài đặt -> Pin -> Bảo vệ pin -> Giới hạn sạc 80%*.
- **Ghim màn hình (chống Mẹ vuốt nhầm thoát app):** *Cài đặt -> Cài đặt bổ sung / Bảo mật -> bật Ghim ứng dụng (App Pinning)*, sau đó ghim app **Điều Khiển Tivi Của Mẹ** ở chế độ nằm ngang 2 cột.

---

## Bước 5: Quản Lý Kênh, Hình Nền & Bật TV Từ Xa (Admin Panel)

Ngay trên **Điện thoại 4G/5G** (hoặc Xiaomi Pad 7), bấm **⚙️** góc trên phải để điều khiển từ xa mọi cấu hình của TV:
- **Thêm / Sửa / Xóa / Sắp xếp kênh FPT Play:** Bấm **Thêm kênh** hoặc biểu tượng **✏️ / ↑ / ↓ / 🗑️** — danh sách kênh trên màn hình chính TV TCL sẽ tự cập nhật ngay lập tức.
- **Đổi hình nền TV từ xa:** Dán link ảnh đẹp vào ô **URL hình nền TV** -> bấm **Đẩy cấu hình lên TV ngay**.
- **Bật TV bằng Wake-on-LAN (khi ở nhà cùng Wi-Fi):** Xem địa chỉ MAC Wi-Fi của TV TCL trong *Cài đặt TV -> Mạng & Internet*, nhập vào ô **Địa chỉ MAC TV TCL** (ví dụ `AA:BB:CC:DD:EE:FF`) -> bấm **Đẩy cấu hình lên TV ngay**.

---

## Xử Lý Nhanh Lỗi Thường Gặp

1. **Remote App hiện thanh cảnh báo ĐỎ "TV TCL đang bị tắt quyền ADB":**
   - Chạy lại lệnh `scripts\setup_tcl_tv.bat <IP_TV_TCL> FptTvHelper.apk` trên máy tính (chỉ mất 10 giây) để bật lại đủ 3 quyền.
2. **Bấm nút kênh nhưng FPT Play không tự chọn đúng kênh:**
   - Đảm bảo kênh đó đã được **Thả tim (Yêu thích)** trong FPT Play.
   - Trong mục **⚙️ -> Sửa kênh** trên Remote App, kiểm tra ô **Từ khóa nhận diện (`fptKeyword`)** khớp đúng tên hiện trong FPT Play (ví dụ `VTV1 HD` hoặc `THVL1`) và tăng **Độ trễ (ms)** lên `2800`–`3500` nếu mạng nhà mở FPT Play hơi chậm.
3. **Bấm Tắt TV rồi sau đó không bật lại được qua 4G:**
   - Trong **⚙️ -> Cấu hình TV từ xa**, chọn chế độ **`Ngủ màn hình đen (Giữ Wi-Fi)`** (mặc định). Chế độ này tắt tiếng và phủ đen màn hình hoàn toàn nhưng vẫn giữ Wi-Fi 24/7 để bật sáng ngay qua 4G/5G.
