# Cấu hình dịch vụ bên thứ ba

Source hỗ trợ báo phí 20.000đ/giao hàng **giả lập** và AhaMove staging. Ngày 02/12/2026, `.env` đã chọn `AHAMOVE_STAGING`, tunnel HTTPS hoạt động, callback Preview trong portal trả HTTP 200 và báo giá staging đã PASS (51.000đ với địa chỉ giao 475A Điện Biên Phủ, Phường 25, Bình Thạnh). Tạo đơn staging còn cần kiểm thử. FCM đến quán và đến khách khi quán xác nhận đã chạy trên Pixel 8. Không gửi khóa, service account JSON hoặc nội dung `.env` vào chat, Git hay APK.

## Firebase Cloud Messaging

1. Android app `vn.edu.d2cfb.customer` dùng `android/customer-app/google-services.json`. Máy ảo Pixel 8 cần image có Google Play hoặc Google APIs. App dùng Google Services plugin, Firebase BoM và Messaging SDK.
2. Backend đọc `backend/secrets/firebase-service-account.json` qua volume chỉ đọc và `GOOGLE_APPLICATION_CREDENTIALS`. File không được copy vào Docker image. Service account và app Android phải cùng Firebase project.
3. Sau khi khách/quán đăng nhập và cấp quyền thông báo hệ thống, app gửi FCM registration token tới `POST /devices` cùng JWT tài khoản. Backend lưu theo người dùng. Tắt thông báo hoặc đăng xuất gọi `POST /devices/unregister`; app cũng chặn hiển thị thông báo không khớp tài khoản hiện tại.
4. Backend gửi FCM HTTP v1 sau khi đơn được tạo, quán nhận/từ chối, hoặc trạng thái giao hàng demo/AhaMove đổi. Thông báo data-only được app hiển thị bằng notification channel. Nếu Firebase tạm lỗi, thao tác đơn vẫn thành công; bản demo chưa có outbox để gửi lại sau khi tiến trình API chết.

