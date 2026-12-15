# Hệ Thống Điều Khiển TV TCL Từ Xa — Tivi Của Mẹ (Android Monorepo)

Hệ thống Android Monorepo (Kotlin + Jetpack Compose + Firebase Realtime Database) gồm **2 ứng dụng** giao tiếp thời gian thực qua cả Wi-Fi nội bộ lẫn 4G/5G, thiết kế chữ to, trực quan cho người lớn tuổi:

1. **`:tv-launcher` (`vn.tivichome.helper`)** — Cài trên **TV TCL (Android TV / Google TV)**:
   - Custom Home Launcher toàn màn hình với đồng hồ 24h cỡ lớn, Dương lịch, **Âm lịch Việt Nam offline** & **đếm ngược Tết Nguyên Đán**, widget Thời tiết **Open-Meteo** (không cần API key).
   - Hàng 1: Danh sách kênh FPT Play dạng nút viên thuốc bo tròn nền trắng/sáng, đồng bộ 100% từ Firebase.
   - Hàng 2: Danh sách ứng dụng đã cài trên TV (YouTube, FPT Play, Downloader, Cài đặt...), có thể ẩn/hiện từng app.
   - Master `vn.tivichome.helper.FptAccessibilityService` kế thừa chính xác cơ chế dò kênh & đóng quảng cáo từ `FptTvHelper` cũ, nâng cấp State Machine chống treo (timeout 15 giây, hủy ngay lệnh cũ khi bấm kênh mới), bắt phím Home, hiển thị thanh pill overlay (`SYSTEM_ALERT_WINDOW`) và giám sát sức khỏe 3 quyền ADB.
2. **`:remote-app` (`vn.tivichome.remote`)** — Cài trên **Xiaomi Pad 7** (bố cục 2 cột ngang) và **Điện thoại 4G/5G** (bố cục 1 cột dọc):
   - Ánh xạ 1:1 danh sách kênh TV, thanh trượt âm lượng, nút Tăng/Giảm/Tắt tiếng, Home, Back, Bật/Tắt màn hình TV + **Wake-on-LAN (Magic Packet)**.
   - Cảnh báo đỏ ngay nếu 1 trong 3 quyền ADB trên TV bị tắt.
   - Màn hình Quản trị (Admin Panel): Thêm / Sửa / Xóa / Sắp xếp kênh FPT Play và đổi URL hình nền TV từ xa.
3. **`:shared`** — Data models (`ChannelItem`, `RemoteCommand`, `TvState`, `PermissionHealth`, `LauncherConfig`), `FirebaseTvRepository`, `VietnameseLunarCalendar`, và `WeatherRepository`.

---

## 1. Cấu hình Firebase Realtime Database (Miễn phí)

1. Truy cập [Firebase Console](https://console.firebase.google.com/) -> **Create a project** (ví dụ `tivi-cho-me`).
2. Vào **Build** -> **Realtime Database** -> **Create Database** -> chọn khu vực **Singapore (`asia-southeast1`)**.
3. Chuyển sang tab **Rules**, dán quy tắc bảo mật theo `tvId` (Room ID) và bấm **Publish**:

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

4. Vào **Project Settings** -> **Add app (Android)** để tạo 2 ứng dụng Android trong cùng 1 project Firebase:
   - App 1: Package name **`vn.tivichome.helper`** -> tải `google-services.json` đặt vào `tv-launcher/google-services.json` (tham khảo mẫu `tv-launcher/google-services.json.example`).
   - App 2: Package name **`vn.tivichome.remote`** -> tải `google-services.json` đặt vào `remote-app/google-services.json` (tham khảo mẫu `remote-app/google-services.json.example`).

> **Mẹo:** Bạn cũng có thể nhập trực tiếp **Firebase Database URL** trong màn hình Cài đặt của cả 2 app nếu muốn ghi đè URL mặc định.

---

## 2. Biên dịch file APK

### Cách A: Biên dịch trên máy tính (cần JDK 17 + Android SDK 35)
```bash
./gradlew :tv-launcher:assembleDebug :remote-app:assembleDebug
```
File APK xuất ra:
- TV TCL: `tv-launcher/build/outputs/apk/debug/tv-launcher-debug.apk`
- Tablet / Điện thoại: `remote-app/build/outputs/apk/debug/remote-app-debug.apk`

### Cách B: Biên dịch tự động trên GitHub Actions
Đẩy thư mục này lên GitHub, workflow `.github/workflows/build-monorepo.yml` sẽ tự động đóng gói `FptTvHelper.apk` (`:tv-launcher`) và `TiviRemote.apk` (`:remote-app`) trong tab **Actions -> Artifacts**.

---

## 3. Cài đặt & Cấp quyền tự động lên TV TCL bằng Script ADB

### Chuẩn bị trên TV TCL:
1. Vào **Cài đặt -> Hệ thống -> Giới thiệu** -> bấm 7 lần vào **Số bản dựng (Build)** để bật **Tùy chọn nhà phát triển**.
2. Vào **Tùy chọn nhà phát triển** -> bật **Gỡ lỗi USB (USB Debugging)** / **Gỡ lỗi mạng**.
3. Xem địa chỉ IP của TV trong **Cài đặt -> Mạng & Internet** (ví dụ `192.168.1.55`).

### Chạy script trên Windows:
```cmd
scripts\setup_tcl_tv.bat 192.168.1.55
```
*(Hoặc truyền thêm đường dẫn file APK ở tham số thứ 2 nếu bạn tải APK từ GitHub Actions: `scripts\setup_tcl_tv.bat 192.168.1.55 C:\Downloads\FptTvHelper.apk`)*

### Chạy script trên Mac / Linux:
```bash
chmod +x scripts/setup_tcl_tv.sh
./scripts/setup_tcl_tv.sh 192.168.1.55
```

### Các bước script tự động thực hiện trên TV TCL:
1. `adb connect <TV_IP>:5555`
2. `adb install -r` (cài đè giữ nguyên định danh `vn.tivichome.helper`)
3. `appops set vn.tivichome.helper ACCESS_RESTRICTED_SETTINGS allow`
4. `settings put secure enabled_accessibility_services vn.tivichome.helper/vn.tivichome.helper.FptAccessibilityService`
5. `settings put secure accessibility_enabled 1` *(tự động xác thực & ghi lại 2 lần để tránh Google TV TCL reset sau khi mở Restricted Settings)*
6. `dumpsys deviceidle whitelist +vn.tivichome.helper`
7. `appops set vn.tivichome.helper SYSTEM_ALERT_WINDOW allow`
8. `cmd package set-home-activity vn.tivichome.helper/.MainActivity`

---

## 4. Ghép nối TV TCL với Xiaomi Pad 7 & Điện thoại 4G/5G

1. Trên **TV TCL**: Bấm biểu tượng **Cài đặt (⚙️)** góc trên phải -> kiểm tra mục **Mã phòng gia đình (Room ID)** (mặc định: `tivi-cho-me`).
2. Trên **Xiaomi Pad 7 / Điện thoại 4G**: Cài `TiviRemote.apk` -> bấm biểu tượng **⚙️** góc trên phải -> nhập đúng **Room ID** giống trên TV -> bấm **Lưu ghép nối**.
3. Trong cùng màn hình **⚙️** của `:remote-app`, bạn có thể:
   - Thêm / Sửa / Xóa / Sắp xếp kênh FPT Play (tự đồng bộ tức thì sang TV TCL).
   - Đổi URL hình nền TV từ xa.
   - Nhập **Địa chỉ MAC** của TV TCL để bật TV qua **Wake-on-LAN** khi ở nhà.
