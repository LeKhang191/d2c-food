# D2CFood — hướng dẫn chạy và thử từng mốc

## Bản app chung hiện tại (Pixel 8, Android 17 / API 37)

Chạy API rồi build **một APK** từ thư mục `android`:

```bash
cd backend
docker compose up -d --wait --build
cd ../android
./gradlew :customer-app:assembleDebug :customer-app:testDebugUnitTest
adb install -r customer-app/build/outputs/apk/debug/customer-app-debug.apk
```

Bản debug mặc định gọi `http://10.0.2.2:3000/` từ Android Emulator. Trên điện thoại thật, build với
`-PcustomerApiUrl=http://<IP-LAPTOP>:3000/`. Lần đầu trên API 37, cấp quyền mạng cục bộ khi app hỏi.
Mở app, chọn **Khách hàng** hoặc **Chủ quán** trước khi đăng nhập/đăng ký. Tài khoản quán mẫu:
`0900000001` / `BunDemo2026`. Tài khoản mới có thể đăng ký trong app; quán mới cần nhập tên và địa chỉ lấy hàng.
Các lệnh cài hai APK ở những mục mốc bên dưới là hướng dẫn lịch sử, không còn áp dụng cho bản app chung.

### Cài đặt tài khoản và giao diện

Từ trang chủ khách, bấm biểu tượng ⚙ cạnh **Hôm nay ăn gì?**; từ trang quán, bấm ⚙ ở đầu màn hình.
**Thông tin người dùng** đọc số điện thoại và lưu/xóa ngày sinh bằng `GET /me`, `PATCH /me`.
**Đổi mật khẩu** dùng `POST /auth/change-password`, yêu cầu mật khẩu hiện tại và mật khẩu mới 8–72 ký tự.
Hai vai trò đều dùng được các mục này. **Chế độ tối** và **EN/VN** lưu trên thiết bị, áp dụng cho cả app.
**Thông báo đẩy** dùng FCM cho đơn hàng khi app ở nền; màn hình đơn cũng tự tải lại khoảng 12 giây khi đang mở.
Xem cách thử FCM trên Pixel 8 trong `third-party-setup.md`. Mục **Chính sách quyền riêng tư**
hiển thị thông tin sử dụng dữ liệu của bản demo; cần rà soát pháp lý trước khi phát hành công khai.
Khi màn hình quán đang mở, app tự tải đơn khoảng 12 giây/lần; nếu bật thông báo và còn đơn `PENDING`,
âm báo lặp lại đến khi quán nhận/từ chối. Ghi chú bếp có nền cảnh báo. Đơn đang giao quá ngưỡng
30/45/60 phút từ lúc gọi shipper được đánh dấu trong danh sách (đổi ngưỡng ở Cài đặt quán).
Sau khi cập nhật source, chạy lại `docker compose up -d --build` để thêm cột ngày sinh và các API mới.
Kiểm tra nhanh: đăng nhập khách, vào ⚙ và lưu ngày sinh rồi quay lại để xác nhận giá trị còn đó;
đổi mật khẩu, đăng xuất và xác nhận mật khẩu cũ không đăng nhập được; bật chế độ tối/EN rồi mở lại app
và chuyển sang vai trò quán để xác nhận hai tùy chọn vẫn áp dụng.

API đăng ký `POST /auth/register` nhận `phone`, `password`, `name`, `role` (`CUSTOMER` hoặc `MERCHANT`),
và `shopName`, `shopAddress` khi đăng ký quán. API đăng nhập `POST /auth/login` nhận `phone`, `password`,
`role`; cả hai trả `token`, `userId`, `role`, `shopId` (null đối với khách). Các route `/shop/*` và thao tác
đơn của quán tiếp tục kiểm tra JWT của chủ quán ở backend. Đơn COD mới từ app chung được gắn với
tài khoản khách để hiển thị lịch sử; endpoint vẫn nhận đơn guest từ các APK demo cũ.

### Kiểm thử app chung trên Pixel 8

