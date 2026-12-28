# Tích hợp Goong Speed Limit API

**Trạng thái: đã viết mã, chỉ thử với máy chủ giả. CHƯA gọi API thật – chờ khoá có quyền dùng Speed Limit.** Mặc định tắt.

## Xác minh tài liệu (đọc ngày 28/12/2026)
Nguồn: [trang Speed Limit API](https://help.goong.io/kb/rest-api/speed-limit/speed-limit-canh-bao-gioi-han-toc-do/), [bảng giá](https://goong.io/bang-gia/),
[điều khoản](https://goong.io/dieu-khoan/), [đăng ký và tạo khoá](https://help.goong.io/kb/gioi-thieu-tong-quan/dang-ky-va-tao-key/dang-ky-tai-khoan-va-tao-key/).
Địa chỉ `document.goong.io` trong đề bài không phân giải được (DNS). Trang `docs.goong.io/rest/speed-limit/` chưa đọc.

| Mục | Tài liệu ghi |
|---|---|
| Endpoint | `GET https://speedlimit.goong.io/api/v1/speedlimit` |
| Tham số | `lat`, `lon`, `api_key` bắt buộc; `bearing` tuỳ chọn |
| Phản hồi (có bearing) | `name, bearing, latitude, longitude, id_sy, max_speed, distance` |
| Phản hồi (không bearing) | thêm `re_speed` (chiều ngược lại) |
| Mã lỗi riêng | Không nêu (khoá bị giới hạn nguồn gọi trả 403) |
| Quyền dùng | "Liên hệ" Goong để được hỗ trợ; không rõ khoá mới có bật sẵn không |
| Miễn phí | Trang giá ghi tặng 2.000.000đ và 30.000 lượt/tháng; không nói áp dụng cho Speed Limit |
| Lượt mỗi giây / phút | Gói miễn phí: bảng ghi 5/giây, biểu ngữ ghi 180/phút (hai số khác nhau) |
| Lượt mỗi ngày | Không nêu |
| Giá Speed Limit | 91.175đ (3,50 USD) / 1.000 lượt dưới 100.000 lượt/tháng; 82.058đ đến 200.000; 72.940đ đến 500.000 |
| Lưu cache, dùng offline, ghi nguồn | Không tìm thấy |
| Dùng cá nhân trong app riêng | Không tìm thấy điều khoản API; trang điều khoản viết cho phần mềm dẫn đường GOONG MAPS |

Trường `distance` được ghi là km nhưng số trong ví dụ khớp với mét, nên mã không dùng trường này mà tự đo từ `latitude/longitude`.

**Cần hỏi Goong trước khi dùng thật:** bật Speed Limit cho tài khoản; lượt miễn phí có áp dụng không; được giữ kết quả bao lâu.

## Cách hoạt động
- `GoongSpeedLimitProvider` cài đặt `SpeedLimitProvider`; OSM vẫn là nền.
- Tự gọi chỉ khi: OSM không có giới hạn (hoặc có điều kiện không đánh giá được, hoặc quá 180 ngày) **và** đã chắc đang ở đường nào
  (cùng đường 3 lần liền, không có đường tranh chấp, GPS ≤ 25 m, cách đường ≤ 20 m, chạy trên 3 m/s).
  Khi OSM kém tin cậy do GPS hay do nhiều đường sát nhau thì **không** gọi: Goong nhận cùng toạ độ đó nên không gỡ được sự mơ hồ.
- "Hỏi lại đường này" trong Cài đặt: người dùng yêu cầu làm mới (vẫn tính vào ngân sách).
- Chỉ nhận câu trả lời nếu `max_speed` trong 5–150, điểm trả về cách đường đang đi ≤ 20 m và hướng lệch ≤ 45°.
- Chỉ có Goong: tối đa MEDIUM. Goong khác OSM: ghi xung đột, LOW, không cảnh báo; chọn số hiển thị theo "ưu tiên nguồn".
- Cache trong RAM theo đường + chiều: 24 giờ (kết quả bỏ đi: 1 giờ), hỏi lại khi đã đi xa điểm hỏi hơn 500 m. Không lưu xuống máy.
- Một request tại một thời điểm, cách nhau ít nhất 3 giây; timeout 5 giây; lỗi mạng/5xx thử lại một lần sau 30 giây;
  401/403 ngừng đến khi đổi khoá hoặc bấm hỏi lại; 429 nghỉ 1 giờ.
- Ngân sách ngày (mặc định 100) và tháng (1.000), đếm cả request lỗi, còn sau khi khởi động lại; báo khi đạt 80%.
  Đây là giới hạn của app, không thay cho cách Goong tính lượt và tính phí. Xoá dữ liệu app thì bộ đếm về 0.

## Chi phí dự kiến
Chưa đo số lượt thật. Trần theo ngân sách mặc định: 100 lượt/ngày ≈ 9.100đ, 1.000 lượt/tháng ≈ 91.000đ, nếu không có lượt miễn phí.

## Khoá API và riêng tư
Khoá do người dùng nhập (dùng chung ô "Khoá API Goong"), lưu trong SharedPreferences riêng của app, không nằm trong mã nguồn, không ghi log.
Khoá đi trong URL qua HTTPS vì API yêu cầu. `android:allowBackup` chưa tắt nên bản sao lưu của Android có thể chứa khoá; chưa mã hoá riêng.
Nên hạn chế khoá trên trang tài khoản Goong. Khi bật, toạ độ và hướng xe được gửi tới Goong.

## So sánh nguồn
Bật "Hiện thông tin ghép đường" thì nhật ký ghi: thời gian, toạ độ, đường, chiều, giá trị OSM, giá trị Goong, giá trị hiển thị, độ tin cậy, lý do.
Giá trị Goong vì vậy được lưu trong tệp nhật ký thử nghiệm; hỏi Goong về quyền lưu trước khi giữ lâu.

## Đã thử (máy chủ giả, không phải Goong)
Unit test: phản hồi theo mẫu tài liệu, thiếu dữ liệu, sai đường, sai chiều, xung đột, timeout, 403/429/500, cache, ngân sách.
Emulator (bản debug): đường OSM thiếu giới hạn nhận "80?" nguồn Goong; bấm hỏi lại trên đường có 60 → "80?" LOW, không kêu;
500 và timeout thử lại đúng một lần; sau 403 không gọi nữa; mất mạng báo lỗi, app không treo.

Máy chủ giả: bản **debug** đọc `files/goong-test-url.txt` (ví dụ `http://10.0.2.2:8765/`). Bản release không có đường này.
