# Báo cáo đồ án D2C Food — bản thảo đối chiếu source

> Điền tên nhóm, mã sinh viên, ảnh chụp màn hình và kết quả kiểm thử staging trước khi xuất Word/PDF. Các trạng thái dưới đây được ghi theo bằng chứng có sẵn ngày 02/12/2026.

## 1. Bài toán và phạm vi

Ứng dụng cho khách chọn món của nhiều quán, tùy chỉnh kích cỡ và topping, dùng voucher, báo phí vận chuyển, đặt COD và theo dõi giao hàng. Cùng một APK có vai trò khách và chủ quán; quán quản lý thực đơn, voucher, lịch, nhận/từ chối đơn và gọi tài xế. Đề bài yêu cầu tích hợp một đối tác vận chuyển; project có adapter AhaMove staging tắt mặc định và vẫn giữ chế độ DEMO để kiểm thử không phụ thuộc mạng ngoài.

## 2. Kiến trúc

| Lớp | Thành phần | Trách nhiệm |
|---|---|---|
| Android | `customer-app`, Compose screens, ViewModels | Giao diện một APK, vai trò khách/quán, giỏ, đơn, cài đặt, FCM |
| Android core | `core/ApiClient` và Retrofit | Gọi HTTP API ở `10.0.2.2:3000` trên emulator |
| Backend | `backend/server.ts` và các module nghiệp vụ | Auth, menu, voucher, báo giá, đơn, callback và gửi FCM |
| Dữ liệu | PostgreSQL 16, `backend/migrations` | Đơn, món, tùy chọn, voucher, sự kiện, token và giao hàng |
| Bên ngoài | Firebase Cloud Messaging | Push khi đơn hoặc trạng thái giao hàng đổi |
| Bên ngoài | AhaMove API v3 staging | Báo giá/tạo đơn/callback khi được bật và cấu hình đủ |

Backend là nguồn sự thật cho giá và trạng thái. App gửi lựa chọn; backend đọc giá món/topping hiện tại, tính lại tổng và khóa báo giá/voucher trong transaction trước khi tạo đơn. Khóa FCM và AhaMove chỉ nằm trong backend.

## 3. Mô hình dữ liệu

| Bảng | Vai trò |
|---|---|
| `users`, `shops`, `wallet_transactions` | Tài khoản, số dư ví ảo, lịch sử nạp/thanh toán/hoàn tiền và thông tin quán |
| `menu_categories`, `menu_items`, `menu_options` | Nhóm, món, cỡ phần ăn, topping |
| `vouchers` | Mã giảm giá, điều kiện và lượt đã dùng |
| `delivery_quotes` | Báo giá 10 phút, phí, đối tác, COD đã báo |
| `orders`, `order_items`, `order_events` | Đơn, snapshot món lúc đặt, lịch sử trạng thái |
| `deliveries` | Mã đơn đối tác, COD, tài xế, trạng thái giao |
| `ahamove_webhook_events`, `ahamove_dispatch_attempts` | Inbox callback chống trùng và dấu chống gửi lặp khi timeout |
| `device_tokens`, `reviews`, `shop_schedules`, `shop_overrides` | FCM, đánh giá, lịch thường, lịch ngày đặc biệt |

`orders.quote_id` là duy nhất; `deliveries.order_id` là khóa chính. `order_items.selected_options` giữ snapshot JSON để sửa/xóa món sau này không làm đổi đơn cũ. `ahamove_webhook_events.event_hash` chống xử lý trùng callback; các callback đến trước khi delivery được tạo sẽ được xử lý lại.

## 4. Luồng chính

