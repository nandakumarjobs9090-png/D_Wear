package com.openwear.data.repository

import com.openwear.ble.BleConnectionState
import com.openwear.ble.BleManager
import com.openwear.data.db.HealthDao
import com.openwear.data.model.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class HealthRepository @Inject constructor(
    private val dao: HealthDao,
    private val bleManager: BleManager,
    private val settings: SettingsRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    val liveHeartRate: StateFlow<Int?> = bleManager.heartRate
    val liveSteps: StateFlow<Int?> = bleManager.steps
    val liveSpO2: StateFlow<Int?> = bleManager.spO2
    val liveBattery: StateFlow<Int?> = bleManager.battery
    
    val liveCalories: StateFlow<Int?> = bleManager.calories
    val liveDistanceMeters: StateFlow<Float?> = bleManager.distanceMeters

    init {
        observeConnectionEvents()
        observeAndPersist()
    }

    private fun observeConnectionEvents() {
        // Real watch data only — never seed fake/mock sleep or SpO2 history.
    }

    private fun observeAndPersist() {
        scope.launch {
            bleManager.heartRate.collect { hr ->
                hr?.let {
                    dao.insertHeartRate(
                        HeartRateEntity(timestamp = System.currentTimeMillis(), bpm = it)
                    )
                }
            }
        }
        scope.launch {
            bleManager.dailyStepsFlow.collect { sync ->
                val existing = dao.getStepsForDateSync(sync.date)?.count ?: 0
                if (sync.isFullHistory || sync.totalSteps >= existing) {
                    val calories = settings.computeCalories(sync.totalSteps)
                    val distanceM = settings.computeDistanceMeters(sync.totalSteps)
                    dao.deleteTodaySteps(sync.date)
                    dao.insertSteps(
                        StepsEntity(
                            date = sync.date,
                            count = sync.totalSteps,
                            calories = calories,
                            distanceMeters = distanceM
                        )
                    )
                }
            }
        }
        scope.launch {
            bleManager.hrHistoryFlow.collect { samples ->
                samples.forEach { sample ->
                    dao.deleteHeartRateAt(sample.timestamp)
                    dao.insertHeartRate(
                        HeartRateEntity(
                            timestamp = sample.timestamp,
                            bpm = sample.bpm,
                            source = "historical"
                        )
                    )
                }
            }
        }
        scope.launch {
            bleManager.spo2HistoryFlow.collect { samples ->
                samples.forEach { sample ->
                    dao.deleteSpO2At(sample.timestamp)
                    dao.insertSpO2(
                        SpO2Entity(
                            timestamp = sample.timestamp,
                            percent = sample.percent
                        )
                    )
                }
            }
        }
        scope.launch {
            bleManager.sleepSessionFlow.collect { session ->
                dao.deleteSleepForDate(session.date)
                dao.insertSleep(
                    SleepEntity(
                        date = session.date,
                        startTimestamp = session.startTimestamp,
                        endTimestamp = session.endTimestamp,
                        totalMs = session.totalMs,
                        deepMs = session.deepMs,
                        lightMs = session.lightMs,
                        remMs = session.remMs,
                        awakeMs = session.awakeMs,
                        score = session.score,
                        efficiency = session.efficiency
                    )
                )
            }
        }
        scope.launch {
            bleManager.spO2.collect { spo2 ->
                spo2?.let {
                    dao.insertSpO2(
                        SpO2Entity(timestamp = System.currentTimeMillis(), percent = it)
                    )
                }
            }
        }
        scope.launch {
            bleManager.moodStressState.collect { ms ->
                ms?.let {
                    dao.insertStressRecord(
                        StressRecordEntity(
                            timestamp = it.timestamp,
                            stress = it.stress,
                            fatigue = it.fatigue,
                            mood = it.mood
                        )
                    )
                }
            }
        }
    }

    // --- Heart Rate ---
    fun getRecentHeartRates(limit: Int = 100): Flow<List<HeartRateEntity>> =
        dao.getRecentHeartRates(limit)

    suspend fun getLatestHeartRate(): HeartRateEntity? = withContext(Dispatchers.IO) {
        dao.getLatestHeartRate()
    }

    suspend fun getHRStats(hoursBack: Int = 24): Triple<Int, Int, Float> {
        val since = System.currentTimeMillis() - hoursBack * 3600_000L
        val min = dao.getMinHeartRateSince(since) ?: 0
        val max = dao.getMaxHeartRateSince(since) ?: 0
        val avg = dao.getAvgHeartRateSince(since) ?: 0f
        return Triple(min, max, avg)
    }

    // --- Steps ---
    fun getTodaySteps(): Flow<StepsEntity?> = dao.getStepsForDate(dateFormat.format(Date()))
    fun getWeeklySteps(): Flow<List<StepsEntity>> = dao.getRecentDays(7)

    // --- Sleep ---
    fun getLastNightSleep(): Flow<SleepEntity?> = dao.getLastNightSleep()
    fun getWeeklySleep(): Flow<List<SleepEntity>> = dao.getRecentSleep(7)

    // --- SpO2 ---
    fun getRecentSpO2(): Flow<List<SpO2Entity>> = dao.getRecentSpO2(50)
    fun getLatestSpO2(): Flow<List<SpO2Entity>> = dao.getRecentSpO2(1)

    // --- Workouts ---
    fun getRecentWorkouts(): Flow<List<WorkoutEntity>> = dao.getRecentWorkouts(50)

    suspend fun saveWorkout(workout: WorkoutEntity) = withContext(Dispatchers.IO) {
        dao.insertWorkout(workout)
    }

    // --- Breath Training ---
    fun getRecentBreathSessions(): Flow<List<BreathSessionEntity>> = dao.getRecentBreathSessions(30)

    suspend fun saveBreathSession(session: BreathSessionEntity) = withContext(Dispatchers.IO) {
        dao.insertBreathSession(session)
    }

    // --- Stress / Fatigue / Mood ---
    fun getRecentStressRecords(): Flow<List<StressRecordEntity>> = dao.getRecentStressRecords(30)

    suspend fun saveStressCheckIn(stress: Int, fatigue: Int, mood: Int) = withContext(Dispatchers.IO) {
        dao.insertStressRecord(
            StressRecordEntity(
                timestamp = System.currentTimeMillis(),
                stress = stress.coerceIn(0, 100),
                fatigue = fatigue.coerceIn(0, 100),
                mood = mood.coerceIn(0, 2)
            )
        )
    }

    suspend fun exportHealthData(context: android.content.Context, format: ExportFormat): java.io.File? = withContext(Dispatchers.IO) {
        val steps = dao.getRecentDays(30).first()
        val hrs = dao.getRecentHeartRates(500).first()
        val sleeps = dao.getRecentSleep(30).first()
        val workouts = dao.getRecentWorkouts(50).first()

        val dir = java.io.File(context.getExternalFilesDir(null), "OpenWear/exports").apply { mkdirs() }
        val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())

        when (format) {
            ExportFormat.CSV -> {
                val file = java.io.File(dir, "openwear_health_$ts.csv")
                val sb = StringBuilder()
                sb.appendLine("type,date_or_timestamp,value1,value2,value3")
                steps.forEach { sb.appendLine("steps,${it.date},${it.count},${it.calories},${it.distanceMeters}") }
                hrs.forEach { sb.appendLine("heart_rate,${it.timestamp},${it.bpm},${it.source},") }
                sleeps.forEach { sb.appendLine("sleep,${it.date},${it.totalMs / 60000},${it.deepMs / 60000},${it.lightMs / 60000}") }
                workouts.forEach { sb.appendLine("workout,${it.startTimestamp},${it.type},${it.steps},${it.calories}") }
                file.writeText(sb.toString())
                file
            }
            ExportFormat.JSON -> {
                val file = java.io.File(dir, "openwear_health_$ts.json")
                val root = org.json.JSONObject().apply {
                    put("exported_at", ts)
                    put("steps", org.json.JSONArray().apply {
                        steps.forEach { s ->
                            put(org.json.JSONObject().apply {
                                put("date", s.date); put("steps", s.count); put("calories", s.calories); put("distance_m", s.distanceMeters)
                            })
                        }
                    })
                    put("heart_rate", org.json.JSONArray().apply {
                        hrs.forEach { h ->
                            put(org.json.JSONObject().apply {
                                put("timestamp", h.timestamp); put("bpm", h.bpm); put("source", h.source)
                            })
                        }
                    })
                    put("sleep", org.json.JSONArray().apply {
                        sleeps.forEach { sl ->
                            put(org.json.JSONObject().apply {
                                put("date", sl.date); put("total_min", sl.totalMs / 60000); put("deep_min", sl.deepMs / 60000); put("light_min", sl.lightMs / 60000); put("score", sl.score)
                            })
                        }
                    })
                    put("workouts", org.json.JSONArray().apply {
                        workouts.forEach { w ->
                            put(org.json.JSONObject().apply {
                                put("type", w.type); put("start", w.startTimestamp); put("end", w.endTimestamp); put("steps", w.steps); put("calories", w.calories); put("avg_hr", w.avgHeartRate)
                            })
                        }
                    })
                }
                file.writeText(root.toString(2))
                file
            }
        }
    }

    // --- Devices ---
    fun getAllDevices(): Flow<List<DeviceEntity>> = dao.getAllDevices()

    suspend fun saveDevice(mac: String, name: String) {
        dao.insertDevice(DeviceEntity(macAddress = mac, name = name))
    }

    suspend fun updateDeviceStatus(mac: String, battery: Int) {
        dao.updateDeviceStatus(mac, battery, System.currentTimeMillis())
    }

    // --- Helper: weekly step labels (oldest-first to match DB getRecentDays) ---
    fun getWeekDayLabels(): List<String> {
        val days = mutableListOf<String>()
        val cal = Calendar.getInstance()
        val fmt = SimpleDateFormat("EEE", Locale.US)
        for (i in 6 downTo 0) {
            cal.time = Date()
            cal.add(Calendar.DAY_OF_YEAR, -i)
            days.add(fmt.format(cal.time))
        }
        return days
    }
}