1. Mở `http://10.0.2.2:3000/shops` trong trình duyệt máy ảo. Nếu không thấy JSON, kiểm tra Docker và cổng 3000 trên máy thật trước khi thử app.
2. Mở app, chọn **Khách hàng**, cấp quyền mạng cục bộ nếu được hỏi. Đăng ký số mới (ví dụ `0900000011`) với mật khẩu từ 8 ký tự. Kiểm tra thực đơn Quán bún, thêm món, nhập địa chỉ ít nhất 10 ký tự, bấm **Báo phí ship**, rồi **Đặt đơn COD**.
3. Về thực đơn, mở **Đơn hàng**. Đơn vừa đặt phải hiện với trạng thái **Chờ quán xác nhận**. Đăng xuất, chọn **Chủ quán**, đăng nhập `0900000001` / `BunDemo2026`, bấm **Tải đơn mới** và **Xác nhận nhận đơn**.
4. Trong đơn, bấm **Gọi shipper giả lập**, rồi bấm lần lượt các nút **Demo**: tài xế nhận đơn → đến quán → lấy món → bắt đầu giao → giao thành công. Trạng thái cuối phải là **Hoàn thành**. Mỗi lần bấm, backend ghi một sự kiện giao hàng đúng thứ tự; thao tác demo chỉ bật trong Compose cục bộ và chỉ tài khoản chủ quán sở hữu đơn mới dùng được.
5. Đăng xuất, chọn lại **Khách hàng** và đăng nhập bằng số vừa đăng ký. Mở **Giỏ hàng**, bấm **Cập nhật tiến độ** để thấy trạng thái **Giao hàng hoàn thành** và thông tin tài xế. Mở **Đơn hàng**, bấm **Tải lại** để xem lịch sử. Đăng nhập bằng tài khoản khách khác phải không thấy đơn này.

### Kiểm thử đánh giá, đặt lại và lịch hoạt động

Sau khi đơn đạt **Giao hàng hoàn thành**, trong **Đơn hàng** của khách bấm **Đánh giá** (1–5 sao), rồi **Đặt lại đơn**. App hỏi trước khi thay giỏ hiện tại; giỏ mới lấy giá và tùy chọn hiện tại. Nếu quán đã xóa món hoặc tùy chọn, API báo rõ mục không còn và giữ nguyên giỏ cũ. Một đơn chỉ đánh giá được một lần.

Đăng nhập vai trò **Chủ quán**, mở tab **Lịch**. Chỉnh giờ của một thứ, thêm một ngày đặc biệt đóng cửa, rồi kiểm tra trạng thái quán ở đầu màn hình. Trạng thái ưu tiên: đóng/bận thủ công → ngày đặc biệt → lịch theo thứ. Chưa cài lịch thì quán mặc định mở như trước. Khi thử đặt đơn ở giờ đóng, API trả lỗi quán không nhận đơn. Nút **Theo lịch** đưa trạng thái thủ công về chế độ dùng lịch; lịch không hỗ trợ giờ qua nửa đêm trong một dòng, hãy chia thành hai ngày nếu cần.

Sau khi rebuild API, chạy `node backend/diagnose-orders.mjs` từ gốc repo. Đơn cũ phải có `options: 'array'` và dòng `Order contract OK`; migration `09-order-option-json.sql` tự chuyển dữ liệu tùy chọn bị lưu dưới dạng chuỗi ở các đơn trước. Không dùng `docker compose down -v` vì lệnh đó xóa đơn trong volume.

Đơn mới của khách đã đăng nhập được gắn với `customer_id`; `GET /orders` chỉ trả lịch sử của tài khoản đó và `GET /orders/:id` kiểm tra chủ đơn. Đơn guest cũ vẫn đọc được bằng ID để tương thích các APK demo trước. Mặc định phí ship và giao hàng vẫn giả lập; APK 1.7 có adapter AhaMove staging tắt mặc định, xem `third-party-setup.md`.

Từ thư mục gốc của project, dừng máy chủ thử `python3 -m http.server` bằng Ctrl+C để giải phóng cổng 3000. Khởi động Docker rồi chạy:

```bash
cd backend
docker compose up -d --build
curl -fsS http://127.0.0.1:3000/shops
curl -fsS http://127.0.0.1:3000/shops/quan-bun/menu
```

PostgreSQL 16 khởi tạo bảng và dữ liệu mẫu trong volume mới từ `db/01-menu.sql`. Những lần mở sau dùng lại volume và giá đã chỉnh. Chỉ API công bố cổng 3000. Xem log bằng `docker compose logs db api`. Dừng dịch vụ bằng `docker compose down`.

