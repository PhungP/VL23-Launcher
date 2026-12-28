# Thử nghiệm trên Nissan Navara VL 2023 (CHƯA thực hiện)

**Người lái không thao tác máy khi xe chạy.** Người ngồi phụ quan sát, bấm và ghi chép; nếu đi một mình thì dừng xe an toàn rồi mới thao tác.
Luôn theo biển báo thật.

## Cài APK
Bản đang cài trên xe được ký bằng khoá phát hành. **APK Debug ký khoá khác nên Android không cho cài đè**: muốn cài phải gỡ app,
mất toàn bộ cài đặt, khoá API, hồ sơ xe và điểm camera đã lưu. Hai lựa chọn:
1. **Nên dùng:** cài đè `app/build/outputs/apk/release/VL23-Launcher-0.38.apk` (đã ký bằng khoá phát hành).
2. Cài `app/build/outputs/apk/debug/app-debug.apk` trên thiết bị khác, hoặc trên xe sau khi đã sao lưu hồ sơ xe và chấp nhận mất dữ liệu.

APK `release-unsigned` không cài được khi chưa ký.

## Chuẩn bị (xe đỗ, có mạng)
1. Cài đặt > Bản đồ > Cảnh báo giao thông: bật cảnh báo và âm báo.
2. Bật "Hiện thông tin ghép đường và ghi nhật ký".
3. Bấm "Tải quanh đây", đợi "Đã cập nhật dữ liệu". Bấm "Thống kê" để xem độ phủ.
4. Kiểm tra GPS: mở trang Bản đồ, khung chữ phải hiện toạ độ, sai số `±m` (nên dưới 15 m) và hướng khi xe lăn bánh.
5. Offline: tắt mạng, tắt mở lại app, biển và tên đường vẫn hiện trong vùng đã tải.
6. Goong (nếu đã được cấp quyền): nhập "Khoá API Goong", bật "Bổ sung bằng Goong", xem bộ đếm và dòng trạng thái.
   Lỗi "từ chối khoá (HTTP 403)" nghĩa là khoá chưa được dùng Speed Limit.

## Ghi lỗi và xuất log
- Ghép sai: người ngồi phụ chạm vào khung chữ trên bản đồ (đánh dấu dòng nhật ký), chụp ảnh biển thật.
- Cuối chuyến (xe đỗ): Cài đặt > "Nhật ký ghép đường" > Xuất. Android 10 trở lên lưu vào Tải xuống; thấp hơn lưu trong
  `Android/data/vn.navara.launcher/files/`. Tệp CSV chứa toạ độ đã đi, chỉ chia sẻ khi bạn muốn.

## Kịch bản (ghi: nơi, biển thật, app hiện gì, có kêu không)
| # | Tuyến / tình huống | Đạt khi | Kết quả |
|---|---|---|---|
| 1 | Đường đô thị có biển | Đúng số sau vài giây, hoặc `?` | |
| 2 | Quốc lộ, đổi 80 → 60 | Đổi sau vài giây, không nhấp nháy | |
| 3 | Cao tốc | Đúng số; đường gom không chen vào | |
| 4 | Đường hai chiều, đi và về, quay đầu | Đúng theo chiều | |
| 5 | Đường song song khác giới hạn | Không lấy số của đường bên cạnh | |
| 6 | Trên cao và bên dưới (vành đai 2, 3) | Hiện xám `?`, không kêu theo tầng kia | |
| 7 | Ngã tư, đường nhánh, dừng đèn đỏ | Giữ đúng đường đang đi | |
| 8 | Vượt quá 4 km/h trở lên, rồi giảm | Nháy đỏ, kêu cách nhau ≥ 8 giây, tắt khi về dưới giới hạn | |
| 9 | Ngõ, đường chưa có dữ liệu | `?`, không kêu | |
| 10 | Khu vực mất Internet (đã tải) | Vẫn hiện | |
| 11 | Ra ngoài vùng đã tải khi không mạng | "Chưa có dữ liệu" | |
| 12 | Hầm, giữa nhà cao tầng | Mất hoặc giảm tin cậy, không kêu sai | |
| 13 | Tắt máy, mở lại | Dữ liệu offline và bộ đếm Goong còn | |

Lỗi nặng nhất là **biển đỏ sai số** hoặc **kêu sai**. Nếu biển thật khác OSM, có thể sửa tại https://www.openstreetmap.org;
app nhận sau khi ô đó được tải lại (30 ngày).

Kết quả trên emulator không chứng minh độ chính xác ngoài thực địa.
