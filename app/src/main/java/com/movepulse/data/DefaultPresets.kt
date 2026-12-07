package com.movepulse.data

/**
 * Préréglages par défaut. Les facteurs sont des valeurs indicatives, éditables (étape 5).
 * Voitures : g CO₂ par km et **par véhicule**. Transports collectifs : par passager.
 */
object DefaultPresets {
    const val MY_CAR = "my_car"
    const val OTHER_CAR = "other_car"
    const val TGV = "tgv"
    const val DIESEL_TRAIN = "diesel_train"
    const val BIKE = "bike"
    const val WALK = "walk"
    const val PLANE = "plane"

    val all = listOf(
        TransportPreset(MY_CAR, "Ma voiture", 120.0, perVehicle = true, usesPassengers = true, typicalSpeedKmh = 60.0),
        TransportPreset(OTHER_CAR, "Voiture de quelqu'un", 150.0, perVehicle = true, usesPassengers = true, typicalSpeedKmh = 60.0),
        TransportPreset(TGV, "TGV", 2.4, perVehicle = false, usesPassengers = false, typicalSpeedKmh = 200.0),
        TransportPreset(DIESEL_TRAIN, "Train diesel", 80.0, perVehicle = false, usesPassengers = false, typicalSpeedKmh = 70.0),
        TransportPreset(BIKE, "Vélo", 0.0, perVehicle = false, usesPassengers = false, typicalSpeedKmh = 18.0),
        TransportPreset(WALK, "Marche", 0.0, perVehicle = false, usesPassengers = false, typicalSpeedKmh = 5.0),
        TransportPreset(PLANE, "Avion", 150.0, perVehicle = false, usesPassengers = false, typicalSpeedKmh = 700.0),
    )
}
