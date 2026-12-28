# Giai đoạn 1 – Audit hệ thống cảnh báo giới hạn tốc độ (bản 0.37)

Phạm vi: `TrafficAlert.kt`, `MainActivity.kt` (nơi phát cảnh báo), `Weather.kt` (LocationHolder),
`MapLibreView.kt`, `MapPane.kt`, `Navigation.kt`. Hai tệp bản đồ chỉ vẽ điểm camera, không tính giới hạn tốc độ;
`Navigation.kt` chỉ chiếu vị trí lên tuyến dẫn đường, không liên quan giới hạn.

## Hiện trạng

| Hạng mục | Cách làm ở 0.37 |
|---|---|
| Nguồn | OSM qua Overpass công cộng, hỏi trực tiếp khi xe chạy |
| Truy vấn | `way(around:18)[highway][maxspeed]`, mỗi > 80 m và > 5 giây |
| `maxspeed` | Chỉ thẻ `maxspeed`; lấy số đầu chuỗi |
| Xác định đoạn đường | Không có. Lấy **giá trị lớn nhất** trong các đường quanh 18 m |
| GPS | Chỉ bỏ qua khi sai số > 35 m. Hướng đi không được dùng cho giới hạn tốc độ |
| Cache | Không có |
| Cảnh báo | Vượt ≥ 4 km/h: bíp mỗi 8 giây (mọi trang), biển nháy đỏ (trang bản đồ) |

## Nguyên nhân cảnh báo sai

1. `TrafficAlert.kt:146` chọn `maxspeed` lớn nhất → lấy giới hạn của đường song song, đường trên cao, đường cắt ngang.
2. Truy vấn lọc `[maxspeed]` → đường xe đang đi không có thẻ thì bị thay bằng giới hạn của đường bên cạnh.
3. Không xét hướng đi → nhầm đường cắt ngang ở ngã tư; bỏ qua `maxspeed:forward/backward`, `oneway`.
4. Bỏ qua `maxspeed:conditional` (giới hạn theo giờ).
5. Overpass lỗi hoặc mất mạng: giá trị cũ **được giữ mãi** (chỉ xoá khi GPS kém quá 90 giây).
6. Cập nhật mỗi 80 m / 5 giây nên trễ khi rẽ.
7. Không có mức tin cậy: mọi giá trị đều được cảnh báo âm thanh như nhau.
8. Phụ thuộc mạng và máy chủ công cộng. Overpass nêu rõ việc dùng máy chủ công cộng làm backend cho ứng dụng là có vấn đề (khoảng 10.000 yêu cầu, 1 GB mỗi ngày).
9. `"50;60"` được hiểu là 50.

Ghi chú: phần camera (nút OSM + điểm tự lưu) có lọc theo hướng và giữ nguyên.
