package com.openwear.navigation

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import com.openwear.ble.BleManager
import com.openwear.ble.WatchFaceBuilder
import com.openwear.data.repository.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.*

enum class TravelMode(val label: String, val osrmProfile: String) {
    DRIVE("Drive", "driving"),
    WALK("Walk", "foot"),
    BIKE("Cycle", "bike")
}

enum class AppMapStyle(val label: String) {
    VOYAGER("Voyager"),
    DARK("Dark"),
    SATELLITE("Satellite"),
    TERRAIN("Terrain"),
    STANDARD("Standard")
}

data class GeoPointData(
    val lat: Double,
    val lon: Double
)

data class PlaceSearchResult(
    val displayName: String,
    val lat: Double,
    val lon: Double
)

data class NavStep(
    val instruction: String,
    val streetName: String,
    val arrow: String,
    val distanceMeters: Double,
    val location: GeoPointData
)

data class NavigationState(
    val isNavigating: Boolean = false,
    val travelMode: TravelMode = TravelMode.DRIVE,
    val mapStyle: AppMapStyle = AppMapStyle.VOYAGER,
    val followMe: Boolean = true,
    val currentLocation: GeoPointData? = null,
    val currentBearingDeg: Float = 0f,
    val currentSpeedKmh: Float = 0f,
    val destinationName: String? = null,
    val destination: GeoPointData? = null,
    val routePoints: List<GeoPointData> = emptyList(),
    val steps: List<NavStep> = emptyList(),
    val currentStepIndex: Int = 0,
    val distanceToNextTurnM: Double = 0.0,
    val remainingDistanceM: Double = 0.0,
    val etaMinutes: Int = 0,
    val turnAlertsEnabled: Boolean = true,
    val autoMiniMapEnabled: Boolean = false,
    val fastVectorMapEnabled: Boolean = true,
    val autoWakeNearTurn: Boolean = true,
    val gmapsBridgeEnabled: Boolean = true,
    val restoreFaceAfterNav: Boolean = true,
    val hasLastWatchFace: Boolean = false,
    val miniMapPreview: Bitmap? = null,
    val isProjectingMap: Boolean = false,
    val recentPlaces: List<PlaceSearchResult> = emptyList(),
    val savedPlaces: Map<String, PlaceSearchResult> = emptyMap(),
    val statusMessage: String? = null
)

