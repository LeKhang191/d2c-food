package vn.edu.d2cfb.core.format

import java.text.NumberFormat
import java.util.Locale

fun formatVnd(amount: Long): String =
    NumberFormat.getInstance(Locale.forLanguageTag("vi-VN")).format(amount) + "đ"