## Kiểm tra trên điện thoại

1. Mở `http://192.168.1.21:3000/shops/quan-bun/menu` trên điện thoại. JSON trả về tên quán và danh sách món, mỗi món có nhóm, giá VND, kích cỡ và topping. `GET /shops` trả danh sách quán. ID quán không tồn tại trả HTTP 404.
2. Từ gốc repo, chạy `adb install -r D2CFood-phase2-debug.apk`. Mở D2CFood, cấp quyền mạng cục bộ nếu app yêu cầu. Thực đơn sẽ hiện **Quán bún** cùng hai món. Bản debug trỏ tới IP Wi-Fi của laptop.
3. Từ thư mục `backend`, đổi giá món:

   ```bash
   docker compose exec db psql -U d2c -d d2c -c "UPDATE menu_items SET price=39000 WHERE id='bun-rieu';"
   ```

4. Trên app bấm **Tải lại thực đơn**. Bún riêu phải hiện **39.000đ**. Chọn tô lớn, thêm chả và giò, mỗi tô **69.000đ**. Dùng hai ghi chú mới để dễ phân biệt với giỏ đã lưu từ mốc 1. Thêm hai tô cùng ghi chú và một tô khác ghi chú để kiểm tra hai dòng **138.000đ** và **69.000đ**.
5. Khôi phục giá demo bằng cùng câu lệnh UPDATE với `price=35000`, rồi tải lại thực đơn.

Khi laptop đổi IP, build lại từ thư mục `android`. Thay IP trong lệnh bằng địa chỉ Wi-Fi mới:

```bash
./gradlew -PcustomerApiUrl=http://192.168.1.21:3000/ :customer-app:assembleDebug :customer-app:testDebugUnitTest :merchant-app:assembleDebug
adb install -r customer-app/build/outputs/apk/debug/customer-app-debug.apk
```

Nếu điện thoại mất kết nối, app hiển thị lỗi và nút **Thử lại**. Giỏ đã lưu vẫn mở được. Quy tắc firewalld tạm thời dùng trong buổi thử Wi-Fi có thể đã hết hạn.

## Mốc 3 — chủ quán đăng nhập và sửa giá

Từ thư mục gốc của repo, cập nhật backend và cài bản debug của app quán:

```bash
docker compose -f backend/compose.yaml up -d --build
adb install -r D2CFood-merchant-phase3-debug.apk
```

Khi API khởi động, nó áp dụng migration `migrations/02-merchant.sql` cho cả volume mốc 2 đã có dữ liệu. Migration thêm tài khoản demo và chủ sở hữu cho Quán bún. Có thể chạy lại trên cùng volume. App khách mốc 2 tiếp tục dùng API thực đơn hiện có.

1. Mở **D2CFood Quán**, cấp quyền mạng cục bộ nếu được hỏi. Đăng nhập tài khoản demo bằng số điện thoại `0900000001`, mật khẩu `BunDemo2026`.
2. Chọn **Bún riêu → Sửa giá**, nhập `37000`, bấm **Lưu giá**. Giá trong danh sách phải hiện **37.000đ**. Thử nhập số âm hoặc giá lẻ để kiểm tra nút lưu.
3. Chuyển sang **D2CFood → Tải lại thực đơn**. Bún riêu phải hiện **37.000đ**. Tô lớn thêm chả và giò có đơn giá **67.000đ**. Có thể khôi phục giá gốc 35.000đ bằng app quán.
4. Đăng xuất trên app quán rồi thử mật khẩu sai để kiểm tra thông báo. JWT có hạn 8 giờ. Khi tiến trình app quán kết thúc hoặc API khởi động lại, đăng nhập lại để sửa giá.

API dùng `POST /auth/login` với JSON `phone` và `password`. Kết quả có `token` và `shopId`. API `PATCH /shop/items/:id` nhận JSON có `price` là số nguyên VND và header `Authorization: Bearer <token>`. Backend kiểm tra quyền sở hữu trong cùng câu lệnh cập nhật. Để build bản quán cho IP khác, chạy trong `android`:

```bash
./gradlew -PmerchantApiUrl=http://192.168.1.21:3000/ :merchant-app:assembleDebug
```

## Mốc 4 — tạo và kiểm tra voucher

