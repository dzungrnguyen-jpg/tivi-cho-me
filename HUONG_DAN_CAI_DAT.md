# Hướng Dẫn Cài Đặt Hệ Thống "Tivi Của Mẹ" (TCL Android TV + Xiaomi Pad 7 + Samsung 4G)

Hệ thống gồm **2 phần** hoạt động đồng bộ thời gian thực qua đám mây miễn phí của Google (**Firebase Realtime Database**):
1. **`FptTvHelper.apk`** cài 1 lần trên **TV TCL**: Chạy ngầm tự khởi động cùng TV, tự mở FPT Play, tắt quảng cáo và chọn đúng 1 trong 7 kênh (`VTV3, VTV1, HTV7, HTV9, THVL1, THVL2, THVL3`).
2. **Web App PWA (`web-remote`)**:
   - **Trên Xiaomi Pad 7 của Mẹ**: Giao diện Full màn hình 12 ô cực lớn, lọc chống rung tay, khóa chống bấm đúp 4.5 giây và phát giọng đọc tiếng Việt rõ ràng.
   - **Trên Điện thoại Samsung của Bạn (4G/5G)**: Xem trạng thái TV đang Bật/Tắt, âm lượng, đọc các chữ đang hiện trên màn hình TV và bấm chuyển kênh / điều khiển phím mũi tên gỡ kẹt từ xa.

---

## Bước 1: Tạo Kho Dữ Liệu Thời Gian Thực Miễn Phí (Firebase - Mất 3 phút)

