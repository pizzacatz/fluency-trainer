package com.fluencytrainer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.math.pow

class CelerationTest {
    @Test fun formatsLikePtvalue() {
        assertEquals("×2", Celeration.format(2.0))
        assertEquals("×1.5", Celeration.format(1.5))
        assertEquals("÷2", Celeration.format(0.5))
        assertEquals("÷1.25", Celeration.format(0.8))
        assertEquals("×1", Celeration.format(1.0))
        assertEquals("—", Celeration.format(0.0))
    }

    @Test fun recoversExactWeeklyDoubling() {
        val xs = (0..20).map { it.toDouble() }
        val ys = xs.map { 10 * 2.0.pow(it / 7) }
        val fit = Celeration.fit(xs, ys)!!
        assertEquals(2.0, fit.weekly, 1e-9)
        assertEquals("×2", Celeration.format(fit.weekly))
    }

    @Test fun halvingIsDivide() {
        val xs = (0..14).map { it.toDouble() }
        val fit = Celeration.fit(xs, xs.map { 40 * 0.5.pow(it / 7) })!!
        assertEquals("÷2", Celeration.format(fit.weekly))
    }

    @Test fun needsThreeNonZeroPoints() {
        assertNull(Celeration.fit(listOf(0.0, 1.0), listOf(5.0, 6.0)))
        assertNull(Celeration.fit(listOf(0.0, 1.0, 2.0), listOf(5.0, 0.0, 6.0)))
        assertNotNull(Celeration.fit(listOf(0.0, 1.0, 2.0), listOf(5.0, 5.5, 6.0)))
    }

    @Test fun dailyKeepsBestTimingPerDay() {
        val zone: ZoneId = ZoneOffset.UTC
        fun at(d: Int, h: Int) = LocalDate.of(2026, 3, 1 + d).atStartOfDay(zone).plusHours(h.toLong()).toInstant().toEpochMilli()
        val s = listOf(
            Session(1, 1, at(0, 9), 20, 4, 60_000),
            Session(2, 1, at(0, 18), 25, 6, 60_000),
            Session(3, 1, at(2, 9), 30, 2, 60_000),
        )
        val days = Celeration.daily(s, zone)
        assertEquals(listOf(0, 2), days.map { it.day })
        assertEquals(25.0, days[0].correct, 1e-9)
        assertEquals(6.0, days[0].notYet, 1e-9)
        assertEquals(1.0, days[0].floor, 1e-9)
    }
}
