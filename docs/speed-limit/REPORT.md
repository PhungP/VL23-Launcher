# Báo cáo nghiệm thu – cảnh báo giới hạn tốc độ (0.38)

Sau nghiệm thu, chủ dự án đã duyệt ký, commit, gộp vào `main` và phát hành v0.38. **Chưa thử trên xe.**

## Tổng trạng thái
| Phần | Đã viết | Đã kiểm thử | Còn lại |
|---|---|---|---|
| Ghép đường, độ tin cậy | Có | JVM, emulator | Thực địa |
| OSM offline, thống kê độ phủ | Có | JVM, emulator với dữ liệu thật | Gói toàn quốc |
| Goong | Có | **Chỉ mock** | Khoá có quyền, gọi thật |
| Biển, âm báo | Có | JVM; emulator thấy nháy đỏ và log tiếng kêu | **Chưa nghe âm thanh thật** |
| GOFA | Chỗ cắm | Không | Chờ API và quyền |
| Trên xe | | **Chưa** | `FIELD_TEST.md` |

## 1. Hệ thống cũ (trước 0.38)
Lấy maxspeed lớn nhất trong 18 m, chỉ hỏi đường có maxspeed, không xét hướng, giữ giá trị cũ khi mất mạng. Chi tiết: `AUDIT.md`.

## 2. Thay đổi trong đợt này (so với bản 0.38 trước đó)
Lỗi tìm thấy khi rà soát và đã sửa:
- Kết quả đổi liên tục giữa hai trạng thái thì biển cũ bị giữ mãi → sau 4 lần không khớp thì bỏ.
- Tốc độ dao động quanh ngưỡng làm tiếng báo kêu lại ngay → phải về bằng hoặc dưới giới hạn mới tắt, hai tiếng cách ≥ 8 giây.
- Đường trên cao chồng đường dưới vẫn có thể cảnh báo → khác tầng, cùng hướng, khác giới hạn thì LOW.
- Một ô tải tay bị lỗi chặn mọi ô sau, kể cả ô xe đang đứng → xếp xuống cuối, ô đang đứng được ưu tiên.

Thay đổi theo yêu cầu:
- Chỉ HIGH hiện biển đỏ. MEDIUM/LOW hiện xám có `?`. MEDIUM vẫn kêu và nháy đỏ khi vượt; LOW/UNKNOWN thì không.
- Hai nguồn khác nhau → LOW.
- Thêm Goong, ngân sách, thống kê độ phủ, nhật ký, đánh dấu lỗi và xuất log.

## 3. Kiến trúc provider
`SpeedLimitProvider` (không đổi chữ ký): OSM (10), Goong (20 hoặc 5 theo lựa chọn), GOFA (20, không trả gì).
`LimitClaim` thêm trần độ tin cậy: Goong tối đa MEDIUM, trừ khi OSM cùng giá trị.

## 4. Road Matching
Khoảng cách, sai số GPS, hướng, tốc độ, hình học, chiều một chiều, tính liên tục; chi tiết `DESIGN.md`.
Loại đường không dùng để chấm điểm và không dùng để suy đoán giới hạn.

## 5. OSM offline
Ô 0,05°, mỗi ô một tệp nén, ghi tạm rồi đổi tên; tệp hỏng bị xoá để tải lại; làm mới sau 30 ngày; tối đa 250 MB.
**Không dùng SQLite/Room** như đề bài: giữ kho đã hoàn thành (ghi nguyên tử, không thêm thư viện), chưa thấy lỗi buộc phải đổi.
Thẻ lưu: highway, maxspeed*, name, ref, oneway, lanes, destination, junction, layer, bridge, tunnel.

Độ phủ đo trên emulator, 9 ô quanh Hà Nội: khoảng 9.183/55.289 đường có maxspeed (17%); theo loại: motorway 79%, secondary 70%,
trunk 67%, primary 60%, tertiary 60%, residential 14%, service 5%. Chỉ 7 đường có giá trị theo chiều.
(Tỷ lệ có dữ liệu, **không phải** tỷ lệ đúng ngoài thực địa.)

## 6–7. Goong, quota, chi phí
`GOONG_INTEGRATION.md`.

## 8. GOFA và nguồn khác
GOFA chưa công bố API giới hạn tốc độ (`GOFA.md`). Vietbando, Google Roads, dữ liệu cơ quan đường bộ, dữ liệu cộng đồng: chưa khảo sát.

