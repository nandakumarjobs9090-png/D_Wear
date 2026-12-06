package com.openwear.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import android.bluetooth.BluetoothDevice
import com.openwear.ble.BleConnectionState
import com.openwear.ble.BleManager
import com.openwear.data.model.StepsEntity
import com.openwear.data.model.WeeklyStepData
import com.openwear.data.repository.HealthRepository
import com.openwear.data.repository.SettingsRepository
import com.openwear.data.repository.WeatherRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import javax.inject.Inject

data class HomeUiState(
    val heartRate: Int? = null,
    val steps: Int = 0,
    val stepsGoal: Int = 8000,
    val calories: Int = 0,
    val distanceKm: Float = 0f,
    val battery: Int? = null,
    val spO2: Int? = null,
    val sleepHours: Float = 0f,
    val connectionState: BleConnectionState = BleConnectionState.Disconnected,
    val greetingText: String = "Good Morning",
    val weeklySteps: List<WeeklyStepData> = emptyList(),
    val weatherTemp: Float? = null,
    val weatherCondition: String? = null,
    val weatherEmoji: String? = null,
    val hrSamples: List<Int> = emptyList(),
    val latestStress: Int? = null,
    val latestWorkoutName: String? = null,
    val sleepScore: Int = 0,
    val readinessScore: Int = 0,
    val waterGlasses: Int = 0,
    val summaryCardOrder: List<String> = SettingsRepository.DEFAULT_SUMMARY_ORDER,
    val hiddenSummaryCards: Set<String> = emptySet()
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repository: HealthRepository,
    private val bleManager: BleManager,
    private val settings: SettingsRepository,
    private val weatherRepository: WeatherRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    val connectionState: StateFlow<BleConnectionState> = bleManager.connectionState
        .stateIn(viewModelScope, SharingStarted.Lazily, BleConnectionState.Disconnected)

    init {
        observeLiveData()
        loadStoredData()
        setGreeting()
        checkAutoConnect()
        fetchWeather()
    }

    private fun observeLiveData() {
        viewModelScope.launch {
            bleManager.heartRate.collect { hr ->
                _uiState.value = _uiState.value.copy(heartRate = hr)
            }
        }
        viewModelScope.launch {
            bleManager.steps.collect { steps ->
                steps?.let { stepCount ->
                    _uiState.value = _uiState.value.copy(steps = stepCount)
                    if (bleManager.calories.value == null) {
                        _uiState.value = _uiState.value.copy(calories = settings.computeCalories(stepCount))
                    }
                    if (bleManager.distanceMeters.value == null) {
                        _uiState.value = _uiState.value.copy(distanceKm = settings.computeDistanceMeters(stepCount) / 1000f)
                    }
                }
            }
        }
        viewModelScope.launch {
            bleManager.calories.collect { calories ->
                calories?.let { _uiState.value = _uiState.value.copy(calories = it) }
            }
        }
        viewModelScope.launch {
            bleManager.distanceMeters.collect { distance ->
                distance?.let { _uiState.value = _uiState.value.copy(distanceKm = it / 1000f) }
            }
        }
        viewModelScope.launch {
            bleManager.battery.collect { bat ->
                _uiState.value = _uiState.value.copy(battery = bat)
            }
        }
        viewModelScope.launch {
            bleManager.spO2.collect { spo2 ->
                _uiState.value = _uiState.value.copy(spO2 = spo2)
            }
        }
        viewModelScope.launch {
            bleManager.connectionState.collect { state ->
                _uiState.value = _uiState.value.copy(connectionState = state)
                if (state is BleConnectionState.Connected) {
                    fetchWeather() // Refresh weather when connected
                }
            }
        }
        viewModelScope.launch {
            settings.stepsGoal.collect { goal ->
                _uiState.value = _uiState.value.copy(stepsGoal = goal)
            }
        }
        viewModelScope.launch {
            bleManager.moodStressState.collect { ms ->
                _uiState.value = _uiState.value.copy(latestStress = ms?.stress)
                recomputeReadiness()
            }
        }
        viewModelScope.launch {
            settings.waterGlasses.collect { w ->
                _uiState.value = _uiState.value.copy(waterGlasses = w)
            }
        }
        viewModelScope.launch {
            repository.getRecentWorkouts().collect { list ->
                _uiState.value = _uiState.value.copy(latestWorkoutName = list.firstOrNull()?.type)
            }
        }
        viewModelScope.launch {
            settings.summaryCardOrder.collect { order ->
                _uiState.value = _uiState.value.copy(summaryCardOrder = order)
            }
        }
        viewModelScope.launch {
            settings.hiddenSummaryCards.collect { hidden ->
                _uiState.value = _uiState.value.copy(hiddenSummaryCards = hidden)
            }
        }
    }

    fun moveSummaryCard(id: String, delta: Int) = settings.moveSummaryCard(id, delta)
    fun toggleSummaryCardVisibility(id: String) = settings.toggleSummaryCardVisibility(id)
    fun resetSummaryLayout() = settings.resetSummaryLayout()
    fun adjustWater(delta: Int) = settings.adjustWaterGlasses(delta)

    private fun recomputeReadiness() {
        val st = _uiState.value
        val sleepPart = if (st.sleepScore > 0) st.sleepScore * 0.55f else 42f
        val stressPart = st.latestStress?.let { (100 - it.coerceIn(0, 100)) * 0.25f } ?: 18f
        val hrPart = st.heartRate?.let { hr ->
            val ideal = (100 - kotlin.math.abs(hr - 68)).coerceIn(20, 100)
            ideal * 0.20f
        } ?: 16f
        val score = (sleepPart + stressPart + hrPart).toInt().coerceIn(0, 100)
        _uiState.value = st.copy(readinessScore = score)
    }

    private fun loadStoredData() {
        viewModelScope.launch {
            repository.getLastNightSleep().collect { sleep ->
                val hours = sleep?.totalMs?.let { it / 3_600_000f } ?: 0f
                _uiState.value = _uiState.value.copy(
                    sleepHours = hours,
                    sleepScore = sleep?.score ?: 0
                )
                recomputeReadiness()
            }
        }
        viewModelScope.launch {
            repository.getWeeklySteps().collect { days ->
                val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
                val labelFormat = SimpleDateFormat("EEE", Locale.US)
                
                val weeklyData = (6 downTo 0).map { offset ->
                    val cal = Calendar.getInstance()
                    cal.add(Calendar.DAY_OF_YEAR, -offset)
                    val dateStr = dateFormat.format(cal.time)
                    val label = labelFormat.format(cal.time)
                    
                    val stepsDay = days.find { it.date == dateStr }?.count ?: 0
                    WeeklyStepData(
                        dayLabel = label,
                        steps = stepsDay,
                        goalMet = stepsDay >= settings.stepsGoal.value
                    )
                }
                _uiState.value = _uiState.value.copy(weeklySteps = weeklyData)
            }
        }
        viewModelScope.launch {
            repository.getTodaySteps().collect { today ->
                // Only load stored steps if we don't have a live steps value active
                if (bleManager.steps.value == null) {
                    today?.let {
                        _uiState.value = _uiState.value.copy(
                            steps = it.count,
                            calories = it.calories,
                            distanceKm = it.distanceMeters / 1000f
                        )
                    }
                }
            }
        }
        viewModelScope.launch {
            repository.getRecentHeartRates(24).collect { samples ->
                // Map heart rate samples for display (reverse to chronological order for graph)
                val hrList = samples.map { it.bpm }.reversed()
                _uiState.value = _uiState.value.copy(hrSamples = hrList)
                
                // Also set the latest heart rate value as the current heart rate if no live value exists
                if (bleManager.heartRate.value == null && samples.isNotEmpty()) {
                    _uiState.value = _uiState.value.copy(heartRate = samples.first().bpm)
                }
            }
        }
    }

    private fun setGreeting() {
        val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        val greeting = when {
            hour < 12 -> "Good Morning"
            hour < 17 -> "Good Afternoon"
            else -> "Good Evening"
        }
        _uiState.value = _uiState.value.copy(greetingText = greeting)
    }

    private fun fetchWeather() {
        viewModelScope.launch {
            val loc = weatherRepository.getLastKnownLocation()
            val lat = loc?.first ?: 28.6139 // Default to New Delhi (matches +5:30 offset)
            val lon = loc?.second ?: 77.2090
            
            weatherRepository.fetchWeather(lat, lon)?.let { data ->
                _uiState.value = _uiState.value.copy(
                    weatherTemp = data.temperatureCelsius,
                    weatherCondition = data.condition,
                    weatherEmoji = data.conditionEmoji
                )
                bleManager.syncWeather(data)
            }
        }
    }

    private fun checkAutoConnect() {
        viewModelScope.launch {
            try {
                val connectedDevices = bleManager.getConnectedDevices()
                val bondedDevices = bleManager.getBondedDevices()
                val savedDevices = repository.getAllDevices().firstOrNull() ?: emptyList()
                
                val targetDevice = connectedDevices.find { connected ->
                    savedDevices.any { saved -> saved.macAddress == connected.address }
                } ?: connectedDevices.find { it.name?.contains("DIZO", ignoreCase = true) == true || it.name?.contains("Watch", ignoreCase = true) == true }
                  ?: bondedDevices.find { bonded ->
                    savedDevices.any { saved -> saved.macAddress == bonded.address }
                } ?: bondedDevices.find { it.name?.contains("DIZO", ignoreCase = true) == true || it.name?.contains("Watch", ignoreCase = true) == true }

                if (targetDevice != null && bleManager.connectionState.value is BleConnectionState.Disconnected) {
                    android.util.Log.d("OpenWear:HomeVM", "Auto-connecting to device: ${targetDevice.name}")
                    bleManager.connect(targetDevice)
                }
            } catch (e: Exception) {
                android.util.Log.e("OpenWear:HomeVM", "Error checking auto connect", e)
            }
        }
    }
}
