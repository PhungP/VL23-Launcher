# Kiến trúc cảnh báo giới hạn tốc độ (0.38)

```
Overpass (chỉ khi có mạng) ─► RoadStore (mỗi ô 0.05° một tệp nén, trong máy)
GPS ─► RoadMatcher (đường + chiều) ─► providers ─► evaluate (độ tin cậy) ─► LimitStabilizer ─► biển + âm báo
```

| Tệp | Vai trò |
|---|---|
| `SpeedRoads.kt` | `RoadSegment`, đọc `maxspeed*`, hình học, chỉ mục lưới ~200 m |
| `SpeedMatcher.kt` | Ghép vị trí theo khoảng cách, hướng, tính liên tục |
| `SpeedLimit.kt` | `SpeedLimitProvider` (OSM, GOFA; Goong ở `GoongSpeed.kt`), ưu tiên và xung đột, mức tin cậy, chống nhấp nháy |
| `SpeedStore.kt` | Kho offline, câu truy vấn, đọc phản hồi, chọn ô cần tải |
| `TrafficAlert.kt` | Vòng ghép đường, tải dữ liệu, camera, giao diện biển |

## Ghép đường
Ứng viên là mọi đường xe chạy được trong bán kính 25–60 m (theo sai số GPS), **kể cả đường chưa có maxspeed**.
Chi phí = lệch khoảng cách + lệch hướng + chi phí chuyển (cùng đường 0, đường nối 0,5, không nối 4, quay đầu 3).
Đường một chiều chỉ xét đúng chiều. Ứng viên chênh chi phí dưới 1,5 là "sát nút".

## Mức tin cậy
- **UNKNOWN**: chưa có dữ liệu, không có đường gần, đường chưa có maxspeed, sai số GPS > 50 m. Hiện `?`.
- **LOW**: ứng viên sát nút có giới hạn khác, sai số > 25 m, xa đường, chưa rõ hoặc lệch hướng > 35°, điều kiện không đánh giá được, dữ liệu > 180 ngày. Hiện số xám có `?`, không kêu.
- **MEDIUM**: còn lại. Biển xám có `?`; vượt giới hạn thì nháy đỏ và kêu.
- **HIGH**: sai số ≤ 10 m, cách đường ≤ 12 m, lệch ≤ 20°, không có ứng viên sát nút, dữ liệu ≤ 60 ngày, 3 lần liên tiếp.

Mức tin cậy nói về việc **ghép đúng đường**, không xác nhận biển báo ngoài thực địa; OSM luôn là "Dữ liệu bản đồ".

## Nguồn
Số `priority` lớn thắng (GOFA 20 nếu được cấp quyền, Goong 20 hoặc 5, OSM 10). Khác nhau thì ghi vào `conflict`, hạ xuống LOW, không cảnh báo.
Không lấy lớn nhất hay nhỏ nhất. Nguồn biển báo chính thức sau này là thêm một provider có `Verification.VERIFIED`.

## Lựa chọn thiết kế khác với đề bài
- **Tệp nén theo ô thay vì SQLite/Room**: không thêm thư viện, ghi nguyên tử bằng đổi tên, kiểm thử được trên JVM.
- **Tải theo ô quanh xe thay vì gói cả Việt Nam**: gói toàn quốc phải được dựng từ tệp OSM (.pbf) và đăng ở đâu đó để app tải;
  việc đó cần chủ dự án quyết định. `RoadStore` và định dạng ô dùng lại được cho gói này.

Dữ liệu mỗi đoạn: id, hình học, thẻ tên/loại đường/maxspeed/oneway, thời điểm tải. Dung lượng đo được: 8 ô ở Hà Nội khoảng 1–2 MB trên máy
(lượng tải qua mạng lớn hơn nhiều vì là JSON, chưa đo).
