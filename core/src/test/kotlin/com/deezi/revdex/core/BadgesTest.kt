package com.deezi.revdex.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BadgesTest {
    @Test fun readsTrunkBadge() {
        val m = Badges.match("CAMRY\nHYBRID")!!
        assertEquals("Toyota", m.make); assertEquals("Camry", m.model)
    }

    @Test fun longerKeyWins() {
        assertEquals("Grand Cherokee", Badges.match("Jeep GRAND CHEROKEE")!!.model)
        assertEquals("Bronco Sport", Badges.match("BRONCO SPORT")!!.model)
        assertEquals("F-150", Badges.match("F-150 XLT")!!.model)
    }

    @Test fun everydayWordsNeedTheMake() {
        assertNull(Badges.match("PILOT PARKING ONLY"))
        assertNull(Badges.match("ICE IS COLD"))
        assertEquals("Pilot", Badges.match("HONDA PILOT")!!.model)
        assertEquals("ES", Badges.match("LEXUS ES 350")!!.model)
    }

    @Test fun makeOnly() {
        val m = Badges.match("TOYOTA")!!
        assertEquals("Toyota", m.make); assertNull(m.model)
    }

    @Test fun voting() {
        val reads = listOf(Badges.match("CAMRY")!!, Badges.match("CAMRY")!!, Badges.match("TOYOTA")!!)
        val v = Badges.vote(reads)!!
        assertEquals("Camry", v.model)
        assertTrue(v.confidence > 0.7)
    }
}
