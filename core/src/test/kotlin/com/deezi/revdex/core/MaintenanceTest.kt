package com.deezi.revdex.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MaintenanceTest {
    private val day = 86_400_000L
    private val t0 = 1_700_000_000_000L

    @Test fun pace() {
        val r = listOf(Reading(t0, 10_000), Reading(t0 + 10 * day, 10_400))
        assertEquals(40.0, Mileage.milesPerDay(r)!!, 0.01)
        assertEquals(10_800, Mileage.estimate(r, t0 + 20 * day))
        assertNull(Mileage.milesPerDay(listOf(Reading(t0, 1), Reading(t0 + day, 50))))
    }

    @Test fun dueByMiles() {
        val d = Due.compute(5000, 6, 10_000, t0, 14_700, t0 + 30 * day)
        assertEquals(DueStatus.SOON, d.status); assertEquals(15_000, d.dueMiles); assertEquals(300, d.milesLeft)
        assertEquals(DueStatus.OVERDUE, Due.compute(5000, 6, 10_000, t0, 15_001, t0 + day).status)
        assertEquals(DueStatus.OK, Due.compute(5000, 6, 10_000, t0, 11_000, t0 + day).status)
    }

    @Test fun dueByDate() {
        assertEquals(DueStatus.OVERDUE, Due.compute(null, 6, null, t0, null, t0 + 200 * day).status)
        assertEquals(DueStatus.UNKNOWN, Due.compute(5000, 6, null, null, 1000, t0).status)
    }

    @Test fun health() {
        assertEquals(75, Due.healthScore(listOf(DueStatus.OVERDUE, DueStatus.SOON, DueStatus.SOON, DueStatus.OK)))
    }
}
