# Kế hoạch đồ án: Nền tảng đặt món & điều phối giao hàng tự động (D2C F&B)

Môn: Phát triển ứng dụng di động, HK1/2026-2027
Phạm vi: **chỉ Android (Kotlin)**, chỉ phục vụ đồ án, không có người dùng thật.

---

## 1. Mục tiêu và phạm vi

**Mục tiêu:** quán ăn nhận đơn trực tiếp từ khách, tự động báo giá và gọi shipper (AhaMove/Lalamove) mà chủ quán không phải nhập đơn thủ công.

**Thành công khi:** quay đủ video demo cho từng chức năng trong đề, chạy trọn luồng từ đặt đơn đến giao thành công, nộp đủ 5 mục.

**Phạm vi:** làm đủ mọi mục trong đề (người chấm sẽ đối chiếu từng mục). Thứ tự làm ưu tiên luồng chính trước; đánh giá, đặt lại đơn, lịch mở/đóng cửa làm sau cùng.

**Ngoài phạm vi:** iOS, cổng thanh toán thật, người dùng thật, đăng nhập OTP, bản đồ theo dõi tài xế thời gian thực.

## 2. Nguyên tắc làm việc

- **Đơn giản trước:** không thêm tầng, thư viện hay tính năng ngoài đề.
- **Một cách duy nhất:** mỗi việc chỉ có một đường đi đúng, không có phương án dự phòng song song.
- **Lỗi thì ném lỗi:** điều kiện không thỏa (voucher hết hạn, báo giá hết hạn, chuyển trạng thái sai) thì báo lỗi rõ ràng, không đoán và không nuốt lỗi.
- **Mỗi hàm một việc.**
- **Debug theo bằng chứng:** đặt giả thuyết, thêm log tối thiểu để chứng minh, chỉ sửa khi bằng chứng khẳng định, sửa đúng nguyên nhân gốc với thay đổi nhỏ nhất.

## 3. Rủi ro cần kiểm chứng ngay (Tuần 0)

| # | Giả thuyết | Cách kiểm chứng | Nếu sai |
|---|---|---|---|
| 1 | Có sandbox/API AhaMove hoặc Lalamove đủ: báo giá theo km, tạo đơn, thu hộ COD, webhook trạng thái, thông tin tài xế | Đăng ký tài khoản đối tác, đọc tài liệu, gọi thử báo giá | Làm dịch vụ giả lập theo đúng cấu trúc API tài liệu của đối tác, ghi rõ trong báo cáo |
| 2 | FCM đánh thức app quán ổn định khi app ở nền/khóa màn hình | Gửi push thử lên thiết bị/emulator có Google Play | Chỉnh channel, ưu tiên cao, full-screen intent theo log |
| 3 | Webhook từ đối tác tới được backend | Dùng tunnel (ngrok) và gọi thử | Dùng giả lập gọi webhook nội bộ |

Quyết định "sandbox thật hay giả lập" chỉ chốt sau khi có kết quả #1. Chọn **một** đối tác và **một** đường đi.

## 4. Tech stack

**Android (1 app + 1 module dùng chung):**
- `customer-app`: một APK có màn hình chọn vai trò trước đăng nhập/đăng ký; sau xác thực mở giao diện khách hoặc chủ quán.
- `core`: model, API client, tiện ích dùng chung.
- Kotlin, Jetpack Compose, MVVM (ViewModel + StateFlow), Retrofit + kotlinx.serialization, Coil cho ảnh, DataStore để lưu giỏ hàng, Firebase Cloud Messaging.

**Backend:** Node.js + TypeScript + PostgreSQL, một monolith, REST + JWT. Chạy máy cá nhân hoặc gói miễn phí; webhook nhận qua tunnel khi demo.

**Tiền:** lưu số nguyên VND, không dùng số thực.

## 5. Mô hình dữ liệu (rút gọn)

