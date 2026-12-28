# Báo cáo kiểm thử (0.39)

| Hạng mục 0.39 | Kết quả |
|---|---|
| Unit test JVM | PASS 183/183 |
| Build Debug | PASS |
| Emulator (bản debug, 800x480): các giao diện và trang, dữ liệu OBD giả cho trang OBD / Hành trình | PASS |
| Emulator: dock và nút bản đồ ẩn mặc định, chạm để hiện, tự ẩn, tuỳ chọn luôn hiện dock (bật bằng dữ liệu cài đặt) | PASS |
| Công tắc dock trong màn hình Cài đặt; bản release chạy thử; OBD/TPMS thật; dẫn đường; nhạc đang phát; trên xe | NOT TESTED |

Phần dưới là kết quả của các bản trước, vẫn áp dụng cho các mục không nêu ở trên.

# Báo cáo kiểm thử (0.38)

| Hạng mục 0.38 | Kết quả |
|---|---|
| Unit test JVM (141 cũ + 42 cho giới hạn tốc độ, Goong, âm báo) | PASS 183/183 |
| Build Debug, build Release (R8, chưa ký) | PASS |
| Emulator, dữ liệu OSM thật: biển 60, nháy đỏ và log tiếng kêu khi 75 km/h, offline, ngoài vùng tải, tắt định vị, thống kê, xuất log | PASS |
| Goong với máy chủ giả (thành công, khác OSM, 500, timeout, 403) | PASS (mock) |
| Ký bằng khoá phát hành, chứng chỉ khớp các bản đã phát hành | PASS |
| Goong API thật; nghe âm báo; chạy thử bản release; GOFA; trên xe | NOT TESTED |

Chi tiết: `docs/speed-limit/REPORT.md`.
Quy trình thử trên xe: `docs/speed-limit/FIELD_TEST.md`.
Phần dưới là kết quả của các bản trước, vẫn áp dụng cho các mục không nêu ở trên.

# Báo cáo kiểm thử (0.37)

| Hạng mục 0.37 | Kết quả |
|---|---|
| Unit test JVM | PASS 141/141 |
| Build Debug | PASS |
| Emulator (bản debug, style thử OpenFreeMap): ẩn nút, chạm để hiện, tự ẩn, giữ nút khi mở khoá, vuốt chuyển trang từ trang Bản đồ | PASS |
| Build Release (R8), ký bằng khoá phát hành | PASS, vân tay khớp `853ecf48…06f4` |
| Chạm lần hai để ẩn, hẹn giờ lại khi bấm nút, kéo/zoom bản đồ khi mở khoá, khung dẫn đường, kiểm tra trên xe | NOT TESTED |

Phần dưới là kết quả của các bản trước, vẫn áp dụng cho các mục không nêu ở trên.

# Báo cáo kiểm thử (0.36)

| Hạng mục 0.36 | Kết quả |
|---|---|
| Unit test JVM | PASS 141/141 |
| Build Release (R8), ký bằng khoá phát hành | PASS, vân tay khớp `853ecf48…06f4` |
| Emulator (bản debug, style thử OpenFreeMap cùng cấu trúc OpenMapTiles): bố cục nút, màu ngày/đêm, nút "Về vị trí xe" hiện khi mở khoá | PASS |
| Style MapTiler / Goong thật, khung dẫn đường và cảnh báo camera theo bố cục mới, kiểm tra trên xe | NOT TESTED |

Phần dưới là kết quả của các bản trước, vẫn áp dụng cho các mục không nêu ở trên.

# Báo cáo kiểm thử (0.35)

| Hạng mục 0.35 | Kết quả |
|---|---|
| Unit test JVM | PASS 141/141 |
| Build Release (R8), ký bằng khoá phát hành | PASS, vân tay khớp `853ecf48…06f4` |
| Emulator (bản debug): trang Bản đồ OSM không còn hộp vị trí / nút 2D/3D, trang Nhạc không còn phổ tần, Cài đặt có Góc nhìn bản đồ (3D) và nhóm Âm thanh | PASS |
| Góc nghiêng 3D (cần khoá bản đồ), hai nút lối tắt âm thanh, vòng tua trên xe | NOT TESTED |

