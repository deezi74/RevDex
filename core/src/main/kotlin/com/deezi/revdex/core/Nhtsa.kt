package com.deezi.revdex.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.net.URLEncoder

/** Free U.S. government data: vPIC VIN decoding and the NHTSA recalls API. No key needed. */
object Nhtsa {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    data class VinDecode(
        val vin: String,
        val year: Int?,
        val make: String?,
        val model: String?,
        val trim: String?,
        val bodyClass: String?,
        val engine: String?,
        val fuel: String?,
        val drive: String?,
        val transmission: String?,
        val doors: String?,
        val vehicleType: String?,
        val manufacturer: String?,
        val plant: String?,
        /** vPIC's own error code; "0" means a clean decode. */
        val errorCode: String?,
        val errorText: String?,
    ) {
        val ok: Boolean get() = !make.isNullOrBlank()
        val summary: String get() = listOfNotNull(year?.toString(), make, model, trim).joinToString(" ")
    }

    data class Recall(
        val campaign: String,
        val component: String,
        val summary: String,
        val consequence: String,
        val remedy: String,
        val reportDate: String,
    )

    private fun JsonObject.str(key: String): String? {
        val k = keys.firstOrNull { it.equals(key, ignoreCase = true) } ?: return null
        val v = (this[k] as? JsonPrimitive)?.contentOrNull?.trim()
        return v?.takeIf { it.isNotEmpty() && !it.equals("Not Applicable", true) && it != "null" }
    }

    private fun JsonElement.arr(key: String): JsonArray? {
        val o = this as? JsonObject ?: return null
        val k = o.keys.firstOrNull { it.equals(key, ignoreCase = true) } ?: return null
        return o[k] as? JsonArray
    }

    fun parseVinDecode(vin: String, body: String): VinDecode {
        val r = json.parseToJsonElement(body).arr("Results")?.firstOrNull() as? JsonObject ?: JsonObject(emptyMap())
        val liters = r.str("DisplacementL")?.toDoubleOrNull()
        val cyl = r.str("EngineCylinders")
        val engine = listOfNotNull(
            liters?.let { String.format(java.util.Locale.US, "%.1fL", it) },
            cyl?.let { "$it-cyl" },
            r.str("EngineConfiguration"),
            r.str("ElectrificationLevel"),
        ).joinToString(" ").ifBlank { null }
        val plant = listOfNotNull(r.str("PlantCity"), r.str("PlantState"), r.str("PlantCountry")).joinToString(", ").ifBlank { null }
        return VinDecode(
            vin = vin,
            year = r.str("ModelYear")?.toIntOrNull(),
            make = r.str("Make")?.let(::titleCase),
            model = r.str("Model"),
            trim = r.str("Trim") ?: r.str("Series"),
            bodyClass = r.str("BodyClass"),
            engine = engine,
            fuel = r.str("FuelTypePrimary"),
            drive = r.str("DriveType"),
            transmission = r.str("TransmissionStyle"),
            doors = r.str("Doors"),
            vehicleType = r.str("VehicleType"),
            manufacturer = r.str("Manufacturer"),
            plant = plant,
            errorCode = r.str("ErrorCode"),
            errorText = r.str("ErrorText"),
        )
    }

    fun parseRecalls(body: String): List<Recall> {
        val results = json.parseToJsonElement(body).arr("results") ?: return emptyList()
        return results.mapNotNull { it as? JsonObject }.map {
            Recall(
                campaign = it.str("NHTSACampaignNumber") ?: "",
                component = it.str("Component") ?: "",
                summary = it.str("Summary") ?: "",
                consequence = it.str("Consequence") ?: "",
                remedy = it.str("Remedy") ?: "",
                reportDate = it.str("ReportReceivedDate") ?: "",
            )
        }.distinctBy { it.campaign }
    }

    fun parseModels(body: String): List<String> =
        json.parseToJsonElement(body).arr("Results")?.mapNotNull { (it as? JsonObject)?.str("Model_Name") }
            ?.distinct()?.sorted() ?: emptyList()

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    fun decodeVin(vin: String): VinDecode =
        parseVinDecode(vin, Http.get("https://vpic.nhtsa.dot.gov/api/vehicles/DecodeVinValues/${enc(vin)}?format=json"))

    fun recalls(make: String, model: String, year: Int): List<Recall> =
        parseRecalls(Http.get("https://api.nhtsa.gov/recalls/recallsByVehicle?make=${enc(make)}&model=${enc(model)}&modelYear=$year"))

    fun models(make: String, year: Int?): List<String> {
        val url = if (year != null)
            "https://vpic.nhtsa.dot.gov/api/vehicles/GetModelsForMakeYear/make/${enc(make)}/modelyear/$year?format=json"
        else "https://vpic.nhtsa.dot.gov/api/vehicles/GetModelsForMake/${enc(make)}?format=json"
        return parseModels(Http.get(url))
    }

    /** "TOYOTA" -> "Toyota", keeps short all-caps makes like BMW and GMC. */
    fun titleCase(s: String): String = Badges.MAKE_WORDS[s.uppercase().trim()] ?: s.split(" ", "-").joinToString(" ") { w ->
        if (w.length <= 3) w.uppercase() else w.lowercase().replaceFirstChar { it.uppercase() }
    }.let { if (s.contains("-")) it.replace(" ", "-") else it }
}
