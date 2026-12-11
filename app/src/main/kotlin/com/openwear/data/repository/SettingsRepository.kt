package com.openwear.data.repository

import android.content.Context
import android.content.SharedPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("openwear_settings", Context.MODE_PRIVATE)

    companion object {
        private const val KEY_STEPS_GOAL = "steps_goal"
        private const val KEY_HEIGHT_CM = "height_cm"
        private const val KEY_WEIGHT_KG = "weight_kg"
        private const val KEY_UNIT_METRIC = "unit_metric"
        private const val KEY_NOTIFY_STEPS = "notify_steps"
        private const val KEY_NOTIFY_HR = "notify_hr"
        private const val KEY_RAISE_TO_WAKE = "raise_to_wake"
        private const val KEY_CLOCK_24H = "clock_24h"
        private const val KEY_CONTINUOUS_HR = "continuous_hr_24h"
        private const val KEY_AUTO_SPO2 = "auto_spo2"
        private const val KEY_WATCH_NOTIFICATIONS = "watch_notifications"
        private const val KEY_SEDENTARY_ENABLED = "sedentary_enabled"
        private const val KEY_SEDENTARY_INTERVAL = "sedentary_interval"
        private const val KEY_DRINK_ENABLED = "drink_enabled"
        private const val KEY_DRINK_INTERVAL = "drink_interval"
        private const val KEY_DND_ENABLED = "dnd_enabled"
        private const val KEY_DND_START_HOUR = "dnd_start_hour"
        private const val KEY_DND_END_HOUR = "dnd_end_hour"
        private const val KEY_ALARM_ENABLED = "alarm_enabled"
        private const val KEY_ALARM_HOUR = "alarm_hour"
        private const val KEY_ALARM_MINUTE = "alarm_minute"
        private const val KEY_AUTO_RECONNECT = "auto_reconnect"
        private const val KEY_LAST_DEVICE_MAC = "last_device_mac"
        private const val KEY_FAVORITE_WORKOUTS = "favorite_workouts"
        private const val KEY_NOTIFY_FILTER_ENABLED = "notify_filter_enabled"
        private const val KEY_ALLOWED_NOTIFY_PACKAGES = "allowed_notify_packages"
        private const val KEY_SUMMARY_ORDER = "summary_card_order"
        private const val KEY_SUMMARY_HIDDEN = "summary_card_hidden"
        private const val KEY_GMAPS_BRIDGE = "gmaps_bridge_enabled"
        private const val KEY_SLEEP_GOAL = "sleep_goal_hours"
        private const val KEY_WATER_GLASSES = "water_glasses"
        private const val KEY_WATER_DATE = "water_date"
        private const val KEY_ALARMS_JSON = "alarms_json"
        private const val KEY_DAY_FACE_ID = "day_face_id"
        private const val KEY_NIGHT_FACE_ID = "night_face_id"
        private const val KEY_AUTO_DAY_NIGHT_FACE = "auto_day_night_face"
        private const val KEY_RESTORE_FACE_AFTER_NAV = "restore_face_after_nav"
        private const val DEFAULT_STEPS_GOAL = 8000
        private const val DEFAULT_HEIGHT_CM = 170
        private const val DEFAULT_WEIGHT_KG = 70
        val DEFAULT_SUMMARY_ORDER = listOf("heart_rate", "sleep", "spo2", "stress", "weather", "workout")
    }

    private val _stepsGoal = MutableStateFlow(prefs.getInt(KEY_STEPS_GOAL, DEFAULT_STEPS_GOAL))
    val stepsGoal: StateFlow<Int> = _stepsGoal.asStateFlow()

    private val _heightCm = MutableStateFlow(prefs.getInt(KEY_HEIGHT_CM, DEFAULT_HEIGHT_CM))
    val heightCm: StateFlow<Int> = _heightCm.asStateFlow()

    private val _weightKg = MutableStateFlow(prefs.getInt(KEY_WEIGHT_KG, DEFAULT_WEIGHT_KG))
    val weightKg: StateFlow<Int> = _weightKg.asStateFlow()

    private val _isMetric = MutableStateFlow(prefs.getBoolean(KEY_UNIT_METRIC, true))
    val isMetric: StateFlow<Boolean> = _isMetric.asStateFlow()

    private val _notifySteps = MutableStateFlow(prefs.getBoolean(KEY_NOTIFY_STEPS, true))
    val notifySteps: StateFlow<Boolean> = _notifySteps.asStateFlow()

    private val _notifyHr = MutableStateFlow(prefs.getBoolean(KEY_NOTIFY_HR, false))
    val notifyHr: StateFlow<Boolean> = _notifyHr.asStateFlow()

    private val _raiseToWake = MutableStateFlow(prefs.getBoolean(KEY_RAISE_TO_WAKE, true))
    val raiseToWake: StateFlow<Boolean> = _raiseToWake.asStateFlow()

    private val _clock24h = MutableStateFlow(prefs.getBoolean(KEY_CLOCK_24H, true))
    val clock24h: StateFlow<Boolean> = _clock24h.asStateFlow()

    private val _continuousHr24h = MutableStateFlow(prefs.getBoolean(KEY_CONTINUOUS_HR, true))
    val continuousHr24h: StateFlow<Boolean> = _continuousHr24h.asStateFlow()

    private val _autoSpo2 = MutableStateFlow(prefs.getBoolean(KEY_AUTO_SPO2, false))
    val autoSpo2: StateFlow<Boolean> = _autoSpo2.asStateFlow()

    private val _watchNotifications = MutableStateFlow(prefs.getBoolean(KEY_WATCH_NOTIFICATIONS, true))
    val watchNotifications: StateFlow<Boolean> = _watchNotifications.asStateFlow()

    private val _sedentaryEnabled = MutableStateFlow(prefs.getBoolean(KEY_SEDENTARY_ENABLED, false))
    val sedentaryEnabled: StateFlow<Boolean> = _sedentaryEnabled.asStateFlow()

    private val _sedentaryIntervalMin = MutableStateFlow(prefs.getInt(KEY_SEDENTARY_INTERVAL, 60))
    val sedentaryIntervalMin: StateFlow<Int> = _sedentaryIntervalMin.asStateFlow()

    private val _drinkWaterEnabled = MutableStateFlow(prefs.getBoolean(KEY_DRINK_ENABLED, false))
    val drinkWaterEnabled: StateFlow<Boolean> = _drinkWaterEnabled.asStateFlow()

    private val _drinkWaterIntervalMin = MutableStateFlow(prefs.getInt(KEY_DRINK_INTERVAL, 60))
    val drinkWaterIntervalMin: StateFlow<Int> = _drinkWaterIntervalMin.asStateFlow()

    private val _dndEnabled = MutableStateFlow(prefs.getBoolean(KEY_DND_ENABLED, false))
    val dndEnabled: StateFlow<Boolean> = _dndEnabled.asStateFlow()

    private val _dndStartHour = MutableStateFlow(prefs.getInt(KEY_DND_START_HOUR, 22))
    val dndStartHour: StateFlow<Int> = _dndStartHour.asStateFlow()

    private val _dndEndHour = MutableStateFlow(prefs.getInt(KEY_DND_END_HOUR, 7))
    val dndEndHour: StateFlow<Int> = _dndEndHour.asStateFlow()

    private val _alarmEnabled = MutableStateFlow(prefs.getBoolean(KEY_ALARM_ENABLED, false))
    val alarmEnabled: StateFlow<Boolean> = _alarmEnabled.asStateFlow()

    private val _alarmHour = MutableStateFlow(prefs.getInt(KEY_ALARM_HOUR, 7))
    val alarmHour: StateFlow<Int> = _alarmHour.asStateFlow()

    private val _alarmMinute = MutableStateFlow(prefs.getInt(KEY_ALARM_MINUTE, 0))
    val alarmMinute: StateFlow<Int> = _alarmMinute.asStateFlow()

    private val _autoReconnect = MutableStateFlow(prefs.getBoolean(KEY_AUTO_RECONNECT, true))
    val autoReconnect: StateFlow<Boolean> = _autoReconnect.asStateFlow()

    private val _lastDeviceMac = MutableStateFlow(prefs.getString(KEY_LAST_DEVICE_MAC, null))
    val lastDeviceMac: StateFlow<String?> = _lastDeviceMac.asStateFlow()

    private val _favoriteWorkouts = MutableStateFlow(
        prefs.getStringSet(KEY_FAVORITE_WORKOUTS, setOf("Table Tennis", "Jump Rope", "Outdoor Walk"))?.toSet()
            ?: setOf("Table Tennis", "Jump Rope", "Outdoor Walk")
    )
    val favoriteWorkouts: StateFlow<Set<String>> = _favoriteWorkouts.asStateFlow()

    private val _notifyFilterEnabled = MutableStateFlow(prefs.getBoolean(KEY_NOTIFY_FILTER_ENABLED, false))
    val notifyFilterEnabled: StateFlow<Boolean> = _notifyFilterEnabled.asStateFlow()

    private val _allowedNotifyPackages = MutableStateFlow(
        prefs.getStringSet(KEY_ALLOWED_NOTIFY_PACKAGES, emptySet())?.toSet() ?: emptySet()
    )
    val allowedNotifyPackages: StateFlow<Set<String>> = _allowedNotifyPackages.asStateFlow()

    private val _summaryCardOrder = MutableStateFlow(
        prefs.getString(KEY_SUMMARY_ORDER, null)
            ?.split(",")
            ?.filter { it.isNotBlank() }
            ?.ifEmpty { DEFAULT_SUMMARY_ORDER }
            ?: DEFAULT_SUMMARY_ORDER
    )
    val summaryCardOrder: StateFlow<List<String>> = _summaryCardOrder.asStateFlow()

    private val _hiddenSummaryCards = MutableStateFlow(
        prefs.getStringSet(KEY_SUMMARY_HIDDEN, emptySet())?.toSet() ?: emptySet()
    )
    val hiddenSummaryCards: StateFlow<Set<String>> = _hiddenSummaryCards.asStateFlow()

    private val _gmapsBridgeEnabled = MutableStateFlow(prefs.getBoolean(KEY_GMAPS_BRIDGE, true))
    val gmapsBridgeEnabled: StateFlow<Boolean> = _gmapsBridgeEnabled.asStateFlow()

    private val _sleepGoalHours = MutableStateFlow(prefs.getFloat(KEY_SLEEP_GOAL, 7.5f))
    val sleepGoalHours: StateFlow<Float> = _sleepGoalHours.asStateFlow()

    private val _waterGlasses = MutableStateFlow(loadTodayWater())
    val waterGlasses: StateFlow<Int> = _waterGlasses.asStateFlow()

    data class WatchAlarm(val hour: Int, val minute: Int, val enabled: Boolean)

    private val _alarms = MutableStateFlow(loadAlarms())
    val alarms: StateFlow<List<WatchAlarm>> = _alarms.asStateFlow()

    private val _dayWatchFaceId = MutableStateFlow(prefs.getString(KEY_DAY_FACE_ID, null))
    val dayWatchFaceId: StateFlow<String?> = _dayWatchFaceId.asStateFlow()

    private val _nightWatchFaceId = MutableStateFlow(prefs.getString(KEY_NIGHT_FACE_ID, null))
    val nightWatchFaceId: StateFlow<String?> = _nightWatchFaceId.asStateFlow()

    private val _autoDayNightFace = MutableStateFlow(prefs.getBoolean(KEY_AUTO_DAY_NIGHT_FACE, false))
    val autoDayNightFace: StateFlow<Boolean> = _autoDayNightFace.asStateFlow()

    private val _restoreWatchFaceAfterNav = MutableStateFlow(prefs.getBoolean(KEY_RESTORE_FACE_AFTER_NAV, true))
    val restoreWatchFaceAfterNav: StateFlow<Boolean> = _restoreWatchFaceAfterNav.asStateFlow()

    private fun todayDateStr(): String =
        java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())

    private fun loadTodayWater(): Int {
        val savedDate = prefs.getString(KEY_WATER_DATE, "")
        return if (savedDate == todayDateStr()) prefs.getInt(KEY_WATER_GLASSES, 0) else 0
    }

    private fun loadAlarms(): List<WatchAlarm> {
        val raw = prefs.getString(KEY_ALARMS_JSON, null)
        if (raw.isNullOrBlank()) {
            return listOf(WatchAlarm(_alarmHour.value, _alarmMinute.value, _alarmEnabled.value))
        }
        return runCatching {
            val arr = org.json.JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                WatchAlarm(o.getInt("h"), o.getInt("m"), o.getBoolean("on"))
            }
        }.getOrElse { listOf(WatchAlarm(7, 0, false)) }
    }

    /** Stride length in metres derived from height */
    val strideLengthM: Float get() = _heightCm.value * 0.415f / 100f

    fun setStepsGoal(goal: Int) {
        prefs.edit().putInt(KEY_STEPS_GOAL, goal).apply()
        _stepsGoal.value = goal
    }

    fun setHeightCm(height: Int) {
        prefs.edit().putInt(KEY_HEIGHT_CM, height).apply()
        _heightCm.value = height
    }

    fun setWeightKg(weight: Int) {
        prefs.edit().putInt(KEY_WEIGHT_KG, weight).apply()
        _weightKg.value = weight
    }

    fun setIsMetric(metric: Boolean) {
        prefs.edit().putBoolean(KEY_UNIT_METRIC, metric).apply()
        _isMetric.value = metric
    }

    fun setNotifySteps(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NOTIFY_STEPS, enabled).apply()
        _notifySteps.value = enabled
    }

    fun setNotifyHr(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NOTIFY_HR, enabled).apply()
        _notifyHr.value = enabled
    }

    fun setRaiseToWake(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_RAISE_TO_WAKE, enabled).apply()
        _raiseToWake.value = enabled
    }

    fun setClock24h(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CLOCK_24H, enabled).apply()
        _clock24h.value = enabled
    }

    fun setContinuousHr24h(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CONTINUOUS_HR, enabled).apply()
        _continuousHr24h.value = enabled
    }

    fun setAutoSpo2(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_SPO2, enabled).apply()
        _autoSpo2.value = enabled
    }

    fun setWatchNotifications(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_WATCH_NOTIFICATIONS, enabled).apply()
        _watchNotifications.value = enabled
    }

    fun setSedentaryEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SEDENTARY_ENABLED, enabled).apply()
        _sedentaryEnabled.value = enabled
    }

    fun setSedentaryIntervalMin(minutes: Int) {
        prefs.edit().putInt(KEY_SEDENTARY_INTERVAL, minutes).apply()
        _sedentaryIntervalMin.value = minutes
    }

    fun setDrinkWaterEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DRINK_ENABLED, enabled).apply()
        _drinkWaterEnabled.value = enabled
    }

    fun setDrinkWaterIntervalMin(minutes: Int) {
        prefs.edit().putInt(KEY_DRINK_INTERVAL, minutes).apply()
        _drinkWaterIntervalMin.value = minutes
    }

    fun setDndEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DND_ENABLED, enabled).apply()
        _dndEnabled.value = enabled
    }

    fun setDndStartHour(hour: Int) {
        prefs.edit().putInt(KEY_DND_START_HOUR, hour.coerceIn(0, 23)).apply()
        _dndStartHour.value = hour.coerceIn(0, 23)
    }

    fun setDndEndHour(hour: Int) {
        prefs.edit().putInt(KEY_DND_END_HOUR, hour.coerceIn(0, 23)).apply()
        _dndEndHour.value = hour.coerceIn(0, 23)
    }

    fun setAlarmEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ALARM_ENABLED, enabled).apply()
        _alarmEnabled.value = enabled
    }

    fun setAlarmHour(hour: Int) {
        prefs.edit().putInt(KEY_ALARM_HOUR, hour.coerceIn(0, 23)).apply()
        _alarmHour.value = hour.coerceIn(0, 23)
    }

    fun setAlarmMinute(minute: Int) {
        prefs.edit().putInt(KEY_ALARM_MINUTE, minute.coerceIn(0, 59)).apply()
        _alarmMinute.value = minute.coerceIn(0, 59)
    }

    fun setAutoReconnect(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_RECONNECT, enabled).apply()
        _autoReconnect.value = enabled
    }

    fun setLastDeviceMac(mac: String?) {
        prefs.edit().putString(KEY_LAST_DEVICE_MAC, mac).apply()
        _lastDeviceMac.value = mac
    }

    fun toggleFavoriteWorkout(name: String) {
        val next = _favoriteWorkouts.value.toMutableSet()
        if (!next.add(name)) next.remove(name)
        prefs.edit().putStringSet(KEY_FAVORITE_WORKOUTS, next).apply()
        _favoriteWorkouts.value = next
    }

    fun setNotifyFilterEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NOTIFY_FILTER_ENABLED, enabled).apply()
        _notifyFilterEnabled.value = enabled
    }

    fun toggleAllowedNotifyPackage(packageName: String) {
        val next = _allowedNotifyPackages.value.toMutableSet()
        if (!next.add(packageName)) next.remove(packageName)
        prefs.edit().putStringSet(KEY_ALLOWED_NOTIFY_PACKAGES, next).apply()
        _allowedNotifyPackages.value = next
    }

    fun moveSummaryCard(id: String, delta: Int) {
        val list = _summaryCardOrder.value.toMutableList()
        val idx = list.indexOf(id)
        if (idx < 0) return
        val newIdx = (idx + delta).coerceIn(0, list.lastIndex)
        if (idx == newIdx) return
        list.removeAt(idx)
        list.add(newIdx, id)
        prefs.edit().putString(KEY_SUMMARY_ORDER, list.joinToString(",")).apply()
        _summaryCardOrder.value = list
    }

    fun toggleSummaryCardVisibility(id: String) {
        val next = _hiddenSummaryCards.value.toMutableSet()
        if (!next.add(id)) next.remove(id)
        prefs.edit().putStringSet(KEY_SUMMARY_HIDDEN, next).apply()
        _hiddenSummaryCards.value = next
    }

    fun resetSummaryLayout() {
        prefs.edit().remove(KEY_SUMMARY_ORDER).remove(KEY_SUMMARY_HIDDEN).apply()
        _summaryCardOrder.value = DEFAULT_SUMMARY_ORDER
        _hiddenSummaryCards.value = emptySet()
    }

    fun setGmapsBridgeEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_GMAPS_BRIDGE, enabled).apply()
        _gmapsBridgeEnabled.value = enabled
    }

    fun setSleepGoalHours(hours: Float) {
        val v = hours.coerceIn(4f, 12f)
        prefs.edit().putFloat(KEY_SLEEP_GOAL, v).apply()
        _sleepGoalHours.value = v
    }

    fun adjustWaterGlasses(delta: Int) {
        val cur = loadTodayWater()
        val next = (cur + delta).coerceIn(0, 20)
        prefs.edit().putString(KEY_WATER_DATE, todayDateStr()).putInt(KEY_WATER_GLASSES, next).apply()
        _waterGlasses.value = next
    }

    fun saveAlarms(list: List<WatchAlarm>) {
        val trimmed = list.take(5)
        val arr = org.json.JSONArray()
        trimmed.forEach { a ->
            arr.put(org.json.JSONObject().apply {
                put("h", a.hour.coerceIn(0, 23))
                put("m", a.minute.coerceIn(0, 59))
                put("on", a.enabled)
            })
        }
        prefs.edit().putString(KEY_ALARMS_JSON, arr.toString()).apply()
        _alarms.value = trimmed
        trimmed.firstOrNull()?.let { first ->
            setAlarmEnabled(first.enabled)
            setAlarmHour(first.hour)
            setAlarmMinute(first.minute)
        }
    }

    fun setDayWatchFaceId(id: String?) {
        prefs.edit().putString(KEY_DAY_FACE_ID, id).apply()
        _dayWatchFaceId.value = id
    }

    fun setNightWatchFaceId(id: String?) {
        prefs.edit().putString(KEY_NIGHT_FACE_ID, id).apply()
        _nightWatchFaceId.value = id
    }

    fun setAutoDayNightFace(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_DAY_NIGHT_FACE, enabled).apply()
        _autoDayNightFace.value = enabled
    }

    fun setRestoreWatchFaceAfterNav(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_RESTORE_FACE_AFTER_NAV, enabled).apply()
        _restoreWatchFaceAfterNav.value = enabled
    }

    /** Compute calories burned from step count using MET-based formula */
    fun computeCalories(steps: Int): Int {
        val weightKg = _weightKg.value.toFloat()
        return (steps * weightKg * 0.0005f).toInt()
    }

    /** Compute distance in metres from step count using stride length formula */
    fun computeDistanceMeters(steps: Int): Float {
        return steps * strideLengthM
    }
}
