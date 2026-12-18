package com.meeqat.app.data.location

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.meeqat.app.domain.model.CalculationMethodOption
import com.meeqat.app.domain.model.LocationConfig
import java.io.File
import java.time.ZoneId
import kotlin.math.cos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class OfflineCity(
    val id: Long,
    val name: String,
    val asciiName: String,
    val admin1: String,
    val countryCode: String,
    val latitude: Double,
    val longitude: Double,
    val timeZoneId: String,
    val population: Int,
) {
    val displayName: String
        get() = when {
            admin1.isNotBlank() && !admin1.equals(name, ignoreCase = true) && countryCode in setOf("US", "CA", "AU") ->
                "$name, $admin1"
            else -> "$name, $countryCode"
        }

    fun toLocationConfig(useCurrentLocation: Boolean): LocationConfig = LocationConfig(
        name = displayName,
        latitude = latitude,
        longitude = longitude,
        timeZoneId = timeZoneId,
        useCurrentLocation = useCurrentLocation,
        countryCode = countryCode,
    )
}

class OfflineCityDatabase(private val context: Context) {

    @Volatile
    private var db: SQLiteDatabase? = null

    private fun ensureOpen(): SQLiteDatabase {
        db?.takeIf { it.isOpen }?.let { return it }
        synchronized(this) {
            db?.takeIf { it.isOpen }?.let { return it }
            val dbFile = File(context.noBackupFilesDir, DB_FILE_NAME)
            if (!dbFile.exists() || dbFile.length() < 100_000L) {
                dbFile.parentFile?.mkdirs()
                context.assets.open(ASSET_NAME).use { input ->
                    dbFile.outputStream().use { output -> input.copyTo(output) }
                }
            }
            return SQLiteDatabase.openDatabase(
                dbFile.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY,
            ).also { db = it }
        }
    }

    fun parseCoordinates(raw: String): Pair<Double, Double>? {
        val cleaned = raw.replace("°", "").replace("˚", "").trim()
        val parts = cleaned.split(",").map { it.trim() }
        if (parts.size != 2) return null
        val lat = parts[0].toDoubleOrNull() ?: return null
        val lon = parts[1].toDoubleOrNull() ?: return null
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
        return lat to lon
    }

    suspend fun searchCities(query: String, limit: Int = 25): List<OfflineCity> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext topPopularCities(limit)
        val database = ensureOpen()
        val tokens = trimmed.split(Regex("[\\s,]+"))
            .map { it.replace(Regex("[^\\p{L}\\p{N}_-]"), "") }
            .filter { it.isNotEmpty() }

        val results = mutableListOf<OfflineCity>()
        if (tokens.isNotEmpty()) {
            val ftsMatch = tokens.joinToString(" ") { "$it*" }
            runCatching {
                database.rawQuery(
                    """
                    SELECT c.id, c.name, c.ascii_name, c.admin1, c.country_code, c.lat, c.lon, c.timezone, c.population
                    FROM cities_fts f
                    JOIN cities c ON c.id = f.docid
                    WHERE cities_fts MATCH ?
                    ORDER BY c.population DESC
                    LIMIT ?
                    """.trimIndent(),
                    arrayOf(ftsMatch, limit.toString()),
                ).use { cursor ->
                    while (cursor.moveToNext()) results.add(cursor.toCity())
                }
            }
        }
        if (results.isEmpty()) {
            val likeArg = "%$trimmed%"
            database.rawQuery(
                """
                SELECT id, name, ascii_name, admin1, country_code, lat, lon, timezone, population
                FROM cities
                WHERE name LIKE ? OR ascii_name LIKE ? OR admin1 LIKE ?
                ORDER BY population DESC
                LIMIT ?
                """.trimIndent(),
                arrayOf(likeArg, likeArg, likeArg, limit.toString()),
            ).use { cursor ->
                while (cursor.moveToNext()) results.add(cursor.toCity())
            }
        }
        results
    }

    suspend fun topPopularCities(limit: Int = 20): List<OfflineCity> = withContext(Dispatchers.IO) {
        val database = ensureOpen()
        val results = mutableListOf<OfflineCity>()
        database.rawQuery(
            """
            SELECT id, name, ascii_name, admin1, country_code, lat, lon, timezone, population
            FROM cities
            ORDER BY population DESC
            LIMIT ?
            """.trimIndent(),
            arrayOf(limit.toString()),
        ).use { cursor ->
            while (cursor.moveToNext()) results.add(cursor.toCity())
        }
        results
    }

    suspend fun reverseGeocode(
        latitude: Double,
        longitude: Double,
        maxDistanceKm: Double = 120.0,
    ): OfflineCity? = withContext(Dispatchers.IO) {
        val database = ensureOpen()
        val latDelta = maxDistanceKm / 111.0
        val cosLat = cos(Math.toRadians(latitude)).coerceAtLeast(0.1)
        val lonDelta = maxDistanceKm / (111.0 * cosLat)

        var bestCity: OfflineCity? = null
        var bestDistMeters = Double.MAX_VALUE

        database.rawQuery(
            """
            SELECT id, name, ascii_name, admin1, country_code, lat, lon, timezone, population
            FROM cities
            WHERE lat BETWEEN ? AND ? AND lon BETWEEN ? AND ?
            """.trimIndent(),
            arrayOf(
                (latitude - latDelta).toString(),
                (latitude + latDelta).toString(),
                (longitude - lonDelta).toString(),
                (longitude + lonDelta).toString(),
            ),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val city = cursor.toCity()
                val dist = CalculationMethodOption.haversineMeters(latitude, longitude, city.latitude, city.longitude)
                if (dist < bestDistMeters) {
                    bestDistMeters = dist
                    bestCity = city
                }
            }
        }
        if (bestCity != null && bestDistMeters <= maxDistanceKm * 1000.0) bestCity else null
    }

    suspend fun resolveCoordinateToLocation(
        latitude: Double,
        longitude: Double,
        useCurrentLocation: Boolean,
    ): LocationConfig {
        val nearest = reverseGeocode(latitude, longitude)
        return if (nearest != null) {
            LocationConfig(
                name = nearest.displayName,
                latitude = latitude,
                longitude = longitude,
                timeZoneId = nearest.timeZoneId,
                useCurrentLocation = useCurrentLocation,
                countryCode = nearest.countryCode,
            )
        } else {
            LocationConfig(
                name = String.format(java.util.Locale.ROOT, "%.2f°, %.2f°", latitude, longitude),
                latitude = latitude,
                longitude = longitude,
                timeZoneId = ZoneId.systemDefault().id,
                useCurrentLocation = useCurrentLocation,
                countryCode = null,
            )
        }
    }

    private fun android.database.Cursor.toCity(): OfflineCity = OfflineCity(
        id = getLong(0),
        name = getString(1),
        asciiName = getString(2),
        admin1 = getString(3),
        countryCode = getString(4),
        latitude = getDouble(5),
        longitude = getDouble(6),
        timeZoneId = getString(7),
        population = getInt(8),
    )

    companion object {
        private const val ASSET_NAME = "cities.db"
        private const val DB_FILE_NAME = "meeqat_cities_v1.db"
    }
}
