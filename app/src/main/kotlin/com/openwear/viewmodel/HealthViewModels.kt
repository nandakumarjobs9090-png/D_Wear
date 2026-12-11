package com.openwear.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.openwear.ble.BleManager
import com.openwear.ble.WorkoutRealtimeSync
import com.openwear.data.model.BreathSessionEntity
import com.openwear.data.model.ExportFormat
import com.openwear.data.model.HeartRateEntity
import com.openwear.data.model.SpO2Entity
import com.openwear.data.model.StressRecordEntity
import com.openwear.data.model.WorkoutEntity
import com.openwear.data.repository.HealthRepository
import com.openwear.data.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HealthUiState(
    val liveHeartRate: Int? = null,
    val liveSpO2: Int? = null,
    val minHR: Int = 0,
    val maxHR: Int = 0,
    val avgHR: Float = 0f,
    val restingHR: Int = 0,
    val hrSamples: List<HeartRateEntity> = emptyList(),
    val spO2Samples: List<SpO2Entity> = emptyList(),
    val avgSpO2: Float = 0f,
    val isMeasuringHr: Boolean = false,
    val isMeasuringSpo2: Boolean = false,
    val moodStress: BleManager.MoodStressSync? = null,
    val isMeasuringMoodStress: Boolean = false,
    val isBreathingActive: Boolean = false,
    val breathDurationSec: Int = 60,
    val breathRemainingSec: Int = 60,
    val breathPhase: String = "Ready",
    val breathBeforeHr: Int? = null,
    val breathAfterHr: Int? = null,
    val breathLowestHr: Int? = null,
    val breathImprovementText: String? = null,
    val breathHistory: List<BreathSessionEntity> = emptyList(),
    val stressHistory: List<StressRecordEntity> = emptyList(),
    val exportMessage: String? = null
)