## 9. Tệp thay đổi (so với `main`)
Mới: `SpeedRoads.kt`, `SpeedMatcher.kt`, `SpeedLimit.kt`, `SpeedStore.kt`, `SpeedStats.kt`, `SpeedLog.kt`, `GoongSpeed.kt`,
`GoongHttp.kt`, `app/src/debug/AndroidManifest.xml`, `SpeedLimitTest.kt`, `GoongSpeedTest.kt`, `docs/speed-limit/`.
Sửa: `TrafficAlert.kt`, `MainActivity.kt`, `Prefs.kt`, `Settings.kt`, `build.gradle.kts`, README, RELEASE_NOTES, TEST_REPORT.
Không thêm thư viện; không đổi package, application ID, khoá ký, OTA. `MapLibreView.kt`, `MapPane.kt`, `Navigation.kt` không đổi.

## 10–11. Kiểm thử
**Unit test: 183/183 đạt** (141 cũ, 23 giới hạn tốc độ, 19 Goong/âm báo/ghép đường).

**Emulator** (dữ liệu OSM Hà Nội thật, GPS giả, hướng luôn 0° nên chỉ chạy về bắc):

| Kịch bản | Kết quả |
|---|---|
| Lê Duẩn 40 km/h | Biển đỏ 60, "cao" |
| 75 km/h | Nháy đỏ/trắng, log tiếng kêu cách 8 giây |
| Đường chưa có maxspeed, Goong giả | "80?" MEDIUM |
| Goong giả khác OSM | "80?" LOW, không kêu |
| 500, timeout, 403 | Như mô tả trong báo cáo Goong |
| Tắt mạng, mở lại app | Vẫn 60; bộ đếm Goong còn |
| Ngoài vùng đã tải | `?` "Chưa có dữ liệu" |
| Tải thêm khi mất mạng | Báo lỗi, 10 tệp ô còn nguyên |
| Tắt định vị | `?` |
| Xuất log | Tệp CSV trong Tải xuống, không chứa khoá |

Đường song song, nhánh, giao lộ, quay đầu, GPS nhiễu, đổi giới hạn: **chỉ unit test với đường mô phỏng**, chưa chạy trên emulator.
Cài đặt bật/tắt cảnh báo trong đợt này không bấm thử trên emulator.

**Hiệu năng (emulator, không đại diện cho Tbox):** không thấy FATAL/ANR; PSS khoảng 160 MB ở trang bản đồ, lên 255 MB sau khi mở Cài đặt
và thống kê; CPU chủ yếu do luồng vẽ bản đồ (~50% một lõi), các luồng nền vài phần trăm. Vòng ghép đường chạy 2 lần/giây.
**Chưa đo:** pin, thời gian truy vấn kho, lượng dữ liệu di động, đối chứng khi tắt cảnh báo.

## 12–13. Build
| Bản | Đường dẫn | SHA-256 |
|---|---|---|
| Debug (khoá debug) | `app/build/outputs/apk/debug/app-debug.apk` | `b23b175021ed8871c22386c076365dec7e0d67ddeb5c862b2d8f405bd7204a94` |
| Release R8, **chưa ký** | `app/build/outputs/apk/release/app-release-unsigned.apk` | `5c7932cf980af3b105e064ea4721fa95b9ae1ac238761a0d89b2cd514f237d88` |

| Release **đã ký** | `app/build/outputs/apk/release/VL23-Launcher-0.38.apk` | `49b8bc7188eb608e4ece86244f5af6bdb7b08051df3ee34e157fe1a36a5b6326` |

Bản release chưa chạy thử trên thiết bị.

## 14. Vấn đề còn tồn tại
- Goong: chưa có khoá được cấp quyền; chưa biết độ chính xác, cách tính lượt, quyền lưu kết quả.
- APK Debug không cài đè được lên bản đang dùng trên xe (khác khoá).
- Phần lớn ngõ và đường nhỏ hiện `?`.
- Vào vùng mới khi không có mạng và chưa tải trước thì không có giới hạn.
- Đường trên cao: dựa vào thẻ `layer/bridge` của OSM; thiếu thẻ thì không phát hiện được.
- MEDIUM hiển thị xám nhưng vẫn kêu khi vượt; nếu muốn chỉ HIGH mới kêu thì đổi một điều kiện.
- Biển chỉ hiện ở trang Bản đồ; âm báo chạy ở mọi trang.
- Máy chủ Overpass công cộng chỉ hợp dùng cá nhân; camera vẫn hỏi Overpass và gửi toạ độ.
- Chưa có nguồn "Đã xác minh"; chưa vẽ đoạn đường đã ghép lên bản đồ.
- Khoá API có thể nằm trong bản sao lưu Android.

## 15. Thử trên xe
`FIELD_TEST.md`.