Cập nhật API trên volume đang có, rồi cài hai app debug mốc 4:

```bash
docker compose -f backend/compose.yaml up -d --build
adb install -r D2CFood-merchant-phase4-debug.apk
adb install -r D2CFood-customer-phase4-debug.apk
```

Trên **D2CFood Quán**, đăng nhập tài khoản demo ở trên, bấm **Tạo mã**. Ví dụ tạo `BUN10`, loại **Theo %**, giá trị `10`, đơn tối thiểu `50000`, ngày bắt đầu là hôm nay, ngày hết hạn sau hôm nay và số lượt `10`. Mã hiện trong danh sách quán. Trên **D2CFood**, thêm món vào giỏ và bấm **Áp dụng mã** để xem tiền món sau giảm. Mã chỉ giảm tiền món, không tính phí ship. Nếu đơn chưa đủ 50.000đ, chưa đến ngày bắt đầu, đã hết hạn hoặc đã hết lượt, app hiển thị lý do do API trả về.

API `POST /shop/vouchers` và `GET /shop/vouchers` cần token chủ quán. `POST /vouchers/validate` nhận `shopId`, `code`, `subtotal` (số nguyên VND), trả `discount`. Có thể thử không cần app:

```bash
curl -fsS -X POST http://127.0.0.1:3000/vouchers/validate \
  -H 'Content-Type: application/json' \
  -d '{"shopId":"quan-bun","code":"BUN10","subtotal":65000}'
```

Kết quả mẫu: `{"discount":6500}`. `usedCount` chưa tăng ở mốc này vì chưa có luồng đặt đơn; khi làm thanh toán, backend sẽ kiểm tra lại và tăng lượt trong cùng giao dịch tạo đơn. Voucher dùng ngày theo múi giờ Việt Nam. Khi laptop đổi IP, build hai APK bằng các property `customerApiUrl` và `merchantApiUrl` đã nêu ở trên.

## Tiếp theo — quán tự thêm nhóm và món

Sau khi cập nhật API bằng `docker compose -f backend/compose.yaml up -d --build`, cài [bản app quán mới](../D2CFood-merchant-phase5-debug.apk) bằng `adb install -r D2CFood-merchant-phase5-debug.apk`. Bản app khách mốc 4 đã có thể đọc món mới; cài bằng `adb install -r D2CFood-customer-phase4-debug.apk` nếu cần.

1. Đăng nhập app quán. Bấm **Thêm nhóm**, nhập `Thức uống`, lưu.
2. Bấm **Thêm món**, chọn nhóm `Thức uống`, nhập `Nước sâm`, giá `18000`, mô tả tùy ý. Đặt kích cỡ `Ly thường` phụ thu `0`; thêm kích cỡ `Ly lớn` phụ thu `5000`; thêm topping `Thạch` phụ thu `3000`, rồi lưu.
3. Trên app khách bấm **Tải lại thực đơn**. Nhóm `Thức uống` và món `Nước sâm` phải hiện. Chọn ly lớn và thạch, giá một ly trong giỏ là **26.000đ**.

API của mốc này gồm `GET/POST /shop/categories` và `POST /shop/items`; cả ba cần token chủ quán. Tạo món chỉ được chọn nhóm thuộc quán của tài khoản. Món cùng các tùy chọn được lưu trong một giao dịch. Các khả năng sửa/xóa được bổ sung ở các mốc sau.

## Tiếp theo — trạng thái quán thủ công

Cập nhật API rồi cài hai bản APK mới:

```bash
docker compose -f backend/compose.yaml up -d --build
adb install -r D2CFood-merchant-phase6-debug.apk
adb install -r D2CFood-customer-phase6-debug.apk
```

Trong app quán, chọn **Mở cửa**, **Bận** (15/30/60 phút hoặc 1 ngày) hay **Đóng cửa**. App khách bấm **Tải lại thực đơn** để xem trạng thái mới. Hết thời gian bận, API tự trả lại trạng thái mở. `PUT /shop/status` cần token chủ quán; `GET /shops/quan-bun/status` cho khách đọc. Mốc này chỉ có trạng thái đặt tay; lịch mở cửa thường ngày và ngày ngoại lệ chưa được thêm.

## Tiếp theo — đặt đơn COD demo