@HiltViewModel
class HealthViewModel @Inject constructor(
    private val repository: HealthRepository,
    private val bleManager: BleManager,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow(HealthUiState())
    val uiState: StateFlow<HealthUiState> = _uiState.asStateFlow()

    fun toggleHrMeasurement() {
        val next = !_uiState.value.isMeasuringHr
        _uiState.value = _uiState.value.copy(isMeasuringHr = next)
        bleManager.setHrMeasurement(next)
    }

    fun toggleSpo2Measurement() {
        val next = !_uiState.value.isMeasuringSpo2
        _uiState.value = _uiState.value.copy(isMeasuringSpo2 = next)
        bleManager.setSpo2Measurement(next)
    }

    private var breathJob: kotlinx.coroutines.Job? = null

    fun toggleMoodStressMeasurement() {
        val next = !_uiState.value.isMeasuringMoodStress
        bleManager.setMoodStressMeasurement(next)
    }

    fun syncMoodStress() {
        bleManager.syncMoodStressToday()
    }

    /**
     * DIZO Watch R Talk Go (RH304V001797) firmware does not emit native 0x44 stress/fatigue/mood packets.
     * Computes an app-side estimate from the watch's 24h Heart Rate & last night's Sleep data plus optional user mood check-in,
     * and persists the record to Room so trends and breathing suggestions still work.
     */
    fun estimateStressFromWatchData(moodChoice: Int? = null) {
        viewModelScope.launch {
            val (minHr, maxHr, avgHr) = repository.getHRStats(24)
            val latestHr = repository.getLatestHeartRate()?.bpm
            val sleep = repository.getLastNightSleep().first()

            val hrBaseline = if (avgHr > 0f) avgHr else (latestHr?.toFloat() ?: 72f)
            val currentHr = uiState.value.liveHeartRate ?: latestHr ?: hrBaseline.toInt()
            val hrRange = if (maxHr > minHr && minHr > 0) (maxHr - minHr) else 0

            val hrElevation = (currentHr - 65).coerceAtLeast(0) * 1.1f
            val avgStress = (hrBaseline - 62f).coerceAtLeast(0f) * 0.9f
            val sleepPenalty = when {
                sleep == null -> 10f
                sleep.totalMs < 5 * 3_600_000L -> 20f
                sleep.totalMs < (6.5 * 3_600_000L).toLong() -> 10f
                else -> 0f
            }
            val stress = (22f + hrElevation * 0.55f + avgStress * 0.45f + sleepPenalty)
                .toInt().coerceIn(15, 92)

            val sleepHours = (sleep?.totalMs ?: (6.5 * 3_600_000L).toLong()) / 3_600_000f
            val sleepDeficit = (8f - sleepHours).coerceIn(0f, 5f) * 12f
            val scorePenalty = if (sleep != null && sleep.score in 1..100) {
                (85 - sleep.score).coerceAtLeast(0) * 0.45f
            } else {
                8f
            }
            val fatigue = (18f + sleepDeficit + scorePenalty + (hrRange * 0.15f))
                .toInt().coerceIn(15, 92)

            val mood = moodChoice?.coerceIn(0, 2) ?: when {
                stress <= 42 && fatigue <= 45 -> 2
                stress >= 70 || fatigue >= 72 -> 0
                else -> 1
            }

            repository.saveStressCheckIn(stress = stress, fatigue = fatigue, mood = mood)
            _uiState.update {
                it.copy(
                    moodStress = BleManager.MoodStressSync(
                        mood = mood,
                        stress = stress,
                        fatigue = fatigue
                    )
                )
            }
        }
    }

    fun setBreathDuration(seconds: Int) {
        if (_uiState.value.isBreathingActive) return
        _uiState.value = _uiState.value.copy(
            breathDurationSec = seconds,
            breathRemainingSec = seconds
        )
    }

    fun startBreathSession() {
        if (_uiState.value.isBreathingActive) return
        val total = _uiState.value.breathDurationSec
        val initialHr = _uiState.value.liveHeartRate
        _uiState.value = _uiState.value.copy(
            isBreathingActive = true,
            breathRemainingSec = total,
            breathPhase = "Inhale",
            breathBeforeHr = initialHr,
            breathAfterHr = null,
            breathLowestHr = initialHr,
            breathImprovementText = null
        )
        bleManager.setHrMeasurement(true)
        breathJob?.cancel()
        breathJob = viewModelScope.launch {
            var remaining = total
            while (remaining > 0 && _uiState.value.isBreathingActive) {
                val elapsed = total - remaining
                val cycle = elapsed % 14 // 4s Inhale, 4s Hold, 6s Exhale
                val phase = when {
                    cycle < 4 -> "Inhale (4s)"
                    cycle < 8 -> "Hold (4s)"
                    else -> "Exhale (6s)"
                }
                val curHr = _uiState.value.liveHeartRate
                val before = _uiState.value.breathBeforeHr ?: curHr
                val lowest = listOfNotNull(_uiState.value.breathLowestHr, curHr).minOrNull()
                _uiState.value = _uiState.value.copy(
                    breathRemainingSec = remaining,
                    breathPhase = phase,
                    breathBeforeHr = before,
                    breathLowestHr = lowest
                )
                kotlinx.coroutines.delay(1000L)
                remaining--
            }
            finishBreathSession()
        }
    }

    fun stopBreathSession() {
        breathJob?.cancel()
        finishBreathSession()
    }

    private fun finishBreathSession() {
        if (!_uiState.value.isBreathingActive) return
        bleManager.setHrMeasurement(false)
        val before = _uiState.value.breathBeforeHr
        val after = _uiState.value.liveHeartRate
        val lowest = _uiState.value.breathLowestHr
        val summary = when {
            before != null && after != null -> {
                val drop = before - after
                when {
                    drop > 0 -> "Improved: -$drop bpm (calmer)"
                    drop == 0 -> "Steady at $after bpm"
                    else -> "Heart rate +${-drop} bpm"
                }
            }
            else -> "Session complete (wear watch for HR comparison)"
        }
        _uiState.value = _uiState.value.copy(
            isBreathingActive = false,
            breathRemainingSec = _uiState.value.breathDurationSec,
            breathPhase = "Complete",
            breathAfterHr = after,
            breathLowestHr = lowest,
            breathImprovementText = summary
        )
        val bHr = before ?: after ?: 0
        val aHr = after ?: before ?: 0
        val lHr = lowest ?: minOf(bHr, aHr)
        val drop = if (before != null && after != null) before - after else 0
        viewModelScope.launch {
            repository.saveBreathSession(
                BreathSessionEntity(
                    timestamp = System.currentTimeMillis(),
                    durationSec = _uiState.value.breathDurationSec,
                    beforeHr = bHr,
                    lowestHr = lHr,
                    afterHr = aHr,
                    bpmDrop = drop
                )
            )
        }
    }

    fun exportHealthData(format: ExportFormat) {
        viewModelScope.launch {
            val file = repository.exportHealthData(context, format)
            _uiState.value = _uiState.value.copy(
                exportMessage = file?.let { "Saved to OpenWear/exports/${it.name}" } ?: "Export failed"
            )
        }
    }

    init {
        viewModelScope.launch {
            repository.liveHeartRate.collect { hr ->
                _uiState.value = _uiState.value.copy(liveHeartRate = hr)
            }
        }
        viewModelScope.launch {
            repository.liveSpO2.collect { spo2 ->
                _uiState.value = _uiState.value.copy(liveSpO2 = spo2)
            }
        }
        viewModelScope.launch {
            repository.getRecentHeartRates(200).collect { samples ->
                _uiState.value = _uiState.value.copy(hrSamples = samples)
                if (repository.liveHeartRate.value == null && samples.isNotEmpty()) {
                    _uiState.value = _uiState.value.copy(liveHeartRate = samples.first().bpm)
                }
            }
        }
        viewModelScope.launch {
            repository.getRecentSpO2().collect { samples ->
                _uiState.value = _uiState.value.copy(spO2Samples = samples)
                if (repository.liveSpO2.value == null && samples.isNotEmpty()) {
                    _uiState.value = _uiState.value.copy(liveSpO2 = samples.first().percent)
                }
            }
        }
        viewModelScope.launch {
            val (min, max, avg) = repository.getHRStats(24)
            _uiState.value = _uiState.value.copy(minHR = min, maxHR = max, avgHR = avg)
        }
        viewModelScope.launch {
            bleManager.moodStressState.collect { ms ->
                _uiState.value = _uiState.value.copy(moodStress = ms)
            }
        }
        viewModelScope.launch {
            bleManager.isMoodStressMeasuring.collect { m ->
                _uiState.value = _uiState.value.copy(isMeasuringMoodStress = m)
            }
        }
        viewModelScope.launch {
            repository.getRecentBreathSessions().collect { list ->
                _uiState.value = _uiState.value.copy(breathHistory = list)
            }
        }
        viewModelScope.launch {
            repository.getRecentStressRecords().collect { list ->
                _uiState.value = _uiState.value.copy(stressHistory = list)
            }
        }
    }
}

