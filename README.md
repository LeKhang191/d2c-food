# D2C Food — Nền tảng đặt món & điều phối giao hàng tự động

Đồ án cuối kỳ môn **Phát triển ứng dụng di động** (HK1/2026–2027).  
Hệ thống gồm **1 ứng dụng Android Kotlin/Compose** (hai vai trò Khách hàng & Chủ quán) và **Backend Node.js/TypeScript + PostgreSQL** tích hợp **Firebase Cloud Messaging (FCM)** và **AhaMove API v3 (staging / DEMO)**.

## Cấu trúc thư mục

- `android/` — project Android Studio gồm 2 module chính trong `settings.gradle.kts`:
  - `customer-app`: APK chung cho vai trò Khách hàng và Chủ quán.
  - `core`: Retrofit `ApiClient` và định dạng tiền VND.
- `backend/` — REST API (`server.ts`), nghiệp vụ (`checkout.ts`, `voucher.ts`, `menu-admin.ts`, `shop-status.ts`, `delivery.ts`, `ahamove.ts`, `push.ts`), dữ liệu seed (`db/01-menu.sql`) và migrations (`migrations/`).
- `submission/` — bản thảo báo cáo, dàn ý slide và kịch bản 13 video demo.
- `third-party-setup.md` — hướng dẫn cấu hình FCM và AhaMove staging/webhook.

## 1. Chạy Backend + PostgreSQL (dữ liệu seed)

Yêu cầu: Docker + Docker Compose (và Node.js ≥ 22 nếu chạy test trực tiếp).

```bash
cp backend/.env.example backend/.env
docker compose --env-file backend/.env -f backend/compose.yaml up -d --wait --build
curl -fsS http://127.0.0.1:3000/shops
```

PostgreSQL 16 tự chạy `backend/db/01-menu.sql` (tạo quán mẫu **Quán bún**, Bún riêu, Bún chả cá, kích cỡ, topping) và tự áp dụng toàn bộ `backend/migrations/*.sql` khi API khởi động.  
Không dùng `docker compose down -v` nếu muốn giữ lại đơn hàng và dữ liệu đã tạo.

### Tài khoản mẫu (seed)

- **Chủ quán:** `0900000001` / `BunDemo2026`
- **Khách hàng:** `0900000002` / `test1234` (mặc định có sẵn **500.000đ** trong ví ảo), hoặc đăng ký mới trực tiếp trong app.

## 2. Mở và chạy bằng Android Studio

1. Mở thư mục `android/` trong **Android Studio**.
2. Chọn cấu hình chạy **customer-app** và emulator (ví dụ Pixel 8 có Google APIs/Google Play để nhận FCM).
3. Mặc định bản `debug` gọi API tại `http://10.0.2.2:3000/` (trỏ tới `localhost:3000` trên máy host).
   - Nếu cài trên điện thoại thật cùng Wi-Fi, build bằng dòng lệnh:
     ```bash
     cd android
     ./gradlew -PcustomerApiUrl=http://<IP-LAPTOP>:3000/ :customer-app:assembleDebug
     ```
4. Lần đầu mở app, cấp quyền **Thông báo** (và quyền **Mạng cục bộ** trên Android 17 / API 37).

## 3. Chạy kiểm thử tự động

```bash
# Backend (24 test cases + TypeScript typecheck)
cd backend && node --test *.test.ts && npm run check

# Android unit tests
cd android && ./gradlew :customer-app:testDebugUnitTest :core:testDebugUnitTest
```

Xem chi tiết kiểm thử FCM, AhaMove staging, và smoke test luồng COD tại `third-party-setup.md` và `backend/README.md`.
