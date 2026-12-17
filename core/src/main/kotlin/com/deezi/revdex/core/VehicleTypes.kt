package com.deezi.revdex.core

/**
 * Turns the on-device image classifier's labels (the 1,000 ImageNet classes) into a vehicle type.
 * ImageNet knows kinds of vehicles (ambulance, pickup, minivan…) but not makes or models, and it has
 * no "sedan" class: ordinary cars spread across sports car / cab / convertible / station wagon, so a
 * weak read among those is reported as just "Car".
 */
object VehicleTypes {
    private val TYPES = linkedMapOf(
        "ambulance" to "Ambulance",
        "police van" to "Police vehicle",
        "fire engine" to "Fire truck",
        "school bus" to "School bus",
        "minibus" to "Passenger van / minibus",
        "minivan" to "Minivan",
        "pickup" to "Pickup truck",
        "jeep" to "SUV / off-roader",
        "sports car" to "Sports car",
        "convertible" to "Convertible",
        "cab" to "Taxi",
        "limousine" to "Limousine",
        "beach wagon" to "Station wagon / hatchback",
        "racer" to "Race car",
        "model t" to "Antique car",
        "moving van" to "Box truck / moving van",
        "garbage truck" to "Garbage truck",
        "tow truck" to "Tow truck",
        "trailer truck" to "Semi truck",
        "recreational vehicle" to "RV / motorhome",
        "trolleybus" to "Bus",
        "golfcart" to "Golf cart",
        "go-kart" to "Go-kart",
        "moped" to "Moped",
        "motor scooter" to "Motor scooter",
        "snowplow" to "Snowplow",
        "tractor" to "Tractor",
        "forklift" to "Forklift",
        "tank" to "Military vehicle",
    )

    /** Classes that only say "a car is here" (parts of a car), counted toward Car. */
    private val CAR_PARTS = setOf("car wheel", "grille", "car mirror", "disc brake", "hubcap", "tow truck")

    /** Ordinary passenger cars that ImageNet splits into look-alike classes. */
    private val PASSENGER = setOf("sports car", "cab", "convertible", "beach wagon", "racer", "limousine")

    data class Guess(val type: String, val confidence: Double, val raw: String)

    fun isVehicleLabel(label: String): Boolean = label.lowercase().let { it in TYPES || it in CAR_PARTS }

    /**
     * @param scores label -> summed score across frames, divided by the frame count (so 0..1).
     */
    fun classify(scores: Map<String, Double>): Guess? {
        val norm = scores.mapKeys { it.key.lowercase() }
        val typed = norm.filterKeys { it in TYPES }
        val parts = norm.filterKeys { it in CAR_PARTS && it !in TYPES }.values.sum()
        val best = typed.maxByOrNull { it.value }
        if (best == null) return if (parts >= 0.15) Guess("Car", parts.coerceAtMost(0.6), "parts") else null
        if (best.value < 0.08 && parts < 0.15) return null
        if (best.key in PASSENGER) {
            val passenger = typed.filterKeys { it in PASSENGER }.values.sum() + parts * 0.5
            // A clear sports car or limo stays itself; otherwise it's an ordinary car.
            return if (best.value >= 0.45) Guess(TYPES.getValue(best.key), best.value, best.key)
            else Guess("Car", passenger.coerceAtMost(0.9), best.key)
        }
        return Guess(TYPES.getValue(best.key), best.value.coerceAtMost(0.97), best.key)
    }
}