@Singleton
class NavigationManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val bleManager: BleManager,
    private val settings: SettingsRepository
) {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    private val _state = MutableStateFlow(
        NavigationState(
            gmapsBridgeEnabled = settings.gmapsBridgeEnabled.value,
            restoreFaceAfterNav = settings.restoreWatchFaceAfterNav.value,
            hasLastWatchFace = bleManager.hasLastWatchFace()
        )
    )
    val state: StateFlow<NavigationState> = _state.asStateFlow()

    private var lastAlertMilestone: Int = Int.MAX_VALUE
    private var lastProjectedStepIdx: Int = -1
    private var lastWakeAlertTs: Long = 0L
    private var isListeningGps = false
    private var didProjectMapThisSession = false
    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
    private var navWakeLock: android.os.PowerManager.WakeLock? = null

    private val gpsListener = LocationListener { loc ->
        onLocationChanged(loc)
    }

    private val navPrefs = context.getSharedPreferences("openwear_nav_prefs", Context.MODE_PRIVATE)

    init {
        _state.value = _state.value.copy(
            recentPlaces = loadRecentPlaces(),
            savedPlaces = loadSavedPlaces()
        )
        scope.launch {
            settings.gmapsBridgeEnabled.collect { enabled ->
                _state.value = _state.value.copy(gmapsBridgeEnabled = enabled)
            }
        }
        scope.launch {
            settings.restoreWatchFaceAfterNav.collect { enabled ->
                _state.value = _state.value.copy(restoreFaceAfterNav = enabled)
            }
        }
    }

    fun setRestoreFaceAfterNav(enabled: Boolean) {
        settings.setRestoreWatchFaceAfterNav(enabled)
    }

    fun restoreLastWatchFaceNow() {
        val restored = bleManager.restoreLastWatchFace()
        _state.value = _state.value.copy(
            hasLastWatchFace = bleManager.hasLastWatchFace(),
            statusMessage = if (restored) "Restoring last used watch face..." else "No previous watch face saved yet"
        )
    }

    private fun acquireNavWakeLock() {
        runCatching {
            if (navWakeLock == null) {
                navWakeLock = powerManager.newWakeLock(
                    android.os.PowerManager.PARTIAL_WAKE_LOCK,
                    "DWear:NavMapWakeLock"
                ).apply { setReferenceCounted(false) }
            }
            if (navWakeLock?.isHeld == false) {
                navWakeLock?.acquire(2 * 60 * 60 * 1000L) // 2h safety cap
            }
        }
    }

    private fun releaseNavWakeLock() {
        runCatching {
            if (navWakeLock?.isHeld == true) {
                navWakeLock?.release()
            }
        }
    }

    fun setMapStyle(style: AppMapStyle) {
        _state.value = _state.value.copy(mapStyle = style)
    }

    fun setFollowMe(enabled: Boolean) {
        _state.value = _state.value.copy(followMe = enabled)
    }

    private fun loadRecentPlaces(): List<PlaceSearchResult> {
        val raw = navPrefs.getString("recent_places", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                PlaceSearchResult(o.getString("name"), o.getDouble("lat"), o.getDouble("lon"))
            }
        }.getOrDefault(emptyList())
    }

    private fun saveRecentPlace(place: PlaceSearchResult) {
        val current = loadRecentPlaces().filterNot {
            abs(it.lat - place.lat) < 0.0005 && abs(it.lon - place.lon) < 0.0005
        }
        val updated = (listOf(place) + current).take(8)
        val arr = JSONArray()
        updated.forEach { p ->
            arr.put(JSONObject().apply {
                put("name", p.displayName)
                put("lat", p.lat)
                put("lon", p.lon)
            })
        }
        navPrefs.edit().putString("recent_places", arr.toString()).apply()
        _state.value = _state.value.copy(recentPlaces = updated)
    }

    private fun loadSavedPlaces(): Map<String, PlaceSearchResult> {
        val raw = navPrefs.getString("saved_places", null) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            val map = mutableMapOf<String, PlaceSearchResult>()
            obj.keys().forEach { k ->
                val p = obj.getJSONObject(k)
                map[k] = PlaceSearchResult(p.getString("name"), p.getDouble("lat"), p.getDouble("lon"))
            }
            map
        }.getOrDefault(emptyMap())
    }

    fun saveCurrentDestinationAs(tag: String) {
        val dst = _state.value.destination ?: return
        val name = _state.value.destinationName ?: tag
        val next = loadSavedPlaces().toMutableMap()
        next[tag] = PlaceSearchResult(name, dst.lat, dst.lon)
        val obj = JSONObject()
        next.forEach { (k, v) ->
            obj.put(k, JSONObject().apply {
                put("name", v.displayName)
                put("lat", v.lat)
                put("lon", v.lon)
            })
        }
        navPrefs.edit().putString("saved_places", obj.toString()).apply()
        _state.value = _state.value.copy(savedPlaces = next, statusMessage = "Saved '$name' as $tag")
    }

    fun setTravelMode(mode: TravelMode) {
        _state.value = _state.value.copy(travelMode = mode)
        val dest = _state.value.destination
        val name = _state.value.destinationName
        if (_state.value.isNavigating && dest != null && name != null) {
            startNavigation(PlaceSearchResult(name, dest.lat, dest.lon))
        }
    }

    fun setTurnAlertsEnabled(enabled: Boolean) {
        _state.value = _state.value.copy(turnAlertsEnabled = enabled)
    }

    fun setAutoMiniMapEnabled(enabled: Boolean) {
        _state.value = _state.value.copy(autoMiniMapEnabled = enabled)
    }

    fun setFastVectorMapEnabled(enabled: Boolean) {
        _state.value = _state.value.copy(fastVectorMapEnabled = enabled)
        refreshMiniMapPreview()
    }

    fun setAutoWakeNearTurn(enabled: Boolean) {
        _state.value = _state.value.copy(autoWakeNearTurn = enabled)
    }

    fun setGmapsBridgeEnabled(enabled: Boolean) {
        settings.setGmapsBridgeEnabled(enabled)
    }

    @SuppressLint("MissingPermission")
    fun refreshCurrentLocation() {
        runCatching {
            val best = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
                .mapNotNull { runCatching { locationManager.getLastKnownLocation(it) }.getOrNull() }
                .maxByOrNull { it.time }
            if (best != null) {
                _state.value = _state.value.copy(
                    currentLocation = GeoPointData(best.latitude, best.longitude),
                    currentBearingDeg = best.bearing,
                    currentSpeedKmh = best.speed * 3.6f
                )
            }
            if (!isListeningGps) {
                isListeningGps = true
                if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                    locationManager.requestLocationUpdates(
                        LocationManager.GPS_PROVIDER,
                        2000L,
                        5f,
                        gpsListener,
                        Looper.getMainLooper()
                    )
                } else if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                    locationManager.requestLocationUpdates(
                        LocationManager.NETWORK_PROVIDER,
                        3000L,
                        10f,
                        gpsListener,
                        Looper.getMainLooper()
                    )
                }
            }
        }
    }

    suspend fun searchPlaces(query: String): List<PlaceSearchResult> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        runCatching {
            val encoded = URLEncoder.encode(query.trim(), "UTF-8")
            val cur = _state.value.currentLocation
            val bias = if (cur != null) {
                "&viewbox=${cur.lon - 0.15},${cur.lat + 0.15},${cur.lon + 0.15},${cur.lat - 0.15}"
            } else ""
            val url = URL("https://nominatim.openstreetmap.org/search?q=$encoded&format=json&limit=6$bias")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("User-Agent", "DWear-Android/1.0")
            }
            val body = conn.inputStream.bufferedReader().readText()
            conn.disconnect()
            val arr = JSONArray(body)
            (0 until arr.length()).map { idx ->
                val obj = arr.getJSONObject(idx)
                PlaceSearchResult(
                    displayName = obj.getString("display_name"),
                    lat = obj.getDouble("lat"),
                    lon = obj.getDouble("lon")
                )
            }
        }.getOrDefault(emptyList())
    }

    fun navigateToPin(lat: Double, lon: Double) {
        startNavigation(
            PlaceSearchResult(
                displayName = "Dropped Pin (${"%.4f".format(lat)}, ${"%.4f".format(lon)})",
                lat = lat,
                lon = lon
            )
        )
    }

    fun startNavigation(dest: PlaceSearchResult) {
        saveRecentPlace(dest)
        refreshCurrentLocation()
        val origin = _state.value.currentLocation
        if (origin == null) {
            _state.value = _state.value.copy(statusMessage = "Waiting for GPS fix...")
            return
        }
        val mode = _state.value.travelMode
        _state.value = _state.value.copy(
            destinationName = dest.displayName.substringBefore(","),
            destination = GeoPointData(dest.lat, dest.lon),
            statusMessage = "Calculating ${mode.label} route..."
        )
        scope.launch {
            runCatching {
                val url = URL(
                    "https://router.project-osrm.org/route/v1/${mode.osrmProfile}/" +
                        "${origin.lon},${origin.lat};${dest.lon},${dest.lat}" +
                        "?overview=full&geometries=geojson&steps=true"
                )
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10000
                    readTimeout = 10000
                    setRequestProperty("User-Agent", "DWear-Android/1.0")
                }
                val json = JSONObject(conn.inputStream.bufferedReader().readText())
                conn.disconnect()

                val routes = json.getJSONArray("routes")
                if (routes.length() == 0) {
                    _state.value = _state.value.copy(statusMessage = "No route found")
                    return@launch
                }
                val route = routes.getJSONObject(0)
                val totalDist = route.getDouble("distance")
                val totalDurSec = route.getDouble("duration")

                val coords = route.getJSONObject("geometry").getJSONArray("coordinates")
                val points = (0 until coords.length()).map { i ->
                    val pair = coords.getJSONArray(i)
                    GeoPointData(lat = pair.getDouble(1), lon = pair.getDouble(0))
                }

                val legs = route.getJSONArray("legs")
                val rawSteps = if (legs.length() > 0) legs.getJSONObject(0).getJSONArray("steps") else JSONArray()
                val parsedSteps = (0 until rawSteps.length()).map { i ->
                    val s = rawSteps.getJSONObject(i)
                    val maneuver = s.getJSONObject("maneuver")
                    val type = maneuver.optString("type", "continue")
                    val modifier = maneuver.optString("modifier", "")
                    val locArr = maneuver.getJSONArray("location")
                    val street = s.optString("name", "").ifBlank { "Road" }
                    val (arrow, instr) = formatManeuver(type, modifier, street)
                    NavStep(
                        instruction = instr,
                        streetName = street,
                        arrow = arrow,
                        distanceMeters = s.optDouble("distance", 0.0),
                        location = GeoPointData(locArr.getDouble(1), locArr.getDouble(0))
                    )
                }

                lastAlertMilestone = Int.MAX_VALUE
                lastProjectedStepIdx = -1
                didProjectMapThisSession = false
                acquireNavWakeLock()

                val nextIdx = if (parsedSteps.size > 1) 1 else 0
                val distNext = parsedSteps.getOrNull(nextIdx)?.let {
                    haversineMeters(origin.lat, origin.lon, it.location.lat, it.location.lon)
                } ?: totalDist

                _state.value = _state.value.copy(
                    isNavigating = true,
                    routePoints = points,
                    steps = parsedSteps,
                    currentStepIndex = nextIdx,
                    distanceToNextTurnM = distNext,
                    remainingDistanceM = totalDist,
                    etaMinutes = (totalDurSec / 60.0).roundToInt().coerceAtLeast(1),
                    statusMessage = "Navigating to ${_state.value.destinationName}"
                )

                if (_state.value.turnAlertsEnabled) {
                    pushTurnAlertToWatch(parsedSteps.getOrNull(nextIdx), distNext)
                }
                refreshMiniMapPreview()
                if (_state.value.autoMiniMapEnabled) {
                    projectMiniMapToWatch()
                }
            }.onFailure { e ->
                _state.value = _state.value.copy(statusMessage = "Route error: ${e.message}")
            }
        }
    }

    fun stopNavigation() {
        releaseNavWakeLock()
        runCatching {
            if (isListeningGps) {
                locationManager.removeUpdates(gpsListener)
                isListeningGps = false
            }
        }
        val shouldRestore = didProjectMapThisSession && settings.restoreWatchFaceAfterNav.value
        didProjectMapThisSession = false
        lastAlertMilestone = Int.MAX_VALUE
        lastProjectedStepIdx = -1
        val restored = if (shouldRestore) bleManager.restoreLastWatchFace() else false
        _state.value = _state.value.copy(
            isNavigating = false,
            routePoints = emptyList(),
            steps = emptyList(),
            currentStepIndex = 0,
            hasLastWatchFace = bleManager.hasLastWatchFace(),
            statusMessage = if (restored) "Navigation stopped • Restoring last watch face..." else "Navigation stopped"
        )
    }

    private fun onLocationChanged(loc: Location) {
        val pos = GeoPointData(loc.latitude, loc.longitude)
        val st = _state.value
        val updatedState = st.copy(
            currentLocation = pos,
            currentBearingDeg = if (loc.hasBearing()) loc.bearing else st.currentBearingDeg,
            currentSpeedKmh = if (loc.hasSpeed()) loc.speed * 3.6f else 0f
        )
        _state.value = updatedState

        if (!updatedState.isNavigating || updatedState.steps.isEmpty()) return

        var stepIdx = updatedState.currentStepIndex.coerceIn(0, updatedState.steps.lastIndex)
        var step = updatedState.steps[stepIdx]
        var distToTurn = haversineMeters(pos.lat, pos.lon, step.location.lat, step.location.lon)

        // Advance to next maneuver when within 30m
        if (distToTurn < 30.0 && stepIdx < updatedState.steps.lastIndex) {
            stepIdx++
            step = updatedState.steps[stepIdx]
            distToTurn = haversineMeters(pos.lat, pos.lon, step.location.lat, step.location.lon)
            lastAlertMilestone = Int.MAX_VALUE
        }

        val dest = updatedState.destination
        val remDist = if (dest != null) haversineMeters(pos.lat, pos.lon, dest.lat, dest.lon) else distToTurn
        val speedMps = maxOf(loc.speed, if (updatedState.travelMode == TravelMode.WALK) 1.3f else 8.0f)
        val etaMin = (remDist / speedMps / 60.0).roundToInt().coerceAtLeast(1)

        _state.value = _state.value.copy(
            currentStepIndex = stepIdx,
            distanceToNextTurnM = distToTurn,
            remainingDistanceM = remDist,
            etaMinutes = etaMin
        )

        // Milestone-based 0xC5 turn alerts
        val milestone = when {
            distToTurn <= 35.0 -> 30
            distToTurn <= 100.0 -> 100
            distToTurn <= 250.0 -> 250
            distToTurn <= 550.0 -> 500
            else -> Int.MAX_VALUE
        }
        if (updatedState.turnAlertsEnabled && milestone < lastAlertMilestone) {
            lastAlertMilestone = milestone
            lastWakeAlertTs = System.currentTimeMillis()
            pushTurnAlertToWatch(step, distToTurn)
        } else if (updatedState.turnAlertsEnabled && updatedState.autoWakeNearTurn && distToTurn <= 300.0) {
            val now = System.currentTimeMillis()
            if (now - lastWakeAlertTs >= 14_000L) {
                lastWakeAlertTs = now
                pushTurnAlertToWatch(step, distToTurn)
            }
        }

        // Auto-project 360x360 Mini-Map dial on new step
        if (updatedState.autoMiniMapEnabled && stepIdx != lastProjectedStepIdx) {
            lastProjectedStepIdx = stepIdx
            projectMiniMapToWatch()
        }
    }

    private fun pushTurnAlertToWatch(step: NavStep?, distMeters: Double) {
        step ?: return
        val distLabel = if (distMeters >= 1000) "%.1fkm".format(distMeters / 1000.0) else "${distMeters.roundToInt()}m"
        val msg = "${step.arrow} $distLabel • ${step.instruction} (${_state.value.etaMinutes}m)"
        bleManager.sendWatchNotification(msg, appType = 4)
    }

    fun refreshMiniMapPreview() {
        scope.launch {
            val bmp = renderMiniMapBitmap()
            _state.value = _state.value.copy(miniMapPreview = bmp)
        }
    }

    private fun formatEtaLabel(minutes: Int): String =
        if (minutes >= 60) "${minutes / 60}h ${minutes % 60}m" else "$minutes min"

    fun projectMiniMapToWatch() {
        if (_state.value.isProjectingMap) return
        val uploadProg = bleManager.dialUploadProgress.value
        if (uploadProg != null && !bleManager.dialUploadFailed.value && uploadProg < 1f) {
            _state.value = _state.value.copy(statusMessage = "Mini-map upload in progress (${(uploadProg * 100).toInt()}%)...")
            return
        }
        scope.launch {
            _state.value = _state.value.copy(isProjectingMap = true, statusMessage = "Rendering 360×360 mini-map...")
            val st = _state.value
            val tileBmp = if (st.fastVectorMapEnabled) null else fetchCenterOsmTile(st.currentLocation)
            val step = st.steps.getOrNull(st.currentStepIndex)
            val distLabel = if (st.distanceToNextTurnM >= 1000) {
                "%.1f km".format(st.distanceToNextTurnM / 1000.0)
            } else {
                "${st.distanceToNextTurnM.roundToInt()} m"
            }
            val etaStr = formatEtaLabel(st.etaMinutes)
            val nextPt = step?.location?.let { it.lat to it.lon }
            val bin = WatchFaceBuilder.buildNavigationDial(
                osmTile = tileBmp,
                fastVectorMode = st.fastVectorMapEnabled,
                center = st.currentLocation?.let { it.lat to it.lon },
                routePoints = st.routePoints.map { it.lat to it.lon },
                nextTurnPoint = nextPt,
                distanceToTurnM = st.distanceToNextTurnM,
                bearingDeg = st.currentBearingDeg,
                arrow = step?.arrow ?: "⬆",
                distanceLabel = distLabel,
                streetLabel = step?.streetName ?: (st.destinationName ?: "Navigate"),
                etaLabel = etaStr,
                battery = bleManager.battery.value ?: 85
            )
            val preview = WatchFaceBuilder.renderNavigationPreview(
                osmTile = tileBmp,
                fastVectorMode = st.fastVectorMapEnabled,
                center = st.currentLocation?.let { it.lat to it.lon },
                routePoints = st.routePoints.map { it.lat to it.lon },
                nextTurnPoint = nextPt,
                distanceToTurnM = st.distanceToNextTurnM,
                bearingDeg = st.currentBearingDeg,
                arrow = step?.arrow ?: "⬆",
                distanceLabel = distLabel,
                streetLabel = step?.streetName ?: (st.destinationName ?: "Navigate"),
                etaLabel = etaStr,
                battery = bleManager.battery.value ?: 85
            )
            didProjectMapThisSession = true
            _state.value = _state.value.copy(
                miniMapPreview = preview,
                isProjectingMap = false,
                hasLastWatchFace = bleManager.hasLastWatchFace(),
                statusMessage = "Projecting mini-map (${bin.size / 1024} KB) to watch..."
            )
            bleManager.uploadWatchFace(bin, isNavigationOverlay = true)
        }
    }

    private suspend fun renderMiniMapBitmap(): Bitmap {
        val st = _state.value
        val tileBmp = if (st.fastVectorMapEnabled) null else fetchCenterOsmTile(st.currentLocation)
        val step = st.steps.getOrNull(st.currentStepIndex)
        val distLabel = if (st.distanceToNextTurnM >= 1000) {
            "%.1f km".format(st.distanceToNextTurnM / 1000.0)
        } else {
            "${st.distanceToNextTurnM.roundToInt()} m"
        }
        return WatchFaceBuilder.renderNavigationPreview(
            osmTile = tileBmp,
            fastVectorMode = st.fastVectorMapEnabled,
            center = st.currentLocation?.let { it.lat to it.lon },
            routePoints = st.routePoints.map { it.lat to it.lon },
            nextTurnPoint = step?.location?.let { it.lat to it.lon },
            distanceToTurnM = st.distanceToNextTurnM,
            bearingDeg = st.currentBearingDeg,
            arrow = step?.arrow ?: "⬆",
            distanceLabel = distLabel,
            streetLabel = step?.streetName ?: (st.destinationName ?: "Navigate"),
            etaLabel = formatEtaLabel(st.etaMinutes),
            battery = bleManager.battery.value ?: 85
        )
    }

    private fun fetchCenterOsmTile(center: GeoPointData?): Bitmap? {
        center ?: return null
        return runCatching {
            val zoom = 16
            val n = 1 shl zoom
            val xTile = ((center.lon + 180.0) / 360.0 * n).toInt().coerceIn(0, n - 1)
            val latRad = Math.toRadians(center.lat)
            val yTile = ((1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * n).toInt().coerceIn(0, n - 1)
            val url = URL("https://tile.openstreetmap.org/$zoom/$xTile/$yTile.png")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 4000
                readTimeout = 4000
                setRequestProperty("User-Agent", "DWear-Android/1.0")
            }
            val bmp = conn.inputStream.use { BitmapFactory.decodeStream(it) }
            conn.disconnect()
            bmp
        }.getOrNull()
    }

    private fun formatManeuver(type: String, modifier: String, street: String): Pair<String, String> {
        return when {
            type == "arrive" -> "🏁" to "Arrive at destination"
            type == "roundabout" || type == "rotary" -> "↺" to "Roundabout onto $street"
            modifier.contains("sharp left") -> "↙" to "Sharp left onto $street"
            modifier.contains("slight left") -> "↖" to "Slight left onto $street"
            modifier.contains("left") -> "↰" to "Turn left onto $street"
            modifier.contains("sharp right") -> "↘" to "Sharp right onto $street"
            modifier.contains("slight right") -> "↗" to "Slight right onto $street"
            modifier.contains("right") -> "↱" to "Turn right onto $street"
            modifier.contains("uturn") -> "⤿" to "U-turn onto $street"
            else -> "⬆" to "Continue on $street"
        }
    }

    private fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        return 2 * r * asin(sqrt(a))
    }
}
