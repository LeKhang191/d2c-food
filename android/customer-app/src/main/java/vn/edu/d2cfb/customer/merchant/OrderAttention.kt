package vn.edu.d2cfb.customer.merchant

import java.time.Duration
import java.time.Instant

internal fun isDeliveryOverdue(status: String, startedAt: String?, minutes: Int,
    now: Instant = Instant.now()): Boolean {
    if (status !in setOf("SEARCHING_DRIVER", "DRIVER_ASSIGNED", "DRIVER_ARRIVED", "PICKED_UP", "DELIVERING")) {
        return false
    }
    if (startedAt == null) return false
    val started = runCatching { Instant.parse(startedAt) }.getOrNull() ?: return false
    return Duration.between(started, now) >= Duration.ofMinutes(minutes.toLong())
}
