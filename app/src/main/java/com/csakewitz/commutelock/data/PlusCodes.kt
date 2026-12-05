package com.csakewitz.commutelock.data

import java.util.Locale
import kotlin.math.floor
import kotlin.math.pow

/**
 * Minimal Open Location Code ("plus code") support, following the open-source reference
 * algorithm (github.com/google/open-location-code, Apache 2.0).
 *
 * - Full codes like "849VCWC8+R9" decode offline.
 * - Short codes like "CWC8+R9" (as Google Maps shows them, often followed by a town name)
 *   need a nearby reference point; we use another coordinate in the same route.
 */
object PlusCodes {
    private const val ALPHABET = "23456789CFGHJMPQRVWX"
    private const val SEPARATOR = '+'
    private const val SEPARATOR_POSITION = 8
    private const val PAIR_CODE_LENGTH = 10
    private const val GRID_ROWS = 5
    private const val GRID_COLUMNS = 4

    /** Finds the first plus code in [text]; also returns any text after it (e.g. "Austin, Texas"). */
    private val FIND = Regex(
        "(?<![0-9A-Za-z])([23456789CFGHJMPQRVWXcfghjmpqrvwx]{2,8}\\+[23456789CFGHJMPQRVWXcfghjmpqrvwx]{0,7})(?![0-9A-Za-z])"
    )

    data class LatLng(val lat: Double, val lng: Double) {
        fun format(): String = String.format(Locale.US, "%.6f,%.6f", lat, lng)
    }

    fun find(text: String): String? = FIND.find(text)?.groupValues?.get(1)?.uppercase(Locale.US)

    fun isFull(code: String): Boolean {
        val c = code.uppercase(Locale.US)
        if (c.indexOf(SEPARATOR) != SEPARATOR_POSITION) return false
        if (!isValidChars(c)) return false
        // First lat digit must be < 9 (lat < 90), first lng digit < 18 (lng < 180).
        val firstLat = ALPHABET.indexOf(c[0]) * 20
        val firstLng = ALPHABET.indexOf(c[1]) * 20
        return firstLat < 180 && firstLng < 360
    }

    fun isShort(code: String): Boolean {
        val c = code.uppercase(Locale.US)
        val sep = c.indexOf(SEPARATOR)
        return sep in 0 until SEPARATOR_POSITION && sep % 2 == 0 && isValidChars(c)
    }

    private fun isValidChars(c: String): Boolean =
        c.count { it == SEPARATOR } == 1 && c.all { it == SEPARATOR || ALPHABET.indexOf(it) >= 0 }

    /** Centre of a full code's area. */
    fun decode(fullCode: String): LatLng {
        require(isFull(fullCode)) { "Not a full plus code: $fullCode" }
        val digits = fullCode.uppercase(Locale.US).replace("+", "")
        var lat = -90.0
        var lng = -180.0
        var latRes = 400.0
        var lngRes = 400.0
        var i = 0
        while (i < minOf(digits.length, PAIR_CODE_LENGTH)) {
            latRes /= 20
            lngRes /= 20
            lat += ALPHABET.indexOf(digits[i]) * latRes
            lng += ALPHABET.indexOf(digits[i + 1]) * lngRes
            i += 2
        }
        while (i < digits.length) {
            latRes /= GRID_ROWS
            lngRes /= GRID_COLUMNS
            val d = ALPHABET.indexOf(digits[i])
            lat += (d / GRID_COLUMNS) * latRes
            lng += (d % GRID_COLUMNS) * lngRes
            i++
        }
        return LatLng(
            (lat + latRes / 2).coerceIn(-90.0, 90.0),
            normalizeLng(lng + lngRes / 2),
        )
    }

