package com.openwear.viewmodel

import android.bluetooth.BluetoothDevice
import android.bluetooth.le.ScanResult
import android.content.Context
import android.content.pm.ApplicationInfo
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.openwear.ble.BleConnectionState
import com.openwear.ble.BleManager
import com.openwear.ble.BleScanner
import com.openwear.data.repository.HealthRepository
import com.openwear.data.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class NotifyAppInfo(
    val packageName: String,
    val label: String
)

data class DeviceUiState(
    val connectionState: BleConnectionState = BleConnectionState.Disconnected,
    val scannedDevices: List<ScanResult> = emptyList(),
    val isScanning: Boolean = false,
    val connectedDeviceName: String? = null,
    val connectedDeviceAddress: String? = null,
    val batteryLevel: Int? = null,
    val lastDeviceMac: String? = null,
    val autoReconnect: Boolean = true,
    val dndEnabled: Boolean = false,
    val alarmEnabled: Boolean = false,
    val alarmHour: Int = 7,
    val alarmMinute: Int = 0,
    val sedentaryEnabled: Boolean = false,
    val drinkWaterEnabled: Boolean = false,
    val notifyFilterEnabled: Boolean = false,
    val allowedNotifyPackages: Set<String> = emptySet(),
    val installedNotifyApps: List<NotifyAppInfo> = emptyList(),
    val alarms: List<SettingsRepository.WatchAlarm> = emptyList()
)

