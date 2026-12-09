package com.campus.network.feature.hub.market

import com.campus.network.core.model.MarketItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MarketFormattersTest {

    private fun sampleItem(
        id: String,
        price: Double,
        sellerUserId: String = "u1",
        status: String = "ACTIVE"
    ) = MarketItem(
        id = id,
        title = "Item $id",
        price = price,
        currency = "KES",
        category = "Electronics",
        condition = "Good",
        sellerName = "Student",
        sellerUserId = sellerUserId,
        campusHallLocation = "Hall A",
        timestampMs = 1_000L,
        pickupSpotName = "Gate A",
        pickupSecurityLevel = "High",
        pickupLatitude = 0.0,
        pickupLongitude = 0.0,
        pickupTiming = "Today",
        payoutMethod = "M-Pesa",
        status = status
    )

    @Test
    fun formatKes_formatsSwahiliKenyaCurrencyWithoutFraction() {
        assertEquals("KSh 0", formatKes(0.0))
        assertEquals("KSh 250", formatKes(250.0))
        assertEquals("KSh 1,500", formatKes(1500.0))
        assertEquals("USD 45", formatKes(45.0, currency = "usd"))
    }

    @Test
    fun formatCountdown_formatsTabularMinutesAndSeconds() {
        assertEquals("00:44:26", formatCountdown(44 * 60 + 26))
        assertEquals("00:00:00", formatCountdown(0))
        assertEquals("00:60:00", formatCountdown(3600))
    }

    @Test
    fun computeUserActiveListingTotal_excludesSoldAndOtherSellers() {
        val items = listOf(
            sampleItem("1", 500.0, sellerUserId = "lincoln", status = "ACTIVE"),
            sampleItem("2", 1200.0, sellerUserId = "lincoln", status = "RESERVED"),
            sampleItem("3", 900.0, sellerUserId = "lincoln", status = "SOLD"),
            sampleItem("4", 300.0, sellerUserId = "other", status = "ACTIVE")
        )

        val (total, count) = computeUserActiveListingTotal(items, "LINCOLN")
        assertEquals(1700.0, total, 0.01)
        assertEquals(2, count)

        val (emptyTotal, emptyCount) = computeUserActiveListingTotal(items, "")
        assertEquals(0.0, emptyTotal, 0.01)
        assertEquals(0, emptyCount)
    }

    @Test
    fun selectFlashDealItem_picksLowestActiveAndIgnoresSoldOrReserved() {
        assertNull(selectFlashDealItem(emptyList()))

        val items = listOf(
            sampleItem("sold_cheap", 10.0, status = "SOLD"),
            sampleItem("reserved_cheap", 20.0, status = "RESERVED"),
            sampleItem("active_mid", 250.0, status = "ACTIVE"),
            sampleItem("active_low", 99.0, status = "ACTIVE")
        )

        val selected = selectFlashDealItem(items)
        assertEquals("active_low", selected?.id)
    }
}
