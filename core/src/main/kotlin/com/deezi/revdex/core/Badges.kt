package com.deezi.revdex.core

/**
 * Offline make/model guesser that reads the text on a car's badges (from on-device OCR).
 * It works best from behind, a few meters away, where the model name is printed on the trunk.
 * A model that is also an everyday word ("Pilot", "Edge") only counts when the make's name
 * is read too, so a street sign can't turn into a car.
 */
object Badges {
    data class Entry(val make: String, val model: String, val keys: List<String>, val needsMake: Boolean)

    data class Match(
        val make: String,
        val model: String?,
        val matchedText: String,
        /** 0..1, how sure the badge read is; not a measure of the car itself. */
        val confidence: Double,
    )

    /** Text that names a make, mapped to its proper name. */
    val MAKE_WORDS: Map<String, String> = linkedMapOf(
        "TOYOTA" to "Toyota", "HONDA" to "Honda", "FORD" to "Ford", "CHEVROLET" to "Chevrolet", "CHEVY" to "Chevrolet",
        "NISSAN" to "Nissan", "HYUNDAI" to "Hyundai", "KIA" to "Kia", "SUBARU" to "Subaru", "MAZDA" to "Mazda",
        "VOLKSWAGEN" to "Volkswagen", "BMW" to "BMW", "MERCEDES-BENZ" to "Mercedes-Benz", "MERCEDES" to "Mercedes-Benz",
        "AUDI" to "Audi", "LEXUS" to "Lexus", "TESLA" to "Tesla", "JEEP" to "Jeep", "DODGE" to "Dodge", "RAM" to "Ram",
        "GMC" to "GMC", "CADILLAC" to "Cadillac", "BUICK" to "Buick", "LINCOLN" to "Lincoln", "ACURA" to "Acura",
        "INFINITI" to "Infiniti", "VOLVO" to "Volvo", "PORSCHE" to "Porsche", "MITSUBISHI" to "Mitsubishi",
        "CHRYSLER" to "Chrysler", "GENESIS" to "Genesis", "MINI" to "MINI", "FIAT" to "Fiat", "JAGUAR" to "Jaguar",
        "LAND ROVER" to "Land Rover", "RANGE ROVER" to "Land Rover", "ALFA ROMEO" to "Alfa Romeo",
        "MASERATI" to "Maserati", "FERRARI" to "Ferrari", "LAMBORGHINI" to "Lamborghini", "BENTLEY" to "Bentley",
        "ROLLS-ROYCE" to "Rolls-Royce", "RIVIAN" to "Rivian", "LUCID" to "Lucid", "POLESTAR" to "Polestar",
        "PONTIAC" to "Pontiac", "SATURN" to "Saturn", "SCION" to "Scion", "HUMMER" to "Hummer",
    )

    private fun e(make: String, model: String, vararg extraKeys: String, needsMake: Boolean = false) =
        Entry(make, model, (listOf(model.uppercase()) + extraKeys).distinct(), needsMake)

    private fun nm(make: String, model: String, vararg extraKeys: String) = e(make, model, *extraKeys, needsMake = true)