| Bảng | Trường chính |
|---|---|
| users | id, phone, password_hash, role (CUSTOMER/MERCHANT), name |
| shops | id, owner_id, name, address, lat, lng, manual_status (NONE/BUSY/CLOSED), busy_until |
| shop_schedules | shop_id, weekday, open_time, close_time |
| shop_overrides | shop_id, date, is_open, open_time, close_time (lịch mở/đóng tùy chỉnh) |
| menu_categories | id, shop_id, name, sort_order |
| menu_items | id, category_id, name, price, image_url, description |
| option_groups | id, item_id, name, type (SINGLE/MULTI), required, max_select |
| options | id, group_id, name, extra_price |
| vouchers | id, shop_id, code, type (PERCENT/FIXED), value, min_order, starts_at, expires_at, max_uses, used_count |
| orders | id, customer_id, shop_id, status, payment_method (COD/PREPAID), paid, subtotal, discount, shipping_fee, total, voucher_id, address, lat, lng, note, reject_reason, created_at |
| order_items | id, order_id, item_id, item_name, unit_price, quantity, note |
| order_item_options | order_item_id, option_id, option_name, extra_price |
| deliveries | id, order_id, partner, partner_order_id, quote_id, driver_name, driver_phone, plate, status |
| order_events | id, order_id, status, at (nhật ký chuyển trạng thái) |
| reviews | id, order_id (duy nhất), rating 1-5, comment |
| device_tokens | user_id, token, app (CUSTOMER/MERCHANT) |

Đơn hàng lưu **bản chụp** tên và giá tại thời điểm đặt (order_items, order_item_options) để đổi menu sau này không làm sai đơn cũ.

## 6. Các luồng chi tiết

### 6.1 Thực đơn (quán)
1. Quán tạo **nhóm** (Món chính, Món thêm, Thức uống...).
2. Trong nhóm, tạo **món** (tên, giá, ảnh, mô tả).
3. Mỗi món gắn các **nhóm tùy chọn**:
   - `SINGLE` + `required = true`: chọn đúng một (Tô thường / Tô lớn / Trẻ em), mỗi lựa chọn có phụ thu.
   - `MULTI` + `required = false`: chọn nhiều tùy ý (thêm chả, thêm giò, mắm tôm riêng), có `max_select`.
4. Sửa/xóa món: không ảnh hưởng đơn cũ nhờ bản chụp.

### 6.2 Voucher (quán)
- Tạo: mã, loại PERCENT hoặc FIXED, giá trị, đơn tối thiểu, hạn sử dụng, số lượng tối đa.
- **Kiểm tra khi áp dụng (một hàm `validateVoucher`, lỗi rõ cho từng điều kiện):**
  1. Mã tồn tại và thuộc quán này.
  2. Đang trong khoảng `starts_at` đến `expires_at`.
  3. `subtotal >= min_order`.
  4. `used_count < max_uses`.
- **Tính giảm giá:** PERCENT thì `floor(subtotal × value / 100)`; FIXED thì `min(value, subtotal)`. Chỉ tính trên tiền món, **không trừ vào phí ship**.
- Tăng `used_count` **trong cùng transaction** với việc tạo đơn, để tránh vượt số lượng khi đặt đồng thời. Quán từ chối đơn thì hoàn lại lượt dùng.

### 6.3 Giỏ hàng (khách)
- Mỗi dòng giỏ được nhận diện bởi khóa: `itemId + danh sách optionId đã sắp xếp + ghi chú`.
- Cùng khóa thì cộng dồn số lượng; khác khóa thì **tách dòng riêng** (ví dụ 1 tô "không hành" và 1 tô "nhiều hành" là 2 dòng).
- Kiểm tra khi thêm: đủ lựa chọn bắt buộc, không vượt `max_select`.
- Giỏ lưu cục bộ bằng DataStore, thoát app không mất giỏ. Giỏ chỉ thuộc **một quán**; thêm món quán khác thì báo lỗi và hỏi xóa giỏ cũ.

### 6.4 Báo giá vận chuyển và tính tiền (khách)
1. Khách nhập địa chỉ nhận.
2. App gọi backend `POST /quotes` với quán + địa chỉ.
3. Backend gọi đối tác để lấy **phí ship theo km thực tế**, lưu `quote_id` và thời hạn hiệu lực, trả phí ship về app.
4. App hiển thị rõ phí ship **trước khi** khách bấm đặt.
5. Công thức duy nhất:

```
tiền_món   = Σ số_lượng × (giá_món + Σ phụ_thu_tùy_chọn)
giảm_giá   = theo 6.2 (chỉ trên tiền_món)
tổng       = tiền_món − giảm_giá + phí_ship
```

6. Khi đặt đơn, **backend tính lại toàn bộ** (không tin số tiền từ app) và kiểm tra `quote_id` còn hạn. Hết hạn thì báo lỗi để app báo giá lại.

### 6.5 Đặt đơn
1. App gửi `POST /orders`: dòng giỏ, địa chỉ, `quote_id`, mã voucher (nếu có), phương thức thanh toán, ghi chú.
2. Backend kiểm tra: quán đang **mở cửa** (xem 6.8), món và tùy chọn còn tồn tại, voucher hợp lệ, quote còn hạn.
3. Tạo đơn trạng thái `PENDING`, ghi `order_events`, gửi push "có đơn mới" cho quán.
4. COD: số tiền thu hộ = `tổng`. Thanh toán trước (mô phỏng): `paid = true`, thu hộ = 0.

### 6.6 Xử lý đơn tại quán
1. **Có đơn mới:** thiết bị quán rung chuông (kênh thông báo âm báo + full-screen intent). Chuông **lặp lại đến khi quán xác nhận hoặc từ chối**.
2. **Xác nhận nhận đơn:** `PENDING` chuyển `PREPARING`, khách nhận push "Quán đang chuẩn bị món".
3. **Màn hình bếp:** hiển thị món, tùy chọn, số lượng và **ghi chú đặc biệt nổi bật** (nền màu, chữ lớn, chữ in đậm cho "Không cay", "Dị ứng...").
4. **Từ chối đơn** (hết nguyên liệu...): quán nhập lý do, `PENDING/PREPARING` chuyển `REJECTED`. Khách nhận push kèm lý do. Nếu `paid = true` thì thực hiện thao tác hoàn tiền (đánh dấu `refunded`, hiển thị cho khách). Hoàn lại lượt voucher.

### 6.7 Điều phối vận chuyển
1. Bếp đóng gói xong, quán bấm **"Gọi Shipper"** (chỉ hợp lệ khi đơn `PREPARING`).
2. Backend gửi sang đối tác: địa chỉ quán, địa chỉ khách, số tiền thu hộ, ghi chú giao hàng. Đơn chuyển `SEARCHING_DRIVER`.
3. Đối tác tìm được tài xế thì gọi **webhook**: backend lưu tên, SĐT, biển số vào `deliveries`, đơn chuyển `DRIVER_ASSIGNED`. Khách thấy thông tin này ngay trên app để liên lạc.
4. Webhook cập nhật trạng thái tiếp theo (xem 6.9). Webhook phải được **xác thực** (secret/chữ ký của đối tác) và **idempotent** (nhận trùng không xử lý lại).

### 6.8 Trạng thái hoạt động của quán
- **Quán đặt tay:** Mở cửa, Bận (15 phút / 30 phút / 1 tiếng / 1 ngày, lưu `busy_until`), Đóng cửa.
- **Lịch thường ngày:** mở/đóng theo từng thứ trong tuần.
- **Lịch tùy chỉnh:** ngày cụ thể đóng hoặc đổi giờ (ví dụ nghỉ lễ).
- **Trạng thái hiệu lực** do **một hàm `getShopStatus(now)` duy nhất ở backend** tính, ưu tiên: đặt tay (Bận chưa hết hạn / Đóng cửa) rồi tới lịch tùy chỉnh, rồi tới lịch thường ngày. App chỉ hiển thị kết quả, không tự tính.
- Quán không ở trạng thái mở thì khách không đặt được và nhận lỗi rõ ràng.

### 6.9 Theo dõi lộ trình và thông báo

**Máy trạng thái đơn hàng** (chuyển sai thứ tự thì ném lỗi):

