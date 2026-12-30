package com.movepulse.data

/**
 * Default presets. Factors are indicative values, editable later (step 5).
 * Cars: g CO₂ per km **per vehicle**. Public transport: per passenger.
 */
object DefaultPresets {
    const val MY_CAR = "my_car"
    const val OTHER_CAR = "other_car"
    const val TGV = "tgv"
    const val DIESEL_TRAIN = "diesel_train"
    const val BUS = "bus"
    const val METRO_TRAM = "metro_tram"
    const val BIKE = "bike"
    const val WALK = "walk"
    const val RUNNING = "running"
    const val PLANE = "plane"

    /** The built-in modes cannot be deleted (only hidden); the ones the user adds can. */
    fun isBuiltIn(id: String) = all.any { it.id == id }

    val all = listOf(
        TransportPreset(MY_CAR, "My car", 120.0, perVehicle = true, usesPassengers = true, typicalSpeedKmh = 60.0),
        TransportPreset(OTHER_CAR, "Someone else's car", 150.0, perVehicle = true, usesPassengers = true, typicalSpeedKmh = 60.0),
        TransportPreset(TGV, "TGV", 2.4, perVehicle = false, usesPassengers = false, typicalSpeedKmh = 200.0),
        TransportPreset(DIESEL_TRAIN, "Diesel train", 80.0, perVehicle = false, usesPassengers = false, typicalSpeedKmh = 70.0),
        // Bus: about 70 g per passenger-km (average of city and regional buses at a typical occupancy; a full coach is nearer 30, an empty city bus above 100). Metro / tram: electric, about 4 g per passenger-km.
        TransportPreset(BUS, "Bus", 70.0, perVehicle = false, usesPassengers = false, typicalSpeedKmh = 25.0, shiftByDefault = true),
        TransportPreset(METRO_TRAM, "Metro / tram", 4.0, perVehicle = false, usesPassengers = false, typicalSpeedKmh = 30.0, shiftByDefault = true),
        TransportPreset(BIKE, "Bike", 0.0, perVehicle = false, usesPassengers = false, typicalSpeedKmh = 18.0, shiftByDefault = true),
        TransportPreset(WALK, "Walking", 0.0, perVehicle = false, usesPassengers = false, typicalSpeedKmh = 5.0, shiftByDefault = true),
        TransportPreset(RUNNING, "Running", 0.0, perVehicle = false, usesPassengers = false, typicalSpeedKmh = 10.0),
        TransportPreset(PLANE, "Plane", 150.0, perVehicle = false, usesPassengers = false, typicalSpeedKmh = 700.0),
    )
}
