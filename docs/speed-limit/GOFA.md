# Khảo sát GOFA (đọc trang chính thức ngày 28/12/2026)

| Câu hỏi | Kết quả |
|---|---|
| API giới hạn tốc độ | **Không có API công khai.** API được công bố là "GOFA Places API" (B2B), chỉ có `/v5/Place/AutoComplete`, `/v5/Place/Detail` (và quota, healthz) |
| Bên thứ ba được dùng | Places API: đăng ký tại https://gofa.vn/search-api/register, khoá gửi qua email; khoá chỉ dùng phía máy chủ. Dữ liệu tốc độ: không có chương trình công bố |
| Chi phí, quota | Không công bố giá; quota theo gói được cấp |
| Offline | Không nêu |
| Hướng, làn, vị trí biển | Chỉ có trong nội dung quảng bá, không có API |
| Điều khoản | https://gofa.vn/dieu-khoan-dich-vu-2/ : cấm dịch ngược và tạo tác phẩm phái sinh từ dịch vụ |

Kết luận: **không tích hợp dữ liệu GOFA**. Không gọi API, không thu thập dữ liệu từ ứng dụng.
`GofaSpeedLimitProvider` trong mã chỉ là chỗ cắm, mặc định tắt, không có endpoint.

## Muốn có dữ liệu GOFA
Liên hệ GOFA (Tầng 6, toà nhà Skyline, Văn Quán, Hà Đông, Hà Nội; hotline 0908 665 965) và hỏi:
quyền dùng dữ liệu giới hạn tốc độ trong ứng dụng bên thứ ba; hình thức cung cấp (API hay gói offline);
thông tin hướng, làn, vị trí biển; giá, quota; điều kiện hiển thị nguồn. Khi có văn bản và tài liệu kỹ thuật
thì hiện thực `GofaClient` (khoá nhập trong Cài đặt, không đưa vào mã nguồn).