    val ENTRIES: List<Entry> = listOf(
        // Toyota
        e("Toyota", "Camry"), e("Toyota", "Corolla"), e("Toyota", "RAV4"), e("Toyota", "Tacoma"), e("Toyota", "Tundra"),
        e("Toyota", "Highlander"), e("Toyota", "Grand Highlander"), e("Toyota", "4Runner"), e("Toyota", "Sienna"),
        e("Toyota", "Prius"), e("Toyota", "Avalon"), e("Toyota", "Sequoia"), e("Toyota", "Venza"),
        e("Toyota", "Corolla Cross"), e("Toyota", "Supra"), e("Toyota", "GR86"), e("Toyota", "C-HR", "CHR"),
        e("Toyota", "Land Cruiser"), e("Toyota", "bZ4X"), nm("Toyota", "Crown"), e("Toyota", "Yaris"),
        e("Toyota", "FJ Cruiser"), e("Toyota", "Solara"), nm("Toyota", "Matrix"),
        // Honda
        e("Honda", "Civic"), e("Honda", "Accord"), e("Honda", "CR-V", "CRV"), e("Honda", "HR-V", "HRV"),
        nm("Honda", "Pilot"), e("Honda", "Odyssey"), e("Honda", "Ridgeline"), nm("Honda", "Passport"),
        nm("Honda", "Fit"), nm("Honda", "Insight"), nm("Honda", "Element"), e("Honda", "Prelude"), e("Honda", "S2000"),
        e("Honda", "Prologue"),
        // Ford
        e("Ford", "F-150", "F150"), e("Ford", "F-250", "F250"), e("Ford", "F-350", "F350"), e("Ford", "Mustang"),
        e("Ford", "Explorer"), nm("Ford", "Escape"), e("Ford", "Expedition"), nm("Ford", "Edge"), e("Ford", "Ranger"),
        e("Ford", "Bronco"), e("Ford", "Bronco Sport"), e("Ford", "Maverick"), nm("Ford", "Fusion"), nm("Ford", "Focus"),
        e("Ford", "Fiesta"), e("Ford", "Taurus"), nm("Ford", "Transit"), e("Ford", "EcoSport"), nm("Ford", "Flex"),
        e("Ford", "Mustang Mach-E", "MACH-E", "MACH E"), e("Ford", "Excursion"),
        // Chevrolet
        e("Chevrolet", "Silverado"), e("Chevrolet", "Tahoe"), e("Chevrolet", "Suburban"), e("Chevrolet", "Equinox"),
        e("Chevrolet", "Traverse"), e("Chevrolet", "Malibu"), e("Chevrolet", "Impala"), e("Chevrolet", "Camaro"),
        e("Chevrolet", "Corvette"), nm("Chevrolet", "Colorado"), nm("Chevrolet", "Blazer"), e("Chevrolet", "TrailBlazer"),
        e("Chevrolet", "Trax"), e("Chevrolet", "Cruze"), nm("Chevrolet", "Spark"), nm("Chevrolet", "Sonic"),
        nm("Chevrolet", "Bolt"), e("Chevrolet", "Avalanche"), nm("Chevrolet", "Express"), e("Chevrolet", "Monte Carlo"),
        // GMC
        nm("GMC", "Sierra"), e("GMC", "Yukon"), e("GMC", "Acadia"), nm("GMC", "Terrain"), nm("GMC", "Canyon"),
        e("GMC", "Savana"), e("GMC", "Envoy"),
        // Dodge / Ram / Chrysler / Jeep
        e("Dodge", "Charger"), e("Dodge", "Challenger"), e("Dodge", "Durango"), e("Dodge", "Grand Caravan"),
        nm("Dodge", "Caravan"), nm("Dodge", "Journey"), nm("Dodge", "Dart"), nm("Dodge", "Hornet"), e("Dodge", "Viper"),
        nm("Ram", "1500"), nm("Ram", "2500"), nm("Ram", "3500"), e("Ram", "ProMaster", "PROMASTER"),
        e("Chrysler", "Pacifica"), nm("Chrysler", "300"), e("Chrysler", "Town & Country", "TOWN & COUNTRY", "TOWN AND COUNTRY"),
        nm("Chrysler", "Voyager"), nm("Chrysler", "200"),
        e("Jeep", "Wrangler"), e("Jeep", "Grand Cherokee"), e("Jeep", "Cherokee"), nm("Jeep", "Compass"),
        e("Jeep", "Renegade"), e("Jeep", "Gladiator"), nm("Jeep", "Patriot"), nm("Jeep", "Liberty"),
        e("Jeep", "Wagoneer"), e("Jeep", "Grand Wagoneer"),
        // Nissan / Infiniti
        e("Nissan", "Altima"), e("Nissan", "Sentra"), nm("Nissan", "Rogue"), e("Nissan", "Maxima"), e("Nissan", "Murano"),
        e("Nissan", "Pathfinder"), nm("Nissan", "Frontier"), nm("Nissan", "Titan"), e("Nissan", "Versa"),
        nm("Nissan", "Kicks"), nm("Nissan", "Armada"), nm("Nissan", "Leaf"), e("Nissan", "Juke"), e("Nissan", "370Z"),
        e("Nissan", "350Z"), e("Nissan", "Ariya"), nm("Nissan", "Quest"), e("Nissan", "Xterra"),
        e("Infiniti", "QX60"), e("Infiniti", "QX50"), e("Infiniti", "QX80"), nm("Infiniti", "Q50"), nm("Infiniti", "G37"),
        // Hyundai / Kia / Genesis
        e("Hyundai", "Elantra"), e("Hyundai", "Sonata"), e("Hyundai", "Tucson"), e("Hyundai", "Santa Fe"),
        e("Hyundai", "Palisade"), nm("Hyundai", "Kona"), nm("Hyundai", "Venue"), nm("Hyundai", "Accent"),
        e("Hyundai", "Ioniq", "IONIQ 5", "IONIQ 6"), e("Hyundai", "Santa Cruz"), e("Hyundai", "Veloster"),
        e("Kia", "Optima"), e("Kia", "Sorento"), e("Kia", "Sportage"), e("Kia", "Telluride"), nm("Kia", "Soul"),
        e("Kia", "Forte"), nm("Kia", "Rio"), e("Kia", "Seltos"), nm("Kia", "Carnival"), e("Kia", "Niro"),
        e("Kia", "Stinger"), nm("Kia", "K5"), nm("Kia", "EV6"), e("Kia", "Sedona"),
        nm("Genesis", "G70"), nm("Genesis", "G80"), nm("Genesis", "GV70"), nm("Genesis", "GV80"),
        // Subaru / Mazda
        e("Subaru", "Outback"), e("Subaru", "Forester"), e("Subaru", "Crosstrek"), e("Subaru", "Impreza"),
        nm("Subaru", "Legacy"), nm("Subaru", "Ascent"), e("Subaru", "WRX"), e("Subaru", "BRZ"),
        e("Mazda", "CX-5", "CX5"), e("Mazda", "CX-30", "CX30"), e("Mazda", "CX-9", "CX9"), e("Mazda", "CX-50", "CX50"),
        e("Mazda", "CX-90", "CX90"), e("Mazda", "MX-5 Miata", "MX-5", "MX5", "MIATA"), e("Mazda", "Mazda3", "MAZDA3", "MAZDA 3"),
        e("Mazda", "Mazda6", "MAZDA6", "MAZDA 6"),
        // Volkswagen
        e("Volkswagen", "Jetta"), e("Volkswagen", "Passat"), e("Volkswagen", "Tiguan"), nm("Volkswagen", "Atlas"),
        nm("Volkswagen", "Golf"), e("Volkswagen", "GTI"), nm("Volkswagen", "Beetle"), e("Volkswagen", "ID.4", "ID4"),
        nm("Volkswagen", "Taos"), e("Volkswagen", "Arteon"),
        // Luxury
        nm("BMW", "X1"), nm("BMW", "X3"), nm("BMW", "X5"), nm("BMW", "X7"), nm("BMW", "M3"), nm("BMW", "M4"),
        nm("Mercedes-Benz", "GLC"), nm("Mercedes-Benz", "GLE"), nm("Mercedes-Benz", "C-Class", "C300", "C 300"),
        nm("Mercedes-Benz", "E-Class", "E350", "E 350"), e("Mercedes-Benz", "Sprinter"),
        nm("Audi", "A4"), nm("Audi", "A6"), nm("Audi", "Q5"), nm("Audi", "Q7"), nm("Audi", "Q3"),
        nm("Lexus", "RX", "RX350", "RX 350", "RX450H", "RX 450H"), nm("Lexus", "ES", "ES350", "ES 350", "ES300H", "ES 300H"),
        nm("Lexus", "IS", "IS250", "IS 250", "IS350", "IS 350"), nm("Lexus", "GX", "GX460", "GX 460", "GX550", "GX 550"),
        nm("Lexus", "NX", "NX300", "NX 300", "NX350", "NX 350"), nm("Lexus", "LX", "LX570", "LX 570", "LX600", "LX 600"),
        e("Tesla", "Model 3", "MODEL 3"), e("Tesla", "Model Y", "MODEL Y"), e("Tesla", "Model S", "MODEL S"),
        e("Tesla", "Model X", "MODEL X"), e("Tesla", "Cybertruck"),
        e("Acura", "MDX"), e("Acura", "RDX"), e("Acura", "TLX"), e("Acura", "ILX"), e("Acura", "Integra"), nm("Acura", "TSX"),
        e("Cadillac", "Escalade"), e("Cadillac", "XT5"), e("Cadillac", "XT4"), e("Cadillac", "XT6"), nm("Cadillac", "CTS"),
        nm("Cadillac", "ATS"), nm("Cadillac", "CT5"), nm("Cadillac", "CT4"), e("Cadillac", "Lyriq"),
        nm("Buick", "Enclave"), nm("Buick", "Encore"), e("Buick", "LaCrosse"), nm("Buick", "Regal"), nm("Buick", "Envision"),
        nm("Lincoln", "Navigator"), nm("Lincoln", "Aviator"), e("Lincoln", "Nautilus"), nm("Lincoln", "Corsair"),
        e("Lincoln", "MKZ"), e("Lincoln", "MKX"),
        e("Mitsubishi", "Outlander"), nm("Mitsubishi", "Eclipse Cross", "ECLIPSE CROSS"), nm("Mitsubishi", "Lancer"),
        nm("Mitsubishi", "Mirage"),
        e("Volvo", "XC90"), e("Volvo", "XC60"), e("Volvo", "XC40"), nm("Volvo", "S60"),
        e("Porsche", "Cayenne"), e("Porsche", "Macan"), e("Porsche", "Panamera"), nm("Porsche", "911"), e("Porsche", "Taycan"),
        e("Pontiac", "Grand Prix"), nm("Pontiac", "G6"), nm("Pontiac", "Vibe"), e("Pontiac", "Firebird"), e("Pontiac", "Trans Am"),
        nm("MINI", "Cooper"), e("Land Rover", "Defender"), nm("Land Rover", "Discovery"), e("Rivian", "R1T"), e("Rivian", "R1S"),
    )