@HiltViewModel
class DeviceViewModel @Inject constructor(
    private val bleManager: BleManager,
    private val bleScanner: BleScanner,
    private val repository: HealthRepository,
    private val settings: SettingsRepository,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow(DeviceUiState())
    val uiState: StateFlow<DeviceUiState> = _uiState.asStateFlow()

    private val _scanResults = mutableMapOf<String, ScanResult>()
    private var scanJob: Job? = null

    init {
        viewModelScope.launch {
            bleManager.connectionState.collect { state ->
                val deviceName = (state as? BleConnectionState.Connected)?.deviceName
                val deviceAddress = (state as? BleConnectionState.Connected)?.device?.address
                _uiState.value = _uiState.value.copy(
                    connectionState = state,
                    connectedDeviceName = deviceName,
                    connectedDeviceAddress = deviceAddress
                )
                if (state is BleConnectionState.Connected) {
                    stopScan()
                    deviceName?.let { deviceAddress?.let { addr ->
                        repository.saveDevice(addr, it)
                    }}
                }
            }
        }
        viewModelScope.launch {
            bleManager.battery.collect { bat ->
                _uiState.value = _uiState.value.copy(batteryLevel = bat)
            }
        }
        viewModelScope.launch {
            settings.lastDeviceMac.collect { mac ->
                _uiState.value = _uiState.value.copy(lastDeviceMac = mac)
            }
        }
        viewModelScope.launch {
            settings.autoReconnect.collect { ar ->
                _uiState.value = _uiState.value.copy(autoReconnect = ar)
            }
        }
        viewModelScope.launch {
            settings.dndEnabled.collect { v -> _uiState.value = _uiState.value.copy(dndEnabled = v) }
        }
        viewModelScope.launch {
            settings.alarmEnabled.collect { v -> _uiState.value = _uiState.value.copy(alarmEnabled = v) }
        }
        viewModelScope.launch {
            settings.alarmHour.collect { v -> _uiState.value = _uiState.value.copy(alarmHour = v) }
        }
        viewModelScope.launch {
            settings.alarmMinute.collect { v -> _uiState.value = _uiState.value.copy(alarmMinute = v) }
        }
        viewModelScope.launch {
            settings.sedentaryEnabled.collect { v -> _uiState.value = _uiState.value.copy(sedentaryEnabled = v) }
        }
        viewModelScope.launch {
            settings.drinkWaterEnabled.collect { v -> _uiState.value = _uiState.value.copy(drinkWaterEnabled = v) }
        }
        viewModelScope.launch {
            settings.notifyFilterEnabled.collect { v -> _uiState.value = _uiState.value.copy(notifyFilterEnabled = v) }
        }
        viewModelScope.launch {
            settings.allowedNotifyPackages.collect { v -> _uiState.value = _uiState.value.copy(allowedNotifyPackages = v) }
        }
        viewModelScope.launch {
            settings.alarms.collect { list -> _uiState.value = _uiState.value.copy(alarms = list) }
        }
        loadInstalledApps()
    }

    private fun loadInstalledApps() {
        viewModelScope.launch(Dispatchers.IO) {
            val pm = context.packageManager
            val apps = runCatching {
                pm.getInstalledApplications(0)
                    .filter { (it.flags and ApplicationInfo.FLAG_SYSTEM) == 0 || it.packageName.contains("whatsapp") || it.packageName.contains("gm") || it.packageName.contains("messaging") }
                    .map { NotifyAppInfo(it.packageName, pm.getApplicationLabel(it).toString()) }
                    .sortedBy { it.label.lowercase() }
            }.getOrDefault(emptyList())
            _uiState.value = _uiState.value.copy(installedNotifyApps = apps)
        }
    }

    fun startScan() {
        _scanResults.clear()
        _uiState.value = _uiState.value.copy(isScanning = true, scannedDevices = emptyList())

        scanJob = viewModelScope.launch {
            // First check if the device is already bonded and connected in GATT
            val connectedDevices = bleManager.getConnectedDevices()
            val bondedDevices = bleManager.getBondedDevices()
            val savedDevices = repository.getAllDevices().firstOrNull() ?: emptyList()
            
            // Priority: Previously saved device that is currently connected
            val targetDevice = connectedDevices.find { connected ->
                savedDevices.any { saved -> saved.macAddress == connected.address }
            } ?: connectedDevices.find { it.name?.contains("DIZO", ignoreCase = true) == true || it.name?.contains("Watch", ignoreCase = true) == true }
              ?: bondedDevices.find { bonded ->
                savedDevices.any { saved -> saved.macAddress == bonded.address }
            } ?: bondedDevices.find { it.name?.contains("DIZO", ignoreCase = true) == true || it.name?.contains("Watch", ignoreCase = true) == true }

            if (targetDevice != null) {
                // Auto-connect and abort scan
                connect(targetDevice)
                return@launch
            }

            // Normal scanning fallback
            bleScanner.scan()
                .catch { /* handle errors */ }
                .collect { result ->
                    val name = result.device.name
                    if (!name.isNullOrBlank()) {
                        _scanResults[result.device.address] = result
                        _uiState.value = _uiState.value.copy(
                            scannedDevices = _scanResults.values.sortedByDescending { it.rssi }
                        )
                    }
                }
        }
    }

    fun stopScan() {
        scanJob?.cancel()
        bleScanner.stopScan()
        _uiState.value = _uiState.value.copy(isScanning = false)
    }

    fun connect(device: BluetoothDevice) {
        stopScan()
        bleManager.connect(device)
    }

    fun disconnect() {
        bleManager.disconnect()
    }

    fun findWatch() {
        bleManager.findWatch()
    }

    fun syncNow() {
        bleManager.requestSync()
    }

    fun sendTestNotification() {
        bleManager.sendWatchNotification("D Wear: Notifications connected!", 4)
    }

    fun reconnectLastDevice() {
        bleManager.reconnectLastDevice()
    }

    fun setAutoReconnect(enabled: Boolean) {
        settings.setAutoReconnect(enabled)
    }

    fun toggleDnd(enabled: Boolean) {
        settings.setDndEnabled(enabled)
        bleManager.applyWatchSettings()
    }

    fun toggleAlarm(enabled: Boolean) {
        settings.setAlarmEnabled(enabled)
        bleManager.applyWatchSettings()
    }

    fun toggleSedentary(enabled: Boolean) {
        settings.setSedentaryEnabled(enabled)
        bleManager.applyWatchSettings()
    }

    fun toggleDrinkWater(enabled: Boolean) {
        settings.setDrinkWaterEnabled(enabled)
        bleManager.applyWatchSettings()
    }

    fun setNotifyFilterEnabled(enabled: Boolean) {
        settings.setNotifyFilterEnabled(enabled)
    }

    fun toggleAllowedNotifyPackage(pkg: String) {
        settings.toggleAllowedNotifyPackage(pkg)
    }

    fun addAlarm(hour: Int, minute: Int) {
        val list = settings.alarms.value.toMutableList()
        if (list.size < 5) {
            list.add(SettingsRepository.WatchAlarm(hour, minute, true))
            settings.saveAlarms(list)
            bleManager.applyWatchSettings()
        }
    }

    fun toggleAlarmAt(index: Int) {
        val list = settings.alarms.value.toMutableList()
        if (index in list.indices) {
            val cur = list[index]
            list[index] = cur.copy(enabled = !cur.enabled)
            settings.saveAlarms(list)
            bleManager.applyWatchSettings()
        }
    }

    fun removeAlarmAt(index: Int) {
        val list = settings.alarms.value.toMutableList()
        if (index in list.indices && list.size > 1) {
            list.removeAt(index)
            settings.saveAlarms(list)
            bleManager.applyWatchSettings()
        }
    }

    fun sendMediaAction(keyCode: Int) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? android.media.AudioManager ?: return
        val now = android.os.SystemClock.uptimeMillis()
        am.dispatchMediaKeyEvent(android.view.KeyEvent(now, now, android.view.KeyEvent.ACTION_DOWN, keyCode, 0))
        am.dispatchMediaKeyEvent(android.view.KeyEvent(now, now, android.view.KeyEvent.ACTION_UP, keyCode, 0))
    }
}
