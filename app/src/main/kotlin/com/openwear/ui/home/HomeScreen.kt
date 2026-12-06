package com.openwear.ui.home

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.openwear.ble.BleConnectionState
import com.openwear.ui.components.*
import com.openwear.ui.theme.*
import com.openwear.viewmodel.HomeViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    onNavigateToDevice: () -> Unit,
    onNavigateToSettings: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val today = SimpleDateFormat("EEEE, MMM d", Locale.US).format(Date()).uppercase(Locale.US)
    var showCustomizeDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(bottom = 104.dp)
    ) {
        // Apple Fitness / Zepp Top Header
        item {
            HomeTopBar(
                dateText = today,
                isConnected = uiState.connectionState is BleConnectionState.Connected,
                battery = uiState.battery,
                onWatchPillClick = onNavigateToDevice,
                onSettingsClick = onNavigateToSettings
            )
        }

        // Hero 3-Ring Activity Card (Steps, Move/Calories, Distance)
        item {
            MainActivityCard(uiState = uiState)
        }

        // Morning Readiness + Daily Water Intake Row
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                BentoMetricCard(
                    modifier = Modifier.weight(1f),
                    title = "Readiness",
                    value = "${uiState.readinessScore}",
                    unit = "/100",
                    subtitle = when {
                        uiState.readinessScore >= 80 -> "Peak recovery"
                        uiState.readinessScore >= 60 -> "Ready for activity"
                        else -> "Take it easy"
                    },
                    accentColor = GreenPrimary,
                    icon = Icons.Default.Bolt
                )
                StatCard(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.WaterDrop, null, tint = BluePrimary, modifier = Modifier.size(16.dp))
                        Text("Hydration", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "${uiState.waterGlasses} / 8",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = BluePrimary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = { viewModel.adjustWater(-1) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier.height(30.dp)
                        ) { Text("-") }
                        Button(
                            onClick = { viewModel.adjustWater(1) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier.height(30.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = BluePrimary)
                        ) { Text("+1") }
                    }
                }
            }
        }

        // Customizable Bento Grid Header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Vitals & Insights",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )
                TextButton(
                    onClick = { showCustomizeDialog = true },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Customize", style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        // Dynamic 2-Column Bento Rows
        val visibleIds = uiState.summaryCardOrder.filter { !uiState.hiddenSummaryCards.contains(it) }
        items(visibleIds.chunked(2).size) { rowIdx ->
            val pair = visibleIds.chunked(2)[rowIdx]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                pair.forEach { cardId ->
                    SummaryBentoTile(
                        cardId = cardId,
                        uiState = uiState,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (pair.size == 1) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }

        // Weekly activity bar chart
        if (uiState.weeklySteps.isNotEmpty()) {
            item {
                WeeklyActivityCard(weeklySteps = uiState.weeklySteps)
            }
        }
    }

    if (showCustomizeDialog) {
        val cardLabels = mapOf(
            "heart_rate" to "Heart Rate",
            "sleep" to "Sleep",
            "spo2" to "Blood Oxygen",
            "stress" to "Stress & Mood",
            "weather" to "Weather",
            "workout" to "Latest Workout"
        )
        AlertDialog(
            onDismissRequest = { showCustomizeDialog = false },
            title = { Text("Customize Summary Cards") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    uiState.summaryCardOrder.forEachIndexed { idx, id ->
                        val isHidden = uiState.hiddenSummaryCards.contains(id)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Checkbox(
                                    checked = !isHidden,
                                    onCheckedChange = { viewModel.toggleSummaryCardVisibility(id) }
                                )
                                Text(cardLabels[id] ?: id, style = MaterialTheme.typography.bodyMedium)
                            }
                            Row {
                                IconButton(
                                    onClick = { viewModel.moveSummaryCard(id, -1) },
                                    enabled = idx > 0
                                ) { Icon(Icons.Default.KeyboardArrowUp, "Move up") }
                                IconButton(
                                    onClick = { viewModel.moveSummaryCard(id, 1) },
                                    enabled = idx < uiState.summaryCardOrder.lastIndex
                                ) { Icon(Icons.Default.KeyboardArrowDown, "Move down") }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCustomizeDialog = false }) { Text("Done") }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.resetSummaryLayout() }) { Text("Reset") }
            }
        )
    }
}