```
PENDING ──xác nhận──▶ PREPARING ──gọi shipper──▶ SEARCHING_DRIVER
   │                      │                              │
   └──từ chối──▶ REJECTED ◀┘                    tìm được tài xế
                                                         ▼
                                                 DRIVER_ASSIGNED
                                                         ▼
                                                  DRIVER_ARRIVED   (Đã đến quán)
                                                         ▼
                                                    PICKED_UP      (Đã lấy món)
                                                         ▼
                                                    DELIVERING     (Đang giao)
                                                         ▼
                                                    COMPLETED      (Hoàn thành)
```

- Mỗi lần đổi trạng thái: ghi `order_events`, gửi **push (FCM)** cho khách. Quán xem được cùng trạng thái, đơn giao quá lâu (vượt ngưỡng cấu hình) được tô nổi bật để quán kiểm soát rủi ro.
- Cơ chế thời gian thực **duy nhất:** FCM đánh thức app, app gọi REST lấy dữ liệu mới.

### 6.10 Đánh giá
- Chỉ khi đơn `COMPLETED` mới cho chấm 1-5 sao và nhận xét; mỗi đơn một đánh giá.

### 6.11 Đặt lại đơn
- Từ Lịch sử đơn, chọn đơn đã `COMPLETED`, bấm **"Đặt lại đơn này"**.
- Backend/app dựng lại giỏ từ các dòng cũ (món + tùy chọn + ghi chú) theo **giá và menu hiện tại**.
- Nếu có món hoặc tùy chọn không còn tồn tại thì **báo lỗi nêu rõ món nào không còn**, không tự bỏ qua âm thầm.

## 7. Đăng nhập

- Đăng ký/đăng nhập bằng SĐT + mật khẩu, JWT, có hai vai trò `CUSTOMER` và `MERCHANT`.
- Có tài khoản và quán mẫu tạo sẵn bằng dữ liệu seed; người dùng cũng có thể đăng ký tài khoản khách hoặc quán mới.
- Đồ án nên có sẵn dữ liệu demo (menu bún riêu, bún chả cá, vài voucher, lịch mở cửa) để quay video nhanh.

## 8. API chính (backend)

| Nhóm | Endpoint |
|---|---|
| Auth | `POST /auth/register`, `POST /auth/login`, `POST /devices` (lưu token FCM) |
| Menu (quán) | `CRUD /shop/categories`, `/shop/items`, `/shop/items/:id/option-groups` |
| Voucher (quán) | `CRUD /shop/vouchers` |
| Menu (khách) | `GET /shops`, `GET /shops/:id/menu` |
| Đặt hàng | `POST /vouchers/validate`, `POST /quotes`, `POST /orders`, `GET /orders`, `GET /orders/:id` |
| Quán xử lý | `POST /orders/:id/accept`, `/reject`, `/call-shipper` |
| Trạng thái quán | `PUT /shop/status`, `PUT /shop/schedule`, `PUT /shop/overrides` |
| Sau mua | `POST /orders/:id/review`, `POST /orders/:id/reorder` |
| Webhook | `POST /webhooks/partner` |

## 9. Màn hình Android

**Khách:** Đăng nhập, Danh sách quán/menu, Chi tiết món (tùy chỉnh), Giỏ hàng, Thanh toán (địa chỉ, phí ship, voucher, tổng tiền), Theo dõi đơn (trạng thái, thông tin tài xế), Lịch sử đơn (đặt lại, đánh giá).

**Quán:** Đăng nhập, Danh sách đơn (mới/đang làm/đã xong), Chi tiết đơn/Màn bếp, Quản lý thực đơn, Quản lý voucher, Trạng thái và lịch hoạt động.

## 10. Kiểm thử

Viết test tự động cho các phần logic dễ sai, đây cũng là bằng chứng chất lượng cho báo cáo:
- Công thức tiền (kể cả voucher %, cố định, voucher không trừ ship, làm tròn).
- `validateVoucher` cho từng điều kiện lỗi.
- Khóa dòng giỏ hàng (tách/gộp đúng).
- Máy trạng thái đơn (chuyển sai thì ném lỗi).
- `getShopStatus` theo thứ tự ưu tiên.

