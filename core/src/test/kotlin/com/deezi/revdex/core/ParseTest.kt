package com.deezi.revdex.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ParseTest {
    @Test fun vinDecode() {
        val body = """{"Count":1,"Results":[{"Make":"HONDA","Model":"Accord","ModelYear":"2003","Trim":"EX-V6",
            "BodyClass":"Coupe","DisplacementL":"3.0","EngineCylinders":"6","FuelTypePrimary":"Gasoline",
            "DriveType":"","PlantCountry":"UNITED STATES (USA)","ErrorCode":"0","ErrorText":"0 - VIN decoded clean."}]}"""
        val d = Nhtsa.parseVinDecode("1HGCM82633A004352", body)
        assertEquals("Honda", d.make); assertEquals(2003, d.year); assertEquals("3.0L 6-cyl", d.engine)
        assertEquals("2003 Honda Accord EX-V6", d.summary)
    }

    @Test fun recalls() {
        val body = """{"Count":2,"results":[{"NHTSACampaignNumber":"19V182000","Component":"AIR BAGS","Summary":"S",
            "Consequence":"C","Remedy":"R","ReportReceivedDate":"07/03/2019"},{"NHTSACampaignNumber":"19V182000"}]}"""
        val r = Nhtsa.parseRecalls(body)
        assertEquals(1, r.size); assertEquals("AIR BAGS", r[0].component)
    }

    @Test fun aiReply() {
        val r = AiIdentify.parse("Sure! ```json\n{\"is_vehicle\":true,\"make\":\"TOYOTA\",\"model\":\"Sienna\",\"year_from\":2011,\"year_to\":2020,\"trim\":null,\"body\":\"Minivan\",\"color\":\"gray\",\"confidence\":0.82,\"notes\":\"grille\"}\n```")
        assertEquals("Toyota", r.make); assertEquals("2011–2020", r.yearText); assertTrue(r.isVehicle)
        assertEquals(0.82, r.confidence, 0.001)
    }
}
