package com.deezi.revdex.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VinTest {
    // Well-known sample VINs with correct check digits.
    private val honda = "1HGCM82633A004352"   // 2003 Honda Accord
    private val tesla = "5YJ3E1EA2KF317000"   // 2019 Tesla Model 3

    @Test fun checkDigit() {
        assertTrue(Vin.isValid(honda))
        assertTrue(Vin.isValid(tesla))
        assertFalse(Vin.isValid("1HGCM82643A004352"))
        assertFalse(Vin.isValid("1HGCM8263"))
    }

    @Test fun ocrConfusions() {
        assertEquals(listOf(honda), Vin.findInText("VIN: 1HGCM8 2633A OO4352"))
        assertEquals(listOf(honda), Vin.findInText("junk\n1hgcm82633a004352 more"))
        assertTrue(Vin.findInText("NO VIN HERE 12345").isEmpty())
    }

    @Test fun barcode() {
        assertEquals(honda, Vin.fromBarcode("I$honda"))
        assertEquals(honda, Vin.fromBarcode(honda))
        assertNull(Vin.fromBarcode("HELLO"))
    }

    @Test fun modelYear() {
        assertEquals(2003, Vin.modelYear(honda))
        assertEquals(2019, Vin.modelYear(tesla))
        assertEquals("North America", Vin.region(honda))
    }
}