    /** Encodes to a 10-digit full code (about 14 m); used for short-code recovery and tests. */
    fun encode(lat: Double, lng: Double): String {
        var la = lat.coerceIn(-90.0, 90.0)
        if (la == 90.0) la -= 0.000125 / 2
        var latVal = la + 90
        var lngVal = normalizeLng(lng) + 180
        val sb = StringBuilder()
        var res = 400.0
        repeat(PAIR_CODE_LENGTH / 2) {
            res /= 20
            val latDigit = floor(latVal / res).toInt().coerceIn(0, 19)
            val lngDigit = floor(lngVal / res).toInt().coerceIn(0, 19)
            latVal -= latDigit * res
            lngVal -= lngDigit * res
            sb.append(ALPHABET[latDigit]).append(ALPHABET[lngDigit])
            if (sb.length == SEPARATOR_POSITION) sb.append(SEPARATOR)
        }
        return sb.toString()
    }

    /** Turns a short code into the nearest matching full code around a reference point. */
    fun recoverNearest(shortCode: String, ref: LatLng): String {
        val code = shortCode.uppercase(Locale.US)
        require(isShort(code)) { "Not a short plus code: $shortCode" }
        val paddingLength = SEPARATOR_POSITION - code.indexOf(SEPARATOR)
        val resolution = 20.0.pow(2 - paddingLength / 2)
        val half = resolution / 2
        val prefix = encode(ref.lat, ref.lng).substring(0, paddingLength)
        val candidate = decode(prefix + code)
        var lat = candidate.lat
        var lng = candidate.lng
        if (ref.lat + half < lat && lat - resolution >= -90) lat -= resolution
        else if (ref.lat - half > lat && lat + resolution <= 90) lat += resolution
        if (ref.lng + half < lng) lng -= resolution
        else if (ref.lng - half > lng) lng += resolution
        return encode(lat, lng)
    }

    private fun normalizeLng(lng: Double): Double {
        var l = lng
        while (l < -180) l += 360
        while (l >= 180) l -= 360
        return l
    }

    /**
     * Converts a point the user entered into "lat,lng" when it is a plus code.
     * Returns the original text if it is not a plus code, or if it is a short code and
     * there is no reference point (Google Maps can still look up "CWC8+R9 Austin, TX").
     */
    fun resolve(point: String, ref: LatLng?): String {
        val code = find(point) ?: return point
        return when {
            isFull(code) -> decode(code).format()
            isShort(code) && ref != null -> decode(recoverNearest(code, ref)).format()
            else -> point
        }
    }
}

/** Parses "lat,lng" text into a point, or null. */
fun parseLatLng(text: String): PlusCodes.LatLng? {
    val m = Regex("""^\s*(-?\d{1,2}(?:\.\d+)?)\s*,\s*(-?\d{1,3}(?:\.\d+)?)\s*$""").find(text) ?: return null
    val lat = m.groupValues[1].toDouble()
    val lng = m.groupValues[2].toDouble()
    return if (lat in -90.0..90.0 && lng in -180.0..180.0) PlusCodes.LatLng(lat, lng) else null
}

/**
 * Converts every plus code in a route to "lat,lng". Short codes are recovered around the
 * nearest earlier coordinate in the route (or any coordinate in it, if none comes earlier).
 * Returns the converted points (home, work, via points) and how many short codes stayed as text.
 */
fun resolvePlusCodes(origin: String, destination: String, waypoints: List<String>): Triple<List<String>, Int, Int> {
    // Route order: home, via points..., work.
    val ordered = listOf(origin) + waypoints + listOf(destination)
    // First pass: full codes and plain coordinates give us reference points.
    val firstPass = ordered.map { p ->
        val code = PlusCodes.find(p)
        if (code != null && PlusCodes.isFull(code)) PlusCodes.decode(code).format() else p
    }
    val anyRef = firstPass.firstNotNullOfOrNull { parseLatLng(it) }
    var lastRef: PlusCodes.LatLng? = null
    var converted = 0
    var unresolved = 0
    val result = firstPass.mapIndexed { i, p ->
        val out = PlusCodes.resolve(p, lastRef ?: anyRef)
        if (out != p || p != ordered[i]) converted++
        if (out == p && PlusCodes.find(p) != null) unresolved++
        parseLatLng(out)?.let { lastRef = it }
        out
    }
    return Triple(result, converted, unresolved)
}