    /** Cleans one OCR line to upper-case words joined by single spaces. */
    fun clean(text: String): String = text.uppercase()
        .replace(Regex("[^A-Z0-9&.\\- ]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    private fun containsKey(haystack: String, key: String): Boolean {
        val pattern = Regex("(^|[^A-Z0-9])" + Regex.escape(key) + "($|[^A-Z0-9])")
        return pattern.containsMatchIn(haystack)
    }

    /** Make names read anywhere in the text. */
    fun makesIn(text: String): Set<String> {
        val h = clean(text)
        return MAKE_WORDS.filterKeys { containsKey(h, it) }.values.toSet()
    }

    /**
     * Best guess for one frame's text. Longer, more specific keys win
     * (so "GRAND CHEROKEE" beats "CHEROKEE", "BRONCO SPORT" beats "BRONCO").
     */
    fun match(text: String): Match? {
        val h = clean(text)
        if (h.isEmpty()) return null
        val makes = makesIn(h)
        var best: Pair<Entry, String>? = null
        for (entry in ENTRIES) {
            for (key in entry.keys) {
                if (key.length < 2 || !containsKey(h, key)) continue
                if (entry.needsMake && entry.make !in makes) continue
                if (best == null || key.length > best.second.length) best = entry to key
            }
        }
        if (best != null) {
            val (entry, key) = best
            val makeSeen = entry.make in makes
            val conf = when {
                makeSeen -> 0.9
                key.length >= 6 -> 0.75
                else -> 0.6
            }
            return Match(entry.make, entry.model, key, conf)
        }
        // Make alone (e.g. "TOYOTA" on a tailgate): model unknown.
        val make = makes.firstOrNull() ?: return null
        return Match(make, null, MAKE_WORDS.entries.first { it.value == make && containsKey(h, it.key) }.key, 0.5)
    }

    /**
     * Combines reads from several frames. The same answer read in more frames raises
     * confidence; a lone read in one frame is held back a little.
     */
    fun vote(matches: List<Match>): Match? {
        if (matches.isEmpty()) return null
        val groups = matches.groupBy { it.make to it.model }
        val (key, list) = groups.maxWith(compareBy<Map.Entry<Pair<String, String?>, List<Match>>>(
            { e -> if (e.key.second != null) 1 else 0 }, { e -> e.value.size }, { e -> e.value.maxOf { it.confidence } },
        ))
        val top = list.maxBy { it.confidence }
        // A make-only read in another frame that agrees with the model's make counts as seeing the make.
        val makeAgrees = key.second != null && matches.any { it.model == null && it.make == key.first }
        val base = if (makeAgrees) maxOf(top.confidence, 0.85) else top.confidence
        val agreement = list.size.toDouble() / matches.size
        val seenBoost = (list.size - 1).coerceAtMost(3) * 0.03
        val conf = (base * (0.85 + 0.15 * agreement) + seenBoost).coerceAtMost(0.97)
        return Match(key.first, key.second, top.matchedText, conf)
    }
}
