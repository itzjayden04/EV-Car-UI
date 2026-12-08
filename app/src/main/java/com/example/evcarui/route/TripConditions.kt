package com.example.evcarui.route

import com.example.evcarui.charging.GeoMath
import com.example.evcarui.charging.LatLng
import com.example.evcarui.vehicle.VehicleModel
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** A point on the route, [alongKm] road kilometres from the start. */
data class RouteSample(val alongKm: Double, val position: LatLng)

/** Picks evenly spaced points along a route (by road distance) to look up conditions. */
object RouteSampler {

    const val MAX_ELEVATION_SAMPLES = 100
    const val ELEVATION_SPACING_KM = 2.0
    const val MAX_WEATHER_SAMPLES = 8
    const val WEATHER_SPACING_KM = 50.0

    fun sample(geometry: RouteGeometry, spacingKm: Double, maxSamples: Int): List<RouteSample> {
        val points = geometry.points
        val cumulative = DoubleArray(points.size)
        for (i in 1 until points.size) cumulative[i] = cumulative[i - 1] + GeoMath.distanceKm(points[i - 1], points[i])
        val drawn = cumulative.last()
        val scale = if (drawn > 0) geometry.distanceKm / drawn else 1.0
        val count = (ceil(geometry.distanceKm / spacingKm).toInt() + 1).coerceIn(2, maxSamples)

        val samples = ArrayList<RouteSample>(count)
        var segment = 0
        for (k in 0 until count) {
            val targetDrawn = drawn * k / (count - 1)
            while (segment < points.size - 2 && cumulative[segment + 1] < targetDrawn) segment++
            val a = points[segment]
            val b = points[segment + 1]
            val length = cumulative[segment + 1] - cumulative[segment]
            val t = if (length > 0) ((targetDrawn - cumulative[segment]) / length).coerceIn(0.0, 1.0) else 0.0
            samples.add(
                RouteSample(
                    alongKm = targetDrawn * scale,
                    position = LatLng(a.latitude + (b.latitude - a.latitude) * t, a.longitude + (b.longitude - a.longitude) * t)
                )
            )
        }
        return samples
    }

    fun forElevation(geometry: RouteGeometry) = sample(geometry, ELEVATION_SPACING_KM, MAX_ELEVATION_SAMPLES)
    fun forWeather(geometry: RouteGeometry) = sample(geometry, WEATHER_SPACING_KM, MAX_WEATHER_SAMPLES)
}

/** One hour of forecast at one place. */
data class HourlyWeather(
    val epochSeconds: Long,
    val temperatureC: Double,
    /** Rain in that hour, mm. */
    val precipitationMm: Double,
    val windKmh: Double,
    /** Direction the wind blows FROM, degrees (meteorological convention). */
    val windFromDegrees: Double,
    /** WMO weather code. */
    val code: Int
)

/** The forecast for a point on the route. */
data class WeatherForecast(val alongKm: Double, val hours: List<HourlyWeather>) {
    /** The forecast hour closest to [epochSeconds], or null if the forecast does not cover that time. */
    fun at(epochSeconds: Long): HourlyWeather? =
        hours.minByOrNull { abs(it.epochSeconds - epochSeconds) }
            ?.takeIf { abs(it.epochSeconds - epochSeconds) <= MAX_GAP_SECONDS }

    private companion object {
        const val MAX_GAP_SECONDS = 2 * 60 * 60L
    }
}

/** Weather where and when the car is expected to be. */
data class WeatherOnRoute(
    val alongKm: Double,
    val etaMillis: Long,
    val temperatureC: Double,
    val precipitationMm: Double,
    val windKmh: Double,
    /** Wind against the car (negative: tailwind), at road level. */
    val headwindKmh: Double,
    val code: Int
) {
    val isRaining: Boolean get() = precipitationMm >= TripProfileBuilder.RAIN_MM || code in 51..67 || code in 80..99
}

/** What the conditions add to a trip, for the result screen. */
data class ConditionsSummary(
    val departureMillis: Long,
    /** Energy for the route on a flat road in mild weather. */
    val baseKwh: Double,
    /** Air-conditioning, rain and wind (can be negative with a tailwind or cool weather). */
    val weatherKwh: Double,
    /** Net energy of climbing minus what regenerative braking recovers on the way down. */
    val elevationKwh: Double,
    val hasElevation: Boolean,
    val climbMetres: Double,
    val descentMetres: Double,
    val highestMetres: Double?,
    val highestAtKm: Double?,
    val hasWeather: Boolean,
    val weather: List<WeatherOnRoute>,
    val freeFlowMinutes: Double,
    /** Extra minutes from typical traffic at the departure time. */
    val trafficMinutes: Double,
    /** The area where traffic adds the most time, if any. */
    val busiestArea: String?
) {
    val totalKwh: Double get() = baseKwh + weatherKwh + elevationKwh
}

