package vn.edu.d2cfb.customer.merchant

import java.time.Instant
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OrderAttentionTest {
    private val now = Instant.parse("2026-12-02T10:00:00Z")

    @Test fun highlightsOnlyActiveDeliveriesBeyondThreshold() {
        assertTrue(isDeliveryOverdue("DELIVERING", "2026-12-02T09:14:00Z", 45, now))
        assertFalse(isDeliveryOverdue("DELIVERING", "2026-12-02T09:16:00Z", 45, now))
        assertFalse(isDeliveryOverdue("COMPLETED", "2026-12-02T08:00:00Z", 45, now))
        assertFalse(isDeliveryOverdue("DELIVERING", null, 45, now))
    }
}
