package com.openwear.ui.health

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.openwear.data.model.ExportFormat
import com.openwear.data.model.HeartRateEntity
import com.openwear.ui.components.*
import com.openwear.ui.theme.*
import com.openwear.viewmodel.HealthViewModel

@Composable
fun HealthScreen(
    viewModel: HealthViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .background(MaterialTheme.colorScheme.background),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(bottom = 100.dp, top = 8.dp)
    ) {
        item {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                Text(
                    "Health",
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        // Vitals overview
        item {
            VitalsOverviewCard(
                heartRate = uiState.liveHeartRate,
                spO2 = uiState.liveSpO2,
                minHR = uiState.minHR,
                maxHR = uiState.maxHR,
                avgHR = uiState.avgHR
            )
        }

        // Heart rate chart
        item {
            HeartRateChartCard(samples = uiState.hrSamples)
        }

        // SpO2 overview
        item {
            SpO2OverviewCard(
                current = uiState.liveSpO2,
                avgSpO2 = uiState.avgSpO2,
                samples = uiState.spO2Samples.map { it.percent.toFloat() }.reversed()
            )
        }

        // Health tips
        item {
            HealthStatusCard(
                heartRate = uiState.liveHeartRate,
                spO2 = uiState.liveSpO2
            )
        }

        // Stress, Fatigue & Mood (0x44)
        item {
            StressMoodFatigueCard(
                moodStress = uiState.moodStress,
                stressHistory = uiState.stressHistory,
                isMeasuring = uiState.isMeasuringMoodStress,
                onToggleMeasure = viewModel::toggleMoodStressMeasurement,
                onSync = viewModel::syncMoodStress,
                onEstimate = { mood -> viewModel.estimateStressFromWatchData(mood) },
                onStartBreathSuggested = {
                    viewModel.setBreathDuration(60)
                    viewModel.startBreathSession()
                }
            )
        }

        // Guided Breath Training with Heart Rate Comparison
        item {
            BreathTrainingCard(
                isActive = uiState.isBreathingActive,
                durationSec = uiState.breathDurationSec,
                remainingSec = uiState.breathRemainingSec,
                phase = uiState.breathPhase,
                liveHr = uiState.liveHeartRate,
                beforeHr = uiState.breathBeforeHr,
                afterHr = uiState.breathAfterHr,
                lowestHr = uiState.breathLowestHr,
                improvementText = uiState.breathImprovementText,
                history = uiState.breathHistory,
                onSelectDuration = viewModel::setBreathDuration,
                onStart = viewModel::startBreathSession,
                onStop = viewModel::stopBreathSession
            )
        }

        // On-demand measurements & Export
        item {
            HealthActionsCard(
                isMeasuringHr = uiState.isMeasuringHr,
                isMeasuringSpo2 = uiState.isMeasuringSpo2,
                exportMessage = uiState.exportMessage,
                onToggleHr = viewModel::toggleHrMeasurement,
                onToggleSpo2 = viewModel::toggleSpo2Measurement,
                onExportCsv = { viewModel.exportHealthData(ExportFormat.CSV) },
                onExportJson = { viewModel.exportHealthData(ExportFormat.JSON) }
            )
        }
    }
}

@Composable
private fun VitalsOverviewCard(
    heartRate: Int?,
    spO2: Int?,
    minHR: Int,
    maxHR: Int,
    avgHR: Float
) {
    StatCard(modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp)) {
        SectionHeader(title = "Vitals")
        Spacer(Modifier.height(16.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // Heart Rate big tile
            Card(
                modifier = Modifier.weight(1f),
                colors = CardDefaults.cardColors(containerColor = CoralPrimary.copy(alpha = 0.08f)),
                shape = RoundedCornerShape(16.dp),
                elevation = CardDefaults.cardElevation(0.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.Favorite, null, tint = CoralPrimary, modifier = Modifier.size(16.dp))
                        if (heartRate != null) PulseDot(CoralPrimary)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = heartRate?.toString() ?: "--",
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text("bpm", style = MaterialTheme.typography.labelSmall, color = CoralPrimary)
                    Spacer(Modifier.height(8.dp))
                    Text("Heart Rate", style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            // SpO2 big tile
            Card(
                modifier = Modifier.weight(1f),
                colors = CardDefaults.cardColors(containerColor = BluePrimary.copy(alpha = 0.08f)),
                shape = RoundedCornerShape(16.dp),
                elevation = CardDefaults.cardElevation(0.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Icon(Icons.Default.Air, null, tint = BluePrimary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = spO2?.let { "$it%" } ?: "--%",
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text("SpO₂", style = MaterialTheme.typography.labelSmall, color = BluePrimary)
                    Spacer(Modifier.height(8.dp))
                    Text("Blood Oxygen", style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        if (avgHR > 0) {
            Spacer(Modifier.height(16.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                HRStatItem("Min", if (minHR > 0) "$minHR" else "--", "bpm")
                VerticalDivider()
                HRStatItem("Avg", if (avgHR > 0) "${avgHR.toInt()}" else "--", "bpm")
                VerticalDivider()
                HRStatItem("Max", if (maxHR > 0) "$maxHR" else "--", "bpm")
            }
        }
    }
}

@Composable
private fun VerticalDivider() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(40.dp)
            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
    )
}

@Composable
private fun HRStatItem(label: String, value: String, unit: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface)
        Text(unit, style = MaterialTheme.typography.labelSmall, color = CoralPrimary)
    }
}

@Composable
private fun HeartRateChartCard(samples: List<HeartRateEntity>) {
    StatCard(modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp)) {
        SectionHeader(title = "Heart Rate (24h)")
        Spacer(Modifier.height(16.dp))
        if (samples.isNotEmpty()) {
            val values = samples.take(60).map { it.bpm.toFloat() }.reversed()
            val min = values.minOrNull()?.toInt() ?: 0
            val max = values.maxOrNull()?.toInt() ?: 0
            Sparkline(
                values = values,
                color = CoralPrimary,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(80.dp)
            )
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Min: $min bpm", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Max: $max bpm", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            Box(Modifier.fillMaxWidth().height(80.dp), contentAlignment = Alignment.Center) {
                Text("Awaiting live heart rate packets...", color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun SpO2OverviewCard(current: Int?, avgSpO2: Float, samples: List<Float>) {
    StatCard(modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SectionHeader(title = "Blood Oxygen (SpO₂)")
        }
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Column {
                Text(
                    text = current?.let { "$it%" } ?: "--%",
                    style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text("Current", style = MaterialTheme.typography.labelSmall, color = BluePrimary)
            }
            if (avgSpO2 > 0) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${"%.1f".format(avgSpO2)}%",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text("Avg (24h)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (samples.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Sparkline(
                values = samples,
                color = BluePrimary,
                modifier = Modifier.fillMaxWidth().height(50.dp)
            )
        } else {
            Box(Modifier.fillMaxWidth().height(50.dp), contentAlignment = Alignment.Center) {
                Text("Measure SpO2 on watch to see history", color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall)
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = "Normal range: 95–100%. Values below 90% may need attention.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun HealthStatusCard(heartRate: Int?, spO2: Int?) {
    val status = when {
        heartRate == null && spO2 == null -> "Connect your watch to see health status"
        (heartRate ?: 0) > 100 -> "Elevated heart rate detected. Try relaxing."
        (spO2 ?: 100) < 90 -> "Low blood oxygen detected. Consider consulting a doctor."
        else -> "Your vitals are in the normal range. Keep it up!"
    }

    StatCard(modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Default.HealthAndSafety, null, tint = GreenPrimary, modifier = Modifier.size(22.dp))
            Text("Health Status", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = status,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun HealthActionsCard(
    isMeasuringHr: Boolean,
    isMeasuringSpo2: Boolean,
    exportMessage: String?,
    onToggleHr: () -> Unit,
    onToggleSpo2: () -> Unit,
    onExportCsv: () -> Unit,
    onExportJson: () -> Unit
) {
    StatCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        SectionHeader(title = "Measure & Export")
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onToggleHr,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isMeasuringHr) OrangePrimary else CoralPrimary
                ),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(if (isMeasuringHr) "Stop HR" else "Measure HR", style = MaterialTheme.typography.labelMedium)
            }
            Button(
                onClick = onToggleSpo2,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isMeasuringSpo2) OrangePrimary else BluePrimary
                ),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(if (isMeasuringSpo2) "Stop SpO2" else "Measure SpO2", style = MaterialTheme.typography.labelMedium)
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onExportCsv,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Export CSV", style = MaterialTheme.typography.labelMedium)
            }
            OutlinedButton(
                onClick = onExportJson,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Export JSON", style = MaterialTheme.typography.labelMedium)
            }
        }
        exportMessage?.let { msg ->
            Spacer(Modifier.height(8.dp))
            Text(msg, style = MaterialTheme.typography.bodySmall, color = TealPrimary)
        }
    }
}

@Composable
private fun StressMoodFatigueCard(
    moodStress: com.openwear.ble.BleManager.MoodStressSync?,
    stressHistory: List<com.openwear.data.model.StressRecordEntity>,
    isMeasuring: Boolean,
    onToggleMeasure: () -> Unit,
    onSync: () -> Unit,
    onEstimate: (Int?) -> Unit,
    onStartBreathSuggested: () -> Unit
) {
    val moodLabel = when (moodStress?.mood) {
        0 -> "Negative"
        1 -> "Neutral"
        2 -> "Positive"
        else -> "--"
    }
    StatCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SectionHeader(title = "Stress, Fatigue & Mood")
            TextButton(onClick = onSync) { Text("Sync") }
        }
        Text(
            text = "Estimated from watch HR & Sleep (watch has no native 0x44 sensor)",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = moodStress?.stress?.toString() ?: "--",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = OrangePrimary
                )
                Text("Stress", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = moodStress?.fatigue?.toString() ?: "--",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = PurplePrimary
                )
                Text("Fatigue", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = moodLabel,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = GreenPrimary
                )
                Text("Mood", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = { onEstimate(null) },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(
                containerColor = PurplePrimary
            ),
            shape = RoundedCornerShape(10.dp)
        ) {
            Text("Estimate from Watch HR & Sleep")
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(2 to "Positive", 1 to "Neutral", 0 to "Low").forEach { (moodValue, label) ->
                val selected = moodStress?.mood == moodValue
                OutlinedButton(
                    onClick = { onEstimate(moodValue) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (selected) PurplePrimary.copy(alpha = 0.16f) else androidx.compose.ui.graphics.Color.Transparent
                    )
                ) {
                    Text(label, maxLines = 1)
                }
            }
        }
        if ((moodStress?.stress ?: 0) >= 60) {
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = onStartBreathSuggested,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("High Stress Detected — Start 1-min Breath Training", color = CyanStand)
            }
        }
        if (stressHistory.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text(
                "Recent Trend (${stressHistory.size} readings • Avg Stress ${stressHistory.map { it.stress }.average().toInt()})",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun BreathTrainingCard(
    isActive: Boolean,
    durationSec: Int,
    remainingSec: Int,
    phase: String,
    liveHr: Int?,
    beforeHr: Int?,
    afterHr: Int?,
    lowestHr: Int?,
    improvementText: String?,
    history: List<com.openwear.data.model.BreathSessionEntity>,
    onSelectDuration: (Int) -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit
) {
    StatCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        SectionHeader(title = "Breath Training & HR Compare")
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Guided 4-4-6 breathing while tracking live heart rate before & after.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(10.dp))

        if (!isActive) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(60 to "1 min", 120 to "2 min", 180 to "3 min").forEach { (sec, lbl) ->
                    FilterChip(
                        selected = durationSec == sec,
                        onClick = { onSelectDuration(sec) },
                        label = { Text(lbl) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = phase,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = CyanStand
                )
                Text(
                    text = "${remainingSec}s remaining • Live HR: ${liveHr ?: "--"} bpm",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        if (beforeHr != null || afterHr != null || improvementText != null) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${beforeHr ?: "--"}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Before BPM", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${lowestHr ?: "--"}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = CyanStand)
                    Text("Lowest BPM", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${afterHr ?: "--"}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = GreenPrimary)
                    Text("After BPM", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            improvementText?.let { msg ->
                Spacer(Modifier.height(6.dp))
                Text(
                    text = msg,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = BrandBlue
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        Button(
            onClick = if (isActive) onStop else onStart,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (isActive) OrangePrimary else CyanStand
            ),
            shape = RoundedCornerShape(10.dp)
        ) {
            Text(if (isActive) "Stop Breath Training" else "Start Breath Training")
        }
        if (history.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Spacer(Modifier.height(8.dp))
            val avgDrop = history.map { it.bpmDrop }.average().toInt()
            Text(
                "Session History (${history.size} • Avg ${if (avgDrop >= 0) "-$avgDrop" else "+${-avgDrop}"} bpm)",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(6.dp))
            val df = remember { java.text.SimpleDateFormat("MMM d, HH:mm", java.util.Locale.US) }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                history.take(5).forEach { s ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "${df.format(java.util.Date(s.timestamp))} (${s.durationSec}s)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "${s.beforeHr}→${s.afterHr} bpm (${if (s.bpmDrop >= 0) "-${s.bpmDrop}" else "+${-s.bpmDrop}"})",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (s.bpmDrop > 0) GreenPrimary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}
