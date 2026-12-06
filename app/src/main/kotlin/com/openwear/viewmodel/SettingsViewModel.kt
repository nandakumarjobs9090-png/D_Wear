package com.openwear.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.openwear.ble.BleManager
import com.openwear.data.repository.AppUpdater
import com.openwear.data.repository.SettingsRepository
import com.openwear.data.repository.UpdateState
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val bleManager: BleManager,
    private val appUpdater: AppUpdater,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _backupStatus = MutableStateFlow<String?>(null)
    val backupStatus: StateFlow<String?> = _backupStatus.asStateFlow()

    fun exportFullBackup() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val backupDir = File(context.getExternalFilesDir(null), "OpenWear/backups").apply { mkdirs() }
                val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                val zipFile = File(backupDir, "DWear_Backup_$ts.zip")
                ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
                    fun addDirOrFile(file: File, prefix: String) {
                        if (!file.exists()) return
                        if (file.isDirectory) {
                            file.listFiles()?.forEach { child -> addDirOrFile(child, "$prefix/${child.name}") }
                        } else {
                            zos.putNextEntry(ZipEntry(prefix))
                            FileInputStream(file).use { it.copyTo(zos) }
                            zos.closeEntry()
                        }
                    }
                    val dataRoot = context.filesDir.parentFile ?: return@use
                    addDirOrFile(File(dataRoot, "databases"), "databases")
                    addDirOrFile(File(dataRoot, "shared_prefs"), "shared_prefs")
                    addDirOrFile(File(context.filesDir, "watchfaces"), "files/watchfaces")
                }
                _backupStatus.value = "Backup saved: OpenWear/backups/${zipFile.name}"
            }.onFailure { e ->
                _backupStatus.value = "Backup failed: ${e.message}"
            }
        }
    }

    fun restoreFullBackup(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val dataRoot = context.filesDir.parentFile ?: return@runCatching
                context.contentResolver.openInputStream(uri)?.use { ins ->
                    ZipInputStream(ins).use { zis ->
                        var entry = zis.nextEntry
                        while (entry != null) {
                            val outFile = File(dataRoot, entry.name)
                            if (!outFile.canonicalPath.startsWith(dataRoot.canonicalPath)) {
                                entry = zis.nextEntry
                                continue
                            }
                            if (entry.isDirectory) {
                                outFile.mkdirs()
                            } else {
                                outFile.parentFile?.mkdirs()
                                FileOutputStream(outFile).use { zis.copyTo(it) }
                            }
                            zis.closeEntry()
                            entry = zis.nextEntry
                        }
                    }
                }
                _backupStatus.value = "Backup restored! Restart D Wear to load restored data."
            }.onFailure { e ->
                _backupStatus.value = "Restore failed: ${e.message}"
            }
        }
    }

    val updateState: StateFlow<UpdateState> = appUpdater.state

    fun checkForUpdate() {
        viewModelScope.launch { appUpdater.checkForUpdate() }
    }

    fun installUpdate(apkUrl: String) {
        viewModelScope.launch { appUpdater.downloadAndInstall(apkUrl) }
    }

    val stepsGoal: StateFlow<Int> = settings.stepsGoal
    val heightCm: StateFlow<Int> = settings.heightCm
    val weightKg: StateFlow<Int> = settings.weightKg
    val isMetric: StateFlow<Boolean> = settings.isMetric
    val notifySteps: StateFlow<Boolean> = settings.notifySteps
    val notifyHr: StateFlow<Boolean> = settings.notifyHr

    val raiseToWake: StateFlow<Boolean> = settings.raiseToWake
    val clock24h: StateFlow<Boolean> = settings.clock24h
    val continuousHr24h: StateFlow<Boolean> = settings.continuousHr24h
    val autoSpo2: StateFlow<Boolean> = settings.autoSpo2
    val watchNotifications: StateFlow<Boolean> = settings.watchNotifications
    val sedentaryEnabled: StateFlow<Boolean> = settings.sedentaryEnabled
    val sedentaryIntervalMin: StateFlow<Int> = settings.sedentaryIntervalMin
    val drinkWaterEnabled: StateFlow<Boolean> = settings.drinkWaterEnabled
    val drinkWaterIntervalMin: StateFlow<Int> = settings.drinkWaterIntervalMin
    val dndEnabled: StateFlow<Boolean> = settings.dndEnabled
    val dndStartHour: StateFlow<Int> = settings.dndStartHour
    val dndEndHour: StateFlow<Int> = settings.dndEndHour
    val alarmEnabled: StateFlow<Boolean> = settings.alarmEnabled
    val alarmHour: StateFlow<Int> = settings.alarmHour
    val alarmMinute: StateFlow<Int> = settings.alarmMinute

    fun setStepsGoal(goal: Int) { settings.setStepsGoal(goal); bleManager.applyWatchSettings() }
    fun setHeightCm(h: Int) { settings.setHeightCm(h); bleManager.applyWatchSettings() }
    fun setWeightKg(w: Int) { settings.setWeightKg(w); bleManager.applyWatchSettings() }
    fun setIsMetric(m: Boolean) { settings.setIsMetric(m); bleManager.applyWatchSettings() }
    fun setNotifySteps(e: Boolean) = settings.setNotifySteps(e)
    fun setNotifyHr(e: Boolean) = settings.setNotifyHr(e)

    fun setRaiseToWake(e: Boolean) { settings.setRaiseToWake(e); bleManager.applyWatchSettings() }
    fun setClock24h(e: Boolean) { settings.setClock24h(e); bleManager.applyWatchSettings() }
    fun setContinuousHr24h(e: Boolean) { settings.setContinuousHr24h(e); bleManager.applyWatchSettings() }
    fun setAutoSpo2(e: Boolean) { settings.setAutoSpo2(e); bleManager.applyWatchSettings() }
    fun setWatchNotifications(e: Boolean) = settings.setWatchNotifications(e)
    fun setSedentaryEnabled(e: Boolean) { settings.setSedentaryEnabled(e); bleManager.applyWatchSettings() }
    fun setSedentaryIntervalMin(m: Int) { settings.setSedentaryIntervalMin(m); bleManager.applyWatchSettings() }
    fun setDrinkWaterEnabled(e: Boolean) { settings.setDrinkWaterEnabled(e); bleManager.applyWatchSettings() }
    fun setDrinkWaterIntervalMin(m: Int) { settings.setDrinkWaterIntervalMin(m); bleManager.applyWatchSettings() }
    fun setDndEnabled(e: Boolean) { settings.setDndEnabled(e); bleManager.applyWatchSettings() }
    fun setDndStartHour(h: Int) { settings.setDndStartHour(h); bleManager.applyWatchSettings() }
    fun setDndEndHour(h: Int) { settings.setDndEndHour(h); bleManager.applyWatchSettings() }
    fun setAlarmEnabled(e: Boolean) { settings.setAlarmEnabled(e); bleManager.applyWatchSettings() }
    fun setAlarmHour(h: Int) { settings.setAlarmHour(h); bleManager.applyWatchSettings() }
    fun setAlarmMinute(m: Int) { settings.setAlarmMinute(m); bleManager.applyWatchSettings() }
}