Từ thư mục gốc, cập nhật API trên volume hiện có rồi cài hai app:

```bash
sudo docker compose -f backend/compose.yaml up -d --build
adb install -r D2CFood-customer-phase7-debug.apk
adb install -r D2CFood-merchant-phase7-debug.apk
```

Trên app quán đặt trạng thái **Mở cửa**. Trên app khách, thêm món vào giỏ, nhập tên, số điện thoại và địa chỉ nhận; bấm **Báo phí ship**, xem tổng tiền rồi **Đặt đơn COD**. App quán bấm **Tải đơn mới** để xem món, topping, ghi chú, địa chỉ và tổng tiền; bấm **Xác nhận nhận đơn** hoặc **Từ chối** kèm lý do. Nếu đơn dùng voucher rồi bị từ chối, lượt voucher được hoàn lại.

Nếu giỏ cũ còn lưu giá từ mốc trước (ví dụ Bún riêu 35.000đ trong khi API đang là 39.000đ), app sẽ báo tổng tiền đã đổi. Chọn **Xóa giỏ hàng**, xác nhận, tải lại thực đơn rồi thêm món theo giá mới trước khi báo phí lại.

Phí ship của bước này là **20.000đ giả lập**, được ghi rõ trên app; chưa phải báo giá theo km thực tế của AhaMove/Lalamove. Báo giá có hạn 10 phút và chỉ dùng một lần. Backend kiểm tra lại giá món, tùy chọn, voucher và trạng thái quán khi tạo đơn; nếu tổng khác số app đã hiển thị thì từ chối để khách tải lại. Đơn hiện là **khách vãng lai, COD**; chưa có đăng nhập khách, thanh toán trước, push, lịch sử đơn hoặc gọi shipper. Không xóa Docker volume khi cập nhật vì volume đang giữ giá thực đơn đã chỉnh.

## Tiếp theo — gọi shipper và theo dõi giao hàng giả lập

Từ thư mục gốc, cập nhật backend trên volume đang có rồi build hai app debug. Thay `<IP-LAPTOP>` bằng IP Wi-Fi mà điện thoại truy cập được:

```bash
sudo docker compose -f backend/compose.yaml up -d --build
cd android
./gradlew :customer-app:assembleDebug :merchant-app:assembleDebug -PcustomerApiUrl=http://<IP-LAPTOP>:3000/ -PmerchantApiUrl=http://<IP-LAPTOP>:3000/
adb install -r customer-app/build/outputs/apk/debug/customer-app-debug.apk
adb install -r merchant-app/build/outputs/apk/debug/merchant-app-debug.apk
cd ..
```

Đặt một đơn COD trên app khách, có thể nhập ghi chú giao hàng riêng. Trên app quán bấm **Tải đơn mới**, **Xác nhận nhận đơn**, rồi **Gọi shipper giả lập**. Đơn chuyển sang `SEARCHING_DRIVER`; backend lưu địa chỉ lấy hàng, địa chỉ nhận, số tiền COD và ghi chú trong `deliveries`. Địa chỉ lấy hàng `12 Nguyễn Huệ, Quận 1, TP.HCM` là dữ liệu quán mẫu để demo, không phải vị trí đã xác thực. App khách mở giỏ hàng, bấm **Cập nhật tiến độ** để lấy trạng thái qua `GET /orders/:id`. App lưu ID đơn gần nhất để theo dõi sau khi mở lại.

Để giả lập webhook đối tác, từ máy chạy backend lấy ID đơn gần nhất và gửi các trạng thái theo đúng thứ tự. Secret dưới đây là **chỉ cho demo cục bộ**; nếu đã đặt `PARTNER_WEBHOOK_SECRET` khi chạy Compose thì dùng giá trị đó:

```bash
ORDER_ID=$(sudo docker compose -f backend/compose.yaml exec -T db psql -U d2c -d d2c -Atc "SELECT id FROM orders ORDER BY created_at DESC LIMIT 1")
PARTNER_WEBHOOK_SECRET=${PARTNER_WEBHOOK_SECRET:-d2c-demo-webhook-local-only}
for STEP in DRIVER_ASSIGNED DRIVER_ARRIVED PICKED_UP DELIVERING COMPLETED; do
  curl -fsS -X POST http://127.0.0.1:3000/webhooks/partner \
    -H 'Content-Type: application/json' \
    -H "x-partner-secret: $PARTNER_WEBHOOK_SECRET" \
    -d "{\"eventId\":\"$ORDER_ID-$STEP\",\"orderId\":\"$ORDER_ID\",\"status\":\"$STEP\",\"driverName\":\"Tài xế demo\",\"driverPhone\":\"0900000003\",\"plate\":\"59A-12345\"}"
  echo
done
curl -fsS "http://127.0.0.1:3000/orders/$ORDER_ID"
```