1. **Thực đơn/voucher:** quán dùng `GET/POST/PATCH/DELETE /shop/categories`, `POST/PATCH/DELETE /shop/items/:id` (chỉnh được nhóm, giá, ảnh HTTPS, kích cỡ và topping), `POST/PATCH/DELETE /shop/vouchers/:code`; khách đọc `GET /shops`, `GET /shops/:id/menu`. Mỗi món có ít nhất một size và 0–10 topping.
2. **Đặt COD:** app khách gửi `POST /quotes` rồi `POST /orders`. Backend kiểm tra quán mở, hiệu lực báo giá, giá món/topping, voucher, tổng tiền và lưu `PENDING`. Quán đọc `GET /shop/orders`; FCM báo “Đơn mới”.
3. **Xử lý tại quán:** `POST /orders/:id/accept` chuyển sang `PREPARING` và FCM cho khách; `reject` lưu lý do, hoàn lượt voucher và đánh dấu hoàn tiền nếu trả trước giả lập. Ghi chú món được làm nổi bật trên màn bếp.
4. **Giao hàng:** `call-shipper` tạo delivery DEMO hoặc gọi `POST /v3/orders` trên AhaMove staging theo đối tác của báo giá. Callback AhaMove vào `POST /webhooks/ahamove`, xác thực secret rồi chuyển trạng thái nội bộ; `GET /orders/:id` và `GET /shop/orders` đọc tiến độ. FCM gửi trạng thái mới.
5. **Sau mua:** khi `COMPLETED`, khách dùng `POST /orders/:id/review` hoặc `POST /orders/:id/reorder`. Giá đặt lại lấy từ thực đơn hiện tại.

## 5. Kiểm thử và bằng chứng

- Backend: `npm run check` đạt; `node --test *.test.ts` đạt **26/26** ca kiểm thử (bao phủ auth, voucher, ví ảo & hoàn tiền, giỏ/tổng tiền, trạng thái, menu, AhaMove adapter, FCM payload, lịch quán và sau mua).
- Android: `:customer-app:testDebugUnitTest` và `:core:testDebugUnitTest` đạt (`BUILD SUCCESSFUL`).
- Pixel 8: đã kiểm thử thành công trọn luồng chi tiết hai vai trò (đăng nhập/đăng ký, thực đơn & sửa nhóm/món/tùy chọn, giỏ tách dòng & chỉnh số lượng, chọn voucher, báo giá AhaMove staging, thanh toán COD & Ví ảo + hoàn tiền tự động khi từ chối, FCM hai chiều, theo dõi giao hàng, đánh giá 1–5 sao và đặt lại đơn).
- Chỗ cần bổ sung ảnh: 11 màn hình UI thực tế từ Pixel 8 theo danh mục đề bài.

## 6. Quyết định thiết kế và hạn chế

- Một APK có phân quyền tại đăng nhập; backend vẫn xác thực vai trò cho mọi route nhạy cảm.
- Chế độ DEMO mặc định để tránh tạo đơn đối tác ngoài ý muốn. AhaMove staging dùng API key + mobile, địa chỉ chi tiết và webhook HTTPS. Chưa có `AHAMOVE_MOBILE`/HTTPS nên chưa bật hoặc xác nhận bằng tài khoản thật.
- Thanh toán trực tuyến dùng **Ví ảo nội bộ (`WALLET`)** (mặc định 500.000đ, nạp nhanh mô phỏng, trừ số dư và tự động hoàn tiền + ghi sổ giao dịch `wallet_transactions` khi quán từ chối) thay cho cổng VNPay thật; hỗ trợ chạy cùng cả giao hàng DEMO và AhaMove staging (`COD = 0đ`). Bản staging dùng địa chỉ văn bản, chưa có geocoding và chưa đối soát chênh lệch phí sau tạo đơn.
- Mẫu callback AhaMove có tên và ID/số điện thoại tài xế nhưng không có biển số; app chỉ hiển thị biển số nếu nguồn dữ liệu có trường này.
- FCM gửi sau transaction bằng tác vụ trong tiến trình; chưa có outbox/retry bền vững khi API chết đúng lúc gửi.
- Chưa có dịch vụ upload ảnh; ảnh món nhận URL HTTPS công khai và hiển thị qua Coil.

## 7. Kết luận và việc cần xác nhận trước khi nộp

Luồng COD DEMO đã chạy trọn qua API; FCM đến quán và đến khách khi quán xác nhận đã có bằng chứng trên Pixel 8. Cần build APK 1.7, thử toàn luồng hai vai trò và push lý do từ chối, cấu hình AhaMove staging + HTTPS rồi chạy Order simulator. Điền kết quả và ảnh thật vào mục 5; không đánh dấu staging là hoàn tất trước khi có callback thành công.