/**
 * Energy and time needed to drive along a route, as running totals at sample points.
 * The planner reads energy and time between any two kilometre marks from it.
 */
class TripProfile(
    private val kmMarks: DoubleArray,
    private val cumulativeKwh: DoubleArray,
    private val cumulativeMinutes: DoubleArray,
    /** Energy per km on a flat road in mild weather, used for short detours off the route. */
    val baseKwhPerKm: Double,
    val summary: ConditionsSummary?
) {
    init {
        require(kmMarks.size >= 2 && kmMarks.size == cumulativeKwh.size && kmMarks.size == cumulativeMinutes.size)
    }

    val totalKm: Double get() = kmMarks.last()
    val totalKwh: Double get() = cumulativeKwh.last()
    val totalMinutes: Double get() = cumulativeMinutes.last()

    fun kwhAt(km: Double): Double = interpolate(cumulativeKwh, km)
    fun minutesAt(km: Double): Double = interpolate(cumulativeMinutes, km)
    fun kwhBetween(fromKm: Double, toKm: Double): Double = kwhAt(toKm) - kwhAt(fromKm)
    fun minutesBetween(fromKm: Double, toKm: Double): Double = minutesAt(toKm) - minutesAt(fromKm)

    private fun interpolate(values: DoubleArray, km: Double): Double {
        if (km <= kmMarks.first()) return values.first()
        if (km >= kmMarks.last()) return values.last()
        var low = 0
        var high = kmMarks.size - 1
        while (high - low > 1) {
            val mid = (low + high) ushr 1
            if (kmMarks[mid] <= km) low = mid else high = mid
        }
        val span = kmMarks[high] - kmMarks[low]
        val t = if (span > 0) (km - kmMarks[low]) / span else 0.0
        return values[low] + (values[high] - values[low]) * t
    }

    companion object {
        /** Constant consumption and the routing service's driving time: what Phase 4a used. */
        fun flat(geometry: RouteGeometry, vehicle: VehicleModel): TripProfile {
            val perKm = vehicle.whPerKm / 1000.0
            return TripProfile(
                doubleArrayOf(0.0, geometry.distanceKm),
                doubleArrayOf(0.0, geometry.distanceKm * perKm),
                doubleArrayOf(0.0, geometry.durationMinutes),
                perKm,
                summary = null
            )
        }
    }
}

/**
 * Typical Malaysian traffic by time and place. There is no free live-traffic service,
 * so this is an estimate from well-known patterns, and the app says so.
 *
 *  - City centres on weekdays: morning (7:00–9:30) and evening (17:00–20:00) rush hours
 *    are slowest; lunchtime is a little slower. Weekend afternoons are mildly busy.
 *  - Expressways: Friday evening and Sunday afternoon/evening, when people travel
 *    between cities ("balik kampung"), are slower.
 */
object TrafficModel {

    data class Area(val name: String, val centre: LatLng, val radiusKm: Double, val rushFactor: Double)

    val AREAS = listOf(
        Area("Kuala Lumpur", LatLng(3.1390, 101.6869), 25.0, 1.9),
        Area("George Town", LatLng(5.4141, 100.3288), 12.0, 1.6),
        Area("Johor Bahru", LatLng(1.4927, 103.7414), 15.0, 1.7),
        Area("Ipoh", LatLng(4.5975, 101.0901), 8.0, 1.4),
        Area("Melaka", LatLng(2.1896, 102.2501), 8.0, 1.4),
        Area("Seremban", LatLng(2.7258, 101.9424), 8.0, 1.4),
        Area("Kuantan", LatLng(3.8077, 103.3260), 8.0, 1.4)
    )

    val ZONE: ZoneId = ZoneId.of("Asia/Kuala_Lumpur")

    /** Area containing [position], if it is a city centre. */
    fun areaAt(position: LatLng): Area? =
        AREAS.firstOrNull { GeoMath.distanceKm(position, it.centre) <= it.radiusKm }

