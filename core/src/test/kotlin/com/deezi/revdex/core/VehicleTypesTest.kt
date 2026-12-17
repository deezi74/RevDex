package com.deezi.revdex.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VehicleTypesTest {
    @Test fun ambulance() = assertEquals("Ambulance", VehicleTypes.classify(mapOf("ambulance" to 0.7, "moving van" to 0.1))!!.type)
    @Test fun ordinaryCar() = assertEquals("Car", VehicleTypes.classify(mapOf("cab" to 0.2, "sports car" to 0.18, "car wheel" to 0.2))!!.type)
    @Test fun clearSportsCar() = assertEquals("Sports car", VehicleTypes.classify(mapOf("sports car" to 0.8))!!.type)
    @Test fun pickup() = assertEquals("Pickup truck", VehicleTypes.classify(mapOf("Pickup" to 0.5))!!.type)
    @Test fun notAVehicle() = assertNull(VehicleTypes.classify(mapOf("golden retriever" to 0.9)))
}
