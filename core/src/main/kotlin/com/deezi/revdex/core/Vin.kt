package com.deezi.revdex.core

/**
 * VIN helpers: cleaning OCR/barcode output, the North American check digit (position 9),
 * and the model-year code (position 10).
 */
object Vin {
    private const val VALID = "ABCDEFGHJKLMNPRSTUVWXYZ0123456789"
    private val WEIGHTS = intArrayOf(8, 7, 6, 5, 4, 3, 2, 10, 0, 9, 8, 7, 6, 5, 4, 3, 2)
    private val VIN_REGEX = Regex("[A-HJ-NPR-Z0-9]{17}")

    private fun value(c: Char): Int = when (c) {
        in '0'..'9' -> c - '0'
        'A', 'J' -> 1
        'B', 'K', 'S' -> 2
        'C', 'L', 'T' -> 3
        'D', 'M', 'U' -> 4
        'E', 'N', 'V' -> 5
        'F', 'W' -> 6
        'G', 'P', 'X' -> 7
        'H', 'Y' -> 8
        'R', 'Z' -> 9
        else -> -1
    }

    /** Upper-cases, drops separators and maps letters a VIN can't contain (I, O, Q) to the digits OCR confuses them with. */
    fun normalize(raw: String): String = raw.uppercase()
        .filter { it.isLetterOrDigit() }
        .map {
            when (it) {
                'O', 'Q' -> '0'
                'I' -> '1'
                else -> it
            }
        }
        .joinToString("")

    fun hasValidChars(vin: String): Boolean = vin.length == 17 && vin.all { it in VALID }

    fun checkDigit(vin: String): Char? {
        if (!hasValidChars(vin)) return null
        var sum = 0
        for (i in 0 until 17) sum += value(vin[i]) * WEIGHTS[i]
        val r = sum % 11
        return if (r == 10) 'X' else ('0' + r)
    }

    /** True when the characters are legal and the check digit matches (required on 1981+ North American vehicles). */
    fun isValid(vin: String): Boolean = hasValidChars(vin) && checkDigit(vin) == vin[8]

    /**
     * Barcode payloads: Code 39 VIN labels often start with an "I" (import) or carry
     * extra fields. Returns the first check-digit-valid VIN inside, if any.
     */
    fun fromBarcode(raw: String): String? {
        val up = raw.uppercase().trim()
        if (up.length == 18 && up.startsWith("I") && isValid(up.substring(1))) return up.substring(1)
        if (isValid(up)) return up
        return VIN_REGEX.findAll(up).map { it.value }.firstOrNull { isValid(it) }
    }

    /**
     * Finds check-digit-valid VINs in OCR text. A VIN is often split into groups by spaces
     * and read with O/I/Q, so runs of neighbouring words are joined and tested when they come
     * to exactly 17 characters. Only if nothing turns up are 17-character windows inside
     * longer words tried, since a random window passes the check digit 1 time in 11.
     */
    fun findInText(text: String): List<String> {
        val exact = LinkedHashSet<String>()
        val longWords = ArrayList<String>()
        for (line in text.lines()) {
            val words = line.uppercase().split(Regex("[\\s:#]+"))
                .filter { it.isNotBlank() && it != "VIN" && it != "NO" && it != "NO." }
                .map { normalize(it) }
                .filter { it.isNotEmpty() }
            for (i in words.indices) {
                var joined = ""
                for (j in i until words.size) {
                    joined += words[j]
                    if (joined.length > 17) break
                    if (joined.length == 17 && isValid(joined)) exact += joined
                }
                if (words[i].length > 17) longWords += words[i]
            }
        }
        if (exact.isNotEmpty()) return exact.toList()
        val windows = LinkedHashSet<String>()
        for (w in longWords) {
            val stripped = w.removePrefix("V1N")
            if (stripped.length >= 17 && isValid(stripped.take(17))) { windows += stripped.take(17); continue }
            for (i in 0..w.length - 17) w.substring(i, i + 17).let { if (isValid(it)) windows += it }
        }
        return windows.toList()
    }

    /**
     * Model year from position 10. Codes repeat every 30 years; for cars and light trucks,
     * a letter in position 7 means the 2010-2039 cycle and a digit means 1980-2009.
     */
    fun modelYear(vin: String): Int? {
        if (!hasValidChars(vin)) return null
        val codes = "ABCDEFGHJKLMNPRSTVWXY123456789"
        val idx = codes.indexOf(vin[9])
        if (idx < 0) return null
        val base = 1980 + idx
        return if (vin[6].isLetter()) base + 30 else base
    }

    /** Rough region from the first character (World Manufacturer Identifier). */
    fun region(vin: String): String? = when (vin.firstOrNull()) {
        in '1'..'5' -> "North America"
        in '6'..'7' -> "Oceania"
        in '8'..'9' -> "South America"
        in 'A'..'H' -> "Africa"
        in 'J'..'R' -> "Asia"
        in 'S'..'Z' -> "Europe"
        else -> null
    }
}