    /** How many times longer driving takes than in free-flowing traffic (≥ 1). */
    fun factor(position: LatLng, epochMillis: Long): Double {
        val time = Instant.ofEpochMilli(epochMillis).atZone(ZONE)
        val hour = time.hour + time.minute / 60.0
        val weekend = time.dayOfWeek == DayOfWeek.SATURDAY || time.dayOfWeek == DayOfWeek.SUNDAY
        val area = areaAt(position)
        return if (area != null) {
            when {
                !weekend && hour >= 7.0 && hour < 9.5 -> area.rushFactor
                !weekend && hour >= 17.0 && hour < 20.0 -> area.rushFactor
                !weekend && hour >= 12.0 && hour < 14.0 -> 1.2
                weekend && hour >= 11.0 && hour < 20.0 -> 1.2
                hour >= 23.0 || hour < 6.0 -> 1.0
                else -> 1.1
            }
        } else {
            when {
                time.dayOfWeek == DayOfWeek.FRIDAY && hour >= 17.0 && hour < 22.0 -> 1.2
                time.dayOfWeek == DayOfWeek.SUNDAY && hour >= 15.0 && hour < 22.0 -> 1.25
                else -> 1.0
            }
        }
    }
}

/**
 * Builds a [TripProfile] from the route and whatever conditions are known.
 *
 * Energy for each stretch between samples:
 *
 *   base       = distance × the car's Wh/km (flat road, mild weather, steady speed)
 *   wind       = base × 45 % aero share × ((v + headwind)² / v² − 1)
 *   rain       = base × 8 % (light) or 15 % (heavy): wet roads resist more
 *   air-con    = 0.1 kW per °C above 28 °C (less below) × hours driving
 *   elevation  = m·g·Δh ÷ 90 % going up; −m·g·|Δh| × 60 % recovered going down
 *
 * where m is the car's mass plus 150 kg of people and luggage. A stretch never needs
 * less than zero energy: regenerative braking cannot recover more than the car uses there.
 *
 * Time for each stretch = the routing service's time × the typical traffic factor for
 * where and when the car is there. Charging stops are not added to the clock for this,
 * so later stretches can be off by the charging time; traffic outside cities rarely
 * changes that quickly, so the effect is small.
 */
object TripProfileBuilder {

    const val RAIN_MM = 0.5
    const val HEAVY_RAIN_MM = 4.0
    private const val LIGHT_RAIN_FACTOR = 0.08
    private const val HEAVY_RAIN_FACTOR = 0.15
    private const val AERO_SHARE = 0.45
    /** Wind is measured 10 m above ground; at car height it is weaker. */
    private const val ROAD_WIND_FACTOR = 0.7
    private const val REFERENCE_TEMPERATURE_C = 28.0
    private const val AIRCON_KW_PER_DEGREE = 0.1
    private const val MIN_AIRCON_KW = -0.3
    private const val PASSENGERS_KG = 150.0
    private const val GRAVITY = 9.81
    private const val DRIVETRAIN_EFFICIENCY = 0.9
    private const val REGEN_RECOVERY = 0.6