data class ActivityUiState(
    val todaySteps: Int = 0,
    val stepsGoal: Int = 8000,
    val todayCalories: Int = 0,
    val todayDistanceKm: Float = 0f,
    val activeMinutes: Int = 0,
    val weeklyStepData: List<Int> = emptyList(),
    val weekLabels: List<String> = emptyList(),
    val isWorkoutActive: Boolean = false,
    val workoutRealtime: WorkoutRealtimeSync? = null,
    val recentWorkouts: List<WorkoutEntity> = emptyList(),
    val favoriteWorkouts: Set<String> = emptySet(),
    val gpxMessage: String? = null
)

@HiltViewModel
class ActivityViewModel @Inject constructor(
    private val repository: HealthRepository,
    private val settings: SettingsRepository,
    private val bleManager: BleManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(ActivityUiState())
    val uiState: StateFlow<ActivityUiState> = _uiState.asStateFlow()
    private var workoutStartTs: Long = 0L
    private var workoutMaxHr: Int = 0
    private var workoutHrSum: Int = 0
    private var workoutHrCount: Int = 0
    private var zoneLightSec: Int = 0
    private var zoneModerateSec: Int = 0
    private var zoneVigorousSec: Int = 0
    private var zonePeakSec: Int = 0

    fun toggleFavoriteWorkout(name: String) {
        settings.toggleFavoriteWorkout(name)
    }

    fun exportWorkoutGpx(context: Context, workout: WorkoutEntity) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                val dir = java.io.File(context.getExternalFilesDir(null), "OpenWear/exports").apply { mkdirs() }
                val safeType = workout.type.replace(Regex("[^A-Za-z0-9_-]"), "_")
                val file = java.io.File(dir, "DWear_${safeType}_${workout.startTimestamp}.gpx")
                val iso = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US).apply {
                    timeZone = java.util.TimeZone.getTimeZone("UTC")
                }
                val gpx = """<?xml version="1.0" encoding="UTF-8"?>
<gpx version="1.1" creator="D Wear">
  <metadata>
    <name>${workout.type} (${workout.calories} kcal, ${workout.steps} steps)</name>
    <time>${iso.format(java.util.Date(workout.startTimestamp))}</time>
  </metadata>
  <trk>
    <name>${workout.type}</name>
    <desc>Avg HR: ${workout.avgHeartRate} bpm, Max HR: ${workout.maxHeartRate} bpm, Dist: ${workout.distanceMeters} m</desc>
    <trkseg>
      <trkpt lat="0.0" lon="0.0"><time>${iso.format(java.util.Date(workout.startTimestamp))}</time></trkpt>
      <trkpt lat="0.0" lon="0.0"><time>${iso.format(java.util.Date(workout.endTimestamp))}</time></trkpt>
    </trkseg>
  </trk>
</gpx>"""
                file.writeText(gpx)
                _uiState.value = _uiState.value.copy(gpxMessage = "Saved OpenWear/exports/${file.name}")
            }
        }
    }

    fun startWorkout(sportType: Int) {
        workoutStartTs = System.currentTimeMillis()
        workoutMaxHr = 0
        workoutHrSum = 0
        workoutHrCount = 0
        zoneLightSec = 0
        zoneModerateSec = 0
        zoneVigorousSec = 0
        zonePeakSec = 0
        bleManager.startWorkout(sportType)
    }

    fun stopWorkout() {
        val rt = bleManager.workoutRealtime.value
        val sportType = rt?.sportType ?: 0x23
        bleManager.stopWorkout(sportType)
        if (workoutStartTs > 0L) {
            val endTs = System.currentTimeMillis()
            val startTs = workoutStartTs
            val avgHr = if (workoutHrCount > 0) workoutHrSum / workoutHrCount else (rt?.hr ?: 0)
            val maxHr = maxOf(workoutMaxHr, rt?.hr ?: 0)
            val l = zoneLightSec; val m = zoneModerateSec; val v = zoneVigorousSec; val p = zonePeakSec
            workoutStartTs = 0L
            viewModelScope.launch {
                repository.saveWorkout(
                    WorkoutEntity(
                        type = rt?.sportName ?: "Workout",
                        startTimestamp = startTs,
                        endTimestamp = endTs,
                        steps = rt?.steps ?: 0,
                        calories = rt?.calories ?: 0,
                        distanceMeters = rt?.distanceMeters ?: 0f,
                        avgHeartRate = avgHr,
                        maxHeartRate = maxHr,
                        zoneLightSec = l,
                        zoneModerateSec = m,
                        zoneVigorousSec = v,
                        zonePeakSec = p
                    )
                )
            }
        }
    }

    init {
        viewModelScope.launch {
            settings.stepsGoal.collect { goal ->
                _uiState.value = _uiState.value.copy(stepsGoal = goal)
            }
        }
        viewModelScope.launch {
            repository.getTodaySteps().collect { today ->
                if (repository.liveSteps.value == null) {
                    _uiState.value = _uiState.value.copy(
                        todaySteps = today?.count ?: 0,
                        todayCalories = today?.calories ?: 0,
                        todayDistanceKm = (today?.distanceMeters ?: 0f) / 1000f
                    )
                }
            }
        }
        viewModelScope.launch {
            repository.getWeeklySteps().collect { days ->
                val dateFormat = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
                val labelFormat = java.text.SimpleDateFormat("EEE", java.util.Locale.US)
                
                val weeklyData = (6 downTo 0).map { offset ->
                    val cal = java.util.Calendar.getInstance()
                    cal.add(java.util.Calendar.DAY_OF_YEAR, -offset)
                    val dateStr = dateFormat.format(cal.time)
                    val label = labelFormat.format(cal.time)
                    
                    val count = days.find { it.date == dateStr }?.count ?: 0
                    Pair(label, count)
                }
                _uiState.value = _uiState.value.copy(
                    weeklyStepData = weeklyData.map { it.second },
                    weekLabels = weeklyData.map { it.first }
                )
            }
        }
        viewModelScope.launch {
            repository.liveSteps.collect { steps ->
                steps?.let { stepCount ->
                    _uiState.value = _uiState.value.copy(todaySteps = stepCount)
                    if (repository.liveCalories.value == null) {
                        _uiState.value = _uiState.value.copy(todayCalories = settings.computeCalories(stepCount))
                    }
                    if (repository.liveDistanceMeters.value == null) {
                        _uiState.value = _uiState.value.copy(todayDistanceKm = settings.computeDistanceMeters(stepCount) / 1000f)
                    }
                }
            }
        }
        viewModelScope.launch {
            repository.liveCalories.collect { calories ->
                calories?.let { _uiState.value = _uiState.value.copy(todayCalories = it) }
            }
        }
        viewModelScope.launch {
            repository.liveDistanceMeters.collect { distance ->
                distance?.let { _uiState.value = _uiState.value.copy(todayDistanceKm = it / 1000f) }
            }
        }
        viewModelScope.launch {
            bleManager.isWorkoutActive.collect { active ->
                _uiState.value = _uiState.value.copy(isWorkoutActive = active)
            }
        }
        viewModelScope.launch {
            bleManager.workoutRealtime.collect { rt ->
                _uiState.value = _uiState.value.copy(workoutRealtime = rt)
                val hr = rt?.hr ?: 0
                if (_uiState.value.isWorkoutActive && hr in 35..220) {
                    workoutHrSum += hr
                    workoutHrCount++
                    if (hr > workoutMaxHr) workoutMaxHr = hr
                    when {
                        hr < 115 -> zoneLightSec += 2
                        hr < 140 -> zoneModerateSec += 2
                        hr < 165 -> zoneVigorousSec += 2
                        else -> zonePeakSec += 2
                    }
                }
            }
        }
        viewModelScope.launch {
            settings.favoriteWorkouts.collect { favs ->
                _uiState.value = _uiState.value.copy(favoriteWorkouts = favs)
            }
        }
        viewModelScope.launch {
            repository.getRecentWorkouts().collect { list ->
                _uiState.value = _uiState.value.copy(recentWorkouts = list)
            }
        }
    }
}

