# VL23 Launcher

Launcher Android dành cho màn hình đầu máy trên ô tô (thiết kế cho xe bán tải Nissan Navara NP300, màn hình ngang 800x480). Giao diện kiểu đồng hồ xe, hiển thị thông số OBD, bản đồ dẫn đường, nhạc đang phát và thời tiết ngay trên màn hình chính.

- **Phiên bản hiện tại:** [0.39](https://github.com/PhungP/VL23-Launcher/releases/latest)
- **Nhà phát triển:** Phan Kim Phụng
- **Mã nguồn và bản phát hành:** https://github.com/PhungP/VL23-Launcher

## Hình ảnh minh hoạ

Chụp trên máy ảo Android (800×480 dp). Số liệu xe là **dữ liệu minh hoạ**, không phải số đo trên xe.

### Năm giao diện (bản 0.39)

| Giao diện | Trang chủ | Thông số OBD |
|---|---|---|
| **Clock Classic** | ![Clock Classic, trang chủ](docs/screenshots/theme-classic.jpg) | ![Clock Classic, trang OBD](docs/screenshots/theme-classic-obd.jpg) |
| **SU-35** | ![SU-35, trang chủ](docs/screenshots/theme-su35.jpg) | ![SU-35, trang OBD](docs/screenshots/theme-su35-obd.jpg) |
| **Orange** | ![Orange, trang chủ](docs/screenshots/theme-orange.jpg) | ![Orange, trang OBD](docs/screenshots/theme-orange-obd.jpg) |
| **Cyber** | ![Cyber, trang chủ](docs/screenshots/theme-cyber.jpg) | ![Cyber, trang OBD](docs/screenshots/theme-cyber-obd.jpg) |
| **Clock Premium** | ![Clock Premium, trang chủ](docs/screenshots/theme-premium.jpg) | ![Clock Premium, trang OBD](docs/screenshots/theme-premium-obd.jpg) |

Chọn giao diện trong **Cài đặt > Giao diện > Đổi giao diện**:

![Màn hình chọn giao diện](docs/screenshots/theme-picker.jpg)

### Bản đồ, nhạc và cài đặt (ảnh từ bản 0.36 và 0.37)

Ảnh bản đồ dùng dữ liệu thử của [OpenFreeMap](https://openfreemap.org) (© OpenStreetMap contributors); khi dùng khoá MapTiler hoặc Goong, bản đồ có thể khác đôi chút.

| Bản đồ ban ngày (nút được ẩn) | Bản đồ ban đêm (chạm để hiện nút) |
|---|---|
| ![Bản đồ ban ngày](docs/screenshots/map-day.jpg) | ![Bản đồ ban đêm](docs/screenshots/map-night.jpg) |
| **Phát nhạc** | **Cài đặt** |
| ![Phát nhạc](docs/screenshots/music.jpg) | ![Cài đặt](docs/screenshots/settings.jpg) |

## Tính năng

- **Hồ sơ xe:** chọn dòng xe để tự đổi giao diện, ảnh xe, thông số OBD và PID, bảng tỉ số hộp số. Có Nissan Navara 2023 VL, Honda Accord 2015 Thái Lan và hai hồ sơ chung.
- **Trang chủ:** hình xe ở giữa, 2 đến 10 ô thông số OBD (mặc định 6), thanh trên cùng (giờ, thời tiết, hướng đi, nhạc đang phát) và cấp số ước lượng. Chọn được thông số, kiểu hiển thị (số, kim, cung, thanh, số điện tử, đồ thị), cỡ và vị trí từng ô.
- **Giao diện:** năm bộ **Clock Classic**, **SU-35**, **Orange**, **Cyber**, **Clock Premium**; chỉnh cỡ chữ, biểu tượng, hình nền, hình khung, thứ tự trang; hai cỡ màn hình 800×480 và 1280×720.
- **OBD:** nối trực tiếp adapter ELM327 (Bluetooth thường hoặc BLE), hoặc nhận dữ liệu từ Torque Pro. Dữ liệu cũ được hiện là "--" thay vì giữ số cũ.
- **Trang thông số OBD:** lưới các thông số xe trả về, giá trị đỉnh, thanh báo sang số.
- **Máy tính hành trình:** quãng đường, thời gian lái, tốc độ trung bình và lớn nhất, lịch sử chuyến.
- **Sức khoẻ xe và cảnh báo:** trạng thái kết nối, điện áp, nhiệt độ, độ mới của dữ liệu; cảnh báo xe theo dữ liệu đo thật; đọc mã lỗi OBD-II (không xoá mã, không gửi lệnh điều khiển xe).
- **TPMS:** đọc cảm biến áp suất lốp Bluetooth mua ngoài (họ TPMS1_…TPMS4_), cảnh báo khi ngoài ngưỡng.
- **Bản đồ:** MapLibre + MapTiler, MapLibre + Goong, Google Maps hoặc OSM đơn giản. Với MapLibre + MapTiler hoặc Goong: bảng màu ngày / đêm, nghiêng 3D (mặc định), xoay theo hướng xe.
- **Điều khiển bản đồ:** thanh dock và các nút được ẩn để bản đồ phủ hết màn hình. Chạm lên bản đồ để hiện; sau 6 giây không dùng thì tự ẩn. Có tuỳ chọn luôn hiện dock trong Cài đặt > Bản đồ. Mở khoá để kéo bản đồ, bấm **Về vị trí xe** để bám theo xe lại.
- **Dẫn đường:** tìm địa điểm (dán được địa chỉ hoặc liên kết Google Maps), vẽ tuyến, chỉ dẫn rẽ và giọng nói tiếng Việt, tự tính lại đường; cảnh báo giới hạn tốc độ (ghép đúng đoạn đường, dữ liệu OpenStreetMap lưu trong máy, không đủ tin cậy thì không kêu) và camera.
- **Nhạc:** tên bài, ảnh bìa, thông số file, điều khiển trình phát đang chạy; lối tắt tới cài đặt âm thanh của Android.
- **Điện thoại và ứng dụng:** trang gọi điện (danh bạ, cuộc gọi gần đây) và trang danh sách ứng dụng.
- **Hệ thống:** tự khởi động cùng Tbox, nhật ký sự cố, cập nhật trực tuyến từ GitHub Releases.

## Yêu cầu

- Android 9 trở lên (minSdk 28), thiết bị arm64-v8a.
- Kết nối OBD: adapter ELM327 Bluetooth, hoặc dùng Torque Pro làm nguồn dữ liệu.
- Cần mạng cho bản đồ, thời tiết, dẫn đường và cập nhật.

## Cài đặt

1. Tải file `.apk` mới nhất ở mục [Releases](https://github.com/PhungP/VL23-Launcher/releases).
2. Cài vào thiết bị (cho phép cài ứng dụng không rõ nguồn nếu được hỏi).
3. Mở Cài đặt của ứng dụng, đặt VL23 Launcher làm màn hình chính mặc định và cấp các quyền được liệt kê (vị trí, hiện trên ứng dụng khác, đọc nhạc đang phát).

## Lịch sử thay đổi

Tóm tắt theo từng bản; chi tiết từ 0.28 trở đi xem ở [RELEASE_NOTES.md](RELEASE_NOTES.md) và [Releases](https://github.com/PhungP/VL23-Launcher/releases). Một số tính năng nêu ở bản cũ (ví dụ trợ lý AI) đã được bỏ ở bản sau.

### 0.9
- Đổi tên ứng dụng thành VL23 Launcher.
- Cập nhật ứng dụng trực tuyến từ GitHub Releases.
- Thêm mục Giới thiệu: nhà phát triển Phan Kim Phụng và link GitHub.
- Dẫn đường trên bản đồ MapLibre: tìm địa điểm, vẽ tuyến, chỉ dẫn tiếng Việt, đọc bằng giọng nói, tự tính lại đường.

### 0.10
- Thêm hai bộ giao diện Robot và SciFi.
- Chọn hình xe ở trang 1: ảnh Navara, ảnh riêng, khung dây, bóng xe.
- Chọn 6 thông số OBD hiển thị ở trang 1 trong 19 thông số.
- Chọn cách hiển thị cấp số hiện hành ở trang 1.

### 0.11
- Cấp số trang 1 hiện một chữ số to, nghiêng kiểu thể thao; bỏ thanh hiển thị số đi.
- Nút đóng ở trang Cài đặt luôn nổi.
- Thêm biểu tượng cho từng ô thông số OBD ở trang 1.

### 0.12
- Biểu tượng vẽ riêng cho vòng tua, tải động cơ, turbo, nhiệt độ khí nạp và điện áp ắc quy.
- Biểu tượng nằm góc trái ô, số nằm giữa; ô rộng hơn, cỡ số lớn hơn.
- Bỏ vạch ngăn cấp số ở chân trang 1; ảnh xe xuống sát mép dưới màn hình.
- Biểu tượng ứng dụng có thêm kiểu xanh kết hợp trắng theo tông đồng hồ xe.

### 0.13
- Khung và ô trong suốt ở trang 1, Ứng dụng, thông số OBD, nhạc; chỉnh được độ trong suốt (5 mức).
- Thêm lựa chọn hình nền (đen trơn, địa hình, chuyển màu, ảnh riêng) và độ tối ảnh nền.
- Chọn hình khung thông số: vát góc, bo tròn, lục giác, vuông.
- Kéo di chuyển các ô ở trang 1 (6 ô thông số, thanh trên cùng, cấp số), có nút Đặt lại.

### 0.14
- Bỏ hai bộ giao diện Số đen và Số trắng; còn Đồng hồ, Robot, SciFi.
- Cấp số trang 1 chỉ còn hai kiểu: Số thể thao và Ô cấp số.
- Thanh dock ở trang Bản đồ trong suốt, nhìn thấy bản đồ phía sau.
- Hình nền tuỳ chọn không áp dụng cho trang 1 (trang 1 có nền và ảnh xe riêng).
- Viền menu trong Cài đặt mảnh hơn, đúng 1 pixel, sắc nét.

### 0.15
- Thêm **Hồ sơ xe** (Cài đặt > Hồ sơ xe): mỗi dòng xe có giao diện, ảnh xe, thông số OBD, danh sách PID và bảng tỉ số hộp số riêng.
- Hồ sơ có sẵn: Nissan Navara 2023 VL (diesel 2.3L tăng áp kép, 7AT, giao diện Đồng hồ cam và xanh), Honda Accord 2015 Thái Lan (xăng 2.4L hút khí tự nhiên, 5AT, giao diện SciFi), cùng hai hồ sơ chung cho xe xăng và xe dầu.
- Trang 1 và trang OBD chỉ hiện thông số phù hợp với xe: xe hút khí tự nhiên không có boost và EGT; xe xăng có thêm hiệu chỉnh nhiên liệu, nhiệt độ xúc tác, lambda, đánh lửa sớm.
- Thang đồng hồ vòng tua và dải đèn vòng tua đổi theo xe (Navara vùng đỏ từ 4500, Accord từ 6700).
- Cấp số được ước lượng theo bảng tỉ số của từng hồ sơ; lưu ý bảng của Accord là ước tính.
- Thêm ảnh xe Honda Accord cho trang 1.

### 0.16
- Thêm công cụ bản đồ **Google Maps** (Cài đặt > Bản đồ): người dùng nhập khoá API của mình, có lớp giao thông, xoay theo hướng xe, nghiêng 3D và dẫn đường vẽ lên bản đồ Google. Chạy trong WebView nên không cần Google Play Services.
- Hồ sơ xe có nhiều ảnh để chọn ở trang 1: Honda Accord (Đêm khói, Sa mạc, Núi bùn, Studio) và Nissan Navara (Mưa đêm, Sa mạc, Studio).
- Ảnh phong cảnh phủ kín nền trang 1, có lớp tối nhẹ để chữ và ô thông số dễ đọc.

### 0.17
- Trang 1: chọn màu chữ, màu viền các hộp và màu số cấp trong 8 màu (hoặc theo giao diện). Áp dụng cho thanh trên cùng, 6 ô thông số và cấp số.

### 0.18
- Google Maps: hiện thông báo "Đang tải" và nêu rõ lỗi do Google báo (ví dụ khoá sai loại, chưa bật Maps JavaScript API) thay vì để màn hình đen.

### 0.19
- Thêm công cụ bản đồ **MapLibre + Goong** (Cài đặt > Bản đồ > Công cụ bản đồ): vẽ bản đồ bằng style Goong với ba kiểu Đường phố, Sáng, Dẫn đường (ngày/đêm).
- **Tìm địa chỉ bằng Goong Geocoding** với mọi công cụ bản đồ (kể cả MapLibre + MapTiler): nhập "API Key" của Goong, mỗi lần bấm Tìm tốn một lượt gọi, câu đã tìm được nhớ lại (30 câu gần nhất).
- Tuỳ chọn **Chỉ đường bằng Goong** (Goong Direction, chỉ dẫn tiếng Việt của Goong); mặc định tắt, vẫn dùng OSRM để không tốn hạn mức.
- Thông báo rõ khi Goong từ chối khoá hoặc hết hạn mức.

### 0.20
- **Bỏ bản đồ Google Maps** (WebView). Cài đặt đã chọn Google Maps tự chuyển về MapLibre + MapTiler.
- **Trang 1:** chọn số ô (2 đến 10), độ dày viền ô, chiều cao ô, 6 kiểu hiển thị (số, kim, cung, thanh, số điện tử, đồ thị), đổi cỡ từng ô và chọn thông số, kiểu riêng cho từng ô bằng cách chạm ô khi sắp xếp. Thêm hơn 20 thông số OBD, tốc độ và độ cao GPS.
- **Trang OBD:** chọn kiểu hiển thị thông số (thẻ, số, kim, cung, thanh, số điện tử, đồ thị) và số cột; độ dày viền ô dùng chung với trang 1.
- **TPMS:** đọc cảm biến áp suất lốp Bluetooth mua ngoài; gán cảm biến cho bốn bánh, chọn đơn vị bar, psi hoặc kPa, ngưỡng cảnh báo, hiệu chỉnh áp suất; ô lốp trên trang 1 đổi màu khi ngoài ngưỡng.
- **Bản đồ:** nút khoá / mở khoá cảm ứng ngay trên bản đồ (mở khoá thì kéo, zoom hai ngón và dùng nút + / − để zoom, tắt vuốt đổi trang; nút định vị để về xe).
- **Tìm kiếm:** nút Dán nhận địa chỉ, toạ độ hoặc liên kết Google Maps (kể cả liên kết rút gọn maps.app.goo.gl) và dẫn thẳng tới đó khi đã có toạ độ; thêm nút sao chép địa chỉ ở mỗi kết quả.
- **Độ phân giải:** tỉ lệ giao diện chỉnh được (80% đến 140%), cột thông số chia theo bề rộng màn hình, bản đồ MapLibre dùng đúng mật độ điểm ảnh nên chữ trên bản đồ cùng cỡ ở 800×480, 1280×720 và 1920×1080.

### 0.21
- **Trợ lý Gemini** (người dùng tự nhập khoá API trong Cài đặt > Gemini AI): nút Gemini nổi trên mọi trang, kéo được và nhớ vị trí.
  - **Tìm đường bằng lời nói hoặc gõ chữ:** Gemini hiểu câu tự nhiên (ví dụ "cho tôi đường tới sân bay Cát Bi"), đổi thành chuỗi tìm địa chỉ, chạy qua dịch vụ tìm địa chỉ đang dùng (Goong hoặc Nominatim) rồi bạn chọn kết quả để dẫn đường.
  - **Hỏi về xe:** trả lời ngắn bằng tiếng Việt dựa trên số liệu OBD, TPMS và hồ sơ xe hiện tại.
  - **Mã lỗi:** đọc mã lỗi đang lưu trong xe (dịch vụ 03, không xoá mã, chỉ khi nối trực tiếp adapter) rồi nhờ Gemini giải thích ý nghĩa, nguyên nhân, mức độ; cũng gõ tay mã lỗi được.
  - **Chuyến đi:** ghi quãng đường, tốc độ, nhiên liệu ước tính, tăng tốc và phanh gắt, thời gian đứng yên, vòng tua cao; Gemini nhận xét và gợi ý cải thiện. Lưu lại sau khi tắt máy, tự sang chuyến mới nếu OBD im quá 20 phút.
  - Nói bằng micro của đầu xe (ghi âm tối đa 12 giây, gửi cho Gemini nghe); đọc to câu trả lời bằng giọng đọc của máy (tắt được).

### 0.22
- **Gemini:** mô hình mặc định đổi sang `gemini-3.8-flash` (Google đã ngừng `gemini-2.5-flash` từ tháng 11/2026 nên báo "không tìm thấy mô hình"). Nếu một mô hình bị ngừng trong tương lai, app tự hỏi Google danh sách mô hình, chọn Flash mới nhất, thử lại và lưu vào Cài đặt.
- **Trang nhạc:** sửa dòng thời gian bài hát bị cắt khi tên bài dài; khối tên bài, nghệ sĩ, album tự giảm cỡ chữ hoặc bớt dòng để nút điều khiển, thanh tua và thời gian luôn hiện đủ.
- Sửa lỗi biên dịch ở `GoogleLink.kt` (return trong hàm dạng biểu thức).

### 0.23
- **Trang nhạc:** tên bài hát và album dài không còn bị giảm cỡ chữ hay ẩn đi; chữ luôn một dòng, cỡ cố định và tự chạy ngang (marquee) khi dài hơn khung. Nghệ sĩ cũng chạy chữ khi dài. Dòng thời gian bài hát vẫn luôn hiện đủ.
- **README:** sắp lại lịch sử thay đổi theo thứ tự từ phiên bản cũ đến mới.

### 0.24
- **Gemini:** khi Google báo quá tải hoặc lỗi máy chủ tạm thời (503...), app tự chờ rồi thử lại một lần, nếu vẫn lỗi thì thử tối đa hai mô hình Flash khác (chỉ dùng tạm cho câu hỏi đó, không đổi Cài đặt) trước khi báo lỗi.

### 0.25
- **Trợ lý AI nhiều dịch vụ:** ngoài Gemini, thêm các dịch vụ có gói miễn phí tương thích OpenAI: **Groq**, **OpenRouter**, **Mistral**, **Cerebras** và mục **Khác** (nhập địa chỉ API, khoá và mô hình bất kỳ). Người dùng tự nhập khoá từng dịch vụ và đổi được tên mô hình trong Cài đặt > Trợ lý AI.
- Chọn **dịch vụ chính**; khi hết hạn mức, quá tải hoặc quá chậm (quá 25 giây) app tự chuyển sang dịch vụ khác đã nhập khoá (thứ tự Groq, Cerebras, Gemini, OpenRouter, Mistral, Khác) và ghi chú dịch vụ nào đã trả lời. Tắt được.
- **Giọng nói:** ghi âm WAV; Gemini nghe trực tiếp, các dịch vụ khác dùng Whisper của Groq chuyển giọng nói thành chữ (cần khoá Groq).
- **Màn hình:** chỉ còn hai lựa chọn, 800×480 (Navara) và 1280×720 (Honda Accord); đổi hồ sơ xe thì tự chọn theo.
- **Trang 1:** tên bài hát và nghệ sĩ ở khung đang phát chạy chữ khi dài hơn khung.
- Thêm `.gitignore` chuẩn cho Android (không đưa thư mục build, `.idea`, `local.properties`, khoá ký lên Git).

### 0.26
- **HUD Dashboard:** trang mới có ba giao diện đổi bằng nút [1] [2] [3] ở góc trên: **1 SU-35 Combat** (cyan neon, khung góc cắt chéo, vòng ngắm giữa xe), **2 Orange Sport** (cam neon, khung lục giác, RPM và số gear cam phát sáng), **3 Cyberpunk Mechanical** (cyan và kim loại, ốc vít, mạch điện, bánh răng, cụm cơ khí chứa số gear). Xe Honda Accord ở giữa, 5 ô trái, 5 ô phải, RPM trên cùng, số gear dưới cùng; ba theme chỉ khác màu và khung. Đổi theme không làm xe hay các ô nhúc nhích.
- Số liệu thật khi OBD đã nối (vòng tua, tốc độ, tải, nhiệt độ nước và khí nạp, điện áp, tiêu thụ km/l, số gear, áp suất 4 lốp, thời tiết, nhạc đang phát). Chưa nối OBD thì hiện số liệu mẫu cố định (15:18, 4850 vòng/phút, 92 km/h...) kèm dòng "SỐ LIỆU MẪU"; tắt được trong Cài đặt > HUD Dashboard.
- Mã nguồn: `Hud.kt` (bố cục chung), `HudThemeSu35.kt`, `HudThemeOrange.kt`, `HudThemeCyber.kt` (màu và khung từng theme). Bản xem trước HTML/CSS với ba tệp theme riêng nằm ở `docs/hud-preview/`.

### 0.27
- **Ba bộ giao diện HUD** (Cài đặt > Giao diện > Bộ giao diện: SU-35, Orange, Cyber): biến ba màn hình HUD thành ba bộ giao diện cùng phong cách và màu sắc cho mọi trang (nền, khung, màu chọn, thanh dưới). **Trang 1 là màn hình HUD** với số liệu OBD thật, không còn số liệu mẫu (chưa nối OBD thì hiện "--"); vẫn đổi hình xe ở mục Hình xe (thêm ảnh "Drift (HUD)" cho hồ sơ Honda Accord). Ba nút [1] [2] [3] trên trang 1 chuyển nhanh giữa ba bộ HUD. Trang "HUD Dashboard" riêng không còn.
- **AI:** bỏ Mistral và Cerebras; thêm **Cloudflare Workers AI** (cần Account ID và API token, mặc định `@cf/openai/gpt-oss-120b`) và **NVIDIA** (khoá nvapi-, mặc định `meta/llama-3.3-70b-instruct`). Cài đặt đã chọn Mistral hoặc Cerebras tự chuyển về Gemini.
- **OpenRouter:** mô hình miễn phí đổi liên tục nên mặc định dùng bộ định tuyến `openrouter/free`; nếu mô hình đã chọn bị ngừng, app tự hỏi OpenRouter, chọn một mô hình miễn phí đang chạy (giá 0, ngữ cảnh từ 32 nghìn token, ưu tiên mô hình lớn) rồi lưu lại.
- **Trang 1:** thêm biểu tượng chỉ đường hai tông xanh, quay theo hướng xe, bên trái thông tin hướng đi (bố cục mới, bố cục thể thao và các bộ HUD).

### 0.28
- **Bỏ giao diện Robot và SciFi.** Còn bốn bộ giao diện: Đồng hồ, HUD SU-35, HUD Orange, HUD Cyber. Máy đang dùng Robot hoặc SciFi tự về Đồng hồ.
- **Trang 1 của ba bộ HUD gọn hơn:** bỏ thanh dock và thanh điều hướng, màn hình HUD toàn màn hình (vuốt ngang để sang trang khác). Tắt bớt được từng ô (giờ và thời tiết, nhạc, tốc độ, tải, nhiệt độ nước, nhiệt độ khí nạp, điện áp, tiêu thụ, áp suất lốp) ở Cài đặt > Hiển thị > HUD; các ô còn lại tự dàn đều và to hơn. Bốn ô áp suất lốp chỉ hiện khi bật TPMS. Ba nút [1] [2] [3] chuyển nhanh bộ HUD giờ là tuỳ chọn (tắt mặc định). Dòng hướng đi với mũi tên chỉ đường nằm dưới cùng cột trái.
- **Trang Cài đặt chia theo chủ đề:** mở vào là danh sách (Giao diện, Hiển thị, Xe và OBD, Bản đồ, Trợ lý AI, Hệ thống, Về ứng dụng); bấm một mục mới hiện phần cài đặt tương ứng, phím Back hoặc nút "‹ Cài đặt" quay về danh sách.
- **Nút AI nổi:** thêm công tắc bật tắt và chọn các trang hiển thị nút (Cài đặt > Trợ lý AI > Nút AI nổi); mặc định chỉ hiện ở trang 1. Trên trang 1 của bộ HUD nút nằm sát đáy vì không có dock.

### 0.29
- Cập nhật trực tuyến an toàn hơn: kiểm tra file APK (đúng gói, bản mới hơn, cùng chữ ký, đủ dung lượng) trước khi mở trình cài đặt.

### 0.30
- Đánh dấu độ tin cậy của từng thông số (trực tiếp, GPS, ước tính, quá hạn...); dữ liệu cũ không còn hiện như dữ liệu mới.
- Thêm trung tâm cảnh báo xe, chế độ lái / đỗ (mặc định tắt) và chẩn đoán OBD.
- Quản lý hồ sơ xe: tạo, sửa, nhân bản, nhập, xuất, sao lưu.

### 0.31
- Tên bài hát, nghệ sĩ, album dài chạy chữ ở trang 1.
- Thêm lại công cụ bản đồ Google Maps (người dùng nhập khoá API).

### 0.32
- Sửa lỗi nối lại Bluetooth OBD; giảm tải để hạn chế đơ máy; thêm Nhật ký sự cố.
- **Bỏ trợ lý AI.**
- Thêm nút tắt / bật tiếng chỉ đường; bản đồ ban ngày rõ đường hơn.

### 0.33
- Mỗi thông số OBD có thời điểm dữ liệu riêng; trạng thái kết nối rõ ràng hơn.
- Thêm Máy tính hành trình và Sức khoẻ xe (đọc mã lỗi, không xoá).

### 0.34
- Hỏi vòng tua dày hơn và nhanh hơn để phản hồi nhạy.

### 0.35
- Vòng tua hiển thị mượt như bản 0.31.
- Bản đồ gọn hơn: bỏ hộp vị trí, chọn 2D / 3D trong Cài đặt (mặc định 3D).
- Trang Nhạc bỏ hiệu ứng phổ tần; thêm lối tắt cài đặt âm thanh.

### 0.36
- Nút tìm đường, tiếng và + / − chuyển sang trái, gần người lái.
- Màu bản đồ ngày / đêm mới (MapTiler, Goong).
- Mở khoá bản đồ có nút **Về vị trí xe**.

### 0.37
- Trang Bản đồ thoáng hơn: tìm đường, + / − và khoá được ẩn, chạm lên bản đồ để hiện.

### 0.38
- **Giới hạn tốc độ làm lại:** ghép vị trí vào đúng đoạn đường và chiều xe đang đi; bỏ cách lấy giá trị lớn nhất quanh vị trí (nguyên nhân chính gây cảnh báo sai).
- **Chạy offline:** dữ liệu đường OpenStreetMap được tải theo ô khi có mạng và lưu trong máy; có nút "Tải quanh đây" trong Cài đặt > Bản đồ.
- **Chỉ cảnh báo khi đủ tin cậy:** biển đỏ khi tin cậy cao, số xám có "?" khi vừa hoặc thấp; chỉ mức vừa và cao mới kêu; chưa có dữ liệu hiện "?".
- Nhiều đường chưa có giới hạn trong OpenStreetMap, nhất là ngõ và phố nhỏ: khi đó app hiện "?" thay vì đoán.
- **Goong (tuỳ chọn, mặc định tắt):** bổ sung khi OpenStreetMap thiếu, có ngân sách lượt gọi. Chưa thử với khoá thật.
- GOFA chưa công bố API giới hạn tốc độ nên chưa tích hợp.
- Kiểm tra: 183 unit test đạt; trên emulator đã xem ghép đường, vượt 60 km/h, chạy khi tắt mạng và Goong với máy chủ giả. **Chưa xác nhận trên xe.**

### 0.39
- **Giao diện mới:** SU-35, Orange và Cyber được thiết kế lại, thêm Clock Premium; các trang Bản đồ, Nhạc, OBD, Ứng dụng, Gọi, Cài đặt đổi theo phong cách và màu của giao diện. Clock Classic giữ bố cục cũ.
- **Chọn giao diện:** màn hình chọn có 5 thẻ xem trước trong Cài đặt.
- **Honda Accord 2015 (Thái Lan):** động cơ 2.4L, hộp số 5AT, đồng hồ vòng tua 0–8 với vạch đỏ 6800, không có tăng áp; màn hình chính có TPMS Bluetooth. Tỷ số truyền là số tham khảo, chưa đối chiếu tài liệu chính hãng.
- **Trang Bản đồ thoáng hơn:** thanh dock và mọi nút (kể cả tiếng chỉ đường, sáng/tối, ứng dụng bản đồ) ẩn đi, chạm lên bản đồ để hiện. Muốn dock luôn hiện thì bật trong Cài đặt > Bản đồ.
- **Sửa lỗi:** icon trên dock ở trang Bản đồ bị chìm khi nền bản đồ sáng.
- Kiểm tra: unit test đạt; giao diện đã xem trên emulator bằng dữ liệu giả hoặc không có dữ liệu. **Chưa xác nhận trên xe.**

## Cập nhật

Vào **Cài đặt > Cập nhật ứng dụng**. Ứng dụng so sánh phiên bản đang cài với bản mới nhất trên GitHub Releases, tải file `.apk` đính kèm và gọi trình cài đặt của Android.

Quy tắc phát hành:
- Tạo Release có tag lớn hơn bản đang cài (ví dụ `v0.38`) và đính kèm một file `.apk`.
- Mọi bản phải ký **cùng một khóa**, nếu không Android sẽ không cho cài đè.

## Dẫn đường và bản đồ

- Bản đồ vector dùng MapLibre với tile của MapTiler Cloud (dữ liệu OpenStreetMap). Nhập khóa API MapTiler miễn phí trong **Cài đặt > Bản đồ**, hoặc khai báo `MAPTILER_KEY` trong `gradle.properties` khi build. Không có khóa thì app dùng bản đồ OSM đơn giản và không có dẫn đường. Công cụ Google Maps cần khóa Maps JavaScript API của bạn.
- Dẫn đường dùng Nominatim (tìm địa điểm) và máy chủ OSRM demo công cộng (tính đường). Cả hai chỉ phù hợp dùng cá nhân với lưu lượng nhỏ.
- Giọng nói dùng bộ đọc tiếng Việt có sẵn của máy; cần cài dữ liệu giọng tiếng Việt cho Text-to-speech.

## Goong

Tạo khoá tại account.goong.io/keys; Goong có hai loại khoá riêng:
- **Maptiles Key:** chỉ dùng khi chọn công cụ bản đồ **MapLibre + Goong** (ô "Khoá Maptiles Goong"), để vẽ bản đồ.
- **API Key:** ô "Khoá API Goong" trong Cài đặt > Bản đồ, dùng được với mọi công cụ bản đồ. Có khoá này thì tìm địa chỉ bằng Goong Geocoding. Bật thêm "Chỉ đường bằng Goong" nếu muốn tính đường bằng Goong Direction; tắt thì tính đường bằng OSRM như cũ.

Khoá chỉ lưu trên máy, không đưa vào mã nguồn. Để đỡ tốn hạn mức: chỉ tìm khi bấm nút Tìm, câu đã tìm được nhớ lại, và chỉ đường mặc định không dùng Goong. Nếu bật chỉ đường bằng Goong, app tính lại đường tối đa mỗi 10 giây khi đi lệch, mỗi lần là một lượt gọi.

## Thêm hồ sơ xe mới

Mở `app/src/main/java/vn/navara/launcher/Vehicles.kt`, thêm một `VehicleProfile` (hãng, model, năm, động cơ, hộp số, tỉ số truyền, cầu cuối, chu vi lốp, bộ giao diện, 6 thông số trang 1, thông số ẩn hoặc thêm ở trang OBD, PID bỏ qua, thang vòng tua) rồi đưa vào danh sách `all`. Ảnh xe đặt trong `res/drawable-nodpi/`.

## Phát triển

Mở bằng Android Studio và chạy cấu hình `app`. Không cần khóa MapTiler để build.

Để phát hành: tăng `versionCode` và `versionName` trong `app/build.gradle.kts`, build APK đã ký, rồi tạo Release trên GitHub với tag tương ứng.

## Ghi nguồn

- Dữ liệu bản đồ: © OpenStreetMap contributors; tile © MapTiler.
- Bản đồ vector: MapLibre Native.
- Thời tiết, tìm địa điểm và định tuyến dùng các dịch vụ công cộng; xem điều khoản của từng dịch vụ.

## Tác giả

Phan Kim Phụng

Bản quyền © 2026 Phan Kim Phụng. Bảo lưu mọi quyền (xem [LICENSE](LICENSE)). GitHub: https://github.com/PhungP