Phần dưới là kết quả của các bản trước, vẫn áp dụng cho các mục không nêu ở trên.

# Báo cáo kiểm thử (0.34)

## Bổ sung cho 0.34
| Hạng mục | Kết quả |
|---|---|
| Unit test JVM | PASS 141/141 (thêm: thứ tự hỏi xen vòng tua, lệnh hỏi nhanh) |
| Build Release (R8), ký bằng khoá phát hành | PASS, vân tay khớp `853ecf48…06f4` |
| Emulator: vòng tua chạy qua giá trị trung gian, không crash (bản debug, dữ liệu Torque giả, trước khi đổi số phiên bản) | PASS |
| Hỏi nhanh và lịch hỏi mới trên adapter thật, độ mượt trên xe | NOT TESTED |

Phần dưới là kết quả của 0.33, vẫn áp dụng cho các mục không nêu ở trên.

# Báo cáo kiểm thử (0.33)

Ngày: 2026-12-26. Emulator API 37, màn 2400x1080. Không có phần cứng xe.

## Đã kiểm tra

| Hạng mục | Kết quả | Ghi chú |
|---|---|---|
| Build Debug | PASS | |
| Build Release (R8), ký bằng khoá phát hành | PASS | `release.sh`, vân tay chứng chỉ khớp `853ecf48…06f4`; bản release chưa được chạy thử |
| Unit test JVM | PASS 139/139 | gồm timestamp riêng từng PID, PID hết hạn độc lập, PID không hỗ trợ, cảnh báo với dữ liệu cũ, chuyển trạng thái kết nối, ghép khung nhiều dòng, DTC P/B/C/U, quãng đường, loại tốc độ sai, thời gian lái / trung bình, khôi phục chuyến, Sức khoẻ xe thiếu / quá hạn |
| Emulator: dữ liệu OBD giả qua nguồn Torque | PASS | trang chủ, trang OBD, Sức khoẻ xe hiện đúng; ngừng gửi thì chuyển "Quá hạn" và báo mất OBD |
| Emulator: Trip Computer | PASS | bắt đầu chuyến, tắt hẳn app rồi mở lại vẫn giữ chuyến; chuyển sang GPS giả lập khi không có OBD |
| Emulator: không có adapter | PASS | trạng thái Lỗi, đọc mã lỗi báo chưa liên lạc được ECU, Ngắt OBD |
| Emulator: mở màn hình từ Cài đặt | PASS | Máy tính hành trình |

## Chưa kiểm tra (NOT TESTED)

| Hạng mục |
|---|
| Adapter ELM327 thật (Bluetooth cổ điển và BLE), ECU thật, ngắt / nối lại giữa chừng |
| Lịch hỏi PID mới trên adapter chậm (đặc biệt giao thức K-line) |
| Đọc mã lỗi thật (03 / 07 / 0A, ATDPN) |
| PID 0x78 trên xe thật và đối chiếu tài liệu SAE J1979 |
| Tắt Bluetooth khi đang chạy, mất quyền Bluetooth |
| GPS thật, so quãng đường chuyến với đồng hồ xe |
| Chạy bản release đã ký, cập nhật OTA từ 0.32 |
| Nút Kết thúc / Đặt lại / Xoá lịch sử trên giao diện (chỉ có unit test ở tầng tính toán) |

## Giới hạn đã biết
- Máy tính hành trình chỉ ghi khi tiến trình ứng dụng còn chạy (không có dịch vụ nền); khởi động lại app có thể mất tối đa khoảng 5 giây số liệu cuối.
- Chuyến không tự bắt đầu hay kết thúc.
- "Thời gian trôi qua" gồm cả lúc app tắt (bỏ qua nếu đồng hồ lùi hoặc cách quá 7 ngày).
- Vòng tua và tốc độ ở giao diện chính được giữ tối đa 6 giây; cảnh báo và Trip dùng hạn 3 giây.
- Đọc mã lỗi tạm dừng hỏi thông số trong vài giây; chỉ đọc hộp điều khiển động cơ.
- Cảnh báo đang bật được giữ khi dữ liệu mất tin cậy cho tới khi điều kiện hết hoặc đổi xe.