data class SleepUiState(
    val lastNightHours: Float = 0f,
    val lastNightDeepHours: Float = 0f,
    val lastNightLightHours: Float = 0f,
    val lastNightRemHours: Float = 0f,
    val lastNightAwakeHours: Float = 0f,
    val sleepScore: Int = 0,
    val sleepEfficiency: Float = 0f,
    val weeklySleepHours: List<Float> = emptyList(),
    val weekLabels: List<String> = emptyList(),
    val avgSleepHours: Float = 0f,
    val sleepGoalHours: Float = 7.5f,
    val sleepPacketLogs: List<String> = emptyList()
)

@HiltViewModel
class SleepViewModel @Inject constructor(
    private val repository: HealthRepository,
    private val bleManager: BleManager,
    private val settings: SettingsRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(SleepUiState())
    val uiState: StateFlow<SleepUiState> = _uiState.asStateFlow()

    fun syncSleepNow() {
        bleManager.requestSync()
    }

    fun adjustSleepGoal(delta: Float) {
        settings.setSleepGoalHours(_uiState.value.sleepGoalHours + delta)
    }

    init {
        viewModelScope.launch {
            repository.getLastNightSleep().collect { sleep ->
                sleep?.let {
                    _uiState.value = _uiState.value.copy(
                        lastNightHours = it.totalMs / 3_600_000f,
                        lastNightDeepHours = it.deepMs / 3_600_000f,
                        lastNightLightHours = it.lightMs / 3_600_000f,
                        lastNightRemHours = it.remMs / 3_600_000f,
                        lastNightAwakeHours = it.awakeMs / 3_600_000f,
                        sleepScore = it.score,
                        sleepEfficiency = it.efficiency
                    )
                }
            }
        }
        viewModelScope.launch {
            repository.getWeeklySleep().collect { days ->
                val labels = repository.getWeekDayLabels()
                val hours = days.map { it.totalMs / 3_600_000f }
                val avg = if (hours.isNotEmpty()) hours.average().toFloat() else 0f
                _uiState.value = _uiState.value.copy(
                    weeklySleepHours = hours,
                    weekLabels = labels,
                    avgSleepHours = avg
                )
            }
        }
        viewModelScope.launch {
            bleManager.sleepPacketLogs.collect { logs ->
                _uiState.value = _uiState.value.copy(sleepPacketLogs = logs)
            }
        }
        viewModelScope.launch {
            settings.sleepGoalHours.collect { goal ->
                _uiState.value = _uiState.value.copy(sleepGoalHours = goal)
            }
        }
    }
}