@Composable
private fun SummaryBentoTile(
    cardId: String,
    uiState: com.openwear.viewmodel.HomeUiState,
    modifier: Modifier = Modifier
) {
    when (cardId) {
        "heart_rate" -> BentoMetricCard(
            modifier = modifier,
            title = "Heart Rate",
            value = uiState.heartRate?.toString() ?: "--",
            unit = "BPM",
            subtitle = if (uiState.hrSamples.isNotEmpty()) "${uiState.hrSamples.size} readings today" else "Tap Vitals to measure",
            accentColor = CoralPrimary,
            icon = Icons.Default.Favorite
        )
        "spo2" -> BentoMetricCard(
            modifier = modifier,
            title = "Blood Oxygen",
            value = uiState.spO2?.toString() ?: "--",
            unit = "%",
            subtitle = "SpO2 saturation",
            accentColor = BluePrimary,
            icon = Icons.Default.Air
        )
        "sleep" -> BentoMetricCard(
            modifier = modifier,
            title = "Sleep",
            value = if (uiState.sleepHours > 0f) "%.1f".format(uiState.sleepHours) else "--",
            unit = "hrs",
            subtitle = "Last night",
            accentColor = PurplePrimary,
            icon = Icons.Default.Bedtime
        )
        "weather" -> BentoMetricCard(
            modifier = modifier,
            title = "Weather",
            value = uiState.weatherTemp?.let { "${it.toInt()}°" } ?: "--",
            unit = uiState.weatherEmoji ?: "",
            subtitle = uiState.weatherCondition ?: "Syncing weather",
            accentColor = BrandBlue,
            icon = Icons.Default.WbSunny
        )
        "stress" -> BentoMetricCard(
            modifier = modifier,
            title = "Stress",
            value = uiState.latestStress?.toString() ?: "--",
            unit = if (uiState.latestStress != null) "/100" else "",
            subtitle = "Stress & Mood",
            accentColor = OrangePrimary,
            icon = Icons.Default.SelfImprovement
        )
        else -> BentoMetricCard(
            modifier = modifier,
            title = "Workout",
            value = uiState.latestWorkoutName ?: "Ready",
            unit = "",
            subtitle = "15 Watch Sports",
            accentColor = GreenPrimary,
            icon = Icons.Default.FitnessCenter
        )
    }
}

@Composable
private fun HomeTopBar(
    dateText: String,
    isConnected: Boolean,
    battery: Int?,
    onWatchPillClick: () -> Unit,
    onSettingsClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 18.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(
                text = dateText,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.8.sp
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Summary",
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Tappable Watch Status Pill
            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onWatchPillClick),
                shape = RoundedCornerShape(50),
                color = if (isConnected) GreenPrimary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surface,
                border = androidx.compose.foundation.BorderStroke(
                    0.8.dp,
                    if (isConnected) GreenPrimary.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (isConnected) GreenPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
                    )
                    Text(
                        text = if (isConnected) {
                            if (battery != null) "Talk Go • $battery%" else "Talk Go"
                        } else {
                            "Connect Watch"
                        },
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = if (isConnected) GreenPrimary else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            IconButton(
                onClick = onSettingsClick,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
            ) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = "Settings",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun MainActivityCard(uiState: com.openwear.viewmodel.HomeUiState) {
    val stepsProgress = (uiState.steps.toFloat() / uiState.stepsGoal).coerceIn(0f, 1f)
    val calProgress = (uiState.calories.toFloat() / 400f).coerceIn(0f, 1f)
    val distProgress = (uiState.distanceKm / 5.0f).coerceIn(0f, 1f)

    StatCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            TripleActivityRings(
                stepsProgress = stepsProgress,
                caloriesProgress = calProgress,
                distanceProgress = distProgress,
                size = 148.dp,
                strokeWidth = 13.dp,
                stepsColor = GreenPrimary,
                caloriesColor = OrangePrimary,
                distanceColor = CyanStand
            )

            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 20.dp)
            ) {
                RingMetricRow(
                    label = "STEPS",
                    value = "${uiState.steps}",
                    goal = "/ ${uiState.stepsGoal}",
                    color = GreenPrimary
                )
                RingMetricRow(
                    label = "MOVE",
                    value = "${uiState.calories}",
                    goal = "kcal",
                    color = OrangePrimary
                )
                RingMetricRow(
                    label = "DISTANCE",
                    value = "%.2f".format(uiState.distanceKm),
                    goal = "km",
                    color = CyanStand
                )
            }
        }
    }
}

@Composable
private fun RingMetricRow(
    label: String,
    value: String,
    goal: String,
    color: Color
) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp
            ),
            color = color
        )
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = goal,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 2.dp)
            )
        }
    }
}

