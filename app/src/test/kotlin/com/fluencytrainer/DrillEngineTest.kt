package com.fluencytrainer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class DrillEngineTest {
    private val cards = (1..100).map { Card("q$it", "a$it") }

    @Test fun fullMinuteCountsAndFrequency() {
        val e = DrillEngine(cards, random = Random(1))
        e.start(1_000)
        repeat(30) { e.mark(true, 1_000L + it * 1_000) }
        repeat(5) { e.mark(false, 31_000L + it * 1_000) }
        assertFalse(e.tick(60_999))
        assertTrue(e.tick(61_000))
        assertEquals(60_000, e.elapsedMs)
        assertEquals(30.0, e.correctPerMin, 1e-9)
        assertEquals(5.0, e.notYetPerMin, 1e-9)
        assertFalse(e.finishedDeckEarly)
    }

    @Test fun tapsAfterTimeAreIgnored() {
        val e = DrillEngine(cards)
        e.start(0)
        e.mark(true, 10_000)
        assertTrue(e.mark(true, 60_000))
        assertEquals(1, e.corrects)
        assertEquals(60_000, e.elapsedMs)
    }

    @Test fun finishingDeckEarlyScalesToPerMinute() {
        val e = DrillEngine(cards.take(10))
        e.start(0)
        repeat(9) { assertFalse(e.mark(true, (it + 1) * 2_000L)) }
        assertTrue(e.mark(false, 30_000))
        assertEquals(30_000, e.elapsedMs)
        assertEquals(18.0, e.correctPerMin, 1e-9) // 9 in half a minute
        assertEquals(2.0, e.notYetPerMin, 1e-9)
        assertTrue(e.finishedDeckEarly)
        assertNull(e.current)
    }

    @Test fun shufflesEachSession() {
        val a = DrillEngine(cards, random = Random(1)).current
        val orders = (2..6).map { DrillEngine(cards, random = Random(it)).current }
        assertTrue(orders.any { it != a })
        // Every card appears exactly once per pass.
        val e = DrillEngine(cards, random = Random(7)).also { it.start(0) }
        val seen = mutableListOf<Card>()
        while (e.current != null) { seen += e.current!!; e.mark(true, 1) }
        assertEquals(cards.toSet(), seen.toSet())
        assertNotEquals(cards, seen)
    }
}
