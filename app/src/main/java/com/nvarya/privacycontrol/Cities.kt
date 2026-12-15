package com.nvarya.privacycontrol

/** Coordinates used by the "random city" mode. */
object Cities {
    class City(val name: String, val lat: Double, val lon: Double)

    val ALL = listOf(
        City("Tokyo", 35.6762, 139.6503),
        City("London", 51.5074, -0.1278),
        City("New York", 40.7128, -74.0060),
        City("Paris", 48.8566, 2.3522),
        City("Sydney", -33.8688, 151.2093),
        City("Berlin", 52.5200, 13.4050),
        City("Toronto", 43.6532, -79.3832),
        City("Sao Paulo", -23.5505, -46.6333),
        City("Singapore", 1.3521, 103.8198),
        City("Dubai", 25.2048, 55.2708),
        City("Cape Town", -33.9249, 18.4241),
        City("Stockholm", 59.3293, 18.0686),
        City("Seoul", 37.5665, 126.9780),
        City("Mexico City", 19.4326, -99.1332)
    )

    fun random(): City = ALL.random()
}