Tài liệu chính thức: [thiết lập Firebase Android](https://firebase.google.com/docs/android/setup), [FCM Android](https://firebase.google.com/docs/cloud-messaging/android/get-started), [gửi FCM HTTP v1](https://firebase.google.com/docs/cloud-messaging/send/v1-api).

### Thử trên Pixel 8 API 37

```bash
sudo docker compose -f backend/compose.yaml up -d --wait --build
cd android
./gradlew :customer-app:assembleDebug :customer-app:testDebugUnitTest
adb install -r customer-app/build/outputs/apk/debug/customer-app-debug.apk
```

Mở app, cấp quyền **Mạng cục bộ** và **Thông báo**, đăng nhập khách. Kiểm tra token đã lưu bằng lệnh chỉ in số lượng, không in token:

```bash
sudo docker compose -f backend/compose.yaml exec db psql -U d2c -d d2c \
  -c 'SELECT u.role, count(*) FROM device_tokens d JOIN users u ON u.id=d.user_id GROUP BY u.role;'
```

Thử với **một Pixel 8**: đăng nhập vai trò quán, bật thông báo rồi bấm Home để app ở nền. Từ thư mục gốc repo, chạy `node backend/test-fcm-flow.mjs merchant`; script tạo một đơn COD demo và chỉ in ID đơn. Pixel 8 phải hiện “Đơn mới”. Để thử chiều khách: đăng nhập vai trò khách trên Pixel 8, đặt một đơn COD, sao chép ID đầy đủ trong app rồi bấm Home. Chạy lệnh dưới đây trên máy thật; thay chuỗi ví dụ bằng ID đơn thật, **không gõ dấu `< >`**. Lệnh xác nhận đơn trong backend demo.

```bash
D2C_MERCHANT_PASSWORD='BunDemo2026' node backend/test-fcm-flow.mjs customer 12345678-1234-1234-1234-123456789012
```

Pixel 8 phải hiện thông báo quán đã nhận đơn; dòng cuối Terminal phải là “Đã xác nhận đơn … (PREPARING)”.
Để thử thông báo từ chối có lý do trên APK 1.7, đặt **một đơn COD mới**, giữ app khách ở nền rồi chạy `D2C_MERCHANT_PASSWORD='BunDemo2026' node backend/test-fcm-flow.mjs reject UUID_DON` với ID đơn mới. Push phải chứa “Hết món khách đã chọn”. Đơn đã xác nhận không dùng lại cho bài thử này.

Nếu có **hai thiết bị/giả lập đăng nhập đồng thời**, thử đầy đủ từ app khách sang app quán rồi ngược lại, kể cả các bước giao hàng demo. Nếu dùng một Pixel 8 và đổi vai trò liên tục, tài khoản đã đăng xuất sẽ không nhận thông báo nữa.

Nếu không thấy thông báo, kiểm tra quyền thông báo trong Android Settings, image giả lập có Google APIs/Play, rồi chạy `sudo docker compose -f backend/compose.yaml exec api node diagnose-fcm.mjs`. Script chỉ in số thiết bị theo vai trò và việc đơn gần đây có gắn tài khoản khách hay không. Với APK 1.7, xem `adb logcat -d -s D2CFoodPush:I` và `sudo docker compose -f backend/compose.yaml logs --tail=80 api` để phân biệt lỗi đăng ký token, FCM gửi và app hiển thị. Không chia sẻ log có khóa hoặc token.

## AhaMove hoặc Lalamove: chọn một đối tác cho lần tích hợp đầu

- **AhaMove:** yêu cầu tài khoản/business staging và quyền API từ [AhaMove Developer Portal](https://developers.ahamove.com/en/business/admin/integrations). Lấy API key trong trang tích hợp staging, thiết lập webhook và tài khoản mô phỏng đơn. Ghi lại khu vực, loại dịch vụ, giới hạn COD và định dạng địa chỉ/tọa độ được cấp.
- **Lalamove:** tạo ứng dụng sandbox trong [Lalamove Developer Portal](https://developers.lalamove.com/), lấy API key và API secret, dùng môi trường `https://rest.sandbox.lalamove.com/v3`. Tạo webhook sandbox để nhận trạng thái. Giá trong sandbox có thể là dữ liệu mô phỏng.

Khóa và secret của đối tác chỉ được lưu ở **backend**. `backend/.env` hiện có API key và webhook secret; **không chép đè file này**. Compose đọc `PARTNER_WEBHOOK_SECRET` cho webhook demo, `AHAMOVE_WEBHOOK_SECRET` cho callback AhaMove và `AHAMOVE_API_KEY` để lấy token staging. `PARTNER_WEBHOOK_SECRET` không phải khóa AhaMove.

### Bật AhaMove staging sau khi có HTTPS công khai

1. Trong `backend/.env`, thêm `AHAMOVE_MOBILE=84...` (số tài khoản được gắn với API key), `AHAMOVE_SERVICE_ID=SGN-BIKE` nếu thử tại TP.HCM, và `DELIVERY_PROVIDER=AHAMOVE_STAGING`. Chỉ dùng API key **staging**. Chưa có HTTPS hoặc số tài khoản thì để `DELIVERY_PROVIDER=DEMO`.
2. Vào vai trò quán → ⚙ → **Thông tin người dùng** và sửa **Địa chỉ lấy hàng của quán** thành địa chỉ đầy đủ có số nhà/đường, phường, quận, thành phố, ngăn bằng dấu phẩy. Khách cũng nhập địa chỉ giao theo định dạng này. AhaMove khuyến nghị tọa độ; bản này gửi địa chỉ đầy đủ nhưng chưa tích hợp geocoding.
3. Cấu hình webhook như bảng dưới, cho HTTPS chuyển tiếp đến backend cổng 3000. Chạy `sudo docker compose --env-file backend/.env -f backend/compose.yaml up -d --wait --build`, build/cài APK chung **1.7**. Không dùng `down -v` vì sẽ xóa dữ liệu.
4. Từ gốc repo chạy `D2C_MERCHANT_PASSWORD='BunDemo2026' node backend/test-ahamove-staging.mjs`. Script chỉ gọi báo giá, không tạo đơn tài xế; sửa địa chỉ lấy hàng trong app quán nếu script báo thiếu thành phần.
5. Trên app khách, chọn COD, báo giá; app phải hiển thị **“Phí ship AhaMove staging”** thay vì giá cố định demo. Đặt đơn, app quán xác nhận rồi bấm **Gọi shipper**. Đối chiếu mã đơn nội bộ (`tracking_number`) và mã AhaMove trong portal Staging. Dùng **Order simulator** của AhaMove để gửi callback `ACCEPTED` → `ARRIVED` → `IN PROCESS` → giao thành công; xem tiến độ và FCM trên app khách/quán. Staging không phát sinh phí thật.

Backend lấy token ở `POST /v3/accounts/token`, báo giá ở `POST /v3/orders/estimates`, tạo đơn ở `POST /v3/orders`. Báo giá tính lại theo số COD gồm tiền món và phí ship cho đến khi ổn định; nếu giỏ/voucher đổi, app phải báo giá lại. Trước khi gọi shipper, backend báo giá lại; nếu phí đã đổi, quán cần từ chối đơn và yêu cầu khách đặt lại, không tự tăng tiền khách. Đơn staging chỉ hỗ trợ COD, còn trả trước vẫn là demo. Backend lưu dấu lần gọi AhaMove trước khi gửi để tránh tự động tạo hai đơn nếu request bị timeout. Nếu thấy lỗi “Đã gửi yêu cầu AhaMove trước đó”, **kiểm tra portal theo mã đơn nội bộ trước khi thử lại**, không xóa dấu này khi chưa đối soát.

Nguồn AhaMove: [lấy token](https://developers.ahamove.com/docs/api-reference/account-apis/authenticate-token), [ước tính phí](https://developers.ahamove.com/docs/api-reference/order-apis/estimate-order-fee), [tạo đơn](https://developers.ahamove.com/docs/api-reference/order-apis/create-order), [trạng thái callback](https://developers.ahamove.com/docs/order-status-flow).

### Webhook AhaMove staging

Backend có `POST /webhooks/ahamove` xác thực `x-ahamove-webhook-secret`, lưu hash, trạng thái và thông tin tài xế cần thiết vào PostgreSQL; không lưu địa chỉ khách từ payload. Callback cùng nội dung được nhận một lần. Khi có `partner_order_id`, backend ánh xạ trạng thái vào đơn nội bộ; callback đến sớm được xử lý lại sau khi tạo đơn hoặc khi API khởi động lại. AhaMove không cung cấp biển số trong mẫu callback chính thức, nên app chỉ hiển thị biển số nếu dữ liệu thật có trường này từ nguồn khác.

Trong form AhaMove, đặt:

| Ô | Giá trị |
|---|---|
| Endpoint | `https://<domain-HTTPS-công-khai>/webhooks/ahamove` |
| Method | `POST` |
| Timeout | `5` giây |
| Loại xác thực | `API-KEY` |
| Header name | `x-ahamove-webhook-secret` |
| Scheme | Để trống |
| Token | Giá trị `AHAMOVE_WEBHOOK_SECRET` riêng, không dùng API key gọi AhaMove |
| Header tùy chọn | Để trống; AhaMove tự gửi `Content-Type: application/json` |

Tạo token bằng `openssl rand -hex 32`, đặt vào `backend/.env` ở dòng `AHAMOVE_WEBHOOK_SECRET=...`, rồi chạy `sudo docker compose --env-file backend/.env -f backend/compose.yaml up -d --wait --build`. URL phải là HTTPS công khai và chuyển tiếp về backend cổng 3000; `localhost`, `127.0.0.1` và `10.0.2.2` không thể nhận callback từ AhaMove. Sau khi lưu form, dùng bản xem trước/copy curl hoặc Callback log của portal để thử; nếu chọn POST, bản xem trước sẽ là POST thay vì PUT. Dữ liệu mẫu `_id` có thể được nhận và lưu dù chưa có đơn giao AhaMove tương ứng.

Để thử trước hạn nộp mà chưa có domain, giữ Docker đang chạy và mở một Terminal riêng với `cloudflared tunnel --url http://127.0.0.1:3000`. Dùng URL `https://...trycloudflare.com` mà Terminal in ra, nối `/webhooks/ahamove` trong form trên; giữ Terminal này mở suốt bài thử. URL sẽ đổi mỗi lần chạy lại tunnel. Sau khi portal thử callback thành công, tự thêm `AHAMOVE_MOBILE=09...` (hoặc `84...`) và `DELIVERY_PROVIDER=AHAMOVE_STAGING` vào `backend/.env`, rồi rebuild với **`--env-file backend/.env`**. Không gửi số, API key hay webhook secret vào chat. Tunnel tạm công khai toàn bộ API trong lúc chạy, nên chỉ bật khi thử và tắt ngay sau đó.

Trước khi dùng Production cần kiểm thử đủ case staging trong portal, thêm geocoding/kiểm tra địa chỉ, xác nhận quy tắc COD và phí thực tế, xử lý đối soát khi lệnh tạo đơn timeout, và có HTTPS ổn định cho webhook. Không đặt khóa trong `android/local.properties`, `BuildConfig`, hoặc Retrofit request từ APK.

## Kiểm tra demo hiện tại

```bash
sudo docker compose -f backend/compose.yaml up -d --wait --build
curl -fsS http://127.0.0.1:3000/shops
cd android
./gradlew :customer-app:assembleDebug :customer-app:testDebugUnitTest
adb install -r customer-app/build/outputs/apk/debug/customer-app-debug.apk
```

Trên Pixel 8, đăng nhập khách, chọn quán, thêm món và thử COD. Tạo đơn thứ hai bằng “Trả trước giả lập”, đăng nhập quán rồi từ chối đơn: khách và quán phải thấy “Đã hoàn tiền (giả lập)”. Với đơn COD, quán xác nhận → gọi shipper giả lập → bấm các bước Demo tới `COMPLETED`. Với quán mới, chọn quán từ dãy chip trên trang chủ trước khi thêm món. Ảnh món chỉ hiển thị khi quán nhập URL HTTPS công khai; không có dịch vụ upload ảnh trong bản demo.
