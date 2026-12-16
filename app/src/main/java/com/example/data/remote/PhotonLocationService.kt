package com.example.data.remote

import com.example.data.model.LocationSuggestion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.math.abs

class PhotonLocationService(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build(),
    private val baseUrl: String = "https://photon.komoot.io",
    private val nominatimBaseUrl: String = "https://nominatim.openstreetmap.org",
    private val minRequestIntervalMs: Long = 1100L
) {
    private val photonMutex = Mutex()
    private val nominatimMutex = Mutex()
    private var lastPhotonRequestAtMs: Long = 0L
    private var lastNominatimRequestAtMs: Long = 0L

    suspend fun searchLocations(query: String): List<LocationSuggestion> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        val isIndianPin = Regex("^\\d{6}$").matches(trimmed)

        var photonFeatures: List<JSONObject> = emptyList()
        var photonFailed = false
        try {
            val builder = "$baseUrl/api/".toHttpUrl().newBuilder()
                .addQueryParameter("q", trimmed)
                .addQueryParameter("countrycode", "IN")
                .addQueryParameter("limit", "12")
                .addQueryParameter("lang", "en")

            if (!isIndianPin) {
                builder.addQueryParameter("layer", "city")
                    .addQueryParameter("layer", "district")
                    .addQueryParameter("layer", "locality")
            }

            photonFeatures = fetchPhotonFeatures(builder.build().toString())
        } catch (_: Exception) {
            photonFailed = true
        }

        val photonSuggestions = if (photonFeatures.isNotEmpty()) {
            parseSearchSuggestions(photonFeatures, isIndianPin)
        } else {
            emptyList()
        }
        if (photonSuggestions.isNotEmpty()) {
            return@withContext photonSuggestions
        }

        // Fallback to OpenStreetMap Nominatim forward search when Photon fails or returns 0 IN hits
        if (nominatimBaseUrl.isNotBlank()) {
            try {
                val nominatimSuggestions = searchNominatimIndia(trimmed, isIndianPin)
                if (nominatimSuggestions.isNotEmpty()) {
                    return@withContext nominatimSuggestions
                }
            } catch (e: Exception) {
                if (photonFailed) throw IOException("Location lookup is unavailable.", e)
            }
        }

        if (photonFailed) {
            throw IOException("Location lookup is unavailable.")
        }
        emptyList()
    }

    suspend fun reverseLookup(lat: Double, lon: Double): String = withContext(Dispatchers.IO) {
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0 || (abs(lat) < 0.0001 && abs(lon) < 0.0001)) {
            throw IOException("Location fix is uncertain. Search for an Indian locality or PIN instead.")
        }

        var photonFeatures: List<JSONObject> = emptyList()
        var photonFailed = false
        try {
            val url = "$baseUrl/reverse".toHttpUrl().newBuilder()
                .addQueryParameter("lat", lat.toString())
                .addQueryParameter("lon", lon.toString())
                .addQueryParameter("limit", "8")
                .addQueryParameter("lang", "en")
                .build()
            photonFeatures = fetchPhotonFeatures(url.toString())
        } catch (_: Exception) {
            photonFailed = true
        }

        val verifiedPhoton = if (photonFeatures.isNotEmpty()) {
            pickVerifiedLocalityFromPhoton(photonFeatures)
        } else {
            null
        }
        if (!verifiedPhoton.isNullOrBlank()) {
            return@withContext verifiedPhoton
        }

        // Fallback to OpenStreetMap Nominatim when Photon lacked a verified place/locality or erred
        var nominatimFailed = false
        val nominatimLocality = if (nominatimBaseUrl.isNotBlank()) {
            try {
                reverseLookupNominatim(lat, lon)
            } catch (_: Exception) {
                nominatimFailed = true
                null
            }
        } else {
            nominatimFailed = photonFailed
            null
        }
        if (!nominatimLocality.isNullOrBlank()) {
            return@withContext nominatimLocality
        }

        val bestPhotonFallback = if (!photonFailed && photonFeatures.isNotEmpty()) {
            pickBestIndianLocality(photonFeatures)
        } else {
            null
        }
        if (!bestPhotonFallback.isNullOrBlank()) {
            return@withContext bestPhotonFallback
        }
        if (photonFailed && nominatimFailed) {
            throw IOException("Could not reach location lookup service. Check your internet connection or search below.")
        }
        throw IOException("Could not identify your locality in India. Search for a locality or PIN instead.")
    }

    private suspend fun searchNominatimIndia(query: String, isIndianPin: Boolean): List<LocationSuggestion> {
        respectNominatimRateLimit()
        val builder = "$nominatimBaseUrl/search".toHttpUrl().newBuilder()
            .addQueryParameter("format", "jsonv2")
            .addQueryParameter("countrycodes", "in")
            .addQueryParameter("addressdetails", "1")
            .addQueryParameter("limit", "10")
            .addQueryParameter("accept-language", "en")
        if (isIndianPin) {
            builder.addQueryParameter("postalcode", query)
        } else {
            builder.addQueryParameter("q", query)
        }
        val request = Request.Builder()
            .url(builder.build())
            .header("User-Agent", "BANR-Android/1.0")
            .get()
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return emptyList()
            val body = response.body?.string() ?: return emptyList()
            return parseNominatimSearchSuggestions(body)
        }
    }

    private suspend fun reverseLookupNominatim(lat: Double, lon: Double): String? {
        respectNominatimRateLimit()
        val url = "$nominatimBaseUrl/reverse".toHttpUrl().newBuilder()
            .addQueryParameter("format", "jsonv2")
            .addQueryParameter("lat", lat.toString())
            .addQueryParameter("lon", lon.toString())
            .addQueryParameter("zoom", "16")
            .addQueryParameter("addressdetails", "1")
            .addQueryParameter("accept-language", "en")
            .build()
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "BANR-Android/1.0")
            .get()
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Nominatim lookup failed (${response.code}).")
            }
            val body = response.body?.string() ?: throw IOException("Empty Nominatim response.")
            return parseNominatimIndianLocality(body)
        }
    }

    private suspend fun respectPhotonRateLimit() {
        photonMutex.withLock {
            val now = System.currentTimeMillis()
            val wait = minRequestIntervalMs - (now - lastPhotonRequestAtMs)
            if (wait > 0L) delay(wait)
            lastPhotonRequestAtMs = System.currentTimeMillis()
        }
    }

    private suspend fun respectNominatimRateLimit() {
        nominatimMutex.withLock {
            val now = System.currentTimeMillis()
            val wait = minRequestIntervalMs - (now - lastNominatimRequestAtMs)
            if (wait > 0L) delay(wait)
            lastNominatimRequestAtMs = System.currentTimeMillis()
        }
    }

    private suspend fun fetchPhotonFeatures(url: String): List<JSONObject> {
        respectPhotonRateLimit()

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "BANR-Android/1.0")
            .get()
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Location lookup is unavailable.")
            }
            val body = response.body?.string() ?: throw IOException("Empty location response.")
            return parseIndianFeatureProperties(body)
        }
    }

    companion object {
        private val PLACE_KEYS = setOf("place", "boundary")
        private val LOCALITY_VALUES = setOf(
            "neighbourhood", "suburb", "quarter", "town", "village",
            "locality", "city_district", "borough", "hamlet"
        )
        private val LANDMARK_KEYS = setOf(
            "natural", "tourism", "amenity", "shop", "highway", "railway",
            "building", "leisure", "historic", "man_made", "office",
            "craft", "sport", "waterway", "aeroway", "landuse"
        )
        private val LANDMARK_VALUES = setOf(
            "peak", "hill", "cliff", "ridge", "station", "bus_stop",
            "hospital", "clinic", "school", "college", "university",
            "mosque", "temple", "church", "park", "mall"
        )
        private val WARD_OR_ZONE_PATTERN = Regex("^(ward|zone|sector|prabhag)\\s*[\\-:#]?\\s*[\\da-zA-Z/]+$", RegexOption.IGNORE_CASE)
        private val SLASH_WARD_PATTERN = Regex("^[A-Za-z0-9/]+\\s+ward$", RegexOption.IGNORE_CASE)

        internal fun isAcceptableLocalityLabel(value: String): Boolean {
            val trimmed = value.trim()
            if (trimmed.length < 2) return false
            if (trimmed.all { it.isDigit() || it == '-' || it == ' ' }) return false
            if (WARD_OR_ZONE_PATTERN.matches(trimmed)) return false
            if (SLASH_WARD_PATTERN.matches(trimmed)) return false
            return true
        }

        fun parseIndianFeatureProperties(jsonBody: String): List<JSONObject> {
            val json = JSONObject(jsonBody)
            val arr = json.optJSONArray("features") ?: return emptyList()
            val out = mutableListOf<JSONObject>()
            for (i in 0 until arr.length()) {
                val props = arr.optJSONObject(i)?.optJSONObject("properties") ?: continue
                if (props.optString("countrycode").equals("IN", ignoreCase = true)) {
                    out.add(props)
                }
            }
            return out
        }

        fun parseSearchSuggestions(
            features: List<JSONObject>,
            isPinQuery: Boolean = false
        ): List<LocationSuggestion> {
            val unique = LinkedHashMap<String, LocationSuggestion>()
            for (place in features) {
                val isLandmark = isLandmarkFeature(place)
                val rawName = place.optString("name").trim()
                val locality = place.optString("locality").trim()
                val district = place.optString("district").trim()
                val city = place.optString("city").trim()

                val name = when {
                    isPinQuery -> locality.ifBlank {
                        if (!isLandmark && isAcceptableLocalityLabel(rawName)) rawName
                        else district.ifBlank { city }
                    }
                    !isLandmark && isAcceptableLocalityLabel(rawName) -> rawName
                    isAcceptableLocalityLabel(locality) -> locality
                    isAcceptableLocalityLabel(district) -> district
                    else -> city
                }
                if (!isAcceptableLocalityLabel(name)) continue

                val context = listOf(
                    district,
                    city,
                    place.optString("county").trim(),
                    place.optString("state").trim()
                ).filter { it.isNotBlank() && !it.equals(name, ignoreCase = true) }
                    .distinct()
                    .joinToString(", ")

                unique["$name|$context"] = LocationSuggestion(name = name, context = context)
            }
            return unique.values.toList()
        }

        fun parseNominatimSearchSuggestions(jsonBody: String): List<LocationSuggestion> {
            val arr = try {
                JSONArray(jsonBody)
            } catch (_: Exception) {
                return emptyList()
            }
            val unique = LinkedHashMap<String, LocationSuggestion>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val address = obj.optJSONObject("address") ?: continue
                if (!address.optString("country_code").equals("in", ignoreCase = true)) continue

                val pickedName = extractNominatimLocalityFromObject(obj, address) ?: continue
                if (!isAcceptableLocalityLabel(pickedName)) continue

                val city = address.optString("city").trim()
                val district = address.optString("state_district").trim()
                val state = address.optString("state").trim()
                val context = listOf(city, district, state)
                    .filter { it.isNotBlank() && !it.equals(pickedName, ignoreCase = true) }
                    .distinct()
                    .joinToString(", ")
                unique["$pickedName|$context"] = LocationSuggestion(name = pickedName, context = context)
            }
            return unique.values.toList()
        }

        /**
         * Returns a verified Indian neighborhood/suburb/locality from Photon ONLY when Photon
         * returned an explicit place/boundary locality feature or structured `locality` field
         * (Tiers 1 & 2). Returns null when Photon only has coarse building/city guesses so
         * Nominatim can be consulted before falling back to Tier 3/4.
         */
        fun pickVerifiedLocalityFromPhoton(features: List<JSONObject>): String? {
            if (features.isEmpty()) return null

            val landmarkNames = features
                .filter { isLandmarkFeature(it) }
                .mapNotNull { it.optString("name").trim().takeIf(String::isNotBlank) }
                .map { it.lowercase() }
                .toSet()

            for (place in features) {
                if (isReliableLocalityPlace(place)) {
                    val name = place.optString("name").trim()
                    val locality = place.optString("locality").trim()
                    val picked = name.ifBlank { locality }
                    if (isAcceptableLocalityLabel(picked)) return picked
                }
            }

            return pickMostCommonField(features, "locality", landmarkNames)
        }

        /**
         * Parses an OpenStreetMap Nominatim reverse-geocode JSON response (`format=jsonv2&addressdetails=1`)
         * for Indian coordinates, preferring verified suburb/town/locality over broad metro city and
         * rejecting landmarks, ward codes, or non-India responses.
         */
        fun parseNominatimIndianLocality(jsonBody: String): String? {
            val root = try {
                JSONObject(jsonBody)
            } catch (_: Exception) {
                return null
            }
            val address = root.optJSONObject("address") ?: return null
            val countryCode = address.optString("country_code").trim()
            if (!countryCode.equals("in", ignoreCase = true)) return null
            return extractNominatimLocalityFromObject(root, address)
        }

        private fun extractNominatimLocalityFromObject(root: JSONObject, address: JSONObject): String? {
            val category = root.optString("category").trim().lowercase()
            val type = root.optString("type").trim().lowercase()
            val rootName = root.optString("name").trim()

            val isLandmark = category in LANDMARK_KEYS || type in LANDMARK_VALUES
            val excludedLower = if (isLandmark && rootName.isNotBlank()) {
                setOf(rootName.lowercase())
            } else {
                emptySet()
            }

            if (!isLandmark && category in PLACE_KEYS && type in LOCALITY_VALUES && isAcceptableLocalityLabel(rootName)) {
                return rootName
            }

            // In India OSM tagging, `suburb` holds the primary locality (e.g., "Mumbra", "Andheri East"),
            // whereas `neighbourhood` can be a micro-housing pocket. Prefer `suburb`/`town`/`village` first.
            val fieldPriority = listOf(
                "suburb",
                "town",
                "village",
                "neighbourhood",
                "quarter",
                "city_district",
                "residential",
                "city",
                "state_district"
            )
            for (field in fieldPriority) {
                val candidate = address.optString(field).trim()
                if (isAcceptableLocalityLabel(candidate) && candidate.lowercase() !in excludedLower) {
                    return candidate
                }
            }
            return null
        }

        /**
         * Selects the most reliable Indian neighborhood/suburb/locality from Photon reverse-geocoding
         * results without picking nearby landmarks (e.g., natural=peak "Mumbra Hill") over the true
         * locality ("Mumbra").
         */
        fun pickBestIndianLocality(features: List<JSONObject>): String? {
            if (features.isEmpty()) return null

            val landmarkNames = features
                .filter { isLandmarkFeature(it) }
                .mapNotNull { it.optString("name").trim().takeIf(String::isNotBlank) }
                .map { it.lowercase() }
                .toSet()

            // Tier 1 & 2: Explicit Photon locality/district place feature or structured locality
            pickVerifiedLocalityFromPhoton(features)?.let { return it }

            // Tier 3: Most consistently reported sub-city `district` across nearby features
            pickMostCommonField(features, "district", landmarkNames)?.let { return it }

            // Tier 4: Broad `city` or explicit city-level place feature
            pickMostCommonField(features, "city", emptySet())?.let { return it }
            for (place in features) {
                val type = place.optString("type").trim()
                val osmKey = place.optString("osm_key").trim()
                if (type == "city" && osmKey in PLACE_KEYS) {
                    val name = place.optString("name").trim()
                    if (isAcceptableLocalityLabel(name)) return name
                }
            }

            return null
        }

        private fun pickMostCommonField(
            features: List<JSONObject>,
            fieldName: String,
            excludedLower: Set<String>
        ): String? {
            val counts = LinkedHashMap<String, Pair<String, Int>>()
            for (place in features) {
                val value = place.optString(fieldName).trim()
                if (!isAcceptableLocalityLabel(value)) continue
                val key = value.lowercase()
                if (key in excludedLower) continue
                val existing = counts[key]
                if (existing == null) {
                    counts[key] = value to 1
                } else {
                    counts[key] = existing.first to (existing.second + 1)
                }
            }
            return counts.values.maxByOrNull { it.second }?.first
        }

        private fun isReliableLocalityPlace(place: JSONObject): Boolean {
            if (isLandmarkFeature(place)) return false
            val type = place.optString("type").trim()
            val osmKey = place.optString("osm_key").trim()
            val osmValue = place.optString("osm_value").trim()
            if (type !in setOf("locality", "district")) return false
            if (osmKey.isNotBlank() && osmKey !in PLACE_KEYS) return false
            if (osmValue.isNotBlank() && osmValue !in LOCALITY_VALUES) return false
            return true
        }

        private fun isLandmarkFeature(place: JSONObject): Boolean {
            val osmKey = place.optString("osm_key").trim().lowercase()
            val osmValue = place.optString("osm_value").trim().lowercase()
            val type = place.optString("type").trim().lowercase()
            if (osmKey in LANDMARK_KEYS) return true
            if (osmValue in LANDMARK_VALUES) return true
            if (type in setOf("house", "street", "other")) return true
            return false
        }
    }
}