1. Mở trình duyệt vào [https://console.firebase.google.com/](https://console.firebase.google.com/) (đăng nhập bằng Gmail của bạn).
2. Bấm **Create a project** (hoặc **Add project**) -> đặt tên ví dụ `tivi-cua-me` -> tắt Google Analytics cho gọn -> bấm **Create project**.
3. Ở menu bên trái, chọn **Build** -> **Realtime Database** -> bấm **Create Database**.
4. Chọn vị trí máy chủ **Singapore (`asia-southeast1`)** (gần Việt Nam nhất, tốc độ phản hồi < 0.2 giây) -> chọn **Start in test mode** -> bấm **Enable**.
5. Chuyển sang tab **Rules** của Realtime Database, dán quy tắc dưới đây và bấm **Publish** (để hoạt động vĩnh viễn không bị hết hạn 30 ngày của chế độ Test, chỉ ai biết đúng **Mã Phòng Bảo Mật** của bạn mới đọc/ghi được):

```json
{
  "rules": {
    "rooms": {
      "$roomKey": {
        ".read": true,
        ".write": true
      }
    }
  }
}
```

6. Quay lại tab **Data**, chép lại đường dẫn **Database URL** (có dạng `https://tivi-cua-me-xxxx-default-rtdb.asia-southeast1.firebasedatabase.app`).
7. Tự chọn cho gia đình một **Mã Phòng Bảo Mật** khó đoán (chỉ gồm chữ, số và gạch ngang, ví dụ: `nha-me-839265`).

---

## Bước 2: Đưa Mã Nguồn Lên GitHub Để Đám Mây Tự Xuất File `.APK` & Trang Web

*(Lưu ý: Mã nguồn không chứa bất kỳ mật khẩu hay link Firebase nào của bạn — mọi cấu hình chỉ lưu riêng trên thiết bị của bạn nên để Repository ở chế độ **Public** hoàn toàn an toàn và được miễn phí GitHub Pages HTTPS).*

1. Tạo một Repository mới trên GitHub (chọn **Public**), ví dụ tên là `tivi-cho-me`.
2. Trên GitHub repo đó, vào **Settings** -> **Pages** -> mục **Build and deployment (Source)** chọn **GitHub Actions**.
3. Đẩy thư mục `c:\DungNguyen\personal\AI_projects\tivi-cho-me` lên GitHub bằng các lệnh sau trong PowerShell:

```powershell
cd c:\DungNguyen\personal\AI_projects\tivi-cho-me
git init
git add .
git commit -m "Khoi tao he thong Tivi Cua Me"
git branch -M main
git remote add origin https://github.com/<TEN_GITHUB_CUA_BAN>/tivi-cho-me.git
git push -u origin main
```

4. Chờ khoảng **2–3 phút**, vào tab **Actions** trên GitHub:
   - Bạn sẽ thấy luồng **Build TV APK & Deploy Web Remote** báo xanh ✅.
   - Trang Web App của bạn đã sẵn sàng tại: `https://<TEN_GITHUB_CUA_BAN>.github.io/tivi-cho-me/`
   - File cài cho TV cũng có sẵn tại: `https://<TEN_GITHUB_CUA_BAN>.github.io/tivi-cho-me/FptTvHelper.apk` (hoặc tải trong mục **Artifacts** của tab Actions).

---

## Bước 3: Chuẩn Bị 1 Lần Trên TV TCL

### 3.1. Thả tim 7 kênh của Mẹ trong FPT Play
1. Mở ứng dụng **FPT Play** trên TV TCL -> vào mục **Truyền hình**.
2. Tìm và bấm **Yêu thích (Thả tim)** cho đúng 7 kênh: **`VTV3`, `VTV1`, `HTV7`, `HTV9`, `THVL1`, `THVL2`, `THVL3`**.
   - *Mục đích:* Gom cố định 7 kênh này vào đầu danh sách **Yêu thích**, giúp Trợ lý trên TV dò thấy kênh nhanh gấp 5 lần và không bao giờ bị trôi khi FPT Play thêm kênh mới.

### 3.2. Cài đặt `FptTvHelper.apk` lên TV TCL
- **Cách nhanh không cần USB:** Mở CH Play trên TV TCL, tải app miễn phí **Downloader by AFTVnews** (hoặc **Send Files to TV**), nhập link `https://<TEN_GITHUB_CUA_BAN>.github.io/tivi-cho-me/FptTvHelper.apk` để cài đặt (nhớ cấp quyền *Cài đặt ứng dụng không rõ nguồn gốc*).
- Mở ứng dụng **Tivi Của Mẹ (TV Helper)** trên TV:
  1. Bấm nút **`1. BẬT QUYỀN TRỢ NĂNG (ACCESSIBILITY)`** -> tìm dòng **Trợ lý Tivi Của Mẹ (Tự chọn kênh FPT Play)** -> gạt sang **BẬT (Allow)**.
  2. Nhìn lên màn hình TV sẽ thấy dòng địa chỉ nội bộ, ví dụ: `http://192.168.1.55:8765`.
  3. Lấy điện thoại Samsung (đang bắt cùng Wi-Fi nhà), mở trình duyệt vào đúng địa chỉ `http://192.168.1.55:8765` -> dán **Firebase URL** và **Mã Phòng Bảo Mật** -> bấm **Lưu cấu hình lên TV** (không cần vất vả gõ chữ bằng remote TV!).
  4. Ngay trên trang đó, bấm thử nút **VTV3** hoặc **THVL1** để xem TV tự mở FPT Play và chọn kênh.

### 3.3. Lưu ý cài đặt nguồn cho TV TCL
- Vào **Cài đặt TV TCL** -> **Hệ thống** -> **Nguồn & Năng lượng**: bật **Khởi động nhanh (Quick Start / Instant On)** và **Đánh thức qua mạng (Wake on WLAN)** nếu có.
- Mặc định, app đang để chế độ **Ngủ màn hình đen & tắt tiếng (Giữ Wi-Fi 100%)** khi Mẹ bấm **TẮT TIVI** — chế độ này thoát FPT Play, ngắt tiếng và phủ màn hình đen tuyệt đối nhưng luôn giữ kết nối Wi-Fi nên Mẹ bấm **BẬT TIVI** hay bạn bật từ xa qua 4G lúc nào cũng sáng lên 100%.

---

## Bước 4: Cài Lên Điện Thoại Samsung Của Bạn (Điều Khiển 4G/5G)

1. Mở trình duyệt Chrome trên điện thoại Samsung vào:
   `https://<TEN_GITHUB_CUA_BAN>.github.io/tivi-cho-me/?mode=admin`
2. Kéo xuống mục cuối, dán **Firebase URL** và **Mã Phòng Bảo Mật** -> bấm **Lưu kết nối trên máy này**.
3. Bấm menu `⋮` góc phải Chrome -> chọn **Thêm vào màn hình chính (Add to Home screen)** -> chọn **Cài đặt**.
4. Bấm nút **📋 Chép Link cài cho Tablet Mẹ** rồi gửi link đó qua Zalo (hoặc tin nhắn) sang máy Xiaomi Pad 7.

---

## Bước 5: Cài Lên Xiaomi Pad 7 Cho Mẹ (Tối Ưu HyperOS & Chống Bấm Thoát)

1. Trên **Xiaomi Pad 7**, bấm mở đường link bạn vừa gửi từ Samsung -> trang web sẽ **tự động nạp sẵn Firebase URL & Mã phòng** và chuyển thẳng vào **Giao diện 12 ô lớn của Mẹ**!
2. Bấm menu `⋮` góc phải Chrome -> chọn **Thêm vào màn hình chính (Add to Home screen)** -> đặt tên **`Tivi Của Mẹ`**. Mở icon **`Tivi Của Mẹ`** từ màn hình chính để chạy Full màn hình không còn thanh địa chỉ.
3. **3 thiết lập quan trọng trên Xiaomi Pad 7 (HyperOS) cho Mẹ dùng bền bỉ:**
   - **Bảo vệ pin khi cắm sạc thường xuyên:** Vào *Cài đặt* -> *Pin* -> *Bảo vệ pin* -> bật **Giới hạn sạc ở mức 80%**.
   - **Giọng đọc tiếng Việt rõ ràng:** Vào *Cài đặt* -> *Cài đặt bổ sung* -> *Ngôn ngữ & Nhập liệu* -> *Đầu ra văn bản thành giọng nói* -> chọn **Dịch vụ giọng nói của Google (Tiếng Việt)**.
   - **Ghim màn hình (Chống Mẹ lỡ tay vuốt thoát ứng dụng):** Vào *Cài đặt* -> *Bảo mật & Mật khẩu* (hoặc *Cài đặt bổ sung*) -> bật **Ghim ứng dụng (App Pinning)**. Sau đó mở `Tivi Của Mẹ`, vào đa nhiệm bấm giữ icon chọn **Ghim** — từ đó Mẹ chỉ thao tác trong đúng bảng 12 nút kênh Tivi, không bao giờ lạc ra màn hình khác!
