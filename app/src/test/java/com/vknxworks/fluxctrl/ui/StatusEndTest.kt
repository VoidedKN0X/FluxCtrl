package com.vknxworks.fluxctrl.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class StatusEndTest {
    private val zone = ZoneId.of("Europe/Brussels")
    private fun ms(day: Int, h: Int, m: Int) = ZonedDateTime.of(2026, 3, day, h, m, 0, 0, zone).toInstant().toEpochMilli()

    @Test
    fun whenAStatusGoesAway() {
        val now = ms(28, 20, 15)
        assertEquals(0L, Times.statusEnd(0, now, 5L, zone))
        assertEquals(now + 30 * 60_000L, Times.statusEnd(30, now, 5L, zone))
        assertEquals(now + 240 * 60_000L, Times.statusEnd(240, now, 5L, zone))
    }

    @Test
    fun todayEndsAtMidnight() {
        assertEquals(ms(29, 0, 0), Times.statusEnd(Times.TODAY, ms(28, 20, 15), 0L, zone))
        // The night the clock goes forward: 23 hours.
        assertEquals(ms(30, 0, 0), Times.statusEnd(Times.TODAY, ms(29, 0, 0), 0L, zone))
        assertEquals(23 * 3_600_000L, ms(30, 0, 0) - ms(29, 0, 0))
    }

    @Test
    fun anEndThatWasSetStays() = assertEquals(1234L, Times.statusEnd(Times.KEPT, ms(28, 20, 15), 1234L, zone))
}
