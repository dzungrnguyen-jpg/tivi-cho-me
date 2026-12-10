# 📺 Tivi Của Mẹ — Bộ Điều Khiển FPT Play Chống Rung Tay & Hỗ Trợ Từ Xa Qua 4G

Giải pháp trọn bộ dành cho người lớn tuổi (tay bị rung, khó thao tác remote TV thông minh) xem 7 kênh truyền hình yêu thích (**VTV3, VTV1, HTV7, HTV9, THVL1, THVL2, THVL3**) trên **TV TCL Android TV**:

- **`tv-agent-android/` (`FptTvHelper.apk`)**: Ứng dụng chạy ngầm trên TV TCL, tự động khởi động cùng TV, dùng Accessibility Service mở FPT Play, đóng quảng cáo và chọn đúng kênh. Tích hợp chế độ *Ngủ màn hình giữ Wi-Fi* giúp bật lại TV từ xa 100% không bị rớt mạng, kèm trang cấu hình nhanh nội bộ tại cổng `8765`.
- **`web-remote/` (PWA Fullscreen)**:
  - **Chế độ của Mẹ (Xiaomi Pad 7)**: 12 ô bấm cực lớn chống trượt/rung tay (`pointerdown` + khóa chống chạm đúp 4.5 giây + giọng đọc tiếng Việt xác nhận + tự dịu màn hình ban đêm).
  - **Chế độ của Con (Điện thoại Samsung qua 4G/5G)**: Giám sát trạng thái TV hai chiều, đọc chữ đang hiển thị trên màn hình TV, chuyển kênh từ xa, cụm phím D-Pad gỡ kẹt và ghi kịch bản Macro dự phòng.
- **`.github/workflows/build-and-deploy.yml`**: Tự động biên dịch file `FptTvHelper.apk` trên đám mây GitHub Actions và xuất bản trang Web App lên GitHub Pages miễn phí.

👉 **Xem hướng dẫn cài đặt chi tiết từng bước tại:** [HUONG_DAN_CAI_DAT.md](./HUONG_DAN_CAI_DAT.md)
