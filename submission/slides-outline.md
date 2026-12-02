# D2C Food — dàn ý 11 slide

1. **Tên đồ án và nhóm:** mục tiêu đặt món trực tiếp, điều phối shipper; điền tên và MSSV.
2. **Đề bài và phạm vi:** 5 nhóm yêu cầu của PDF; đánh dấu phần DEMO và staging.
3. **Kiến trúc:** một APK Compose → Retrofit → Node API → PostgreSQL; FCM và AhaMove ở phía server.
4. **Mô hình dữ liệu:** users/shops, menu, voucher, quote, order, delivery, event, review.
5. **Thực đơn và giỏ:** size bắt buộc, topping tùy chọn, giỏ tách theo ghi chú/tùy chọn.
6. **Voucher và tính tiền:** tiền món + topping − voucher + phí ship; voucher không trừ phí ship.
7. **Luồng COD:** quote → order PENDING → quán nhận/từ chối → bếp → gọi shipper.
8. **Theo dõi/FCM:** Pixel 8 đã nhận thông báo đơn mới ở quán và thông báo quán xác nhận ở khách; push lý do từ chối chờ thử APK 1.7.
9. **AhaMove staging:** token, estimate, create, webhook, chống trùng; chưa bật vì thiếu mobile/HTTPS.
10. **Kiểm thử:** 10/10 bộ test backend, smoke test API COD → COMPLETED → đánh giá → đặt lại đơn đã PASS; các ca Android/Pixel đã quay hoặc còn chờ.
11. **Giới hạn và kết luận:** thanh toán demo, geocoding, đối soát, thiếu biển số trong callback; kế hoạch hoàn thiện.

Thay dàn ý bằng slide thực tế sau khi có ảnh chụp màn hình và bảng phân công từ lịch sử Git. Không ghi “đã test AhaMove” trước khi có đơn staging/callback trong portal.