Gửi lại cùng `eventId` và nội dung sẽ trả `duplicate: true` mà không ghi thêm chuyển trạng thái. Gửi sai thứ tự trả HTTP 409; thiếu hoặc sai secret trả 401. App khách và quán tự tải lại khi đang mở; FCM gửi khi trạng thái đơn đổi nếu thiết bị đã đăng ký token. Mặc định vẫn dùng demo; AhaMove staging chỉ hoạt động khi bật `DELIVERY_PROVIDER=AHAMOVE_STAGING` và cấu hình đủ. Không dùng secret demo này khi mở API ra Internet.

## APK chung 1.7 — nhiều quán, FCM, AhaMove staging tùy chọn

Từ gốc repo, giữ nguyên Docker volume và cập nhật backend, sau đó build/cài APK chung trên Pixel 8:

```bash
sudo docker compose -f backend/compose.yaml up -d --wait --build
cd android
./gradlew :customer-app:assembleDebug :customer-app:testDebugUnitTest
adb install -r customer-app/build/outputs/apk/debug/customer-app-debug.apk
```

Đăng nhập vai trò quán, mở **Thực đơn**. Tạo một món thử, bấm **Sửa món** để đổi tên/mô tả/giá rồi tải lại thực đơn ở vai trò khách. Xóa món thử sau khi kiểm tra; khách sẽ không thấy món đó nữa. Nếu món đã nằm trong giỏ, bước đặt đơn báo món không còn trong thực đơn để khách chọn lại. Đơn cũ vẫn giữ tên, giá và tùy chọn lúc đặt. API: `PATCH/DELETE /shop/items/:id`.

Trong **Ưu đãi**, tạo mã thử, bấm **Sửa** rồi đổi giá trị hoặc hạn dùng; kiểm tra mã ở vai trò khách. Bấm **Xóa** thì mã không áp dụng cho đơn mới nữa. Số lượt tối đa không được giảm thấp hơn số lượt đã dùng; đơn cũ và lượt voucher đã dùng vẫn được giữ. API: `PATCH/DELETE /shop/vouchers/:code`.

Khi quán đang mở app, danh sách đơn tự tải lại mỗi 12 giây và phát âm báo lặp cho đơn `PENDING` nếu bật thông báo trong cài đặt. Màn theo dõi khách cũng tự cập nhật khi đang mở. FCM gửi thông báo đơn hàng khi app ở nền; chiều thông báo đến quán đã được thử trên Pixel 8, chiều khách cần thử tiếp.

Khách có thể chọn quán từ dãy chip trên trang chủ. Giỏ chỉ chứa món của một quán; khi đổi quán, app hỏi trước khi xóa giỏ. Quán có thể nhập URL ảnh HTTPS khi thêm/sửa món; khách thấy ảnh sau khi tải lại thực đơn. Không có upload ảnh.
Quán có thể đặt số topping tối đa cho mỗi món; app không cho chọn vượt giới hạn và API kiểm tra lại khi đặt đơn. Nếu giới hạn giảm sau khi khách lưu giỏ, API yêu cầu khách chọn lại.

Ở giỏ hàng, khách có thể chọn COD hoặc **Trả trước giả lập** khi dùng đối tác DEMO. Chế độ giả lập không thu tiền; đơn từ chối được đánh dấu `refunded`, còn COD của tài xế bằng 0 nếu đơn giả lập được giao. AhaMove staging chỉ hỗ trợ COD. Hãy thử cả luồng từ chối và luồng COD hoàn thành trên Pixel 8. Migration 15–20 chạy khi API khởi động, không cần xóa volume.

Cách chuẩn bị khóa Firebase/AhaMove/Lalamove và giới hạn của luồng demo nằm ở [`third-party-setup.md`](../third-party-setup.md).
