package app.trueride.core.calc

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Un loc pe hartă. Nu e bani: Double (CLAUDE.md §5). `toString` mascat (invariantul 2). */
data class PunctGeo(val lat: Double, val lon: Double) {
    override fun toString() = "PunctGeo(mascat)"
}

object Distanta {
    const val RAZA_PAMANT_M = 6_371_008.8

    fun metri(latA: Double, lonA: Double, latB: Double, lonB: Double): Double {
        val latARad = latA * PI / 180.0
        val latBRad = latB * PI / 180.0
        val deltaLat = (latB - latA) * PI / 180.0
        val deltaLon = (lonB - lonA) * PI / 180.0
        val sinLat = sin(deltaLat / 2.0)
        val sinLon = sin(deltaLon / 2.0)
        val haversine = (sinLat * sinLat + cos(latARad) * cos(latBRad) * sinLon * sinLon).coerceIn(0.0, 1.0)
        return 2.0 * RAZA_PAMANT_M * atan2(sqrt(haversine), sqrt(1.0 - haversine))
    }

    fun metri(a: PunctGeo, b: PunctGeo): Double = metri(a.lat, a.lon, b.lat, b.lon)
}
