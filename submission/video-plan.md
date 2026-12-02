# Kịch bản 13 video demo (mỗi video tối đa 2 phút)

Quay hai emulator cạnh nhau cho luồng khách/quán. Che API key, webhook secret, token, địa chỉ/số điện thoại thật. Mỗi clip: 5 giây nêu mục tiêu, 60–90 giây thao tác, 10 giây kết quả.

| # | Cảnh quay và bằng chứng cần thấy | Trạng thái |
|---|---|---|
| 1 | Quán tạo nhóm, tạo món trong nhóm; khách tải menu thấy món | Có source, cần quay |
| 2 | Khách chọn đúng một size, chọn nhiều topping, tổng giá đổi | Có source, cần quay |
| 3 | Quán tạo voucher %, cố định; khách thử điều kiện tối thiểu/hạn/lượt | Có source, cần quay |
| 4 | Thêm cùng món với ghi chú khác nhau, giỏ có hai dòng | Có source, cần quay |
| 5 | Nhập địa chỉ đầy đủ, báo giá AhaMove staging thay đổi theo khoảng cách | Chờ mobile + HTTPS + thử staging |
| 6 | Hiện tiền món, giảm giá, phí ship và tổng; voucher không trừ ship | Có source, cần quay |
| 7 | Khách đặt COD; quán nhận chuông/FCM, xác nhận; khách nhận thông báo | FCM hai chiều đã thử, cần quay |
| 8 | Màn quán làm nổi bật ghi chú “không cay/dị ứng” | Có source, cần quay |
| 9 | Quán từ chối, khách thấy lý do và hoàn tiền giả lập | Có source, cần quay |
| 10 | Quán chuyển mở/bận/đóng, chỉnh lịch thường/ngày đặc biệt | Có source, cần quay |
| 11 | Quán gọi shipper, portal staging có mã đơn, app thấy tài xế | Chờ thử AhaMove staging |
| 12 | Order simulator đổi trạng thái; app khách nhận push đến COMPLETED | Chờ HTTPS webhook + thử staging |
| 13 | Khách đánh giá đơn hoàn thành, đặt lại giỏ từ đơn cũ | Có source, cần quay |

Đánh dấu clip hoàn tất và ghi tên người phụ trách sau khi quay. Với clip 5/11/12 nếu đối tác chưa chạy, ghi rõ DEMO trong video và báo cáo; không trình bày như đã tích hợp thực tế.