    fun build(
        geometry: RouteGeometry,
        vehicle: VehicleModel,
        samples: List<RouteSample>,
        elevations: List<Double>?,
        weather: List<WeatherForecast>?,
        departureMillis: Long
    ): TripProfile {
        require(samples.size >= 2)
        val useElevation = elevations != null && elevations.size == samples.size
        val heights = if (useElevation) smooth(elevations!!) else null
        var weatherUsed = false
        val n = samples.size
        val km = DoubleArray(n) { samples[it].alongKm }
        val kwh = DoubleArray(n)
        val minutes = DoubleArray(n)
        val basePerKm = vehicle.whPerKm / 1000.0
        val massKg = vehicle.massKg + PASSENGERS_KG
        val freeFlowPerKm = if (geometry.distanceKm > 0) geometry.durationMinutes / geometry.distanceKm else 0.0

        var weatherKwh = 0.0
        var elevationKwh = 0.0
        var climb = 0.0
        var descent = 0.0
        var trafficMinutes = 0.0
        val trafficByArea = HashMap<String, Double>()

        for (i in 1 until n) {
            val a = samples[i - 1]
            val b = samples[i]
            val distance = max(0.0, b.alongKm - a.alongKm)
            val freeFlow = distance * freeFlowPerKm
            val clock = departureMillis + (minutes[i - 1] * 60_000).toLong()
            val middle = LatLng((a.position.latitude + b.position.latitude) / 2, (a.position.longitude + b.position.longitude) / 2)
            val traffic = TrafficModel.factor(middle, clock)
            val driving = freeFlow * traffic
            if (traffic > 1.0) {
                trafficMinutes += driving - freeFlow
                TrafficModel.areaAt(middle)?.let { trafficByArea.merge(it.name, driving - freeFlow, Double::plus) }
            }
            minutes[i] = minutes[i - 1] + driving

            val base = distance * basePerKm
            var extraWeather = 0.0
            if (!weather.isNullOrEmpty()) {
                val forecast = weather.minBy { abs(it.alongKm - (a.alongKm + b.alongKm) / 2) }
                forecast.at(clock / 1000)?.let { hour ->
                    weatherUsed = true
                    val speed = if (freeFlow > 0) max(30.0, distance / (freeFlow / 60.0)) else 80.0
                    val headwind = headwind(hour, bearing(a.position, b.position))
                    val relative = max(0.0, speed + headwind)
                    extraWeather += base * AERO_SHARE * ((relative * relative) / (speed * speed) - 1.0)
                    extraWeather += base * when {
                        hour.precipitationMm >= HEAVY_RAIN_MM -> HEAVY_RAIN_FACTOR
                        hour.precipitationMm >= RAIN_MM -> LIGHT_RAIN_FACTOR
                        else -> 0.0
                    }
                    val airConKw = max(MIN_AIRCON_KW, (hour.temperatureC - REFERENCE_TEMPERATURE_C) * AIRCON_KW_PER_DEGREE)
                    extraWeather += airConKw * driving / 60.0
                }
            }
            var extraElevation = 0.0
            if (useElevation) {
                val rise = heights!![i] - heights[i - 1]
                val joules = massKg * GRAVITY * abs(rise)
                val kwhForRise = joules / 3.6e6
                if (rise > 0) {
                    climb += rise
                    extraElevation = kwhForRise / DRIVETRAIN_EFFICIENCY
                } else {
                    descent -= rise
                    extraElevation = -kwhForRise * REGEN_RECOVERY
                }
            }
            // Never below zero: the net effect of weather and hills on this stretch is capped
            val stretch = max(0.0, base + extraWeather + extraElevation)
            // Weather counts in full; hills take the rest (only differs when the cap applies)
            weatherKwh += extraWeather
            elevationKwh += stretch - base - extraWeather
            kwh[i] = kwh[i - 1] + stretch
        }

        val highestIndex = if (heights != null) heights.indices.maxBy { heights[it] } else -1
        val onRoute = if (weatherUsed) weatherOnRoute(weather!!, samples, minutes, departureMillis) else emptyList()
        val summary = ConditionsSummary(
            departureMillis = departureMillis,
            baseKwh = geometry.distanceKm * basePerKm,
            weatherKwh = weatherKwh,
            elevationKwh = elevationKwh,
            hasElevation = useElevation,
            climbMetres = climb,
            descentMetres = descent,
            highestMetres = heights?.get(highestIndex),
            highestAtKm = if (useElevation) samples[highestIndex].alongKm else null,
            hasWeather = onRoute.isNotEmpty(),
            weather = onRoute,
            freeFlowMinutes = geometry.durationMinutes,
            trafficMinutes = trafficMinutes,
            busiestArea = trafficByArea.filterValues { it >= 1.0 }.maxByOrNull { it.value }?.key
        )
        return TripProfile(km, kwh, minutes, basePerKm, summary)
    }

    private fun weatherOnRoute(
        forecasts: List<WeatherForecast>,
        samples: List<RouteSample>,
        minutes: DoubleArray,
        departureMillis: Long
    ): List<WeatherOnRoute> = forecasts.mapNotNull { forecast ->
        val index = samples.indices.minBy { abs(samples[it].alongKm - forecast.alongKm) }
        val eta = departureMillis + (minutes[index] * 60_000).toLong()
        val hour = forecast.at(eta / 1000) ?: return@mapNotNull null
        val to = min(index + 1, samples.size - 1)
        val from = if (to == index) index - 1 else index
        val heading = bearing(samples[from].position, samples[to].position)
        WeatherOnRoute(
            forecast.alongKm, eta, hour.temperatureC, hour.precipitationMm, hour.windKmh,
            headwind(hour, heading), hour.code
        )
    }

    /**
     * Elevation data is terrain on a grid, so a sample beside a cutting or embankment
     * can be metres off the road. A 3-point average stops that noise from adding up to
     * hundreds of metres of imaginary climbing on a long trip.
     */
    fun smooth(heights: List<Double>): List<Double> = heights.indices.map { i ->
        if (i == 0 || i == heights.size - 1) heights[i] else (heights[i - 1] + heights[i] + heights[i + 1]) / 3.0
    }

    /** Wind component against a car heading [bearingDegrees], at road level. */
    fun headwind(hour: HourlyWeather, bearingDegrees: Double): Double =
        hour.windKmh * ROAD_WIND_FACTOR * cos(Math.toRadians(hour.windFromDegrees - bearingDegrees))

    /** Compass bearing from [a] to [b], degrees clockwise from north. */
    fun bearing(a: LatLng, b: LatLng): Double {
        val lat1 = Math.toRadians(a.latitude)
        val lat2 = Math.toRadians(b.latitude)
        val dLng = Math.toRadians(b.longitude - a.longitude)
        val y = sin(dLng) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLng)
        return (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
    }
}
