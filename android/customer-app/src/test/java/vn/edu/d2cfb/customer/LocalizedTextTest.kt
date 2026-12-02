package vn.edu.d2cfb.customer

import org.junit.Assert.assertEquals
import org.junit.Test

class LocalizedTextTest {
    @Test fun staticAndDynamicTextFollowSelectedLanguage() {
        assertEquals("Settings", localizedUi("Cài đặt", "EN"))
        assertEquals("Reject order 123", localizedUi("Từ chối đơn 123", "EN"))
        assertEquals("Status: Delivered", localizedUi("Trạng thái: Giao thành công", "EN"))
        assertEquals("DELIVERY OVER 45 MIN · CHECK DRIVER",
            localizedUi("GIAO LÂU QUÁ 45 PHÚT · KIỂM TRA TÀI XẾ", "EN"))
        assertEquals("Edit dish Bún riêu", localizedUi("Sửa món Bún riêu", "EN"))
        assertEquals("Edit category Món chính", localizedUi("Sửa nhóm Món chính", "EN"))
        assertEquals("Call driver", localizedUi("Gọi tài xế", "EN"))
        assertEquals("View details", localizedUi("Xem chi tiết", "EN"))
        assertEquals("Already used 2 times; the limit cannot be lower.",
            localizedUi("Đã dùng 2 lượt; không thể đặt tối đa thấp hơn.", "EN"))
        assertEquals("Từ chối đơn 123", localizedUi("Từ chối đơn 123", "VN"))
        assertEquals("Quán bún", localizedUi("Quán bún", "EN"))
    }
}