Kiểm thử thủ công: cài cùng một APK trên hai emulator (một đăng nhập khách, một đăng nhập chủ quán) cho toàn luồng; thử push khi app ở nền và khi khóa màn hình; thử webhook trùng.

## 11. Kế hoạch theo tuần

| Giai đoạn | Việc | Kết quả kiểm tra |
|---|---|---|
| Tuần 0 | Đăng ký đối tác vận chuyển, 3 spike ở mục 3, thiết kế DB/API, tạo repo, chia việc | Quyết định sandbox hay giả lập; push và webhook thử được |
| Tuần 1-2 | Backend: auth, menu, tùy chọn, giỏ/đơn, tính tiền, voucher | Test công thức và voucher chạy qua |
| Tuần 2-3 | App quán: thực đơn, voucher, nhận/từ chối đơn, màn bếp, trạng thái quán | Quán nhận chuông và xử lý đơn thử |
| Tuần 3-4 | App khách: menu, tùy chỉnh món, giỏ tách dòng, địa chỉ, báo giá, đặt đơn | Đặt đơn từ khách tới thẳng app quán |
| Tuần 5 | Gọi shipper, webhook, push theo trạng thái, thông tin tài xế | Chạy trọn luồng đến `COMPLETED` |
| Tuần 6 | Đánh giá, đặt lại đơn, lịch mở/đóng cửa, sửa lỗi | Đủ mọi mục trong đề |
| Tuần cuối | Quay video, viết báo cáo, làm slide, README, bảng phân công | Đủ 5 mục nộp |

**Chừa trọn tuần cuối** cho nộp bài. Quay video ngay khi xong từng chức năng thay vì dồn lại.

## 12. Danh sách video demo (mỗi chức năng một video, tối đa 2 phút)

| # | Video | Người phụ trách |
|---|---|---|
| 1 | Quản lý thực đơn theo nhóm | |
| 2 | Tùy chỉnh món (chọn một bắt buộc, chọn nhiều tùy chọn) | |
| 3 | Quản lý voucher và kiểm tra điều kiện | |
| 4 | Giỏ hàng tách dòng theo yêu cầu khác nhau | |
| 5 | Nhập địa chỉ và báo giá ship theo km | |
| 6 | Tính tổng tiền (voucher không trừ ship) | |
| 7 | Quán nhận đơn: chuông, xác nhận, khách nhận "Quán đang chuẩn bị món" | |
| 8 | Màn hình bếp nổi bật yêu cầu đặc biệt | |
| 9 | Từ chối đơn, thông báo lý do, hoàn tiền | |
| 10 | Trạng thái quán: mở, bận X phút, đóng, lịch hoạt động | |
| 11 | Gọi shipper và đồng bộ thông tin tài xế | |
| 12 | Cập nhật tiến độ giao hàng bằng push | |
| 13 | Đánh giá sau giao thành công và đặt lại đơn | |

Mẹo: viết sẵn kịch bản 5-6 dòng cho mỗi video; các luồng hai bên thì chạy hai emulator cạnh nhau rồi quay màn hình.

## 13. Danh sách nộp bài

- [ ] **Source code:** một repo git, mỗi thành viên commit bằng tên mình, README hướng dẫn cài và chạy (Android + backend + dữ liệu seed).
- [ ] **Báo cáo (Word/PDF):** phân tích yêu cầu, kiến trúc, sơ đồ DB, các luồng (mục 6), quyết định thiết kế, hạn chế (nêu rõ phần giả lập đối tác/thanh toán nếu có), kết quả kiểm thử.
- [ ] **Slide:** khoảng 10-12 trang, tập trung vào kiến trúc và luồng chính.
- [ ] **Bảng phân công:** lấy từ lịch sử git và danh sách task.
- [ ] **Video:** 13 video ở mục 12, mỗi video ≤ 2 phút.

## 14. Bảng phân chia công việc (mẫu)

| Thành viên | Phụ trách chính | Video | Báo cáo/slide |
|---|---|---|---|
| | | | |
| | | | |
| | | | |

Điền khi biết số thành viên và thế mạnh từng người.