@Composable
private fun BentoMetricCard(
    modifier: Modifier = Modifier,
    title: String,
    value: String,
    unit: String,
    subtitle: String,
    accentColor: Color,
    icon: ImageVector
) {
    StatCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = accentColor
            )
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accentColor,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
            if (unit.isNotBlank()) {
                Text(
                    text = unit,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 3.dp)
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
private fun SideStatItem(
    icon: ImageVector,
    value: String,
    label: String,
    color: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = color,
            modifier = Modifier.size(20.dp)
        )
        Column {
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun QuickStatsRow(uiState: com.openwear.viewmodel.HomeUiState) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        MetricTile(
            label = "Heart Rate",
            value = uiState.heartRate?.toString() ?: "--",
            unit = "bpm",
            icon = {
                Icon(Icons.Default.Favorite, null, tint = CoralPrimary, modifier = Modifier.size(14.dp))
            },
            color = CoralPrimary,
            modifier = Modifier.weight(1f)
        )
        MetricTile(
            label = "SpO₂",
            value = uiState.spO2?.let { "$it%" } ?: "--%",
            unit = "oxygen",
            icon = {
                Icon(Icons.Default.Air, null, tint = BluePrimary, modifier = Modifier.size(14.dp))
            },
            color = BluePrimary,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun HeartRateCard(
    heartRate: Int?,
    hrSamples: List<Int>
) {
    StatCard(modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Favorite, null, tint = CoralPrimary, modifier = Modifier.size(20.dp))
                Text(
                    "Heart Rate",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (heartRate != null) PulseDot(color = CoralPrimary)
            }
            Text(
                text = "LIVE",
                style = MaterialTheme.typography.labelSmall,
                color = CoralPrimary
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = heartRate?.toString() ?: "--",
                style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "bpm",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 6.dp)
            )
        }
        if (hrSamples.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Sparkline(
                values = hrSamples.map { it.toFloat() },
                color = CoralPrimary,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
            )
        }
    }
}

@Composable
private fun SleepSummaryCard(sleepHours: Float) {
    StatCard(modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Default.Bedtime, null, tint = PurplePrimary, modifier = Modifier.size(20.dp))
            Text("Last Night", style = MaterialTheme.typography.titleSmall)
        }
        Spacer(Modifier.height(8.dp))
        val hours = sleepHours.toInt()
        val minutes = ((sleepHours - hours) * 60).toInt()
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = if (sleepHours > 0) "${hours}h ${minutes}m" else "No data",
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        if (sleepHours > 0) {
            val quality = when {
                sleepHours >= 7.5 -> "Good" to GreenPrimary
                sleepHours >= 6 -> "Fair" to OrangePrimary
                else -> "Poor" to CoralPrimary
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = quality.first,
                style = MaterialTheme.typography.labelMedium,
                color = quality.second
            )
        }
    }
}

@Composable
private fun SpO2Card(percent: Int?) {
    StatCard(modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Air, null, tint = BluePrimary, modifier = Modifier.size(20.dp))
                Text("Blood Oxygen (SpO₂)", style = MaterialTheme.typography.titleSmall)
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = percent?.toString() ?: "--",
                style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "%",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 4.dp)
            )
        }
        Spacer(Modifier.height(4.dp))
        if (percent != null) {
            val status = when {
                percent >= 95 -> "Normal" to GreenPrimary
                percent >= 90 -> "Low" to OrangePrimary
                else -> "Very Low" to CoralPrimary
            }
            Text(status.first, style = MaterialTheme.typography.labelMedium, color = status.second)
        } else {
            Text("Measure on your watch", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun WeeklyActivityCard(weeklySteps: List<com.openwear.data.model.WeeklyStepData>) {
    StatCard(modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp)) {
        SectionHeader(title = "This Week")
        Spacer(Modifier.height(16.dp))
        WeeklyBarChart(
            values = weeklySteps.map { it.steps.toFloat() },
            labels = weeklySteps.map { it.dayLabel },
            barColor = TealPrimary,
            goalLine = 8000f,
            modifier = Modifier
                .fillMaxWidth()
                .height(80.dp)
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            weeklySteps.forEach { day ->
                Text(
                    text = day.dayLabel.take(1),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (day.goalMet) TealPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun WeatherCard(
    temp: Float?,
    condition: String?,
    emoji: String?
) {
    if (temp == null) return
    StatCard(modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(emoji ?: "⛅", style = androidx.compose.ui.text.TextStyle(fontSize = 28.sp))
                Column {
                    Text("Weather", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(condition ?: "Cloudy", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Text(
                text = "${temp.toInt()}°C",
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
