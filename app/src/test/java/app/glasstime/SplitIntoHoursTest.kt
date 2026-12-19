package app.glasstime

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class SplitIntoHoursTest {
    private val utc = ZoneId.of("UTC")
    private fun ms(h: Int, m: Int) = ZonedDateTime.of(2026, 12, 1, h, m, 0, 0, utc).toInstant().toEpochMilli()

    @Test fun splitsAcrossHourBoundary() {
        val hrs = LongArray(24)
        splitIntoHours(ms(10, 50), ms(11, 20), utc, hrs)
        assertEquals(10 * 60_000L, hrs[10])
        assertEquals(20 * 60_000L, hrs[11])
        assertEquals(30 * 60_000L, hrs.sum())
    }

    @Test fun withinSingleHour() {
        val hrs = LongArray(24)
        splitIntoHours(ms(7, 5), ms(7, 35), utc, hrs)
        assertEquals(30 * 60_000L, hrs[7])
    }

    @Test fun spansSeveralHours() {
        val hrs = LongArray(24)
        splitIntoHours(ms(1, 30), ms(4, 15), utc, hrs)
        assertEquals(30 * 60_000L, hrs[1]); assertEquals(60 * 60_000L, hrs[2])
        assertEquals(60 * 60_000L, hrs[3]); assertEquals(15 * 60_000L, hrs[4])
    }
}
